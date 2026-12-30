package com.takohelp.takologs.core

import android.content.Context
import kotlin.math.ceil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Une substance d'une association, avec sa dose habituelle. */
data class ComboPart(val substance: String, val dose: Double?, val unit: String, val route: String, val id: String = newId()) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("substance", substance).put("unit", unit).put("route", route).apply { dose?.let { put("dose", it) } }
    companion object { fun from(o: JSONObject) = ComboPart(o.optString("substance"), o.dbl("dose"), o.optString("unit"), o.optString("route"), o.optString("id").ifEmpty { newId() }) }
}

/** Association de substances ajoutées ensemble (joint THC + tabac…). */
data class SubstanceCombo(val name: String, val emoji: String, val parts: List<ComboPart>, val id: String = newId(), val builtIn: Boolean = false) {
    val summary: String get() = parts.joinToString(" + ") { it.substance }
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("emoji", emoji).put("parts", JSONArray(parts.map { it.toJson() }))
    companion object { fun from(o: JSONObject) = SubstanceCombo(o.optString("name"), o.optString("emoji"), o.optJSONArray("parts").mapObjects { ComboPart.from(it) }, o.optString("id").ifEmpty { newId() }) }
}

/** Associations créées par la personne, plus celles de l'app ; appareil de vape habituel. Rien n'est envoyé. */
class ComboStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("takologs-combos", Context.MODE_PRIVATE)
    private val _custom = MutableStateFlow(runCatching { JSONArray(sp.getString("custom", "[]")).mapObjects { SubstanceCombo.from(it) } }.getOrDefault(emptyList()))
    val custom: StateFlow<List<SubstanceCombo>> = _custom

    private fun save(l: List<SubstanceCombo>) { _custom.value = l; sp.edit().putString("custom", JSONArray(l.map { it.toJson() }).toString()).apply() }
    fun upsert(c: SubstanceCombo) = save(_custom.value.let { l -> if (l.any { it.id == c.id }) l.map { if (it.id == c.id) c else it } else listOf(c) + l })
    fun delete(id: String) = save(_custom.value.filterNot { it.id == id })
    fun find(id: String): SubstanceCombo? = (_custom.value + presets).firstOrNull { it.id == id }

    var device: VapeDevice
        get() = VapeDevice.entries.firstOrNull { it.id == sp.getString("device", "") } ?: VapeDevice.POD
        set(v) { sp.edit().putString("device", v.id).apply() }
    var strength: Double
        get() = sp.getFloat("strength", 20f).toDouble()
        set(v) { sp.edit().putFloat("strength", v.toFloat()).apply() }

    companion object {
        val presets: List<SubstanceCombo> get() {
            val tobacco = ComboPart("Nicotine", 1.0, "mg", "Fumée")
            fun preset(id: String, name: String, emoji: String, vararg parts: ComboPart) = SubstanceCombo(name, emoji, parts.toList(), "preset-$id", true)
            return listOf(
                preset("joint-thc", tl("Joint THC + tabac", "THC + tobacco joint"), "🌿", ComboPart("Cannabis", 0.25, "g", "Fumée"), tobacco),
                preset("joint-cbd", tl("Joint CBD + tabac", "CBD + tobacco joint"), "🍃", ComboPart("CBD", 25.0, "mg", "Fumée"), tobacco),
                preset("joint-mix", tl("Joint THC + CBD + tabac", "THC + CBD + tobacco joint"), "🌱", ComboPart("Cannabis", 0.15, "g", "Fumée"), ComboPart("CBD", 15.0, "mg", "Fumée"), tobacco),
                preset("joint-pure", tl("Joint sans tabac", "Tobacco-free joint"), "🌾", ComboPart("Cannabis", 0.3, "g", "Fumée")),
            )
        }
    }
}

enum class VapeDevice(val id: String, private val fr: String, private val en: String, val mlPerPuff: Double, val strength: Double) {
    POD("pod", "Pod / sels de nicotine", "Pod / nic salts", 0.006, 20.0),
    MTL("mtl", "Inhalation indirecte (MTL)", "Mouth-to-lung (MTL)", 0.008, 6.0),
    DTL("dtl", "Inhalation directe (DTL)", "Direct-to-lung (DTL)", 0.025, 3.0),
    PUFF("puff", "Puff jetable", "Disposable puff", 0.006, 20.0);

    val label get() = tl(fr, en)
}

/**
 * Nicotine inhalée en vapotant. 60 % de la nicotine vaporisée passe dans le sang ; une cigarette en apporte environ 1,2 mg.
 * La prise est répartie en une à douze parts sur la durée, pour que la courbe suive la séance.
 */
data class Vape(val device: VapeDevice, val strength: Double, val minutes: Int, val puffs: Int) {
    val ml: Double get() = puffs * device.mlPerPuff
    val mg: Double get() = ml * strength * 0.6
    val cigarettes: Double get() = mg / 1.2
    val chunks: Int get() = ceil(minutes / 5.0).toInt().coerceIn(1, 12)

    fun ingestions(end: Long, s: Substance?): List<Ingestion> {
        val step = minutes * 60_000.0 / chunks
        val tag = newId().take(6)
        val note = "💨 Vape #$tag · $puffs " + tl("bouffées", "puffs") + " · ${fmtNumber(strength)} mg/ml · $minutes min"
        return (0 until chunks).map { k ->
            Ingestion(substanceName = s?.name ?: "Nicotine", slug = s?.slug, route = "Inhalée", dose = Math.round(mg / chunks * 100) / 100.0, doseUnit = "mg",
                ingestionTime = end - minutes * 60_000L + (step * (k + 0.5)).toLong(), notes = note)
        }
    }

    companion object { const val PUFFS_PER_MINUTE = 2 }
}

/** Séance de vape d'où vient la prise ; null pour les autres. */
val Ingestion.vapeTag: String? get() = notes.substringAfter("💨 Vape #", "").take(6).ifEmpty { null }
