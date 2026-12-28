# Lumen Android

App Android minimalista para controlar lâmpadas Wi-Fi RGB compatíveis com Tuya/Elgin. O objetivo é operar pela rede local, sem anúncios, conta obrigatória ou dependência de nuvem para comandos cotidianos.

## Estado atual — 0.2.0 (em desenvolvimento)

- Projeto Kotlin + Jetpack Compose, Android SDK 35 / JDK 17.
- Cliente experimental Tuya LAN 3.5: handshake, consulta de status e validação de frames AES-GCM.
- Teste de integração TCP loopback com um dispositivo Tuya 3.5 simulado.
- Descoberta BLE passiva do serviço Tuya FD50, com solicitação do Android para ligar o Bluetooth e concessão de permissões antes de iniciar o scan; não conecta nem envia credenciais.
- Codec BLE v4 separado para frame, CRC, fragmentação, handshake e cifragem de payload sintético, coberto por testes JVM. Ainda não há conexão GATT nem envio de dados.
- Perfil do dispositivo salvo localmente, cifrado com AES-GCM e chave mantida pelo Android Keystore.
- Testes JVM para criptografia, derivação de sessão, framing, integridade e comunicação simulada.
- CI executa testes JVM, compila o APK debug e publica um artefato.
- Ainda não há comandos de ligar/desligar, brilho, RGB ou temperatura: os datapoints reais do firmware precisam ser identificados antes de habilitar controles.
- Provisionamento BLE/EZ/AP sem Elgin Smart ainda não implementado; a busca BLE passiva é apenas uma verificação inicial.
- Compatibilidade com a lâmpada Elgin física ainda não validada.

## Build

Requisitos: Android Studio, JDK 17 e Android SDK 35.

```bash
gradle --no-daemon :app:testDebugUnitTest
gradle --no-daemon :app:assembleDebug
```

## Segurança e privacidade

- O perfil salvo (IP, Device ID e Local Key) é armazenado como ciphertext AES-GCM.
- A chave de proteção é criada e mantida pelo Android Keystore; não é exportada pelo app.
- Backup automático do app está desativado.
- Não coloque credenciais, capturas de pareamento ou informações da rede em Issues, PRs ou commits.
- O tráfego de controle não precisa de conta Elgin/Tuya nem de nuvem: ele permanece na LAN.
- O app atualmente mira API 35. Antes de mirar API 37 (Android 17), será necessário implementar a permissão runtime `ACCESS_LOCAL_NETWORK`.

## Documentação

- [Compatibilidade Elgin / Tuya](docs/ELGIN_COMPATIBILITY.md)
- [Protocolo Tuya LAN 3.5](docs/TUYA_35_PROTOCOL.md)
- [Protocolo de provisionamento BLE](docs/TUYA_BLE_PROTOCOL.md)
- [Segurança](docs/SECURITY.md)
- [Dev log](docs/DEVLOG.md)
- [Avisos de terceiros](THIRD_PARTY_NOTICES.md)

## Limites conhecidos

O protocolo 3.5 e os testes de software ainda não provam que a lâmpada Elgin em mãos usa esse protocolo. Firmware, versão Tuya, Device ID, Local Key, IP e datapoints precisam ser confirmados no teste físico autorizado. A Local Key deve ser obtida por método legítimo e nunca compartilhada publicamente.

## Licença

MIT.
