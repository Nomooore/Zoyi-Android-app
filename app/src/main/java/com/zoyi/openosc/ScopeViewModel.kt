package com.zoyi.openosc

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zoyi.openosc.data.UserPreferences
import com.zoyi.openosc.export.DataExporter
import com.zoyi.openosc.export.DmmLogEntry
import com.zoyi.openosc.export.ExportFormat
import com.zoyi.openosc.firmware.FirmwareCheckState
import com.zoyi.openosc.firmware.FirmwareUpdater
import com.zoyi.openosc.firmware.FirmwareUploadState
import com.zoyi.openosc.model.AnalysisParser
import com.zoyi.openosc.model.BodeData
import com.zoyi.openosc.model.BodePoint
import com.zoyi.openosc.model.BodeStatus
import com.zoyi.openosc.model.CalKind
import com.zoyi.openosc.model.CalWizardState
import com.zoyi.openosc.model.ChannelFrame
import com.zoyi.openosc.model.DecodeCsvParser
import com.zoyi.openosc.model.DecodeEvent
import com.zoyi.openosc.model.DecodeProtocol
import com.zoyi.openosc.model.DecodeState
import com.zoyi.openosc.model.DeviceCaps
import com.zoyi.openosc.model.DeviceState
import com.zoyi.openosc.model.MeterMode
import com.zoyi.openosc.model.MeterScreenshotState
import com.zoyi.openosc.model.SpectrumData
import com.zoyi.openosc.model.TriggerSweep
import com.zoyi.openosc.model.WaveBlockParser
import com.zoyi.openosc.model.WaveFrame
import com.zoyi.openosc.scpi.FramePump
import com.zoyi.openosc.scpi.ScpiClient
import com.zoyi.openosc.service.MeterConnectionService
import com.zoyi.openosc.transport.BleGattTransport
import com.zoyi.openosc.transport.ScpiTransport
import com.zoyi.openosc.transport.TransportState
import com.zoyi.openosc.transport.TransportTarget
import com.zoyi.openosc.transport.UsbCdcTransport
import com.zoyi.openosc.transport.WifiTransport
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Central ViewModel managing transport lifecycle, ScpiClient, FramePump,
 * live WaveFrame / DeviceState streams, DMM live readings, and interactive Demo mode.
 */
class ScopeViewModel(app: Application) : AndroidViewModel(app) {

    val prefs = UserPreferences(app)
    val usbTransport = UsbCdcTransport(app)
    val wifiTransport = WifiTransport(app)
    val bleTransport = BleGattTransport(app)

    private var activeTransport: ScpiTransport = usbTransport
    private var scpiClient: ScpiClient? = null
    private var framePump: FramePump? = null
    private var transportCollectJob: Job? = null
    private var trafficCollectJob: Job? = null
    private var acqLoopJob: Job? = null
    private var demoLoopJob: Job? = null
    private var analysisPollJob: Job? = null
    private var calPollJob: Job? = null
    private var autoReconnectJob: Job? = null

    private var lastConnectedTarget: TransportTarget? = null
    @Volatile private var manualDisconnect = false
    @Volatile private var modeSwitchAtMs = 0L
    @Volatile private var modeSwitchUntilMs = 0L
    @Volatile private var reconnectAttempts = 0

    private val _transportState = MutableStateFlow<TransportState>(TransportState.Disconnected)
    val transportState: StateFlow<TransportState> = _transportState.asStateFlow()

    private val _activeMode = MutableStateFlow(MeterMode.SCOPE)
    val activeMode: StateFlow<MeterMode> = _activeMode.asStateFlow()

    private val _isRunning = MutableStateFlow(true)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _demoEnabled = MutableStateFlow(false)
    val demoEnabled: StateFlow<Boolean> = _demoEnabled.asStateFlow()

    private val _isDarkTheme = MutableStateFlow(prefs.isDarkTheme)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _useLanczos = MutableStateFlow(prefs.useLanczos)
    val useLanczos: StateFlow<Boolean> = _useLanczos.asStateFlow()

    private val _steppedZoom = MutableStateFlow(prefs.steppedZoom)
    val steppedZoom: StateFlow<Boolean> = _steppedZoom.asStateFlow()

    private val _persistenceEnabled = MutableStateFlow(prefs.persistenceEnabled)
    val persistenceEnabled: StateFlow<Boolean> = _persistenceEnabled.asStateFlow()

    private val _spectrumData = MutableStateFlow<SpectrumData?>(null)
    val spectrumData: StateFlow<SpectrumData?> = _spectrumData.asStateFlow()

    private val _bodeStatus = MutableStateFlow(BodeStatus())
    val bodeStatus: StateFlow<BodeStatus> = _bodeStatus.asStateFlow()

    private val _bodeData = MutableStateFlow<BodeData?>(null)
    val bodeData: StateFlow<BodeData?> = _bodeData.asStateFlow()

    private val _calWizardState = MutableStateFlow(CalWizardState())
    val calWizardState: StateFlow<CalWizardState> = _calWizardState.asStateFlow()

    private val _meterScreenshotState = MutableStateFlow(MeterScreenshotState())
    val meterScreenshotState: StateFlow<MeterScreenshotState> = _meterScreenshotState.asStateFlow()

    private var lastNotifUpdateMs = 0L

    fun toggleTheme() {
        val next = !_isDarkTheme.value
        _isDarkTheme.value = next
        prefs.isDarkTheme = next
    }

    fun setUseLanczos(enabled: Boolean) {
        _useLanczos.value = enabled
        prefs.useLanczos = enabled
    }

    fun setSteppedZoom(enabled: Boolean) {
        _steppedZoom.value = enabled
        prefs.steppedZoom = enabled
    }

    fun setPersistenceEnabled(enabled: Boolean) {
        _persistenceEnabled.value = enabled
        prefs.persistenceEnabled = enabled
    }

    private fun refreshStatusNotification(force: Boolean = false) {
        val st = _transportState.value
        if (st !is TransportState.Connected) {
            MeterConnectionService.update(getApplication(), connected = false)
            return
        }
        val now = System.currentTimeMillis()
        if (!force && now - lastNotifUpdateMs < 900L) return
        lastNotifUpdateMs = now

        val title = "ZOYI Połączono • ${st.target.label}"
        val text = when (_activeMode.value) {
            MeterMode.DMM -> "Multimetr (${_dmmFunction.value}): ${_dmmPrimary.value} ${_dmmUnit.value}".trim()
            MeterMode.SCOPE -> "Oscyloskop (SCOP) • ${if (_isRunning.value) "RUN" else "STOP"}"
            MeterMode.GENERATOR -> "Generator sygnału (GEN)"
        }
        MeterConnectionService.update(getApplication(), connected = true, title = title, text = text)
    }

    private val _waveFrame = MutableStateFlow(WaveFrame())
    val waveFrame: StateFlow<WaveFrame> = _waveFrame.asStateFlow()

