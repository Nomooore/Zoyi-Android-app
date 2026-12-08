package com.zoyi.openosc

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zoyi.openosc.export.DataExporter
import com.zoyi.openosc.export.ExportFormat
import com.zoyi.openosc.firmware.FirmwareCheckState
import com.zoyi.openosc.model.MeterMode
import com.zoyi.openosc.transport.TransportState
import com.zoyi.openosc.transport.TransportTarget
import com.zoyi.openosc.ui.ConnectionDialog
import com.zoyi.openosc.ui.analysis.AnalysisScreen
import com.zoyi.openosc.ui.cal.CalWizardScreen
import com.zoyi.openosc.ui.components.DecodeLogDialog
import com.zoyi.openosc.ui.components.ExportDialog
import com.zoyi.openosc.ui.components.FirmwareUpdateDialog
import com.zoyi.openosc.ui.components.InstrumentMenuDialog
import com.zoyi.openosc.ui.components.MeterScreenshotDialog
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
            val vm: ScopeViewModel = viewModel()
            val isDarkTheme by vm.isDarkTheme.collectAsState()

            LaunchedEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            ZoyiOpenOscTheme(darkTheme = isDarkTheme) {
                ZoyiMainScreen(vm = vm, isDarkTheme = isDarkTheme)
            }
        }
    }
}

