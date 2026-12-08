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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoyi.openosc.ui.theme.ZoyiColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private enum class DmmCategory(
    val symbol: String,
    val shortTitle: String,
    val fullTitle: String
) {
    VOLT("V", "Volt", "NAPIĘCIE"),
    AMP("A", "Amper", "PRĄD"),
    OHM("Ω", "Ohm", "REZYSTANCJA"),
    CONT("🔊", "Ciągł.", "CIĄGŁOŚĆ"),
    DIODE("▶|", "Dioda", "DIODA"),
    CAP("┤├", "Pojem.", "POJEMNOŚĆ"),
    TEMP("°C", "Temp", "TEMPERATURA"),
    FREQ("Hz", "Częst.", "CZĘSTOTLIWOŚĆ");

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
 * Bench-grade Digital Multimeter screen (SYST:MODE DMM).
 * - Landscape: Zero-scroll split bench view (Display + Trend on left, compact 2x4 selector + dock on right).
 * - Portrait: Zero-scroll vertical bench view (Display -> Trend -> Action bar -> compact 4x2 selector).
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

    val modeTitle = when (category) {
        DmmCategory.VOLT -> "${if (isAc) "AC" else "DC"} ${if (isMilli) "mV" else "V"}"
        DmmCategory.AMP -> "${if (isAc) "AC" else "DC"} ${if (isMilli) "mA" else "A"}"
        else -> category.fullTitle
    }

    val numericReading = primaryValue.replace(',', '.').toFloatOrNull()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ZoyiColors.AmoledBg)
            .padding(8.dp)
    ) {
        val isLandscape = maxWidth > maxHeight

        if (isLandscape) {
            // ---- LANDSCAPE: Zero-scroll split bench view ----
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Left side: Primary Readout + Live Trend
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DmmReadoutCard(
                        modeTitle = modeTitle,
                        category = category,
                        isAc = isAc,
                        isMilli = isMilli,
                        primaryValue = primaryValue,
                        unit = unit,
                        secondaryText = secondaryText,
                        numericReading = numericReading,
                        trendSamples = trendSamples,
                        accent = activeAccent,
                        autoRange = autoRange,
                        hold = hold,
                        rel = rel,
                        isLogging = isLogging,
                        compact = true,
                        onAcChange = { ac ->
                            isAc = ac
                            emitSelection(category, ac = ac, milli = isMilli)
                        },
                        onMilliChange = { milli ->
                            isMilli = milli
                            emitSelection(category, ac = isAc, milli = milli)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.18f)
                    )

                    DmmTrendCard(
                        samples = trendSamples,
                        accentColor = activeAccent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.82f)
                    )
                }

                // Right side: Compact Function Matrix (2x4) + Control Dock
                Column(
                    modifier = Modifier
                        .width(234.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ZoyiColors.SurfaceDark)
                        .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(16.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // 2x4 function selector filling top portion cleanly
                    DmmFunctionMatrix(
                        selected = category,
                        columns = 2,
                        compact = true,
                        onSelect = { cat ->
                            category = cat
                            emitSelection(cat, ac = isAc, milli = isMilli)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Bottom action dock (2 tidy rows)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            BenchTogglePill(
                                label = "AUTO",
                                active = autoRange,
                                accent = ZoyiColors.RunGreen,
                                modifier = Modifier.weight(1f)
                            ) {
                                autoRange = !autoRange
                                onToggleAuto(autoRange)
                            }
                            BenchTogglePill(
                                label = "HOLD",
                                active = hold,
                                accent = ZoyiColors.Ch1Yellow,
                                modifier = Modifier.weight(1f)
                            ) {
                                hold = !hold
                                onToggleHold(hold)
                            }
                            BenchTogglePill(
                                label = "REL",
                                active = rel,
                                accent = ZoyiColors.TriggerCoral,
                                modifier = Modifier.weight(1f)
                            ) {
                                rel = !rel
                                onToggleRel(rel)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            BenchTogglePill(
                                label = if (isLogging) "■ STOP ($logCount)" else "● REC",
                                active = isLogging,
                                accent = ZoyiColors.StopRed,
                                modifier = Modifier.weight(1.4f),
                                onClick = onToggleLogging
                            )
                            BenchTogglePill(
                                label = "↓ EXP",
                                active = false,
                                accent = ZoyiColors.AccentBlue,
                                modifier = Modifier.weight(1f),
                                onClick = onExportClick
                            )
                        }
                    }
                }
            }
        } else {
            // ---- PORTRAIT: Zero-scroll vertical bench view ----
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DmmReadoutCard(
                    modeTitle = modeTitle,
                    category = category,
                    isAc = isAc,
                    isMilli = isMilli,
                    primaryValue = primaryValue,
                    unit = unit,
                    secondaryText = secondaryText,
                    numericReading = numericReading,
                    trendSamples = trendSamples,
                    accent = activeAccent,
                    autoRange = autoRange,
                    hold = hold,
                    rel = rel,
                    isLogging = isLogging,
                    compact = false,
                    onAcChange = { ac ->
                        isAc = ac
                        emitSelection(category, ac = ac, milli = isMilli)
                    },
                    onMilliChange = { milli ->
                        isMilli = milli
                        emitSelection(category, ac = isAc, milli = milli)
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                DmmTrendCard(
                    samples = trendSamples,
                    accentColor = activeAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                // Single clean action bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ZoyiColors.SurfaceDark)
                        .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    BenchTogglePill("AUTO", autoRange, ZoyiColors.RunGreen, Modifier.weight(1f)) {
                        autoRange = !autoRange
                        onToggleAuto(autoRange)
                    }
                    BenchTogglePill("HOLD", hold, ZoyiColors.Ch1Yellow, Modifier.weight(1f)) {
                        hold = !hold
                        onToggleHold(hold)
                    }
                    BenchTogglePill("REL", rel, ZoyiColors.TriggerCoral, Modifier.weight(1f)) {
                        rel = !rel
                        onToggleRel(rel)
                    }
                    BenchTogglePill(
                        label = if (isLogging) "■ $logCount" else "● REC",
                        active = isLogging,
                        accent = ZoyiColors.StopRed,
                        modifier = Modifier.weight(1.1f),
                        onClick = onToggleLogging
                    )
                    BenchTogglePill("↓", false, ZoyiColors.AccentBlue, Modifier.width(38.dp), onExportClick)
                }

                // Compact 4x2 function matrix at bottom (all 8 visible, zero scroll)
                DmmFunctionMatrix(
                    selected = category,
                    columns = 4,
                    compact = false,
                    onSelect = { cat ->
                        category = cat
                        emitSelection(cat, ac = isAc, milli = isMilli)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp)
                )
            }
        }
    }
}