    private val _deviceState = MutableStateFlow(
        DeviceState().let { it.copy(trig = it.trig.copy(level = 0.0)) }
    )
    val deviceState: StateFlow<DeviceState> = _deviceState.asStateFlow()

    private val _caps = MutableStateFlow(DeviceCaps())
    val caps: StateFlow<DeviceCaps> = _caps.asStateFlow()

    private val _consoleLines = MutableStateFlow<List<String>>(emptyList())
    val consoleLines: StateFlow<List<String>> = _consoleLines.asStateFlow()

    private val _usbDevices = MutableStateFlow(usbTransport.discoverZoyiDevices())
    val usbDevices: StateFlow<List<TransportTarget.Usb>> = _usbDevices.asStateFlow()

    private val _bleDevices = MutableStateFlow<List<TransportTarget.Ble>>(emptyList())
    val bleDevices: StateFlow<List<TransportTarget.Ble>> = _bleDevices.asStateFlow()

    private val _bleScanning = MutableStateFlow(false)
    val bleScanning: StateFlow<Boolean> = _bleScanning.asStateFlow()

    // Live DMM state (updated by Demo mode when enabled or SCPI polling when connected)
    private val _dmmFunction = MutableStateFlow("DC V")
    val dmmFunction: StateFlow<String> = _dmmFunction.asStateFlow()

    private val _dmmPrimary = MutableStateFlow("----")
    val dmmPrimary: StateFlow<String> = _dmmPrimary.asStateFlow()

    private val _dmmUnit = MutableStateFlow("")
    val dmmUnit: StateFlow<String> = _dmmUnit.asStateFlow()

    private val _dmmSecondary = MutableStateFlow("Rozłączono")
    val dmmSecondary: StateFlow<String> = _dmmSecondary.asStateFlow()

    private val _dmmTrend = MutableStateFlow<List<Float>>(emptyList())
    val dmmTrend: StateFlow<List<Float>> = _dmmTrend.asStateFlow()

    private val _dmmLogging = MutableStateFlow(false)
    val dmmLogging: StateFlow<Boolean> = _dmmLogging.asStateFlow()

    private val _dmmLogEntries = MutableStateFlow<List<DmmLogEntry>>(emptyList())
    val dmmLogEntries: StateFlow<List<DmmLogEntry>> = _dmmLogEntries.asStateFlow()

    private var dmmLogStartMs = 0L
    private var dmmHold = false
    private var dmmRel = false
    private var dmmRelZero = 0.0
    private var lastRawDmmSample = 12.48

    private val _decodeState = MutableStateFlow(DecodeState())
    val decodeState: StateFlow<DecodeState> = _decodeState.asStateFlow()

    private val _firmwareCheckState = MutableStateFlow<FirmwareCheckState>(FirmwareCheckState.Idle)
    val firmwareCheckState: StateFlow<FirmwareCheckState> = _firmwareCheckState.asStateFlow()

    private val _firmwareUploadState = MutableStateFlow<FirmwareUploadState>(FirmwareUploadState.Idle)
    val firmwareUploadState: StateFlow<FirmwareUploadState> = _firmwareUploadState.asStateFlow()

    @Volatile
    private var isFirmwareUploading = false

    init {
        startDemoLoop()
    }

    fun checkFirmwareUpdates() {
        viewModelScope.launch {
            _firmwareCheckState.value = FirmwareCheckState.Checking
            val curCaps = _caps.value
            FirmwareUpdater.checkLatestRelease(curCaps.model).fold(
                onSuccess = { release ->
                    val currentFw = curCaps.fw
                    _firmwareCheckState.value = if (currentFw.isNotBlank() && !FirmwareUpdater.isNewerVersion(currentFw, release.version)) {
                        FirmwareCheckState.UpToDate(currentFw, release.tagName)
                    } else {
                        FirmwareCheckState.UpdateAvailable(currentFw.ifBlank { "?" }, release)
                    }
                },
                onFailure = { err ->
                    _firmwareCheckState.value = FirmwareCheckState.Error(err.message ?: "Błąd sieci")
                }
            )
        }
    }

    fun downloadAndFlashLatestFirmware() {
        val avail = _firmwareCheckState.value as? FirmwareCheckState.UpdateAvailable ?: return
        val url = avail.release.downloadUrl ?: return
        val name = avail.release.assetName ?: "openosc_update.bin"
        viewModelScope.launch {
            _firmwareUploadState.value = FirmwareUploadState.Downloading
            FirmwareUpdater.downloadAsset(url).fold(
                onSuccess = { bytes -> flashLocalFirmware(name, bytes) },
                onFailure = { err -> _firmwareUploadState.value = FirmwareUploadState.Failed(err.message ?: "Błąd pobierania") }
            )
        }
    }

    fun flashLocalFirmware(fileName: String, bytes: ByteArray) {
        val client = scpiClient ?: run {
            _firmwareUploadState.value = FirmwareUploadState.Failed("Brak połączenia USB")
            return
        }
        viewModelScope.launch {
            isFirmwareUploading = true
            try {
                FirmwareUpdater.uploadFirmwareOverUsb(client, fileName, bytes) { progress, sent, total ->
                    _firmwareUploadState.value = FirmwareUploadState.Uploading(progress, sent, total)
                }.fold(
                    onSuccess = { msg -> _firmwareUploadState.value = FirmwareUploadState.Success(msg) },
                    onFailure = { err -> _firmwareUploadState.value = FirmwareUploadState.Failed(err.message ?: "Błąd zapisu") }
                )
            } finally {
                isFirmwareUploading = false
            }
        }
    }

    fun toggleDmmLogging() {
        val next = !_dmmLogging.value
        if (next) {
            dmmLogStartMs = System.currentTimeMillis()
            _dmmLogEntries.value = emptyList()
        }
        _dmmLogging.value = next
    }

    private fun recordDmmSample(fnName: String, textVal: String, numVal: Double?, unit: String) {
        if (!_dmmLogging.value) return
        val now = System.currentTimeMillis()
        val elapsed = (now - dmmLogStartMs) / 1000.0
        val entry = DmmLogEntry(
            timestampMs = now,
            elapsedSec = elapsed,
            functionName = fnName,
            valueText = textVal,
            numericValue = numVal,
            unit = unit
        )
        _dmmLogEntries.value = (_dmmLogEntries.value + entry).takeLast(50_000)
    }

    fun buildExportBytes(format: ExportFormat): ByteArray {
        return when (format) {
            ExportFormat.SCOPE_CSV -> DataExporter.exportScopeCsv(_waveFrame.value, _deviceState.value)
            ExportFormat.SCOPE_JSON -> DataExporter.exportScopeJson(_waveFrame.value, _deviceState.value)
            ExportFormat.SCOPE_PNG -> DataExporter.exportScopePng(_waveFrame.value, _deviceState.value)
            ExportFormat.DMM_CSV -> DataExporter.exportDmmCsv(effectiveDmmLog())
            ExportFormat.DMM_JSON -> DataExporter.exportDmmJson(effectiveDmmLog())
            ExportFormat.DECODE_CSV -> DataExporter.exportDecodeCsv(_decodeState.value)
        }
    }

