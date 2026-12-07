package com.zoyi.openosc.ui.gen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoyi.openosc.ui.theme.ZoyiColors
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Signal Generator screen (SYST:MODE GEN) with live waveform preview,
 * mini-waveform shape tiles, and quick frequency presets.
 */
@Composable
fun GenScreen(
    onOutputToggle: (Boolean) -> Unit = {},
    onShapeSelected: (String) -> Unit = {},
    onFrequencyChange: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var outputOn by remember { mutableStateOf(false) }
    var shape by remember { mutableStateOf("SIN") }
    var freqText by remember { mutableStateOf("1000.0") }
    var duty by remember { mutableFloatStateOf(50f) }

    val shapes = listOf("SIN", "SQU", "TRI", "RAMP", "PULS", "NOIS", "DC")
    val freqPresets = listOf("100" to "100 Hz", "1000" to "1 kHz", "10000" to "10 kHz", "100000" to "100 kHz", "1000000" to "1 MHz")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ZoyiColors.AmoledBg)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live Signal Preview
        GenWaveformPreview(
            shape = shape,
            dutyPercent = duty,
            freqLabel = "$freqText Hz",
            outputOn = outputOn,
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
        )

        // Glowing Output toggle bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (outputOn) {
                        Brush.horizontalGradient(
                            listOf(ZoyiColors.RunGreen.copy(alpha = 0.25f), ZoyiColors.RunGreen.copy(alpha = 0.12f))
                        )
                    } else {
                        Brush.horizontalGradient(listOf(ZoyiColors.SurfaceElevated, ZoyiColors.SurfaceDark))
                    }
                )
                .border(
                    1.5.dp,
                    if (outputOn) ZoyiColors.RunGreen else ZoyiColors.BorderSubtle,
                    RoundedCornerShape(14.dp)
                )
                .clickable {
                    outputOn = !outputOn
                    onOutputToggle(outputOn)
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (outputOn) ZoyiColors.RunGreen else ZoyiColors.StopRed)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (outputOn) "OUTPUT: WŁĄCZONE (ON)" else "OUTPUT: WYŁĄCZONE (OFF)",
                color = if (outputOn) ZoyiColors.RunGreen else ZoyiColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }

        // Mini-waveform shape selector strip
        Text("Kształt fali (SOUR:FUNC)", color = ZoyiColors.TextMuted, fontSize = 11.sp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            shapes.forEach { s ->
                val active = s == shape
                GenShapeTile(
                    shape = s,
                    selected = active,
                    onClick = {
                        shape = s
                        onShapeSelected(s)
                    }
                )
            }
        }

        // Frequency + Quick Presets
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = freqText,
                    onValueChange = { freqText = it },
                    label = { Text("Częstotliwość (Hz)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onFrequencyChange(freqText) },
                    colors = ButtonDefaults.buttonColors(containerColor = ZoyiColors.AccentBlue)
                ) {
                    Text("Ustaw", color = ZoyiColors.AmoledBg, fontWeight = FontWeight.Bold)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                freqPresets.forEach { (valStr, label) ->
                    val selected = freqText == valStr || freqText == "$valStr.0"
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) ZoyiColors.Ch2Cyan.copy(alpha = 0.2f) else ZoyiColors.AmoledBg)
                            .border(
                                1.dp,
                                if (selected) ZoyiColors.Ch2Cyan else ZoyiColors.BorderSubtle,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                freqText = valStr
                                onFrequencyChange(valStr)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (selected) ZoyiColors.Ch2Cyan else ZoyiColors.TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Duty cycle
        val dutySupported = shape in setOf("SQU", "PULS", "TRI")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (dutySupported) "Wypełnienie (Duty)" else "Wypełnienie (dotyczy SQU / PULS / TRI)",
                    color = ZoyiColors.TextMuted,
                    fontSize = 12.sp
                )
                Text(
                    text = "${duty.toInt()}%",
                    color = if (dutySupported) ZoyiColors.Ch2Cyan else ZoyiColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = duty,
                onValueChange = { duty = it },
                valueRange = 1f..99f,
                enabled = dutySupported
            )
        }
    }
}

@Composable
private fun GenShapeTile(
    shape: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val accent = ZoyiColors.Ch1Yellow
    Column(
        modifier = Modifier
            .width(74.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) {
                    Brush.verticalGradient(listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.06f)))
                } else {
                    Brush.verticalGradient(listOf(ZoyiColors.SurfaceElevated, ZoyiColors.SurfaceDark))
                }
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else ZoyiColors.BorderSubtle,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        val mutedColor = ZoyiColors.TextMuted
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val w = size.width
            val h = size.height
            val mid = h / 2f
            val amp = h * 0.38f
            val path = Path()
            val color = if (selected) accent else mutedColor
            val steps = 36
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
            drawPath(path, color = color, style = Stroke(width = 2.5f))
        }
        Text(
            text = shape,
            color = if (selected) accent else ZoyiColors.TextPrimary,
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
    modifier: Modifier = Modifier
) {
    val traceColor = if (outputOn) ZoyiColors.Ch1Yellow else ZoyiColors.TextMuted
    val noiseSeed = remember { Random(42) }
    val noiseSamples = remember { FloatArray(360) { noiseSeed.nextFloat() * 2f - 1f } }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ZoyiColors.SurfaceDark)
            .border(
                1.dp,
                if (outputOn) ZoyiColors.Ch1Yellow.copy(alpha = 0.5f) else ZoyiColors.BorderSubtle,
                RoundedCornerShape(14.dp)
            )
    ) {
        val borderColor = ZoyiColors.BorderSubtle
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 18.dp)
        ) {
            val w = size.width
            val h = size.height
            val midY = h / 2f
            val amp = h * 0.4f

            drawLine(borderColor, Offset(0f, midY), Offset(w, midY), strokeWidth = 1f)
            drawLine(borderColor.copy(alpha = 0.5f), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)

            val cycles = 2.5f
            val d = (dutyPercent / 100f).coerceIn(0.01f, 0.99f)
            val steps = 360
            val path = Path()

            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val phase = (t * cycles) % 1f
                val yNorm: Float = when (shape) {
                    "SIN" -> sin(2.0 * PI * phase).toFloat()
                    "SQU", "PULS" -> if (phase < d) 1f else -1f
                    "TRI" -> if (phase < d) {
                        -1f + 2f * (phase / d)
                    } else {
                        1f - 2f * ((phase - d) / (1f - d))
                    }
                    "RAMP" -> -1f + 2f * phase
                    "NOIS" -> noiseSamples[i.coerceAtMost(noiseSamples.lastIndex)]
                    "DC" -> 0.5f
                    else -> 0f
                }
                val x = t * w
                val y = midY - yNorm * amp
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }

            drawPath(path, color = traceColor, style = Stroke(width = 3.5f))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val dutyTag = if (shape in setOf("SQU", "PULS", "TRI")) " • ${dutyPercent.toInt()}%" else ""
            Text(
                text = "PODGLĄD: $shape$dutyTag",
                color = traceColor,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = freqLabel,
                color = ZoyiColors.Ch2Cyan,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
