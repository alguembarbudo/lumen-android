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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { LumenScreen() } }
}

@Composable
private fun LumenScreen() {
    var ip by remember { mutableStateOf("") }
    var deviceId by remember { mutableStateOf("") }
    var localKey by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Configure o dispositivo para consultar o status local.") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    MaterialTheme {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Lumen", style = MaterialTheme.typography.headlineLarge)
            Text("Luz inteligente. Sem bloatware.", style = MaterialTheme.typography.bodyLarge)
            OutlinedTextField(ip, { ip = it }, label = { Text("IP da lâmpada") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(deviceId, { deviceId = it }, label = { Text("Device ID Tuya") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(localKey, { localKey = it }, label = { Text("Local Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(enabled = !busy && ip.isNotBlank() && deviceId.isNotBlank() && localKey.length >= 16, onClick = {
                busy = true
                status = "Conectando à lâmpada pela rede local…"
                scope.launch {
                    status = try { withContext(Dispatchers.IO) { TuyaLanClient(deviceId, localKey).status(ip) } }
                    catch (e: Exception) { "Falha no controle local: ${e.message ?: e.javaClass.simpleName}" }
                    busy = false
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Conectando…" else "Conectar e ler status") }
            Text(status, style = MaterialTheme.typography.bodyMedium)
            Text("RGB • brilho • branco quente/frio — mapeamento de datapoints após identificar o firmware.", style = MaterialTheme.typography.labelLarge)
            Text("Pareamento EZ/BLE/AP ainda não disponível. Este MVP controla dispositivos já provisionados.", color = MaterialTheme.colorScheme.error)
        }
    }
}
