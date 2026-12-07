package com.zoyi.openosc.math

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Exact Kotlin port of `zoyi_gui-main/core/lanczos.h`.
 * Lanczos-windowed sinc kernel (a = 10 lobes) with a precomputed lookup table.
 */
object LanczosKernel {
    const val LOBES = 10
    const val RES = 512

    private val tab = DoubleArray(LOBES * RES + 2).apply {
        this[0] = 1.0
        for (i in 1 until size) {
            val x = i.toDouble() / RES
            val px = PI * x
            this[i] = (sin(px) / px) * (sin(px / LOBES) / (px / LOBES))
        }
    }

    fun at(d: Double): Double {
        if (d >= LOBES) return 0.0
        val u = d * RES
        val i = u.toInt()
        return tab[i] + (tab[i + 1] - tab[i]) * (u - i)
    }

    /**
     * Evaluates the sin(x)/x curve at fractional sample index [u] (0 <= u <= v.size - 1).
     * Normalized by the weight sum near data boundaries to avoid ringing/droop.
     */
    fun curve(v: FloatArray, u: Double): Double {
        val n = v.size
        if (n == 0) return 0.0
        val k0 = max(0, floor(u).toInt() - LOBES)
        val k1 = min(n - 1, ceil(u).toInt() + LOBES)
        var y = 0.0
        var wsum = 0.0
        for (k in k0..k1) {
            val w = at(abs(u - k))
            y += v[k].toDouble() * w
            wsum += w
        }
        return if (wsum > 1e-6) y / wsum else 0.0
    }
}
