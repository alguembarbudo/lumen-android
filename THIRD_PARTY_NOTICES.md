# Third-party notices

## TinyTuya

The Tuya LAN 3.5 wire format and session negotiation were researched against the public protocol documentation and implementation in [TinyTuya](https://github.com/jasonacox/tinytuya), distributed under the MIT License. Lumen currently contains an independent Kotlin implementation; no TinyTuya source file or binary is bundled.

Reference links:
- https://github.com/jasonacox/tinytuya/blob/master/PROTOCOL.md
- https://github.com/jasonacox/tinytuya/blob/master/tinytuya/core/message_helper.py
- https://github.com/jasonacox/tinytuya/blob/master/tinytuya/core/crypto_helper.py

If future commits copy or adapt TinyTuya source code, preserve its copyright and MIT license notice in the relevant file and distribution materials.

## Product affiliation

No Elgin or Tuya SDK is bundled. Lumen is an independent community project and is not affiliated with Elgin or Tuya.

## Tuya Cloudless

Research reference for Tuya BLE Wi-Fi provisioning frame structure and local activation approach:
https://github.com/11z4t/tuya-cloudless (MIT License, copyright 2026 4recon).

Lumen currently contains an independent Kotlin implementation of the observed wire format; no Tuya Cloudless source files or binaries are bundled. If future commits copy or adapt source code from that repository, retain its MIT copyright and license notice in the relevant distribution materials.
