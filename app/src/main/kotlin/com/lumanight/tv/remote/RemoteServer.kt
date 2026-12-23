package com.lumanight.tv.remote

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The smallest web server that can show one page and change a few settings from a phone on the same network.
 *
 * Every request for data needs the code shown on the TV, in a header that other websites can't add. Guessing stops
 * after a few tries, and only devices with a private (home network) address are answered at all.
 */
class RemoteServer(
    private val address: InetAddress,
    private val port: Int,
    private val code: String,
    private val page: ByteArray,
    private val state: () -> String,
    private val change: (key: String, value: String) -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var socket: ServerSocket? = null
    private var wrongCodes = 0
    private var lockedUntil = 0L

    // Busy phones wait their turn; anything beyond this is refused, so nobody can tie up the TV.
    private val workers = ThreadPoolExecutor(0, MAX_CLIENTS, 10, TimeUnit.SECONDS, SynchronousQueue())

    val localPort: Int get() = socket?.localPort ?: -1

    /** Throws [IOException] when the port is taken. */
    fun start() {
        val server = ServerSocket()
        server.reuseAddress = true
        server.bind(InetSocketAddress(address, port), MAX_CLIENTS)
        socket = server
        thread(name = "luma-remote", isDaemon = true) {
            while (!server.isClosed) {
                val client = try {
                    server.accept()
                } catch (_: IOException) {
                    break
                }
                runCatching { workers.execute { client.use(::serve) } }.onFailure { runCatching { client.close() } }
            }
        }
    }

    fun stop() {
        runCatching { socket?.close() }
        workers.shutdownNow()
    }

    private fun serve(client: Socket) {
        val from = client.inetAddress
        if (!from.isSiteLocalAddress && !from.isLinkLocalAddress && !from.isLoopbackAddress) return
        try {
            client.soTimeout = READ_TIMEOUT_MILLIS
            val request = readRequest(client.getInputStream()) ?: return
            val response = answer(request)
            client.getOutputStream().apply {
                write(response.head())
                write(response.body)
                flush()
            }
        } catch (_: IOException) {
            // The phone went away or was too slow. Nothing to clean up.
        }
    }

    internal class Request(val method: String, val path: String, val headers: Map<String, String>, val body: String)

    internal class Response(val status: String, val type: String, val body: ByteArray) {
        constructor(status: String, text: String) : this(status, "text/plain; charset=utf-8", text.toByteArray())

        fun head(): ByteArray = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: $type\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("X-Frame-Options: DENY\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append(
                "Content-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; " +
                    "style-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; form-action 'none'\r\n",
            )
            append("\r\n")
        }.toByteArray(Charsets.ISO_8859_1)
    }

    private fun readRequest(input: InputStream): Request? {
        val deadline = clock() + REQUEST_TIMEOUT_MILLIS
        val head = ByteArrayOutputStream()
        var newlines = 0
        while (newlines < 2) {
            val byte = input.read()
            if (byte < 0 || head.size() >= MAX_HEAD_BYTES || clock() > deadline) return null
            head.write(byte)
            when (byte.toChar()) {
                '\n' -> newlines++
                '\r' -> Unit
                else -> newlines = 0
            }
        }
        val lines = head.toString("ISO-8859-1").split("\r\n", "\n")
        val (method, path) = lines.first().split(' ').takeIf { it.size == 3 } ?: return null
        val headers = lines.drop(1).filter { ':' in it }
            .associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        if (length !in 0..MAX_BODY_BYTES) return null
        val body = ByteArray(length)
        var filled = 0
        while (filled < length) {
            val count = input.read(body, filled, length - filled)
            if (count < 0 || clock() > deadline) return null
            filled += count
        }
        return Request(method, path, headers, String(body, Charsets.UTF_8))
    }

    @Synchronized
    internal fun answer(request: Request): Response {
        // A website that points its own name at this TV (DNS rebinding) shows up here with that name.
        if (!isPlainAddress(request.headers["host"].orEmpty())) return Response("403 Forbidden", "Use the TV's address.")
        if (request.method == "GET" && request.path == "/") {
            return Response("200 OK", "text/html; charset=utf-8", page)
        }
        if (!request.path.startsWith("/api/")) return Response("404 Not Found", "Not here.")

        val now = clock()
        if (now < lockedUntil) return Response("429 Too Many Requests", "Too many wrong codes. Try again in a few minutes.")
        val given = request.headers[CODE_HEADER].orEmpty()
        if (code.isEmpty() || !MessageDigest.isEqual(given.toByteArray(), code.toByteArray())) {
            wrongCodes++
            if (wrongCodes >= MAX_WRONG_CODES) {
                wrongCodes = 0
                lockedUntil = now + LOCK_MILLIS
            }
            return Response("401 Unauthorized", "Wrong code.")
        }
        wrongCodes = 0
        return when {
            request.method == "GET" && request.path == "/api/state" -> json(state())
            request.method == "POST" && request.path == "/api/set" -> {
                val (key, value) = request.body.split('=', limit = 2).takeIf { it.size == 2 }
                    ?: return Response("400 Bad Request", "Expected name=value.")
                val done = runCatching { change(decode(key), decode(value)) }.getOrDefault(false)
                if (done) json(state()) else Response("400 Bad Request", "The TV can't do that.")
            }
            else -> Response("404 Not Found", "Not here.")
        }
    }

    private fun json(text: String) = Response("200 OK", "application/json; charset=utf-8", text.toByteArray())

    private fun decode(text: String): String = URLDecoder.decode(text, "UTF-8")

    private fun isPlainAddress(host: String): Boolean = Regex("""\d{1,3}(\.\d{1,3}){3}(:\d{1,5})?""").matches(host)

    companion object {
        const val CODE_HEADER = "x-lumanight-code"
        const val MAX_WRONG_CODES = 5
        const val LOCK_MILLIS = 5 * 60_000L
        private const val MAX_CLIENTS = 6
        private const val READ_TIMEOUT_MILLIS = 5_000
        private const val REQUEST_TIMEOUT_MILLIS = 8_000L
        private const val MAX_HEAD_BYTES = 8 * 1024
        private const val MAX_BODY_BYTES = 256
    }
}
