package com.zoyi.openosc.ui.gen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.zoyi.openosc.ui.theme.ZoyiColors
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

private data class GenShapeDef(
    val code: String,
    val label: String
)

private val GEN_SHAPES = listOf(
    GenShapeDef("SIN", "Sinus"),
    GenShapeDef("SQU", "Prostokąt"),
    GenShapeDef("PULS", "Impuls"),
    GenShapeDef("TRI", "Trójkąt"),
    GenShapeDef("RAMP", "Piła"),
    GenShapeDef("NOIS", "Szum"),
    GenShapeDef("DC", "Stałe DC")
)

private val FREQ_PRESETS = listOf(
    100.0 to "100Hz",
    1_000.0 to "1kHz",
    10_000.0 to "10kHz",
    100_000.0 to "100kHz",
    1_000_000.0 to "1MHz"
)

/**
 * Bench-grade Signal Generator screen (SYST:MODE GEN).
 * - Landscape: Zero-scroll split bench view (Live Signal + Frequency/Duty controls on left, Output + 2x4 Shape grid on right).
 * - Portrait: Zero-scroll vertical bench view (Live Signal -> Output -> 4x2 Shape grid -> Frequency/Duty dock).
 */
@Composable
fun GenScreen(
    onOutputToggle: (Boolean) -> Unit = {},
    onShapeSelected: (String) -> Unit = {},
    onFrequencyChange: (String) -> Unit = {},
    onDutyChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var outputOn by remember { mutableStateOf(false) }
    var shape by remember { mutableStateOf("SIN") }
    var freqHz by remember { mutableDoubleStateOf(1000.0) }
    var duty by remember { mutableFloatStateOf(50f) }
    var showFreqDialog by remember { mutableStateOf(false) }

    fun applyFreq(hz: Double) {
        val clamped = hz.coerceIn(0.1, 2_000_000.0)
        freqHz = clamped
        onFrequencyChange("%.3f".format(Locale.US, clamped))
    }

    val dutySupported = shape in setOf("SQU", "PULS", "TRI")
    val freqFormatted = formatGenFreq(freqHz)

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
                // Left column: Waveform Preview + Frequency/Duty dock
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GenWaveformPreview(
                        shape = shape,
                        dutyPercent = duty,
                        freqLabel = freqFormatted,
                        outputOn = outputOn,
                        onFreqClick = { showFreqDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    GenFreqDutyDock(
                        freqHz = freqHz,
                        freqFormatted = freqFormatted,
                        duty = duty,
                        dutySupported = dutySupported,
                        compact = true,
                        onOpenFreqDialog = { showFreqDialog = true },
                        onApplyFreq = ::applyFreq,
                        onDutyChange = { newDuty ->
                            duty = newDuty
                            onDutyChange(newDuty)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Right column: Master Output button + 2x4 Shape grid
                Column(
                    modifier = Modifier
                        .width(236.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ZoyiColors.SurfaceDark)
                        .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(16.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GenOutputButton(
                        outputOn = outputOn,
                        compact = true,
                        onClick = {
                            outputOn = !outputOn
                            onOutputToggle(outputOn)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    GenShapeGrid(
                        selectedShape = shape,
                        columns = 2,
                        onSelectShape = { s ->
                            shape = s
                            onShapeSelected(s)
                        },
                        onQuickCal1k = {
                            shape = "SQU"
                            duty = 50f
                            onShapeSelected("SQU")
                            applyFreq(1000.0)
                            onDutyChange(50f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }
        } else {
            // ---- PORTRAIT: Zero-scroll vertical bench view ----
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GenWaveformPreview(
                    shape = shape,
                    dutyPercent = duty,
                    freqLabel = freqFormatted,
                    outputOn = outputOn,
                    onFreqClick = { showFreqDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                GenOutputButton(
                    outputOn = outputOn,
                    compact = false,
                    onClick = {
                        outputOn = !outputOn
                        onOutputToggle(outputOn)
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                GenShapeGrid(
                    selectedShape = shape,
                    columns = 4,
                    onSelectShape = { s ->
                        shape = s
                        onShapeSelected(s)
                    },
                    onQuickCal1k = {
                        shape = "SQU"
                        duty = 50f
                        onShapeSelected("SQU")
                        applyFreq(1000.0)
                        onDutyChange(50f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp)
                )

                GenFreqDutyDock(
                    freqHz = freqHz,
                    freqFormatted = freqFormatted,
                    duty = duty,
                    dutySupported = dutySupported,
                    compact = false,
                    onOpenFreqDialog = { showFreqDialog = true },
                    onApplyFreq = ::applyFreq,
                    onDutyChange = { newDuty ->
                        duty = newDuty
                        onDutyChange(newDuty)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showFreqDialog) {
        GenFrequencyInputDialog(
            initialHz = freqHz,
            onConfirm = { newHz ->
                showFreqDialog = false
                applyFreq(newHz)
            },
            onDismiss = { showFreqDialog = false }
        )
    }
}

@Composable
private fun GenOutputButton(
    outputOn: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = ZoyiColors.RunGreen
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(
                if (outputOn) {
                    Brush.horizontalGradient(
                        listOf(activeColor.copy(alpha = 0.24f), activeColor.copy(alpha = 0.12f))
                    )
                } else {
                    Brush.horizontalGradient(listOf(ZoyiColors.SurfaceElevated, ZoyiColors.AmoledBg))
                }
            )
            .border(
                width = 1.5.dp,
                color = if (outputOn) activeColor else ZoyiColors.BorderSubtle,
                shape = RoundedCornerShape(13.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (compact) 10.dp else 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(if (outputOn) activeColor else ZoyiColors.StopRed)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (outputOn) "OUTPUT: ON" else "OUTPUT: OFF",
            color = if (outputOn) activeColor else ZoyiColors.TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = if (compact) 13.sp else 14.sp
        )
    }
}

@Composable
private fun GenShapeGrid(
    selectedShape: String,
    columns: Int,
    onSelectShape: (String) -> Unit,
    onQuickCal1k: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 7 shapes + 1 quick "1kHz CAL" tile = clean 8-slot grid (2x4 in landscape, 4x2 in portrait)
    val allItems: List<GenShapeDef?> = GEN_SHAPES + listOf(null)
    val rows = allItems.chunked(columns)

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
                rowItems.forEach { def ->
                    if (def != null) {
                        GenShapeTile(
                            shape = def.code,
                            selected = selectedShape == def.code,
                            onClick = { onSelectShape(def.code) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ZoyiColors.AccentBlue.copy(alpha = 0.12f))
                                .border(1.dp, ZoyiColors.AccentBlue.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .clickable(onClick = onQuickCal1k)
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "1 kHz",
                                    color = ZoyiColors.AccentBlue,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "CAL 50%",
                                    color = ZoyiColors.TextMuted,
                                    fontSize = 9.sp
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
private fun GenShapeTile(
    shape: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = ZoyiColors.Ch1Yellow
    val mutedColor = ZoyiColors.TextMuted
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else ZoyiColors.AmoledBg)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else ZoyiColors.BorderSubtle,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
        ) {
            val w = size.width
            val h = size.height
            val mid = h / 2f
            val amp = h * 0.38f
            val path = Path()
            val color = if (selected) accent else mutedColor
            val steps = 32
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val yNorm = when (shape) {
                    "SIN" -> sin(2.0 * PI * t).toFloat()
                    "SQU" -> if (t < 0.5f) 1f else -1f
                    "PULS" -> if (t < 0.25f) 1f else -1f
                    "TRI" -> if (t < 0.5f) -1f + 4f * t else 3f - 4f * t
                    "RAMP" -> -1f + 2f * t
                    "NOIS" -> if (i % 2 == 0) 0.7f else -0.6f
                    "DC" -> 0.4f
                    else -> 0f
                }
                val x = t * w
                val y = mid - yNorm * amp
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = color, style = Stroke(width = 2.4f))
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = shape,
            color = if (selected) accent else ZoyiColors.TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun GenFreqDutyDock(
    freqHz: Double,
    freqFormatted: String,
    duty: Float,
    dutySupported: Boolean,
    compact: Boolean,
    onOpenFreqDialog: () -> Unit,
    onApplyFreq: (Double) -> Unit,
    onDutyChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ZoyiColors.SurfaceDark)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = if (compact) 7.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
    ) {
        // Row 1: Step controls + tappable frequency readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FreqStepChip("÷10", Modifier.width(42.dp)) { onApplyFreq(freqHz / 10.0) }
            FreqStepChip("−", Modifier.width(36.dp)) { onApplyFreq(freqHz * 0.9) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(ZoyiColors.AmoledBg)
                    .border(1.dp, ZoyiColors.AccentBlue.copy(alpha = 0.6f), RoundedCornerShape(9.dp))
                    .clickable(onClick = onOpenFreqDialog)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$freqFormatted  ✎",
                    color = ZoyiColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            FreqStepChip("+", Modifier.width(36.dp)) { onApplyFreq(freqHz * 1.1) }
            FreqStepChip("×10", Modifier.width(42.dp)) { onApplyFreq(freqHz * 10.0) }
        }

        // Row 2: 5 clean equal-width frequency presets
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FREQ_PRESETS.forEach { (presetHz, label) ->
                val selected = abs(freqHz - presetHz) / presetHz < 0.005
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) ZoyiColors.Ch2Cyan.copy(alpha = 0.2f) else ZoyiColors.AmoledBg)
                        .border(
                            1.dp,
                            if (selected) ZoyiColors.Ch2Cyan else ZoyiColors.BorderSubtle,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable { onApplyFreq(presetHz) }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) ZoyiColors.Ch2Cyan else ZoyiColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }
        }

        // Row 3: Compact Duty slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "DUTY",
                color = if (dutySupported) ZoyiColors.Ch2Cyan else ZoyiColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
            Slider(
                value = duty,
                onValueChange = onDutyChange,
                valueRange = 1f..99f,
                enabled = dutySupported,
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
            )
            Text(
                text = if (dutySupported) "${duty.toInt()}%" else "--",
                color = if (dutySupported) ZoyiColors.TextPrimary else ZoyiColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                modifier = Modifier.width(34.dp)
            )
        }
    }
}

@Composable
private fun FreqStepChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ZoyiColors.SurfaceElevated)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = ZoyiColors.TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun GenWaveformPreview(
    shape: String,
    dutyPercent: Float,
    freqLabel: String,
    outputOn: Boolean,
    onFreqClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val traceColor = if (outputOn) ZoyiColors.Ch1Yellow else ZoyiColors.TextMuted
    val borderColor = ZoyiColors.BorderSubtle
    val noiseSeed = remember { Random(42) }
    val noiseSamples = remember { FloatArray(300) { noiseSeed.nextFloat() * 2f - 1f } }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        if (outputOn) ZoyiColors.Ch1Yellow.copy(alpha = 0.06f) else ZoyiColors.SurfaceDark,
                        ZoyiColors.SurfaceDark
                    )
                )
            )
            .border(
                1.dp,
                if (outputOn) ZoyiColors.Ch1Yellow.copy(alpha = 0.45f) else ZoyiColors.BorderSubtle,
                RoundedCornerShape(16.dp)
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 22.dp)
        ) {
            val w = size.width
            val h = size.height
            val midY = h / 2f
            val amp = h * 0.38f
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))

            drawLine(borderColor.copy(alpha = 0.7f), Offset(0f, midY), Offset(w, midY), strokeWidth = 1f, pathEffect = dash)
            drawLine(borderColor.copy(alpha = 0.45f), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f, pathEffect = dash)

            val cycles = 2.5f
            val d = (dutyPercent / 100f).coerceIn(0.01f, 0.99f)
            val steps = 299
            val linePath = Path()
            val fillPath = Path()

            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val phase = (t * cycles) % 1f
                val yNorm: Float = when (shape) {
                    "SIN" -> sin(2.0 * PI * phase).toFloat()
                    "SQU", "PULS" -> if (phase < d) 1f else -1f
                    "TRI" -> if (phase < d) -1f + 2f * (phase / d) else 1f - 2f * ((phase - d) / (1f - d))
                    "RAMP" -> -1f + 2f * phase
                    "NOIS" -> noiseSamples[i]
                    "DC" -> 0.55f
                    else -> 0f
                }
                val x = t * w
                val y = midY - yNorm * amp
                if (i == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, midY)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, midY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(traceColor.copy(alpha = if (outputOn) 0.18f else 0.06f), Color.Transparent)
                )
            )
            drawPath(path = linePath, color = traceColor, style = Stroke(width = 3.2f))
        }

        // Top overlay: Shape badge + LIVE/STANDBY indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(traceColor.copy(alpha = 0.16f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = shape,
                        color = traceColor,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = freqLabel,
                    color = ZoyiColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable(onClick = onFreqClick)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (outputOn) ZoyiColors.RunGreen else ZoyiColors.TextMuted)
                )
                Text(
                    text = if (outputOn) "LIVE" else "STANDBY",
                    color = if (outputOn) ZoyiColors.RunGreen else ZoyiColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun GenFrequencyInputDialog(
    initialHz: Double,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val initUnit = when {
        initialHz >= 1_000_000.0 -> 2
        initialHz >= 1_000.0 -> 1
        else -> 0
    }
    var unitIdx by remember { mutableIntStateOf(initUnit) }
    val initScaled = when (initUnit) {
        2 -> initialHz / 1_000_000.0
        1 -> initialHz / 1_000.0
        else -> initialHz
    }
    var text by remember { mutableStateOf("%.3f".format(Locale.US, initScaled).trimEnd('0').trimEnd('.')) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Ustaw częstotliwość",
                color = ZoyiColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                label = { Text("Wartość") },
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Hz", "kHz", "MHz").forEachIndexed { idx, label ->
                    val sel = unitIdx == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) ZoyiColors.AccentBlue.copy(alpha = 0.22f) else ZoyiColors.AmoledBg)
                            .border(1.dp, if (sel) ZoyiColors.AccentBlue else ZoyiColors.BorderSubtle, RoundedCornerShape(9.dp))
                            .clickable { unitIdx = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (sel) ZoyiColors.AccentBlue else ZoyiColors.TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Anuluj", color = ZoyiColors.TextMuted)
                }
                Button(
                    onClick = {
                        val v = text.replace(',', '.').toDoubleOrNull()
                        if (v != null && v > 0.0) {
                            val mult = when (unitIdx) {
                                2 -> 1_000_000.0
                                1 -> 1_000.0
                                else -> 1.0
                            }
                            onConfirm(v * mult)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ZoyiColors.AccentBlue, contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Zastosuj", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun formatGenFreq(hz: Double): String = when {
    hz >= 1_000_000.0 -> "%.3f MHz".format(Locale.US, hz / 1_000_000.0)
    hz >= 1_000.0 -> "%.3f kHz".format(Locale.US, hz / 1_000.0)
    else -> "%.1f Hz".format(Locale.US, hz)
}
