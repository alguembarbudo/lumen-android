package br.com.lumen.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Tuya LAN protocol 3.5 status client.
 * Wire-format behavior is cross-checked against TinyTuya's protocol reference.
 * This client deliberately supports status reads only until the target bulb's
 * datapoint schema has been observed and confirmed.
 */
class TuyaLanClient(private val deviceId: String, localKey: String, private val port: Int = PORT) {
    private val key = localKey.toByteArray(Charsets.ISO_8859_1)

    init {
        require(deviceId.isNotBlank()) { "Informe o Device ID." }
        require(localKey.length == 16 && key.size == 16) {
            "A Local Key Tuya deve ter 16 caracteres."
        }
    }

    suspend fun status(ip: String): String = withContext(Dispatchers.IO) {
        require(ip.isNotBlank()) { "Informe o IP da lâmpada." }

        Socket().use { socket ->
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(ip.trim(), port), CONNECT_TIMEOUT_MS)
            socket.soTimeout = READ_TIMEOUT_MS

            val input = socket.getInputStream()
            val output = socket.getOutputStream()
            var sequence = 1L

            val clientNonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
            output.write(Tuya35Protocol.encodeFrame(key, sequence++, CMD_SESS_KEY_NEG_START, clientNonce))
            output.flush()

            val negotiation = Tuya35Protocol.readFrame(input, key)
            require(negotiation.command == CMD_SESS_KEY_NEG_RESP) {
                "A lâmpada respondeu com um comando inesperado durante a negociação."
            }
            require(negotiation.retcode == 0) {
                "A lâmpada recusou a negociação (código ${negotiation.retcode})."
            }
            require(negotiation.payload.size >= 48) {
                "Resposta de negociação incompleta."
            }

            val deviceNonce = negotiation.payload.copyOfRange(0, 16)
            val expectedHmac = Tuya35Protocol.hmacSha256(key, clientNonce)
            val receivedHmac = negotiation.payload.copyOfRange(16, 48)
            require(MessageDigest.isEqual(expectedHmac, receivedHmac)) {
                "A Local Key não foi aceita pela lâmpada."
            }

            val finish = Tuya35Protocol.hmacSha256(key, deviceNonce)
            output.write(Tuya35Protocol.encodeFrame(key, sequence++, CMD_SESS_KEY_NEG_FINISH, finish))
            output.flush()
            val sessionKey = Tuya35Protocol.deriveSessionKey(key, clientNonce, deviceNonce)

            output.write(
                Tuya35Protocol.encodeFrame(
                    sessionKey,
                    sequence,
                    CMD_DP_QUERY_NEW,
                    "{}".toByteArray(Charsets.UTF_8)
                )
            )
            output.flush()

            val response = Tuya35Protocol.readFrame(input, sessionKey)
            require(response.command == CMD_DP_QUERY_NEW || response.command == CMD_STATUS) {
                "A lâmpada respondeu com um comando inesperado (${response.command})."
            }
            require(response.retcode == 0) {
                "A leitura de status foi recusada pelo dispositivo (código ${response.retcode})."
            }

            val jsonBytes = Tuya35Protocol.stripVersionHeader(response.payload)
            val jsonText = jsonBytes.toString(Charsets.UTF_8).trim()
            val json = try {
                JSONObject(jsonText)
            } catch (_: Exception) {
                throw IllegalStateException("A resposta da lâmpada não contém JSON Tuya válido.")
            }
            val dps = json.optJSONObject("dps")
                ?: json.optJSONObject("data")?.optJSONObject("dps")
            require(dps != null) {
                "Resposta recebida, mas sem datapoints reconhecíveis. O firmware pode usar outro formato."
            }

            "Conectado • status recebido\n" + dps.toString(2)
        }
    }

    private companion object {
        const val PORT = 6668
        const val CONNECT_TIMEOUT_MS = 4_000
        const val READ_TIMEOUT_MS = 5_000
        const val CMD_SESS_KEY_NEG_START = 0x03
        const val CMD_SESS_KEY_NEG_RESP = 0x04
        const val CMD_SESS_KEY_NEG_FINISH = 0x05
        const val CMD_STATUS = 0x08
        const val CMD_DP_QUERY_NEW = 0x10
    }
}

internal object Tuya35Protocol {
    private const val PREFIX = 0x00006699
    private const val SUFFIX = 0x00009966
    private const val HEADER_SIZE = 18
    private const val FOOTER_SIZE = 4
    private const val IV_SIZE = 12
    private const val TAG_SIZE = 16
    private const val MAX_FRAME_LENGTH = 65_536

    private val versionHeader = "3.5".toByteArray(Charsets.US_ASCII) + ByteArray(12)
    private val noVersionHeaderCommands = setOf(
        0x03, 0x04, 0x05, 0x09, 0x0A, 0x10, 0x12, 0x40
    )

    internal data class Frame(
        val sequence: Long,
        val command: Int,
        val retcode: Int?,
        val payload: ByteArray
    )

