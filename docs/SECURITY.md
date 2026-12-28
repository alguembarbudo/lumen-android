# Segurança e privacidade

## Credenciais do dispositivo

O perfil local contém endereço IP, Device ID e Local Key. O app serializa esses dados e os cifra com AES-GCM antes de gravar o conteúdo em SharedPreferences. A chave AES de proteção é criada dentro do Android Keystore e não é exportada pelo app.

O manifesto desativa backup automático para evitar que o arquivo cifrado seja levado para uma instalação em que a chave do Keystore não exista. A Local Key é mascarada na interface. O app não registra credenciais em logs e não as envia a serviços remotos.

A segurança do Keystore protege a chave de wrapping em repouso. Isso não torna um aparelho comprometido, com root ou sob controle de malware, automaticamente seguro.

## Rede

O controle Tuya descrito aqui usa TCP na LAN (porta 6668). A permissão Android `INTERNET` é necessária para sockets; não há login Elgin/Tuya no caminho de controle local depois que o IP, Device ID e Local Key são conhecidos.

O app atualmente usa `targetSdk 35`. A documentação oficial do Android registra que o acesso à LAN passa a exigir a permissão runtime `ACCESS_LOCAL_NETWORK` para apps que miram API 37 (Android 17). Antes de elevar o target SDK para 37, Lumen deve declarar e solicitar essa permissão e lidar com negação/revogação. Apps com target SDK 36 estão sujeitos à fase de ativação descrita pelo Android 16; a migração não deve ser improvisada no último momento.

Referência: [Android Developers — Permissão de rede local](https://developer.android.com/privacy-and-security/local-network-permission).

## Regras para desenvolvimento e testes

- Nunca fazer commit de Local Key, Device ID real, IP doméstico, SSID, senha Wi-Fi ou arquivos de exportação.
- Não publicar prints que revelem informações da rede ou credenciais.
- Usar dados sintéticos nos testes automatizados.
- Registrar apenas IDs/valores DPS não sensíveis quando houver consentimento e necessidade técnica.
- Não habilitar comandos de escrita até identificar o mapa de datapoints e validar o perfil de dispositivo.
