# Tuya LAN 3.5 — implementação Lumen

## Escopo

Lumen implementa uma primeira fatia de leitura local de status para dispositivos Tuya Wi-Fi que realmente falem o protocolo LAN 3.5. Esta documentação descreve o código em `TuyaLanClient.kt`; não afirma compatibilidade já comprovada com a lâmpada Elgin do projeto.

Referência primária: [TinyTuya — Tuya Local Protocol Reference](https://github.com/jasonacox/tinytuya/blob/master/PROTOCOL.md), especialmente as seções de framing 6699, negociação de sessão e DP_QUERY_NEW. A especificação detalha o protocolo por engenharia reversa e a biblioteca TinyTuya é uma implementação comunitária, não um SDK oficial Elgin/Tuya.

## Fluxo implementado

1. Abre TCP para o dispositivo na porta 6668.
2. Envia `SESS_KEY_NEG_START (0x03)` com nonce aleatório de 16 bytes, cifrado em frame 6699 usando a Local Key.
3. Recebe `SESS_KEY_NEG_RESP (0x04)`, verifica o HMAC-SHA256 do nonce do cliente e extrai o nonce do dispositivo.
4. Envia `SESS_KEY_NEG_FINISH (0x05)` com o HMAC-SHA256 do nonce do dispositivo.
5. Deriva a chave de sessão usando XOR dos nonces e AES-GCM com IV igual aos primeiros 12 bytes do nonce do cliente; os 16 bytes de ciphertext são a chave derivada.
6. Envia `DP_QUERY_NEW (0x10)` com JSON vazio e a chave de sessão.
7. Valida autenticação GCM, código de retorno, comando e JSON; tenta extrair `dps` ou `data.dps`.

## Frame 6699

- Cabeçalho de 18 bytes: prefixo `00006699`, reservado de 2 bytes, sequência, comando e comprimento.
- Comprimento cobre IV de 12 bytes + ciphertext + tag GCM de 16 bytes; não inclui o footer.
- Os 14 bytes de cabeçalho após o prefixo são dados autenticados adicionais (AAD).
- Inteiros são big-endian; payload GCM não usa padding.
- Respostas TCP incluem o código de retorno de 4 bytes dentro do plaintext autenticado.
- Comandos de negociação e DP_QUERY_NEW não recebem o cabeçalho de versão de 15 bytes. Outros comandos cobertos pelo formato atual recebem `3.5` + 12 bytes zero.

## Testes automatizados

Os testes JVM cobrem:
- vetor conhecido AES-GCM (NIST);
- derivação determinística da chave de sessão Tuya 3.5;
- layout, comprimento e round-trip do frame 6699;
- omissão/inclusão do cabeçalho de versão conforme o comando;
- rejeição de tag GCM adulterada;
- leitura de frame com TCP entregando blocos pequenos;\n- teste de integração sobre TCP loopback contra um dispositivo Tuya 3.5 simulado, cobrindo START, RESP, FINISH e DP_QUERY_NEW.

Esses testes verificam a implementação criptográfica e de framing isoladamente. Eles não simulam todas as peculiaridades de firmware Tuya nem substituem um teste contra o dispositivo físico.

## Limitações e próximas etapas

- O cliente ainda não tem comandos de escrita (`CONTROL_NEW`).
- Nenhum ID ou escala DPS foi presumido para energia, brilho, cor ou temperatura.
- É necessário confirmar versão de protocolo e resposta real da lâmpada Elgin.
- Alguns dispositivos Tuya podem exigir tratamento especial de tipo de dispositivo, lista de DPS ou respostas/pushes assíncronos.
- UDP discovery, provisionamento SmartConfig/EZ, AP e BLE ainda não fazem parte deste cliente.
- Uma desconexão exige nova negociação de sessão; cada leitura abre uma conexão nova.

## Referências

- [TinyTuya PROTOCOL.md](https://github.com/jasonacox/tinytuya/blob/master/PROTOCOL.md)
- [TinyTuya message_helper.py](https://github.com/jasonacox/tinytuya/blob/master/tinytuya/core/message_helper.py)
- [TinyTuya crypto_helper.py](https://github.com/jasonacox/tinytuya/blob/master/tinytuya/core/crypto_helper.py)
