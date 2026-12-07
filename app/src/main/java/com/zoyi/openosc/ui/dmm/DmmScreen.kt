package com.zoyi.openosc.ui.dmm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private data class DmmFnItem(
    val id: String,
    val symbol: String,
    val label: String,
    val accent: Color
)

private val DmmFunctions = listOf(
    DmmFnItem("DC V", "V⎓", "Napięcie DC", ZoyiColors.Ch1Yellow),
    DmmFnItem("AC V", "V~", "Napięcie AC", ZoyiColors.Ch2Cyan),
    DmmFnItem("DC mV", "mV⎓", "Miliwolty DC", ZoyiColors.Ch1Yellow),
    DmmFnItem("AC mV", "mV~", "Miliwolty AC", ZoyiColors.Ch2Cyan),
    DmmFnItem("Ω", "Ω", "Rezystancja", ZoyiColors.RunGreen),
    DmmFnItem("Cont", "🔊", "Ciągłość", ZoyiColors.RunGreen),
    DmmFnItem("Diode", "▶|", "Dioda", ZoyiColors.TriggerCoral),
    DmmFnItem("Cap", "┤├", "Pojemność", ZoyiColors.AccentBlue),
    DmmFnItem("Hz", "Hz", "Częstotliwość", ZoyiColors.Ch2Cyan),
    DmmFnItem("Temp", "°C", "Temperatura", ZoyiColors.TriggerCoral)
)

/**
 * Digital Multimeter screen (SYST:MODE DMM).
 * Features a large AMOLED readout, interactive zoomable/scrollable trend chart,
 * LED-indicator action pills, and a symmetrical instrument function grid.
 */
@Composable
fun DmmScreen(
    primaryValue: String = "----",
    unit: String = "",
    secondaryText: String = "Rozłączono",
    trendSamples: List<Float> = emptyList(),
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

    val activeItem = DmmFunctions.firstOrNull { it.id == selectedFn } ?: DmmFunctions.first()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ZoyiColors.AmoledBg)
    ) {
        val isWide = maxWidth > 600.dp
        val columns = if (isWide) 5 else 2

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Big AMOLED Digital Readout Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                activeItem.accent.copy(alpha = 0.08f),
                                ZoyiColors.SurfaceDark
                            )
                        )
                    )
                    .border(1.dp, activeItem.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = activeItem.symbol,
                            color = activeItem.accent,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = activeItem.label.uppercase(),
                            color = ZoyiColors.TextMuted,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (autoRange) FlagBadge("AUTO", ZoyiColors.RunGreen)
                        if (hold) FlagBadge("HOLD", ZoyiColors.Ch1Yellow)
                        if (rel) FlagBadge("REL", ZoyiColors.TriggerCoral)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = primaryValue,
                        color = ZoyiColors.TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 50.sp
                    )
                    Text(
                        text = unit,
                        color = activeItem.accent,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 22.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = secondaryText,
                    color = ZoyiColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }

            // Large Interactive Trend Chart (pinch-to-zoom + scroll back in history)
            DmmTrendChart(
                samples = trendSamples,
                accentColor = activeItem.accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
            )

            // Action toggles with glowing status LED
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DmmTogglePill("AUTO", autoRange, ZoyiColors.RunGreen, Modifier.weight(1f)) {
                    autoRange = !autoRange
                    onToggleAuto(autoRange)
                }
                DmmTogglePill("HOLD", hold, ZoyiColors.Ch1Yellow, Modifier.weight(1f)) {
                    hold = !hold
                    onToggleHold(hold)
                }
                DmmTogglePill("REL Δ", rel, ZoyiColors.TriggerCoral, Modifier.weight(1f)) {
                    rel = !rel
                    onToggleRel(rel)
                }
            }

            // Symmetrical Instrument Function Tiles
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DmmFunctions.chunked(columns).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { item ->
                            val selected = item.id == selectedFn
                            DmmFunctionTile(
                                item = item,
                                selected = selected,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    selectedFn = item.id
                                    onSelectFunction(item.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DmmFunctionTile(
    item: DmmFnItem,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (selected) {
        Brush.verticalGradient(
            listOf(item.accent.copy(alpha = 0.22f), item.accent.copy(alpha = 0.06f))
        )
    } else {
        Brush.verticalGradient(
            listOf(ZoyiColors.SurfaceElevated, ZoyiColors.SurfaceDark)
        )
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) item.accent else ZoyiColors.BorderSubtle,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) item.accent.copy(alpha = 0.2f) else ZoyiColors.AmoledBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = item.symbol,
                color = if (selected) item.accent else ZoyiColors.TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
        Column {
            Text(
                text = item.id,
                color = if (selected) ZoyiColors.TextPrimary else ZoyiColors.TextPrimary.copy(alpha = 0.85f),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1
            )
            Text(
                text = item.label,
                color = ZoyiColors.TextMuted,
                fontSize = 10.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FlagBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text = text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DmmTogglePill(
    label: String,
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) color.copy(alpha = 0.18f) else ZoyiColors.SurfaceDark)
            .border(1.dp, if (active) color else ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (active) color else ZoyiColors.TextMuted.copy(alpha = 0.4f))
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = if (active) color else ZoyiColors.TextMuted,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun DmmTrendChart(
    samples: List<Float>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    var hZoom by remember { mutableFloatStateOf(1f) }
    var hPan by remember { mutableFloatStateOf(1f) }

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
                            accentColor.copy(alpha = 0.25f),
                            Color.Transparent
                        )
                    )
                )
                drawPath(path = linePath, color = accentColor, style = Stroke(width = 3.5f))

                drawCircle(
                    color = ZoyiColors.TextPrimary,
                    radius = 5f,
                    center = Offset(lastX, lastY)
                )
            }
        }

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

        if (n >= 2) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp, top = 26.dp, bottom = 12.dp)
                    .height(152.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("%.3f".format(vMax), color = ZoyiColors.TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text("%.3f".format(vMid), color = ZoyiColors.TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text("%.3f".format(vMin), color = ZoyiColors.TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
