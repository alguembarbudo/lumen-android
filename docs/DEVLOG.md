# Dev log — Lumen Android

## 2026-12-28 — Bootstrap e endurecimento do MVP

### Implementado
- Estrutura Android Kotlin + Jetpack Compose e CI inicial para compilar APK debug.
- Primeira fatia de cliente Tuya LAN 3.5 para handshake e leitura de status.
- Refatoração do protocolo em funções testáveis: frame 6699, AAD, tag GCM, código de retorno, validação do comando e derivação da chave de sessão.
- Perfil do dispositivo cifrado com AES-GCM; chave de wrapping gerenciada pelo Android Keystore.
- Campo Local Key mascarado, persistência segura e ação para apagar o perfil salvo.
- Backup automático desativado no manifesto.
- CI ampliada para executar testes JVM e depois montar o APK debug.
- Documentação de protocolo, segurança, compatibilidade e limites atualizada.

### Testes automatizados
- Vetor conhecido AES-GCM.
- Vetor determinístico da derivação de sessão Tuya 3.5.
- Layout e round-trip de frame 6699.
- Cabeçalho de versão por classe de comando.
- Rejeição de tag adulterada.
- Leitura robusta quando o stream TCP entrega fragmentos pequenos.

### Ainda não validado
- Lâmpada Elgin física: protocolo, versão, autenticação e respostas DPS.
- Mapeamento de DP de power, brightness, RGB e temperatura.
- Escrita de comandos.
- Provisionamento independente EZ/SmartConfig, AP e BLE.
- Descoberta automática de dispositivos na LAN.

### Próxima etapa
Executar testes CI, revisar qualquer falha de compilação/testes e só então preparar um APK para teste físico. A validação com a lâmpada deve começar por leitura de status, sem enviar comandos de alteração.

## Atualização de CI — 2026-12-28

- GitHub Actions run #13 (`52267620365`) concluído com sucesso.
- Etapa `Run JVM unit tests`: sucesso.
- Etapa `Build debug APK`: sucesso.
- O workflow foi atualizado para publicar `app-debug.apk` como artefato `lumen-debug-apk`, com retenção de 14 dias. Nova execução #26 (`52267999073`) disparada após essa alteração.
- Resultado ainda não equivale a teste na lâmpada: compatibilidade de hardware, firmware, Local Key e DPS reais seguem pendentes.

### Teste de integração em loopback

- Adicionado servidor Tuya 3.5 simulado em TCP loopback para exercitar o fluxo completo START → RESP → FINISH → DP_QUERY_NEW.
- A simulação usa credenciais e DPS sintéticos; não acessa a rede doméstica nem a lâmpada real.
- A nova suíte foi disparada na CI após essa alteração.

## 2026-12-28 — Descoberta BLE passiva

- Investigada a possibilidade BLE+Wi-Fi da Elgin Smart Color e a implementação comunitária Tuya Cloudless (MIT).
- Adicionado scanner Android para anúncios do serviço BLE Tuya `0000fd50-0000-1000-8000-00805f9b34fb`.
- Incluídas permissões Bluetooth corretas por versão do Android.
- A busca dura 10 segundos e é somente leitura: não conecta por GATT, não troca senha Wi-Fi, não reseta e não configura o dispositivo.
- A interface mostra nome, RSSI e resultado da descoberta.
- A compatibilidade do serviço/protocolo BLE com a unidade física permanece pendente.
- GitHub Actions run #32 (`52268175283`) aprovou os testes, build e upload de um artefato de APK antes da inclusão do scanner.
- Nova CI #44 (`52268720196`) verifica a versão com scanner BLE.

## 2026-12-28 — Codec BLE v4 (sem transporte)

- Portado de forma independente para Kotlin o framing BLE v4 investigado em Tuya Cloudless: header 55AA, CRC16-MODBUS, chunking de 20 bytes e remontagem.
- Implementada derivação XOR dos nonces e cifra AES-128-ECB/PKCS7 para payload de provisionamento.
- Codec ainda não está ligado ao scanner GATT nem envia dados de rede; não há provisionamento ativo na UI.
- Testes JVM para CRC, framing, CRC corrompido, fragmentos, XOR de nonces, handshake e payload criptografado sintético.
- Registrada documentação separada para BLE, distinguindo esse protocolo do controle Tuya LAN 3.5.
- A pesquisa continua condicionada à confirmação do serviço FD50 e do firmware da lâmpada real.

## 2026-12-28 — Limite documental do BLE FD50

