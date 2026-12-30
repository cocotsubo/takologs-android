package com.takohelp.takologs.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min

// Catalogue des fiches (mêmes données que l'app iOS : assets/substances.json, issues du site).

data class DoseRange(
    val route: String,
    val threshold: Double,
    val light: Double,
    val common: Double,
    val strong: Double,
    val heavy: Double,
    val unit: String,
)

data class Substance(
    val slug: String,
    val name: String,
    val aliases: List<String>,
    val category: String,
    val chemicalClass: String,
    val psychoactiveClass: String,
    val summary: String,
    val doses: List<DoseRange>,
    val onsetMin: List<Double>,
    val peakMin: List<Double>,
    val totalMin: List<Double>,
    val afterMin: List<Double>,
    val effectsPositive: List<String>,
    val effectsNeutral: List<String>,
    val effectsNegative: List<String>,
    val interactionsDangerous: List<String>,
    val interactionsCaution: List<String>,
    val harmPhysical: Double,
    val harmDependence: Double,
    val harmSocial: Double,
    val riskNotes: List<String>,
    val color: String?,
    val emoji: String?,
    val en: JSONObject?,
    val neurotransmitters: List<String> = emptyList(),
) {
    /** Moyenne des trois scores de dommages, 0 à 100. */
    val harmAverage: Double get() = (harmPhysical + harmDependence + harmSocial) / 3
    val curve: CurveParams get() = curveFor(null)
    val isCustom: Boolean get() = slug.startsWith("custom-")

    private fun enStr(k: String) = if (!L10n.isFrench) en?.str(k) else null
    private fun enList(k: String) = if (!L10n.isFrench) en?.optJSONArray(k)?.strings() else null
    private fun enEffects(k: String) = if (!L10n.isFrench) en?.optJSONObject("effects")?.optJSONArray(k)?.strings() else null

    val displayName: String get() = enStr("name") ?: name
    val displayAliases: List<String> get() = enList("aliases") ?: aliases
    val displaySummary: String get() = enStr("summary") ?: summary
    val displayClass: String get() = enStr("psychoactiveClass") ?: psychoactiveClass
    val displayChem: String get() = enStr("chemicalClass") ?: chemicalClass
    val displayRisks: List<String> get() = enList("riskNotes") ?: riskNotes
    val displayPositive: List<String> get() = enEffects("positive") ?: effectsPositive
    val displayNeutral: List<String> get() = enEffects("neutral") ?: effectsNeutral
    val displayNegative: List<String> get() = enEffects("negative") ?: effectsNegative

    companion object {
        fun from(o: JSONObject): Substance {
            val d = o.optJSONObject("duration")
            fun nums(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optDouble(it, 0.0) }
            val eff = o.optJSONObject("effects")
            val inter = o.optJSONObject("interactions")
            val harm = o.optJSONObject("harm")
            return Substance(
                slug = o.optString("slug"),
                name = o.optString("name"),
                aliases = o.optJSONArray("aliases").strings(),
                category = o.optString("category", "misc"),
                chemicalClass = o.optString("chemicalClass"),
                psychoactiveClass = o.optString("psychoactiveClass"),
                summary = o.optString("summary"),
                doses = o.optJSONArray("doses").mapObjects {
                    DoseRange(
                        it.str("route") ?: "Orale", it.dbl("threshold") ?: 0.0, it.dbl("light") ?: 0.0,
                        it.dbl("common") ?: 0.0, it.dbl("strong") ?: 0.0, it.dbl("heavy") ?: 0.0, it.str("unit") ?: "mg",
                    )
                },
                onsetMin = nums(d?.optJSONArray("onsetMin")),
                peakMin = nums(d?.optJSONArray("peakMin")),
                totalMin = nums(d?.optJSONArray("totalMin")),
                afterMin = nums(d?.optJSONArray("afterMin")),
                effectsPositive = eff?.optJSONArray("positive").strings(),
                effectsNeutral = eff?.optJSONArray("neutral").strings(),
                effectsNegative = eff?.optJSONArray("negative").strings(),
                interactionsDangerous = inter?.optJSONArray("dangerous").strings(),
                interactionsCaution = inter?.optJSONArray("caution").strings(),
                harmPhysical = harm?.dbl("physical") ?: 0.0,
                harmDependence = harm?.dbl("dependence") ?: 0.0,
                harmSocial = harm?.dbl("social") ?: 0.0,
                riskNotes = o.optJSONArray("riskNotes").strings(),
                color = o.str("color"),
                emoji = o.str("emoji"),
                en = o.optJSONObject("en"),
                neurotransmitters = o.optJSONArray("neurotransmitters").strings(),
            )
        }
    }
}

