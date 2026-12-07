package com.zoyi.openosc.ui.scope

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
                        onChannelToggle = onChannelToggle,
                        onChannelCouplingToggle = onChannelCouplingToggle,
                        onScaleStep = onScaleStep,
                        onTimeScaleStep = onTimeScaleStep,
                        onSweepChange = onSweepChange,
                        modifier = Modifier
                            .width(236.dp)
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
                        onChannelToggle = onChannelToggle,
                        onChannelCouplingToggle = onChannelCouplingToggle,
                        onScaleStep = onScaleStep,
                        onTimeScaleStep = onTimeScaleStep,
                        onSweepChange = onSweepChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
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
    onToggleDock: () -> Unit,
    onTriggerLevelChange: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(6.dp)) {
        // Plot area with overlay badges + vertical drag for trigger level
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp))
                .pointerInput(deviceState.trig.level, frame.ch1.vdiv) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val vdiv = frame.ch1.vdiv.takeIf { it > 0.0 } ?: 1.0
                        val deltaVolts = -(dragAmount.y / size.height) * 8.0 * vdiv
                        onTriggerLevelChange(deviceState.trig.level + deltaVolts)
                    }
                }
        ) {
            WaveCanvas(
                frame = frame,
                useLanczos = true,
                triggerLevelVolts = deviceState.trig.level,
                modifier = Modifier.fillMaxSize()
            )

            // Top-left channel badges
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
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

            // Top-right Dock toggle + Trigger badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ZoyiColors.AmoledBg.copy(alpha = 0.78f))
                        .border(1.dp, ZoyiColors.TriggerCoral.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "T: %.2f V".format(deviceState.trig.level),
                        color = ZoyiColors.TriggerCoral,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ZoyiColors.SurfaceElevated.copy(alpha = 0.85f))
                        .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleDock)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (dockVisible) "Ukryj panel" else "Panel",
                        color = ZoyiColors.TextPrimary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Overview Strip (full capture buffer preview)
        OverviewStrip(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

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
            .background(ZoyiColors.AmoledBg.copy(alpha = 0.78f))
            .border(1.dp, (if (enabled) color else ZoyiColors.TextMuted).copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = if (enabled) "$label %.2fV/div ${if (ac) "AC" else "DC"}".format(vdiv) else "$label OFF",
            color = if (enabled) color else ZoyiColors.TextMuted,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun OverviewStrip(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(ZoyiColors.SurfaceDark)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(6.dp))
    ) {
        val w = size.width
        val h = size.height
        // Placeholder viewport highlight box in the center 35%
        val boxStart = w * 0.32f
        val boxWidth = w * 0.36f
        drawRect(
            color = ZoyiColors.AccentBlue.copy(alpha = 0.16f),
            topLeft = Offset(boxStart, 0f),
            size = Size(boxWidth, h)
        )
        drawRect(
            color = ZoyiColors.AccentBlue.copy(alpha = 0.7f),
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
        // Compact tab strip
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
