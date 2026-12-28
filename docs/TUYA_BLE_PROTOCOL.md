# Tuya BLE provisioning — codec experimental

## Separação de protocolos

O pareamento inicial Tuya Wi-Fi + BLE não é o protocolo LAN TCP/6668 descrito em `TUYA_35_PROTOCOL.md`. O fluxo BLE tem frames e criptografia próprios. Lumen mantém o codec BLE separado do cliente LAN para evitar misturar as duas sessões.

## Serviço GATT e formato observado

A documentação oficial Tuya confirma que o serviço proprietário BLE usa UUID FD50 e caracteriza a comunicação como central/peripheral com canais seguros; o guia de portabilidade lista as características de escrita sem resposta e notificação usadas pelo scanner. Isso confirma o identificador de serviço, não o fluxo Wi-Fi + URL de ativação descrito abaixo. Fontes oficiais: [Device Pairing](https://developer.tuya.com/en/docs/iot-device-dev/bluetooth_software_map_bt_bonding?id=Kcmeabmo402en) e [Porting Guide — BLE services](https://developer.tuya.com/en/docs/iot-device-dev/Porting-Guide-BLE?id=Kam0xjtz4n6e0).

O formato de provisionamento Wi-Fi abaixo foi observado na implementação comunitária [Tuya Cloudless](https://github.com/11z4t/tuya-cloudless), projeto MIT. Trata-se de uma variante para dispositivos combo Tuya Wi-Fi + BLE e não deve ser presumida para todo dispositivo que anuncia FD50. O código Lumen é uma implementação Kotlin independente.

- Serviço GATT de provisionamento: `0000fd50-0000-1000-8000-00805f9b34fb`.
- Escrita: `00000001-0000-1001-8001-00805f9b07d0`.
- Notificações: `00000002-0000-1001-8001-00805f9b07d0`.
- Frame: magic `55 aa`, versão `04`, comando, sequência uint16 big-endian, tamanho uint16 big-endian, payload e CRC-16/MODBUS little-endian.
- Camada de transporte BLE: fragmentos de no máximo 20 bytes; dois bytes iniciais carregam índice e quantidade total, sobrando até 18 bytes para dados.
- Handshake: comando `0x00` com nonce aleatório de 16 bytes; resposta `0x00` traz o nonce do dispositivo; chave de sessão BLE é o XOR dos nonces.
- Configuração Wi-Fi: comando `0x01`, com JSON compacto (SSID, senha, token aleatório, região e URL de ativação) cifrado em AES-128-ECB com padding PKCS#7 (Java `PKCS5Padding` para blocos AES).
- ACK de configuração `0x02`, sucesso `0x04`, falha `0x05`.

## O que o código Lumen faz hoje

`TuyaBleDiscovery.kt` só procura anúncios do UUID FD50. Não conecta ao GATT.

`TuyaBleProtocol.kt` implementa apenas codecs puros e testáveis:
- encode/decode com validação de tamanho e CRC;
- fragmentação e remontagem com validação de lacunas/duplicatas;
- derivação XOR da chave de sessão;
- montagem do frame de handshake;
- serialização/cifra do payload de Wi-Fi para testes.

**Nenhuma chamada da UI envia esses frames.** Nenhum SSID, senha ou token de ativação é enviado à lâmpada pelo app neste estágio.

## Testes automatizados

- Vetor conhecido CRC-16/MODBUS (`123456789` → `0x4B37`).
- Frame round-trip e bytes do cabeçalho.
- Rejeição de magic, CRC e tamanho inválidos.
- Fragmentação até 20 bytes, remontagem fora de ordem e rejeição de duplicados/lacunas.
- XOR de nonces.
- Frame de handshake.
- Decriptação no teste do payload sintético para confirmar JSON, token e URL.
- Token aleatório de 128 bits formatado como 32 caracteres hexadecimais minúsculos.

## Limites e segurança

- O UUID FD50 não prova que o firmware da lâmpada implemente esse protocolo v4.
- O fluxo BLE completo só deve ser ativado após teste de descoberta e GATT na lâmpada real.
- Um servidor local de ativação precisará validar o token, restringir bind/interface e origem LAN, aplicar limite de requisições, ser idempotente e não expor Local Key em logs ou broadcasts.
- O dispositivo precisa realmente aceitar a URL local enviada no payload; não há garantia de todos os firmwares aceitarem URL customizada.
- Não é possível afirmar pareamento sem nuvem sem validar a unidade física.
- A referência comunitária não é SDK oficial Elgin/Tuya.

## Referências

- [Tuya Cloudless — repositório e implementação](https://github.com/11z4t/tuya-cloudless)
- [Codec BLE](https://github.com/11z4t/tuya-cloudless/blob/main/custom_components/tuya_cloudless/lib/tuya_cloudless/ble_provision.py)
- [Servidor local de ativação](https://github.com/11z4t/tuya-cloudless/blob/main/custom_components/tuya_cloudless/pairing_server.py)
- [Guia de teste BLE com hardware](https://github.com/11z4t/tuya-cloudless/blob/main/docs/BLE_PROVISIONING_TEST.md)
