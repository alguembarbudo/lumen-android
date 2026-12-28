package br.com.lumen.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Minimal Tuya 3.5 TCP client. Adapted from protocol research/TinyTuya; see THIRD_PARTY_NOTICES. */
class TuyaLanClient(private val deviceId: String, localKey: String) {
    private val key = localKey.toByteArray(Charsets.ISO_8859_1)
    private var sequence = 1

    suspend fun status(ip: String): String = withContext(Dispatchers.IO) {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(ip, 6668), 4000)
            socket.soTimeout = 5000
            val input = socket.getInputStream()
            val output = socket.getOutputStream()
            val localNonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
            output.write(frame(key, sequence++, 3, localNonce)); output.flush()
            val reply = readFrame(input, key)
            require(reply.cmd == 4 && reply.payload.size >= 48) { "Resposta de negociação inválida (cmd ${reply.cmd})" }
            val remoteNonce = reply.payload.copyOfRange(0, 16)
            require(hmac(key, localNonce).contentEquals(reply.payload.copyOfRange(16, 48))) { "Local Key rejeitada" }
            output.write(frame(key, sequence++, 5, hmac(key, remoteNonce))); output.flush()
            val sessionKey = encrypt(key, localNonce.copyOfRange(0,12), xor(localNonce, remoteNonce), null).copyOfRange(12,28)
            output.write(frame(sessionKey, sequence++, 0x10, "{}".toByteArray())); output.flush()
            val result = readFrame(input, sessionKey)
            val text = stripV35(result.payload).toString(Charsets.UTF_8).trim()
            val json = JSONObject(text)
            val dps = json.optJSONObject("dps") ?: json.optJSONObject("data")?.optJSONObject("dps")
            require(dps != null) { "Resposta recebida, mas sem datapoints: $text" }
            "Conectado • status recebido\n" + dps.toString(2)
        }
    }

    private data class Message(val cmd: Int, val payload: ByteArray)
    private fun frame(k: ByteArray, seq: Int, cmd: Int, payload: ByteArray): ByteArray {
        val body = if (cmd in setOf(3,4,5,0x10,9)) payload else "3.5".toByteArray() + ByteArray(12) + payload
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val length = 12 + body.size + 16
        val header = ByteBuffer.allocate(18).putInt(0x6699).putShort(0).putInt(seq).putInt(cmd).putInt(length).array()
        return header + encrypt(k,iv,body,header.copyOfRange(4,18)) + ByteBuffer.allocate(4).putInt(0x9966).array()
    }
    private fun readFrame(input: java.io.InputStream, k: ByteArray): Message {
        val header = readFully(input,18)
        val h = ByteBuffer.wrap(header); require(h.int == 0x6699); h.short
        val seq=h.int; val cmd=h.int; val len=h.int
        require(len in 28..65536) { "Frame Tuya inválido" }
        val body=readFully(input,len); val suffix=ByteBuffer.wrap(readFully(input,4)).int
        require(suffix==0x9966) { "Fim de frame inválido" }
        val plain=decrypt(k,body.copyOfRange(0,12),body.copyOfRange(12,body.size),header.copyOfRange(4,18))
        val payload=if(plain.size>=4) plain.copyOfRange(4,plain.size) else plain
        return Message(cmd,payload)
    }
    private fun readFully(input: java.io.InputStream,n:Int):ByteArray {
        val out=ByteArray(n); var offset=0
        while(offset<n) { val got=input.read(out,offset,n-offset); if(got<0) error("Conexão fechada"); offset+=got }
        return out
    }
    private fun stripV35(p:ByteArray)=if(p.size>=15 && p.copyOfRange(0,3).contentEquals("3.5".toByteArray())) p.copyOfRange(15,p.size) else p
    private fun xor(a:ByteArray,b:ByteArray)=ByteArray(16){(a[it].toInt() xor b[it].toInt()).toByte()}
    private fun hmac(k:ByteArray,data:ByteArray)=Mac.getInstance("HmacSHA256").run{init(SecretKeySpec(k,"HmacSHA256"));doFinal(data)}
    private fun encrypt(k:ByteArray,iv:ByteArray,data:ByteArray,aad:ByteArray?):ByteArray {
        val c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,SecretKeySpec(k,"AES"),GCMParameterSpec(128,iv)); if(aad!=null)c.updateAAD(aad); return iv+c.doFinal(data)
    }
    private fun decrypt(k:ByteArray,iv:ByteArray,data:ByteArray,aad:ByteArray?):ByteArray {
        val c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE,SecretKeySpec(k,"AES"),GCMParameterSpec(128,iv)); if(aad!=null)c.updateAAD(aad); return c.doFinal(data)
    }
}
