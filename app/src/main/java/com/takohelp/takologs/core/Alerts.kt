package com.takohelp.takologs.core

import org.json.JSONObject

/** Notifications d'une session, dans l'ordre de la page de réglages. `urgent` : sécurité, affichée en priorité si l'option est active. */
enum class NotifyKind(val id: String, val urgent: Boolean = false, val on: Boolean = true) {
    ONSET("onset"), PEAK("peak"), OFFSET("offset"), CARE("care"), HYDRATE("hydrate"), IDLE("idle"), MIX("mix", true), LAB("lab", true), DRIVE("drive", true),
    REST("rest"), SITTER("sitter", true), REDOSE("redose", true), NOTES("notes", on = false), CHECKIN("checkin"), UPDATE("update"), STORY("story"), TESTING("testing"), MUSIC("music");

    val label: String get() = tk("notify.pref" + id.replaceFirstChar { it.uppercase() })
}

/** Réglages des notifications, mêmes valeurs par défaut que sur iPhone. */
data class Alerts(
    /** Notifications de phase : montée, pic, descente et rappels pendant la session. */
    val phases: Boolean = false,
    /** Choix de l'utilisateur ; absent = valeur d'origine. */
    val chosen: Map<String, Boolean> = emptyMap(),
    /** Minutes entre deux rappels de note. */
    val notesEvery: Int = 60,
    /** « Comment ça va ? » le lendemain d'une session. */
    val followUp: Boolean = true,
    val dailyTip: Boolean = false,
    val tipHour: Int = 11,
    /** Bilan du dimanche soir. */
    val weeklyRecap: Boolean = true,
    /** Accompagnement craving en soirée. */
    val cravingSupport: Boolean = false,
    val cravingHour: Int = 20,
    val toleranceBack: Boolean = true,
    val pharmacyReminders: Boolean = true,
) {
    fun isOn(k: NotifyKind): Boolean = chosen[k.id] ?: k.on

    fun toJson(): JSONObject = JSONObject().put("phases", phases).put("chosen", JSONObject(chosen)).put("notesEvery", notesEvery).put("followUp", followUp)
        .put("dailyTip", dailyTip).put("tipHour", tipHour).put("weeklyRecap", weeklyRecap).put("cravingSupport", cravingSupport).put("cravingHour", cravingHour)
        .put("toleranceBack", toleranceBack).put("pharmacyReminders", pharmacyReminders)

    companion object {
        fun from(o: JSONObject): Alerts = Alerts().let { d ->
            Alerts(
                o.optBoolean("phases", d.phases), o.optJSONObject("chosen")?.let { c -> c.keys().asSequence().associateWith { c.optBoolean(it) } }.orEmpty(), o.optInt("notesEvery", d.notesEvery),
                o.optBoolean("followUp", d.followUp), o.optBoolean("dailyTip", d.dailyTip), o.optInt("tipHour", d.tipHour), o.optBoolean("weeklyRecap", d.weeklyRecap),
                o.optBoolean("cravingSupport", d.cravingSupport), o.optInt("cravingHour", d.cravingHour), o.optBoolean("toleranceBack", d.toleranceBack), o.optBoolean("pharmacyReminders", d.pharmacyReminders),
            )
        }
    }
}
