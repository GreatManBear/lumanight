package com.lumanight.tv.remote

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import com.lumanight.tv.LumaNightApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.security.SecureRandom

/**
 * Lets a phone on the home network change this TV's settings in its browser. TV version only, off until someone
 * switches it on, and nothing leaves the home network.
 */
object PhoneRemote {
    const val PORT = 8765
    private const val NETWORK_CHECK_MILLIS = 15_000L

    private val currentAddress = MutableStateFlow<String?>(null)

    /** Where the page is right now, such as "http://192.168.1.20:8765". Null while it isn't running. */
    val address: StateFlow<String?> = currentAddress

    /** Only the TV bundle asks Android for network access, so the phone version can't offer this. */
    fun isAvailable(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED

    fun newCode(): String = SecureRandom().nextInt(1_000_000).toString().padStart(6, '0')

    /** Keeps the page running for as long as the setting is on, also when the TV changes networks. */
    fun follow(app: LumaNightApplication) {
        if (!isAvailable(app)) return
        app.appScope.launch(Dispatchers.IO) {
            app.settingsRepository.settingsFlow
                .map { settings -> settings.phoneRemoteCode.takeIf { settings.phoneRemoteEnabled && it.isNotEmpty() } }
                .distinctUntilChanged()
                .collectLatest { code -> if (code != null) serveWhileActive(app, code) }
        }
    }

    private suspend fun serveWhileActive(app: LumaNightApplication, code: String) {
        val page = app.assets.open("remote.html").use { it.readBytes() }
        val commands = RemoteCommands(app)
        var server: RemoteServer? = null
        var servedFrom: InetAddress? = null
        try {
            while (currentCoroutineContext().isActive) {
                val home = homeAddress()
                if (home != servedFrom || server == null) {
                    server?.stop()
                    server = home?.let { startServer(it, code, page, commands) }
                    servedFrom = home
                    currentAddress.value = home?.hostAddress?.takeIf { server != null }?.let { "http://$it:$PORT" }
                }
                delay(NETWORK_CHECK_MILLIS)
            }
        } finally {
            server?.stop()
            currentAddress.value = null
        }
    }

    private fun startServer(home: InetAddress, code: String, page: ByteArray, commands: RemoteCommands): RemoteServer? {
        val server = RemoteServer(home, PORT, code, page, commands::state, commands::change)
        return try {
            server.apply { start() }
        } catch (_: IOException) {
            server.stop()
            null // The port is still busy. The next check tries again.
        }
    }

    /** The TV's address on the home network, cable before Wi-Fi. */
    private fun homeAddress(): InetAddress? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isPointToPoint && !it.name.startsWith("p2p") }
            .sortedBy { if (it.name.startsWith("eth")) 0 else if (it.name.startsWith("wlan")) 1 else 2 }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
    }.getOrNull()
}
