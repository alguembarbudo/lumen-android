package br.com.lumen.app

import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Pure Tuya Wi-Fi/BLE provisioning codec.
 *
 * This file only encodes/decodes frames. It does not scan, connect to GATT,
 * or transmit credentials. Keep transport and activation-server work separate
 * until the actual Elgin firmware has been identified.
 */
internal object TuyaBleProtocol {
    const val SERVICE_UUID = "0000fd50-0000-1000-8000-00805f9b34fb"
    const val WRITE_CHARACTERISTIC_UUID = "00000001-0000-1001-8001-00805f9b07d0"
    const val NOTIFY_CHARACTERISTIC_UUID = "00000002-0000-1001-8001-00805f9b07d0"

    const val COMMAND_HANDSHAKE = 0x00
    const val COMMAND_WIFI_CONFIG = 0x01
    const val COMMAND_WIFI_CONFIG_RESPONSE = 0x02
    const val COMMAND_PAIR_SUCCESS = 0x04
    const val COMMAND_PAIR_FAILURE = 0x05

    private const val MAGIC_0 = 0x55
    private const val MAGIC_1 = 0xAA
    private const val VERSION = 0x04
    private const val HEADER_SIZE = 8
    private const val CRC_SIZE = 2
    private const val MAX_PAYLOAD_SIZE = 512
    private const val MAX_CHUNK_DATA = 18
    private const val MAX_CHUNKS = 255

    data class Frame(
        val version: Int,
        val command: Int,
        val sequence: Int,
        val payload: ByteArray
    )

    fun encodeFrame(
        command: Int,
        sequence: Int,
        payload: ByteArray,
        version: Int = VERSION
    ): ByteArray {
        require(command in 0..0xFF) { "Comando BLE fora do intervalo." }
        require(sequence in 0..0xFFFF) { "Sequência BLE fora do intervalo." }
        require(version in 0..0xFF) { "Versão BLE fora do intervalo." }
        require(payload.size <= MAX_PAYLOAD_SIZE) { "Payload BLE excede 512 bytes." }

        val header = ByteBuffer.allocate(HEADER_SIZE)
            .order(ByteOrder.BIG_ENDIAN)
            .put(MAGIC_0.toByte())
            .put(MAGIC_1.toByte())
            .put(version.toByte())
            .put(command.toByte())
            .putShort(sequence.toShort())
            .putShort(payload.size.toShort())
            .array()
        val body = header + payload
        val checksum = crc16Modbus(body)
        return body + byteArrayOf(
            (checksum and 0xFF).toByte(),
            ((checksum ushr 8) and 0xFF).toByte()
        )
    }

    fun decodeFrame(encoded: ByteArray): Frame {
        require(encoded.size >= HEADER_SIZE + CRC_SIZE) { "Frame BLE incompleto." }
        require((encoded[0].toInt() and 0xFF) == MAGIC_0 && (encoded[1].toInt() and 0xFF) == MAGIC_1) {
            "Magic BLE inválido."
        }

        val header = ByteBuffer.wrap(encoded, 0, HEADER_SIZE).order(ByteOrder.BIG_ENDIAN)
        header.get()
        header.get()
        val version = header.get().toInt() and 0xFF
        val command = header.get().toInt() and 0xFF
        val sequence = header.short.toInt() and 0xFFFF
        val payloadLength = header.short.toInt() and 0xFFFF
        require(payloadLength <= MAX_PAYLOAD_SIZE) { "Payload BLE excede 512 bytes." }
        val expectedSize = HEADER_SIZE + payloadLength + CRC_SIZE
        require(encoded.size == expectedSize) {
            "Comprimento BLE inválido: esperado $expectedSize, recebido ${encoded.size}."
        }

        val crcOffset = HEADER_SIZE + payloadLength
        val receivedCrc = (encoded[crcOffset].toInt() and 0xFF) or
            ((encoded[crcOffset + 1].toInt() and 0xFF) shl 8)
        val computedCrc = crc16Modbus(encoded.copyOfRange(0, crcOffset))
        require(receivedCrc == computedCrc) { "CRC BLE inválido." }

        return Frame(
            version = version,
            command = command,
            sequence = sequence,
            payload = encoded.copyOfRange(HEADER_SIZE, crcOffset)
        )
    }

