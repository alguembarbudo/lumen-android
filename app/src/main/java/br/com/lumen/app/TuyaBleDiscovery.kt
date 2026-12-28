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
import java.util.concurrent.atomic.AtomicBoolean

data class TuyaBleDevice(
    val address: String,
    val name: String?,
    val rssi: Int,
    val fd50Advertised: Boolean,
    val tuyaManufacturerData: Boolean,
    val serviceUuids: List<String>
)

class TuyaBleScanHandle internal constructor(
    private val stopAction: () -> Unit
) {
    fun stop() = stopAction()
}

/**
 * Passive BLE diagnostic scan. It records all visible advertisements, then
 * marks FD50 service UUID and Tuya company-ID (0x07D0) evidence separately.
 * It never connects, pairs, or sends Wi-Fi credentials.
 */
object TuyaBleDiscovery {
    const val SERVICE_UUID_TEXT = "0000fd50-0000-1000-8000-00805f9b34fb"
    private val serviceUuid = ParcelUuid.fromString(SERVICE_UUID_TEXT)
    private const val TUYA_COMPANY_ID = 0x07D0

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
            } catch (_: IllegalStateException) {
            }
            if (notifyCompletion) onCompleted(devices.values.sortedByDescending { it.rssi })
        }

        callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val record = result.scanRecord ?: return
                val advertisedServices = record.serviceUuids.orEmpty()
                val serviceData = record.serviceData.orEmpty()
                val fd50InServiceData = serviceData.keys.any { it.uuid == serviceUuid.uuid }
                val fd50Advertised = serviceUuid in advertisedServices || fd50InServiceData
                val tuyaManufacturerData = record.manufacturerSpecificData.indexOfKey(TUYA_COMPANY_ID) >= 0

                val address = try {
                    result.device.address
                } catch (_: SecurityException) {
                    return
                }
                val name = try {
                    record.deviceName ?: result.device.name
                } catch (_: SecurityException) {
                    record.deviceName
                }

                devices[address] = TuyaBleDevice(
                    address = address,
                    name = name,
                    rssi = result.rssi,
                    fd50Advertised = fd50Advertised,
                    tuyaManufacturerData = tuyaManufacturerData,
                    serviceUuids = advertisedServices.map { it.uuid.toString() }
                )
                onDevicesUpdated(devices.values.sortedByDescending { it.rssi })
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