    private fun effectiveDmmLog(): List<DmmLogEntry> {
        val logged = _dmmLogEntries.value
        if (logged.isNotEmpty()) return logged
        val now = System.currentTimeMillis()
        val fn = _dmmFunction.value
        val unit = _dmmUnit.value
        return _dmmTrend.value.mapIndexed { idx, v ->
            DmmLogEntry(
                timestampMs = now - (_dmmTrend.value.size - idx) * 250L,
                elapsedSec = idx * 0.25,
                functionName = fn,
                valueText = "%.4f".format(v),
                numericValue = v.toDouble(),
                unit = unit
            )
        }
    }

    fun toggleDemoMode() {
        val next = !_demoEnabled.value
        _demoEnabled.value = next
        if (!next && _transportState.value !is TransportState.Connected) {
            _waveFrame.value = WaveFrame()
            _dmmPrimary.value = "----"
            _dmmUnit.value = ""
            _dmmSecondary.value = "Rozłączono"
            _dmmTrend.value = emptyList()
            _decodeState.value = _decodeState.value.copy(eventsCount = 0, status = "IDLE", events = emptyList())
        } else if (next) {
            _waveFrame.value = createDemoFrame(0.0, 1)
            _deviceState.value = _deviceState.value.copy(trig = _deviceState.value.trig.copy(level = 0.5))
        }
    }

    private fun startDemoLoop() {
        demoLoopJob?.cancel()
        demoLoopJob = viewModelScope.launch {
            var phase = 0.0
            var seq = 1
            var tick = 0
            val rng = Random(123)

            while (isActive) {
                if (_demoEnabled.value && _transportState.value !is TransportState.Connected) {
                    if (_activeMode.value == MeterMode.SCOPE && _isRunning.value) {
                        phase += 0.14
                        seq += 1
                        val cur = _waveFrame.value
                        val next = createDemoFrame(phase, seq).let { demo ->
                            demo.copy(
                                ch1 = demo.ch1.copy(
                                    valid = cur.ch1.valid,
                                    vdiv = cur.ch1.vdiv.takeIf { it > 0 } ?: 1.0,
                                    offs = cur.ch1.offs
                                ),
                                ch2 = demo.ch2.copy(
                                    valid = cur.ch2.valid,
                                    vdiv = cur.ch2.vdiv.takeIf { it > 0 } ?: 1.0,
                                    offs = cur.ch2.offs
                                )
                            )
                        }
                        _waveFrame.value = next
                        if (_decodeState.value.enabled && seq % 20 == 0) {
                            updateDemoDecodeEvents(seq)
                        }
                        delay(33L) // ~30 fps live demo waveform
                    } else if (_activeMode.value == MeterMode.DMM) {
                        tick += 1
                        updateDemoDmmSample(tick, rng)
                        delay(250L) // 4 Hz matching real SYST:DMM:RES? rate
                    } else {
                        delay(150L)
                    }
                } else {
                    delay(250L)
                }
            }
        }
    }

    private fun updateDemoDecodeEvents(seq: Int) {
        val dec = _decodeState.value
        val events = when (dec.protocol) {
            DecodeProtocol.UART, DecodeProtocol.RS232, DecodeProtocol.RS485 -> {
                val msg = "ZOYI OK #${seq / 20}"
                msg.mapIndexed { i, ch ->
                    DecodeEvent(
                        index = i + 1,
                        time = "+%.2f ms".format(Locale.US, i * 0.087),
                        type = "RX",
                        dataHex = "0x%02X".format(ch.code),
                        ascii = "'$ch'"
                    )
                }
            }
            DecodeProtocol.I2C -> listOf(
                DecodeEvent(1, "+0.02 ms", "START", "0x3C", info = "W ACK"),
                DecodeEvent(2, "+0.11 ms", "DATA", "0x00", info = "CMD ACK"),
                DecodeEvent(3, "+0.20 ms", "DATA", "0xAE", info = "DISP ON"),
                DecodeEvent(4, "+0.29 ms", "STOP", "--")
            )
            DecodeProtocol.CAN -> listOf(
                DecodeEvent(1, "+0.05 ms", "STD", "0x123", info = "DLC=4 DE AD BE EF"),
                DecodeEvent(2, "+0.42 ms", "STD", "0x201", info = "DLC=2 ${(seq % 99)} 00")
            )
            else -> listOf(
                DecodeEvent(1, "+0.04 ms", dec.protocol.scpiName, "0x55", ascii = "'U'"),
                DecodeEvent(2, "+0.12 ms", dec.protocol.scpiName, "0xAA")
            )
        }
        _decodeState.value = dec.copy(
            eventsCount = events.size,
            status = "DONE (DEMO)",
            events = events
        )
    }

    private fun updateDemoDmmSample(tick: Int, rng: Random) {
        val fn = _dmmFunction.value
        val wave = sin(tick * 0.25)
        val jitter = (rng.nextDouble() - 0.5) * 0.015

        val (raw, unitStr, fmt) = when (fn) {
            "DC V" -> Triple(12.48 + wave * 0.06 + jitter, "V DC", "%.3f")
            "AC V" -> Triple(230.2 + wave * 0.8 + jitter * 10.0, "V AC", "%.2f")
            "DC mV" -> Triple(48.5 + wave * 1.4 + jitter * 20.0, "mV DC", "%.2f")
            "AC mV" -> Triple(15.2 + wave * 0.9 + jitter * 10.0, "mV AC", "%.2f")
            "DC A" -> Triple(1.245 + wave * 0.03 + jitter * 0.5, "A DC", "%.3f")
            "AC A" -> Triple(0.842 + wave * 0.02 + jitter * 0.3, "A AC", "%.3f")
            "DC mA" -> Triple(24.6 + wave * 0.8 + jitter * 5.0, "mA DC", "%.2f")
            "AC mA" -> Triple(12.4 + wave * 0.5 + jitter * 4.0, "mA AC", "%.2f")
            "Ω" -> Triple(470.4 + wave * 0.6 + jitter * 5.0, "Ω", "%.2f")
            "Cont" -> Triple(0.35 + (rng.nextDouble() - 0.5) * 0.04, "Ω", "%.2f")
            "Diode" -> Triple(0.612 + wave * 0.004 + jitter * 0.1, "V", "%.3f")
            "Cap" -> Triple(100.4 + wave * 0.3 + jitter * 2.0, "nF", "%.2f")
            "Hz" -> Triple(1000.0 + wave * 0.4 + jitter * 3.0, "Hz", "%.2f")
            "Temp" -> Triple(24.6 + wave * 0.3 + jitter, "°C", "%.1f")
            else -> Triple(0.0, "", "%.3f")
        }

        lastRawDmmSample = raw
        val displayVal = if (dmmRel) raw - dmmRelZero else raw

        if (!dmmHold) {
            val formatted = fmt.format(displayVal)
            _dmmPrimary.value = formatted
            _dmmUnit.value = unitStr
            recordDmmSample(fn, formatted, displayVal, unitStr)

            val updatedTrend = (_dmmTrend.value + displayVal.toFloat()).takeLast(120)
            _dmmTrend.value = updatedTrend

            val tMin = updatedTrend.minOrNull() ?: displayVal.toFloat()
            val tMax = updatedTrend.maxOrNull() ?: displayVal.toFloat()
            val tAvg = updatedTrend.average().toFloat()
            _dmmSecondary.value = "MIN ${fmt.format(tMin)}   MAX ${fmt.format(tMax)}   AVG ${fmt.format(tAvg)}"
        }
    }

