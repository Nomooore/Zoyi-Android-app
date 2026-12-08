package com.zoyi.openosc.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.zoyi.openosc.model.DecodeState
import com.zoyi.openosc.model.DeviceState
import com.zoyi.openosc.model.WaveFrame
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DmmLogEntry(
    val timestampMs: Long,
    val elapsedSec: Double,
    val functionName: String,
    val valueText: String,
    val numericValue: Double?,
    val unit: String
)

enum class ExportFormat(
    val label: String,
    val subtitle: String,
    val extension: String,
    val mimeType: String
) {
    SCOPE_CSV("Oscyloskop → CSV", "Kolumny: Time (s), CH1 (V), CH2 (V)", "csv", "text/csv"),
    SCOPE_JSON("Oscyloskop → JSON", "Pełne metadane + tablice próbek", "json", "application/json"),
    SCOPE_PNG("Oscyloskop → PNG (1080p)", "Wysokiej jakości zrzut wykresu AMOLED", "png", "image/png"),
    DMM_CSV("Multimetr → CSV", "Historia pomiarów z czasem i jednostką", "csv", "text/csv"),
    DMM_JSON("Multimetr → JSON", "Log pomiarów + statystyki sesji", "json", "application/json"),
    DECODE_CSV("Dekoder BUS → CSV", "Tabela zdekodowanych ramek HEX/ASCII", "csv", "text/csv")
}

object DataExporter {

