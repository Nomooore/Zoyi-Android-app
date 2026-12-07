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
import com.zoyi.openosc.model.DeviceState
import com.zoyi.openosc.model.TriggerSweep
import com.zoyi.openosc.model.WaveFrame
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
    onTriggerLevelChange: (Double) -> Unit,
    onChannelToggle: (Int, Boolean) -> Unit,
    onChannelCouplingToggle: (Int) -> Unit,
    onChannelProbeChange: (Int, Double) -> Unit,
    onChannelOffsetStep: (Int, Int) -> Unit,
    onChannelOffsetReset: (Int) -> Unit,
    onScaleStep: (Int, Int) -> Unit,      // (ch 0/1, dir -1/+1)
    onTimeScaleStep: (Int) -> Unit,        // (dir -1/+1)
    onToggleRollMode: () -> Unit,
    onSweepChange: (TriggerSweep) -> Unit,
    onTriggerSourceChange: (Int) -> Unit,
    onToggleTriggerSlope: () -> Unit,
    onToggleTriggerNrej: () -> Unit,
    onForceTrigger: () -> Unit,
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
                        modifier = Modifier
                            .width(224.dp)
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(205.dp)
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
            .clip(RoundedCornerShape(8.dp))
            .background(ZoyiColors.SurfaceDark)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(8.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Channel toggle chip
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(chColor.copy(alpha = 0.18f))
                .border(1.dp, chColor.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                .clickable { measCh = if (measCh == 0) 1 else 0 }
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = "CH${measCh + 1}",
                color = chColor,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        if (m != null) {
            MeasChip("Freq", m.freqHz?.let { formatSi(it, "Hz") } ?: "--", chColor)
            MeasChip("T", m.periodS?.let { formatSi(it, "s") } ?: "--", chColor)
            MeasChip("Vpp", "%.2fV".format(m.vpp), chColor)
            MeasChip("RMS", "%.2fV".format(m.vRms), chColor)
            MeasChip("Avg", "%.2fV".format(m.vAvg), chColor)
            MeasChip("Max", "%.2fV".format(m.vMax), chColor)
            MeasChip("Min", "%.2fV".format(m.vMin), chColor)
            MeasChip("Duty", m.dutyPct?.let { "%.0f%%".format(it) } ?: "--", chColor)
        } else {
            MeasChip("Brak sygnału", "--", ZoyiColors.TextMuted)
        }
        MeasChip("Pts", "${activeCh.count}", ZoyiColors.TextPrimary)
        MeasChip("Seq", "${frame.seq}", ZoyiColors.TextMuted)
    }
}

@Composable
private fun MeasChip(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = "$label ", color = ZoyiColors.TextMuted, fontSize = 10.sp)
        Text(
            text = value,
            color = color,
            fontSize = 11.sp,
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
                        .padding(vertical = 5.dp),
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

        Spacer(modifier = Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (tab) {
                0, 1 -> {
                    val chIdx = tab
                    val chFrame = if (chIdx == 0) frame.ch1 else frame.ch2
                    val chState = if (chIdx == 0) deviceState.ch1 else deviceState.ch2
                    val chColor = if (chIdx == 0) ZoyiColors.Ch1Yellow else ZoyiColors.Ch2Cyan

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Kanał ${chIdx + 1}", color = chColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Switch(
                            checked = chFrame.valid,
                            onCheckedChange = { onChannelToggle(chIdx, it) }
                        )
                    }

                    Text("V/div: %.2f V".format(chFrame.vdiv.takeIf { it > 0 } ?: 1.0), fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { onScaleStep(chIdx, -1) },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) { Text("−") }
                        OutlinedButton(
                            onClick = { onScaleStep(chIdx, +1) },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) { Text("+") }
                    }

                    Text("Offset: %.2f V".format(chFrame.offs), fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { onChannelOffsetStep(chIdx, -1) },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) { Text("↓") }
                        OutlinedButton(
                            onClick = { onChannelOffsetReset(chIdx) },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) { Text("0", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = { onChannelOffsetStep(chIdx, +1) },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) { Text("↑") }
                    }

                    Button(
                        onClick = { onChannelCouplingToggle(chIdx) },
                        colors = ButtonDefaults.buttonColors(containerColor = ZoyiColors.SurfaceElevated),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth().height(34.dp)
                    ) {
                        Text("Sprzężenie: ${if (chState.ac) "AC" else "DC"}", fontSize = 12.sp)
                    }

                    Text("Sonda (Probe)", fontSize = 11.sp, color = ZoyiColors.TextMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1.0, 10.0, 100.0).forEach { p ->
                            val selected = chState.prob == p
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (selected) chColor.copy(alpha = 0.22f) else ZoyiColors.AmoledBg)
                                    .border(
                                        1.dp,
                                        if (selected) chColor else ZoyiColors.BorderSubtle,
                                        RoundedCornerShape(7.dp)
                                    )
                                    .clickable { onChannelProbeChange(chIdx, p) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${p.toInt()}x",
                                    color = if (selected) chColor else ZoyiColors.TextMuted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                2 -> {
                    Text("Podstawa czasu", color = ZoyiColors.AccentBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(
                        text = if (frame.scal > 0) "%.3e s/div".format(frame.scal) else "1.00 ms/div",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { onTimeScaleStep(-1) },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) { Text("Szybciej (−)", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = { onTimeScaleStep(+1) },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) { Text("Wolniej (+)", fontSize = 11.sp) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tryb Roll", fontSize = 12.sp)
                        Switch(
                            checked = deviceState.tele.roll,
                            onCheckedChange = { onToggleRollMode() }
                        )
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
                    Text("Wyzwalanie (Trigger)", color = ZoyiColors.TriggerCoral, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("Poziom: %.2f V".format(deviceState.trig.level), fontFamily = FontFamily.Monospace, fontSize = 12.sp)

                    // Source + Slope row
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1).forEach { ch ->
                            val selected = deviceState.trig.source == ch + 1
                            OutlinedButton(
                                onClick = { onTriggerSourceChange(ch) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) {
                                Text(
                                    text = "CH${ch + 1}",
                                    color = if (selected) ZoyiColors.TriggerCoral else ZoyiColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onToggleTriggerSlope,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(1.2f).height(34.dp)
                        ) {
                            Text(
                                text = if (deviceState.trig.rising) "↑ Rising" else "↓ Falling",
                                color = ZoyiColors.TriggerCoral,
                                fontSize = 11.sp
                            )
                        }
                    }

                    // Sweep row
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TriggerSweep.entries.forEach { sweep ->
                            val selected = deviceState.trig.sweep == sweep
                            OutlinedButton(
                                onClick = { onSweepChange(sweep) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) {
                                Text(
                                    text = sweep.scpiName,
                                    color = if (selected) ZoyiColors.TriggerCoral else ZoyiColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Noise Reject (NREJ)", fontSize = 12.sp)
                        Switch(
                            checked = deviceState.trig.nrej,
                            onCheckedChange = { onToggleTriggerNrej() }
                        )
                    }

                    Button(
                        onClick = onForceTrigger,
                        colors = ButtonDefaults.buttonColors(containerColor = ZoyiColors.SurfaceElevated),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth().height(34.dp)
                    ) {
                        Text("Force Trigger", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
