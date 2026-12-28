package br.com.lumen.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Tuya35ProtocolTest {
    @Test
    fun aesGcmMatchesNistKnownAnswerVector() {
        val key = ByteArray(16)
        val iv = ByteArray(12)
        val plaintext = ByteArray(16)
        val expected = hex("0388dace60b6a392f328c2b971b2fe78ab6e47d42cec13bdf53a67b21257bddf")

        val actual = Tuya35Protocol.encryptGcm(key, iv, plaintext, ByteArray(0))

        assertArrayEquals(expected, actual)
    }

    @Test
    fun sessionKeyMatchesTuya35GcmDerivation() {
        val key = ByteArray(16) { it.toByte() }
        val clientNonce = ByteArray(16) { (it + 16).toByte() }
        val deviceNonce = ByteArray(16) { (it + 32).toByte() }

        val actual = Tuya35Protocol.deriveSessionKey(key, clientNonce, deviceNonce)

        assertArrayEquals(hex("f41e339f3f7f86df27ed6dc5f717db0e"), actual)
    }

    @Test
    fun statusFrameRoundTripsAndUses6699HeaderLayout() {
        val key = ByteArray(16) { (it + 1).toByte() }
        val iv = ByteArray(12) { it.toByte() }
        val json = """{"dps":{"1":true,"2":128}}""".toByteArray(Charsets.UTF_8)

        val encoded = Tuya35Protocol.encodeFrame(
            key = key,
            sequence = 0x01020304,
            command = 0x10,
            payload = json,
            retcode = 0,
            iv = iv
        )

        val header = ByteBuffer.wrap(encoded, 0, 18).order(ByteOrder.BIG_ENDIAN)
        assertEquals(0x00006699, header.int)
        assertEquals(0, header.short.toInt())
        assertEquals(0x01020304L, header.int.toLong() and 0xFFFF_FFFFL)
        assertEquals(0x10, header.int)
        assertEquals(12 + 4 + json.size + 16, header.int)
        assertEquals(encoded.size, 18 + (12 + 4 + json.size + 16) + 4)

        val decoded = Tuya35Protocol.decodeFrame(encoded, key, hasRetcode = true)
        assertEquals(0x01020304L, decoded.sequence)
        assertEquals(0x10, decoded.command)
        assertEquals(0, decoded.retcode)
        assertArrayEquals(json, decoded.payload)
    }

    @Test
    fun queryCommandDoesNotReceiveVersionHeader() {
        val key = ByteArray(16) { 7 }
        val payload = "{}".toByteArray(Charsets.UTF_8)
        val encoded = Tuya35Protocol.encodeFrame(
            key = key,
            sequence = 1,
            command = 0x10,
            payload = payload,
            retcode = 0,
            iv = ByteArray(12)
        )

        val decoded = Tuya35Protocol.decodeFrame(encoded, key, hasRetcode = true)

        assertArrayEquals(payload, decoded.payload)
    }

    @Test
    fun controlCommandReceivesEncryptedVersionHeader() {
        val key = ByteArray(16) { 9 }
        val payload = """{"dps":{"1":true}}""".toByteArray(Charsets.UTF_8)
        val encoded = Tuya35Protocol.encodeFrame(
            key = key,
            sequence = 2,
            command = 0x0D,
            payload = payload,
            retcode = 0,
            iv = ByteArray(12) { 3 }
        )

        val decoded = Tuya35Protocol.decodeFrame(encoded, key, hasRetcode = true)

        assertArrayEquals("3.5".toByteArray() + ByteArray(12) + payload, decoded.payload)
        assertArrayEquals(payload, Tuya35Protocol.stripVersionHeader(decoded.payload))
    }

    @Test
    fun changedAuthenticationTagIsRejected() {
        val key = ByteArray(16) { 5 }
        val encoded = Tuya35Protocol.encodeFrame(
            key = key,
            sequence = 3,
            command = 0x10,
            payload = "{}".toByteArray(),
            retcode = 0,
            iv = ByteArray(12) { 1 }
        )
        encoded[encoded.lastIndex - 5] = (encoded[encoded.lastIndex - 5].toInt() xor 0x01).toByte()

        assertThrows(Exception::class.java) {
            Tuya35Protocol.decodeFrame(encoded, key, hasRetcode = true)
        }
    }

    @Test
    fun readFrameAcceptsTcpInputDeliveredInSmallChunks() {
        val key = ByteArray(16) { 11 }
        val payload = """{"dps":{"1":false}}""".toByteArray(Charsets.UTF_8)
        val encoded = Tuya35Protocol.encodeFrame(
            key = key,
            sequence = 4,
            command = 0x10,
            payload = payload,
            retcode = 0,
            iv = ByteArray(12) { 2 }
        )
        val chunkedInput = object : ByteArrayInputStream(encoded) {
            override fun read(target: ByteArray, offset: Int, length: Int): Int =
                super.read(target, offset, minOf(length, 3))
        }

        val decoded = Tuya35Protocol.readFrame(chunkedInput, key)

        assertEquals(0x10, decoded.command)
        assertArrayEquals(payload, decoded.payload)
    }

    private fun hex(value: String): ByteArray =
        value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
