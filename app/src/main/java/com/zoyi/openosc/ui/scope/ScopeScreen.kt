package com.zoyi.openosc.ui.scope

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoyi.openosc.model.ChannelFrame
import com.zoyi.openosc.model.DecodeProtocol
import com.zoyi.openosc.model.DecodeState
import com.zoyi.openosc.model.DeviceState
import com.zoyi.openosc.model.TriggerSweep
import com.zoyi.openosc.model.WaveFrame
import com.zoyi.openosc.ui.CursorMode
import com.zoyi.openosc.ui.WaveCanvas
import com.zoyi.openosc.ui.theme.ZoyiColors
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Adaptive Oscilloscope screen optimized for Galaxy S26 Ultra (~6.9" QHD+ AMOLED).
 * - Landscape: maximizes WaveCanvas on the left, thumb-friendly ControlDock on the right.
 * - Portrait: WaveCanvas + Overview + MeasBar on top, ControlDock at bottom.
 */
@Composable
fun ScopeScreen(
    frame: WaveFrame,
    deviceState: DeviceState,
    decodeState: DecodeState,
    useLanczos: Boolean,
    onToggleLanczos: (Boolean) -> Unit,
    steppedZoom: Boolean,
    onToggleSteppedZoom: (Boolean) -> Unit,
    persistenceEnabled: Boolean,
    onTogglePersistence: (Boolean) -> Unit,
    onTriggerLevelChange: (Double) -> Unit,
    onChannelToggle: (Int, Boolean) -> Unit,
    onChannelCouplingToggle: (Int) -> Unit,
    onChannelProbeChange: (Int, Double) -> Unit,
    onChannelOffsetStep: (Int, Int) -> Unit,
    onChannelOffsetVolts: (Int, Double) -> Unit,
    onChannelOffsetReset: (Int) -> Unit,
    onScaleStep: (Int, Int) -> Unit,      // (ch 0/1, dir -1/+1)
    onTimeScaleStep: (Int) -> Unit,        // (dir -1/+1)
    onToggleRollMode: () -> Unit,
    onSweepChange: (TriggerSweep) -> Unit,
    onTriggerSourceChange: (Int) -> Unit,
    onToggleTriggerSlope: () -> Unit,
    onToggleTriggerNrej: () -> Unit,
    onForceTrigger: () -> Unit,
    onDecodeToggle: (Boolean) -> Unit,
    onDecodeProtocolChange: (DecodeProtocol) -> Unit,
    onDecodeBaudChange: (Int) -> Unit,
    onDecodeSourceChange: (Int) -> Unit,
    onDecodeThresholdStep: (Int) -> Unit,
    onOpenDecodeLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    var dockVisible by remember { mutableStateOf(true) }
    var xyMode by remember { mutableStateOf(false) }
    var cursorMode by remember { mutableStateOf(CursorMode.OFF) }
    var cursorAx by remember { mutableFloatStateOf(0.25f) }
    var cursorBx by remember { mutableFloatStateOf(0.75f) }
    var cursorAy by remember { mutableFloatStateOf(0.30f) }
    var cursorBy by remember { mutableFloatStateOf(0.70f) }
    var hZoom by remember { mutableFloatStateOf(1f) }
    var hPan by remember { mutableFloatStateOf(0.5f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ZoyiColors.AmoledBg)
    ) {
        val isLandscape = maxWidth > maxHeight

        if (isLandscape) {
            Row(modifier = Modifier.fillMaxSize()) {
                ScopePlotColumn(
                    frame = frame,
                    deviceState = deviceState,
                    decodeState = decodeState,
                    dockVisible = dockVisible,
                    useLanczos = useLanczos,
                    steppedZoom = steppedZoom,
                    xyMode = xyMode,
                    persistenceEnabled = persistenceEnabled,
                    cursorMode = cursorMode,
                    cursorAx = cursorAx,
                    cursorBx = cursorBx,
                    cursorAy = cursorAy,
                    cursorBy = cursorBy,
                    onCursorChange = { ax, bx, ay, by ->
                        cursorAx = ax
                        cursorBx = bx
                        cursorAy = ay
                        cursorBy = by
                    },
                    onCycleCursorMode = {
                        val entries = CursorMode.entries
                        cursorMode = entries[(cursorMode.ordinal + 1) % entries.size]
                    },
                    onToggleXyMode = { xyMode = !xyMode },
                    onTogglePersistence = { onTogglePersistence(!persistenceEnabled) },
                    hZoom = hZoom,
                    hPan = hPan,
                    onZoomPanChange = { newZoom, newPan ->
                        hZoom = newZoom
                        hPan = newPan
                    },
                    onResetZoom = {
                        hZoom = 1f
                        hPan = 0.5f
                    },
                    onToggleDock = { dockVisible = !dockVisible },
                    onTriggerLevelChange = onTriggerLevelChange,
                    onChannelOffsetVolts = onChannelOffsetVolts,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                AnimatedVisibility(visible = dockVisible) {
                    ControlDock(
                        deviceState = deviceState,
                        frame = frame,
                        decodeState = decodeState,
                        useLanczos = useLanczos,
                        onToggleLanczos = onToggleLanczos,
                        steppedZoom = steppedZoom,
                        onToggleSteppedZoom = onToggleSteppedZoom,
                        xyMode = xyMode,
                        onToggleXyMode = { xyMode = it },
                        persistenceEnabled = persistenceEnabled,
                        onTogglePersistence = onTogglePersistence,
                        cursorMode = cursorMode,
                        onCursorModeChange = { cursorMode = it },
                        onChannelToggle = onChannelToggle,
                        onChannelCouplingToggle = onChannelCouplingToggle,
                        onChannelProbeChange = onChannelProbeChange,
                        onChannelOffsetStep = onChannelOffsetStep,
                        onChannelOffsetReset = onChannelOffsetReset,
                        onScaleStep = onScaleStep,
                        onTimeScaleStep = onTimeScaleStep,
                        onToggleRollMode = onToggleRollMode,
                        onSweepChange = onSweepChange,
                        onTriggerSourceChange = onTriggerSourceChange,
                        onToggleTriggerSlope = onToggleTriggerSlope,
                        onToggleTriggerNrej = onToggleTriggerNrej,
                        onForceTrigger = onForceTrigger,
                        onDecodeToggle = onDecodeToggle,
                        onDecodeProtocolChange = onDecodeProtocolChange,
                        onDecodeBaudChange = onDecodeBaudChange,
                        onDecodeSourceChange = onDecodeSourceChange,
                        onDecodeThresholdStep = onDecodeThresholdStep,
                        onOpenDecodeLog = onOpenDecodeLog,
                        modifier = Modifier
                            .width(232.dp)
                            .fillMaxHeight()
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                ScopePlotColumn(
                    frame = frame,
                    deviceState = deviceState,
                    decodeState = decodeState,
                    dockVisible = dockVisible,
                    useLanczos = useLanczos,
                    steppedZoom = steppedZoom,
                    xyMode = xyMode,
                    persistenceEnabled = persistenceEnabled,
                    cursorMode = cursorMode,
                    cursorAx = cursorAx,
                    cursorBx = cursorBx,
                    cursorAy = cursorAy,
                    cursorBy = cursorBy,
                    onCursorChange = { ax, bx, ay, by ->
                        cursorAx = ax
                        cursorBx = bx
                        cursorAy = ay
                        cursorBy = by
                    },
                    onCycleCursorMode = {
                        val entries = CursorMode.entries
                        cursorMode = entries[(cursorMode.ordinal + 1) % entries.size]
                    },
                    onToggleXyMode = { xyMode = !xyMode },
                    onTogglePersistence = { onTogglePersistence(!persistenceEnabled) },
                    hZoom = hZoom,
                    hPan = hPan,
                    onZoomPanChange = { newZoom, newPan ->
                        hZoom = newZoom
                        hPan = newPan
                    },
                    onResetZoom = {
                        hZoom = 1f
                        hPan = 0.5f
                    },
                    onToggleDock = { dockVisible = !dockVisible },
                    onTriggerLevelChange = onTriggerLevelChange,
                    onChannelOffsetVolts = onChannelOffsetVolts,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                AnimatedVisibility(visible = dockVisible) {
                    ControlDock(
                        deviceState = deviceState,
                        frame = frame,
                        decodeState = decodeState,
                        useLanczos = useLanczos,
                        onToggleLanczos = onToggleLanczos,
                        steppedZoom = steppedZoom,
                        onToggleSteppedZoom = onToggleSteppedZoom,
                        xyMode = xyMode,
                        onToggleXyMode = { xyMode = it },
                        persistenceEnabled = persistenceEnabled,
                        onTogglePersistence = onTogglePersistence,
                        cursorMode = cursorMode,
                        onCursorModeChange = { cursorMode = it },
                        onChannelToggle = onChannelToggle,
                        onChannelCouplingToggle = onChannelCouplingToggle,
                        onChannelProbeChange = onChannelProbeChange,
                        onChannelOffsetStep = onChannelOffsetStep,
                        onChannelOffsetReset = onChannelOffsetReset,
                        onScaleStep = onScaleStep,
                        onTimeScaleStep = onTimeScaleStep,
                        onToggleRollMode = onToggleRollMode,
                        onSweepChange = onSweepChange,
                        onTriggerSourceChange = onTriggerSourceChange,
                        onToggleTriggerSlope = onToggleTriggerSlope,
                        onToggleTriggerNrej = onToggleTriggerNrej,
                        onForceTrigger = onForceTrigger,
                        onDecodeToggle = onDecodeToggle,
                        onDecodeProtocolChange = onDecodeProtocolChange,
                        onDecodeBaudChange = onDecodeBaudChange,
                        onDecodeSourceChange = onDecodeSourceChange,
                        onDecodeThresholdStep = onDecodeThresholdStep,
                        onOpenDecodeLog = onOpenDecodeLog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScopePlotColumn(
    frame: WaveFrame,
    deviceState: DeviceState,
    decodeState: DecodeState,
    dockVisible: Boolean,
    useLanczos: Boolean,
    steppedZoom: Boolean,
    xyMode: Boolean,
    persistenceEnabled: Boolean,
    cursorMode: CursorMode,
    cursorAx: Float,
    cursorBx: Float,
    cursorAy: Float,
    cursorBy: Float,
    onCursorChange: (Float, Float, Float, Float) -> Unit,
    onCycleCursorMode: () -> Unit,
    onToggleXyMode: () -> Unit,
    onTogglePersistence: () -> Unit,
    hZoom: Float,
    hPan: Float,
    onZoomPanChange: (Float, Float) -> Unit,
    onResetZoom: () -> Unit,
    onToggleDock: () -> Unit,
    onTriggerLevelChange: (Double) -> Unit,
    onChannelOffsetVolts: (Int, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val curZoom by rememberUpdatedState(hZoom)
    val curPan by rememberUpdatedState(hPan)
    val curStepped by rememberUpdatedState(steppedZoom)
    val curTrigLevel by rememberUpdatedState(deviceState.trig.level)
    val curFrame by rememberUpdatedState(frame)
    val curVdiv by rememberUpdatedState(frame.ch1.vdiv.takeIf { it > 0.0 } ?: 1.0)
    val curCursorMode by rememberUpdatedState(cursorMode)
    val curAx by rememberUpdatedState(cursorAx)
    val curBx by rememberUpdatedState(cursorBx)
    val curAy by rememberUpdatedState(cursorAy)
    val curBy by rememberUpdatedState(cursorBy)
    val onZoomPanUpdated by rememberUpdatedState(onZoomPanChange)
    val onTrigUpdated by rememberUpdatedState(onTriggerLevelChange)
    val onOffsetUpdated by rememberUpdatedState(onChannelOffsetVolts)
    val onCursorUpdated by rememberUpdatedState(onCursorChange)

    Column(modifier = modifier.padding(6.dp)) {
        // Plot area with smooth 120Hz pinch-to-zoom, horizontal pan, GND marker drag, cursor drag, and trigger drag
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { onResetZoom() }
                    )
                }
                .pointerInput(Unit) {
                    val zoomSteps = listOf(1f, 2f, 5f, 10f, 20f)
                    var zoomAcc = 1f
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        var nextZoom = curZoom
                        var nextPan = curPan

                        if (abs(zoom - 1f) > 0.005f) {
                            if (curStepped) {
                                zoomAcc *= zoom
                                if (zoomAcc >= 1.35f) {
                                    val idx = zoomSteps.indexOfFirst { it > nextZoom + 0.05f }
                                    if (idx >= 0) nextZoom = zoomSteps[idx]
                                    zoomAcc = 1f
                                } else if (zoomAcc <= 0.74f) {
                                    val idx = zoomSteps.indexOfLast { it < nextZoom - 0.05f }
                                    if (idx >= 0) nextZoom = zoomSteps[idx]
                                    zoomAcc = 1f
                                }
                            } else {
                                nextZoom = (nextZoom * zoom).coerceIn(1f, 20f)
                            }
                        }

                        var handledSpecial = false
                        if (abs(zoom - 1f) <= 0.01f && size.width > 0 && size.height > 0) {
                            // 1) Left-edge GND marker vertical drag
                            if (centroid.x < 64f && abs(pan.y) > 0.3f) {
                                val h = size.height.toFloat()
                                val ch1Y = if (curFrame.ch1.valid && curFrame.ch1.vdiv > 0.0) {
                                    (h / 2f) - ((curFrame.ch1.offs / curFrame.ch1.vdiv).toFloat() * (h / 8f))
                                } else Float.MAX_VALUE
                                val ch2Y = if (curFrame.ch2.valid && curFrame.ch2.vdiv > 0.0) {
                                    (h / 2f) - ((curFrame.ch2.offs / curFrame.ch2.vdiv).toFloat() * (h / 8f))
                                } else Float.MAX_VALUE
                                val chIdx = if (abs(centroid.y - ch1Y) <= abs(centroid.y - ch2Y) && curFrame.ch1.valid) 0 else if (curFrame.ch2.valid) 1 else -1
                                if (chIdx >= 0) {
                                    val ch = if (chIdx == 0) curFrame.ch1 else curFrame.ch2
                                    val deltaVolts = -(pan.y / h) * 8.0 * ch.vdiv
                                    onOffsetUpdated(chIdx, ch.offs + deltaVolts)
                                    handledSpecial = true
                                }
                            }

                            // 2) Cursor A/B drag
                            if (!handledSpecial && curCursorMode != CursorMode.OFF) {
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                val touchTol = 54f
                                val axPx = curAx * w
                                val bxPx = curBx * w
                                val ayPx = curAy * h
                                val byPx = curBy * h

                                if ((curCursorMode == CursorMode.TIME || curCursorMode == CursorMode.BOTH) && abs(pan.x) >= abs(pan.y) * 0.7f) {
                                    val dA = abs(centroid.x - axPx)
                                    val dB = abs(centroid.x - bxPx)
                                    if (minOf(dA, dB) < touchTol) {
                                        if (dA <= dB) {
                                            onCursorUpdated((curAx + pan.x / w).coerceIn(0f, 1f), curBx, curAy, curBy)
                                        } else {
                                            onCursorUpdated(curAx, (curBx + pan.x / w).coerceIn(0f, 1f), curAy, curBy)
                                        }
                                        handledSpecial = true
                                    }
                                }
                                if (!handledSpecial && (curCursorMode == CursorMode.VOLT || curCursorMode == CursorMode.BOTH) && abs(pan.y) > abs(pan.x) * 0.7f) {
                                    val dA = abs(centroid.y - ayPx)
                                    val dB = abs(centroid.y - byPx)
                                    if (minOf(dA, dB) < touchTol) {
                                        if (dA <= dB) {
                                            onCursorUpdated(curAx, curBx, (curAy + pan.y / h).coerceIn(0f, 1f), curBy)
                                        } else {
                                            onCursorUpdated(curAx, curBx, curAy, (curBy + pan.y / h).coerceIn(0f, 1f))
                                        }
                                        handledSpecial = true
                                    }
                                }
                            }
                        }

                        if (!handledSpecial) {
                            if (abs(pan.x) > 0.25f && nextZoom > 1.01f) {
                                val deltaPan = -(pan.x / size.width) / nextZoom
                                nextPan = (nextPan + deltaPan).coerceIn(0f, 1f)
                            } else if (abs(zoom - 1f) <= 0.01f && abs(pan.y) > abs(pan.x) * 1.4f && abs(pan.y) > 0.5f) {
                                val deltaVolts = -(pan.y / size.height) * 8.0 * curVdiv
                                onTrigUpdated(curTrigLevel + deltaVolts)
                            }
                        }

                        if (nextZoom != curZoom || nextPan != curPan) {
                            onZoomPanUpdated(nextZoom, nextPan)
                        }
                    }
                }
        ) {
            WaveCanvas(
                frame = frame,
                useLanczos = useLanczos,
                triggerLevelVolts = deviceState.trig.level,
                hZoom = hZoom,
                hPan = hPan,
                xyMode = xyMode,
                persistenceEnabled = persistenceEnabled,
                cursorMode = cursorMode,
                cursorAx = cursorAx,
                cursorBx = cursorBx,
                cursorAy = cursorAy,
                cursorBy = cursorBy,
                decodeState = decodeState,
                modifier = Modifier.fillMaxSize()
            )

            // Single non-overlapping top overlay row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ChannelBadge(
                        label = "CH1",
                        vdiv = frame.ch1.vdiv.takeIf { it > 0 } ?: 1.0,
                        ac = deviceState.ch1.ac,
                        prob = deviceState.ch1.prob,
                        enabled = frame.ch1.valid,
                        color = ZoyiColors.Ch1Yellow
                    )
                    ChannelBadge(
                        label = "CH2",
                        vdiv = frame.ch2.vdiv.takeIf { it > 0 } ?: 1.0,
                        ac = deviceState.ch2.ac,
                        prob = deviceState.ch2.prob,
                        enabled = frame.ch2.valid,
                        color = ZoyiColors.Ch2Cyan
                    )
                    OverlayMiniChip(
                        label = if (xyMode) "XY" else "Y-T",
                        active = xyMode,
                        color = ZoyiColors.Ch2Cyan,
                        onClick = onToggleXyMode
                    )
                    OverlayMiniChip(
                        label = "PERS",
                        active = persistenceEnabled,
                        color = ZoyiColors.AccentBlue,
                        onClick = onTogglePersistence
                    )
                    OverlayMiniChip(
                        label = if (cursorMode == CursorMode.OFF) "A/B" else "A/B:${cursorMode.label}",
                        active = cursorMode != CursorMode.OFF,
                        color = ZoyiColors.RunGreen,
                        onClick = onCycleCursorMode
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ZoyiColors.AmoledBg.copy(alpha = 0.82f))
                            .border(1.dp, ZoyiColors.TriggerCoral.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "T${deviceState.trig.source}${if (deviceState.trig.rising) "↑" else "↓"}:%.2fV".format(deviceState.trig.level),
                            color = ZoyiColors.TriggerCoral,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ZoyiColors.SurfaceElevated.copy(alpha = 0.88f))
                            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(6.dp))
                            .clickable(onClick = onToggleDock)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (dockVisible) "Ukryj" else "Panel",
                            color = ZoyiColors.TextPrimary,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            // Cursor readout pill (BottomStart)
            if (cursorMode != CursorMode.OFF) {
                val refCh = if (frame.ch1.valid) frame.ch1 else frame.ch2
                val n = refCh.v.size.coerceAtLeast(2)
                val visibleSpanS = ((n - 1) / hZoom.coerceAtLeast(1f)) * refCh.xinc.takeIf { it > 0.0 }.let { it ?: 1e-5 }
                val dt = abs(cursorBx - cursorAx) * visibleSpanS
                val freq = if (dt > 1e-12) 1.0 / dt else 0.0
                val vdiv = refCh.vdiv.takeIf { it > 0.0 } ?: 1.0
                val va = (0.5f - cursorAy) * 8.0 * vdiv - refCh.offs
                val vb = (0.5f - cursorBy) * 8.0 * vdiv - refCh.offs
                val dv = abs(vb - va)
                val cursorText = buildString {
                    if (cursorMode == CursorMode.TIME || cursorMode == CursorMode.BOTH) {
                        append("Δt=${formatSi(dt, "s")}")
                        if (freq > 0.0) append(" (${formatSi(freq, "Hz")})")
                    }
                    if (cursorMode == CursorMode.BOTH) append(" • ")
                    if (cursorMode == CursorMode.VOLT || cursorMode == CursorMode.BOTH) {
                        append("ΔV=${"%.3f".format(dv)}V (A:${"%.2f".format(va)} B:${"%.2f".format(vb)})")
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ZoyiColors.AmoledBg.copy(alpha = 0.86f))
                        .border(1.dp, ZoyiColors.RunGreen.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = cursorText,
                        color = ZoyiColors.RunGreen,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            if (hZoom > 1.05f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ZoyiColors.AmoledBg.copy(alpha = 0.8f))
                        .border(1.dp, ZoyiColors.AccentBlue.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .clickable(onClick = onResetZoom)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "%.1fx (2x tap reset)".format(hZoom),
                        color = ZoyiColors.AccentBlue,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Overview Strip synced with hZoom and hPan
        OverviewStrip(
            hZoom = hZoom,
            hPan = hPan,
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Full Measurement Bar
        MeasurementBar(
            frame = frame,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ChannelBadge(
    label: String,
    vdiv: Double,
    ac: Boolean,
    prob: Double,
    enabled: Boolean,
    color: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(ZoyiColors.AmoledBg.copy(alpha = 0.82f))
            .border(1.dp, (if (enabled) color else ZoyiColors.TextMuted).copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        val probStr = if (prob >= 10.0) " ${prob.toInt()}x" else ""
        Text(
            text = if (enabled) "$label %.2fV ${if (ac) "AC" else "DC"}$probStr".format(vdiv) else "$label OFF",
            color = if (enabled) color else ZoyiColors.TextMuted,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun OverviewStrip(
    hZoom: Float,
    hPan: Float,
    modifier: Modifier = Modifier
) {
    val accentBlue = ZoyiColors.AccentBlue
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(ZoyiColors.SurfaceDark)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(6.dp))
    ) {
        val w = size.width
        val h = size.height
        val boxWidth = (w / hZoom.coerceAtLeast(1f)).coerceIn(8f, w)
        val boxStart = (w - boxWidth) * hPan.coerceIn(0f, 1f)
        drawRect(
            color = accentBlue.copy(alpha = 0.18f),
            topLeft = Offset(boxStart, 0f),
            size = Size(boxWidth, h)
        )
        drawRect(
            color = accentBlue.copy(alpha = 0.75f),
            topLeft = Offset(boxStart, 0f),
            size = Size(boxWidth, h),
            style = Stroke(width = 1.5f)
        )
    }
}

private data class ScopeMeas(
    val vpp: Float,
    val vMax: Float,
    val vMin: Float,
    val vAvg: Float,
    val vRms: Float,
    val freqHz: Double?,
    val periodS: Double?,
    val dutyPct: Double?
)

private fun computeMeasurements(ch: ChannelFrame): ScopeMeas? {
    val v = ch.v
    if (!ch.valid || v.isEmpty()) return null

    var min = Float.POSITIVE_INFINITY
    var max = Float.NEGATIVE_INFINITY
    var sum = 0.0
    var sumSq = 0.0
    for (s in v) {
        if (s < min) min = s
        if (s > max) max = s
        sum += s
        sumSq += s * s
    }
    val n = v.size
    val avg = (sum / n).toFloat()
    val rms = sqrt(sumSq / n).toFloat()
    val vpp = max - min

    var freqHz: Double? = null
    var periodS: Double? = null
    var dutyPct: Double? = null

    if (ch.xinc > 0.0 && vpp > 1e-4f) {
        val mid = (max + min) / 2f
        val hyst = vpp * 0.08f
        var highCount = 0
        var stateHigh = v[0] >= mid
        var firstRise = -1.0
        var lastRise = -1.0
        var rises = 0

        for (i in 1 until n) {
            val s = v[i]
            if (s >= mid) highCount++
            if (!stateHigh && s > mid + hyst) {
                stateHigh = true
                val prev = v[i - 1]
                val frac = if (s != prev) ((mid - prev) / (s - prev)).toDouble().coerceIn(0.0, 1.0) else 0.0
                val idx = (i - 1) + frac
                if (firstRise < 0) firstRise = idx
                lastRise = idx
                rises++
            } else if (stateHigh && s < mid - hyst) {
                stateHigh = false
            }
        }
        dutyPct = 100.0 * highCount / n
        if (rises >= 2 && lastRise > firstRise) {
            val avgPeriodSamples = (lastRise - firstRise) / (rises - 1)
            val p = avgPeriodSamples * ch.xinc
            if (p > 0.0) {
                periodS = p
                freqHz = 1.0 / p
            }
        }
    }

    return ScopeMeas(vpp, max, min, avg, rms, freqHz, periodS, dutyPct)
}

private fun formatSi(value: Double, unit: String): String {
    val a = abs(value)
    return when {
        a >= 1e6 -> "%.2f M%s".format(value / 1e6, unit)
        a >= 1e3 -> "%.2f k%s".format(value / 1e3, unit)
        a >= 1.0 -> "%.2f %s".format(value, unit)
        a >= 1e-3 -> "%.2f m%s".format(value * 1e3, unit)
        a >= 1e-6 -> "%.1f µ%s".format(value * 1e6, unit)
        else -> "%.2e %s".format(value, unit)
    }
}

@Composable
private fun MeasurementBar(
    frame: WaveFrame,
    modifier: Modifier = Modifier
) {
    var measCh by remember { mutableIntStateOf(0) }
    val activeCh = if (measCh == 0 && frame.ch1.valid) frame.ch1 else if (frame.ch2.valid) frame.ch2 else frame.ch1
    val chColor = if (measCh == 0) ZoyiColors.Ch1Yellow else ZoyiColors.Ch2Cyan
    val m = computeMeasurements(activeCh)

    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Channel selector card with LED dot
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(chColor.copy(alpha = 0.16f))
                .border(1.dp, chColor.copy(alpha = 0.75f), RoundedCornerShape(8.dp))
                .clickable { measCh = if (measCh == 0) 1 else 0 }
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(chColor)
            )
            Text(
                text = "CH${measCh + 1}",
                color = chColor,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        if (m != null) {
            MeasChip("FREQ", m.freqHz?.let { formatSi(it, "Hz") } ?: "--", chColor)
            MeasChip("PERIOD", m.periodS?.let { formatSi(it, "s") } ?: "--", chColor)
            MeasChip("VPP", "%.2f V".format(m.vpp), chColor)
            MeasChip("RMS", "%.2f V".format(m.vRms), chColor)
            MeasChip("AVG", "%.2f V".format(m.vAvg), chColor)
            MeasChip("MAX", "%.2f V".format(m.vMax), chColor)
            MeasChip("MIN", "%.2f V".format(m.vMin), chColor)
            MeasChip("DUTY", m.dutyPct?.let { "%.0f%%".format(it) } ?: "--", chColor)
        } else {
            MeasChip("SYGNAŁ", "Brak", ZoyiColors.TextMuted)
        }
        MeasChip("PTS", "${activeCh.count}", ZoyiColors.TextPrimary)
        MeasChip("SEQ", "${frame.seq}", ZoyiColors.TextMuted)
    }
}

@Composable
private fun MeasChip(label: String, value: String, color: Color) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ZoyiColors.SurfaceDark)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = label,
            color = ZoyiColors.TextMuted,
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 9.sp
        )
        Text(
            text = value,
            color = color,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun ControlDock(
    deviceState: DeviceState,
    frame: WaveFrame,
    decodeState: DecodeState,
    useLanczos: Boolean,
    onToggleLanczos: (Boolean) -> Unit,
    steppedZoom: Boolean,
    onToggleSteppedZoom: (Boolean) -> Unit,
    xyMode: Boolean,
    onToggleXyMode: (Boolean) -> Unit,
    persistenceEnabled: Boolean,
    onTogglePersistence: (Boolean) -> Unit,
    cursorMode: CursorMode,
    onCursorModeChange: (CursorMode) -> Unit,
    onChannelToggle: (Int, Boolean) -> Unit,
    onChannelCouplingToggle: (Int) -> Unit,
    onChannelProbeChange: (Int, Double) -> Unit,
    onChannelOffsetStep: (Int, Int) -> Unit,
    onChannelOffsetReset: (Int) -> Unit,
    onScaleStep: (Int, Int) -> Unit,
    onTimeScaleStep: (Int) -> Unit,
    onToggleRollMode: () -> Unit,
    onSweepChange: (TriggerSweep) -> Unit,
    onTriggerSourceChange: (Int) -> Unit,
    onToggleTriggerSlope: () -> Unit,
    onToggleTriggerNrej: () -> Unit,
    onForceTrigger: () -> Unit,
    onDecodeToggle: (Boolean) -> Unit,
    onDecodeProtocolChange: (DecodeProtocol) -> Unit,
    onDecodeBaudChange: (Int) -> Unit,
    onDecodeSourceChange: (Int) -> Unit,
    onDecodeThresholdStep: (Int) -> Unit,
    onOpenDecodeLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("CH1", "CH2", "TIME", "TRIG", "BUS")

    Column(
        modifier = modifier
            .background(ZoyiColors.SurfaceDark)
            .border(1.dp, ZoyiColors.BorderSubtle)
            .padding(8.dp)
    ) {
        // Tab bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            tabs.forEachIndexed { idx, title ->
                val selected = tab == idx
                val tabColor = when (idx) {
                    0 -> ZoyiColors.Ch1Yellow
                    1 -> ZoyiColors.Ch2Cyan
                    2 -> ZoyiColors.AccentBlue
                    3 -> ZoyiColors.TriggerCoral
                    else -> ZoyiColors.RunGreen
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) tabColor.copy(alpha = 0.18f) else ZoyiColors.AmoledBg)
                        .border(
                            1.dp,
                            if (selected) tabColor else ZoyiColors.BorderSubtle,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable { tab = idx }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (selected) tabColor else ZoyiColors.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (tab) {
                0, 1 -> {
                    val chIdx = tab
                    val chFrame = if (chIdx == 0) frame.ch1 else frame.ch2
                    val chState = if (chIdx == 0) deviceState.ch1 else deviceState.ch2
                    val chColor = if (chIdx == 0) ZoyiColors.Ch1Yellow else ZoyiColors.Ch2Cyan

                    DockToggleRow(
                        label = "Kanał ${chIdx + 1}",
                        checked = chFrame.valid,
                        activeColor = chColor,
                        onToggle = { onChannelToggle(chIdx, !chFrame.valid) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("V/div", color = ZoyiColors.TextMuted, fontSize = 11.sp)
                        Text(
                            text = "%.2f V".format(chFrame.vdiv.takeIf { it > 0 } ?: 1.0),
                            color = chColor,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DockActionBtn("−", ZoyiColors.TextPrimary, Modifier.weight(1f)) { onScaleStep(chIdx, -1) }
                        DockActionBtn("+", ZoyiColors.TextPrimary, Modifier.weight(1f)) { onScaleStep(chIdx, +1) }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Offset", color = ZoyiColors.TextMuted, fontSize = 11.sp)
                        Text(
                            text = "%.2f V".format(chFrame.offs),
                            color = ZoyiColors.TextPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DockActionBtn("↓", ZoyiColors.TextPrimary, Modifier.weight(1f)) { onChannelOffsetStep(chIdx, -1) }
                        DockActionBtn("0 V", ZoyiColors.TextMuted, Modifier.weight(1f)) { onChannelOffsetReset(chIdx) }
                        DockActionBtn("↑", ZoyiColors.TextPrimary, Modifier.weight(1f)) { onChannelOffsetStep(chIdx, +1) }
                    }

                    // Coupling + Probe
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(false to "DC", true to "AC").forEach { (isAc, label) ->
                            val selected = chState.ac == isAc
                            DockChip(
                                text = label,
                                selected = selected,
                                activeColor = chColor,
                                modifier = Modifier.weight(1f),
                                onClick = { if (!selected) onChannelCouplingToggle(chIdx) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1.0, 10.0, 100.0).forEach { p ->
                            DockChip(
                                text = "${p.toInt()}x",
                                selected = chState.prob == p,
                                activeColor = chColor,
                                modifier = Modifier.weight(1f),
                                onClick = { onChannelProbeChange(chIdx, p) }
                            )
                        }
                    }
                }

                2 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Podstawa czasu", color = ZoyiColors.TextMuted, fontSize = 11.sp)
                        Text(
                            text = if (frame.scal > 0) "%.3e s".format(frame.scal) else "1.00 ms/div",
                            color = ZoyiColors.AccentBlue,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DockActionBtn("Szybciej (−)", ZoyiColors.TextPrimary, Modifier.weight(1f)) { onTimeScaleStep(-1) }
                        DockActionBtn("Wolniej (+)", ZoyiColors.TextPrimary, Modifier.weight(1f)) { onTimeScaleStep(+1) }
                    }

                    DockToggleRow(
                        label = "Tryb Roll",
                        checked = deviceState.tele.roll,
                        activeColor = ZoyiColors.AccentBlue,
                        onToggle = onToggleRollMode
                    )
                    DockToggleRow(
                        label = "Interpolacja sin(x)/x",
                        checked = useLanczos,
                        activeColor = ZoyiColors.Ch2Cyan,
                        onToggle = { onToggleLanczos(!useLanczos) }
                    )
                    DockToggleRow(
                        label = "Zoom skokowy (1-2-5)",
                        checked = steppedZoom,
                        activeColor = ZoyiColors.Ch1Yellow,
                        onToggle = { onToggleSteppedZoom(!steppedZoom) }
                    )
                    DockToggleRow(
                        label = "Tryb XY (Lissajous)",
                        checked = xyMode,
                        activeColor = ZoyiColors.Ch2Cyan,
                        onToggle = { onToggleXyMode(!xyMode) }
                    )
                    DockToggleRow(
                        label = "Poświata (Persistence)",
                        checked = persistenceEnabled,
                        activeColor = ZoyiColors.AccentBlue,
                        onToggle = { onTogglePersistence(!persistenceEnabled) }
                    )
                    Text("Kursory A/B", color = ZoyiColors.TextMuted, fontSize = 10.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        CursorMode.entries.forEach { m ->
                            DockChip(
                                text = m.label,
                                selected = cursorMode == m,
                                activeColor = ZoyiColors.RunGreen,
                                modifier = Modifier.weight(1f),
                                onClick = { onCursorModeChange(m) }
                            )
                        }
                    }
                }

                3 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Poziom Trig", color = ZoyiColors.TextMuted, fontSize = 11.sp)
                        Text(
                            text = "%.2f V".format(deviceState.trig.level),
                            color = ZoyiColors.TriggerCoral,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }

                    // Source + Slope
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        DockChip(
                            text = "CH1",
                            selected = deviceState.trig.source == 1,
                            activeColor = ZoyiColors.Ch1Yellow,
                            modifier = Modifier.weight(1f),
                            onClick = { onTriggerSourceChange(0) }
                        )
                        DockChip(
                            text = "CH2",
                            selected = deviceState.trig.source == 2,
                            activeColor = ZoyiColors.Ch2Cyan,
                            modifier = Modifier.weight(1f),
                            onClick = { onTriggerSourceChange(1) }
                        )
                        DockChip(
                            text = if (deviceState.trig.rising) "↑ Rise" else "↓ Fall",
                            selected = true,
                            activeColor = ZoyiColors.TriggerCoral,
                            modifier = Modifier.weight(1.2f),
                            onClick = onToggleTriggerSlope
                        )
                    }

                    // Sweep
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        TriggerSweep.entries.forEach { sweep ->
                            DockChip(
                                text = sweep.scpiName,
                                selected = deviceState.trig.sweep == sweep,
                                activeColor = ZoyiColors.TriggerCoral,
                                modifier = Modifier.weight(1f),
                                onClick = { onSweepChange(sweep) }
                            )
                        }
                    }

                    DockToggleRow(
                        label = "Noise Reject (NREJ)",
                        checked = deviceState.trig.nrej,
                        activeColor = ZoyiColors.TriggerCoral,
                        onToggle = onToggleTriggerNrej
                    )

                    DockActionBtn("Force Trigger", ZoyiColors.TriggerCoral, Modifier.fillMaxWidth()) {
                        onForceTrigger()
                    }
                }

                4 -> {
                    DockToggleRow(
                        label = "Dekoder (${decodeState.protocol.label})",
                        checked = decodeState.enabled,
                        activeColor = ZoyiColors.RunGreen,
                        onToggle = { onDecodeToggle(!decodeState.enabled) }
                    )

                    Text("Protokół", color = ZoyiColors.TextMuted, fontSize = 10.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        DecodeProtocol.entries.filter { it != DecodeProtocol.OFF }.forEach { proto ->
                            DockChip(
                                text = proto.label,
                                selected = decodeState.protocol == proto,
                                activeColor = ZoyiColors.RunGreen,
                                modifier = Modifier.width(66.dp),
                                onClick = { onDecodeProtocolChange(proto) }
                            )
                        }
                    }

                    // Source channel + Baudrate
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        DockChip(
                            text = "CH1",
                            selected = decodeState.sourceCh == 0,
                            activeColor = ZoyiColors.Ch1Yellow,
                            modifier = Modifier.weight(1f),
                            onClick = { onDecodeSourceChange(0) }
                        )
                        DockChip(
                            text = "CH2",
                            selected = decodeState.sourceCh == 1,
                            activeColor = ZoyiColors.Ch2Cyan,
                            modifier = Modifier.weight(1f),
                            onClick = { onDecodeSourceChange(1) }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf(9600 to "9.6k", 115200 to "115k", 500000 to "500k").forEach { (baud, lbl) ->
                            DockChip(
                                text = lbl,
                                selected = decodeState.baudRate == baud,
                                activeColor = ZoyiColors.Ch2Cyan,
                                modifier = Modifier.weight(1f),
                                onClick = { onDecodeBaudChange(baud) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Próg (Thr)", color = ZoyiColors.TextMuted, fontSize = 10.sp)
                        Text(
                            text = "${decodeState.thresholdMv} mV",
                            color = ZoyiColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DockActionBtn("−200mV", ZoyiColors.TextPrimary, Modifier.weight(1f)) { onDecodeThresholdStep(-200) }
                        DockActionBtn("+200mV", ZoyiColors.TextPrimary, Modifier.weight(1f)) { onDecodeThresholdStep(200) }
                    }

                    DockActionBtn(
                        text = "Log ramek (${decodeState.events.size})",
                        textColor = ZoyiColors.RunGreen,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenDecodeLog
                    )
                }
            }
        }
    }
}

@Composable
private fun DockActionBtn(
    text: String,
    textColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(30.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(ZoyiColors.SurfaceElevated)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun DockChip(
    text: String,
    selected: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) activeColor.copy(alpha = 0.2f) else ZoyiColors.AmoledBg)
            .border(
                1.dp,
                if (selected) activeColor else ZoyiColors.BorderSubtle,
                RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) activeColor else ZoyiColors.TextMuted,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun DockToggleRow(
    label: String,
    checked: Boolean,
    activeColor: Color,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(ZoyiColors.AmoledBg)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = ZoyiColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(if (checked) activeColor.copy(alpha = 0.22f) else ZoyiColors.SurfaceElevated)
                .border(
                    1.dp,
                    if (checked) activeColor else ZoyiColors.BorderSubtle,
                    RoundedCornerShape(5.dp)
                )
                .padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (checked) "ON" else "OFF",
                color = if (checked) activeColor else ZoyiColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun OverlayMiniChip(
    label: String,
    active: Boolean,
    color: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) color.copy(alpha = 0.22f) else ZoyiColors.AmoledBg.copy(alpha = 0.78f))
            .border(1.dp, if (active) color else ZoyiColors.BorderSubtle, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            color = if (active) color else ZoyiColors.TextMuted,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}


