# Elgin Smart Color — compatibilidade e investigação

## O que sabemos

- A lâmpada do projeto é uma Elgin inteligente com suporte a cores RGB, conforme informação do usuário.
- O nome comercial provável é Smart Color, mas etiqueta, SKU, revisão de hardware, firmware e chipset ainda não foram confirmados.
- Durante o pareamento pelo Elgin Smart, o app permanece em “adicionando dispositivo”, falha e a lâmpada volta ao piscar rápido; depois estabiliza e fica offline.
- Esse sintoma pode envolver provisionamento, rede Wi-Fi, comunicação com a nuvem ou incompatibilidade do app. Não comprova defeito físico nem identifica o protocolo LAN.

## Estado do Lumen

- Há um cliente de leitura experimental para Tuya LAN 3.5 (TCP/6668).
- O handshake e os frames 6699/AES-GCM têm testes JVM com vetores conhecidos.
- Isso comprova aspectos da implementação de protocolo, não que esta lâmpada específica fale Tuya 3.5.
- Nenhuma Local Key real foi obtida ou incluída no repositório.
- Nenhum comando de escrita (power, brilho, RGB ou temperatura) está habilitado.
- Nenhum datapoint, ID ou escala foi assumido como universal.

## Investigação necessária

1. Confirmar modelo/SKU na etiqueta da lâmpada ou embalagem.
2. Identificar chipset e família de firmware de forma não invasiva.
3. Confirmar a versão de protocolo LAN a partir de evidência do próprio dispositivo.
4. Obter IP, Device ID e Local Key por método autorizado e guardar somente no armazenamento protegido do Lumen.
5. Executar uma leitura de status e registrar os DPS retornados sem expor credenciais.
6. Identificar, um por um, os datapoints reais para power, brightness, RGB/HSV, modo branco e temperatura.
7. Só então implementar escrita de comandos e validar cada controle na lâmpada.
8. Investigar provisionamento EZ/SmartConfig, AP e BLE conforme o chipset; não presumir que uma modalidade esteja disponível.

## Rede e privacidade

- Para o controle local, celular e lâmpada precisam estar na mesma LAN e o roteador não pode bloquear comunicação entre clientes.
- O controle cotidiano não precisa de login Tuya/Elgin depois que os dados locais corretos forem conhecidos.
- Nunca registrar no GitHub Local Key, Device ID real, senha Wi-Fi, SSID ou IP doméstico.

## Cautela

IDs de datapoint, escalas, modo de cor e comportamento do dispositivo variam por produto e firmware. Não assumir DP 1/2/3/4/5 sem observar o status e confirmar por evidência. A falha de pareamento no Elgin Smart é um problema separado da validação do protocolo LAN do Lumen.
