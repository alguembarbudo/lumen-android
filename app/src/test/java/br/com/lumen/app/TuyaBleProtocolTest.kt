package br.com.lumen.app

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class TuyaBleProtocolTest {
    @Test
    fun crc16ModbusMatchesStandardCheckValue() {
        assertEquals(0x4B37, TuyaBleProtocol.crc16Modbus("123456789".toByteArray()))
    }

    @Test
    fun frameRoundTripsWithExpectedHeaderAndCrc() {
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        val encoded = TuyaBleProtocol.encodeFrame(
            command = TuyaBleProtocol.COMMAND_WIFI_CONFIG,
            sequence = 0x1234,
            payload = payload
        )

        assertArrayEquals(byteArrayOf(0x55, 0xAA.toByte(), 0x04, 0x01, 0x12, 0x34, 0, 5), encoded.copyOfRange(0, 8))
        val decoded = TuyaBleProtocol.decodeFrame(encoded)
        assertEquals(4, decoded.version)
        assertEquals(TuyaBleProtocol.COMMAND_WIFI_CONFIG, decoded.command)
        assertEquals(0x1234, decoded.sequence)
        assertArrayEquals(payload, decoded.payload)
    }

    @Test
    fun frameRejectsBadMagicAndCorruptCrc() {
        val valid = TuyaBleProtocol.encodeFrame(1, 2, byteArrayOf(7, 8, 9))
        val badMagic = valid.copyOf().also { it[0] = 0 }
        val badCrc = valid.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 0x01).toByte() }

        assertThrows(IllegalArgumentException::class.java) { TuyaBleProtocol.decodeFrame(badMagic) }
        assertThrows(IllegalArgumentException::class.java) { TuyaBleProtocol.decodeFrame(badCrc) }
    }

    @Test
    fun frameRejectsTruncationAndOversizedPayload() {
        assertThrows(IllegalArgumentException::class.java) {
            TuyaBleProtocol.decodeFrame(byteArrayOf(0x55, 0xAA.toByte(), 4, 0, 0, 0, 0, 1, 0, 0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            TuyaBleProtocol.encodeFrame(1, 0, ByteArray(513))
        }
    }

    @Test
    fun chunkingKeepsEveryBleWriteWithinTwentyBytesAndReassembles() {
        val frame = TuyaBleProtocol.encodeFrame(1, 7, ByteArray(247) { it.toByte() })
        val chunks = TuyaBleProtocol.chunkFrame(frame)

        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.size <= 20 })
        assertArrayEquals(frame, TuyaBleProtocol.reassembleChunks(chunks))
        assertArrayEquals(frame, TuyaBleProtocol.reassembleChunks(chunks.reversed()))
    }

    @Test
    fun reassemblyRejectsMissingDuplicateAndInconsistentChunks() {
        val frame = TuyaBleProtocol.encodeFrame(1, 7, ByteArray(80) { it.toByte() })
        val chunks = TuyaBleProtocol.chunkFrame(frame)

        assertThrows(IllegalArgumentException::class.java) {
            TuyaBleProtocol.reassembleChunks(chunks.dropLast(1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            TuyaBleProtocol.reassembleChunks(chunks + chunks.last())
        }
        val badTotal = chunks.mapIndexed { index, bytes ->
            if (index == 1) bytes.copyOf().also { it[1] = (it[1] + 1).toByte() } else bytes
        }
        assertThrows(IllegalArgumentException::class.java) {
            TuyaBleProtocol.reassembleChunks(badTotal)
        }
    }

    @Test
    fun bleSessionKeyIsXorOfSixteenByteNonces() {
        val controller = ByteArray(16) { 0xAA.toByte() }
        val device = ByteArray(16) { 0x55.toByte() }
        val expected = ByteArray(16) { 0xFF.toByte() }

        assertArrayEquals(expected, TuyaBleProtocol.deriveSessionKey(controller, device))
        assertThrows(IllegalArgumentException::class.java) {
            TuyaBleProtocol.deriveSessionKey(byteArrayOf(1), device)
        }
    }

    @Test
    fun handshakeFrameCarriesClientNonceAndIsChunked() {
        val nonce = ByteArray(16) { it.toByte() }

        val encoded = TuyaBleProtocol.reassembleChunks(
            TuyaBleProtocol.buildHandshakeChunks(nonce)
        )
        val frame = TuyaBleProtocol.decodeFrame(encoded)

        assertEquals(TuyaBleProtocol.COMMAND_HANDSHAKE, frame.command)
        assertEquals(0, frame.sequence)
        assertArrayEquals(nonce, frame.payload)
    }

    @Test
    fun wifiConfigFrameIsEncryptedAndContainsExpectedProvisioningFields() {
        val sessionKey = ByteArray(16) { it.toByte() }
        val token = "0123456789abcdef0123456789abcdef"
        val chunks = TuyaBleProtocol.buildWifiConfigChunks(
            ssid = "LumenTestWiFi",
            password = "synthetic-password",
            activatorUrl = "http://192.0.2.10:8099",
            sessionKey = sessionKey,
            token = token
        )
        val frame = TuyaBleProtocol.decodeFrame(TuyaBleProtocol.reassembleChunks(chunks))

        assertEquals(TuyaBleProtocol.COMMAND_WIFI_CONFIG, frame.command)
        assertEquals(1, frame.sequence)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(sessionKey, "AES"))
        val decodedJson = JSONObject(String(cipher.doFinal(frame.payload), Charsets.UTF_8))
        assertEquals("LumenTestWiFi", decodedJson.getString("s"))
        assertEquals("synthetic-password", decodedJson.getString("p"))
        assertEquals(token, decodedJson.getString("t"))
        assertEquals("az", decodedJson.getString("r"))
        assertEquals("http://192.0.2.10:8099", decodedJson.getString("activator"))
    }

    @Test
    fun generatedProvisioningTokenIsThirtyTwoLowercaseHexCharacters() {
        repeat(10) {
            assertTrue(TuyaBleProtocol.newToken().matches(Regex("^[0-9a-f]{32}$")))
        }
    }
}
