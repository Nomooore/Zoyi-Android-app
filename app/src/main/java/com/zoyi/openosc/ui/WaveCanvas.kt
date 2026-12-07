package com.zoyi.openosc.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import com.zoyi.openosc.math.LanczosKernel
import com.zoyi.openosc.model.ChannelFrame
import com.zoyi.openosc.model.WaveFrame
import com.zoyi.openosc.ui.theme.ZoyiColors

/**
 * Core oscilloscope plot in Jetpack Compose Canvas.
 * Adapts to Dark AMOLED and Light themes automatically via ZoyiColors.
 */
@Composable
fun WaveCanvas(
    frame: WaveFrame,
    useLanczos: Boolean = true,
    triggerLevelVolts: Double? = null,
    hZoom: Float = 1f,
    hPan: Float = 0.5f,
    modifier: Modifier = Modifier
) {
    val scopeBg = ZoyiColors.SurfaceDark
    val gridLine = ZoyiColors.BorderSubtle.copy(alpha = 0.65f)
    val gridCenter = ZoyiColors.BorderSubtle
    val ch1Color = ZoyiColors.Ch1Yellow
    val ch2Color = ZoyiColors.Ch2Cyan
    val trigColor = ZoyiColors.TriggerCoral

    Canvas(
        modifier = modifier.background(scopeBg)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        drawGrid(w, h, gridLine, gridCenter)

        clipRect(left = 0f, top = 0f, right = w, bottom = h) {
            if (frame.ch1.valid) {
                drawChannel(frame.ch1, ch1Color, w, h, useLanczos, hZoom, hPan)
            }
            if (frame.ch2.valid) {
                drawChannel(frame.ch2, ch2Color, w, h, useLanczos, hZoom, hPan)
            }

            if (triggerLevelVolts != null && frame.ch1.valid && frame.ch1.vdiv > 0.0) {
                val divs = (triggerLevelVolts + frame.ch1.offs) / frame.ch1.vdiv
                val y = (h / 2f) - (divs.toFloat() * (h / 8f))
                if (y in 0f..h) {
                    drawLine(
                        color = trigColor.copy(alpha = 0.75f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawGrid(w: Float, h: Float, gridLine: Color, gridCenter: Color) {
    val cols = 10
    val rows = 8
    for (c in 1 until cols) {
        val x = w * c / cols
        drawLine(
            color = if (c == cols / 2) gridCenter else gridLine,
            start = Offset(x, 0f),
            end = Offset(x, h),
            strokeWidth = if (c == cols / 2) 1.5f else 1f
        )
    }
    for (r in 1 until rows) {
        val y = h * r / rows
        drawLine(
            color = if (r == rows / 2) gridCenter else gridLine,
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = if (r == rows / 2) 1.5f else 1f
        )
    }
    drawRect(color = gridCenter, style = Stroke(width = 2f))
}

private fun DrawScope.drawChannel(
    ch: ChannelFrame,
    color: Color,
    w: Float,
    h: Float,
    useLanczos: Boolean,
    hZoom: Float,
    hPan: Float
) {
    val n = ch.v.size
    if (n < 2 || ch.vdiv <= 0.0) return

    val zoom = hZoom.coerceAtLeast(1f)
    val visibleSpan = (n - 1) / zoom
    val maxStart = ((n - 1) - visibleSpan).coerceAtLeast(0f)
    val startIdx = (hPan.coerceIn(0f, 1f) * maxStart)
    val endIdx = (startIdx + visibleSpan).coerceAtMost((n - 1).toFloat())

    fun voltsToY(volts: Float): Float {
        val divs = (volts + ch.offs.toFloat()) / ch.vdiv.toFloat()
        return (h / 2f) - divs * (h / 8f)
    }

    if (ch.isPeak) {
        val i0 = startIdx.toInt().coerceIn(0, n - 1)
        val i1 = kotlin.math.ceil(endIdx).toInt().coerceIn(i0, n - 1)
        val path = Path()
        for (i in i0..i1) {
            val x = ((i - startIdx) / visibleSpan) * w
            val yLo = voltsToY(ch.v[i])
            val yHi = voltsToY(ch.vHi[i])
            path.moveTo(x, yLo)
            path.lineTo(x, yHi)
        }
        drawPath(path, color = color, style = Stroke(width = 2f))
        return
    }

    val path = Path()
    val pxPerSample = w / visibleSpan.coerceAtLeast(1f)

    if (useLanczos && pxPerSample > 3f && visibleSpan <= 1024f) {
        val stepPx = 2f
        var x = 0f
        var first = true
        while (x <= w) {
            val u = startIdx + (x / w) * visibleSpan
            val volts = LanczosKernel.curve(ch.v, u.toDouble()).toFloat()
            val y = voltsToY(volts)
            if (first) {
                path.moveTo(x, y)
                first = false
            } else {
                path.lineTo(x, y)
            }
            x += stepPx
        }
    } else {
        val i0 = kotlin.math.floor(startIdx).toInt().coerceIn(0, n - 1)
        val i1 = kotlin.math.ceil(endIdx).toInt().coerceIn(i0, n - 1)
        path.moveTo(((i0 - startIdx) / visibleSpan) * w, voltsToY(ch.v[i0]))
        for (i in (i0 + 1)..i1) {
            val x = ((i - startIdx) / visibleSpan) * w
            path.lineTo(x, voltsToY(ch.v[i]))
        }
    }

    drawPath(path, color = color, style = Stroke(width = 2.5f))
}
