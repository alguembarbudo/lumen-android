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
