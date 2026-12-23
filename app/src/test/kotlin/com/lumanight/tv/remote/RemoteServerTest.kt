package com.lumanight.tv.remote

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.Socket

class RemoteServerTest {
    private var now = 1_000_000L
    private val changes = mutableListOf<Pair<String, String>>()
    private val server = RemoteServer(
        address = InetAddress.getByName("127.0.0.1"),
        port = 0,
        code = "123456",
        page = "<html>page</html>".toByteArray(),
        state = { "{\"on\":true}" },
        change = { key, value -> (key == "dim").also { if (it) changes += key to value } },
        clock = { now },
    )

    @After
    fun stop() = server.stop()

    private fun ask(
        method: String = "GET",
        path: String = "/api/state",
        code: String? = "123456",
        host: String = "192.168.1.20:8765",
        body: String = "",
    ): RemoteServer.Response {
        val headers = buildMap {
            put("host", host)
            code?.let { put(RemoteServer.CODE_HEADER, it) }
        }
        return server.answer(RemoteServer.Request(method, path, headers, body))
    }

    private fun RemoteServer.Response.number() = status.take(3).toInt()

    @Test
    fun pageIsPublic_butDataNeedsTheCode() {
        assertEquals(200, ask(path = "/", code = null).number())
        assertEquals(401, ask(code = null).number())
        assertEquals(401, ask(code = "123457").number())
        assertEquals("{\"on\":true}", String(ask().body))
        assertEquals(401, ask("POST", "/api/set", code = null, body = "dim=30").number())
        assertTrue(changes.isEmpty())
    }

    @Test
    fun changes_areDecodedAndUnknownOnesRefused() {
        assertEquals(200, ask("POST", "/api/set", body = "dim=30").number())
        assertEquals(listOf("dim" to "30"), changes)
        assertEquals(400, ask("POST", "/api/set", body = "volume=30").number())
        assertEquals(400, ask("POST", "/api/set", body = "dim").number())
        assertEquals(404, ask("GET", "/api/set").number())
        assertEquals(404, ask("GET", "/../secret").number())
    }

    @Test
    fun guessing_locksEverybodyOutForAWhile() {
        repeat(RemoteServer.MAX_WRONG_CODES) { assertEquals(401, ask(code = "00000$it").number()) }
        assertEquals(429, ask().number())
        now += RemoteServer.LOCK_MILLIS - 1
        assertEquals(429, ask().number())
        now += 1
        assertEquals(200, ask().number())
    }

    @Test
    fun otherWebsites_cannotReachItUnderTheirOwnName() {
        listOf("evil.example", "evil.example:8765", "", "localhost").forEach { assertEquals(403, ask(host = it).number()) }
    }

    @Test
    fun realConnections_work_andOversizedOnesAreDropped() {
        server.start()
        fun talk(text: String): String = Socket("127.0.0.1", server.localPort).use {
            it.soTimeout = 5_000
            it.getOutputStream().apply { write(text.toByteArray()); flush() }
            runCatching { it.getInputStream().readBytes().decodeToString() }.getOrDefault("")
        }
        val good = talk("POST /api/set HTTP/1.1\r\nHost: 127.0.0.1\r\nX-LumaNight-Code: 123456\r\nContent-Length: 6\r\n\r\ndim=45")
        assertTrue(good, good.startsWith("HTTP/1.1 200 OK\r\n") && good.endsWith("{\"on\":true}"))
        assertFalse("other sites must not be allowed in", good.contains("Access-Control", ignoreCase = true))
        assertEquals("", talk("POST /api/set HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: 999999\r\n\r\n"))
        assertEquals("", talk("GET / HTTP/1.1\r\nX: ${"a".repeat(9_000)}\r\n\r\n"))
        assertTrue(talk("GET / HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n").endsWith("<html>page</html>"))
    }

    @Test
    fun json_escapesText() {
        assertEquals("""{"a":1,"b":true,"c":"x\"\\\u003c"}""", remoteJson("a" to 1, "b" to true, "c" to "x\"\\<"))
    }

    @Test
    fun qrCodes_areWrittenForReading() {
        // tools/check_qr.py reads these back with a real decoder.
        val texts = listOf(
            "http://192.168.1.20:8765/#123456", "http://10.0.2.15:8765/#000000",
            "http://192.168.100.100:8765/#987654", "http://172.16.254.254:8765/#555555",
        )
        val out = java.io.File("build/qr").apply { mkdirs() }
        texts.forEachIndexed { i, text ->
            val rows = QrCode.encode(text)
            assertEquals(QrCode.SIZE, rows.size)
            java.io.File(out, "$i.txt").writeText(text + "\n" + rows.joinToString("\n") { r -> r.joinToString("") { if (it) "1" else "0" } })
        }
    }
}
