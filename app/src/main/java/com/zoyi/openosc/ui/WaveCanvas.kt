package com.zoyi.openosc.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.zoyi.openosc.math.LanczosKernel
import com.zoyi.openosc.model.ChannelFrame
import com.zoyi.openosc.model.DecodeCsvParser
import com.zoyi.openosc.model.DecodeState
import com.zoyi.openosc.model.WaveFrame
import com.zoyi.openosc.ui.theme.ZoyiColors

enum class CursorMode(val label: String) {
    OFF("OFF"),
    TIME("Δt"),
    VOLT("ΔV"),
    BOTH("T+V")
}

/**
 * Core oscilloscope plot in Jetpack Compose Canvas.
 * Supports:
 * - Y-T & XY Lissajous modes
 * - Persistence trail buffer
 * - Draggable A/B time & voltage cursors
 * - Left-edge CH1/CH2 GND markers
 * - Inline BUS decoded protocol bubbles
 */
@Composable
fun WaveCanvas(
    frame: WaveFrame,
    useLanczos: Boolean = true,
    triggerLevelVolts: Double? = null,
    triggerSource: Int = 1,
    hZoom: Float = 1f,
    hPan: Float = 0.5f,
    xyMode: Boolean = false,
    persistenceEnabled: Boolean = false,
    cursorMode: CursorMode = CursorMode.OFF,
    cursorAx: Float = 0.25f,
    cursorBx: Float = 0.75f,
    cursorAy: Float = 0.30f,
    cursorBy: Float = 0.70f,
    decodeState: DecodeState = DecodeState(),
    modifier: Modifier = Modifier
) {
    val scopeBg = ZoyiColors.SurfaceDark
    val gridLine = ZoyiColors.BorderSubtle.copy(alpha = 0.65f)
    val gridCenter = ZoyiColors.BorderSubtle
    val ch1Color = ZoyiColors.Ch1Yellow
    val ch2Color = ZoyiColors.Ch2Cyan
    val trigColor = ZoyiColors.TriggerCoral
    val cursorAColor = ZoyiColors.AccentBlue
    val cursorBColor = ZoyiColors.RunGreen
    val busBgColor = ZoyiColors.SurfaceElevated
    val busBorderColor = ZoyiColors.RunGreen
    val textPrimaryColor = ZoyiColors.TextPrimary

    val history = remember { mutableStateListOf<WaveFrame>() }
    LaunchedEffect(frame.seq, frame.stampMs, persistenceEnabled, xyMode) {
        if (!persistenceEnabled) {
            if (history.isNotEmpty()) history.clear()
        } else if (frame.ch1.valid || frame.ch2.valid) {
            history.add(frame)
            while (history.size > 14) {
                history.removeAt(0)
            }
        }
    }

    val badgeTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 24f
            typeface = Typeface.MONOSPACE
            isFakeBoldText = true
        }
    }

    Canvas(
        modifier = modifier.background(scopeBg)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        drawGrid(w, h, gridLine, gridCenter)

        clipRect(left = 0f, top = 0f, right = w, bottom = h) {
            if (xyMode) {
                if (persistenceEnabled && history.size > 1) {
                    val count = history.size - 1
                    for (idx in 0 until count) {
                        val alpha = 0.08f + 0.32f * (idx + 1).toFloat() / count.toFloat()
                        val histFrame = history[idx]
                        if (histFrame.ch1.valid && histFrame.ch2.valid) {
                            drawXyTrace(histFrame.ch1, histFrame.ch2, ch2Color.copy(alpha = alpha), w, h, 2f)
                        }
                    }
                }
                if (frame.ch1.valid && frame.ch2.valid) {
                    drawXyTrace(frame.ch1, frame.ch2, ch2Color, w, h, 2.5f)
                }
            } else {
                // Persistence trails underneath live trace
                if (persistenceEnabled && history.size > 1) {
                    val count = history.size - 1
                    for (idx in 0 until count) {
                        val alpha = 0.07f + 0.30f * (idx + 1).toFloat() / count.toFloat()
                        val histFrame = history[idx]
                        if (histFrame.ch1.valid) {
                            drawChannel(histFrame.ch1, ch1Color.copy(alpha = alpha), w, h, false, hZoom, hPan, 1.8f)
                        }
                        if (histFrame.ch2.valid) {
                            drawChannel(histFrame.ch2, ch2Color.copy(alpha = alpha), w, h, false, hZoom, hPan, 1.8f)
                        }
                    }
                }

                if (frame.ch1.valid) {
                    drawChannel(frame.ch1, ch1Color, w, h, useLanczos, hZoom, hPan, 2.5f)
                }
                if (frame.ch2.valid) {
                    drawChannel(frame.ch2, ch2Color, w, h, useLanczos, hZoom, hPan, 2.5f)
                }

                // Trigger level line (uses active trigger source CH1 or CH2)
                val trigCh = if (triggerSource == 2 && frame.ch2.valid) frame.ch2 else frame.ch1
                if (triggerLevelVolts != null && trigCh.valid && trigCh.vdiv > 0.0) {
                    val divs = (triggerLevelVolts + trigCh.offs) / trigCh.vdiv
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

                // Left-edge GND markers for CH1 & CH2
                if (frame.ch1.valid && frame.ch1.vdiv > 0.0) {
                    drawGndMarker(
                        label = "1",
                        y = ((h / 2f) - ((frame.ch1.offs / frame.ch1.vdiv).toFloat() * (h / 8f))).coerceIn(14f, h - 14f),
                        color = ch1Color,
                        paint = badgeTextPaint
                    )
                }
                if (frame.ch2.valid && frame.ch2.vdiv > 0.0) {
                    drawGndMarker(
                        label = "2",
                        y = ((h / 2f) - ((frame.ch2.offs / frame.ch2.vdiv).toFloat() * (h / 8f))).coerceIn(14f, h - 14f),
                        color = ch2Color,
                        paint = badgeTextPaint
                    )
                }

                // Inline BUS decoded protocol bubbles
                if (decodeState.enabled && decodeState.events.isNotEmpty()) {
                    val refCh = if (decodeState.sourceCh == 1 && frame.ch2.valid) frame.ch2 else frame.ch1
                    if (refCh.valid && refCh.v.size >= 2 && refCh.xinc > 0.0) {
                        drawBusOverlay(
                            ch = refCh,
                            decodeState = decodeState,
                            w = w,
                            h = h,
                            hZoom = hZoom,
                            hPan = hPan,
                            bgColor = busBgColor,
                            borderColor = busBorderColor,
                            textColor = textPrimaryColor,
                            paint = badgeTextPaint
                        )
                    }
                }
            }

            // A/B Cursors
            if (cursorMode == CursorMode.TIME || cursorMode == CursorMode.BOTH) {
                val ax = (cursorAx.coerceIn(0f, 1f)) * w
                val bx = (cursorBx.coerceIn(0f, 1f)) * w
                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))
                drawLine(cursorAColor, Offset(ax, 0f), Offset(ax, h), strokeWidth = 2.2f, pathEffect = dash)
                drawLine(cursorBColor, Offset(bx, 0f), Offset(bx, h), strokeWidth = 2.2f, pathEffect = dash)
                drawCursorTag("A", Offset(ax.coerceIn(16f, w - 16f), 22f), cursorAColor, badgeTextPaint)
                drawCursorTag("B", Offset(bx.coerceIn(16f, w - 16f), 22f), cursorBColor, badgeTextPaint)
            }
            if (cursorMode == CursorMode.VOLT || cursorMode == CursorMode.BOTH) {
                val ay = (cursorAy.coerceIn(0f, 1f)) * h
                val by = (cursorBy.coerceIn(0f, 1f)) * h
                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))
                drawLine(cursorAColor, Offset(0f, ay), Offset(w, ay), strokeWidth = 2.2f, pathEffect = dash)
                drawLine(cursorBColor, Offset(0f, by), Offset(w, by), strokeWidth = 2.2f, pathEffect = dash)
                drawCursorTag("A", Offset(w - 22f, ay.coerceIn(16f, h - 16f)), cursorAColor, badgeTextPaint)
                drawCursorTag("B", Offset(w - 22f, by.coerceIn(16f, h - 16f)), cursorBColor, badgeTextPaint)
            }
        }
    }
}

