# Segurança e privacidade

## Credenciais do dispositivo

O perfil local contém endereço IP, Device ID e Local Key. O app serializa esses dados e os cifra com AES-GCM antes de gravar o conteúdo em SharedPreferences. A chave AES de proteção é criada dentro do Android Keystore e não é exportada pelo app.

O manifesto desativa backup automático para evitar que o arquivo cifrado seja levado para uma instalação em que a chave do Keystore não exista. A Local Key é mascarada na interface. O app não registra credenciais em logs e não as envia a serviços remotos.

A segurança do Keystore protege a chave de wrapping em repouso. Isso não torna um aparelho comprometido, com root ou sob controle de malware, automaticamente seguro.

## Rede

O controle Tuya descrito aqui usa TCP na LAN (porta 6668). A permissão Android `INTERNET` é necessária para sockets; não há login Elgin/Tuya no caminho de controle local depois que o IP, Device ID e Local Key são conhecidos.

O app atualmente usa `targetSdk 35`, portanto o acesso à LAN é concedido implicitamente pela permissão `INTERNET`. A regra final atual do Android é: a partir do Android 17, ela é aplicada a apps que miram API 37 ou superior; a permissão de execução será `ACCESS_LOCAL_NETWORK`. A configuração temporária de ativação no Android 16 foi descontinuada. Antes de elevar o target SDK para 37, Lumen deve declarar e solicitar essa permissão e lidar com negação/revogação. Não declarar nem pedir `ACCESS_LOCAL_NETWORK` enquanto o app mirar SDK 36 ou anterior.

Referência: [Android Developers — Permissão de rede local](https://developer.android.com/privacy-and-security/local-network-permission).

## Regras para desenvolvimento e testes

- Nunca fazer commit de Local Key, Device ID real, IP doméstico, SSID, senha Wi-Fi ou arquivos de exportação.
- Não publicar prints que revelem informações da rede ou credenciais.
- Usar dados sintéticos nos testes automatizados.
- Registrar apenas IDs/valores DPS não sensíveis quando houver consentimento e necessidade técnica.
- Não habilitar comandos de escrita até identificar o mapa de datapoints e validar o perfil de dispositivo.

## Ativação do Bluetooth para descoberta

O scanner não tenta ligar o rádio silenciosamente. Quando o usuário toca em procurar e o Bluetooth está desligado, o app usa o fluxo de consentimento de sistema `BluetoothAdapter.ACTION_REQUEST_ENABLE`. A permissão `BLUETOOTH_CONNECT` é solicitada em Android 12+ antes de abrir esse diálogo. O scan começa somente depois que o sistema confirma que o adaptador está ativo.

Referência: https://developer.android.com/reference/android/bluetooth/BluetoothAdapter#ACTION_REQUEST_ENABLE
