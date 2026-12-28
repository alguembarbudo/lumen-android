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
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { LumenScreen() } }
}

@Composable
private fun LumenScreen() {
    var ip by remember { mutableStateOf("") }
    var deviceId by remember { mutableStateOf("") }
    var localKey by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Configure a lâmpada para começar. Controle local Tuya 3.5 em desenvolvimento.") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    MaterialTheme {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Lumen", style = MaterialTheme.typography.headlineLarge)
            Text("Luz inteligente. Sem bloatware.", style = MaterialTheme.typography.bodyLarge)
            OutlinedTextField(ip, { ip = it }, label = { Text("IP da lâmpada") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(deviceId, { deviceId = it }, label = { Text("Device ID Tuya") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(localKey, { localKey = it }, label = { Text("Local Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = { status = "Cliente LAN será conectado na próxima etapa. Ainda não envie chaves reais para builds de teste." }, modifier = Modifier.fillMaxWidth()) { Text("Conectar lâmpada") }
            Text(status, style = MaterialTheme.typography.bodyMedium)
            Text("RGB • brilho • branco quente/frio • controle na rede local", style = MaterialTheme.typography.labelLarge)
            Text("Pareamento EZ/BLE/AP ainda não disponível no MVP.", color = MaterialTheme.colorScheme.error)
        }
    }
}
