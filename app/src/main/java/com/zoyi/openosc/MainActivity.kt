package com.zoyi.openosc

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zoyi.openosc.model.MeterMode
import com.zoyi.openosc.transport.TransportState
import com.zoyi.openosc.transport.TransportTarget
import com.zoyi.openosc.ui.ConnectionDialog
import com.zoyi.openosc.ui.components.DecodeLogDialog
import com.zoyi.openosc.ui.components.ScpiConsoleDialog
import com.zoyi.openosc.ui.components.TopInstrumentBar
import com.zoyi.openosc.ui.dmm.DmmScreen
import com.zoyi.openosc.ui.gen.GenScreen
import com.zoyi.openosc.ui.scope.ScopeScreen
import com.zoyi.openosc.ui.theme.ZoyiColors
import com.zoyi.openosc.ui.theme.ZoyiOpenOscTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            ZoyiOpenOscTheme {
                ZoyiMainScreen()
            }
        }
    }
}

@Composable
private fun ZoyiMainScreen(
    vm: ScopeViewModel = viewModel()
) {
    val context = LocalContext.current
    val transportState by vm.transportState.collectAsState()
    val activeMode by vm.activeMode.collectAsState()
    val isRunning by vm.isRunning.collectAsState()
    val demoEnabled by vm.demoEnabled.collectAsState()
    val waveFrame by vm.waveFrame.collectAsState()
    val deviceState by vm.deviceState.collectAsState()
    val usbDevices by vm.usbDevices.collectAsState()
    val bleDevices by vm.bleDevices.collectAsState()
    val bleScanning by vm.bleScanning.collectAsState()
    val consoleLines by vm.consoleLines.collectAsState()
    val dmmPrimary by vm.dmmPrimary.collectAsState()
    val dmmUnit by vm.dmmUnit.collectAsState()
    val dmmSecondary by vm.dmmSecondary.collectAsState()
    val dmmTrend by vm.dmmTrend.collectAsState()
    val decodeState by vm.decodeState.collectAsState()

    var showConnectDialog by remember { mutableStateOf(false) }
    var showConsoleDialog by remember { mutableStateOf(false) }
    var showDecodeDialog by remember { mutableStateOf(false) }
    var pendingBleAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val requiredBlePermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            pendingBleAction?.invoke()
        }
        pendingBleAction = null
    }

    fun runWithBlePermission(action: () -> Unit) {
        val allGranted = requiredBlePermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) {
            action()
        } else {
            pendingBleAction = action
            blePermissionLauncher.launch(requiredBlePermissions)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZoyiColors.AmoledBg)
            .safeDrawingPadding()
    ) {
        TopInstrumentBar(
            transportState = transportState,
            activeMode = activeMode,
            isRunning = isRunning,
            demoEnabled = demoEnabled,
            onModeChange = vm::setMode,
            onToggleRunStop = vm::toggleRunStop,
            onSingle = vm::triggerSingle,
            onAuto = vm::triggerAuto,
            onToggleDemo = vm::toggleDemoMode,
            onConnectionClick = {
                if (transportState is TransportState.Connected) {
                    vm.disconnect()
                } else {
                    vm.refreshUsbDevices()
                    showConnectDialog = true
                }
            },
            onConsoleClick = { showConsoleDialog = true }
        )

        when (activeMode) {
            MeterMode.SCOPE -> ScopeScreen(
                frame = waveFrame,
                deviceState = deviceState,
                decodeState = decodeState,
                onTriggerLevelChange = vm::setTriggerLevel,
                onChannelToggle = vm::setChannelEnabled,
                onChannelCouplingToggle = vm::toggleChannelCoupling,
                onChannelProbeChange = vm::setChannelProbe,
                onChannelOffsetStep = vm::stepChannelOffset,
                onChannelOffsetReset = vm::resetChannelOffset,
                onScaleStep = vm::stepChannelScale,
                onTimeScaleStep = { dir ->
                    vm.sendCommand("TIM:SCAL ${if (dir > 0) "UP" else "DOWN"}")
                },
                onToggleRollMode = vm::toggleRollMode,
                onSweepChange = vm::setTriggerSweep,
                onTriggerSourceChange = vm::setTriggerSource,
                onToggleTriggerSlope = vm::toggleTriggerSlope,
                onToggleTriggerNrej = vm::toggleTriggerNrej,
                onForceTrigger = vm::forceTrigger,
                onDecodeToggle = vm::setDecodeEnabled,
                onDecodeProtocolChange = vm::setDecodeProtocol,
                onDecodeBaudChange = vm::setDecodeBaud,
                onDecodeSourceChange = vm::setDecodeSource,
                onDecodeThresholdStep = vm::stepDecodeThreshold,
                onOpenDecodeLog = { showDecodeDialog = true },
                modifier = Modifier.weight(1f)
            )

            MeterMode.DMM -> DmmScreen(
                primaryValue = dmmPrimary,
                unit = dmmUnit,
                secondaryText = dmmSecondary,
                trendSamples = dmmTrend,
                onSelectFunction = vm::selectDmmFunction,
                onToggleHold = vm::setDmmHold,
                onToggleRel = vm::setDmmRel,
                onToggleAuto = vm::setDmmAuto,
                modifier = Modifier.weight(1f)
            )

            MeterMode.GENERATOR -> GenScreen(
                onOutputToggle = { on -> vm.sendCommand("OUTP ${if (on) 1 else 0}") },
                onShapeSelected = { shape -> vm.sendCommand("SOUR:FUNC $shape") },
                onFrequencyChange = { freq -> vm.sendCommand("SOUR:FREQ $freq") },
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (showConnectDialog) {
        ConnectionDialog(
            usbDevices = usbDevices,
            bleDevices = bleDevices,
            bleScanning = bleScanning,
            onRefreshUsb = vm::refreshUsbDevices,
            onScanBle = { runWithBlePermission { vm.scanBleDevices() } },
            onConnect = { target ->
                showConnectDialog = false
                if (target is TransportTarget.Ble) {
                    runWithBlePermission { vm.connect(target) }
                } else {
                    vm.connect(target)
                }
            },
            onDismiss = { showConnectDialog = false }
        )
    }

    if (showConsoleDialog) {
        ScpiConsoleDialog(
            lines = consoleLines,
            onSendCommand = { cmd -> vm.sendCommand(cmd) },
            onDismiss = { showConsoleDialog = false }
        )
    }

    if (showDecodeDialog) {
        DecodeLogDialog(
            decodeState = decodeState,
            onDismiss = { showDecodeDialog = false }
        )
    }
}
