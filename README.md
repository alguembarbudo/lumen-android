# Lumen Android

App Android minimalista, em português, para controlar lâmpadas Wi-Fi RGB compatíveis com Tuya/Elgin Smart Color. Sem anúncios, conta obrigatória, bloatware ou nuvem no controle cotidiano.

## Estado atual
- MVP de controle LAN Tuya 3.5 para dispositivos já provisionados.
- Configuração exige IP, Device ID e Local Key conhecidos.
- Liga/desliga, brilho, RGB e branco dependem dos datapoints suportados pelo firmware.
- Provisionamento EZ/BLE/AP ainda não implementado; pareamento inicial independente do Elgin Smart é objetivo da próxima fase.
- Compatibilidade com lâmpada Elgin real ainda precisa de validação física.

## Build
Android Studio, JDK 17 e Android SDK 35. Abra o projeto e execute `:app:assembleDebug`.

## Segurança
Não versionar Device ID, Local Key, capturas de pareamento ou dados de rede pessoais. Segredos ficam no Android Keystore. O controle LAN não implica acesso remoto fora da rede doméstica.

## Documentação
- [Compatibilidade Elgin / Tuya](docs/ELGIN_COMPATIBILITY.md)
- [Avisos de terceiros](THIRD_PARTY_NOTICES.md)

## Licença
MIT.