- Conferida a documentação oficial Tuya: o serviço BLE proprietário FD50 e as características de GATT são documentados pelo fabricante.
- A documentação oficial confirma a família do serviço/transportes GATT, mas não confirma o payload específico de Wi-Fi + URL de ativação implementado pelo projeto comunitário Tuya Cloudless.
- Ajustada a UI para falar em “descoberta FD50”, não em “compatibilidade de provisionamento”.
- O scanner continua passivo; só anúncios do FD50 são considerados na versão atual. A presença do serviço não é prova de pareamento offline.

## 2026-12-28 — CI da versão com codec BLE

- CI #62 (head `19d6fdb`): testes JVM, build debug e upload do APK concluídos com sucesso. Inclui o codec BLE v4 e testes sintéticos.
- CI #65 (head `d544923`): testes JVM, build debug e upload do APK concluídos com sucesso; artefato `lumen-debug-apk` gerado.
- Artefato #65: [Actions run 52269338163](https://github.com/alguembarbudo/lumen-android/actions/runs/52269338163), retenção até 11/01/2027.
- CI #72 valida a revisão de textos/documentação que explicita que FD50 detectado não garante compatibilidade com provisionamento Wi-Fi/BLE.
- Nenhum teste foi executado na lâmpada física.

## 2026-12-28 — Correção do fluxo BLE no Android 0.3.0

### Diagnóstico do teste físico inicial
- A tela enviada mostrava a mensagem exata `Ative o Bluetooth para procurar a lâmpada.`
- Essa mensagem era lançada por `check(adapter.isEnabled)` antes de `BluetoothLeScanner.startScan()`; portanto, aquela tentativa não realizou uma busca BLE nem concluiu que a lâmpada estava ausente.
- A versão instalada aparenta ser a interface anterior à revisão que renomeou a busca para “serviço Tuya FD50”. A versão do app foi incrementada para permitir atualização direta.

### Correção
- Ao tocar em procurar, Lumen solicita as permissões Bluetooth necessárias.
- Se Bluetooth estiver desligado, abre o diálogo de sistema `BluetoothAdapter.ACTION_REQUEST_ENABLE`; após a ativação autorizada, inicia automaticamente a busca por 10 segundos.
- Se o usuário negar a ativação ou permissões, a mensagem passa a explicar exatamente o que faltou.
- Resultado vazio distingue uma busca realmente concluída de Bluetooth desligado ou erro de permissão.
- Versão Android elevada para 0.3.0 (versionCode 2).

### Referências
- Android BluetoothAdapter `ACTION_REQUEST_ENABLE`: https://developer.android.com/reference/android/bluetooth/BluetoothAdapter#ACTION_REQUEST_ENABLE
- Tuya BLE advertising: https://developer.tuya.com/en/docs/iot-device-dev/Porting-Guide-BLE?id=Kam0xjtz4n6e0

### Pendência
- A nova build precisa passar no CI.
- Ainda não há leitura de anúncios nem teste GATT realizado com a lâmpada física.

## 2026-12-28 — Test físico: scan BLE completou, FD50 ausente

- O usuário enviou captura mostrando “Busca concluída: nenhum anúncio com o serviço Tuya FD50 foi encontrado”. Agora há evidência de scan concluído, diferente do teste anterior em que Bluetooth estava desligado.
- Pesquisa pública: a Elgin orienta Smart Color via Wi-Fi 2,4 GHz e cita fluxo “Fonte de Luz BLE+WiFi” no Smart Life, com Bluetooth ativo e lâmpada em modo piscante. Isso sugere onboarding BLE+Wi-Fi, mas não prova que a lâmpada anuncie exatamente o serviço FD50 ou que aceite a implementação comunitária de provisionamento.
- Referências: Elgin Smart Color / suporte de pareamento https://www.reclameaqui.com.br/elgin/lampada-elgin-smart-color-nao-conecta_bzmWV6fIQmlFIdwm/ ; página de produto https://www.elgin.com.br/lampada-smart-led-a60-10w-compativel-com-alexa-e-google-home-bivolt/p ; Tuya FD50 pairing https://developer.tuya.com/en/docs/iot-device-dev/bluetooth_software_map_bt_bonding?id=Kcmeabmo402en .
- Alterado scanner para capturar anúncios BLE em geral, sem filtro UUID no startScan; registra evidências separadas: FD50 em UUIDs ou service data, Tuya Company ID 0x07D0 em manufacturer data, nome, RSSI e UUIDs anunciados.
- UI agora lista dispositivos BLE genéricos e destaca FD50/Tuya, permitindo observar se a lâmpada usa outra variante ou anúncio.
- Scan passivo de 15 s; não conecta nem envia SSID/senha. O novo código ainda aguarda CI.