    fun chunkFrame(encodedFrame: ByteArray): List<ByteArray> {
        require(encodedFrame.isNotEmpty()) { "Frame BLE vazio." }
        val parts = encodedFrame.asList().chunked(MAX_CHUNK_DATA)
        require(parts.size <= MAX_CHUNKS) { "Frame BLE exige mais de 255 fragmentos." }
        return parts.mapIndexed { index, part ->
            byteArrayOf(index.toByte(), parts.size.toByte()) + part.toByteArray()
        }
    }

    fun reassembleChunks(chunks: List<ByteArray>): ByteArray {
        require(chunks.isNotEmpty()) { "Nenhum fragmento BLE recebido." }
        require(chunks.all { it.size in 3..20 }) { "Tamanho de fragmento BLE inválido." }

        val declaredTotal = chunks.first()[1].toInt() and 0xFF
        require(declaredTotal > 0 && declaredTotal == chunks.size) {
            "Quantidade de fragmentos BLE incompleta."
        }
        require(chunks.all { (it[1].toInt() and 0xFF) == declaredTotal }) {
            "Fragmentos BLE declaram totais diferentes."
        }

        val sorted = chunks.sortedBy { it[0].toInt() and 0xFF }
        require(sorted.map { it[0].toInt() and 0xFF }.toSet().size == sorted.size) {
            "Fragmentos BLE duplicados."
        }
        sorted.forEachIndexed { index, chunk ->
            require((chunk[0].toInt() and 0xFF) == index) {
                "Sequência de fragmentos BLE incompleta no índice $index."
            }
        }
        return sorted.fold(ByteArray(0)) { result, chunk ->
            result + chunk.copyOfRange(2, chunk.size)
        }
    }

    fun crc16Modbus(data: ByteArray): Int {
        var crc = 0xFFFF
        data.forEach { byte ->
            crc = crc xor (byte.toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 1) != 0) {
                    (crc ushr 1) xor 0xA001
                } else {
                    crc ushr 1
                }
            }
        }
        return crc and 0xFFFF
    }

    fun deriveSessionKey(controllerNonce: ByteArray, deviceNonce: ByteArray): ByteArray {
        require(controllerNonce.size == 16 && deviceNonce.size == 16) {
            "Os nonces BLE devem ter 16 bytes."
        }
        return ByteArray(16) { index ->
            (controllerNonce[index].toInt() xor deviceNonce[index].toInt()).toByte()
        }
    }

    fun buildHandshakeChunks(controllerNonce: ByteArray): List<ByteArray> {
        require(controllerNonce.size == 16) { "Nonce BLE deve ter 16 bytes." }
        return chunkFrame(
            encodeFrame(
                command = COMMAND_HANDSHAKE,
                sequence = 0,
                payload = controllerNonce
            )
        )
    }

    fun buildWifiConfigChunks(
        ssid: String,
        password: String,
        activatorUrl: String,
        sessionKey: ByteArray,
        token: String = newToken(),
        sequence: Int = 1
    ): List<ByteArray> {
        require(ssid.isNotBlank()) { "Informe o nome da rede Wi-Fi." }
        require(sessionKey.size == 16) { "Chave de sessão BLE inválida." }
        require(activatorUrl.startsWith("http://") || activatorUrl.startsWith("https://")) {
            "URL de ativação inválida."
        }
        require(token.matches(Regex("^[0-9a-f]{32}$"))) { "Token de ativação inválido." }

        val payload = JSONObject()
            .put("s", ssid)
            .put("p", password)
            .put("t", token)
            .put("r", "az")
            .put("activator", activatorUrl)
            .toString()
            .toByteArray(Charsets.UTF_8)
        require(payload.size <= MAX_PAYLOAD_SIZE) { "Dados de provisionamento muito grandes." }

        val encrypted = encryptAes128EcbPkcs7(sessionKey, payload)
        val frame = encodeFrame(COMMAND_WIFI_CONFIG, sequence, encrypted)
        return chunkFrame(frame)
    }

    internal fun newToken(): String {
        val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    private fun encryptAes128EcbPkcs7(key: ByteArray, plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        return cipher.doFinal(plaintext)
    }
}
