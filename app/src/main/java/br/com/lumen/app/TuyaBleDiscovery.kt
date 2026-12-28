package br.com.lumen.app

import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class TuyaBleDevice(
    val address: String,
    val name: String?,
    val rssi: Int
)

class TuyaBleScanHandle internal constructor(
    private val stopAction: () -> Unit
) {
    fun stop() = stopAction()
}

/**
 * Passive-only discovery for Tuya's FD50 BLE service. Finding this service
 * does not, by itself, prove that a device supports Wi-Fi provisioning.
 *
 * This scanner does not connect, pair, or transmit Wi-Fi credentials. A match
 * only proves that an advertisement exposes the expected service UUID; it
 * does not prove the device supports the full provisioning protocol.
 */
object TuyaBleDiscovery {
    const val SERVICE_UUID_TEXT = "0000fd50-0000-1000-8000-00805f9b34fb"
    private val serviceUuid = ParcelUuid.fromString(SERVICE_UUID_TEXT)

    fun start(
        context: Context,
        durationMillis: Long = 10_000,
        onDevicesUpdated: (List<TuyaBleDevice>) -> Unit,
        onCompleted: (List<TuyaBleDevice>) -> Unit,
        onError: (String) -> Unit
    ): TuyaBleScanHandle {
        require(durationMillis in 1_000..30_000) {
            "A duração da busca BLE deve ficar entre 1 e 30 segundos."
        }

        val manager = context.getSystemService(BluetoothManager::class.java)
            ?: throw IllegalStateException("Este aparelho não disponibiliza Bluetooth.")
        val adapter = manager.adapter
            ?: throw IllegalStateException("Este aparelho não disponibiliza Bluetooth.")
        check(adapter.isEnabled) { "Ative o Bluetooth para procurar a lâmpada." }

        val scanner: BluetoothLeScanner = adapter.bluetoothLeScanner
            ?: throw IllegalStateException("O scanner Bluetooth LE não está disponível.")

        val devices = linkedMapOf<String, TuyaBleDevice>()
        val stopped = AtomicBoolean(false)
        val handler = Handler(Looper.getMainLooper())

        lateinit var callback: ScanCallback
        lateinit var timeout: Runnable

        fun stopScan(notifyCompletion: Boolean) {
            if (!stopped.compareAndSet(false, true)) return
            handler.removeCallbacks(timeout)
            try {
                scanner.stopScan(callback)
            } catch (_: SecurityException) {
                // Permission may have been revoked while the scan was active.
            } catch (_: IllegalStateException) {
                // Bluetooth service may have shut down during the scan.
            }
            if (notifyCompletion) onCompleted(devices.values.toList())
        }

        callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val advertisedServices = result.scanRecord?.serviceUuids.orEmpty()
                if (serviceUuid !in advertisedServices) return

                val address = try {
                    result.device.address
                } catch (_: SecurityException) {
                    return
                }
                val name = try {
                    result.scanRecord?.deviceName ?: result.device.name
                } catch (_: SecurityException) {
                    result.scanRecord?.deviceName
                }

                devices[address] = TuyaBleDevice(
                    address = address,
                    name = name,
                    rssi = result.rssi
                )
                onDevicesUpdated(devices.values.toList())
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, it) }
            }

            override fun onScanFailed(errorCode: Int) {
                if (!stopped.compareAndSet(false, true)) return
                handler.removeCallbacks(timeout)
                onError("Falha na busca BLE (código $errorCode).")
            }
        }

        timeout = Runnable { stopScan(notifyCompletion = true) }

        try {
            scanner.startScan(
                null,
                ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0)
                    .build(),
                callback
            )
            handler.postDelayed(timeout, durationMillis)
        } catch (error: SecurityException) {
            stopped.set(true)
            throw IllegalStateException("Permissão Bluetooth não concedida.", error)
        } catch (error: Exception) {
            stopped.set(true)
            throw IllegalStateException(
                error.message ?: "Não foi possível iniciar a busca BLE.",
                error
            )
        }

        return TuyaBleScanHandle { stopScan(notifyCompletion = true) }
    }
}