    fun selectDmmFunction(fn: String) {
        _dmmFunction.value = fn
        _dmmTrend.value = emptyList()
        dmmRel = false
        val scpiConf = when (fn) {
            "DC V" -> "CONF:VOLT:DC"
            "AC V" -> "CONF:VOLT:AC"
            "DC mV" -> "CONF:MVOL:DC"
            "AC mV" -> "CONF:MVOL:AC"
            "DC A" -> "CONF:CURR:DC"
            "AC A" -> "CONF:CURR:AC"
            "DC mA" -> "CONF:MCUR:DC"
            "AC mA" -> "CONF:MCUR:AC"
            "Ω" -> "CONF:RES"
            "Cont" -> "CONF:CONT"
            "Diode" -> "CONF:DIOD"
            "Cap" -> "CONF:CAP"
            "Hz" -> "CONF:VOLT:AC"
            "Temp" -> "CONF:TEMP"
            else -> null
        }
        scpiConf?.let { sendCommand(it) }
        if (fn == "Hz" || fn.startsWith("AC ")) {
            sendCommand("FUNC2 FREQ")
        }
    }

    fun setDmmHold(on: Boolean) {
        dmmHold = on
        sendCommand("SYST:DMM:HOLD ${if (on) 1 else 0}")
    }

    fun setDmmRel(on: Boolean) {
        dmmRel = on
        if (on) dmmRelZero = lastRawDmmSample
        sendCommand("SYST:DMM:REL ${if (on) 1 else 0}")
    }

    fun setDmmAuto(on: Boolean) {
        sendCommand("AUTO ${if (on) 1 else 0}")
    }

    fun refreshUsbDevices() {
        _usbDevices.value = usbTransport.discoverZoyiDevices()
    }

    fun scanBleDevices() {
        if (_bleScanning.value) return
        viewModelScope.launch {
            _bleScanning.value = true
            try {
                _bleDevices.value = bleTransport.scanOpenOscDevices(4000L)
            } catch (_: Exception) {
                _bleDevices.value = emptyList()
            } finally {
                _bleScanning.value = false
            }
        }
    }

    fun connect(target: TransportTarget) {
        autoReconnectJob?.cancel()
        autoReconnectJob = null
        disconnectInternal(manual = false)
        manualDisconnect = false
        lastConnectedTarget = target
        when (target) {
            is TransportTarget.WebSocket -> {
                prefs.lastWifiHost = target.host
                prefs.lastWifiPort = target.port
            }
            is TransportTarget.Tcp -> {
                prefs.lastWifiHost = target.host
                prefs.lastWifiPort = target.port
            }
            is TransportTarget.Ble -> {
                prefs.lastBleAddress = target.address
                prefs.lastBleName = target.name ?: ""
            }
            is TransportTarget.Usb -> Unit
        }
        val next: ScpiTransport = when (target) {
            is TransportTarget.Usb -> usbTransport
            is TransportTarget.WebSocket, is TransportTarget.Tcp -> wifiTransport
            is TransportTarget.Ble -> bleTransport
        }
        activeTransport = next

        transportCollectJob = viewModelScope.launch {
            next.state.collect { st ->
                if (st is TransportState.Connected) {
                    reconnectAttempts = 0
                    _transportState.value = st
                    refreshStatusNotification(force = true)
                    startSession(next)
                } else if (st is TransportState.Failed || st is TransportState.Disconnected) {
                    stopSession()
                    val switchingMode = !manualDisconnect && (System.currentTimeMillis() - modeSwitchAtMs) < 10_000L
                    if (switchingMode && reconnectAttempts < 3 && lastConnectedTarget != null) {
                        _transportState.value = TransportState.Connecting(lastConnectedTarget!!)
                        scheduleAutoReconnect()
                    } else {
                        _transportState.value = st
                        refreshStatusNotification(force = true)
                    }
                } else {
                    _transportState.value = st
                }
            }
        }

        viewModelScope.launch {
            next.connect(target)
        }
    }

    private fun scheduleAutoReconnect() {
        val target = lastConnectedTarget ?: return
        if (autoReconnectJob?.isActive == true) return
        reconnectAttempts++
        autoReconnectJob = viewModelScope.launch {
            delay(1500L)
            if (manualDisconnect) return@launch
            val resolvedTarget = if (target is TransportTarget.Usb) {
                refreshUsbDevices()
                _usbDevices.value.firstOrNull {
                    it.vendorId == target.vendorId && it.productId == target.productId
                } ?: _usbDevices.value.firstOrNull() ?: target
            } else {
                target
            }
            activeTransport.connect(resolvedTarget)
        }
    }

    fun disconnect() {
        autoReconnectJob?.cancel()
        autoReconnectJob = null
        disconnectInternal(manual = true)
    }

    private fun disconnectInternal(manual: Boolean) {
        manualDisconnect = manual
        val client = scpiClient
        if (manual && client != null) {
            viewModelScope.launch {
                runCatching { client.command("SYST:PAR OFF", quiet = true) }
            }
        }
        stopSession()
        transportCollectJob?.cancel()
        transportCollectJob = null
        MeterConnectionService.update(getApplication(), connected = false)
        viewModelScope.launch {
            activeTransport.disconnect()
            if (manual) {
                _transportState.value = TransportState.Disconnected
            }
        }
    }

