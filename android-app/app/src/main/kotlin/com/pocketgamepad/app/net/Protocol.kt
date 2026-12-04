package com.pocketgamepad.app.net

import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object Msg {
    const val CHALLENGE = 1; const val HELLO = 2; const val HELLO_OK = 3; const val HELLO_FAIL = 4
    const val KEY = 5; const val AXIS = 6; const val MOUSE_MOVE = 7; const val MOUSE_BUTTON = 8
    const val SCROLL = 9; const val HEARTBEAT = 10; const val PROFILE = 11; const val BYE = 12
}

class Frame(val type: Int, val seq: Int, val payload: ByteArray)

/** Protocol v1, big-endian. Layout documented in protocol/PROTOCOL.md. */
object Protocol {
    const val VERSION = 1
    const val MAX_PAYLOAD = 1024
    const val BODY_HEADER = 6

    fun encode(type: Int, seq: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        require(payload.size <= MAX_PAYLOAD) { "payload too large" }
        val b = ByteBuffer.allocate(2 + BODY_HEADER + payload.size) // big-endian by default
        b.putShort((BODY_HEADER + payload.size).toShort())
        b.put(VERSION.toByte()); b.put(type.toByte()); b.putInt(seq); b.put(payload)
        return b.array()
    }

    /** Decodes the bytes after the u16 length. Returns null for anything malformed. */
    fun decodeBody(body: ByteArray): Frame? {
        if (body.size < BODY_HEADER || body.size > BODY_HEADER + MAX_PAYLOAD) return null
        if (body[0].toInt() != VERSION) return null
        val t = body[1].toInt() and 0xFF
        if (t < 1 || t > 12) return null
        val seq = ByteBuffer.wrap(body, 2, 4).int
        return Frame(t, seq, body.copyOfRange(6, body.size))
    }

    fun mac(code: String, nonce: ByteArray): ByteArray {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(code.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return m.doFinal(nonce)
    }

    fun hello(name: String, code: String, nonce: ByteArray): ByteArray {
        val n = name.toByteArray(Charsets.UTF_8).take(64).toByteArray()
        return byteArrayOf(n.size.toByte()) + n + mac(code, nonce)
    }

    fun key(vk: Int, down: Boolean) = ByteBuffer.allocate(3).putShort(vk.toShort()).put(if (down) 1 else 0).array()
    fun axis(id: Int, value: Int) = ByteBuffer.allocate(3).put(id.toByte()).putShort(value.coerceIn(-32767, 32767).toShort()).array()
    fun mouseMove(dx: Int, dy: Int) = ByteBuffer.allocate(4).putShort(dx.toShort()).putShort(dy.toShort()).array()
    fun mouseButton(button: Int, down: Boolean) = byteArrayOf(button.toByte(), if (down) 1 else 0)
    fun scroll(delta: Int) = ByteBuffer.allocate(2).putShort(delta.toShort()).array()
}
