package com.pocketgamepad.app.net

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

data class ConnConfig(val host: String, val port: Int, val code: String, val deviceName: String)
data class ConnStatus(val state: PocketClient.State = PocketClient.State.DISCONNECTED, val message: String? = null, val attempt: Int = 0)

/** Owns the single PocketClient: one session only (prevents duplicate input), automatic reconnect with back-off. */
class ConnectionManager(private val scope: CoroutineScope) {
    val client = PocketClient(scope)
    val status = MutableStateFlow(ConnStatus())
    var onConnected: (() -> Unit)? = null

    private var cfg: ConnConfig? = null
    @Volatile private var wanted = false
    private var attempt = 0
    private var retryJob: Job? = null

    init {
        client.onStateChange = { s, e ->
            status.value = ConnStatus(s, e, attempt)
            if (s == PocketClient.State.CONNECTED) { attempt = 0; onConnected?.invoke() }
            else if (wanted && !client.fatal && (s == PocketClient.State.FAILED || s == PocketClient.State.DISCONNECTED)) scheduleRetry()
        }
    }

    fun start(c: ConnConfig) {
        retryJob?.cancel()
        cfg = c; wanted = true; attempt = 0
        client.connect(c.host, c.port, c.code, c.deviceName)
    }

    fun stop() {
        wanted = false
        retryJob?.cancel()
        client.disconnect()
    }

    fun retryDelayMs(n: Int): Long = minOf(5000L, 1000L shl minOf(n, 3))

    private fun scheduleRetry() {
        retryJob?.cancel()
        val c = cfg ?: return
        val d = retryDelayMs(attempt)
        attempt++
        retryJob = scope.launch {
            delay(d)
            if (wanted) client.connect(c.host, c.port, c.code, c.deviceName)
        }
    }
}

/** Parses the QR payload shown by the receiver: pocketgamepad://<host>:<port>?code=<12 chars> */
data class Pairing(val host: String, val port: Int, val code: String)

object PairingUri {
    private val RE = Regex("^pocketgamepad://([A-Za-z0-9.\\-]{1,253}):(\\d{1,5})\\?code=([A-Z2-9]{12})$")
    fun parse(text: String): Pairing? {
        val m = RE.matchEntire(text.trim()) ?: return null
        val port = m.groupValues[2].toInt()
        if (port !in 1..65535) return null
        return Pairing(m.groupValues[1], port, m.groupValues[3])
    }
}