    private fun startSession(transport: ScpiTransport) {
        val client = ScpiClient(transport).also { it.start() }
        val pump = FramePump(client)
        scpiClient = client
        framePump = pump

        trafficCollectJob = viewModelScope.launch {
            client.traffic.collect { line ->
                val updated = (_consoleLines.value + line).takeLast(200)
                _consoleLines.value = updated
            }
        }

        acqLoopJob = viewModelScope.launch {
            val idn = runCatching { client.queryText("*IDN?", timeoutMs = 2000L, quiet = false) }.getOrDefault("")
            // Keep USB/wireless link alive across SCOP/DMM/GEN mode changes on OpenOSC >= 0.22.10
            runCatching { client.command("SYST:PAR ON", quiet = true) }

            val switching = (System.currentTimeMillis() - modeSwitchAtMs) < 10_000L
            if (!switching) {
                runCatching {
                    val modeStr = client.queryText("SYST:MODE?", timeoutMs = 1500L, quiet = false).trim().uppercase()
                    when {
                        modeStr.contains("DMM") -> _activeMode.value = MeterMode.DMM
                        modeStr.contains("GEN") -> _activeMode.value = MeterMode.GENERATOR
                        modeStr.contains("SCOP") -> _activeMode.value = MeterMode.SCOPE
                    }
                }
            } else {
                // After reconnecting from mode switch, ensure meter is in the requested mode
                runCatching { client.command("SYST:MODE ${_activeMode.value.scpiName}", quiet = true) }
                delay(400L)
            }

            pump.probeCapabilities(idnReply = idn)
            _caps.value = pump.caps.value
            if (pump.caps.value.fw.isNotBlank()) {
                checkFirmwareUpdates()
            }

            val frameCmd = if (transport.isWireless && pump.caps.value.view) {
                "WAV:VIEW?"
            } else {
                "WAV:FRAM?"
            }

            var decodePollTick = 0
            while (isActive && _transportState.value is TransportState.Connected) {
                if (isFirmwareUploading || System.currentTimeMillis() < modeSwitchUntilMs) {
                    delay(150L)
                    continue
                }
                when (_activeMode.value) {
                    MeterMode.SCOPE -> {
                        if (_isRunning.value) {
                            runCatching {
                                val raw = client.queryRaw(frameCmd, timeoutMs = 2500L, quiet = true)
                                WaveBlockParser.parseBlock(raw).onSuccess { parsed ->
                                    _waveFrame.value = _waveFrame.value.copy(
                                        stampMs = System.currentTimeMillis(),
                                        seq = parsed.seq,
                                        ch1 = parsed.ch1,
                                        ch2 = parsed.ch2
                                    )
                                }
                            }
                            if (_decodeState.value.enabled && (++decodePollTick % 10 == 0)) {
                                pollLiveDecode(client)
                            }
                            delay(if (transport.isWireless) 60L else 16L)
                        } else {
                            if (_decodeState.value.enabled && (++decodePollTick % 4 == 0)) {
                                pollLiveDecode(client)
                            }
                            delay(150L)
                        }
                    }

                    MeterMode.DMM -> {
                        runCatching {
                            val res = client.queryText("SYST:DMM:RES?", timeoutMs = 1500L, quiet = true)
                            applyLiveDmmResult(res)
                        }
                        delay(250L)
                    }

                    MeterMode.GENERATOR -> delay(250L)
                }
            }
        }
    }

    private fun applyLiveDmmResult(text: String) {
        val p = text.split(',')
        if (p.size < 10) return
        val fn = p[0].toIntOrNull() ?: return
        val value = p[1].toDoubleOrNull()
        val health = p[2].toIntOrNull() ?: 0
        val secondaryVal = p.getOrNull(3)?.toDoubleOrNull()?.takeIf { it.isFinite() }

        // OpenOSC ZOYI DMM measures frequency as secondary quantity on AC Voltage (CONF:VOLT:AC + FUNC2 FREQ)
        if (_dmmFunction.value == "Hz") {
            if (secondaryVal != null && secondaryVal > 0.0) {
                val (dispVal, dispUnit, fmt) = if (secondaryVal >= 1000.0) {
                    Triple(secondaryVal / 1000.0, "kHz", "%.3f")
                } else {
                    Triple(secondaryVal, "Hz", "%.2f")
                }
                val formatted = fmt.format(dispVal)
                _dmmPrimary.value = formatted
                _dmmUnit.value = dispUnit
                recordDmmSample("Hz", formatted, secondaryVal, "Hz")
                refreshStatusNotification(force = false)
                val updated = (_dmmTrend.value + secondaryVal.toFloat()).takeLast(120)
                _dmmTrend.value = updated
                val tMin = updated.minOrNull() ?: secondaryVal.toFloat()
                val tMax = updated.maxOrNull() ?: secondaryVal.toFloat()
                val acInfo = value?.takeIf { it.isFinite() }?.let { "AC %.2f V  •  ".format(it) } ?: ""
                _dmmSecondary.value = "${acInfo}MIN %.1f Hz  MAX %.1f Hz".format(tMin, tMax)
            } else {
                _dmmPrimary.value = "---"
                _dmmUnit.value = "Hz"
                val acInfo = value?.takeIf { it.isFinite() }?.let { "AC %.2f V • ".format(it) } ?: ""
                _dmmSecondary.value = "${acInfo}Podłącz sygnał AC (V AC + Hz)"
            }
            return
        }

        val unit = when (fn) {
            0, 1, 4, 8, 9 -> "V"
            2, 3 -> "Ω"
            5 -> "F"
            6, 7, 10, 11 -> "A"
            12 -> "°C"
            else -> ""
        }

        if (health == 6) {
            _dmmPrimary.value = "OL"
            _dmmUnit.value = unit
            return
        }

        if (value != null && value.isFinite()) {
            val formatted = if (fn == 12) "%.1f".format(value) else "%.4g".format(value)
            _dmmPrimary.value = formatted
            _dmmUnit.value = unit
            recordDmmSample(_dmmFunction.value, formatted, value, unit)
            refreshStatusNotification(force = false)
            val updated = (_dmmTrend.value + value.toFloat()).takeLast(120)
            _dmmTrend.value = updated
            val tMin = updated.minOrNull() ?: value.toFloat()
            val tMax = updated.maxOrNull() ?: value.toFloat()
            val tAvg = updated.average().toFloat()
            val freqPrefix = if (secondaryVal != null && secondaryVal > 0.0) "%.1f Hz  •  ".format(secondaryVal) else ""
            _dmmSecondary.value = "${freqPrefix}MIN %.3f  MAX %.3f  AVG %.3f".format(tMin, tMax, tAvg)
        }
    }

    private fun stopSession() {
        acqLoopJob?.cancel()
        acqLoopJob = null
        trafficCollectJob?.cancel()
        trafficCollectJob = null
        scpiClient?.stop()
        scpiClient = null
        framePump = null
    }

    fun sendCommand(cmd: String, coalesceKey: String? = null) {
        val client = scpiClient ?: return
        viewModelScope.launch {
            runCatching {
                if (cmd.trimEnd().endsWith("?")) {
                    client.queryText(cmd, quiet = false)
                } else {
                    client.command(cmd, coalesceKey = coalesceKey)
                }
            }
        }
    }

    fun setMode(mode: MeterMode) {
        val now = System.currentTimeMillis()
        modeSwitchAtMs = now
        modeSwitchUntilMs = now + 800L
        _activeMode.value = mode
        refreshStatusNotification(force = true)
        sendCommand("SYST:MODE ${mode.scpiName}")
    }

    fun toggleRunStop() {
        val next = !_isRunning.value
        _isRunning.value = next
        refreshStatusNotification(force = true)
        sendCommand(if (next) "RUN" else "STOP")
    }

    fun triggerSingle() {
        _isRunning.value = false
        sendCommand("SING")
    }

    fun triggerAuto() {
        sendCommand("AUT")
    }