private fun DrawScope.drawGndMarker(label: String, y: Float, color: Color, paint: Paint) {
    val boxW = 30f
    val boxH = 24f
    val top = y - boxH / 2f
    drawRoundRect(
        color = color,
        topLeft = Offset(2f, top),
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(5f, 5f)
    )
    val path = Path().apply {
        moveTo(2f + boxW, top + 4f)
        lineTo(2f + boxW + 8f, y)
        lineTo(2f + boxW, top + boxH - 4f)
        close()
    }
    drawPath(path, color = color)
    paint.color = android.graphics.Color.BLACK
    paint.textSize = 20f
    paint.textAlign = Paint.Align.CENTER
    drawContext.canvas.nativeCanvas.drawText(label, 2f + boxW / 2f, y + 7f, paint)
}

private fun DrawScope.drawCursorTag(label: String, center: Offset, color: Color, paint: Paint) {
    val r = 14f
    drawCircle(color = color, radius = r, center = center)
    paint.color = android.graphics.Color.BLACK
    paint.textSize = 20f
    paint.textAlign = Paint.Align.CENTER
    drawContext.canvas.nativeCanvas.drawText(label, center.x, center.y + 7f, paint)
}

private fun DrawScope.drawBusOverlay(
    ch: ChannelFrame,
    decodeState: DecodeState,
    w: Float,
    h: Float,
    hZoom: Float,
    hPan: Float,
    bgColor: Color,
    borderColor: Color,
    textColor: Color,
    paint: Paint
) {
    val n = ch.v.size
    val zoom = hZoom.coerceAtLeast(1f)
    val visibleSpan = (n - 1) / zoom
    val maxStart = ((n - 1) - visibleSpan).coerceAtLeast(0f)
    val startIdx = (hPan.coerceIn(0f, 1f) * maxStart)
    val tStart = ch.xorig + startIdx * ch.xinc
    val tSpan = visibleSpan * ch.xinc
    if (tSpan <= 0.0) return

    val railY = h - 34f
    drawLine(
        color = borderColor.copy(alpha = 0.45f),
        start = Offset(0f, railY),
        end = Offset(w, railY),
        strokeWidth = 2f
    )

    paint.textSize = 21f
    paint.textAlign = Paint.Align.LEFT
    var lastRightPx = -100f

    for (ev in decodeState.events) {
        val t = DecodeCsvParser.parseTimeSeconds(ev.time) ?: continue
        val frac = ((t - tStart) / tSpan).toFloat()
        if (frac < -0.05f || frac > 1.05f) continue
        val x = frac * w
        if (x < lastRightPx + 6f) continue

        val label = buildString {
            if (ev.dataHex.isNotEmpty()) append(ev.dataHex) else append(ev.type)
            if (ev.ascii.isNotEmpty()) append(" ${ev.ascii}")
        }.take(14)
        val tw = paint.measureText(label)
        val boxW = tw + 16f
        val boxH = 28f
        val left = x.coerceIn(4f, (w - boxW - 4f).coerceAtLeast(4f))
        val top = railY - boxH / 2f

        drawRoundRect(
            color = bgColor.copy(alpha = 0.92f),
            topLeft = Offset(left, top),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawRoundRect(
            color = borderColor,
            topLeft = Offset(left, top),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(6f, 6f),
            style = Stroke(width = 1.6f)
        )
        paint.color = textColor.toArgb()
        drawContext.canvas.nativeCanvas.drawText(label, left + 8f, top + 20f, paint)
        lastRightPx = left + boxW
    }
}

private fun DrawScope.drawXyTrace(
    ch1: ChannelFrame,
    ch2: ChannelFrame,
    color: Color,
    w: Float,
    h: Float,
    strokeWidth: Float
) {
    val n = minOf(ch1.v.size, ch2.v.size)
    if (n < 2 || ch1.vdiv <= 0.0 || ch2.vdiv <= 0.0) return

    val path = Path()
    for (i in 0 until n) {
        val xDivs = (ch1.v[i] + ch1.offs.toFloat()) / ch1.vdiv.toFloat()
        val yDivs = (ch2.v[i] + ch2.offs.toFloat()) / ch2.vdiv.toFloat()
        val x = (w / 2f) + xDivs * (w / 10f)
        val y = (h / 2f) - yDivs * (h / 8f)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color = color, style = Stroke(width = strokeWidth))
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
    hPan: Float,
    strokeWidth: Float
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

    drawPath(path, color = color, style = Stroke(width = strokeWidth))
}
