# AGENT_HANDOFF.md — ZOYI OpenOSC Native Android App

Ten dokument zawiera kompletny kontekst dla agenta AI / programisty kontynuującego pracę na PC (Android Studio / Gradle).

---

## 1. Cel projektu
Stworzenie **natywnej aplikacji Android** (Kotlin + Jetpack Compose) dla mierników **ZOYI ZT703S / ZT706S** z firmware **OpenOSC** (≥ 0.21.9), zapewniającej pełną funkcjonalność aplikacji desktopowej z sąsiedniego folderu `../zoyi_gui-main` (C++17 / Qt 6) oraz obsługę trzech sposobów komunikacji:
1. **USB (OTG / USB-C)** – bezpośrednie połączenie CDC-ACM bez roota.
2. **Wi-Fi** – WebSocket (`ws://<host>:5026/scpi`, zalecane) oraz Raw TCP (`tcp://<host>:5025`).
3. **BLE (Bluetooth Low Energy)** – natywna komunikacja GATT z modułem ESP32-C3 OpenOSC (bez zewnętrznego mostka Pythona `ble_scpi.py`).

---

## 2. Co zostało już zrobione (Faza 0 + warstwa transportu, parsery, Lanczos i bazowe UI)

Utworzono gotowy szkielet projektu Gradle (Kotlin DSL, AGP 8.7.3, Kotlin 2.0.21, Compose BOM, minSdk 26, targetSdk 35):