    fun setTriggerLevel(volts: Double) {
        val trigCh = if (_deviceState.value.trig.source == 2) _waveFrame.value.ch2 else _waveFrame.value.ch1
        val vdiv = trigCh.vdiv.takeIf { it > 0.0 } ?: 1.0
        val maxAbs = (4.0 * vdiv).coerceAtLeast(4.0)
        val clamped = volts.coerceIn(-maxAbs, maxAbs)
        _deviceState.value = _deviceState.value.copy(
            trig = _deviceState.value.trig.copy(level = clamped)
        )
        sendCommand("TRIG:EDGE:LEV %.4f".format(Locale.US, clamped), coalesceKey = "TRIG_LEV")
    }

    fun setChannelEnabled(ch: Int, enabled: Boolean) {
        _waveFrame.value = if (ch == 0) {
            _waveFrame.value.copy(ch1 = _waveFrame.value.ch1.copy(valid = enabled))
        } else {
            _waveFrame.value.copy(ch2 = _waveFrame.value.ch2.copy(valid = enabled))
        }
        sendCommand("CHAN${ch + 1}:DISP ${if (enabled) 1 else 0}")
    }

    fun toggleChannelCoupling(ch: Int) {
        val currentAc = if (ch == 0) _deviceState.value.ch1.ac else _deviceState.value.ch2.ac
        val nextAc = !currentAc
        _deviceState.value = if (ch == 0) {
            _deviceState.value.copy(ch1 = _deviceState.value.ch1.copy(ac = nextAc))
        } else {
            _deviceState.value.copy(ch2 = _deviceState.value.ch2.copy(ac = nextAc))
        }
        sendCommand("CHAN${ch + 1}:COUP ${if (nextAc) "AC" else "DC"}")
    }

    fun stepChannelScale(ch: Int, dir: Int) {
        val ladder = listOf(0.01, 0.02, 0.05, 0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0)
        val cur = (if (ch == 0) _waveFrame.value.ch1.vdiv else _waveFrame.value.ch2.vdiv).takeIf { it > 0.0 } ?: 1.0
        val nearestIdx = ladder.indices.minByOrNull { kotlin.math.abs(ladder[it] - cur) } ?: 6
        val next = ladder[(nearestIdx + if (dir > 0) 1 else -1).coerceIn(0, ladder.lastIndex)]
        _waveFrame.value = if (ch == 0) {
            sendCommand("CHAN1:SCAL %.4f".format(Locale.US, next), coalesceKey = "CH1_SCAL")
            _waveFrame.value.copy(ch1 = _waveFrame.value.ch1.copy(vdiv = next))
        } else {
            sendCommand("CHAN2:SCAL %.4f".format(Locale.US, next), coalesceKey = "CH2_SCAL")
            _waveFrame.value.copy(ch2 = _waveFrame.value.ch2.copy(vdiv = next))
        }
    }

    fun stepTimeScale(dir: Int) {
        val ladder = listOf(
            10e-9, 20e-9, 50e-9,
            100e-9, 200e-9, 500e-9,
            1e-6, 2e-6, 5e-6,
            10e-6, 20e-6, 50e-6,
            100e-6, 200e-6, 500e-6,
            1e-3, 2e-3, 5e-3,
            10e-3, 20e-3, 50e-3,
            100e-3, 200e-3, 500e-3,
            1.0, 2.0, 5.0, 10.0, 20.0
        )
        val cur = _waveFrame.value.scal.takeIf { it > 0.0 } ?: 1e-3
        val nearestIdx = ladder.indices.minByOrNull { kotlin.math.abs(kotlin.math.ln(ladder[it] / cur)) } ?: 15
        val next = ladder[(nearestIdx + if (dir > 0) 1 else -1).coerceIn(0, ladder.lastIndex)]
        _waveFrame.value = _waveFrame.value.copy(scal = next)
        sendCommand("TIM:SCAL %.2e".format(Locale.US, next), coalesceKey = "TIM_SCAL")
    }

    fun setTriggerSweep(sweep: TriggerSweep) {
        _deviceState.value = _deviceState.value.copy(
            trig = _deviceState.value.trig.copy(sweep = sweep)
        )
        sendCommand("TRIG:SWE ${sweep.scpiName}")
    }

    fun setChannelProbe(ch: Int, prob: Double) {
        _deviceState.value = if (ch == 0) {
            _deviceState.value.copy(ch1 = _deviceState.value.ch1.copy(prob = prob))
        } else {
            _deviceState.value.copy(ch2 = _deviceState.value.ch2.copy(prob = prob))
        }
        sendCommand("CHAN${ch + 1}:PROB ${prob.toInt()}")
    }

    fun stepChannelOffset(ch: Int, dir: Int) {
        val vdiv = (if (ch == 0) _waveFrame.value.ch1.vdiv else _waveFrame.value.ch2.vdiv).takeIf { it > 0.0 } ?: 1.0
        val step = vdiv * 0.25 * dir
        if (ch == 0) {
            val next = (_waveFrame.value.ch1.offs + step).coerceIn(-4.0 * vdiv, 4.0 * vdiv)
            _waveFrame.value = _waveFrame.value.copy(ch1 = _waveFrame.value.ch1.copy(offs = next))
            _deviceState.value = _deviceState.value.copy(ch1 = _deviceState.value.ch1.copy(offs = next))
            sendCommand("CHAN1:OFFS %.4f".format(Locale.US, next), coalesceKey = "CH1_OFFS")
        } else {
            val next = (_waveFrame.value.ch2.offs + step).coerceIn(-4.0 * vdiv, 4.0 * vdiv)
            _waveFrame.value = _waveFrame.value.copy(ch2 = _waveFrame.value.ch2.copy(offs = next))
            _deviceState.value = _deviceState.value.copy(ch2 = _deviceState.value.ch2.copy(offs = next))
            sendCommand("CHAN2:OFFS %.4f".format(Locale.US, next), coalesceKey = "CH2_OFFS")
        }
    }

    fun setChannelOffsetVolts(ch: Int, volts: Double) {
        val vdiv = (if (ch == 0) _waveFrame.value.ch1.vdiv else _waveFrame.value.ch2.vdiv).takeIf { it > 0.0 } ?: 1.0
        val clamped = volts.coerceIn(-4.0 * vdiv, 4.0 * vdiv)
        if (ch == 0) {
            _waveFrame.value = _waveFrame.value.copy(ch1 = _waveFrame.value.ch1.copy(offs = clamped))
            _deviceState.value = _deviceState.value.copy(ch1 = _deviceState.value.ch1.copy(offs = clamped))
            sendCommand("CHAN1:OFFS %.4f".format(Locale.US, clamped), coalesceKey = "CH1_OFFS")
        } else {
            _waveFrame.value = _waveFrame.value.copy(ch2 = _waveFrame.value.ch2.copy(offs = clamped))
            _deviceState.value = _deviceState.value.copy(ch2 = _deviceState.value.ch2.copy(offs = clamped))
            sendCommand("CHAN2:OFFS %.4f".format(Locale.US, clamped), coalesceKey = "CH2_OFFS")
        }
    }

