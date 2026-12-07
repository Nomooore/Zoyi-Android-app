package com.zoyi.openosc.model

/**
 * Port of ChannelFrame, WaveFrame, and WAV:FRAM? / WAV:VIEW? / WAV:ENV? binary block parser
 * from `zoyi_gui-main/core/framepump.h` and `core/framepump.cpp`.
 */
const val CODES_PER_DIV = 80.0 / 3.0

data class ChannelFrame(
    val valid: Boolean = false,
    val v: FloatArray = FloatArray(0),      // volts (or bucket min when isPeak)
    val vHi: FloatArray = FloatArray(0),    // WAV:POIN:MODE PEAK: bucket max volts
    val xinc: Double = 0.0,                 // s between points
    val xorig: Double = 0.0,                // t of point 0
    val yinc: Double = 0.0,                 // V per LSB
    val yorg: Double = 0.0,
    val yref: Double = 0.0,
    val count: Int = 0,
    val stride: Int = 1,
    val vdiv: Double = 0.0,
    val offs: Double = 0.0,
    val tshift: Double = 0.0
) {
    val isPeak: Boolean get() = vHi.isNotEmpty() && vHi.size == v.size

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ChannelFrame) return false
        return valid == other.valid &&
            v.contentEquals(other.v) &&
            vHi.contentEquals(other.vHi) &&
            xinc == other.xinc &&
            xorig == other.xorig &&
            yinc == other.yinc &&
            yorg == other.yorg &&
            yref == other.yref &&
            count == other.count &&
            stride == other.stride &&
            vdiv == other.vdiv &&
            offs == other.offs &&
            tshift == other.tshift
    }

    override fun hashCode(): Int {
        var result = valid.hashCode()
        result = 31 * result + v.contentHashCode()
        result = 31 * result + vHi.contentHashCode()
        result = 31 * result + count
        return result
    }
}

data class WaveFrame(
    val stampMs: Long = 0L,
    val seq: Int = -1,
    val ch1: ChannelFrame = ChannelFrame(),
    val ch2: ChannelFrame = ChannelFrame(),
    val running: Boolean = true,
    val scal: Double = 0.0,
    val pos: Double = 50.0,
    val recT0: Double = 0.0,
    val recT1: Double = 0.0,
    val settled: Boolean = true,
    val baseInt: Double = 0.0,
    val recN: Int = 0,
    val full: Boolean = false,
    val roll: Boolean = false,
    val snapMs: Long = 0L
)

object WaveBlockParser {
    data class ParsedBlock(
        val seq: Int,
        val ch1: ChannelFrame,
        val ch2: ChannelFrame
    )

    /**
     * Parses a binary payload from `WAV:FRAM?`, `WAV:VIEW?`, or `WAV:ENV?`:
     *   "seq,nch\n"
     *   nch lines of "CHANn,0,type,points,1,xinc,xorig,0,yinc,yorg,yref\n"
     *   nch contiguous raw byte blocks (type=1 -> 2 bytes/point min/max, else 1 byte/point)
     */
    fun parseBlock(data: ByteArray): Result<ParsedBlock> {
        if (data.isEmpty()) return Result.failure(IllegalArgumentException("Empty block"))

        var pos = data.indexOf('\n'.code.toByte())
        if (pos < 0) return Result.failure(IllegalArgumentException("Missing header newline"))

        val hdr = String(data, 0, pos, Charsets.US_ASCII).trim().split(',')
        val seq = hdr.getOrNull(0)?.toIntOrNull()
        val nch = hdr.getOrNull(1)?.toIntOrNull()
        if (seq == null || nch == null || nch !in 1..2) {
            return Result.failure(IllegalArgumentException("Bad WAV:FRAM? header"))
        }
        pos += 1

        data class ChanMeta(val idx: Int, val type: Int, val pts: Int, val frame: ChannelFrame)
        val metas = mutableListOf<ChanMeta>()

        for (k in 0 until nch) {
            val nl = indexOfByte(data, '\n'.code.toByte(), pos)
            if (nl < 0) return Result.failure(IllegalArgumentException("Missing channel header"))
            val line = String(data, pos, nl - pos, Charsets.US_ASCII).trim()
            pos = nl + 1

            val f = line.split(',')
            if (f.size < 11 || !f[0].startsWith("CHAN")) {
                return Result.failure(IllegalArgumentException("Bad channel line: $line"))
            }
            val chNum = f[0].substring(4).toIntOrNull() ?: return Result.failure(IllegalArgumentException("Bad channel index"))
            if (chNum !in 1..2) return Result.failure(IllegalArgumentException("Channel out of range: $chNum"))

            val type = f[2].toIntOrNull() ?: 0
            val pts = f[3].toIntOrNull() ?: return Result.failure(IllegalArgumentException("Bad point count"))
            val xinc = f[5].toDoubleOrNull() ?: 0.0
            val xorig = f[6].toDoubleOrNull() ?: 0.0
            val yinc = f[8].toDoubleOrNull() ?: 0.0
            val yorg = f[9].toDoubleOrNull() ?: 0.0
            val yref = f[10].toDoubleOrNull() ?: 0.0

            if (pts <= 0 || xinc <= 0.0 || yinc <= 0.0) {
                return Result.failure(IllegalArgumentException("Invalid scaling in channel $chNum"))
            }

            metas += ChanMeta(
                idx = chNum - 1,
                type = type,
                pts = pts,
                frame = ChannelFrame(
                    xinc = xinc,
                    xorig = xorig,
                    yinc = yinc,
                    yorg = yorg,
                    yref = yref,
                    count = pts,
                    vdiv = yinc * CODES_PER_DIV,
                    offs = yorg * yinc
                )
            )
        }

        val channels = arrayOf(ChannelFrame(), ChannelFrame())
        for (meta in metas) {
            val bpp = if (meta.type == 1) 2 else 1
            val need = meta.pts * bpp
            if (pos + need > data.size) {
                return Result.failure(IllegalArgumentException("Short block payload (${data.size - pos} < $need)"))
            }

            val yorg = meta.frame.yorg.toFloat()
            val yref = meta.frame.yref.toFloat()
            val yinc = meta.frame.yinc.toFloat()
            val v = FloatArray(meta.pts)

            if (bpp == 2) {
                val vHi = FloatArray(meta.pts)
                for (i in 0 until meta.pts) {
                    val loByte = data[pos + 2 * i].toInt() and 0xFF
                    val hiByte = data[pos + 2 * i + 1].toInt() and 0xFF
                    v[i] = (loByte.toFloat() - yorg - yref) * yinc
                    vHi[i] = (hiByte.toFloat() - yorg - yref) * yinc
                }
                channels[meta.idx] = meta.frame.copy(valid = true, v = v, vHi = vHi)
            } else {
                for (i in 0 until meta.pts) {
                    val sample = data[pos + i].toInt() and 0xFF
                    v[i] = (sample.toFloat() - yorg - yref) * yinc
                }
                channels[meta.idx] = meta.frame.copy(valid = true, v = v)
            }
            pos += need
        }

        return Result.success(ParsedBlock(seq = seq, ch1 = channels[0], ch2 = channels[1]))
    }

    private fun indexOfByte(data: ByteArray, target: Byte, startIndex: Int): Int {
        for (i in startIndex until data.size) {
            if (data[i] == target) return i
        }
        return -1
    }
}
