package com.zoyi.openosc

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zoyi.openosc.model.MeterMode
import com.zoyi.openosc.transport.TransportState
import com.zoyi.openosc.ui.ConnectionDialog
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
    val transportState by vm.transportState.collectAsState()
    val activeMode by vm.activeMode.collectAsState()
    val isRunning by vm.isRunning.collectAsState()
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

    var showConnectDialog by remember { mutableStateOf(false) }
    var showConsoleDialog by remember { mutableStateOf(false) }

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
            onModeChange = vm::setMode,
            onToggleRunStop = vm::toggleRunStop,
            onSingle = vm::triggerSingle,
            onAuto = vm::triggerAuto,
            onConnectionClick = {
                if (transportState is TransportState.Connected) {
                    vm.disconnect()
                } else {
                    vm.refreshUsbDevices()
                    showConnectDialog = true
                }
            }
        )

        when (activeMode) {
            MeterMode.SCOPE -> ScopeScreen(
                frame = waveFrame,
                deviceState = deviceState,
                onTriggerLevelChange = vm::setTriggerLevel,
                onChannelToggle = vm::setChannelEnabled,
                onChannelCouplingToggle = vm::toggleChannelCoupling,
                onScaleStep = vm::stepChannelScale,
                onTimeScaleStep = { dir ->
                    vm.sendCommand("TIM:SCAL ${if (dir > 0) "UP" else "DOWN"}")
                },
                onSweepChange = vm::setTriggerSweep,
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
            onScanBle = vm::scanBleDevices,
            onConnect = { target ->
                showConnectDialog = false
                vm.connect(target)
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
}