    fun resetChannelOffset(ch: Int) {
        if (ch == 0) {
            _waveFrame.value = _waveFrame.value.copy(ch1 = _waveFrame.value.ch1.copy(offs = 0.0))
            _deviceState.value = _deviceState.value.copy(ch1 = _deviceState.value.ch1.copy(offs = 0.0))
            sendCommand("CHAN1:OFFS 0")
        } else {
            _waveFrame.value = _waveFrame.value.copy(ch2 = _waveFrame.value.ch2.copy(offs = 0.0))
            _deviceState.value = _deviceState.value.copy(ch2 = _deviceState.value.ch2.copy(offs = 0.0))
            sendCommand("CHAN2:OFFS 0")
        }
    }

    fun setTriggerSource(ch: Int) {
        val src = ch + 1
        _deviceState.value = _deviceState.value.copy(
            trig = _deviceState.value.trig.copy(source = src)
        )
        sendCommand("TRIG:EDGE:SOUR CHAN$src")
    }

    fun toggleTriggerSlope() {
        val nextRising = !_deviceState.value.trig.rising
        _deviceState.value = _deviceState.value.copy(
            trig = _deviceState.value.trig.copy(rising = nextRising)
        )
        sendCommand("TRIG:EDGE:SLOP ${if (nextRising) "POS" else "NEG"}")
    }

    fun toggleTriggerNrej() {
        val next = !_deviceState.value.trig.nrej
        _deviceState.value = _deviceState.value.copy(
            trig = _deviceState.value.trig.copy(nrej = next)
        )
        sendCommand("TRIG:EDGE:NREJ ${if (next) 1 else 0}")
    }

    fun forceTrigger() {
        sendCommand("TFOR")
    }

    fun toggleRollMode() {
        val next = !_deviceState.value.tele.roll
        _deviceState.value = _deviceState.value.copy(
            tele = _deviceState.value.tele.copy(roll = next)
        )
        sendCommand("ACQ:ROLL ${if (next) 1 else 0}")
    }

    private suspend fun pollLiveDecode(client: ScpiClient) {
        runCatching {
            val res = client.queryText("DEC:RES?", timeoutMs = 1500L, quiet = true)
            val cols = res.split(',')
            if (cols.size >= 18) {
                val status = cols[0].trim()
                val eventsCount = cols[2].trim().toIntOrNull() ?: 0
                val revision = cols[17].trim().toLongOrNull() ?: -1L
                val cur = _decodeState.value
                if (revision != cur.lastRevision || cur.events.isEmpty()) {
                    val csvBytes = runCatching {
                        client.queryRaw("DEC:DATA?", timeoutMs = 3000L, quiet = true)
                    }.getOrNull()
                    val parsed = if (csvBytes != null) DecodeCsvParser.parseCsv(csvBytes) else cur.events
                    _decodeState.value = cur.copy(
                        status = status,
                        eventsCount = eventsCount,
                        lastRevision = revision,
                        events = parsed
                    )
                }
            }
        }
    }

    fun setDecodeEnabled(enabled: Boolean) {
        _decodeState.value = _decodeState.value.copy(
            enabled = enabled,
            status = if (enabled) "ACTIVE" else "IDLE"
        )
        sendCommand("DEC:STAT ${if (enabled) "ON" else "OFF"}")
    }

    fun setDecodeProtocol(protocol: DecodeProtocol) {
        _decodeState.value = _decodeState.value.copy(
            protocol = protocol,
            enabled = protocol != DecodeProtocol.OFF,
            events = emptyList(),
            lastRevision = -1L
        )
        sendCommand("DEC:PROT ${protocol.scpiName}")
    }

    fun setDecodeBaud(baud: Int) {
        _decodeState.value = _decodeState.value.copy(baudRate = baud)
        when (_decodeState.value.protocol) {
            DecodeProtocol.LIN -> sendCommand("DEC:LIN:BAUD $baud")
            DecodeProtocol.CAN -> sendCommand("DEC:CAN:BITR $baud")
            else -> sendCommand("DEC:UART:BAUD $baud")
        }
    }

    fun setDecodeSource(ch: Int) {
        _decodeState.value = _decodeState.value.copy(sourceCh = ch)
        val chName = "CHAN${ch + 1}"
        when (_decodeState.value.protocol) {
            DecodeProtocol.I2C -> sendCommand("DEC:I2C:SDA $chName")
            DecodeProtocol.SPI -> sendCommand("DEC:SPI:SCLK $chName")
            DecodeProtocol.LIN -> sendCommand("DEC:LIN:SOUR $chName")
            DecodeProtocol.CAN -> sendCommand("DEC:CAN:SOUR $chName")
            DecodeProtocol.RS485 -> sendCommand("DEC:RS485:SOUR $chName")
            else -> sendCommand("DEC:UART:SOUR $chName")
        }
    }

    fun stepDecodeThreshold(deltaMv: Int) {
        val next = (_decodeState.value.thresholdMv + deltaMv).coerceIn(-5000, 5000)
        _decodeState.value = _decodeState.value.copy(thresholdMv = next)
        val ch = _decodeState.value.sourceCh + 1
        sendCommand("DEC:THR:CHAN$ch $next", coalesceKey = "DEC_THR")
    }

    // ---- Analysis (FFT WAV:SPEC? & Bode BODE:STAT? / BODE:DATA?) ----

    fun setAnalysisPolling(active: Boolean, tabIndex: Int) {
        analysisPollJob?.cancel()
        analysisPollJob = null
        if (!active) return

        analysisPollJob = viewModelScope.launch {
            while (isActive) {
                val client = scpiClient
                if (client != null && _transportState.value is TransportState.Connected) {
                    if (tabIndex == 0) {
                        runCatching {
                            val raw = client.queryRaw("WAV:SPEC?", timeoutMs = 2000L, quiet = true)
                            AnalysisParser.parseSpectrum(raw)?.let { _spectrumData.value = it }
                        }
                    } else {
                        runCatching {
                            val statText = client.queryText("BODE:STAT?", timeoutMs = 1500L, quiet = true)
                            val st = AnalysisParser.parseBodeStatus(statText)
                            if (st != null) {
                                _bodeStatus.value = st
                                val prev = _bodeData.value
                                if (st.sweepId != 0 && (prev == null || prev.sweepId != st.sweepId || prev.points.size < st.measuredPoints)) {
                                    val raw = client.queryRaw("BODE:DATA?", timeoutMs = 2500L, quiet = true)
                                    AnalysisParser.parseBodeData(raw)?.let { _bodeData.value = it }
                                }
                            }
                        }
                    }
                } else if (_demoEnabled.value) {
                    if (tabIndex == 0) {
                        _spectrumData.value = createDemoSpectrum()
                    } else {
                        _bodeStatus.value = BodeStatus(state = "DEMO", totalPoints = 41, measuredPoints = 41, sweepId = 1)
                        _bodeData.value = createDemoBode()
                    }
                }
                delay(600L)
            }
        }
    }

