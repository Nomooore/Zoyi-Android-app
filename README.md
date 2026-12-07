# ZOYI OpenOSC (Android)

Natywna aplikacja Android (Kotlin + Jetpack Compose) dla oscyloskopów/mierników **ZOYI ZT703S / ZT706S** z firmware **OpenOSC**.
Wzorowana na aplikacji desktopowej [zoyi_gui-main](../zoyi_gui-main/README.md).

## Obsługiwane połączenia
- **USB (OTG / USB-C):** CDC-ACM (`0x0483:0x572A`) przez Android USB Host API (`usb-serial-for-android`).
- **Wi-Fi:** WebSocket (`ws://<host>:5026/scpi`) oraz Raw TCP (`tcp://<host>:5025`).
- **BLE:** Natywny GATT (`BluetoothGatt`) dla modułu ESP32-C3 OpenOSC.

Zobacz [AGENT_HANDOFF.md](AGENT_HANDOFF.md) po szczegóły architektury i dalsze kroki rozwoju.
