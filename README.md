# ZOYI OpenOSC (Android)

Natywna aplikacja na Androida (Kotlin + Jetpack Compose) dla oscyloskopów i mierników **ZOYI ZT703S / ZT706S** działających na firmware **OpenOSC**.

Projekt jest wzorowany na aplikacji desktopowej **zoyi_gui** (C++17 / Qt 6) i przenosi jej architekturę SCPI oraz funkcje na ekrany dotykowe AMOLED (zoptymalizowano pod Samsung Galaxy S26 Ultra).

## Funkcje
- **Oscyloskop (`SCOP`):** 2 kanały, płynny/skokowy (1-2-5) pinch-to-zoom, pan, interpolacja `sin(x)/x` (Lanczos), pełne pomiary (`Freq`, `T`, `Vpp`, `RMS`, `Avg`, `Max`, `Min`, `Duty`), ustawienia `CH1/CH2` (V/div, Offset, AC/DC, sonda `1x/10x/100x`), `TIME` (Roll), `TRIG` (Source, Slope, Sweep, NREJ, Force).
- **Dekoder protokołów (`BUS`):** obsługa 13 protokołów OpenOSC (`UART`, `RS-232`, `RS-485`, `I2C`, `SPI`, `LIN`, `CAN`, `Modbus`, `1-Wire`, `DMX512`, `WS2812`, `IR`, `MDIO`) z podglądem HEX/ASCII i eksportem CSV.
- **Multimetr (`DMM`):** Volt (`DC/AC`, `V/mV`), Amper (`DC/AC`, `A/mA`), Ohm, Ciągłość, Dioda, Pojemność, Temperatura, Częstotliwość, `AUTO`/`HOLD`/`REL Δ`, interaktywny wykres trendu oraz zbieranie danych (`REC ●` do 50 000 próbek).
- **Generator (`GEN`):** wybór kształtu fali z podglądem na żywo, `Duty`, presety częstotliwości i sterowanie `OUTPUT`.
- **Eksport danych:** zapis przebiegów, logów DMM oraz dekodera do **CSV**, **JSON** i **PNG (1080p)** przez Android SAF.
- **Firmware OpenOSC:** sprawdzanie nowych wydań `bve/OpenOSC` na GitHubie oraz wgrywanie aktualizacji przez kabel **USB OTG** z weryfikacją CRC32.

## Obsługiwane połączenia
- **USB (OTG / USB-C):** bezpośrednie połączenie CDC-ACM (`0x0483:0x572A`) przez Android USB Host API (`usb-serial-for-android`), bez roota.
- **Wi-Fi:** WebSocket (`ws://<host>:5026/scpi`) oraz Raw TCP (`tcp://<host>:5025`) dla modułu OpenOSC ESP32-C3/S3.
- **BLE:** natywna komunikacja GATT (`BluetoothGatt`, Nordic UART Service) bezpośrednio z aplikacji.

## Budowanie (CI)
Repozytorium zawiera workflow [`.github/workflows/build.yml`](.github/workflows/build.yml), który automatycznie buduje paczkę `app-debug.apk` w GitHub Actions (JDK 17 + Gradle 8.10.2).

## Credits & Podziękowania
- **Firmware OpenOSC:** [bve/OpenOSC](https://github.com/bve/OpenOSC) – otwarte firmware dla mierników ZOYI ZT703S / ZT706S, które umożliwia komunikację SCPI oraz bezprzewodową.
- **Aplikacja desktopowa (`zoyi_gui`):** inspiracja, specyfikacja protokołu SCPI, dekoder ramek binarnych oraz algorytmy (m.in. interpolacja Lanczosa) pochodzą z projektu `zoyi_gui`.
- **Wsparcie AI:** projekt oraz interfejs Android (Kotlin / Jetpack Compose) powstają przy współudziale asystenta AI (**Antigravity**).

## Zastrzeżenie (Disclaimer)
Aplikacja znajduje się w fazie **Alpha** i jest udostępniana w stanie *"AS IS"* (bez jakiejkolwiek gwarancji). Użytkownik korzysta z niej na własną odpowiedzialność – w szczególności podczas wykonywania pomiarów wysokich napięć/prądów oraz przy wgrywaniu firmware do urządzenia.

## Prywatność
Aplikacja **nie zbiera, nie przechowuje ani nie wysyła** żadnych danych telemetrycznych ani osobowych. Uprawnienia sieciowe i Bluetooth/USB wykorzystywane są wyłącznie do komunikacji z miernikiem oraz opcjonalnego sprawdzenia dostępności nowej wersji OpenOSC poprzez `api.github.com`.

## Licencja
Projekt udostępniany jest na licencji **MIT** – szczegóły w pliku [LICENSE](LICENSE).
