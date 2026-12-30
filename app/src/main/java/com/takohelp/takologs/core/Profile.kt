package com.takohelp.takologs.core

import org.json.JSONArray
import org.json.JSONObject

/** Niveau de tolérance déclaré pour une famille de substances. */
enum class ToleranceLevel(private val fr: String, private val en: String) {
    NONE("Aucune", "None"), LOW("Faible", "Low"), MEDIUM("Moyenne", "Medium"), HIGH("Élevée", "High");
    val label: String get() = tl(fr, en)
}

class ToleranceFamily(val id: String, val emoji: String, private val fr: String, private val en: String) {
    val label: String get() = tl(fr, en)

    companion object {
        val all = listOf(
            ToleranceFamily("stimulant", "⚡️", "Stimulants", "Stimulants"), ToleranceFamily("depressant", "🌙", "Sédatifs / dépresseurs", "Sedatives / depressants"),
            ToleranceFamily("dissociative", "🌀", "Dissociatifs", "Dissociatives"), ToleranceFamily("psychedelic", "🍄", "Psychédéliques", "Psychedelics"),
            ToleranceFamily("empathogen", "💗", "Empathogènes", "Empathogens"), ToleranceFamily("opioid", "💤", "Opioïdes", "Opioids"),
            ToleranceFamily("cannabinoid", "🌿", "Cannabinoïdes", "Cannabinoids"), ToleranceFamily("alcohol", "🍷", "Alcool", "Alcohol"),
        )
    }
}

/** Traitements qui changent vraiment les interactions (IMAO, ISRS, lithium…). */
class MedicationFlag(val id: String, private val fr: String, private val en: String) {
    val label: String get() = tl(fr, en)

    companion object {
        val all = listOf(
            MedicationFlag("ssri", "Antidépresseur ISRS / IRSN", "SSRI / SNRI antidepressant"), MedicationFlag("maoi", "IMAO (ou harmala)", "MAOI (or harmala)"),
            MedicationFlag("lithium", "Lithium", "Lithium"), MedicationFlag("tramadol", "Tramadol", "Tramadol"),
            MedicationFlag("benzo", "Benzodiazépines", "Benzodiazepines"), MedicationFlag("stimrx", "Stimulant prescrit (TDAH)", "Prescribed stimulant (ADHD)"),
        )
    }
}

/** Profil de santé, facultatif, gardé sur le téléphone (mêmes champs que l'app iPhone). */
data class UserProfile(
    val weightKg: Double = 0.0, val heightCm: Double = 0.0,
    /** « m », « f » ou « x » (sert au calcul d'alcoolémie). */
    val sex: String = "", val ageRange: String = "",
    val tolerance: Map<String, Int> = emptyMap(), val medications: Set<String> = emptySet(), val notes: String = "",
) {
    fun level(family: String): ToleranceLevel = ToleranceLevel.entries.getOrElse(tolerance[family] ?: 0) { ToleranceLevel.NONE }
    val bmi: Double? get() = if (weightKg > 0 && heightCm > 0) weightKg / ((heightCm / 100) * (heightCm / 100)) else null

    /** Résumé joint aux questions à TakoAI, si l'accès au journal est autorisé. */
    val summary: String get() = buildList {
        if (weightKg > 0) add(tl("Poids : ", "Weight: ") + "${weightKg.toInt()} kg")
        if (heightCm > 0) add(tl("Taille : ", "Height: ") + "${heightCm.toInt()} cm")
        if (sex.isNotEmpty()) add(tl("Sexe : ", "Sex: ") + sex)
        if (ageRange.isNotEmpty()) add(tl("Âge : ", "Age: ") + ageRange)
        ToleranceFamily.all.filter { level(it.id) != ToleranceLevel.NONE }.takeIf { it.isNotEmpty() }?.let { l -> add(tl("Tolérance : ", "Tolerance: ") + l.joinToString(", ") { "${it.label} ${level(it.id).label.lowercase()}" }) }
        MedicationFlag.all.filter { it.id in medications }.takeIf { it.isNotEmpty() }?.let { l -> add(tl("Traitements : ", "Medication: ") + l.joinToString(", ") { it.label }) }
    }.joinToString(" · ")

    /** Conseil lié à la tolérance déclarée pour la famille de la fiche ouverte. */
    fun toleranceHint(category: String): String? = when {
        category == "medication" || category.isEmpty() || category !in tolerance -> null
        level(category) == ToleranceLevel.NONE -> tl("Tu as indiqué ne pas avoir de tolérance à cette famille : commence par la dose légère.", "You said you have no tolerance to this family: start with the light dose.")
        level(category) == ToleranceLevel.HIGH -> tl("Tolérance élevée déclarée : les effets peuvent être plus faibles, mais les risques (cœur, mélanges) ne baissent pas.", "High tolerance declared: effects may be weaker, but risks (heart, mixing) do not go down.")
        else -> null
    }

    /** Avertissements liés aux traitements déclarés pour une substance. */
    fun medicationWarnings(s: Substance?): List<String> = if (s == null) emptyList() else buildList {
        val sero = "serotonin" in s.neurotransmitters || s.category == "empathogen" || s.category == "psychedelic"
        if ("maoi" in medications && (sero || s.category == "stimulant")) add(tl("Tu as déclaré un IMAO : combinaison potentiellement mortelle (syndrome sérotoninergique, crise hypertensive).", "You declared an MAOI: potentially lethal combination (serotonin syndrome, hypertensive crisis)."))
        if ("ssri" in medications && s.category == "empathogen") add(tl("ISRS déclaré : l’effet est souvent fortement atténué — ne pas compenser en augmentant la dose.", "SSRI declared: the effect is often strongly blunted — do not compensate by raising the dose."))
        if ("lithium" in medications && s.category == "psychedelic") add(tl("Lithium + psychédélique : risque de convulsions rapporté. À éviter.", "Lithium + psychedelic: seizure risk reported. Avoid."))
        if ("tramadol" in medications && (sero || s.category == "stimulant")) add(tl("Tramadol déclaré : baisse du seuil de convulsion et risque sérotoninergique.", "Tramadol declared: lowers seizure threshold and adds serotonin risk."))
        if ("benzo" in medications && (s.category == "depressant" || s.category == "opioid")) add(tl("Benzodiazépines déclarées : dépression respiratoire cumulée avec cette substance.", "Benzodiazepines declared: combined respiratory depression with this substance."))
    }

    fun toJson(): JSONObject = JSONObject().put("weightKg", weightKg).put("heightCm", heightCm).put("sex", sex).put("ageRange", ageRange)
        .put("tolerance", JSONObject(tolerance)).put("medications", JSONArray(medications.toList())).put("notes", notes)

    companion object {
        /** Tranches de l'app iPhone ; vide = non précisé. */
        val ages = listOf("", "18-24", "25-34", "35-49", "50+")
        fun from(o: JSONObject) = UserProfile(
            o.dbl("weightKg") ?: 0.0, o.dbl("heightCm") ?: 0.0, o.str("sex") ?: "", o.str("ageRange") ?: "",
            o.optJSONObject("tolerance")?.let { t -> t.keys().asSequence().associateWith { t.optInt(it) } } ?: emptyMap(),
            o.optJSONArray("medications").strings().toSet(), o.str("notes") ?: "",
        )
    }
}
