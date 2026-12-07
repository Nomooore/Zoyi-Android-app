# AGENT_HANDOFF.md — ZOYI OpenOSC Native Android App

Ten dokument zawiera kompletny kontekst dla agenta AI / programisty kontynuującego pracę na PC (Android Studio / Gradle) lub w CI.

---

## 1. Cel projektu
Stworzenie **natywnej aplikacji Android** (Kotlin + Jetpack Compose) dla mierników **ZOYI ZT703S / ZT706S** z firmware **OpenOSC** (≥ 0.21.9), zapewniającej pełną funkcjonalność aplikacji desktopowej z sąsiedniego folderu `../zoyi_gui-main` (C++17 / Qt 6) oraz obsługę trzech sposobów komunikacji:
1. **USB (OTG / USB-C)** – bezpośrednie połączenie CDC-ACM bez roota.
2. **Wi-Fi** – WebSocket (`ws://<host>:5026/scpi`, zalecane) oraz Raw TCP (`tcp://<host>:5025`).
3. **BLE (Bluetooth Low Energy)** – natywna komunikacja GATT z modułem ESP32-C3/S3 OpenOSC (bez zewnętrznego mostka Pythona `ble_scpi.py`).

---

## 2. Co zostało już zaimplementowane i przetestowane (buildy w GitHub Actions + testy UI na Samsung Galaxy S26 Ultra)

Projekt Gradle (Kotlin DSL, AGP 8.7.3, Kotlin 2.0.21, Compose BOM, minSdk 26, targetSdk 35) buduje się poprawnie w CI:

- **Konfiguracja, CI, Ikona & Uprawnienia:**
  - `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `.gitignore`, `README.md`.
  - `.github/workflows/build.yml` – workflow GitHub Actions (JDK 17 + Gradle 8.10.2, buduje `app-debug.apk` bez `gradle-wrapper.jar`). Automatycznie podbija wersję `0.2.0-alpha` -> `+0.0.1` na każdy commit (`git rev-list --count HEAD`, offset `25`), publikuje GitHub Release dla tagów `v*` oraz cache'uje stały keystore `app/alpha-debug.jks` (`actions/cache@v4`), dzięki czemu kolejne APK aktualizują zainstalowaną aplikację bez odinstalowywania.
  - `app/src/main/AndroidManifest.xml` (USB Host, `INTERNET`, `ACCESS_NETWORK_STATE`, `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `usesCleartextTraffic="true"`, ikony `ic_launcher` / `ic_launcher_round`).
  - `app/src/main/res/xml/device_filter.xml` (filtr USB dla STMicro CDC `VID=0x0483`, `PID=0x572A` / `1155:22314`).
  - Ikona adaptacyjna wektorowa: `res/drawable/ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `res/mipmap-anydpi-v26/ic_launcher.xml` i `ic_launcher_round.xml`.
- **Modele danych (`com.zoyi.openosc.model`):**
  - `DeviceState.kt` – port `ChannelState`, `TriggerState`, `Telemetry`, `DeviceState`, `DeviceCaps` (z parserem `SYST:CAP?`) oraz `MeterMode` (`SCOP`, `DMM`, `GEN`) z `../zoyi_gui-main/core/devicestate.h`.
  - `WaveFrame.kt` – port `ChannelFrame`, `WaveFrame`, `CODES_PER_DIV = 80.0 / 3.0` oraz **kompletny parser binarny `WaveBlockParser.parseBlock()`** dla `WAV:FRAM?` / `WAV:VIEW?` / `WAV:ENV?` (zarówno 1 B/pkt jak i 2 B/pkt w trybie Peak min/max), przeniesiony z `../zoyi_gui-main/core/framepump.cpp`.
  - `DecodeModels.kt` – modele i parser CSV (`DecodeCsvParser`) dla 13 protokołów dekodera SCPI OpenOSC (`UART`, `RS232`, `RS485`, `I2C`, `SPI`, `LIN`, `CAN`, `MODBUS`, `ONEWIRE`, `DMX512`, `WS2812`, `IR`, `MDIO`) z `../OpenOSC-main/src/scpi/decode.cpp`.
- **Matematyka i DSP (`com.zoyi.openosc.math`):**
  - `Lanczos.kt` – wierny port `../zoyi_gui-main/core/lanczos.h` (jądro Lanczosa `a = 10`, tablica `512` kroków/jednostkę, normalizacja przy brzegach).
- **Warstwa transportu (`com.zoyi.openosc.transport`):**
  - `ScpiTransport.kt` – wspólny interfejs (`state: StateFlow<TransportState>`, `incomingBytes: Flow<ByteArray>`, `connect`, `write`, `disconnect`) oraz `TransportTarget` (`Usb`, `WebSocket`, `Tcp`, `Ble`).
  - `UsbCdcTransport.kt` – `usb-serial-for-android` (`CdcAcmSerialDriver`, `0x0483:0x572A`, 115200 8N1, DTR=true, 200 ms settle) + **automatyczny dialog zgody `UsbManager.requestPermission()`** (`FLAG_MUTABLE` na API 31+).
  - `WifiTransport.kt` – `OkHttp` WebSocket (`pingInterval = 5s`) + `java.net.Socket` Raw TCP + **bindowanie `SocketFactory` do aktywnej sieci `TRANSPORT_WIFI`** (żeby tryb AP `192.168.4.1` działał mimo włączonego 5G/LTE).
  - `BleGattTransport.kt` – natywna implementacja `BluetoothGatt` ze zweryfikowanymi UUID z `../OpenOSC-main/src/esp32/ble_scpi.py` (Nordic UART Service `6e400001-...`, RX `6e400002-...`, TX `6e400003-...`), zserializowanym zapisem chunków (`Mutex` + `onCharacteristicWrite` + `WRITE_TYPE_DEFAULT`), negocjacją MTU 247 i `scanOpenOscDevices()`.
- **Silnik SCPI & ViewModel (`com.zoyi.openosc.scpi` + `ScopeViewModel.kt`):**
  - `ScpiClient.kt` – dwutorowa kolejka (`uiQueue` z priorytetem + `pumpQueue`), *coalescing* po kluczu, parser odpowiedzi tekstowych (`\n`) oraz bloków binarnych IEEE-488.2 (`#<d><len><data>\n`).
  - `FramePump.kt` – szkielet pod `SYST:CAP?`.
  - `ScopeViewModel.kt` – centralny `AndroidViewModel`:
    - Zarządza cyklem życia transportów, `ScpiClient`, `FramePump`, konsolą SCPI (`_consoleLines`).
    - Po połączeniu odpytuje `*IDN?`, `SYST:MODE?`, `SYST:CAP?`.
    - W trybie `SCOPE` pobiera `WAV:FRAM?` / `WAV:VIEW?` oraz `DEC:RES?` / `DEC:DATA?` (gdy dekoder aktywny); w trybie `DMM` odpytuje `SYST:DMM:RES?` co 250 ms (4 Hz) i parsuje wyniki (w tym `OL`).
    - Zawiera **ciągły tryb Demo na żywo** (domyślnie **OFF**, włączany przyciskiem **`DEMO`** na `TopInstrumentBar` gdy rozłączony): `SCOP` (~30 fps animacja CH1/CH2 + demo dekodera `BUS`) oraz `DMM` (4 Hz dla wszystkich funkcji z `HOLD` i `REL`).
    - Obsługuje pełne komendy SCPI dla `Scope` (V/div, Offset, AC/DC, Probe `1x/10x/100x`, Roll, Trigger Source/Slope/Sweep/NREJ/Force), `Decode` (`DEC:*`), `DMM` (`CONF:*`, `HOLD`, `REL`, `AUTO`) i `GEN` (`OUTP`, `SOUR:FUNC`, `SOUR:FREQ`).