- **Konfiguracja, CI & Uprawnienia:**
  - `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`
  - `.github/workflows/build.yml` – gotowy workflow GitHub Actions (JDK 17 + Gradle 8.10.2, buduje `app-debug.apk` bez potrzeby trzymania `gradle-wrapper.jar` w repozytorium).
  - `app/src/main/AndroidManifest.xml` (USB Host, `INTERNET`, `ACCESS_NETWORK_STATE`, `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `usesCleartextTraffic="true"`)
  - `app/src/main/res/xml/device_filter.xml` (filtr USB dla STMicro CDC `VID=0x0483`, `PID=0x572A` / `1155:22314`)
- **Modele danych (`com.zoyi.openosc.model`):**
  - `DeviceState.kt` – port `ChannelState`, `TriggerState`, `Telemetry`, `DeviceState`, `DeviceCaps` (z parserem `SYST:CAP?`) oraz `MeterMode` (`SCOP`, `DMM`, `GEN`) z `../zoyi_gui-main/core/devicestate.h`.
  - `WaveFrame.kt` – port `ChannelFrame`, `WaveFrame`, `CODES_PER_DIV = 80.0 / 3.0` oraz **kompletny parser binarny `WaveBlockParser.parseBlock()`** dla `WAV:FRAM?` / `WAV:VIEW?` / `WAV:ENV?` (zarówno 1 B/pkt jak i 2 B/pkt w trybie Peak min/max), wiernie przeniesiony z `../zoyi_gui-main/core/framepump.cpp`.
- **Matematyka i DSP (`com.zoyi.openosc.math`):**
  - `Lanczos.kt` – wierny port `../zoyi_gui-main/core/lanczos.h` (jądro Lanczosa `a = 10`, tablica `512` kroków/jednostkę, normalizacja przy brzegach).
- **Warstwa transportu (`com.zoyi.openosc.transport`):**
  - `ScpiTransport.kt` – wspólny interfejs (`state: StateFlow<TransportState>`, `incomingBytes: Flow<ByteArray>`, `connect`, `write`, `disconnect`) oraz `TransportTarget` (`Usb`, `WebSocket`, `Tcp`, `Ble`).
  - `UsbCdcTransport.kt` – implementacja na `usb-serial-for-android` (`CdcAcmSerialDriver`, `0x0483:0x572A`, 115200 8N1, DTR=true, 200 ms settle po otwarciu).
  - `WifiTransport.kt` – implementacja `OkHttp` WebSocket (`pingInterval = 5s`) oraz `java.net.Socket` Raw TCP.
  - `BleGattTransport.kt` – natywna implementacja `BluetoothGatt` ze zweryfikowanymi UUID z `../OpenOSC-main/src/esp32/ble_scpi.py` (Nordic UART Service `6e400001-...`, RX `6e400002-...`, TX `6e400003-...`), zserializowanym zapisem chunków (`Mutex` + `onCharacteristicWrite` + `WRITE_TYPE_DEFAULT`), negocjacją MTU 247 i metodą `scanOpenOscDevices()`.
- **Silnik SCPI (`com.zoyi.openosc.scpi`):**
  - `ScpiClient.kt` – dwutorowa kolejka (`uiQueue` z priorytetem + `pumpQueue`), *coalescing* po kluczu, parser odpowiedzi tekstowych (`\n`) oraz bloków binarnych IEEE-488.2 (`#<d><len><data>\n`).
  - `FramePump.kt` – szkielet pod `SYST:CAP?` i cykliczne pobieranie ramek/stanu.
- **UI (`com.zoyi.openosc.ui` + `MainActivity.kt`):**
  - `ui/theme/Theme.kt` – motyw AMOLED Dark (`#05070A`) zoptymalizowany pod Samsung Galaxy S26 Ultra (kolory CH1/CH2/Trigger, czcionki `tnum` dla stabilnych odczytów).
  - `ui/components/TopInstrumentBar.kt` – wąski górny pasek z statusem połączenia, przełącznikiem trybów (`SCOP` / `DMM` / `GEN`) oraz szybkimi przyciskami `RUN/STOP`, `SINGLE`, `AUTO`.
  - `ui/components/ScpiConsoleDialog.kt` – podgląd ruchu SCPI na żywo (`->` / `<-`) oraz ręczne wysyłanie komend.
  - `ui/scope/ScopeScreen.kt` – responsywny ekran oscyloskopu (Landscape: `WaveCanvas` + `ControlDock` po prawej pod kciuk; Portrait: `ControlDock` na dole), z `OverviewStrip`, `MeasurementBar`, plakietkami kanałów i przeciąganiem poziomu wyzwalania.
  - `ui/dmm/DmmScreen.kt` – ekran Multimetru z dużym odczytem AMOLED, wykresem trendu (`DmmTrendChart`), przełącznikami `AUTO`/`HOLD`/`REL` i siatką funkcji.
  - `ui/gen/GenScreen.kt` – ekran Generatora z przyciskiem `OUTPUT ON/OFF`, wyborem kształtu fali, częstotliwością i suwakiem Duty.
  - `ui/WaveCanvas.kt` – renderowanie siatki 10×8, obu kanałów CH1/CH2 (w tym tryb Peak min/max oraz interpolacja `LanczosKernel.curve()`), linia poziomu wyzwalania.
  - `ui/ConnectionSheet.kt` – okno dialogowe `ConnectionDialog` z zakładkami **USB**, **Wi-Fi** (`openosc.local`, `192.168.4.1`, WebSocket :5026, Raw TCP :5025) oraz **BLE** (z przyciskiem skanowania `BleGattTransport.scanOpenOscDevices()`).
  - `ScopeViewModel.kt` – centralny `AndroidViewModel` zarządzający cyklem życia transportów, `ScpiClient`, `FramePump`, pętlą akwizycji `WAV:FRAM?`/`WAV:VIEW?` oraz stanem UI (`StateFlow`).
  - `MainActivity.kt` – `enableEdgeToEdge()`, `safeDrawingPadding()` (obsługa wycięcia aparatu/gestów S26 Ultra), integracja `ScopeViewModel` i wszystkich ekranów.

> **Uwaga:** Projekt był tworzony na urządzeniu mobilnym bez zainstalowanego JDK/Gradle/Android SDK, więc **nie był jeszcze kompilowany**. Pierwszym krokiem na PC powinno być uruchomienie `./gradlew assembleDebug` (lub otwarcie w Android Studio) i wygenerowanie `gradle-wrapper.jar` (np. przez Android Studio Sync).

---

## 3. Kluczowe założenia architektoniczne (Źródło prawdy: `../zoyi_gui-main` i `../OpenOSC-main`)

Podczas implementacji kolejnych modułów traktuj kod C++ w `../zoyi_gui-main` (oraz `../OpenOSC-main/src/esp32/ble_scpi.py`) jako specyfikację protokołu i zachowania:

1. **Protokół SCPI i kolejkowanie (`../zoyi_gui-main/core/scpiclient.cpp`):**
   - Komendy UI (*UI lane*) mają bezwzględne pierwszeństwo przed odświeżaniem wykresu (*Pump lane*), aby gesty/zmiana V/div nie czekały za ramką.
   - Po komendach `set` (nie-quiet) należy wysłać `SYST:ERR?` i obsłużyć kody błędów.
   - W przypadku timeoutu / desynchronizacji zaimplementuj mechanizm **resync** (`*ESE <tok>` + `*ESE?` aż przyjdą 2 kolejne `<tok>`, potem `*ESE 0`).
   - Przy przełączaniu trybów (`SYST:MODE SCOP|DMM|GEN`): jeśli firmware obsługuje `SYST:PAR ON` (OpenOSC ≥ 0.22.10), połączenie zostaje otwarte; w przeciwnym razie USB rozłącza się i trzeba polegać na auto-reconnect.
   - Dla łącz bezprzewodowych (`transport.isWireless == true`): ograniczaj liczbę punktów ramki do ~400 (używając `WAV:VIEW?` jeśli `caps.view == true`) i stosuj *throttling* pollingu w tle.

2. **Pętla akwizycji (`../zoyi_gui-main/core/framepump.cpp`):**
   - `WaveBlockParser.parseBlock()` jest już gotowy w `WaveFrame.kt`. Pozostaje dodać w `FramePump.kt` pętlę pobierania: `WAV:FRAM?` / `WAV:VIEW?`, `WAV:ENV?`, `WAV:MEAS?`, rotacyjne odpytywanie `DeviceState` oraz utrzymywanie jednego `ScpiClient` + `FramePump` w `ViewModel` zamiast tworzenia ich doraźnie w `MainActivity`.

3. **Ważne detale Androida do dokończenia w transportach:**
   - **BLE (`BleGattTransport.kt`):**
     - UUID i chunked write są już zaimplementowane i zweryfikowane z `../OpenOSC-main/src/esp32/ble_scpi.py` (`pair=True`, `response=True`).
     - Pozostaje podpiąć `scanOpenOscDevices()` pod przycisk skanowania w `ConnectionDialog` oraz obsługę runtime permissions (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`) i ewentualnego `device.createBond()`, jeśli firmware wymaga parowania.
   - **Wi-Fi (`WifiTransport.kt`):**
     - Dodaj `NsdManager` do automatycznego wykrywania `openosc.local`.
     - Przy łączeniu z AP miernika (`192.168.4.1`, brak dostępu do internetu) użyj `ConnectivityManager.requestNetwork` (transport `TRANSPORT_WIFI`) i przekaż `network.socketFactory` do `WifiTransport`, aby Android nie kierował ruchu przez LTE/5G.
   - **USB (`UsbCdcTransport.kt`):**
     - Dodaj obsługę `PendingIntent` dla `UsbManager.requestPermission()` oraz `BroadcastReceiver` dla `ACTION_USB_DEVICE_ATTACHED` / `DETACHED` (obecnie `UsbCdcTransport.connect` rzuca `SecurityException`, jeśli brak zgody).

---

## 4. Plan dalszych prac (krok po kroku dla agenta na PC)

1. **Krok 1 – Weryfikacja buildu:**
   - Otwórz `zoyi_android` w Android Studio, zsynchronizuj Gradle i uruchom `:app:assembleDebug`.
2. **Krok 2 – Dokończenie Transportów & `ScopeViewModel`:**
   - Przenieś zarządzanie `ScpiTransport`, `ScpiClient` i `FramePump` do `ViewModel` (`StateFlow<WaveFrame>`).
   - Dodaj `UsbPermissionHelper`, podepnij `BleGattTransport.scanOpenOscDevices()` + uprawnienia runtime BLE w `ConnectionDialog`, dodaj mDNS `NsdManager` oraz historię ostatnich połączeń.
3. **Krok 3 – Pełny `ScpiClient` + `FramePump` + `Measure.kt`:**
   - Dokończ pipelining, `SYST:ERR?`, `*ESE` resync w `ScpiClient.kt`.
   - Zaimplementuj pełną pętlę w `FramePump.kt`.
   - Przenieś obliczenia z `../zoyi_gui-main/core/measure.cpp` do `math/Measure.kt`.
4. **Krok 4 – Pełny UI Oscyloskopu:**
   - Rozbuduj `WaveCanvas.kt` o gesty (pinch-to-zoom, pan, przeciąganie tagów GND/Trigger, kursory A/B, persistence, XY, Roll).
   - Dodaj `OverviewStrip`, `MeasBar`, `ControlDock`.
5. **Krok 5 – Panele DMM i Generatora:**
   - `DmmScreen` (`SYST:DMM:RES?` 4 Hz / `STAT?` 1 Hz, `CONF:*`, wykres trendu, logowanie CSV przez SAF).
   - `GenScreen` (`SOUR:*`, `OUTP`).
6. **Krok 6 – Analiza, Kalibracja i Eksport:**
   - `AnalysisScreen` (FFT `WAV:SPEC?`, Bode `BODE:STAT?`/`DATA?`), `CalWizardScreen`, zrzuty ekranu `DISP:DATA?` (PNG + Share), eksport CSV, konsola SCPI.