data class CategoryInfo(val label: String, val color: String, val emoji: String)

/** Substance créée par l'utilisateur (même champs que l'app iOS). Rien n'est vérifié par TakoLogs. */
data class CustomSubstance(
    val id: String = newId(),
    val name: String = "",
    val aliases: String = "",
    val emoji: String = "🧪",
    val color: String = "#9a7a4a",
    val category: String = "misc",
    val description: String = "",
    val route: String = "Orale",
    val unit: String = "mg",
    val threshold: Double = 0.0,
    val light: Double = 0.0,
    val common: Double = 0.0,
    val strong: Double = 0.0,
    val heavy: Double = 0.0,
    val onsetMin: Double = 30.0,
    val peakMin: Double = 90.0,
    val totalMin: Double = 240.0,
    val notes: String = "",
) {
    val slug: String get() = "custom-" + id.lowercase()

    fun toSubstance(): Substance {
        val hasDoses = threshold + light + common + strong + heavy > 0
        val peakStart = maxOf(onsetMin + 1, peakMin)
        val total = maxOf(peakStart + 1, totalMin)
        return Substance(
            slug = slug, name = name.trim(),
            aliases = aliases.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            category = category, chemicalClass = "", psychoactiveClass = tl("Substance personnalisée", "Custom substance"),
            summary = description.ifEmpty {
                tl("Substance créée par toi. Les doses et durées sont celles que tu as saisies.", "Substance you created. Doses and durations are the ones you entered.")
            },
            doses = if (hasDoses) listOf(DoseRange(route, threshold, light, common, strong, heavy, unit)) else emptyList(),
            onsetMin = listOf(onsetMin, onsetMin), peakMin = listOf(peakStart, peakStart), totalMin = listOf(total, total), afterMin = emptyList(),
            effectsPositive = emptyList(), effectsNeutral = emptyList(), effectsNegative = emptyList(),
            interactionsDangerous = emptyList(), interactionsCaution = emptyList(),
            harmPhysical = 0.0, harmDependence = 0.0, harmSocial = 0.0,
            riskNotes = if (notes.isEmpty()) emptyList() else listOf(notes),
            color = color, emoji = emoji, en = null,
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("aliases", aliases); put("emoji", emoji); put("color", color)
        put("category", category); put("description", description); put("route", route); put("unit", unit)
        put("threshold", threshold); put("light", light); put("common", common); put("strong", strong); put("heavy", heavy)
        put("onsetMin", onsetMin); put("peakMin", peakMin); put("totalMin", totalMin); put("notes", notes)
    }

    companion object {
        fun from(o: JSONObject) = CustomSubstance(
            id = o.str("id") ?: newId(), name = o.str("name") ?: "", aliases = o.str("aliases") ?: "",
            emoji = o.str("emoji") ?: "🧪", color = o.str("color") ?: "#9a7a4a", category = o.str("category") ?: "misc",
            description = o.str("description") ?: "", route = o.str("route") ?: "Orale", unit = o.str("unit") ?: "mg",
            threshold = o.dbl("threshold") ?: 0.0, light = o.dbl("light") ?: 0.0, common = o.dbl("common") ?: 0.0,
            strong = o.dbl("strong") ?: 0.0, heavy = o.dbl("heavy") ?: 0.0,
            onsetMin = o.dbl("onsetMin") ?: 30.0, peakMin = o.dbl("peakMin") ?: 90.0, totalMin = o.dbl("totalMin") ?: 240.0,
            notes = o.str("notes") ?: "",
        )
    }
}

enum class DoseLevel(val fr: String, val en: String, val color: Long) {
    THRESHOLD("Seuil", "Threshold", 0xFF8A8A7A),
    LIGHT("Léger", "Light", 0xFF3D8A5E),
    COMMON("Commun", "Common", 0xFF4F80C9),
    STRONG("Fort", "Strong", 0xFFC9992E),
    HEAVY("Lourd", "Heavy", 0xFFC94F4F);

    val label: String get() = tl(fr, en)
}

object Route {
    val all = listOf(
        "Orale", "Insufflée", "Fumée", "Vaporisée", "Inhalée", "Sublinguale", "Buccale",
        "Intraveineuse", "Intramusculaire", "Sous-cutanée", "Rectale", "Transdermique",
    )
    private val en = mapOf(
        "Orale" to "Oral", "Insufflée" to "Insufflated", "Fumée" to "Smoked", "Vaporisée" to "Vaporized",
        "Inhalée" to "Inhaled", "Sublinguale" to "Sublingual", "Buccale" to "Buccal", "Intraveineuse" to "Intravenous",
        "Intramusculaire" to "Intramuscular", "Sous-cutanée" to "Subcutaneous", "Rectale" to "Rectal", "Transdermique" to "Transdermal",
    )
    private val alias = mapOf(
        "oral" to "Orale", "orale" to "Orale", "po" to "Orale",
        "insufflated" to "Insufflée", "insufflee" to "Insufflée", "intranasale" to "Insufflée", "nasal" to "Insufflée",
        "snort" to "Insufflée", "snorted" to "Insufflée", "smoked" to "Fumée", "fumee" to "Fumée", "smoke" to "Fumée",
        "vaporized" to "Vaporisée", "vaporised" to "Vaporisée", "vaporisee" to "Vaporisée", "vaped" to "Vaporisée",
        "inhaled" to "Inhalée", "inhalee" to "Inhalée", "inhalation" to "Inhalée", "sublingual" to "Sublinguale",
        "buccal" to "Buccale", "intravenous" to "Intraveineuse", "iv" to "Intraveineuse", "intramuscular" to "Intramusculaire",
        "im" to "Intramusculaire", "subcutaneous" to "Sous-cutanée", "sc" to "Sous-cutanée", "rectal" to "Rectale",
        "boof" to "Rectale", "transdermal" to "Transdermique", "patch" to "Transdermique",
    )

    private fun key(s: String) = norm(s).filter { it in 'a'..'z' || it in '0'..'9' || it == '.' }

    fun normalize(raw: String, fallback: String = "Orale"): String {
        val k = key(raw)
        if (k.isEmpty()) return fallback
        alias[k]?.let { return it }
        if (k.startsWith("iv") || k.contains("intraven")) return "Intraveineuse"
        if (k.contains("intramusc")) return "Intramusculaire"
        if (k.contains("insuffl") || k.contains("intranas")) return "Insufflée"
        all.firstOrNull { key(it) == k }?.let { return it }
        all.firstOrNull { k.startsWith(key(it)) }?.let { return it }
        return fallback
    }

    fun label(route: String): String = if (L10n.isFrench) route else en[route] ?: route
}

class Catalog(private val context: Context) {
    @Volatile var substances: List<Substance> = emptyList(); private set
    @Volatile var categories: Map<String, CategoryInfo> = emptyMap(); private set
    @Volatile var custom: List<CustomSubstance> = emptyList(); private set
    @Volatile var isLoaded = false; private set

    private var base: List<Substance> = emptyList()
    private var bySlug: Map<String, Substance> = emptyMap()
    private var byNorm: Map<String, Substance> = emptyMap()
    private val customFile get() = File(context.filesDir, "custom-substances.json")

    companion object {
        val categoryOrder = listOf(
            "psychedelic", "empathogen", "stimulant", "cannabinoid", "dissociative",
            "depressant", "opioid", "deliriant", "nootropic", "medication", "misc",
        )
        private val ultraPotent = listOf(
            "nitazene", "fentanyl", "carfentanil", "isotonitazene", "metonitazene", "protonitazene",
            "etonitazene", "u-47700", "sufentanil", "remifentanil",
        )
    }

    @Synchronized
    fun load() {
        if (isLoaded) return
        val text = context.assets.open("substances.json").bufferedReader().use { it.readText() }
        val arr = JSONArray(text)
        base = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(Substance::from) }
        val cats = JSONObject(context.assets.open("categories.json").bufferedReader().use { it.readText() })
        categories = cats.keys().asSequence().associateWith { k ->
            val c = cats.getJSONObject(k)
            CategoryInfo(c.optString("label"), c.optString("color", "#a87c45"), c.optString("emoji", "•"))
        }
        PWCurves.load(context.assets.open("pw-durations.json").bufferedReader().use { it.readText() })
        custom = runCatching {
            JSONArray(customFile.readText()).mapObjects { CustomSubstance.from(it) }
        }.getOrDefault(emptyList())
        rebuild()
        keys() // préparé ici, hors du fil principal
        isLoaded = true
    }

    /** Les substances personnalisées passent AVANT les fiches du site pour un même nom. */
    private fun rebuild() {
        substances = custom.filter { it.name.isNotBlank() }.map { it.toSubstance() } + base
        bySlug = substances.associateBy { it.slug }
        val map = HashMap<String, Substance>()
        for (s in substances) {
            val names = listOf(s.name) + s.aliases + listOfNotNull(s.en?.str("name")) + (s.en?.optJSONArray("aliases").strings())
            for (n in names) {
                val k = norm(n)
                if (k.isNotEmpty()) map.putIfAbsent(k, s)
            }
        }
        byNorm = map
    }

    fun saveCustom(list: List<CustomSubstance>) {
        custom = list
        customFile.writeText(JSONArray().also { a -> list.forEach { a.put(it.toJson()) } }.toString())
        rebuild()
    }

    fun substance(slug: String?): Substance? = slug?.let { bySlug[it] }

    fun find(name: String): Substance? {
        val k = norm(name)
        if (k.isEmpty()) return null
        return byNorm[k] ?: bySlug[k]
    }

    fun categoryLabel(key: String): String {
        if (L10n.isFrench) return categories[key]?.label ?: key
        return when (key) {
            "psychedelic" -> "Psychedelic"; "stimulant" -> "Stimulant"; "depressant" -> "Depressant"
            "dissociative" -> "Dissociative"; "opioid" -> "Opioid"; "cannabinoid" -> "Cannabinoid"
            "empathogen" -> "Empathogen"; "deliriant" -> "Deliriant"; "nootropic" -> "Nootropic"
            "medication" -> "Medication"; else -> "Misc"
        }
    }
    fun categoryColor(key: String): String = categories[key]?.color ?: "#a87c45"
    fun categoryEmoji(key: String): String = categories[key]?.emoji ?: "•"

    // --- Recherche (scores identiques au site) ---

    /** Textes d'une fiche déjà normalisés : la recherche se relance à chaque lettre tapée. */
    private class Keys(val s: Substance, val names: List<String>, val aliases: List<String>, val extra: String)
    private class Index(val source: List<Substance>, val french: Boolean, val keys: List<Keys>)
    @Volatile private var index: Index? = null

    private fun keys(): List<Keys> {
        val l = substances; val fr = L10n.isFrench
        index?.let { if (it.source === l && it.french == fr) return it.keys }
        val k = l.map { s ->
            Keys(s, listOf(norm(s.name), norm(s.en?.str("name") ?: "")), (s.aliases + s.en?.optJSONArray("aliases").strings()).map(::norm),
                norm(listOf(s.chemicalClass, s.psychoactiveClass, categoryLabel(s.category), s.displayClass).joinToString(" ")))
        }
        index = Index(l, fr, k)
        return k
    }

    private fun score(k: Keys, q: String): Int = when {
        q in k.names -> 0
        k.names.any { it.isNotEmpty() && it.startsWith(q) } -> 1
        q in k.aliases -> 2
        k.names.any { it.isNotEmpty() && it.contains(q) } -> 3
        k.aliases.any { it.startsWith(q) } -> 4
        k.aliases.any { it.contains(q) } -> 5
        k.extra.contains(q) -> 6
        else -> -1
    }

    fun search(query: String, category: String? = null, limit: Int? = null): List<Substance> {
        val q = norm(query)
        var list = if (q.isEmpty()) substances else keys().mapNotNull { k ->
            val sc = score(k, q); if (sc >= 0) k.s to sc else null
        }.sortedBy { it.second }.map { it.first }
        if (category != null) list = list.filter { it.category == category }
        return if (limit != null) list.take(limit) else list
    }

    // --- Doses ---

    fun doseRange(s: Substance?, route: String, unit: String?): DoseRange? {
        if (s == null || s.doses.isEmpty()) return null
        val r = Route.normalize(route)
        // À voie égale, on préfère une fourchette dont l'unité est la même OU convertible (mg ↔ g ↔ µg).
        fun compatible(d: DoseRange) = unit == null || convert(1.0, unit, d.unit) != null
        return s.doses.firstOrNull { Route.normalize(it.route) == r && it.unit == unit }
            ?: s.doses.firstOrNull { Route.normalize(it.route) == r && compatible(it) }
            ?: s.doses.firstOrNull { Route.normalize(it.route) == r }
            ?: s.doses.firstOrNull { it.unit == unit }
            ?: s.doses.firstOrNull(::compatible)
            ?: s.doses.first()
    }

    /** Facteur vers le mg pour les unités de masse ; null pour les autres (verre, mL, bouffée…). */
    private fun massFactor(unit: String): Double? = when (unit.trim().lowercase()) {
        "µg", "μg", "ug", "mcg", "microgramme", "microgrammes" -> 0.001
        "mg", "milligramme", "milligrammes" -> 1.0
        "g", "gramme", "grammes" -> 1000.0
        "kg" -> 1_000_000.0
        else -> null
    }

    /** Dose convertie d'une unité à l'autre ; null si ce n'est pas possible. */
    fun convert(dose: Double, from: String, to: String): Double? {
        val a = from.trim().lowercase()
        val b = to.trim().lowercase()
        if (a == b || a.isEmpty() || b.isEmpty()) return dose
        return dose * (massFactor(a) ?: return null) / (massFactor(b) ?: return null)
    }

    fun doseLevel(s: Substance?, dose: Double?, unit: String, route: String): DoseLevel? {
        if (dose == null || dose <= 0) return null
        val r = doseRange(s, route, unit) ?: return null
        val dose = convert(dose, unit, r.unit) ?: return null
        return when {
            r.heavy > 0 && dose >= r.heavy -> DoseLevel.HEAVY
            r.strong > 0 && dose >= r.strong -> DoseLevel.STRONG
            r.common > 0 && dose >= r.common -> DoseLevel.COMMON
            r.light > 0 && dose >= r.light -> DoseLevel.LIGHT
            dose >= r.threshold -> DoseLevel.THRESHOLD
            else -> null
        }
    }

    /** Intensité ressentie typique d'une classe à palier égal : rend les courbes comparables entre elles. */
    private fun perceivedWeight(s: Substance?): Double = when (s?.category) {
        "psychedelic", "dissociative", "empathogen", "deliriant", "stimulant" -> 1.0
        "opioid" -> 0.92
        "cannabinoid" -> 0.85
        "depressant" -> 0.78
        "medication" -> 0.65
        "nootropic" -> 0.45
        else -> 0.75
    }

    /**
     * Amplitude d'une prise, 0…~1,2, sur une échelle absolue (comme iOS) : la dose, convertie dans l'unité de la
     * fiche, est placée entre les paliers seuil 12 % · léger 30 % · commun 55 % · fort 80 % · lourd 100 %.
     */
    fun amplitude(s: Substance?, dose: Double?, unit: String, route: String): Double {
        val unknown = 0.45 * perceivedWeight(s)
        if (dose == null || dose <= 0) return unknown
        val r = doseRange(s, route, unit) ?: return unknown
        val d = convert(dose, unit, r.unit) ?: return unknown
        val pts = mutableListOf<Pair<Double, Double>>()
        for (m in listOf(r.threshold to 0.12, r.light to 0.30, r.common to 0.55, r.strong to 0.80, r.heavy to 1.0)) {
            if (m.first > 0 && m.first > (pts.lastOrNull()?.first ?: 0.0)) pts.add(m)
        }
        val first = pts.firstOrNull() ?: return unknown
        val last = pts.last()
        val level = when {
            d <= first.first -> first.second * d / first.first
            d >= last.first -> min(1.25, last.second + 0.2 * log2(d / last.first))
            else -> {
                val i = pts.indexOfLast { d >= it.first }
                val (a, b) = pts[i] to pts[i + 1]
                a.second + ln(d / a.first) / ln(b.first / a.first) * (b.second - a.second)
            }
        }
        return max(0.03, level * perceivedWeight(s))
    }

    fun curveFor(name: String): CurveParams = find(name)?.curve ?: CurveParams.fallback

    // --- Interactions (listes des fiches ; jamais une garantie qu'un mélange est sûr) ---

    enum class Level { DANGEROUS, CAUTION }
    data class Interaction(val a: String, val b: String, val level: Level, val note: String)

    /** Naloxone, naltrexone, nalméfène : ils bloquent les opioïdes, ils n'en sont pas. */
    private fun isAntagonist(s: Substance): Boolean = "antagoniste opioid" in norm(s.chemicalClass)
    /** Opioïdes et associations qui en contiennent (Codoliprane, Izalgi…). */
    private fun isOpioid(s: Substance): Boolean = !isAntagonist(s) &&
        (s.category == "opioid" || (s.category == "medication" && "opioid" in norm(s.psychoactiveClass + " " + s.chemicalClass)))
    /** Benzodiazépines ; « Benzodiazépine / Alcool / GABAergique » est un regroupement, et l'olanzapine (thiéno-) un neuroleptique. */
    private fun isBenzo(s: Substance): Boolean = norm(s.chemicalClass).let { "benzodiazepine" in it && "/" !in it && "thieno" !in it }

    private fun matches(text: String, from: Substance, other: Substance): Boolean {
        val n = norm(text)
        // « Autres médicaments contenant du paracétamol » ne vise pas tous les médicaments.
        if ("contenant du paracetamol" in n) return norm("${other.name} ${other.aliases} ${other.summary}").let { "paracetamol" in it }
        // Une famille citée vise tous ses membres, pas seulement ceux qui en portent le nom.
        if (!isAntagonist(from) && (("opioid" in n && isOpioid(other)) || ("benzo" in n && isBenzo(other)))) return true
        val cands = listOf(other.name, other.en?.str("name") ?: "") + other.aliases + listOf(categoryLabel(other.category), other.displayClass)
        return cands.any { it.isNotEmpty() && n.contains(norm(it)) }
    }
    private fun matchesUnknown(text: String, name: String): Boolean {
        val r = norm(name)
        return r.length >= 3 && norm(text).contains(r)
    }

    fun interaction(a: String, b: String): Interaction? {
        if (norm(a) == norm(b)) return null
        val sa = find(a)
        val sb = find(b)
        // L'antidote des surdoses d'opioïdes ne doit jamais être déconseillé.
        if (sa?.slug == "naloxone" || sb?.slug == "naloxone") return null
        var best: Interaction? = null
        fun offer(level: Level, note: String) {
            if (best?.level == Level.DANGEROUS) return
            if (best == null || level == Level.DANGEROUS) best = Interaction(a, b, level, note)
        }
        fun hit(e: String, from: Substance, other: Substance?, otherName: String) = other?.let { matches(e, from, it) } ?: matchesUnknown(e, otherName)
        sa?.let { s ->
            s.interactionsDangerous.filter { hit(it, s, sb, b) }.forEach { offer(Level.DANGEROUS, it) }
            s.interactionsCaution.filter { hit(it, s, sb, b) }.forEach { offer(Level.CAUTION, it) }
        }
        sb?.let { s ->
            s.interactionsDangerous.filter { hit(it, s, sa, a) }.forEach { offer(Level.DANGEROUS, it) }
            s.interactionsCaution.filter { hit(it, s, sa, a) }.forEach { offer(Level.CAUTION, it) }
        }
        return best
    }

    fun interactions(names: List<String>): List<Interaction> {
        val u = names.distinctBy { norm(it) }.sorted()
        val out = mutableListOf<Interaction>()
        for (i in u.indices) for (j in i + 1 until u.size) interaction(u[i], u[j])?.let { out.add(it) }
        return out.sortedBy { if (it.level == Level.DANGEROUS) 0 else 1 }
    }

    fun isUltraPotent(name: String): Boolean = norm(name).let { n -> ultraPotent.any { n.contains(it) } }
}
