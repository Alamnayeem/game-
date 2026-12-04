package com.pocketgamepad.app.net

import kotlinx.coroutines.*
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

/** Connects to the Windows receiver (Wi-Fi: PC LAN IP; USB: 127.0.0.1 after `adb reverse tcp:38600 tcp:38600`). */
class PocketClient(private val scope: CoroutineScope) {
    enum class State { DISCONNECTED, CONNECTING, CONNECTED, FAILED }
    private class AuthException(msg: String) : Exception(msg)
    private class Session(val socket: Socket, val out: DataOutputStream) { var seq = 0 }

    @Volatile var state = State.DISCONNECTED; private set
    @Volatile var lastError: String? = null; private set
    /** true when retrying cannot help (wrong pairing code). */
    @Volatile var fatal = false; private set
    var onStateChange: ((State, String?) -> Unit)? = null

    @Volatile private var session: Session? = null
    private var job: Job? = null
    private val gen = AtomicInteger()

    private fun set(s: State, err: String?, fatalFlag: Boolean) {
        lastError = err; fatal = fatalFlag; state = s
        onStateChange?.invoke(s, err)
    }

    fun connect(host: String, port: Int, code: String, deviceName: String) {
        teardown()
        val my = gen.incrementAndGet()
        fun report(s: State, e: String? = null, f: Boolean = false) { if (gen.get() == my) set(s, e, f) }
        job = scope.launch(Dispatchers.IO) {
            report(State.CONNECTING)
            val socket = Socket()
            try {
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(host, port), 4000)
                socket.soTimeout = 5000
                val input = DataInputStream(socket.getInputStream())
                val s = Session(socket, DataOutputStream(socket.getOutputStream()))
                val challenge = readFrame(input) ?: throw IllegalStateException("No challenge from PC")
                if (challenge.type != Msg.CHALLENGE || challenge.payload.size != 16) throw IllegalStateException("Unexpected handshake")
                sendOn(s, Msg.HELLO, Protocol.hello(deviceName, code, challenge.payload))
                val reply = readFrame(input) ?: throw IllegalStateException("No reply from PC")
                if (reply.type == Msg.HELLO_FAIL) {
                    val why = String(reply.payload, Charsets.UTF_8)
                    if (why == "busy") throw IllegalStateException("PC is busy with another connection")
                    throw AuthException("Wrong pairing code")
                }
                if (reply.type != Msg.HELLO_OK) throw IllegalStateException("Unexpected reply")
                if (gen.get() != my) return@launch
                socket.soTimeout = 4000 // PC echoes our 1 s heartbeat; silence for 4 s = dead link
                session = s
                report(State.CONNECTED)
                val hb = launch { while (isActive) { delay(1000); sendOn(s, Msg.HEARTBEAT, ByteArray(0)) } }
                try {
                    while (isActive) { val f = readFrame(input) ?: break; if (f.type == Msg.BYE) break }
                } finally { hb.cancel() }
                report(State.DISCONNECTED)
            } catch (e: CancellationException) { throw e
            } catch (e: AuthException) { report(State.FAILED, e.message, true)
            } catch (e: EOFException) { report(State.DISCONNECTED)
            } catch (e: Exception) { report(State.FAILED, e.message ?: e.javaClass.simpleName)
            } finally {
                try { socket.close() } catch (_: Exception) { }
                if (session?.socket === socket) session = null
            }
        }
    }

    private fun readFrame(input: DataInputStream): Frame? {
        val len = input.readUnsignedShort()
        if (len < Protocol.BODY_HEADER || len > Protocol.BODY_HEADER + Protocol.MAX_PAYLOAD) return null
        val body = ByteArray(len)
        input.readFully(body)
        return Protocol.decodeBody(body)
    }

    private fun sendOn(s: Session, type: Int, payload: ByteArray) {
        synchronized(s) {
            try {
                s.seq++
                s.out.write(Protocol.encode(type, s.seq, payload))
                s.out.flush()
            } catch (_: Exception) { try { s.socket.close() } catch (_: Exception) { } }
        }
    }

    /** Thread-safe. Silently dropped when not connected (nothing is queued, so nothing replays later). */
    fun send(type: Int, payload: ByteArray = ByteArray(0)) { session?.let { sendOn(it, type, payload) } }
    fun key(vk: Int, down: Boolean) = send(Msg.KEY, Protocol.key(vk, down))
    fun axis(id: Int, v: Int) = send(Msg.AXIS, Protocol.axis(id, v))
    fun mouseMove(dx: Int, dy: Int) = send(Msg.MOUSE_MOVE, Protocol.mouseMove(dx, dy))
    fun mouseButton(b: Int, down: Boolean) = send(Msg.MOUSE_BUTTON, Protocol.mouseButton(b, down))
    fun scroll(delta: Int) = send(Msg.SCROLL, Protocol.scroll(delta))
    fun profile(name: String) = send(Msg.PROFILE, name.toByteArray(Charsets.UTF_8).take(64).toByteArray())

    private fun teardown() {
        gen.incrementAndGet()
        job?.cancel(); job = null
        session?.let { try { it.socket.close() } catch (_: Exception) { } }
        session = null
    }

    fun disconnect() {
        if (state == State.CONNECTED) send(Msg.BYE)
        teardown()
        set(State.DISCONNECTED, null, false)
    }
}