@Composable
private fun DmmReadoutCard(
    modeTitle: String,
    category: DmmCategory,
    isAc: Boolean,
    isMilli: Boolean,
    primaryValue: String,
    unit: String,
    secondaryText: String,
    numericReading: Float?,
    trendSamples: List<Float>,
    accent: Color,
    autoRange: Boolean,
    hold: Boolean,
    rel: Boolean,
    isLogging: Boolean,
    compact: Boolean,
    onAcChange: (Boolean) -> Unit,
    onMilliChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.08f),
                        ZoyiColors.SurfaceDark
                    )
                )
            )
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Header row: Mode + inline DC/AC & V/mV (or A/mA) capsules + status indicators
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = modeTitle,
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }

                // Inline compact sub-switches for Volt / Amper (no extra vertical row wasted!)
                if (category == DmmCategory.VOLT || category == DmmCategory.AMP) {
                    InlineSegmentPair(
                        leftLabel = "DC",
                        rightLabel = "AC",
                        rightSelected = isAc,
                        leftColor = ZoyiColors.Ch1Yellow,
                        rightColor = ZoyiColors.Ch2Cyan,
                        onSelectRight = onAcChange
                    )
                    InlineSegmentPair(
                        leftLabel = if (category == DmmCategory.VOLT) "V" else "A",
                        rightLabel = if (category == DmmCategory.VOLT) "mV" else "mA",
                        rightSelected = isMilli,
                        leftColor = accent,
                        rightColor = accent,
                        onSelectRight = onMilliChange
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLogging) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(ZoyiColors.StopRed)
                    )
                }
                if (autoRange) MiniStatusTag("AUTO", ZoyiColors.RunGreen)
                if (hold) MiniStatusTag("HOLD", ZoyiColors.Ch1Yellow)
                if (rel) MiniStatusTag("Δ", ZoyiColors.TriggerCoral)
            }
        }

        // Main digital readout
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (compact) 2.dp else 6.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = primaryValue,
                color = ZoyiColors.TextPrimary,
                fontSize = if (compact) 46.sp else 54.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            if (unit.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = unit,
                    color = accent,
                    fontSize = if (compact) 20.sp else 24.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 7.dp)
                )
            }
        }

        // Sleek analog bar-graph (precision multimeter touch)
        val barFraction = remember(numericReading, trendSamples) {
            if (numericReading == null || !numericReading.isFinite()) {
                0f
            } else {
                val maxRef = maxOf(
                    abs(numericReading),
                    trendSamples.maxOfOrNull { abs(it) } ?: 1f,
                    1f
                )
                (abs(numericReading) / maxRef).coerceIn(0f, 1f)
            }
        }
        AnalogBarGraph(
            fraction = barFraction,
            accent = accent,
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Secondary stats strip
        Text(
            text = secondaryText,
            color = ZoyiColors.TextMuted,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AnalogBarGraph(
    fraction: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val emptyTickColor = ZoyiColors.BorderSubtle.copy(alpha = 0.55f)
    Canvas(modifier = modifier) {
        val segments = 32
        val gap = 3f
        val segW = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(2f)
        val activeCount = (fraction * segments).toInt().coerceIn(0, segments)
        for (i in 0 until segments) {
            val isMajor = i % 8 == 0
            val segH = if (isMajor) size.height else size.height * 0.72f
            val top = size.height - segH
            val x = i * (segW + gap)
            drawRoundRect(
                color = if (i < activeCount) accent else emptyTickColor,
                topLeft = Offset(x, top),
                size = Size(segW, segH),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }
    }
}

@Composable
private fun DmmFunctionMatrix(
    selected: DmmCategory,
    columns: Int,
    compact: Boolean,
    onSelect: (DmmCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = DmmCategory.entries.chunked(columns)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                rowItems.forEach { cat ->
                    val isSel = cat == selected
                    val accent = cat.accentColor()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (isSel) accent.copy(alpha = 0.16f) else ZoyiColors.AmoledBg)
                            .border(
                                width = if (isSel) 1.5.dp else 1.dp,
                                color = if (isSel) accent else ZoyiColors.BorderSubtle,
                                shape = RoundedCornerShape(11.dp)
                            )
                            .clickable { onSelect(cat) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (compact) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = cat.symbol,
                                    color = if (isSel) accent else ZoyiColors.TextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = cat.shortTitle,
                                    color = if (isSel) ZoyiColors.TextPrimary else ZoyiColors.TextMuted,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = cat.symbol,
                                    color = if (isSel) accent else ZoyiColors.TextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = cat.shortTitle,
                                    color = if (isSel) accent else ZoyiColors.TextMuted,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineSegmentPair(
    leftLabel: String,
    rightLabel: String,
    rightSelected: Boolean,
    leftColor: Color,
    rightColor: Color,
    onSelectRight: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ZoyiColors.AmoledBg)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(8.dp))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(false to leftLabel, true to rightLabel).forEach { (isRight, label) ->
            val sel = rightSelected == isRight
            val c = if (isRight) rightColor else leftColor
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (sel) c.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable { onSelectRight(isRight) }
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (sel) c else ZoyiColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun MiniStatusTag(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun BenchTogglePill(
    label: String,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) accent.copy(alpha = 0.2f) else ZoyiColors.AmoledBg)
            .border(1.dp, if (active) accent else ZoyiColors.BorderSubtle, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) accent else ZoyiColors.TextPrimary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun DmmTrendCard(
    samples: List<Float>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    var hZoom by remember { mutableFloatStateOf(1f) }
    var hPan by remember { mutableFloatStateOf(1f) }
    val curZoom by rememberUpdatedState(hZoom)
    val curPan by rememberUpdatedState(hPan)

    val n = samples.size
    val zoom = hZoom.coerceAtLeast(1f)
    val visibleSpan = ((n - 1).coerceAtLeast(1)) / zoom
    val maxStart = ((n - 1) - visibleSpan).coerceAtLeast(0f)
    val startIdx = hPan.coerceIn(0f, 1f) * maxStart
    val endIdx = (startIdx + visibleSpan).coerceAtMost((n - 1).coerceAtLeast(0).toFloat())

    val i0 = floor(startIdx).toInt().coerceIn(0, (n - 1).coerceAtLeast(0))
    val i1 = ceil(endIdx).toInt().coerceIn(i0, (n - 1).coerceAtLeast(0))

    val visibleSlice = if (n >= 2) samples.subList(i0, i1 + 1) else emptyList()
    val rawMin = visibleSlice.minOrNull() ?: 0f
    val rawMax = visibleSlice.maxOrNull() ?: 1f
    val pad = ((rawMax - rawMin) * 0.14f).coerceAtLeast(0.05f)
    val vMin = rawMin - pad
    val vMax = rawMax + pad

    val borderSubtle = ZoyiColors.BorderSubtle
    val textPrimary = ZoyiColors.TextPrimary

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ZoyiColors.SurfaceDark)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        hZoom = 1f
                        hPan = 1f
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, z, _ ->
                    var nextZoom = curZoom
                    var nextPan = curPan
                    if (abs(z - 1f) > 0.005f) {
                        nextZoom = (nextZoom * z).coerceIn(1f, 8f)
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
                .padding(start = 10.dp, end = 52.dp, top = 22.dp, bottom = 10.dp)
        ) {
            val w = size.width
            val h = size.height
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            listOf(0f, h / 2f, h).forEach { gy ->
                drawLine(
                    color = borderSubtle.copy(alpha = 0.7f),
                    start = Offset(0f, gy),
                    end = Offset(w, gy),
                    strokeWidth = 1f,
                    pathEffect = dash
                )
            }
            if (n < 2) return@Canvas
            val span = (vMax - vMin).takeIf { it > 1e-6f } ?: 1f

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
                            accentColor.copy(alpha = 0.24f),
                            Color.Transparent
                        )
                    )
                )
                drawPath(path = linePath, color = accentColor, style = Stroke(width = 3f))
                drawCircle(color = textPrimary, radius = 4.5f, center = Offset(lastX, lastY))
            }
        }

        // Compact header overlay
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (n >= 2) "TREND ($n pkt)" else "TREND — oczekiwanie na próbki",
                color = ZoyiColors.TextMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            )
            if (hZoom > 1.05f) {
                Text(
                    text = "%.1fx (2x tap reset)".format(hZoom),
                    color = ZoyiColors.AccentBlue,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.clickable {
                        hZoom = 1f
                        hPan = 1f
                    }
                )
            }
        }

        if (n >= 2) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(top = 20.dp, bottom = 8.dp, end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("%.2f".format(vMax), color = ZoyiColors.TextMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("%.2f".format((vMax + vMin) / 2f), color = ZoyiColors.TextMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("%.2f".format(vMin), color = ZoyiColors.TextMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
