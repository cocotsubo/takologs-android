package com.takohelp.takologs.core

import kotlin.math.max
import kotlin.math.min

// Modèle des courbes, identique à l'app iOS 60 (Shared/CurveMath.swift), aligné sur PsychonautWiki Journal :
//   délai    0 → onset           : rien encore
//   montée   onset → peakStart   : l'intensité monte
//   pic      peakStart → peakEnd : plateau
//   descente peakEnd → total     : retour à 0
// C'est une ESTIMATION théorique à partir de durées moyennes : jamais une mesure de concentration.

data class CurveParams(val onset: Double, val peakStart: Double, val peakEnd: Double, val total: Double) {
    /**
     * Prise étalée sur `minutes` (un verre bu de 21 h à 21 h 30) : le pic commence plus tard, la fin recule
     * d'autant, et le plateau se raccourcit (il disparaît si l'intervalle dépasse le pic).
     */
    fun spread(minutes: Double): CurveParams {
        if (minutes <= 0.5) return this
        val ps = peakStart + minutes
        return CurveParams(onset, ps, max(peakEnd, ps), total + minutes)
    }

    companion object {
        /** Part du temps hors délai et hors pic consacrée à la montée (le reste est la descente). */
        private const val COMEUP_SHARE = 0.25

        /** Jalons à partir des fourchettes [min, max] d'une fiche. `peakMin` est la DURÉE du pic. */
        fun from(onsetMin: List<Double>, peakMin: List<Double>, totalMin: List<Double>): CurveParams {
            fun mid(a: List<Double>) = max(if (a.size >= 2) (a[0] + a[1]) / 2 else a.firstOrNull() ?: 0.0, 0.0)
            val total = max(mid(totalMin), 2.0)
            // Délai : au plus 40 % de la durée totale (fiches incohérentes, ex. antidépresseurs).
            val onset = min(mid(onsetMin), total * 0.4)
            val active = total - onset
            // Pic : au plus 70 % du temps actif, pour garder une montée et une descente visibles.
            val peak = min(mid(peakMin), active * 0.7)
            val peakStart = onset + max((active - peak) * COMEUP_SHARE, 0.5)
            val peakEnd = min(peakStart + peak, total - 0.5)
            return CurveParams(onset, peakStart, max(peakEnd, peakStart), total)
        }

        /** Valeurs utilisées quand la substance est inconnue. */
        val fallback = from(listOf(30.0), listOf(90.0), listOf(240.0))
    }
}

object CurveMath {
    fun smooth(x: Double): Double {
        val c = x.coerceIn(0.0, 1.0)
        return c * c * (3 - 2 * c)
    }

    /** Intensité 0…1, `t` minutes après la prise. */
    fun intensity(p: CurveParams, t: Double): Double {
        if (t <= 0 || t >= p.total || t <= p.onset) return 0.0
        if (t < p.peakStart) return smooth((t - p.onset) / max(p.peakStart - p.onset, 0.5))
        if (t <= p.peakEnd) return 1.0
        return max(0.0, 1 - smooth((t - p.peakEnd) / max(p.total - p.peakEnd, 0.5)))
    }

    data class Item(val start: Long, val params: CurveParams, val amplitude: Double, val color: Long = 0) {
        val end: Long get() = start + (params.total * 60_000).toLong()
    }

    /**
     * Les amplitudes sont absolues (palier de dose de la fiche). On ne les étire pas : une dose légère reste basse.
     * On réduit seulement, uniformément, si une prise dépasse `ceiling`.
     */
    fun normalize(amps: List<Double>, ceiling: Double = 0.88): List<Double> {
        val m = amps.maxOrNull() ?: 0.0
        if (m <= ceiling || m <= 0) return amps
        return amps.map { it * ceiling / m }
    }

    /** Valeur cumulée : union « probabiliste » 1 − Π(1 − aᵢ·Iᵢ), pour ne jamais écraser la courbe en plateau. */
    fun combined(items: List<Item>, at: Long): Double {
        var rest = 1.0
        for (it in items) {
            val v = intensity(it.params, (at - it.start) / 60_000.0) * min(max(0.03, it.amplitude), 1.0)
            rest *= 1 - min(v, 0.995)
        }
        return (1 - rest).coerceIn(0.0, 1.0)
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
