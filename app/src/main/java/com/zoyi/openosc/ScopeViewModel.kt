package com.zoyi.openosc

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zoyi.openosc.model.ChannelFrame
import com.zoyi.openosc.model.DeviceCaps
import com.zoyi.openosc.model.DeviceState
import com.zoyi.openosc.model.MeterMode
import com.zoyi.openosc.model.TriggerSweep
import com.zoyi.openosc.model.WaveBlockParser
import com.zoyi.openosc.model.WaveFrame
import com.zoyi.openosc.scpi.FramePump
import com.zoyi.openosc.scpi.ScpiClient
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

/**
 * Central ViewModel managing transport lifecycle, ScpiClient, FramePump,
 * live WaveFrame / DeviceState streams, and SCPI console logs.
 */
class ScopeViewModel(app: Application) : AndroidViewModel(app) {

    val usbTransport = UsbCdcTransport(app)
    val wifiTransport = WifiTransport()
    val bleTransport = BleGattTransport(app)

    private var activeTransport: ScpiTransport = usbTransport
    private var scpiClient: ScpiClient? = null
    private var framePump: FramePump? = null
    private var transportCollectJob: Job? = null
    private var trafficCollectJob: Job? = null
    private var acqLoopJob: Job? = null

    private val _transportState = MutableStateFlow<TransportState>(TransportState.Disconnected)
    val transportState: StateFlow<TransportState> = _transportState.asStateFlow()

    private val _activeMode = MutableStateFlow(MeterMode.SCOPE)
    val activeMode: StateFlow<MeterMode> = _activeMode.asStateFlow()

    private val _isRunning = MutableStateFlow(true)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _waveFrame = MutableStateFlow(createDemoFrame())
    val waveFrame: StateFlow<WaveFrame> = _waveFrame.asStateFlow()

    private val _deviceState = MutableStateFlow(
        DeviceState().let { it.copy(trig = it.trig.copy(level = 0.5)) }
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
                    startSession(next)
                } else if (st is TransportState.Disconnected || st is TransportState.Failed) {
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
            pump.probeCapabilities()
            _caps.value = pump.caps.value

            val frameCmd = if (transport.isWireless && pump.caps.value.view) {
                "WAV:VIEW?"
            } else {
                "WAV:FRAM?"
            }

            while (isActive && _transportState.value is TransportState.Connected) {
                if (_activeMode.value == MeterMode.SCOPE && _isRunning.value) {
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
                    delay(if (transport.isWireless) 60L else 16L)
                } else {
                    delay(150L)
                }
            }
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
            runCatching { client.command(cmd, coalesceKey = coalesceKey) }
        }
    }

    fun setMode(mode: MeterMode) {
        _activeMode.value = mode
        sendCommand("SYST:MODE ${mode.scpiName}")
    }

    fun toggleRunStop() {
        val next = !_isRunning.value
        _isRunning.value = next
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

    override fun onCleared() {
        super.onCleared()
        disconnect()
    }

    private fun createDemoFrame(): WaveFrame {
        val n = 200
        val ch1 = FloatArray(n) { i -> (1.5 * sin(2.0 * PI * 3.0 * i / n)).toFloat() }
        val ch2 = FloatArray(n) { i -> if ((i / 25) % 2 == 0) 0.8f else -0.8f }
        return WaveFrame(
            ch1 = ChannelFrame(valid = true, v = ch1, vdiv = 1.0, offs = 0.0, count = n),
            ch2 = ChannelFrame(valid = true, v = ch2, vdiv = 1.0, offs = -1.5, count = n)
        )
    }
}
