package com.zoyi.openosc.ui.analysis

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoyi.openosc.model.BodeData
import com.zoyi.openosc.model.BodeStatus
import com.zoyi.openosc.model.SpectrumData
import com.zoyi.openosc.ui.theme.ZoyiColors
import kotlin.math.abs
import kotlin.math.log10

@Composable
fun AnalysisScreen(
    spectrum: SpectrumData?,
    bodeStatus: BodeStatus,
    bodeData: BodeData?,
    connected: Boolean,
    demoEnabled: Boolean,
    onPollingChanged: (Boolean, Int) -> Unit, // (active, tabIndex 0=FFT, 1=Bode)
    onRefreshSpectrum: () -> Unit,
    onBodeAction: (String) -> Unit,          // "START", "STOP"
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by remember { mutableIntStateOf(0) }

    DisposableEffect(tab, connected, demoEnabled) {
        onPollingChanged(true, tab)
        onDispose { onPollingChanged(false, tab) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ZoyiColors.AmoledBg)
            .padding(8.dp)
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AnalysisTabChip(
                    label = "FFT (Widmo)",
                    selected = tab == 0,
                    color = ZoyiColors.Ch1Yellow,
                    onClick = { tab = 0 }
                )
                AnalysisTabChip(
                    label = "Bode (Gain/Phase)",
                    selected = tab == 1,
                    color = ZoyiColors.Ch2Cyan,
                    onClick = { tab = 1 }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (tab == 0) {
                    AnalysisActionChip("Odśwież", ZoyiColors.AccentBlue, onRefreshSpectrum)
                } else {
                    AnalysisActionChip("START", ZoyiColors.RunGreen) { onBodeAction("START") }
                    AnalysisActionChip("STOP", ZoyiColors.StopRed) { onBodeAction("STOP") }
                }
                AnalysisActionChip("✕ Wróć", ZoyiColors.TextMuted, onClose)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Info strip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            if (tab == 0) {
                val info = if (spectrum != null && spectrum.valid) {
                    val pk = spectrum.peakHz?.let { formatSiHz(it) } ?: "--"
                    "CH${spectrum.channel} • ${spectrum.window} • ${spectrum.bins} binów (${formatSiHz(spectrum.binHz)}/bin) • Pk: $pk • avg ${spectrum.averaged}"
                } else if (!connected && !demoEnabled) {
                    "Połącz z miernikiem lub włącz DEMO, aby pobrać widmo WAV:SPEC?"
                } else {
                    "Brak widma — włącz widok FFT na mierniku (WAV:SPEC?)"
                }
                Text(
                    text = info,
                    color = ZoyiColors.TextPrimary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            } else {
                val bInfo = if (bodeData != null && bodeData.points.isNotEmpty()) {
                    "${bodeStatus.state} • ${bodeStatus.measuredPoints}/${bodeStatus.totalPoints} pkt • sweep #${bodeStatus.sweepId}" +
                        if (bodeData.invalidCount > 0) " (${bodeData.invalidCount} błędnych)" else ""
                } else if (!connected && !demoEnabled) {
                    "Połącz z miernikiem lub włącz DEMO, aby uruchomić pomiar Bode (BODE:DATA?)"
                } else {
                    "Bode: ${bodeStatus.state} • ${bodeStatus.measuredPoints}/${bodeStatus.totalPoints} pkt — kliknij START"
                }
                Text(
                    text = bInfo,
                    color = ZoyiColors.TextPrimary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Plot canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp))
        ) {
            if (tab == 0) {
                FftPlotCanvas(spectrum = spectrum, modifier = Modifier.fillMaxSize())
            } else {
                BodePlotCanvas(bodeData = bodeData, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun FftPlotCanvas(spectrum: SpectrumData?, modifier: Modifier = Modifier) {
    val gridColor = ZoyiColors.BorderSubtle.copy(alpha = 0.6f)
    val lineColor = if (spectrum?.channel == 2) ZoyiColors.Ch2Cyan else ZoyiColors.Ch1Yellow
    val peakColor = ZoyiColors.TriggerCoral
    val textColor = ZoyiColors.TextMuted

    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 22f
            typeface = Typeface.MONOSPACE
        }
    }

    Canvas(modifier = modifier.padding(8.dp)) {
        val w = size.width
        val h = size.height
        if (w <= 20f || h <= 20f) return@Canvas

        val padL = 70f
        val padB = 34f
        val padT = 16f
        val padR = 16f
        val pw = (w - padL - padR).coerceAtLeast(10f)
        val ph = (h - padT - padB).coerceAtLeast(10f)

        drawAnalysisGrid(padL, padT, pw, ph, gridColor)

        if (spectrum == null || !spectrum.valid || spectrum.freqsHz.isEmpty()) {
            paint.color = textColor.toArgb()
            paint.textAlign = Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText("Brak danych widma FFT", padL + pw / 2f, padT + ph / 2f, paint)
            return@Canvas
        }

        val freqs = spectrum.freqsHz
        val mags = spectrum.magsDb
        val minF = freqs.first()
        val maxF = freqs.last().coerceAtLeast(minF + 1f)

        var minDb = Float.POSITIVE_INFINITY
        var maxDb = Float.NEGATIVE_INFINITY
        for (m in mags) {
            if (m.isFinite()) {
                if (m < minDb) minDb = m
                if (m > maxDb) maxDb = m
            }
        }
        if (!minDb.isFinite() || !maxDb.isFinite() || maxDb <= minDb) {
            minDb = -100f
            maxDb = 0f
        } else {
            val margin = ((maxDb - minDb) * 0.08f).coerceAtLeast(3f)
            minDb -= margin
            maxDb += margin
        }

        val path = Path()
        var started = false
        for (i in freqs.indices) {
            val db = mags[i]
            if (!db.isFinite()) {
                started = false
                continue
            }
            val x = padL + ((freqs[i] - minF) / (maxF - minF)) * pw
            val y = padT + (1f - (db - minDb) / (maxDb - minDb)) * ph
            if (!started) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
        }
        drawPath(path, color = lineColor, style = Stroke(width = 2.4f))

        // Peak marker
        val pk = spectrum.peakHz?.toFloat()
        if (pk != null && pk in minF..maxF) {
            val px = padL + ((pk - minF) / (maxF - minF)) * pw
            drawLine(
                color = peakColor,
                start = Offset(px, padT),
                end = Offset(px, padT + ph),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
            )
            paint.color = peakColor.toArgb()
            paint.textAlign = Paint.Align.LEFT
            drawContext.canvas.nativeCanvas.drawText("Pk ${formatSiHz(pk.toDouble())}", (px + 6f).coerceAtMost(padL + pw - 130f), padT + 22f, paint)
        }

        // Axis labels
        paint.color = textColor.toArgb()
        paint.textAlign = Paint.Align.RIGHT
        for (r in 0..4) {
            val frac = r / 4f
            val dbVal = maxDb - frac * (maxDb - minDb)
            val y = padT + frac * ph + 7f
            drawContext.canvas.nativeCanvas.drawText("%.0f".format(dbVal), padL - 8f, y, paint)
        }
        paint.textAlign = Paint.Align.CENTER
        for (c in 0..4) {
            val frac = c / 4f
            val fVal = minF + frac * (maxF - minF)
            val x = padL + frac * pw
            drawContext.canvas.nativeCanvas.drawText(formatSiHz(fVal.toDouble()), x, padT + ph + 24f, paint)
        }
    }
}

@Composable
private fun BodePlotCanvas(bodeData: BodeData?, modifier: Modifier = Modifier) {
    val gridColor = ZoyiColors.BorderSubtle.copy(alpha = 0.6f)
    val gainColor = ZoyiColors.Ch2Cyan
    val phaseColor = ZoyiColors.TriggerCoral
    val textColor = ZoyiColors.TextMuted

    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 21f
            typeface = Typeface.MONOSPACE
        }
    }

    Canvas(modifier = modifier.padding(8.dp)) {
        val w = size.width
        val h = size.height
        if (w <= 20f || h <= 20f) return@Canvas

        val padL = 68f
        val padR = 68f
        val padT = 20f
        val padB = 34f
        val pw = (w - padL - padR).coerceAtLeast(10f)
        val ph = (h - padT - padB).coerceAtLeast(10f)

        drawAnalysisGrid(padL, padT, pw, ph, gridColor)

        val pts = bodeData?.points?.filter { it.valid && it.freqHz > 0f && it.gainDb.isFinite() }.orEmpty()
        if (pts.isEmpty()) {
            paint.color = textColor.toArgb()
            paint.textAlign = Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText("Brak punktów Bode — naciśnij START", padL + pw / 2f, padT + ph / 2f, paint)
            return@Canvas
        }

        val minLogF = log10(pts.minOf { it.freqHz }.toDouble())
        val maxLogF = log10(pts.maxOf { it.freqHz }.toDouble()).coerceAtLeast(minLogF + 0.1)

        var minGain = pts.minOf { it.gainDb }
        var maxGain = pts.maxOf { it.gainDb }
        if (maxGain - minGain < 6f) {
            minGain -= 3f
            maxGain += 3f
        } else {
            val m = (maxGain - minGain) * 0.08f
            minGain -= m
            maxGain += m
        }

        val minPhase = -180f
        val maxPhase = 180f

        val gainPath = Path()
        val phasePath = Path()
        var gStarted = false
        var pStarted = false

        for (p in pts) {
            val x = padL + ((log10(p.freqHz.toDouble()) - minLogF) / (maxLogF - minLogF)).toFloat() * pw
            val yg = padT + (1f - (p.gainDb - minGain) / (maxGain - minGain)) * ph
            if (!gStarted) {
                gainPath.moveTo(x, yg)
                gStarted = true
            } else {
                gainPath.lineTo(x, yg)
            }

            val phDeg = p.phaseDeg
            if (phDeg != null && phDeg.isFinite()) {
                val yp = padT + (1f - (phDeg.coerceIn(minPhase, maxPhase) - minPhase) / (maxPhase - minPhase)) * ph
                if (!pStarted) {
                    phasePath.moveTo(x, yp)
                    pStarted = true
                } else {
                    phasePath.lineTo(x, yp)
                }
            } else {
                pStarted = false
            }
        }

        drawPath(gainPath, color = gainColor, style = Stroke(width = 2.6f))
        if (pStarted) {
            drawPath(phasePath, color = phaseColor, style = Stroke(width = 2.0f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))))
        }

        // Left Gain labels
        paint.color = gainColor.toArgb()
        paint.textAlign = Paint.Align.RIGHT
        for (r in 0..4) {
            val frac = r / 4f
            val valDb = maxGain - frac * (maxGain - minGain)
            drawContext.canvas.nativeCanvas.drawText("%.1fdB".format(valDb), padL - 6f, padT + frac * ph + 7f, paint)
        }

        // Right Phase labels
        paint.color = phaseColor.toArgb()
        paint.textAlign = Paint.Align.LEFT
        for (r in 0..4) {
            val frac = r / 4f
            val valDeg = maxPhase - frac * (maxPhase - minPhase)
            drawContext.canvas.nativeCanvas.drawText("%.0f°".format(valDeg), padL + pw + 6f, padT + frac * ph + 7f, paint)
        }

        // Bottom log frequency labels
        paint.color = textColor.toArgb()
        paint.textAlign = Paint.Align.CENTER
        for (c in 0..4) {
            val frac = c / 4f
            val f = Math.pow(10.0, minLogF + frac * (maxLogF - minLogF))
            drawContext.canvas.nativeCanvas.drawText(formatSiHz(f), padL + frac * pw, padT + ph + 24f, paint)
        }
    }
}

private fun DrawScope.drawAnalysisGrid(left: Float, top: Float, width: Float, height: Float, color: Color) {
    for (c in 0..4) {
        val x = left + width * c / 4f
        drawLine(color, Offset(x, top), Offset(x, top + height), strokeWidth = 1f)
    }
    for (r in 0..4) {
        val y = top + height * r / 4f
        drawLine(color, Offset(left, y), Offset(left + width, y), strokeWidth = 1f)
    }
}

@Composable
private fun AnalysisTabChip(label: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) color.copy(alpha = 0.22f) else ZoyiColors.AmoledBg)
            .border(1.dp, if (selected) color else ZoyiColors.BorderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) color else ZoyiColors.TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun AnalysisActionChip(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun formatSiHz(hz: Double): String {
    val a = abs(hz)
    return when {
        a >= 1e6 -> "%.2fM".format(hz / 1e6)
        a >= 1e3 -> "%.1fk".format(hz / 1e3)
        else -> "%.0fHz".format(hz)
    }
}
