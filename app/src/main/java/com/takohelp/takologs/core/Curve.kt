package com.takohelp.takologs.core

import kotlin.math.max
import kotlin.math.min

// Modèle pharmacocinétique simplifié, identique au site et à l'app iOS (Shared/CurveMath.swift).
// C'est une ESTIMATION théorique à partir de durées moyennes : jamais une mesure de concentration.

data class CurveParams(val onset: Double, val peakStart: Double, val peakEnd: Double, val total: Double) {
    companion object {
        val fallback = CurveParams(30.0, 90.0, 150.0, 240.0)

        fun from(onsetMin: List<Double>, peakMin: List<Double>, totalMin: List<Double>): CurveParams {
            fun mid(a: List<Double>) = if (a.size >= 2) (a[0] + a[1]) / 2 else a.firstOrNull() ?: 0.0
            val onset = mid(onsetMin)
            val peakStart = mid(peakMin)
            val totalMid = mid(totalMin)
            val peakHi = if (peakMin.size >= 2) peakMin[1] else peakMin.firstOrNull() ?: peakStart
            val totalLo = totalMin.firstOrNull() ?: totalMid
            val peakEnd = min(max(peakStart + 1, (peakHi + totalLo) / 2), totalMid)
            if (totalMid <= 0) return fallback
            return CurveParams(onset, peakStart, peakEnd, totalMid)
        }
    }
}

object CurveMath {
    fun smooth(x: Double): Double {
        val c = x.coerceIn(0.0, 1.0)
        return c * c * (3 - 2 * c)
    }

    /** Intensité 0…1, `t` minutes après la prise. */
    fun intensity(p: CurveParams, t: Double): Double {
        if (t <= 0 || t >= p.total) return 0.0
        if (t < p.onset) return 0.06 * (t / max(p.onset, 1.0))
        if (t < p.peakStart) return 0.06 + 0.94 * smooth((t - p.onset) / max(p.peakStart - p.onset, 1.0))
        if (t <= p.peakEnd) return 1.0
        val n = (t - p.peakEnd) / max(p.total - p.peakEnd, 1.0)
        return max(0.0, 1 - smooth(n))
    }

    data class Item(val start: Long, val params: CurveParams, val amplitude: Double, val color: Long = 0) {
        val end: Long get() = start + (params.total * 60_000).toLong()
    }

    fun combined(items: List<Item>, at: Long): Double {
        var sum = 0.0
        for (it in items) sum += intensity(it.params, (at - it.start) / 60_000.0) * max(0.12, it.amplitude)
        return min(1.0, sum)
    }

    fun samples(items: List<Item>, from: Long, to: Long, count: Int = 64): List<Double> {
        if (count < 2 || to <= from) return List(max(count, 1)) { 0.0 }
        val span = (to - from).toDouble()
        return (0 until count).map { i -> combined(items, from + (span * i / (count - 1)).toLong()) }
    }

    /** "pre", "wait", "onset", "peak", "offset", "done". */
    fun phase(p: CurveParams, minutesSince: Double): String = when {
        minutesSince < 0 -> "pre"
        minutesSince < p.onset -> "wait"
        minutesSince < p.peakStart -> "onset"
        minutesSince <= p.peakEnd -> "peak"
        minutesSince < p.total -> "offset"
        else -> "done"
    }

    fun phaseLabel(phase: String): String = when (phase) {
        "pre" -> tl("À venir", "Upcoming")
        "wait" -> tl("Montée attendue", "Waiting for onset")
        "onset" -> tl("Montée", "Come-up")
        "peak" -> tl("Pic", "Peak")
        "offset" -> tl("Redescente", "Offset")
        else -> tl("Terminé", "Done")
    }
}
