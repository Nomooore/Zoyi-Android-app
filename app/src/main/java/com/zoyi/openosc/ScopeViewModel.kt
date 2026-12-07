package com.zoyi.openosc

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zoyi.openosc.export.DataExporter
import com.zoyi.openosc.export.DmmLogEntry
import com.zoyi.openosc.export.ExportFormat
import com.zoyi.openosc.firmware.FirmwareCheckState
import com.zoyi.openosc.firmware.FirmwareUpdater
import com.zoyi.openosc.firmware.FirmwareUploadState
import com.zoyi.openosc.model.ChannelFrame
import com.zoyi.openosc.model.DecodeCsvParser
import com.zoyi.openosc.model.DecodeEvent
import com.zoyi.openosc.model.DecodeProtocol
import com.zoyi.openosc.model.DecodeState
import com.zoyi.openosc.model.DeviceCaps
import com.zoyi.openosc.model.DeviceState
import com.zoyi.openosc.model.MeterMode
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
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Central ViewModel managing transport lifecycle, ScpiClient, FramePump,
 * live WaveFrame / DeviceState streams, DMM live readings, and interactive Demo mode.
 */
class ScopeViewModel(app: Application) : AndroidViewModel(app) {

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

    private val _transportState = MutableStateFlow<TransportState>(TransportState.Disconnected)
    val transportState: StateFlow<TransportState> = _transportState.asStateFlow()

    private val _activeMode = MutableStateFlow(MeterMode.SCOPE)
    val activeMode: StateFlow<MeterMode> = _activeMode.asStateFlow()

    private val _isRunning = MutableStateFlow(true)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _demoEnabled = MutableStateFlow(false)
    val demoEnabled: StateFlow<Boolean> = _demoEnabled.asStateFlow()

    private val _isDarkTheme = MutableStateFlow(true)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private var lastNotifUpdateMs = 0L

    fun toggleTheme() {
        _isDarkTheme.value = !_isDarkTheme.value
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
                        time = "+%.2f ms".format(i * 0.087),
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
            "Hz" -> "CONF:FREQ"
            "Temp" -> "CONF:TEMP"
            else -> null
        }
        scpiConf?.let { sendCommand(it) }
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
        disconnect()
        val next: ScpiTransport = when (target) {
            is TransportTarget.Usb -> usbTransport
            is TransportTarget.WebSocket, is TransportTarget.Tcp -> wifiTransport
            is TransportTarget.Ble -> bleTransport
        }
        activeTransport = next

        transportCollectJob = viewModelScope.launch {
            next.state.collect { st ->
                _transportState.value = st
                if (st is TransportState.Connected) {
                    refreshStatusNotification(force = true)
                    startSession(next)
                } else if (st is TransportState.Disconnected || st is TransportState.Failed) {
                    refreshStatusNotification(force = true)
                    stopSession()
                }
            }
        }

        viewModelScope.launch {
            next.connect(target)
        }
    }

    fun disconnect() {
        stopSession()
        transportCollectJob?.cancel()
        transportCollectJob = null
        MeterConnectionService.update(getApplication(), connected = false)
        viewModelScope.launch {
            activeTransport.disconnect()
            _transportState.value = TransportState.Disconnected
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
            runCatching { client.queryText("*IDN?", timeoutMs = 1500L, quiet = false) }
            runCatching {
                val modeStr = client.queryText("SYST:MODE?", timeoutMs = 1500L, quiet = false).trim().uppercase()
                when {
                    modeStr.contains("DMM") -> _activeMode.value = MeterMode.DMM
                    modeStr.contains("GEN") -> _activeMode.value = MeterMode.GENERATOR
                    modeStr.contains("SCOP") -> _activeMode.value = MeterMode.SCOPE
                }
            }
            pump.probeCapabilities()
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
                if (isFirmwareUploading) {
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
            _dmmSecondary.value = "MIN %.3f   MAX %.3f   AVG %.3f".format(tMin, tMax, tAvg)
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
        val clamped = volts.coerceIn(-4.0, 4.0)
        _deviceState.value = _deviceState.value.copy(
            trig = _deviceState.value.trig.copy(level = clamped)
        )
        sendCommand("TRIG:EDGE:LEV %.4f".format(clamped), coalesceKey = "TRIG_LEV")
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
        val factor = if (dir > 0) 2.0 else 0.5
        _waveFrame.value = if (ch == 0) {
            val next = (_waveFrame.value.ch1.vdiv * factor).coerceIn(0.01, 10.0)
            sendCommand("CHAN1:SCAL %.4f".format(next), coalesceKey = "CH1_SCAL")
            _waveFrame.value.copy(ch1 = _waveFrame.value.ch1.copy(vdiv = next))
        } else {
            val next = (_waveFrame.value.ch2.vdiv * factor).coerceIn(0.01, 10.0)
            sendCommand("CHAN2:SCAL %.4f".format(next), coalesceKey = "CH2_SCAL")
            _waveFrame.value.copy(ch2 = _waveFrame.value.ch2.copy(vdiv = next))
        }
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
        val vdiv = if (ch == 0) _waveFrame.value.ch1.vdiv else _waveFrame.value.ch2.vdiv
        val step = (vdiv.takeIf { it > 0.0 } ?: 1.0) * 0.25 * dir
        if (ch == 0) {
            val next = (_waveFrame.value.ch1.offs + step).coerceIn(-4.0 * vdiv, 4.0 * vdiv)
            _waveFrame.value = _waveFrame.value.copy(ch1 = _waveFrame.value.ch1.copy(offs = next))
            _deviceState.value = _deviceState.value.copy(ch1 = _deviceState.value.ch1.copy(offs = next))
            sendCommand("CHAN1:OFFS %.4f".format(next), coalesceKey = "CH1_OFFS")
        } else {
            val next = (_waveFrame.value.ch2.offs + step).coerceIn(-4.0 * vdiv, 4.0 * vdiv)
            _waveFrame.value = _waveFrame.value.copy(ch2 = _waveFrame.value.ch2.copy(offs = next))
            _deviceState.value = _deviceState.value.copy(ch2 = _deviceState.value.ch2.copy(offs = next))
            sendCommand("CHAN2:OFFS %.4f".format(next), coalesceKey = "CH2_OFFS")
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
