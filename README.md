# ZOYI OpenOSC (Android)

Natywna aplikacja na Androida (Kotlin + Jetpack Compose) dla oscyloskopów i mierników **ZOYI ZT703S / ZT706S** działających na firmware **OpenOSC**.

Projekt jest wzorowany na aplikacji desktopowej **[zoyi_gui](../zoyi_gui-main/README.md)** (C++17 / Qt 6) i przenosi jej architekturę SCPI oraz funkcje na ekrany dotykowe (zoptymalizowano pod Samsung Galaxy S26 Ultra / AMOLED).

## Obsługiwane połączenia
- **USB (OTG / USB-C):** bezpośrednie połączenie CDC-ACM (`0x0483:0x572A`) przez Android USB Host API (`usb-serial-for-android`), bez roota.
- **Wi-Fi:** WebSocket (`ws://<host>:5026/scpi`) oraz Raw TCP (`tcp://<host>:5025`) dla modułu OpenOSC ESP32-C3/S3.
- **BLE:** natywna komunikacja GATT (`BluetoothGatt`, Nordic UART Service) bezpośrednio z aplikacji.

## Budowanie (CI)
Repozytorium zawiera workflow [`.github/workflows/build.yml`](.github/workflows/build.yml), który automatycznie buduje paczkę `app-debug.apk` w GitHub Actions (JDK 17 + Gradle 8.10.2).

Zobacz [AGENT_HANDOFF.md](AGENT_HANDOFF.md) po szczegóły architektury i plan dalszego rozwoju.

## Credits & Podziękowania
- **Firmware OpenOSC:** [bve/OpenOSC](https://github.com/bve/OpenOSC) – otwarte firmware dla mierników ZOYI ZT703S / ZT706S, które umożliwia komunikację SCPI oraz bezprzewodową.
- **Aplikacja desktopowa (`zoyi_gui`):** inspiracja, specyfikacja protokołu SCPI, dekoder ramek binarnych oraz algorytmy (m.in. interpolacja Lanczosa i silnik pomiarowy) pochodzą z projektu `zoyi_gui`.
- **Wsparcie AI:** projekt oraz interfejs Android (Kotlin / Jetpack Compose) powstają przy współudziale asystenta AI (**Antigravity**).
