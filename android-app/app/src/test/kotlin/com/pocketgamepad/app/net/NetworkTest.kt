package com.pocketgamepad.app.net

import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** A tiny JVM re-implementation of the receiver's handshake, used to test the real PocketClient over real sockets. */
class FakeReceiver(private val code: String, private val dropFirstAfterOk: Boolean = false) {
    val server = ServerSocket(0)
    val frames = CopyOnWriteArrayList<Frame>()
    val connections = AtomicInteger()
    @Volatile private var running = true
    @Volatile var seqOk = true
    val port get() = server.localPort

    private val thread = Thread {
        while (running) {
            val s = try { server.accept() } catch (e: Exception) { break }
            val n = connections.incrementAndGet()
            Thread { handle(s, n) }.apply { isDaemon = true }.start()
        }
    }.apply { isDaemon = true; start() }

    private fun handle(s: Socket, n: Int) {
        try {
            s.soTimeout = 5000
            val inp = DataInputStream(s.getInputStream()); val out = DataOutputStream(s.getOutputStream())
            val nonce = ByteArray(16) { (it * 7 + n).toByte() }
            out.write(Protocol.encode(Msg.CHALLENGE, 0, nonce)); out.flush()
            val hello = read(inp) ?: return
            val nl = hello.payload[0].toInt()
            val mac = hello.payload.copyOfRange(1 + nl, hello.payload.size)
            if (!mac.contentEquals(Protocol.mac(code, nonce))) { out.write(Protocol.encode(Msg.HELLO_FAIL, 0, "auth".toByteArray())); out.flush(); return }
            out.write(Protocol.encode(Msg.HELLO_OK, 0)); out.flush()
            if (dropFirstAfterOk && n == 1) { Thread.sleep(100); s.close(); return }
            var last = hello.seq
            while (true) {
                val f = read(inp) ?: break
                if (f.type == Msg.BYE) break
                if (f.type == Msg.HEARTBEAT) { out.write(Protocol.encode(Msg.HEARTBEAT, 0)); out.flush(); continue }
                if ((f.seq - last) <= 0) seqOk = false
                last = f.seq
                frames.add(f)
            }
        } catch (e: Exception) { } finally { try { s.close() } catch (_: Exception) { } }
    }

    private fun read(i: DataInputStream): Frame? {
        val len = i.readUnsignedShort(); val b = ByteArray(len); i.readFully(b); return Protocol.decodeBody(b)
    }
    fun close() { running = false; server.close() }
}

class NetworkTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var rx: FakeReceiver? = null
    @Before fun setUp() {}
    @After fun tearDown() { rx?.close(); scope.cancel() }

    private fun waitFor(ms: Long = 4000, cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (cond()) return true; Thread.sleep(20) }
        return cond()
    }

    @Test fun connectsAuthenticatesAndSendsInput() {
        val r = FakeReceiver("ABCDEFGH2345").also { rx = it }
        val c = PocketClient(scope)
        c.connect("127.0.0.1", r.port, "ABCDEFGH2345", "TestPhone")
        assertTrue(waitFor { c.state == PocketClient.State.CONNECTED })
        c.key(65, true); c.axis(1, -32767); c.mouseMove(5, -5); c.mouseButton(2, true); c.scroll(-120); c.key(65, false)
        assertTrue(waitFor { r.frames.size == 6 })
        assertEquals(listOf(Msg.KEY, Msg.AXIS, Msg.MOUSE_MOVE, Msg.MOUSE_BUTTON, Msg.SCROLL, Msg.KEY), r.frames.map { it.type })
        assertEquals(65, ByteBuffer.wrap(r.frames[0].payload).short.toInt())
        assertEquals(1, r.frames[0].payload[2].toInt()); assertEquals(0, r.frames[5].payload[2].toInt())
        assertTrue(r.seqOk)
        c.disconnect()
        assertEquals(PocketClient.State.DISCONNECTED, c.state)
    }

    @Test fun wrongCodeFailsFatally() {
        val r = FakeReceiver("ABCDEFGH2345").also { rx = it }
        val c = PocketClient(scope)
        c.connect("127.0.0.1", r.port, "WRONGWRONG23", "Phone")
        assertTrue(waitFor { c.state == PocketClient.State.FAILED })
        assertTrue(c.fatal); assertEquals("Wrong pairing code", c.lastError)
        c.key(1, true); Thread.sleep(100); assertTrue(r.frames.isEmpty()) // nothing sent when not connected
    }

    @Test fun refusedConnectionIsNotFatal() {
        val dead = ServerSocket(0).use { it.localPort }
        val c = PocketClient(scope)
        c.connect("127.0.0.1", dead, "ABCDEFGH2345", "Phone")
        assertTrue(waitFor { c.state == PocketClient.State.FAILED }); assertFalse(c.fatal)
    }

    @Test fun managerReconnectsAfterDrop() {
        val r = FakeReceiver("ABCDEFGH2345", dropFirstAfterOk = true).also { rx = it }
        val m = ConnectionManager(scope)
        val connected = AtomicInteger(); m.onConnected = { connected.incrementAndGet() }
        m.start(ConnConfig("127.0.0.1", r.port, "ABCDEFGH2345", "Phone"))
        assertTrue("reconnect", waitFor(8000) { connected.get() >= 2 })
        assertEquals(PocketClient.State.CONNECTED, m.client.state)
        m.client.key(32, true); assertTrue(waitFor { r.frames.size == 1 })
        m.stop()
        assertEquals(PocketClient.State.DISCONNECTED, m.status.value.state)
        val n = r.connections.get(); Thread.sleep(1500); assertEquals(n, r.connections.get()) // no retry after stop
    }

    @Test fun managerDoesNotRetryAfterWrongCode() {
        val r = FakeReceiver("ABCDEFGH2345").also { rx = it }
        val m = ConnectionManager(scope)
        m.start(ConnConfig("127.0.0.1", r.port, "WRONGWRONG23", "Phone"))
        assertTrue(waitFor { m.status.value.state == PocketClient.State.FAILED })
        Thread.sleep(1500); assertEquals(1, r.connections.get())
    }

    @Test fun retryBackoffIsBounded() {
        val m = ConnectionManager(scope)
        assertEquals(listOf(1000L, 2000L, 4000L, 5000L, 5000L), listOf(0, 1, 2, 3, 9).map { m.retryDelayMs(it) })
    }

    @Test fun pairingUriParsing() {
        assertEquals(Pairing("192.168.0.12", 38600, "ABCDEFGH2345"), PairingUri.parse("pocketgamepad://192.168.0.12:38600?code=ABCDEFGH2345"))
        assertNull(PairingUri.parse("https://evil.example/?code=ABCDEFGH2345"))
        assertNull(PairingUri.parse("pocketgamepad://1.2.3.4:99999?code=ABCDEFGH2345"))
        assertNull(PairingUri.parse("pocketgamepad://1.2.3.4:38600?code=short"))
    }
}
