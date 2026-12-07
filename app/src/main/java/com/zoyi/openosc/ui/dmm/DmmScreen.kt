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

private enum class DmmCategory(
    val symbol: String,
    val title: String,
    val subtitle: String
) {
    VOLT("V", "Volt", "Napięcie V / mV"),
    AMP("A", "Amper", "Prąd A / mA"),
    OHM("Ω", "Ohm", "Rezystancja"),
    CONT("🔊", "Ciągłość", "Brzęczyk"),
    DIODE("▶|", "Dioda", "Złącze P-N"),
    CAP("┤├", "Pojemność", "Kondensatory"),
    TEMP("°C", "Temp", "Termopara"),
    FREQ("Hz", "Częst.", "Częstotliwość");

    @Composable
    fun accentColor(): Color = when (this) {
        VOLT -> ZoyiColors.Ch1Yellow
        AMP, TEMP -> ZoyiColors.TriggerCoral
        OHM, CONT -> ZoyiColors.RunGreen
        DIODE, FREQ -> ZoyiColors.Ch2Cyan
        CAP -> ZoyiColors.AccentBlue
    }
}

/**
 * Digital Multimeter screen (SYST:MODE DMM).
 * Selecting Volt or Amper reveals a clean [DC | AC] + [V/mV or A/mA] sub-bar right at the top.
 */
