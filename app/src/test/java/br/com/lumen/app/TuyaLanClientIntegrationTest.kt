package br.com.lumen.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicReference

class TuyaLanClientIntegrationTest {
    @Test
    fun statusReadCompletesAgainstSimulatedTuya35Device() = runBlocking {
        val localKey = "0123456789abcdef".toByteArray(Charsets.ISO_8859_1)
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).apply {
            soTimeout = 5_000
        }
        val serverFailure = AtomicReference<Throwable?>(null)

        val deviceThread = Thread {
            try {
                server.accept().use { socket ->
                    socket.soTimeout = 5_000
                    val input = socket.getInputStream()
                    val output = socket.getOutputStream()

                    // Client START contains the client nonce and no response code.
                    val start = Tuya35Protocol.readFrame(input, localKey, hasRetcode = false)
                    check(start.command == 0x03)
                    check(start.payload.size == 16)
                    val clientNonce = start.payload

                    val deviceNonce = ByteArray(16) { (it + 64).toByte() }
                    val responsePayload = deviceNonce +
                        Tuya35Protocol.hmacSha256(localKey, clientNonce)
                    output.write(
                        Tuya35Protocol.encodeFrame(
                            key = localKey,
                            sequence = 1,
                            command = 0x04,
                            payload = responsePayload,
                            retcode = 0,
                            iv = ByteArray(12) { 1 }
                        )
                    )
                    output.flush()

                    // FINISH proves possession of the Local Key.
                    val finish = Tuya35Protocol.readFrame(input, localKey, hasRetcode = false)
                    check(finish.command == 0x05)
                    check(
                        finish.payload.contentEquals(
                            Tuya35Protocol.hmacSha256(localKey, deviceNonce)
                        )
                    )

                    val sessionKey = Tuya35Protocol.deriveSessionKey(
                        localKey,
                        clientNonce,
                        deviceNonce
                    )
                    val query = Tuya35Protocol.readFrame(input, sessionKey, hasRetcode = false)
                    check(query.command == 0x10)
                    check(query.payload.contentEquals("{}".toByteArray(Charsets.UTF_8)))

                    val statusJson = """{"protocol":4,"t":1,"data":{"dps":{"20":true,"21":"white","22":850}}}"""
                    output.write(
                        Tuya35Protocol.encodeFrame(
                            key = sessionKey,
                            sequence = 2,
                            command = 0x10,
                            payload = statusJson.toByteArray(Charsets.UTF_8),
                            retcode = 0,
                            iv = ByteArray(12) { 2 }
                        )
                    )
                    output.flush()
                }
            } catch (error: Throwable) {
                serverFailure.set(error)
            } finally {
                try {
                    server.close()
                } catch (_: Exception) {
                    // The test owns the socket and closes it after the exchange.
                }
            }
        }.apply {
            name = "lumen-fake-tuya-35"
            isDaemon = true
            start()
        }

        val result = TuyaLanClient(
            deviceId = "synthetic-device-id",
            localKey = String(localKey, Charsets.ISO_8859_1),
            port = server.localPort
        ).status("127.0.0.1")

        deviceThread.join(5_000)
        assertFalse("Simulated Tuya device did not finish the exchange.", deviceThread.isAlive)
        assertNull("Simulated device failed: ${serverFailure.get()}", serverFailure.get())
        assertTrue(result.contains("20"))
        assertTrue(result.contains("true"))
        assertTrue(result.contains("22"))
    }
}