- **UI (`com.zoyi.openosc.ui` + `MainActivity.kt`):**
  - `ui/theme/Theme.kt` – motyw AMOLED Dark (`#05070A`) z `CompositionLocalProvider(LocalContentColor provides ZoyiColors.TextPrimary)` (eliminuje problem czarnego tekstu na ciemnym tle).
  - `ui/components/TopInstrumentBar.kt` – kompaktowy pasek ze statusem połączenia, przełącznikiem `SCOP`/`DMM`/`GEN`, `RUN`/`STOP`, `SING`, `AUTO`, przyciskiem **`DEMO`** (OFF/ON) oraz konsolą SCPI `>_`.
  - `ui/components/ScpiConsoleDialog.kt` – podgląd ruchu SCPI na żywo + ręczne wysyłanie komend i zapytań (`?`).
  - `ui/components/DecodeLogDialog.kt` – tabela zdekodowanych ramek (czas, typ, HEX, ASCII).
  - `ui/components/ExportDialog.kt` + `export/DataExporter.kt` – zbieranie danych DMM (`REC ●` do 50 000 próbek) oraz eksport przez Android SAF (`CreateDocument`) do formatów **CSV**, **JSON** (przebiegi / logi DMM / dekoder `BUS`) i **PNG 1080p** (renderowany zrzut wykresu oscyloskopu).
  - `ui/components/FirmwareUpdateDialog.kt` + `firmware/FirmwareUpdater.kt` – automatyczne sprawdzanie aktualizacji `bve/OpenOSC` na GitHubie (monit `↑ FW`) oraz wgrywanie firmware przez **USB OTG** (`MMEM:UPL:DATA` + `MMEM:UPL:END?` z weryfikacją CRC32).
  - `ui/scope/ScopeScreen.kt` – responsywny ekran oscyloskopu (Landscape: `232.dp` `ControlDock` po prawej; Portrait: na dole):
    - Płynny 120 Hz **pinch-to-zoom** (tryb ciągły lub **skokowy 1-2-5**), **pan w poziomie**, **przeciąganie poziomu wyzwalania w pionie**, **double-tap reset** (zaimplementowane poprawnie przez `pointerInput(Unit)` + `rememberUpdatedState`).
    - `OverviewStrip` zsynchronizowany z zoomem/panem.
    - Pełny `MeasurementBar` (przełącznik `CH1`/`CH2`, `Freq`, `T`, `Vpp`, `RMS`, `Avg`, `Max`, `Min`, `Duty`, `Pts`, `Seq`).
    - Przebudowany, kontrastowy `ControlDock` z kompaktowymi kontrolkami (`DockToggleRow`, `DockChip`, `DockActionBtn`) dla `CH1`, `CH2`, `TIME`, `TRIG`, `BUS`.
  - `ui/dmm/DmmScreen.kt` – multimetr z dużym odczytem AMOLED, wykresem trendu `210.dp` (siatka, skala Y, gradient, pinch-to-zoom i cofanie historii), `AUTO`/`HOLD`/`REL` i siatką funkcji.
  - `ui/gen/GenScreen.kt` – generator z podglądem sygnału na żywo (`GenWaveformPreview` reagujący na kształt, `Duty` dla `SQU`/`PULS`/`TRI` oraz `OUTPUT ON/OFF`).
  - `ui/WaveCanvas.kt` – siatka 10×8, CH1/CH2, Peak min/max, interpolacja Lanczosa, zoom/pan z `clipRect`.
  - `ui/ConnectionSheet.kt` – `ConnectionDialog` z zakładkami **USB**, **Wi-Fi** (`openosc.local`, `192.168.4.1`, WebSocket :5026, Raw TCP :5025) oraz **BLE** (`scanOpenOscDevices()`).
  - `MainActivity.kt` – `enableEdgeToEdge()`, `safeDrawingPadding()`, runtime launcher uprawnień BLE (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`).

---

## 3. Co zostało jeszcze do dokończenia (następne kroki)

1. **Testy i dopracowanie na żywym mierniku (USB / Wi-Fi / BLE):**
   - Sprawdzić w konsoli `>_` rzeczywiste odpowiedzi `*IDN?`, `SYST:CAP?`, `WAV:FRAM?` / `WAV:VIEW?` i `SYST:DMM:RES?`.
   - W `ScopeViewModel.kt` dopisać obsługę `SYST:DMM:STAT?` (statystyki min/max/avg z miernika), `CONF:*` w `GenScreen` (m.in. bezpieczna zmiana kształtu z wyłączeniem `OUTP 0` -> `SOUR:FUNC` -> `OUTP 1`, jak w `../zoyi_gui-main/ui/genpanel.h`, oraz suwaki `SOUR:VOLT:LOW/HIGH` i `Duty` wysyłane do miernika).
   - W `FramePump.kt` / `ScopeViewModel.kt` dodać rotacyjny polling `DeviceState` (żeby kręcenie gałkami fizycznie na mierniku aktualizowało UI w aplikacji).
   - W `WifiTransport.kt` dodać wykrywanie mDNS przez `NsdManager` dla `openosc.local`.
   - W `BleGattTransport.kt` dodać obsługę ewentualnego parowania (`device.createBond()`) jeśli firmware ESP32 wymaga bondingu.
2. **Stabilność `ScpiClient.kt`:**
   - Dodać pełny pipelining (depth=8 dla pump lane), automatyczne sprawdzanie `SYST:ERR?` po komendach `set` oraz mechanizm **resync** (`*ESE <tok>` + `*ESE?`) z `../zoyi_gui-main/core/scpiclient.cpp`.
3. **Brakujące funkcje z aplikacji desktopowej:**
   - **Kursory A/B** (czas i napięcie + delta) oraz tryb **XY** i **Persistence** w `WaveCanvas.kt`.
   - **Przeciąganie znaczników GND kanałów** bezpośrednio na lewej krawędzi `WaveCanvas`.
   - **`AnalysisScreen`** (FFT `WAV:SPEC?` i Bode `BODE:STAT?` / `BODE:DATA?` z `../zoyi_gui-main/ui/analysispanel.h`).
   - **`CalWizardScreen`** (kreator kalibracji z `../zoyi_gui-main/ui/calwizard.h`).
   - **Eksport CSV** (ramka / historia DMM przez Android SAF) oraz **zrzut ekranu miernika (`DISP:DATA?`)** z udostępnianiem PNG.
   - **Auto-reconnect** po przełączeniu trybu, jeśli miernik nie ma włączonego `SYST:PAR ON`.