@Composable
fun DmmScreen(
    primaryValue: String = "----",
    unit: String = "",
    secondaryText: String = "Rozłączono",
    trendSamples: List<Float> = emptyList(),
    isLogging: Boolean = false,
    logCount: Int = 0,
    onSelectFunction: (String) -> Unit = {},
    onToggleHold: (Boolean) -> Unit = {},
    onToggleRel: (Boolean) -> Unit = {},
    onToggleAuto: (Boolean) -> Unit = {},
    onToggleLogging: () -> Unit = {},
    onExportClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var category by remember { mutableStateOf(DmmCategory.VOLT) }
    var isAc by remember { mutableStateOf(false) }
    var isMilli by remember { mutableStateOf(false) }
    var hold by remember { mutableStateOf(false) }
    var rel by remember { mutableStateOf(false) }
    var autoRange by remember { mutableStateOf(true) }

    fun emitSelection(cat: DmmCategory, ac: Boolean, milli: Boolean) {
        val fn = when (cat) {
            DmmCategory.VOLT -> "${if (ac) "AC" else "DC"} ${if (milli) "mV" else "V"}"
            DmmCategory.AMP -> "${if (ac) "AC" else "DC"} ${if (milli) "mA" else "A"}"
            DmmCategory.OHM -> "Ω"
            DmmCategory.CONT -> "Cont"
            DmmCategory.DIODE -> "Diode"
            DmmCategory.CAP -> "Cap"
            DmmCategory.TEMP -> "Temp"
            DmmCategory.FREQ -> "Hz"
        }
        onSelectFunction(fn)
    }

    val activeAccent = if ((category == DmmCategory.VOLT || category == DmmCategory.AMP) && isAc) {
        ZoyiColors.Ch2Cyan
    } else {
        category.accentColor()
    }

    val activeHeaderLabel = when (category) {
        DmmCategory.VOLT -> "${if (isAc) "AC" else "DC"} ${if (isMilli) "MILIWOLTY (mV)" else "NAPIĘCIE (V)"}"
        DmmCategory.AMP -> "${if (isAc) "AC" else "DC"} ${if (isMilli) "MILIAMPERY (mA)" else "PRĄD (A)"}"
        else -> category.subtitle.uppercase()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ZoyiColors.AmoledBg)
    ) {
        val columns = if (maxWidth > 600.dp) 4 else 2

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Big AMOLED Digital Readout Card + Integrated DC/AC & V/mV or A/mA sub-selector
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                activeAccent.copy(alpha = 0.09f),
                                ZoyiColors.SurfaceDark
                            )
                        )
                    )
                    .border(1.dp, activeAccent.copy(alpha = 0.38f), RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeHeaderLabel,
                        color = activeAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (autoRange) FlagBadge("AUTO", ZoyiColors.RunGreen)
                        if (hold) FlagBadge("HOLD", ZoyiColors.Ch1Yellow)
                        if (rel) FlagBadge("REL", ZoyiColors.TriggerCoral)
                    }
                }

                // Sub-options right at the top when Volt or Amper is active!
                if (category == DmmCategory.VOLT || category == DmmCategory.AMP) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // DC / AC segmented pill
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(ZoyiColors.AmoledBg)
                                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(9.dp))
                                .padding(2.dp)
                        ) {
                            SubModeChip(
                                text = "DC ⎓",
                                selected = !isAc,
                                accent = ZoyiColors.Ch1Yellow,
                                modifier = Modifier.weight(1f)
                            ) {
                                isAc = false
                                emitSelection(category, ac = false, milli = isMilli)
                            }
                            SubModeChip(
                                text = "AC ~",
                                selected = isAc,
                                accent = ZoyiColors.Ch2Cyan,
                                modifier = Modifier.weight(1f)
                            ) {
                                isAc = true
                                emitSelection(category, ac = true, milli = isMilli)
                            }
                        }

                        // V / mV or A / mA segmented pill
                        val baseUnit = if (category == DmmCategory.VOLT) "V" else "A"
                        val milliUnit = if (category == DmmCategory.VOLT) "mV" else "mA"
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(ZoyiColors.AmoledBg)
                                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(9.dp))
                                .padding(2.dp)
                        ) {
                            SubModeChip(
                                text = baseUnit,
                                selected = !isMilli,
                                accent = activeAccent,
                                modifier = Modifier.weight(1f)
                            ) {
                                isMilli = false
                                emitSelection(category, ac = isAc, milli = false)
                            }
                            SubModeChip(
                                text = milliUnit,
                                selected = isMilli,
                                accent = activeAccent,
                                modifier = Modifier.weight(1f)
                            ) {
                                isMilli = true
                                emitSelection(category, ac = isAc, milli = true)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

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
                        color = activeAccent,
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
                accentColor = activeAccent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(185.dp)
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

            // Data Logger REC + Export row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DmmTogglePill(
                    label = if (isLogging) "REC ● ($logCount)" else "REC ●",
                    active = isLogging,
                    color = ZoyiColors.StopRed,
                    modifier = Modifier.weight(1.4f),
                    onClick = onToggleLogging
                )
                DmmTogglePill(
                    label = "Zapisz / Eksport",
                    active = logCount > 0 || trendSamples.isNotEmpty(),
                    color = ZoyiColors.AccentBlue,
                    modifier = Modifier.weight(1f),
                    onClick = onExportClick
                )
            }

            // Symmetrical 8-category Instrument Grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DmmCategory.entries.chunked(columns).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { cat ->
                            val selected = cat == category
                            DmmCategoryTile(
                                category = cat,
                                selected = selected,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    category = cat
                                    emitSelection(cat, ac = isAc, milli = isMilli)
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
private fun SubModeChip(
    text: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) accent else ZoyiColors.TextMuted,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun DmmCategoryTile(
    category: DmmCategory,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (selected) {
        Brush.verticalGradient(
            listOf(category.accentColor().copy(alpha = 0.22f), category.accentColor().copy(alpha = 0.06f))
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
                color = if (selected) category.accentColor() else ZoyiColors.BorderSubtle,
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
                .background(if (selected) category.accentColor().copy(alpha = 0.2f) else ZoyiColors.AmoledBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = category.symbol,
                color = if (selected) category.accentColor() else ZoyiColors.TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
        Column {
            Text(
                text = category.title,
                color = if (selected) ZoyiColors.TextPrimary else ZoyiColors.TextPrimary.copy(alpha = 0.85f),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1
            )
            Text(
                text = category.subtitle,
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
        val borderSubtle = ZoyiColors.BorderSubtle
        val textPrimary = ZoyiColors.TextPrimary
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
                    color = borderSubtle,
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
                    color = textPrimary,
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
                    .height(147.dp),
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
