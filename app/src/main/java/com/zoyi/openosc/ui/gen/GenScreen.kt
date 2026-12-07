package com.zoyi.openosc.ui.gen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
 * Signal Generator screen (SYST:MODE GEN) with live waveform preview.
 */
@OptIn(ExperimentalLayoutApi::class)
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ZoyiColors.AmoledBg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Live Signal Preview
        GenWaveformPreview(
            shape = shape,
            dutyPercent = duty,
            freqLabel = "$freqText Hz",
            outputOn = outputOn,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        )

        // Big Output button
        Button(
            onClick = {
                outputOn = !outputOn
                onOutputToggle(outputOn)
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (outputOn) ZoyiColors.RunGreen else ZoyiColors.SurfaceElevated
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (outputOn) "OUTPUT: WŁĄCZONE (ON)" else "OUTPUT: WYŁĄCZONE (OFF)",
                color = if (outputOn) ZoyiColors.AmoledBg else ZoyiColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        // Waveform shape
        Text("Kształt fali (SOUR:FUNC)", color = ZoyiColors.TextMuted, fontSize = 12.sp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            shapes.forEach { s ->
                val active = s == shape
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) ZoyiColors.Ch1Yellow.copy(alpha = 0.22f) else ZoyiColors.SurfaceDark)
                        .border(
                            1.dp,
                            if (active) ZoyiColors.Ch1Yellow else ZoyiColors.BorderSubtle,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            shape = s
                            onShapeSelected(s)
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = s,
                        color = if (active) ZoyiColors.Ch1Yellow else ZoyiColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Frequency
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
            Button(onClick = { onFrequencyChange(freqText) }) {
                Text("Ustaw")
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
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (dutySupported) "Wypełnienie (Duty)" else "Wypełnienie (dotyczy SQU / PULS / TRI)",
                    color = ZoyiColors.TextMuted,
                    fontSize = 13.sp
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
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 18.dp)
        ) {
            val w = size.width
            val h = size.height
            val midY = h / 2f
            val amp = h * 0.4f

            // Subtle center & quarter lines
            drawLine(ZoyiColors.BorderSubtle, Offset(0f, midY), Offset(w, midY), strokeWidth = 1f)
            drawLine(ZoyiColors.BorderSubtle.copy(alpha = 0.5f), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)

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

        // Overlay label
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
