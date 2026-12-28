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

## Hipótese de provisionamento BLE + Wi-Fi

Há evidência pública específica para Smart Color, mas ainda não para a revisão exata em mãos:

- Em uma resposta pública de atendimento a um caso de “Elgin Smart Color não conecta”, a Elgin orientou selecionar no Smart Life **Iluminação → Fonte de luz BLE+Wi-Fi**, deixar o Bluetooth do celular ligado, aproximar a lâmpada do roteador e, quando necessário, alternar o interruptor cinco vezes em intervalos de aproximadamente dois segundos para restaurar a piscagem de pareamento. A resposta informou posteriormente que a cliente conseguiu conectar. É um relato de suporte para aquele caso, não uma garantia universal: https://www.reclameaqui.com.br/elgin/lampada-elgin-smart-color-nao-conecta_bzmWV6fIQmlFIdwm/
- O artigo da própria Elgin recomenda Wi-Fi 2,4 GHz e celular/lâmpada na mesma rede para a configuração de lâmpadas inteligentes; também ressalta que o procedimento de reset varia por fabricante: https://blog.elgin.com.br/iluminacao/lampada-inteligente-tudo-o-que-voce-quer-saber/

### Implementação comunitária investigada

[Tuya Cloudless](https://github.com/11z4t/tuya-cloudless) (MIT) implementa uma trilha experimental para dispositivos Tuya Wi-Fi + BLE:
- descobre o serviço BLE de provisionamento (UUID `0000fd50-0000-1000-8000-00805f9b34fb`);
- faz handshake BLE, deriva uma chave de sessão e envia SSID/senha + URL de ativação local;
- hospeda um endpoint HTTP local que responde à ativação do dispositivo com uma Local Key aleatória, sem enviar a ativação à nuvem Tuya;
- recebe o identificador e o endereço IP do dispositivo para iniciar controle LAN.

O repositório inclui testes e um guia de teste físico, mas declara limitações de firmware BLE antigo. Não há evidência de que a unidade Elgin deste projeto anuncie esse UUID ou implemente exatamente o protocolo BLE v4. A orientação de suporte “BLE+Wi-Fi” torna a investigação plausível; não comprova equivalência de protocolo.

### Limite entre pareamento e controle local

A documentação oficial Tuya descreve o EZ/SmartConfig com credenciais e token de pareamento obtido pelo SDK; o modo AP padrão também participa de um fluxo de ativação. O recurso oficial PlugPlay via BLE ainda exige que o produto tenha a função habilitada e usa o app como proxy para ativação na nuvem. A ativação AP sem internet existe em firmware/categorias específicos (TuyaOS 3.6.0+ e AP com nome no formato `SmartLife-xxxx`), não é uma capacidade universal.

Referências:
- Tuya EZ: https://developer.tuya.com/en/docs/app-development/harmony_activator_ez?id=Kf5dtqfry5jie
- Tuya BLE PlugPlay: https://developer.tuya.com/en/docs/iot-device-dev/TuyaOS-iot_abi_device_active_plug_play?id=Kc67t84um835t
- Tuya AP activation without internet: https://developer.tuya.com/en/docs/iot-device-dev/TuyaOS-iot_abi_device_active_AP?id=Kc67tav8dr57j

**Direção para Lumen:** primeiro implementar apenas descoberta e leitura dos serviços BLE, sem enviar SSID, senha nem comandos de provisionamento. Só depois de confirmar o serviço e a versão compatível na lâmpada será implementado o fluxo BLE + servidor HTTP local. Se o firmware não aceitar URL de ativação local, a alternativa será manter a configuração inicial autorizada separada do controle cotidiano LAN, sem fingir que existe pareamento 100% offline.

## Referência oficial do serviço BLE

A documentação Tuya confirma que o serviço proprietário de Bluetooth usa UUID `0xFD50`, com características próprias para escrita e notificação. Isso valida FD50 como alvo de descoberta, mas não prova que o firmware da Elgin use o fluxo BLE Wi-Fi + URL de ativação descrito no projeto comunitário Tuya Cloudless. A etapa atual do Lumen foi deliberadamente limitada à descoberta passiva.

Fontes:
- https://developer.tuya.com/en/docs/iot-device-dev/bluetooth_software_map_bt_bonding?id=Kcmeabmo402en
- https://developer.tuya.com/en/docs/iot-device-dev/Porting-Guide-BLE?id=Kam0xjtz4n6e0
