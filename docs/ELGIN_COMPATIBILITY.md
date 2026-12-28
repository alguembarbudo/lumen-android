# Elgin Smart Color — compatibilidade e investigação

A lâmpada do usuário é provavelmente Elgin Smart Color, RGB + branco ajustável. Modelo exato, firmware e chipset ainda não confirmados.

## Estratégia
1. Identificar etiqueta/modelo e comportamento de reset/piscagem.
2. Confirmar se usa Tuya/Smart Life e qual família de protocolo local.
3. Obter IP e Device ID; Local Key somente por método autorizado e local, sem publicar credenciais.
4. Ler status/datapoints antes de enviar comandos.
5. Mapear datapoints reais para power, brightness, color HSV e white temperature.
6. Validar com lâmpada física e registrar evidências sem chaves.
7. Investigar provisionamento independente: SmartConfig/EZ, AP e BLE, conforme hardware.

## Cautela
IDs de datapoint e escalas são específicos de produto/firmware. Não assumir DP 1/2/3/4/5 como universais sem ler status e confirmar documentação ou captura própria.

## Sintoma original
Elgin Smart fica em “adicionando dispositivo”, falha, a lâmpada volta a piscar rápido e depois estabiliza sem ficar online. Isso pode ser provisioning, rede 2.4 GHz/roteador, registro cloud ou incompatibilidade de app; ainda não prova defeito físico.
