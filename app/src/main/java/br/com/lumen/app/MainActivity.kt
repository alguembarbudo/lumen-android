package br.com.lumen.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
                "Pareamento independente do Elgin Smart (EZ/BLE/AP) ainda está em pesquisa. Esta versão exige uma lâmpada já conectada ao Wi-Fi e uma Local Key válida.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
