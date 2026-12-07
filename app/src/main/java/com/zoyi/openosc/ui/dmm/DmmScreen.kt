package com.zoyi.openosc.ui.dmm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoyi.openosc.ui.theme.ZoyiColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sin

/**
 * Digital Multimeter screen (SYST:MODE DMM).
 * Features a large AMOLED readout, interactive zoomable/scrollable trend chart,
 * AUTO/HOLD/REL toggles, and measurement function selector.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DmmScreen(
    primaryValue: String = "12.487",
    unit: String = "V DC",
    secondaryText: String = "MIN 12.392 V   MAX 12.518 V   AVG 12.465 V",
    trendSamples: List<Float> = remember {
        List(60) { i -> 12.45f + 0.05f * sin(2.0 * PI * i / 18.0).toFloat() + ((i % 5) - 2) * 0.004f }
    },
    onSelectFunction: (String) -> Unit = {},
    onToggleHold: (Boolean) -> Unit = {},
    onToggleRel: (Boolean) -> Unit = {},
    onToggleAuto: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedFn by remember { mutableStateOf("DC V") }
    var hold by remember { mutableStateOf(false) }
    var rel by remember { mutableStateOf(false) }
    var autoRange by remember { mutableStateOf(true) }

    val functions = listOf("DC V", "AC V", "DC mV", "AC mV", "Ω", "Cont", "Diode", "Cap", "Hz", "Temp")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ZoyiColors.AmoledBg)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Big AMOLED Digital Readout Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = selectedFn,
                    color = ZoyiColors.Ch2Cyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (autoRange) FlagBadge("AUTO", ZoyiColors.RunGreen)
                    if (hold) FlagBadge("HOLD", ZoyiColors.Ch1Yellow)
                    if (rel) FlagBadge("REL", ZoyiColors.TriggerCoral)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = primaryValue,
                    color = ZoyiColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 52.sp
                )
                Text(
                    text = unit,
                    color = ZoyiColors.Ch1Yellow,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 22.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = secondaryText,
                color = ZoyiColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }

        // Large Interactive Trend Chart (pinch-to-zoom + scroll back in history)
        DmmTrendChart(
            samples = trendSamples,
            unit = unit,
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
        )

        // Action toggles (AUTO / HOLD / REL)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DmmToggleChip("AUTO", autoRange, ZoyiColors.RunGreen, Modifier.weight(1f)) {
                autoRange = !autoRange
                onToggleAuto(autoRange)
            }
            DmmToggleChip("HOLD", hold, ZoyiColors.Ch1Yellow, Modifier.weight(1f)) {
                hold = !hold
                onToggleHold(hold)
            }
            DmmToggleChip("REL", rel, ZoyiColors.TriggerCoral, Modifier.weight(1f)) {
                rel = !rel
                onToggleRel(rel)
            }
        }

        // Function selector grid
        Text("Funkcja pomiaru", color = ZoyiColors.TextMuted, fontSize = 12.sp)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            functions.forEach { fn ->
                val active = fn == selectedFn
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) ZoyiColors.AccentBlue.copy(alpha = 0.22f) else ZoyiColors.SurfaceElevated)
                        .border(
                            1.dp,
                            if (active) ZoyiColors.AccentBlue else ZoyiColors.BorderSubtle,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            selectedFn = fn
                            onSelectFunction(fn)
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = fn,
                        color = if (active) ZoyiColors.AccentBlue else ZoyiColors.TextPrimary,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun FlagBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.2f))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text = text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DmmToggleChip(
    label: String,
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) color.copy(alpha = 0.22f) else ZoyiColors.SurfaceDark)
            .border(1.dp, if (active) color else ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) color else ZoyiColors.TextMuted,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}

@Composable
private fun DmmTrendChart(
    samples: List<Float>,
    unit: String,
    modifier: Modifier = Modifier
) {
    var hZoom by remember { mutableFloatStateOf(1f) }
    var hPan by remember { mutableFloatStateOf(1f) } // 1f = pinned to newest (live) sample

    val curZoom by rememberUpdatedState(hZoom)
    val curPan by rememberUpdatedState(hPan)

    val n = samples.size
    val visibleSpan = if (n > 1) ((n - 1) / hZoom).coerceAtLeast(2f) else 1f
    val maxStart = ((n - 1) - visibleSpan).coerceAtLeast(0f)
    val startIdx = hPan.coerceIn(0f, 1f) * maxStart
    val endIdx = (startIdx + visibleSpan).coerceAtMost((n - 1).coerceAtLeast(0).toFloat())

    val i0 = floor(startIdx).toInt().coerceIn(0, (n - 1).coerceAtLeast(0))
    val i1 = ceil(endIdx).toInt().coerceIn(i0, (n - 1).coerceAtLeast(0))
    val visibleSlice = if (n > 0) samples.subList(i0, i1 + 1) else emptyList()
    val vMin = visibleSlice.minOrNull() ?: 0f
    val vMax = visibleSlice.maxOrNull() ?: 1f
    val vMid = (vMin + vMax) / 2f

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ZoyiColors.SurfaceDark)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        hZoom = 1f
                        hPan = 1f
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    var nextZoom = curZoom
                    var nextPan = curPan

                    if (abs(zoom - 1f) > 0.005f) {
                        nextZoom = (nextZoom * zoom).coerceIn(1f, 10f)
                    }
                    if (abs(pan.x) > 0.25f && nextZoom > 1.01f) {
                        val deltaPan = -(pan.x / size.width) / nextZoom
                        nextPan = (nextPan + deltaPan).coerceIn(0f, 1f)
                    }
                    hZoom = nextZoom
                    hPan = nextPan
                }
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 58.dp, top = 28.dp, bottom = 14.dp)
        ) {
            if (n < 2) return@Canvas
            val w = size.width
            val h = size.height
            val span = (vMax - vMin).takeIf { it > 1e-6f } ?: 1f

            // Reference horizontal grid lines (top, mid, bottom)
            listOf(0f, h / 2f, h).forEach { gy ->
                drawLine(
                    color = ZoyiColors.BorderSubtle,
                    start = Offset(0f, gy),
                    end = Offset(w, gy),
                    strokeWidth = 1f
                )
            }

            clipRect(0f, 0f, w, h) {
                val linePath = Path()
                val fillPath = Path()
                var lastX = 0f
                var lastY = h / 2f

                for (i in i0..i1) {
                    val x = ((i - startIdx) / visibleSpan) * w
                    val y = h - ((samples[i] - vMin) / span) * h
                    if (i == i0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    lastX = x
                    lastY = y
                }
                fillPath.lineTo(lastX, h)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ZoyiColors.Ch2Cyan.copy(alpha = 0.25f),
                            Color.Transparent
                        )
                    )
                )
                drawPath(path = linePath, color = ZoyiColors.Ch2Cyan, style = Stroke(width = 3.5f))

                // Highlight newest visible point
                drawCircle(
                    color = ZoyiColors.Ch1Yellow,
                    radius = 5.5f,
                    center = Offset(lastX, lastY)
                )
            }
        }

        // Top header: Title + Zoom/Reset chip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TREND (${n} pkt)",
                color = ZoyiColors.TextMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            val zoomedOrPanned = hZoom > 1.05f || hPan < 0.98f
            Text(
                text = if (zoomedOrPanned) "%.1fx • Reset (Live)".format(hZoom) else "Pinch = Zoom • 2x tap = Live",
                color = if (zoomedOrPanned) ZoyiColors.AccentBlue else ZoyiColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.clickable {
                    hZoom = 1f
                    hPan = 1f
                }
            )
        }

        // Right Y-axis min / mid / max labels
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp, top = 26.dp, bottom = 12.dp)
                .height(172.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            Text("%.3f".format(vMax), color = ZoyiColors.TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Text("%.3f".format(vMid), color = ZoyiColors.TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Text("%.3f".format(vMin), color = ZoyiColors.TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
    }
}
