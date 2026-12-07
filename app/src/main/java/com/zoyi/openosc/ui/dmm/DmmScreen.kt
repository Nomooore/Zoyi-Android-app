package com.zoyi.openosc.ui.dmm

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoyi.openosc.ui.theme.ZoyiColors

/**
 * Digital Multimeter screen (SYST:MODE DMM).
 * Optimized for both portrait one-handed use and landscape benchtop view on Galaxy S26 Ultra.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DmmScreen(
    primaryValue: String = "12.487",
    unit: String = "V DC",
    secondaryText: String = "MIN 12.410 V   MAX 12.502 V   AVG 12.465 V",
    trendSamples: List<Float> = listOf(12.42f, 12.45f, 12.44f, 12.49f, 12.48f, 12.47f, 12.50f, 12.487f),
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Big AMOLED Digital Readout Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(20.dp)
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

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = primaryValue,
                    color = ZoyiColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 56.sp
                )
                Text(
                    text = unit,
                    color = ZoyiColors.Ch1Yellow,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 24.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = secondaryText,
                color = ZoyiColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }

        // Live Trend Sparkline
        DmmTrendChart(
            samples = trendSamples,
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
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
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ZoyiColors.SurfaceDark)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        if (samples.size < 2) return@Canvas
        val min = samples.minOrNull() ?: 0f
        val max = samples.maxOrNull() ?: 1f
        val span = (max - min).takeIf { it > 1e-6f } ?: 1f
        val w = size.width
        val h = size.height
        val path = Path()
        samples.forEachIndexed { i, v ->
            val x = w * i / (samples.size - 1)
            val y = h - ((v - min) / span) * h
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = ZoyiColors.Ch2Cyan, style = Stroke(width = 3f))
    }
}