@Composable
private fun ZoyiMainScreen(
    vm: ScopeViewModel,
    isDarkTheme: Boolean
) {
    val context = LocalContext.current
    val transportState by vm.transportState.collectAsState()
    val activeMode by vm.activeMode.collectAsState()
    val isRunning by vm.isRunning.collectAsState()
    val demoEnabled by vm.demoEnabled.collectAsState()
    val waveFrame by vm.waveFrame.collectAsState()
    val deviceState by vm.deviceState.collectAsState()
    val caps by vm.caps.collectAsState()
    val usbDevices by vm.usbDevices.collectAsState()
    val bleDevices by vm.bleDevices.collectAsState()
    val bleScanning by vm.bleScanning.collectAsState()
    val consoleLines by vm.consoleLines.collectAsState()
    val dmmPrimary by vm.dmmPrimary.collectAsState()
    val dmmUnit by vm.dmmUnit.collectAsState()
    val dmmSecondary by vm.dmmSecondary.collectAsState()
    val dmmTrend by vm.dmmTrend.collectAsState()
    val dmmLogging by vm.dmmLogging.collectAsState()
    val dmmLogEntries by vm.dmmLogEntries.collectAsState()
    val decodeState by vm.decodeState.collectAsState()
    val useLanczos by vm.useLanczos.collectAsState()
    val steppedZoom by vm.steppedZoom.collectAsState()
    val persistenceEnabled by vm.persistenceEnabled.collectAsState()
    val spectrumData by vm.spectrumData.collectAsState()
    val bodeStatus by vm.bodeStatus.collectAsState()
    val bodeData by vm.bodeData.collectAsState()
    val calWizardState by vm.calWizardState.collectAsState()
    val meterScreenshotState by vm.meterScreenshotState.collectAsState()
    val fwCheckState by vm.firmwareCheckState.collectAsState()
    val fwUploadState by vm.firmwareUploadState.collectAsState()

    var activeSubScreen by remember { mutableStateOf<String?>(null) } // null, "ANALYSIS", "CAL"
    var showMenuDialog by remember { mutableStateOf(false) }
    var showConnectDialog by remember { mutableStateOf(false) }
    var showConsoleDialog by remember { mutableStateOf(false) }
    var showDecodeDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showFirmwareDialog by remember { mutableStateOf(false) }
    var showLcdShotDialog by remember { mutableStateOf(false) }
    var pendingExportFormat by remember { mutableStateOf<ExportFormat?>(null) }
    var pendingLcdPng by remember { mutableStateOf<ByteArray?>(null) }
    var pendingBleAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val createLcdPngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val bytes = pendingLcdPng
        pendingLcdPng = null
        if (uri != null && bytes != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }.onSuccess {
                Toast.makeText(context, "Zapisano zrzut LCD (PNG)", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Błąd zapisu: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Notify user when a newer OpenOSC firmware release is detected on connect
    LaunchedEffect(fwCheckState) {
        val avail = fwCheckState as? FirmwareCheckState.UpdateAvailable
        if (avail != null && transportState is TransportState.Connected) {
            Toast.makeText(
                context,
                "Dostępna aktualizacja OpenOSC ${avail.release.tagName} (kliknij ↑ FW)",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Show exact connection error reason when USB/Wi-Fi/BLE fails
    LaunchedEffect(transportState) {
        val failed = transportState as? TransportState.Failed
        if (failed != null) {
            Toast.makeText(
                context,
                "Błąd połączenia: ${failed.reason}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val fmt = pendingExportFormat
        pendingExportFormat = null
        if (uri != null && fmt != null) {
            runCatching {
                val bytes = vm.buildExportBytes(fmt)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                }
            }.onSuccess {
                Toast.makeText(context, "Zapisano (${fmt.extension.uppercase()})", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Błąd zapisu: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val openFirmwareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                var fileName = "firmware.bin"
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && cursor.moveToFirst()) {
                        fileName = cursor.getString(nameIdx) ?: fileName
                    }
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Nie można odczytać pliku")
                vm.flashLocalFirmware(fileName, bytes)
            }.onFailure { err ->
                Toast.makeText(context, "Błąd odczytu: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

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
            activeSubScreen = activeSubScreen,
            isRunning = isRunning,
            demoEnabled = demoEnabled,
            firmwareUpdateAvailable = fwCheckState is FirmwareCheckState.UpdateAvailable,
            onModeChange = { mode ->
                activeSubScreen = null
                vm.setMode(mode)
            },
            onToggleRunStop = vm::toggleRunStop,
            onConnectionClick = {
                if (transportState is TransportState.Connected) {
                    vm.disconnect()
                } else {
                    vm.refreshUsbDevices()
                    showConnectDialog = true
                }
            },
            onMenuClick = { showMenuDialog = true }
        )

        when (activeSubScreen) {
            "ANALYSIS" -> AnalysisScreen(
                spectrum = spectrumData,
                bodeStatus = bodeStatus,
                bodeData = bodeData,
                connected = transportState is TransportState.Connected,
                demoEnabled = demoEnabled,
                onPollingChanged = vm::setAnalysisPolling,
                onRefreshSpectrum = vm::refreshSpectrum,
                onBodeAction = vm::sendBodeAction,
                onClose = { activeSubScreen = null },
                modifier = Modifier.weight(1f)
            )

            "CAL" -> CalWizardScreen(
                state = calWizardState,
                connected = transportState is TransportState.Connected,
                onStartCal = vm::startCalibration,
                onCalCommand = vm::sendCalCommand,
                onAbortCal = vm::abortCalibration,
                onClose = { activeSubScreen = null },
                modifier = Modifier.weight(1f)
            )

            else -> when (activeMode) {
                MeterMode.SCOPE -> ScopeScreen(
                    frame = waveFrame,
                    deviceState = deviceState,
                    decodeState = decodeState,
                    useLanczos = useLanczos,
                    onToggleLanczos = vm::setUseLanczos,
                    steppedZoom = steppedZoom,
                    onToggleSteppedZoom = vm::setSteppedZoom,
                    persistenceEnabled = persistenceEnabled,
                    onTogglePersistence = vm::setPersistenceEnabled,
                    onTriggerLevelChange = vm::setTriggerLevel,
                    onChannelToggle = vm::setChannelEnabled,
                    onChannelCouplingToggle = vm::toggleChannelCoupling,
                    onChannelProbeChange = vm::setChannelProbe,
                    onChannelOffsetStep = vm::stepChannelOffset,
                    onChannelOffsetVolts = vm::setChannelOffsetVolts,
                    onChannelOffsetReset = vm::resetChannelOffset,
                    onScaleStep = vm::stepChannelScale,
                    onTimeScaleStep = vm::stepTimeScale,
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
                    isLogging = dmmLogging,
                    logCount = dmmLogEntries.size,
                    onSelectFunction = vm::selectDmmFunction,
                    onToggleHold = vm::setDmmHold,
                    onToggleRel = vm::setDmmRel,
                    onToggleAuto = vm::setDmmAuto,
                    onToggleLogging = vm::toggleDmmLogging,
                    onExportClick = { showExportDialog = true },
                    modifier = Modifier.weight(1f)
                )

                MeterMode.GENERATOR -> GenScreen(
                    onOutputToggle = { on -> vm.sendCommand("OUTP ${if (on) 1 else 0}") },
                    onShapeSelected = { shape -> vm.sendCommand("SOUR:FUNC $shape") },
                    onFrequencyChange = { freq -> vm.sendCommand("SOUR:FREQ $freq", coalesceKey = "GEN_FREQ") },
                    onDutyChange = { d -> vm.sendCommand("SOUR:PULS:DCYC ${"%.1f".format(java.util.Locale.US, d)}", coalesceKey = "GEN_DCYC") },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showConnectDialog) {
        ConnectionDialog(
            usbDevices = usbDevices,
            bleDevices = bleDevices,
            bleScanning = bleScanning,
            initialWifiHost = vm.prefs.lastWifiHost,
            initialBleAddress = vm.prefs.lastBleAddress,
            onRefreshUsb = vm::refreshUsbDevices,
            onScanBle = { runWithBlePermission { vm.scanBleDevices() } },
            onConnect = { target ->
                showConnectDialog = false
                ensureNotificationPermission()
                if (target is TransportTarget.Ble) {
                    runWithBlePermission { vm.connect(target) }
                } else {
                    vm.connect(target)
                }
            },
            onDismiss = { showConnectDialog = false }
        )
    }

    if (showLcdShotDialog) {
        MeterScreenshotDialog(
            state = meterScreenshotState,
            connected = transportState is TransportState.Connected,
            onCapture = vm::captureMeterScreenshot,
            onSavePng = { png ->
                pendingLcdPng = png
                createLcdPngLauncher.launch(DataExporter.buildFileName("lcd", "png"))
            },
            onSharePng = { png ->
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, DataExporter.buildFileName("lcd", "png"))
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ZOYI")
                        }
                    }
                    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("Nie można utworzyć wpisu MediaStore")
                    context.contentResolver.openOutputStream(uri)?.use { it.write(png) }
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Udostępnij zrzut LCD"))
                }.onFailure { err ->
                    Toast.makeText(context, "Błąd udostępniania: ${err.message}", Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { showLcdShotDialog = false }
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

    if (showExportDialog) {
        ExportDialog(
            activeMode = activeMode,
            dmmLogCount = dmmLogEntries.size.takeIf { it > 0 } ?: dmmTrend.size,
            decodeEventCount = decodeState.events.size,
            onSelectFormat = { fmt ->
                showExportDialog = false
                pendingExportFormat = fmt
                val prefix = when (fmt) {
                    ExportFormat.SCOPE_CSV, ExportFormat.SCOPE_JSON, ExportFormat.SCOPE_PNG -> "scope"
                    ExportFormat.DMM_CSV, ExportFormat.DMM_JSON -> "dmm"
                    ExportFormat.DECODE_CSV -> "decode"
                }
                createDocumentLauncher.launch(DataExporter.buildFileName(prefix, fmt.extension))
            },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showFirmwareDialog) {
        FirmwareUpdateDialog(
            caps = caps,
            transportState = transportState,
            checkState = fwCheckState,
            uploadState = fwUploadState,
            onCheckUpdates = vm::checkFirmwareUpdates,
            onDownloadAndFlash = vm::downloadAndFlashLatestFirmware,
            onPickLocalFile = { openFirmwareLauncher.launch(arrayOf("*/*")) },
            onDismiss = { showFirmwareDialog = false }
        )
    }

    if (showMenuDialog) {
        InstrumentMenuDialog(
            transportState = transportState,
            activeMode = activeMode,
            activeSubScreen = activeSubScreen,
            caps = caps,
            demoEnabled = demoEnabled,
            isDarkTheme = isDarkTheme,
            firmwareUpdateAvailable = fwCheckState is FirmwareCheckState.UpdateAvailable,
            onAnalysisClick = {
                activeSubScreen = if (activeSubScreen == "ANALYSIS") null else "ANALYSIS"
            },
            onCalClick = {
                activeSubScreen = if (activeSubScreen == "CAL") null else "CAL"
            },
            onLcdShotClick = {
                showLcdShotDialog = true
                if (transportState is TransportState.Connected && meterScreenshotState.pngBytes == null) {
                    vm.captureMeterScreenshot()
                }
            },
            onExportClick = { showExportDialog = true },
            onFirmwareClick = { showFirmwareDialog = true },
            onConsoleClick = { showConsoleDialog = true },
            onToggleTheme = vm::toggleTheme,
            onToggleDemo = vm::toggleDemoMode,
            onSingle = vm::triggerSingle,
            onAuto = vm::triggerAuto,
            onDismiss = { showMenuDialog = false }
        )
    }
}
