package com.pocketgamepad.app.net

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer

class ProtocolTest {
    @Test fun roundTripKey() {
        val f = Protocol.encode(Msg.KEY, 7, Protocol.key(0x41, true))
        assertEquals(f.size - 2, ByteBuffer.wrap(f).short.toInt())
        val d = Protocol.decodeBody(f.copyOfRange(2, f.size))!!
        assertEquals(Msg.KEY, d.type); assertEquals(7, d.seq)
        val b = ByteBuffer.wrap(d.payload); assertEquals(0x41, b.short.toInt()); assertEquals(1, b.get().toInt())
    }
    @Test fun axisNegative() {
        val d = Protocol.decodeBody(Protocol.encode(Msg.AXIS, 1, Protocol.axis(1, -40000)).let { it.copyOfRange(2, it.size) })!!
        val b = ByteBuffer.wrap(d.payload); assertEquals(1, b.get().toInt()); assertEquals(-32767, b.short.toInt())
    }
    @Test fun malformedRejected() {
        assertNull(Protocol.decodeBody(byteArrayOf(1, 5, 0)))
        assertNull(Protocol.decodeBody(byteArrayOf(2, 5, 0, 0, 0, 1)))
        assertNull(Protocol.decodeBody(byteArrayOf(1, 99, 0, 0, 0, 1)))
        assertNull(Protocol.decodeBody(ByteArray(6 + 1025).also { it[0] = 1; it[1] = 5 }))
    }
    @Test fun hmacLengthAndDifference() {
        val n = ByteArray(16) { it.toByte() }
        assertEquals(32, Protocol.mac("ABCDEFGH2345", n).size)
        assertFalse(Protocol.mac("ABCDEFGH2345", n).contentEquals(Protocol.mac("WRONGCODE234", n)))
    }
}
