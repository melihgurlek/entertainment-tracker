package com.melihgurlek.ticket.core

import kotlin.math.abs

/** A poster's strongest hue, muted enough that white text reads on it at 19% lightness. */
data class Tint(val hue: Float, val saturation: Float) {
    fun pack() = hue.toInt() * 100 + (saturation * 100).toInt()

    companion object {
        fun unpack(v: Int) = Tint((v / 100).toFloat(), v % 100 / 100f)

        /** [pixels] are ARGB, from a small version of the poster. */
        fun of(pixels: IntArray): Tint {
            val weight = FloatArray(12)
            val hues = FloatArray(12)
            val sats = FloatArray(12)
            for (p in pixels) {
                val r = (p shr 16 and 255) / 255f
                val g = (p shr 8 and 255) / 255f
                val b = (p and 255) / 255f
                val max = maxOf(r, g, b)
                val min = minOf(r, g, b)
                val d = max - min
                if (d < .08f) continue
                val h = when (max) {
                    r -> (g - b) / d
                    g -> 2 + (b - r) / d
                    else -> 4 + (r - g) / d
                } * 60
                val hue = (h + 360) % 360
                val i = (hue / 30).toInt().coerceIn(0, 11)
                weight[i] += d
                hues[i] += hue * d
                sats[i] += d / (1 - abs(max + min - 1) + .001f) * d
            }
            val top = weight.indices.maxBy { weight[it] }
            if (weight[top] == 0f) return Tint(200f, .08f)
            return Tint(hues[top] / weight[top], (sats[top] / weight[top] * .6f).coerceAtMost(.27f))
        }
    }
}
