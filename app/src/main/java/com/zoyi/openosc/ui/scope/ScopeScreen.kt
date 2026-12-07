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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.zoyi.openosc.model.DeviceState
import com.zoyi.openosc.model.TriggerSweep
import com.zoyi.openosc.model.WaveFrame
import com.zoyi.openosc.ui.WaveCanvas
import com.zoyi.openosc.ui.theme.ZoyiColors
import kotlin.math.abs

/**
 * Adaptive Oscilloscope screen optimized for Galaxy S26 Ultra (~6.9" QHD+ AMOLED).
 * - Landscape: maximizes WaveCanvas on the left, thumb-friendly ControlDock on the right.
 * - Portrait: WaveCanvas + Overview + MeasBar on top, ControlDock at bottom.
 */
@Composable
fun ScopeScreen(
    frame: WaveFrame,
    deviceState: DeviceState,
    onTriggerLevelChange: (Double) -> Unit,
    onChannelToggle: (Int, Boolean) -> Unit,
    onChannelCouplingToggle: (Int) -> Unit,
    onScaleStep: (Int, Int) -> Unit,      // (ch 0/1, dir -1/+1)
    onTimeScaleStep: (Int) -> Unit,        // (dir -1/+1)
    onSweepChange: (TriggerSweep) -> Unit,
    modifier: Modifier = Modifier
) {
    var dockVisible by remember { mutableStateOf(true) }
    var useLanczos by remember { mutableStateOf(true) }
    var steppedZoom by remember { mutableStateOf(false) }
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
                    dockVisible = dockVisible,
                    useLanczos = useLanczos,
                    steppedZoom = steppedZoom,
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
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                AnimatedVisibility(visible = dockVisible) {
                    ControlDock(
                        deviceState = deviceState,
                        frame = frame,
                        useLanczos = useLanczos,
                        onToggleLanczos = { useLanczos = it },
                        steppedZoom = steppedZoom,
                        onToggleSteppedZoom = { steppedZoom = it },
                        onChannelToggle = onChannelToggle,
                        onChannelCouplingToggle = onChannelCouplingToggle,
                        onScaleStep = onScaleStep,
                        onTimeScaleStep = onTimeScaleStep,
                        onSweepChange = onSweepChange,
                        modifier = Modifier
                            .width(216.dp)
                            .fillMaxHeight()
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                ScopePlotColumn(
                    frame = frame,
                    deviceState = deviceState,
                    dockVisible = dockVisible,
                    useLanczos = useLanczos,
                    steppedZoom = steppedZoom,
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                AnimatedVisibility(visible = dockVisible) {
                    ControlDock(
                        deviceState = deviceState,
                        frame = frame,
                        useLanczos = useLanczos,
                        onToggleLanczos = { useLanczos = it },
                        steppedZoom = steppedZoom,
                        onToggleSteppedZoom = { steppedZoom = it },
                        onChannelToggle = onChannelToggle,
                        onChannelCouplingToggle = onChannelCouplingToggle,
                        onScaleStep = onScaleStep,
                        onTimeScaleStep = onTimeScaleStep,
                        onSweepChange = onSweepChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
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
    dockVisible: Boolean,
    useLanczos: Boolean,
    steppedZoom: Boolean,
    hZoom: Float,
    hPan: Float,
    onZoomPanChange: (Float, Float) -> Unit,
    onResetZoom: () -> Unit,
    onToggleDock: () -> Unit,
    onTriggerLevelChange: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val curZoom by rememberUpdatedState(hZoom)
    val curPan by rememberUpdatedState(hPan)
    val curStepped by rememberUpdatedState(steppedZoom)
    val curTrigLevel by rememberUpdatedState(deviceState.trig.level)
    val curVdiv by rememberUpdatedState(frame.ch1.vdiv.takeIf { it > 0.0 } ?: 1.0)
    val onZoomPanUpdated by rememberUpdatedState(onZoomPanChange)
    val onTrigUpdated by rememberUpdatedState(onTriggerLevelChange)

    Column(modifier = modifier.padding(6.dp)) {
        // Plot area with smooth 120Hz pinch-to-zoom, horizontal pan, vertical trigger drag, and double-tap reset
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
                    detectTransformGestures { _, pan, zoom, _ ->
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

                        if (abs(pan.x) > 0.25f && nextZoom > 1.01f) {
                            val deltaPan = -(pan.x / size.width) / nextZoom
                            nextPan = (nextPan + deltaPan).coerceIn(0f, 1f)
                        } else if (abs(zoom - 1f) <= 0.01f && abs(pan.y) > abs(pan.x) * 1.4f && abs(pan.y) > 0.5f) {
                            val deltaVolts = -(pan.y / size.height) * 8.0 * curVdiv
                            onTrigUpdated(curTrigLevel + deltaVolts)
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
                        enabled = frame.ch1.valid,
                        color = ZoyiColors.Ch1Yellow
                    )
                    ChannelBadge(
                        label = "CH2",
                        vdiv = frame.ch2.vdiv.takeIf { it > 0 } ?: 1.0,
                        ac = deviceState.ch2.ac,
                        enabled = frame.ch2.valid,
                        color = ZoyiColors.Ch2Cyan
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
                            text = "T:%.2fV".format(deviceState.trig.level),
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

        // Measurement Bar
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
        Text(
            text = if (enabled) "$label %.2fV ${if (ac) "AC" else "DC"}".format(vdiv) else "$label OFF",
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
            color = ZoyiColors.AccentBlue.copy(alpha = 0.18f),
            topLeft = Offset(boxStart, 0f),
            size = Size(boxWidth, h)
        )
        drawRect(
            color = ZoyiColors.AccentBlue.copy(alpha = 0.75f),
            topLeft = Offset(boxStart, 0f),
            size = Size(boxWidth, h),
            style = Stroke(width = 1.5f)
        )
    }
}

@Composable
private fun MeasurementBar(
    frame: WaveFrame,
    modifier: Modifier = Modifier
) {
    val ch1Min = frame.ch1.v.minOrNull() ?: 0f
    val ch1Max = frame.ch1.v.maxOrNull() ?: 0f
    val ch1Vpp = ch1Max - ch1Min

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ZoyiColors.SurfaceDark)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(8.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        MeasChip("CH1 Vpp", "%.2f V".format(ch1Vpp), ZoyiColors.Ch1Yellow)
        MeasChip("CH1 Max", "%.2f V".format(ch1Max), ZoyiColors.Ch1Yellow)
        MeasChip("CH1 Min", "%.2f V".format(ch1Min), ZoyiColors.Ch1Yellow)
        MeasChip("Pts", "${frame.ch1.count}", ZoyiColors.TextPrimary)
        MeasChip("Seq", "${frame.seq}", ZoyiColors.TextMuted)
    }
}

@Composable
private fun MeasChip(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = "$label ", color = ZoyiColors.TextMuted, fontSize = 11.sp)
        Text(
            text = value,
            color = color,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ControlDock(
    deviceState: DeviceState,
    frame: WaveFrame,
    useLanczos: Boolean,
    onToggleLanczos: (Boolean) -> Unit,
    steppedZoom: Boolean,
    onToggleSteppedZoom: (Boolean) -> Unit,
    onChannelToggle: (Int, Boolean) -> Unit,
    onChannelCouplingToggle: (Int) -> Unit,
    onScaleStep: (Int, Int) -> Unit,
    onTimeScaleStep: (Int) -> Unit,
    onSweepChange: (TriggerSweep) -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("CH1", "CH2", "TIME", "TRIG")

    Column(
        modifier = modifier
            .background(ZoyiColors.SurfaceDark)
            .border(1.dp, ZoyiColors.BorderSubtle)
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEachIndexed { idx, title ->
                val selected = tab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) ZoyiColors.SurfaceElevated else Color.Transparent)
                        .border(
                            1.dp,
                            if (selected) ZoyiColors.AccentBlue else ZoyiColors.BorderSubtle,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { tab = idx }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (selected) ZoyiColors.TextPrimary else ZoyiColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tab) {
                0, 1 -> {
                    val chIdx = tab
                    val enabled = if (chIdx == 0) frame.ch1.valid else frame.ch2.valid
                    val ac = if (chIdx == 0) deviceState.ch1.ac else deviceState.ch2.ac
                    val vdiv = if (chIdx == 0) frame.ch1.vdiv else frame.ch2.vdiv
                    val chColor = if (chIdx == 0) ZoyiColors.Ch1Yellow else ZoyiColors.Ch2Cyan

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Kanał ${chIdx + 1}", color = chColor, fontWeight = FontWeight.Bold)
                        Switch(
                            checked = enabled,
                            onCheckedChange = { onChannelToggle(chIdx, it) }
                        )
                    }

                    Text("Czułość: %.2f V/div".format(vdiv.takeIf { it > 0 } ?: 1.0), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onScaleStep(chIdx, -1) },
                            modifier = Modifier.weight(1f)
                        ) { Text("−") }
                        OutlinedButton(
                            onClick = { onScaleStep(chIdx, +1) },
                            modifier = Modifier.weight(1f)
                        ) { Text("+") }
                    }

                    Button(
                        onClick = { onChannelCouplingToggle(chIdx) },
                        colors = ButtonDefaults.buttonColors(containerColor = ZoyiColors.SurfaceElevated),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Sprzężenie: ${if (ac) "AC" else "DC"}")
                    }
                }

                2 -> {
                    Text("Podstawa czasu", color = ZoyiColors.AccentBlue, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (frame.scal > 0) "%.3e s/div".format(frame.scal) else "1.00 ms/div",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onTimeScaleStep(-1) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Szybciej (−)") }
                        OutlinedButton(
                            onClick = { onTimeScaleStep(+1) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Wolniej (+)") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Interpolacja sin(x)/x", fontSize = 12.sp)
                        Switch(
                            checked = useLanczos,
                            onCheckedChange = onToggleLanczos
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Zoom skokowy (1-2-5)", fontSize = 12.sp)
                        Switch(
                            checked = steppedZoom,
                            onCheckedChange = onToggleSteppedZoom
                        )
                    }
                }

                3 -> {
                    Text("Wyzwalanie (Trigger)", color = ZoyiColors.TriggerCoral, fontWeight = FontWeight.Bold)
                    Text("Poziom: %.2f V".format(deviceState.trig.level), fontFamily = FontFamily.Monospace)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TriggerSweep.entries.forEach { sweep ->
                            val selected = deviceState.trig.sweep == sweep
                            OutlinedButton(
                                onClick = { onSweepChange(sweep) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = sweep.scpiName,
                                    color = if (selected) ZoyiColors.TriggerCoral else ZoyiColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
