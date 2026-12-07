package com.zoyi.openosc.model

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.sqrt

data class SpectrumData(
    val rev: Int = 0,
    val channel: Int = 1,
    val bins: Int = 0,
    val binHz: Double = 0.0,
    val peakHz: Double? = null,
    val voltsPerCode: Double = 0.0,
    val window: String = "Hann",
    val averaged: String = "1",
    val freqsHz: FloatArray = FloatArray(0),
    val magsDb: FloatArray = FloatArray(0),
    val unit: String = "dBV",
    val valid: Boolean = false
)

data class BodeStatus(
    val state: String = "IDLE",
    val totalPoints: Int = 0,
    val measuredPoints: Int = 0,
    val sweepId: Int = 0
)

data class BodePoint(
    val freqHz: Float,
    val gainDb: Float,
    val phaseDeg: Float?,
    val valid: Boolean
)

data class BodeData(
    val sweepId: Int = 0,
    val points: List<BodePoint> = emptyList(),
    val invalidCount: Int = 0
)

object AnalysisParser {
    /**
     * Parses `WAV:SPEC?` binary block:
     * Header: `rev,CHANn,bins,binHz,peakHz,voltsPerCode,window,averaged\n`
     * Body: `bins` little-endian float32 amplitudes.
     */
    fun parseSpectrum(raw: ByteArray): SpectrumData? {
        if (raw.isEmpty()) return null
        val nl = raw.indexOf('\n'.code.toByte())
        if (nl <= 0) return null

        val header = String(raw, 0, nl, Charsets.US_ASCII).trim().split(',')
        if (header.size < 8) return null

        val rev = header[0].toIntOrNull() ?: 0
        val ch = if (header[1].endsWith("2")) 2 else 1
        val bins = header[2].toIntOrNull() ?: return null
        val binHz = header[3].toDoubleOrNull() ?: return null
        val peakHz = header[4].toDoubleOrNull()?.takeIf { it.isFinite() }
        val vpc = header[5].toDoubleOrNull() ?: 0.0
        val window = header[6]
        val averaged = header[7]

        val bodyOffset = nl + 1
        val bodyLen = raw.size - bodyOffset
        if (bins < 2 || binHz <= 0.0 || bodyLen < bins * 4) return null

        val buf = ByteBuffer.wrap(raw, bodyOffset, bins * 4).order(ByteOrder.LITTLE_ENDIAN)
        val count = bins - 1
        val freqs = FloatArray(count)
        val mags = FloatArray(count)
        var top = Float.NEGATIVE_INFINITY

        // Skip bin 0 (DC), convert sine peak to RMS when voltsPerCode > 0
        buf.getFloat()
        for (k in 1 until bins) {
            val rawAmp = buf.getFloat()
            val amp = rawAmp * (if (vpc > 0.0) vpc / sqrt(2.0) else 1.0)
            freqs[k - 1] = (k * binHz).toFloat()
            val db = if (amp > 0.0) (20.0 * log10(amp)).toFloat() else Float.NaN
            mags[k - 1] = db
            if (db.isFinite() && db > top) top = db
        }

        if (top.isFinite()) {
            val floor = top - 100f
            for (i in mags.indices) {
                if (mags[i].isFinite() && mags[i] < floor) {
                    mags[i] = floor
                }
            }
        }

        return SpectrumData(
            rev = rev,
            channel = ch,
            bins = bins,
            binHz = binHz,
            peakHz = peakHz,
            voltsPerCode = vpc,
            window = window,
            averaged = averaged,
            freqsHz = freqs,
            magsDb = mags,
            unit = if (vpc > 0.0) "dBV" else "dB codes",
            valid = true
        )
    }

    /** Parses `BODE:STAT?` -> `STATE,points,measured,sweep` */
    fun parseBodeStatus(text: String): BodeStatus? {
        val f = text.trim().split(',')
        if (f.size < 4) return null
        return BodeStatus(
            state = f[0].trim(),
            totalPoints = f[1].trim().toIntOrNull() ?: 0,
            measuredPoints = f[2].trim().toIntOrNull() ?: 0,
            sweepId = f[3].trim().toIntOrNull() ?: 0
        )
    }

    /**
     * Parses `BODE:DATA?` binary block:
     * Header: `rev,total,measured,sweep\n`
     * Body: 16 bytes per point (`f Hz`, `gain dB`, `phase deg` float32, `flags` uint32 LE).
     */
    fun parseBodeData(raw: ByteArray): BodeData? {
        if (raw.isEmpty()) return null
        val nl = raw.indexOf('\n'.code.toByte())
        if (nl <= 0) return null

        val header = String(raw, 0, nl, Charsets.US_ASCII).trim().split(',')
        if (header.size < 4) return null
        val sweepId = header[3].trim().toIntOrNull() ?: 0

        val bodyOffset = nl + 1
        val bodyLen = raw.size - bodyOffset
        val n = bodyLen / 16
        if (n <= 0) return BodeData(sweepId = sweepId)

        val buf = ByteBuffer.wrap(raw, bodyOffset, n * 16).order(ByteOrder.LITTLE_ENDIAN)
        val invalidMask = 0x3f7
        val weakCh2Mask = 8
        var bad = 0
        val points = ArrayList<BodePoint>(n)

        for (i in 0 until n) {
            val f = buf.getFloat()
            val gain = buf.getFloat()
            val phase = buf.getFloat()
            val flags = buf.getInt()
            if (f <= 0f || !f.isFinite()) continue
            val isValid = (flags and invalidMask) == 0
            if (!isValid) bad++
            val hasPhase = isValid && (flags and weakCh2Mask) == 0 && phase.isFinite()
            points += BodePoint(
                freqHz = f,
                gainDb = if (isValid && gain.isFinite()) gain else Float.NaN,
                phaseDeg = if (hasPhase) phase else null,
                valid = isValid
            )
        }

        return BodeData(
            sweepId = sweepId,
            points = points,
            invalidCount = bad
        )
    }
}
