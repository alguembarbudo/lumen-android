package br.com.lumen.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LumenScreen() }
    }
}

@Composable
private fun LumenScreen() {
    val context = LocalContext.current
    val store = remember(context) { SecureDeviceStore(context) }
    val scope = rememberCoroutineScope()

    var ip by remember { mutableStateOf("") }
    var deviceId by remember { mutableStateOf("") }
    var localKey by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Configure a lâmpada para consultar o status pela rede local.") }
    var busy by remember { mutableStateOf(false) }
    var hasSavedProfile by remember { mutableStateOf(false) }

    var bleDevices by remember { mutableStateOf(emptyList<TuyaBleDevice>()) }
    var bleStatus by remember {
        mutableStateOf("Busca passiva: procura o serviço BLE Tuya sem conectar nem enviar dados.")
    }
    var bleScanning by remember { mutableStateOf(false) }
    var scanHandle by remember { mutableStateOf<TuyaBleScanHandle?>(null) }

    val requiredBlePermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun startBleScan() {
        if (bleScanning) return
        bleDevices = emptyList()
        bleScanning = true
        bleStatus = "Procurando dispositivos Tuya BLE por 10 segundos…"
        scanHandle = try {
            TuyaBleDiscovery.start(
                context = context,
                durationMillis = 10_000,
                onDevicesUpdated = { found -> bleDevices = found },
                onCompleted = { found ->
                    bleDevices = found
                    bleScanning = false
                    scanHandle = null
                    bleStatus = if (found.isEmpty()) {
                        "Nenhum dispositivo anunciou o serviço Tuya FD50 durante a busca."
                    } else {
                        "Encontrado(s) ${found.size} dispositivo(s) anunciando FD50. Ainda falta validar GATT e a variante de firmware."
                    }
                },
                onError = { message ->
                    bleScanning = false
                    scanHandle = null
                    bleStatus = message
                }
            )
        } catch (error: Exception) {
            bleScanning = false
            bleStatus = error.message ?: "Não foi possível iniciar a busca BLE."
            null
        }
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val allGranted = requiredBlePermissions.all { permission ->
            context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) {
            startBleScan()
        } else {
            bleStatus = "Permissão Bluetooth negada. A busca não foi iniciada."
        }
    }

    DisposableEffect(scanHandle) {
        onDispose { scanHandle?.stop() }
    }

    LaunchedEffect(store) {
        try {
            val saved = store.load()
            if (saved != null) {
                ip = saved.ip
                deviceId = saved.deviceId
                localKey = saved.localKey
                hasSavedProfile = true
                status = "Perfil protegido carregado deste aparelho."
            }
        } catch (_: Exception) {
            status = "Não foi possível abrir o perfil protegido. Salve a configuração novamente."
        }
    }

    val validProfile = ip.isNotBlank() && deviceId.isNotBlank() && localKey.length == 16

    MaterialTheme {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Lumen", style = MaterialTheme.typography.headlineLarge)
            Text("Luz inteligente. Sem bloatware.", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Controle local para lâmpadas compatíveis com Tuya. Sem conta ou nuvem para os comandos cotidianos.",
                style = MaterialTheme.typography.bodyMedium
            )

            HorizontalDivider()
            Text("Descoberta do serviço BLE Tuya", style = MaterialTheme.typography.titleMedium)
            Text(
                "A busca procura anúncios com o serviço Tuya FD50. Isso ainda não comprova suporte ao protocolo Wi-Fi/BLE de provisionamento. É uma detecção passiva: não conecta, não altera a lâmpada e não envia a senha do Wi-Fi.",
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                enabled = !bleScanning,
                onClick = {
                    val missing = requiredBlePermissions.filter { permission ->
                        context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED
                    }
                    if (missing.isEmpty()) {
                        startBleScan()
                    } else {
                        blePermissionLauncher.launch(missing.toTypedArray())
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (bleScanning) "Procurando…" else "Procurar serviço Tuya FD50 (10 s)")
            }
            Text(bleStatus, style = MaterialTheme.typography.bodyMedium)
            bleDevices.forEach { device ->
                Text(
                    "${device.name ?: "Dispositivo BLE"} • RSSI ${device.rssi} dBm",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            HorizontalDivider()
            Text("Controle local por Wi-Fi", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = ip,
                onValueChange = { ip = it },
                label = { Text("IP da lâmpada") },
                placeholder = { Text("Ex.: 192.168.1.50") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = deviceId,
                onValueChange = { deviceId = it },
                label = { Text("Device ID Tuya") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = localKey,
                onValueChange = { localKey = it },
                label = { Text("Local Key (16 caracteres)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                enabled = !busy && validProfile,
                onClick = {
                    try {
                        store.save(DeviceConfiguration(ip, deviceId, localKey))
                        hasSavedProfile = true
                        status = "Configuração salva criptografada com uma chave do Android Keystore."
                    } catch (error: Exception) {
                        status = error.message ?: "Não foi possível salvar a configuração."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Salvar configuração com segurança")
            }

            Button(
                enabled = !busy && validProfile,
                onClick = {
                    busy = true
                    status = "Conectando à lâmpada pela rede local…"
                    scope.launch {
                        status = try {
                            TuyaLanClient(deviceId, localKey).status(ip)
                        } catch (error: Exception) {
                            "Falha no controle local: ${error.message ?: error.javaClass.simpleName}"
                        }
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (busy) "Conectando…" else "Conectar e ler status")
            }

            if (hasSavedProfile) {
                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        try {
                            store.clear()
                            ip = ""
                            deviceId = ""
                            localKey = ""
                            hasSavedProfile = false
                            status = "Perfil removido deste aparelho."
                        } catch (error: Exception) {
                            status = error.message ?: "Não foi possível remover o perfil."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Esquecer lâmpada e apagar credenciais")
                }
                Text(
                    "As credenciais salvas ficam criptografadas localmente; a chave de proteção é mantida pelo Android Keystore.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            HorizontalDivider()
            Text(status, style = MaterialTheme.typography.bodyMedium)
            Text(
                "RGB, brilho e branco quente/frio serão habilitados depois de identificarmos os datapoints reais do firmware.",
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                "Provisionamento BLE/EZ/AP ainda não está habilitado. Detectar FD50 não confirma compatibilidade nem configura ou reseta a lâmpada.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
