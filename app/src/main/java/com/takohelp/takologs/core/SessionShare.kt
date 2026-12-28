package com.takohelp.takologs.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Résumé d'une session envoyé dans TakoApp, au format de l'app iPhone : les dates y sont en secondes
 * depuis le 1er janvier 2001 (format par défaut de Swift).
 */
data class SessionCard(
    val title: String,
    val start: Long,
    val end: Long?,
    val items: List<Item>,
    val location: String = "",
    val feeling: Int? = null,
    /** Code de la session partagée en direct, quand elle l'est aussi. */
    val code: String? = null,
) {
    data class Item(val name: String, val dose: Double?, val unit: String, val route: String, val time: Long, val end: Long? = null) {
        val doseText: String get() = dose?.let { "${fmtNumber(it)} $unit" } ?: ""
    }

    val substances: List<String> get() = items.map { it.name }.distinctBy { it.lowercase() }

    fun toJson(): String = JSONObject().apply {
        put("v", 1); put("title", title); put("start", swift(start)); end?.let { put("end", swift(it)) }
        put("items", JSONArray().also { a ->
            items.forEach { i ->
                a.put(JSONObject().put("name", i.name).put("unit", i.unit).put("route", i.route).put("time", swift(i.time)).apply {
                    i.dose?.let { put("dose", it) }
                    i.end?.let { put("end", swift(it)) }
                })
            }
        })
        put("location", location); feeling?.let { put("feeling", it) }; code?.let { put("code", it) }
    }.toString()

    companion object {
        private const val SWIFT_EPOCH = 978_307_200.0
        private fun swift(ms: Long): Double = ms / 1000.0 - SWIFT_EPOCH
        private fun JSONObject.at(k: String): Long? = if (isNull(k)) null else optDouble(k).takeIf { it.isFinite() }?.let { Math.round((it + SWIFT_EPOCH) * 1000) }
        private fun JSONObject.text(k: String): String = if (isNull(k)) "" else optString(k)

        fun decode(s: String): SessionCard? = runCatching {
            val o = JSONObject(s)
            val a = o.getJSONArray("items")
            SessionCard(
                title = o.getString("title"), start = o.at("start")!!, end = o.at("end"),
                items = (0 until a.length()).map { a.getJSONObject(it) }.map { i ->
                    Item(i.getString("name"), if (i.isNull("dose")) null else i.optDouble("dose").takeIf { it.isFinite() }, i.text("unit"), i.text("route"), i.at("time")!!, i.at("end"))
                },
                location = o.text("location"), feeling = if (o.isNull("feeling")) null else o.optInt("feeling"), code = o.text("code").ifEmpty { null },
            )
        }.getOrNull()

        fun from(e: Experience, includeDoses: Boolean, code: String? = null): SessionCard {
            val ings = e.sortedIngestions
            return SessionCard(
                title = e.title.ifBlank { "Session" }, start = ings.firstOrNull()?.ingestionTime ?: e.experienceDate,
                end = ings.lastOrNull()?.let { it.endTime ?: it.ingestionTime },
                items = ings.map { Item(it.substanceName, if (includeDoses) it.dose else null, it.doseUnit, it.route, it.ingestionTime, it.endTime) },
                location = e.location, feeling = e.feeling, code = code,
            )
        }
    }
}