    internal fun encodeFrame(
        key: ByteArray,
        sequence: Long,
        command: Int,
        payload: ByteArray,
        retcode: Int? = null,
        iv: ByteArray = ByteArray(IV_SIZE).also { SecureRandom().nextBytes(it) }
    ): ByteArray {
        require(key.size == 16) { "Tuya AES key must be 16 bytes." }
        require(sequence in 0..0xFFFF_FFFFL) { "Tuya sequence is out of range." }
        require(iv.size == IV_SIZE) { "Tuya 3.5 IV must be 12 bytes." }

        val withVersionHeader = if (command in noVersionHeaderCommands) {
            payload
        } else {
            versionHeader + payload
        }
        val plaintext = if (retcode == null) {
            withVersionHeader
        } else {
            ByteBuffer.allocate(4 + withVersionHeader.size)
                .order(ByteOrder.BIG_ENDIAN)
                .putInt(retcode)
                .put(withVersionHeader)
                .array()
        }

        val encryptedLength = IV_SIZE + plaintext.size + TAG_SIZE
        val header = ByteBuffer.allocate(HEADER_SIZE)
            .order(ByteOrder.BIG_ENDIAN)
            .putInt(PREFIX)
            .putShort(0.toShort())
            .putInt(sequence.toInt())
            .putInt(command)
            .putInt(encryptedLength)
            .array()

        val ciphertextAndTag = encryptGcm(key, iv, plaintext, header.copyOfRange(4, HEADER_SIZE))
        return header + iv + ciphertextAndTag +
            ByteBuffer.allocate(FOOTER_SIZE).order(ByteOrder.BIG_ENDIAN).putInt(SUFFIX).array()
    }

    internal fun readFrame(input: InputStream, key: ByteArray, hasRetcode: Boolean = true): Frame {
        val header = readExactly(input, HEADER_SIZE)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        require(buffer.int == PREFIX) { "Cabeçalho Tuya 3.5 inválido." }
        buffer.short
        val length = buffer.getInt(14)
        require(length in (IV_SIZE + TAG_SIZE)..MAX_FRAME_LENGTH) {
            "Comprimento de frame Tuya inválido."
        }
        val rest = readExactly(input, length + FOOTER_SIZE)
        return decodeFrame(header + rest, key, hasRetcode = hasRetcode)
    }

    internal fun decodeFrame(frame: ByteArray, key: ByteArray, hasRetcode: Boolean): Frame {
        require(key.size == 16) { "Tuya AES key must be 16 bytes." }
        require(frame.size >= HEADER_SIZE + IV_SIZE + TAG_SIZE + FOOTER_SIZE) {
            "Frame Tuya incompleto."
        }

        val header = frame.copyOfRange(0, HEADER_SIZE)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        require(buffer.int == PREFIX) { "Cabeçalho Tuya 3.5 inválido." }
        buffer.short
        val sequence = buffer.int.toLong() and 0xFFFF_FFFFL
        val command = buffer.int
        val length = buffer.int
        require(length in (IV_SIZE + TAG_SIZE)..MAX_FRAME_LENGTH) {
            "Comprimento de frame Tuya inválido."
        }
        require(frame.size == HEADER_SIZE + length + FOOTER_SIZE) {
            "Tamanho declarado do frame Tuya não corresponde aos bytes recebidos."
        }
        val footer = ByteBuffer.wrap(frame, HEADER_SIZE + length, FOOTER_SIZE)
            .order(ByteOrder.BIG_ENDIAN).int
        require(footer == SUFFIX) { "Final do frame Tuya inválido." }

        val iv = frame.copyOfRange(HEADER_SIZE, HEADER_SIZE + IV_SIZE)
        val ciphertextAndTag = frame.copyOfRange(HEADER_SIZE + IV_SIZE, HEADER_SIZE + length)
        val plaintext = decryptGcm(key, iv, ciphertextAndTag, header.copyOfRange(4, HEADER_SIZE))

        val retcode: Int?
        val payload: ByteArray
        if (hasRetcode) {
            require(plaintext.size >= 4) { "Frame Tuya sem código de retorno." }
            retcode = ByteBuffer.wrap(plaintext, 0, 4).order(ByteOrder.BIG_ENDIAN).int
            payload = plaintext.copyOfRange(4, plaintext.size)
        } else {
            retcode = null
            payload = plaintext
        }
        return Frame(sequence, command, retcode, payload)
    }

    internal fun deriveSessionKey(key: ByteArray, clientNonce: ByteArray, deviceNonce: ByteArray): ByteArray {
        require(key.size == 16 && clientNonce.size == 16 && deviceNonce.size == 16) {
            "Parâmetros inválidos para derivação da sessão Tuya."
        }
        val mixed = ByteArray(16) {
            (clientNonce[it].toInt() xor deviceNonce[it].toInt()).toByte()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(128, clientNonce.copyOfRange(0, IV_SIZE))
        )
        // TinyTuya slices bytes [12, 28) from IV || ciphertext || tag: the 16-byte ciphertext.
        return cipher.doFinal(mixed).copyOfRange(0, 16)
    }

    internal fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data)
        }

    internal fun stripVersionHeader(payload: ByteArray): ByteArray =
        if (payload.size >= 15 && payload.copyOfRange(0, 3).contentEquals("3.5".toByteArray())) {
            payload.copyOfRange(15, payload.size)
        } else {
            payload
        }

    internal fun encryptGcm(key: ByteArray, iv: ByteArray, plaintext: ByteArray, aad: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(plaintext)
    }

    internal fun decryptGcm(key: ByteArray, iv: ByteArray, ciphertextAndTag: ByteArray, aad: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(ciphertextAndTag)
    }

    private fun readExactly(input: InputStream, length: Int): ByteArray {
        val output = ByteArrayOutputStream(length)
        val buffer = ByteArray(minOf(4_096, length))
        var remaining = length
        while (remaining > 0) {
            val count = input.read(buffer, 0, minOf(buffer.size, remaining))
            if (count < 0) throw IllegalStateException("A lâmpada encerrou a conexão.")
            if (count == 0) continue
            output.write(buffer, 0, count)
            remaining -= count
        }
        return output.toByteArray()
    }
}
