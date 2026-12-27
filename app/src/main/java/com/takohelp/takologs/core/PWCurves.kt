package com.takohelp.takologs.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

/**
 * Une courbe propre à chaque substance, par voie (assets/pw-durations.json, identique à l'app iOS 60).
 * Source : api.psychonautwiki.org, contenu sous licence CC BY-SA 4.0.
 * Les fiches absentes de PsychonautWiki gardent leurs durées d'origine.
 */
object PWCurves {
    data class Phases(
        val onset: List<Double>?, val comeup: List<Double>?, val peak: List<Double>?,
        val offset: List<Double>?, val total: List<Double>?, val after: List<Double>?,
    )
    data class Entry(val name: String, val url: String?, val roas: Map<String, Phases>)

    const val ATTRIBUTION = "PsychonautWiki · CC BY-SA 4.0"

    @Volatile var table: Map<String, Entry> = emptyMap(); private set

    fun load(json: String) {
        val subs = JSONObject(json).optJSONObject("substances") ?: return
        fun nums(a: JSONArray?): List<Double>? = a?.let { l -> (0 until l.length()).map { l.optDouble(it, 0.0) } }
        table = subs.keys().asSequence().associateWith { slug ->
            val e = subs.getJSONObject(slug)
            val roas = e.optJSONObject("roas")
            Entry(
                e.optString("pw"), e.str("url"),
                roas?.keys()?.asSequence()?.associateWith { r ->
                    val ph = roas.getJSONObject(r)
                    Phases(
                        nums(ph.optJSONArray("onset")), nums(ph.optJSONArray("comeup")), nums(ph.optJSONArray("peak")),
                        nums(ph.optJSONArray("offset")), nums(ph.optJSONArray("total")), nums(ph.optJSONArray("after")),
                    )
                } ?: emptyMap(),
            )
        }
    }

    /** Voies voisines quand la voie exacte n'est pas documentée. */
    private val neighbours = mapOf(
        "Fumée" to listOf("Vaporisée", "Inhalée"), "Vaporisée" to listOf("Fumée", "Inhalée"), "Inhalée" to listOf("Vaporisée", "Fumée"),
        "Sublinguale" to listOf("Buccale"), "Buccale" to listOf("Sublinguale"),
        "Intramusculaire" to listOf("Sous-cutanée"), "Sous-cutanée" to listOf("Intramusculaire"),
    )
    private val preferred = listOf(
        "Orale", "Insufflée", "Fumée", "Vaporisée", "Sublinguale", "Inhalée",
        "Buccale", "Intraveineuse", "Intramusculaire", "Rectale", "Transdermique",
    )

    private fun mid(a: List<Double>?): Double? {
        val first = a?.firstOrNull() ?: return null
        return if (a.size >= 2) (first + a[1]) / 2 else first
    }

    fun params(ph: Phases): CurveParams? {
        val on = mid(ph.onset); val cu = mid(ph.comeup); val pk = mid(ph.peak); val off = mid(ph.offset)
        if (on != null && cu != null && pk != null && off != null) {
            val onset = max(on, 0.0)
            val peakStart = onset + max(cu, 0.5)
            val peakEnd = peakStart + max(pk, 0.5)
            return CurveParams(onset, peakStart, peakEnd, peakEnd + max(off, 0.5))
        }
        if (!ph.total.isNullOrEmpty()) return CurveParams.from(ph.onset ?: listOf(0.0), ph.peak ?: emptyList(), ph.total)
        return null
    }

    fun defaultRoute(e: Entry, hint: String?): String? = when {
        e.roas.isEmpty() -> null
        hint != null && hint in e.roas -> hint
        else -> preferred.firstOrNull { it in e.roas } ?: e.roas.keys.minOrNull()
    }

    /** Phases documentées : voie exacte, puis voisine, puis voie par défaut. */
    fun phases(slug: String, route: String?, hint: String? = null): Pair<String, Phases>? {
        val e = table[slug]?.takeIf { it.roas.isNotEmpty() } ?: return null
        if (route != null) {
            val r = Route.normalize(route)
            e.roas[r]?.let { return r to it }
            for (n in neighbours[r].orEmpty()) e.roas[n]?.let { return n to it }
        }
        val d = defaultRoute(e, hint) ?: return null
        return e.roas[d]?.let { d to it }
    }

    fun curve(slug: String, route: String?, hint: String? = null): CurveParams? =
        phases(slug, route, hint)?.let { params(it.second) }
}

/** Courbe pour une voie : durées PsychonautWiki de la voie si elles existent, sinon celles de la fiche. */
fun Substance.curveFor(route: String?): CurveParams =
    PWCurves.curve(slug, route, doses.firstOrNull()?.let { Route.normalize(it.route) }) ?: CurveParams.from(onsetMin, peakMin, totalMin)

/** Voies documentées sur PsychonautWiki pour cette fiche. */
val Substance.pwRoutes: List<String>
    get() = PWCurves.table[slug]?.roas?.keys?.sortedBy { r -> Route.all.indexOf(r).let { if (it < 0) 99 else it } }.orEmpty()

/** Durée de la prise en minutes (0 = prise ponctuelle). */
val Ingestion.spreadMinutes: Double get() = endTime?.let { max(0.0, (it - ingestionTime) / 60_000.0) } ?: 0.0

/** Jalons propres à la substance, à la voie et à la durée de la prise. */
fun Ingestion.curveParams(s: Substance?): CurveParams = (s?.curveFor(route) ?: CurveParams.fallback).spread(spreadMinutes)
