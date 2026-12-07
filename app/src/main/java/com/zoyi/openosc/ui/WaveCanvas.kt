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
import com.zoyi.openosc.math.LanczosKernel
import com.zoyi.openosc.model.ChannelFrame
import com.zoyi.openosc.model.WaveFrame

private val ScopeBg = Color(0xFF0D1117)
private val GridLine = Color(0xFF21262D)
private val GridCenterLine = Color(0xFF30363D)
private val Ch1Color = Color(0xFFFFD54F)
private val Ch2Color = Color(0xFF4FC3F7)
private val TrigColor = Color(0xFFFF7043)

/**
 * Core oscilloscope plot in Jetpack Compose Canvas.
 * Renders a 10x8 division graticule, CH1 & CH2 waveforms (with Lanczos sin(x)/x
 * upsampling when sparse, or min/max envelope when isPeak), and trigger level marker.
 *
 * TODO: Add touch gestures (pinch-to-zoom, pan, GND/Trigger tag drag, A/B cursors)
 * and persistence buffer matching `zoyi_gui-main/ui/waveview.cpp`.
 */
@Composable
fun WaveCanvas(
    frame: WaveFrame,
    useLanczos: Boolean = true,
    triggerLevelVolts: Double? = null,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.background(ScopeBg)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        drawGrid(w, h)

        if (frame.ch1.valid) {
            drawChannel(frame.ch1, Ch1Color, w, h, useLanczos)
        }
        if (frame.ch2.valid) {
            drawChannel(frame.ch2, Ch2Color, w, h, useLanczos)
        }

        // Trigger level dashed line (if CH1 is active reference; extend with trigger channel later)
        if (triggerLevelVolts != null && frame.ch1.valid && frame.ch1.vdiv > 0.0) {
            val divs = (triggerLevelVolts + frame.ch1.offs) / frame.ch1.vdiv
            val y = (h / 2f) - (divs.toFloat() * (h / 8f))
            if (y in 0f..h) {
                drawLine(
                    color = TrigColor.copy(alpha = 0.7f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
            }
        }
    }
}

private fun DrawScope.drawGrid(w: Float, h: Float) {
    val cols = 10
    val rows = 8
    for (c in 1 until cols) {
        val x = w * c / cols
        drawLine(
            color = if (c == cols / 2) GridCenterLine else GridLine,
            start = Offset(x, 0f),
            end = Offset(x, h),
            strokeWidth = if (c == cols / 2) 1.5f else 1f
        )
    }
    for (r in 1 until rows) {
        val y = h * r / rows
        drawLine(
            color = if (r == rows / 2) GridCenterLine else GridLine,
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = if (r == rows / 2) 1.5f else 1f
        )
    }
    drawRect(color = GridCenterLine, style = Stroke(width = 2f))
}

private fun DrawScope.drawChannel(
    ch: ChannelFrame,
    color: Color,
    w: Float,
    h: Float,
    useLanczos: Boolean
) {
    val n = ch.v.size
    if (n < 2 || ch.vdiv <= 0.0) return

    fun voltsToY(volts: Float): Float {
        val divs = (volts + ch.offs.toFloat()) / ch.vdiv.toFloat()
        return (h / 2f) - divs * (h / 8f)
    }

    if (ch.isPeak) {
        // Draw vertical min..max bars per bucket
        val path = Path()
        for (i in 0 until n) {
            val x = w * i / (n - 1).coerceAtLeast(1)
            val yLo = voltsToY(ch.v[i])
            val yHi = voltsToY(ch.vHi[i])
            path.moveTo(x, yLo)
            path.lineTo(x, yHi)
        }
        drawPath(path, color = color, style = Stroke(width = 2f))
        return
    }

    val path = Path()
    val pxPerSample = w / (n - 1).coerceAtLeast(1)

    if (useLanczos && pxPerSample > 3f && n <= 1024) {
        // Smooth sin(x)/x interpolation across screen pixels
        val stepPx = 2f
        var x = 0f
        var first = true
        while (x <= w) {
            val u = (x / w) * (n - 1)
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
        path.moveTo(0f, voltsToY(ch.v[0]))
        for (i in 1 until n) {
            val x = w * i / (n - 1)
            path.lineTo(x, voltsToY(ch.v[i]))
        }
    }

    drawPath(path, color = color, style = Stroke(width = 2.5f))
}