    fun refreshSpectrum() {
        val client = scpiClient
        if (client != null && _transportState.value is TransportState.Connected) {
            viewModelScope.launch {
                runCatching {
                    val raw = client.queryRaw("WAV:SPEC?", timeoutMs = 2000L, quiet = true)
                    AnalysisParser.parseSpectrum(raw)?.let { _spectrumData.value = it }
                }
            }
        } else if (_demoEnabled.value) {
            _spectrumData.value = createDemoSpectrum()
        }
    }

    fun sendBodeAction(action: String) {
        sendCommand("BODE:ACT $action")
    }

    private fun createDemoSpectrum(): SpectrumData {
        val bins = 128
        val binHz = 250.0
        val freqs = FloatArray(bins - 1) { k -> ((k + 1) * binHz).toFloat() }
        val mags = FloatArray(bins - 1) { k ->
            val f = freqs[k]
            when {
                f in 900f..1150f -> -3.0f
                f in 2900f..3150f -> -16.5f
                f in 4900f..5150f -> -24.0f
                else -> (-74.0 + (k % 7) * 1.4).toFloat()
            }
        }
        return SpectrumData(
            rev = 1,
            channel = 1,
            bins = bins,
            binHz = binHz,
            peakHz = 1000.0,
            voltsPerCode = 0.0375,
            window = "Hann",
            averaged = "4",
            freqsHz = freqs,
            magsDb = mags,
            unit = "dBV",
            valid = true
        )
    }

    private fun createDemoBode(): BodeData {
        val pts = (0..40).map { i ->
            val f = 100.0 * Math.pow(10.0, i / 10.0) // 100 Hz .. 1 MHz
            val fc = 10_000.0
            val ratio = f / fc
            val gain = (-10.0 * log10(1.0 + ratio * ratio)).toFloat()
            val phase = (-atan(ratio) * 180.0 / PI).toFloat()
            BodePoint(freqHz = f.toFloat(), gainDb = gain, phaseDeg = phase, valid = true)
        }
        return BodeData(sweepId = 1, points = pts, invalidCount = 0)
    }

    // ---- Calibration Wizard (SYST:CAL:*) ----

    fun startCalibration(kind: CalKind, ch: Int, vdivVolts: Double, refVolts: Double) {
        val client = scpiClient ?: return
        calPollJob?.cancel()
        val cmd = when (kind) {
            CalKind.ZERO_HARD -> "SYST:CAL:ZERO HARD"
            CalKind.ZERO_SOFT -> "SYST:CAL:ZERO SOFT"
            CalKind.GAIN -> "SYST:CAL:GAIN $ch,${"%.4f".format(Locale.US, vdivVolts)},${"%.4f".format(Locale.US, refVolts)}"
            CalKind.INTERLEAVE -> "SYST:CAL:INT"
        }
        _calWizardState.value = _calWizardState.value.copy(
            active = true,
            kind = kind,
            meterState = "RUN",
            result = "",
            progressPct = 0,
            detailText = "Wysyłanie $cmd...",
            gainChannel = ch,
            gainRefVolts = refVolts,
            errorText = null
        )

        calPollJob = viewModelScope.launch {
            val sendRes = runCatching {
                client.command("WAV:SNAP")
                client.command(cmd)
            }
            if (sendRes.isFailure) {
                _calWizardState.value = _calWizardState.value.copy(
                    active = false,
                    errorText = sendRes.exceptionOrNull()?.message
                )
                return@launch
            }

            while (isActive) {
                delay(500L)
                val reply = runCatching { client.queryText("SYST:CAL:STAT?", timeoutMs = 1500L, quiet = true) }.getOrNull()
                if (reply != null) {
                    val f = reply.trim().split(',')
                    if (f.size >= 5) {
                        val mState = f[1].trim()
                        val res = f[2].trim()
                        val pct = f[3].trim().toIntOrNull() ?: 0
                        val extra = when {
                            mState == "REVIEW" && f.size >= 8 -> "Proponowany gain: ${f[5]} (obecny ${f[6]}), rozpiętość ${f[7]} kodów"
                            kind == CalKind.INTERLEAVE && mState == "IDLE" && f.size >= 8 -> "Offset: ${f[5]} kodów przy ${f[7]} MHz"
                            else -> ""
                        }
                        val done = mState == "IDLE" && res.isNotEmpty()
                        _calWizardState.value = _calWizardState.value.copy(
                            active = !done,
                            meterState = mState,
                            result = res,
                            progressPct = pct,
                            detailText = extra
                        )
                        if (done) break
                    }
                }
            }
        }
    }

    fun sendCalCommand(cmd: String) {
        sendCommand(cmd)
    }

    fun abortCalibration() {
        calPollJob?.cancel()
        calPollJob = null
        sendCommand("SYST:CAL:ABOR")
        _calWizardState.value = _calWizardState.value.copy(active = false, meterState = "IDLE", detailText = "Przerwano kalibrację")
    }

    // ---- Meter LCD Screenshot (DISP:DATA?) ----

    fun captureMeterScreenshot() {
        val client = scpiClient
        if (client == null || _transportState.value !is TransportState.Connected) {
            _meterScreenshotState.value = MeterScreenshotState(error = "Brak połączenia z miernikiem")
            return
        }
        viewModelScope.launch {
            _meterScreenshotState.value = MeterScreenshotState(loading = true)
            runCatching {
                val bmpBytes = client.queryRaw("DISP:DATA?", timeoutMs = 5000L, quiet = true)
                val bitmap = BitmapFactory.decodeByteArray(bmpBytes, 0, bmpBytes.size)
                    ?: error("Nieprawidłowy obraz z miernika (${bmpBytes.size} B)")
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }.onSuccess { png ->
                _meterScreenshotState.value = MeterScreenshotState(pngBytes = png)
            }.onFailure { err ->
                _meterScreenshotState.value = MeterScreenshotState(error = err.message ?: "Błąd DISP:DATA?")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        disconnect()
    }

    private fun createDemoFrame(phase: Double, seq: Int): WaveFrame {
        val n = 200
        val ch1 = FloatArray(n) { i -> (1.5 * sin(2.0 * PI * 3.0 * i / n + phase)).toFloat() }
        val ch2 = FloatArray(n) { i ->
            val p = ((i.toDouble() / n) * 3.0 + phase / (2.0 * PI)) % 1.0
            if (p < 0.5) 0.8f else -0.8f
        }
        return WaveFrame(
            seq = seq,
            ch1 = ChannelFrame(valid = true, v = ch1, xinc = 1e-5, vdiv = 1.0, offs = 0.0, count = n),
            ch2 = ChannelFrame(valid = true, v = ch2, xinc = 1e-5, vdiv = 1.0, offs = -1.5, count = n)
        )
    }
}