    private val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.US)

    fun buildFileName(prefix: String, ext: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "zoyi_${prefix}_$stamp.$ext"
    }

    fun exportScopeCsv(frame: WaveFrame, state: DeviceState): ByteArray {
        val sb = StringBuilder()
        sb.appendLine("# ZOYI OpenOSC Waveform Export")
        sb.appendLine("# Sequence,${frame.seq}")
        sb.appendLine("# CH1,enabled=${frame.ch1.valid},vdiv=${frame.ch1.vdiv},offs=${frame.ch1.offs},ac=${state.ch1.ac},probe=${state.ch1.prob}x,xinc=${frame.ch1.xinc}")
        sb.appendLine("# CH2,enabled=${frame.ch2.valid},vdiv=${frame.ch2.vdiv},offs=${frame.ch2.offs},ac=${state.ch2.ac},probe=${state.ch2.prob}x,xinc=${frame.ch2.xinc}")
        sb.appendLine("Index,Time_s,CH1_V,CH2_V")

        val n = maxOf(frame.ch1.v.size, frame.ch2.v.size)
        val xinc = frame.ch1.xinc.takeIf { it > 0.0 } ?: frame.ch2.xinc.takeIf { it > 0.0 } ?: 1e-5
        val xorig = if (frame.ch1.valid) frame.ch1.xorig else frame.ch2.xorig

        for (i in 0 until n) {
            val t = xorig + i * xinc
            val v1 = if (frame.ch1.valid && i < frame.ch1.v.size) "%.6f".format(Locale.US, frame.ch1.v[i]) else ""
            val v2 = if (frame.ch2.valid && i < frame.ch2.v.size) "%.6f".format(Locale.US, frame.ch2.v[i]) else ""
            sb.appendLine("$i,${"%.9e".format(Locale.US, t)},$v1,$v2")
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun exportScopeJson(frame: WaveFrame, state: DeviceState): ByteArray {
        val sb = StringBuilder()
        sb.appendLine("{")
        sb.appendLine("  \"app\": \"ZOYI OpenOSC Android\",")
        sb.appendLine("  \"exportedAt\": \"${isoFormat.format(Date())}\",")
        sb.appendLine("  \"sequence\": ${frame.seq},")
        sb.appendLine("  \"trigger\": { \"source\": ${state.trig.source}, \"levelV\": ${state.trig.level}, \"rising\": ${state.trig.rising} },")
        sb.append("  \"ch1\": { \"enabled\": ${frame.ch1.valid}, \"vdiv\": ${frame.ch1.vdiv}, \"offs\": ${frame.ch1.offs}, \"xinc\": ${frame.ch1.xinc}, \"samples\": [")
        sb.append(frame.ch1.v.joinToString(",") { "%.5f".format(Locale.US, it) })
        sb.appendLine("] },")
        sb.append("  \"ch2\": { \"enabled\": ${frame.ch2.valid}, \"vdiv\": ${frame.ch2.vdiv}, \"offs\": ${frame.ch2.offs}, \"xinc\": ${frame.ch2.xinc}, \"samples\": [")
        sb.append(frame.ch2.v.joinToString(",") { "%.5f".format(Locale.US, it) })
        sb.appendLine("] }")
        sb.appendLine("}")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun exportScopePng(frame: WaveFrame, state: DeviceState): ByteArray {
        val w = 1920
        val h = 1080
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        canvas.drawColor(Color.parseColor("#05070A"))

        val padL = 80f
        val padR = 60f
        val padT = 90f
        val padB = 90f
        val plotW = w - padL - padR
        val plotH = h - padT - padB

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#21262D")
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#30363D")
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }

        for (c in 0..10) {
            val x = padL + plotW * c / 10f
            canvas.drawLine(x, padT, x, padT + plotH, if (c == 5) centerPaint else gridPaint)
        }
        for (r in 0..8) {
            val y = padT + plotH * r / 8f
            canvas.drawLine(padL, y, padL + plotW, y, if (r == 4) centerPaint else gridPaint)
        }

        fun drawTrace(samples: FloatArray, vdiv: Double, offs: Double, colorHex: String) {
            if (samples.size < 2 || vdiv <= 0.0) return
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(colorHex)
                strokeWidth = 4f
                style = Paint.Style.STROKE
            }
            val path = Path()
            for (i in samples.indices) {
                val x = padL + plotW * i / (samples.size - 1)
                val divs = (samples[i] + offs) / vdiv
                val y = (padT + plotH / 2f) - (divs.toFloat() * (plotH / 8f))
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, paint)
        }

        if (frame.ch1.valid) drawTrace(frame.ch1.v, frame.ch1.vdiv, frame.ch1.offs, "#FFD54F")
        if (frame.ch2.valid) drawTrace(frame.ch2.v, frame.ch2.vdiv, frame.ch2.offs, "#4FC3F7")

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F0F6FC")
            textSize = 32f
        }
        canvas.drawText(
            "ZOYI OpenOSC  |  CH1: ${"%.2f".format(frame.ch1.vdiv)} V/div   CH2: ${"%.2f".format(frame.ch2.vdiv)} V/div   Trig: ${"%.2f".format(state.trig.level)} V",
            padL,
            56f,
            textPaint
        )

        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    fun exportDmmCsv(entries: List<DmmLogEntry>): ByteArray {
        val sb = StringBuilder()
        sb.appendLine("# ZOYI OpenOSC DMM Data Log")
        sb.appendLine("# Count,${entries.size}")
        sb.appendLine("Index,Timestamp,Elapsed_s,Function,Value,Unit")
        entries.forEachIndexed { idx, e ->
            val ts = isoFormat.format(Date(e.timestampMs))
            val valStr = e.numericValue?.let { "%.6f".format(Locale.US, it) } ?: e.valueText
            sb.appendLine("$idx,$ts,${"%.3f".format(Locale.US, e.elapsedSec)},${e.functionName},$valStr,${e.unit}")
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    private fun escapeJson(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")

    private fun safeJsonNum(v: Double?): String =
        if (v != null && v.isFinite()) v.toString() else "null"

    fun exportDmmJson(entries: List<DmmLogEntry>): ByteArray {
        val nums = entries.mapNotNull { it.numericValue?.takeIf { n -> n.isFinite() } }
        val min = nums.minOrNull() ?: 0.0
        val max = nums.maxOrNull() ?: 0.0
        val avg = if (nums.isNotEmpty()) nums.average() else 0.0

        val sb = StringBuilder()
        sb.appendLine("{")
        sb.appendLine("  \"app\": \"ZOYI OpenOSC Android DMM Log\",")
        sb.appendLine("  \"exportedAt\": \"${isoFormat.format(Date())}\",")
        sb.appendLine("  \"count\": ${entries.size},")
        sb.appendLine("  \"stats\": { \"min\": ${safeJsonNum(min)}, \"max\": ${safeJsonNum(max)}, \"avg\": ${safeJsonNum(avg)} },")
        sb.appendLine("  \"samples\": [")
        entries.forEachIndexed { idx, e ->
            val comma = if (idx < entries.lastIndex) "," else ""
            sb.appendLine(
                "    {\"t\": ${"%.3f".format(Locale.US, e.elapsedSec)}, \"fn\": \"${escapeJson(e.functionName)}\", \"val\": ${safeJsonNum(e.numericValue)}, \"text\": \"${escapeJson(e.valueText)}\", \"unit\": \"${escapeJson(e.unit)}\"}$comma"
            )
        }
        sb.appendLine("  ]")
        sb.appendLine("}")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun exportDecodeCsv(decodeState: DecodeState): ByteArray {
        val sb = StringBuilder()
        sb.appendLine("# ZOYI OpenOSC Protocol Decode (${decodeState.protocol.scpiName})")
        sb.appendLine("Index,Time,Type,Data_HEX,ASCII,Info")
        decodeState.events.forEach { ev ->
            sb.appendLine("${ev.index},${ev.time},${ev.type},${ev.dataHex},\"${ev.ascii}\",\"${ev.info}\"")
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }
}
