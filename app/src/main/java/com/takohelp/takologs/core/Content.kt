package com.takohelp.takologs.core

import com.takohelp.takologs.BuildConfig
import com.takohelp.takologs.TakoApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

// Contenus éditoriaux embarqués : mêmes fichiers que l'app iPhone, lus au premier usage.

private fun asset(name: String) = TakoApp.instance.assets.open("$name.json").bufferedReader().use { it.readText() }
private fun <T> list(name: String, f: (JSONObject) -> T?): List<T> = runCatching { JSONArray(asset(name)).mapObjects(f) }.getOrDefault(emptyList())
private fun obj(name: String): JSONObject = runCatching { JSONObject(asset(name)) }.getOrDefault(JSONObject())

/** Textes de l'app iPhone, par clé (« nav.home »). */
object Texts {
    private val fr by lazy { obj("i18n_fr") }
    private val en by lazy { obj("i18n_en") }
    operator fun get(key: String, n: Int?): String {
        val t = if (L10n.isFrench) fr else en
        return (if (n != null && n != 1) t.str(key + "_plural") else null) ?: t.str(key) ?: fr.str(key) ?: key
    }
}

/** Traduit une clé de l'app iPhone ; `n` choisit le pluriel, `{nom}` est remplacé. */
fun tk(key: String, vararg args: Pair<String, Any>, n: Int? = null): String = args.fold(Texts[key, n]) { s, (k, v) -> s.replace("{$k}", v.toString()) }

data class LabAlert(val id: String, val date: String, val lab: String, val city: String?, val expected: String, val found: String, val level: String, val summary: String, val url: String?) {
    val time: Long get() = ISO.parse(date) ?: 0L
}
data class UserReport(val id: String, val slug: String?, val substance: String, val source: String, val year: Int?, val title: String, val author: String?, val excerpt: String?, val effects: String?, val url: String?, val body: String?)
data class HistoireEntry(val slug: String, val name: String, val emoji: String?, val years: List<String>, val lead: String, val body: String, val facts: List<String>, val anecdote: String?, val photo: String?, val wiki: String?, val pw: String?)
data class ChangelogEntry(val v: String, val date: String, val title: String, val items: List<String>, val news: List<String>, val fixes: List<String>)
data class RdrSection(val id: String, val title: String, val items: List<String>)
data class RdrContact(val name: String, val desc: String?, val phone: String?, val url: String?, val hours: String?)
data class RdrGroup(val title: String, val items: List<RdrContact>)
data class Receptor(val id: String, val label: String, val x: Float, val y: Float, val note: String)
data class Neurotransmitter(val id: String, val label: String, val color: String, val role: String)
data class HelpResource(val id: String, val kind: String, val name: String, val tag: String?, val blurb: String?, val phone: String?, val url: String?, val hours: String?)

object Content {
    val alerts by lazy {
        list("alerts") { LabAlert(it.optString("id"), it.optString("date"), it.optString("lab"), it.str("city"), it.optString("expected"), it.optString("found"), it.optString("level"), it.optString("summary"), it.str("url")) }
            .sortedByDescending { it.date }
    }
    val reports by lazy {
        list("reports") {
            UserReport(it.optString("id"), it.str("slug"), it.optString("substance"), it.optString("source"), it.dbl("year")?.toInt(), it.optString("title"), it.str("author"), it.str("excerpt"), it.str("effects"), it.str("url"), it.str("body"))
        }
    }
    val latestReports by lazy { reports.sortedByDescending { it.year ?: 0 }.take(3) }
    val histoire by lazy {
        list("histoire") {
            HistoireEntry(it.optString("slug"), it.optString("name"), it.str("emoji"), it.optJSONArray("years").strings(), it.optString("lead"), it.optString("body"), it.optJSONArray("facts").strings(), it.str("anecdote"), it.str("photo"), it.str("wiki"), it.str("pw"))
        }
    }
    /** La version la plus récente d'abord. */
    val changelog by lazy {
        list("changelog") { ChangelogEntry(it.optString("v"), it.optString("date"), it.optString("title"), it.optJSONArray("items").strings(), it.optJSONArray("news").strings(), it.optJSONArray("fixes").strings()) }
            .sortedWith(compareByDescending<ChangelogEntry> { it.date }.thenComparator { a, b -> compareVersions(b.v, a.v) })
    }
    val rdrKit by lazy { list("rdrKit") { RdrSection(it.optString("id"), it.optString("title"), it.optJSONArray("items").strings()) } }
    private val rdr by lazy { obj("rdrTips") }
    val rdrTips by lazy { rdr.optJSONArray("tips").mapObjects { it.optString("title") to it.optString("text") } }
    val rdrGroups by lazy {
        rdr.optJSONArray("groups").mapObjects { g ->
            RdrGroup(g.optString("title"), g.optJSONArray("items").mapObjects { RdrContact(it.optString("name"), it.str("desc"), it.str("phone"), it.str("url"), it.str("hours")) })
        }
    }
    val resources by lazy { list("resources") { HelpResource(it.optString("id"), it.optString("kind"), it.optString("name"), it.str("tag"), it.str("blurb"), it.str("phone"), it.str("url"), it.str("hours")) } }
    val receptors by lazy { list("receptors") { Receptor(it.optString("id"), it.optString("label"), (it.dbl("x") ?: 0.0).toFloat(), (it.dbl("y") ?: 0.0).toFloat(), it.optString("note")) } }
    val marquee by lazy { runCatching { JSONArray(asset("marquee")).strings() }.getOrDefault(emptyList()) }
    val neurotransmitters by lazy { obj("neurotransmitters").let { o -> o.keys().asSequence().map { k -> o.getJSONObject(k).let { Neurotransmitter(k, it.optString("label"), it.optString("color"), it.optString("role")) } }.toList() } }
    /** Mécanismes d'action et textes subjectifs, par fiche. */
    val mechanism by lazy { obj("mechanism") }
    val subjective by lazy { obj("subjective") }

    /** Alerte labo récente (180 jours) dont la substance attendue correspond. */
    fun recentAlert(name: String, now: Long = System.currentTimeMillis()): LabAlert? = norm(name).let { n -> alerts.firstOrNull { norm(it.expected) == n && it.level != "info" && now - it.time < 180 * 86_400_000L } }
}

/** « 28.2.1 » comparé à « 28.10 » : nombre par nombre. */
fun compareVersions(a: String, b: String): Int {
    fun key(v: String) = v.substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
    val x = key(a); val y = key(b)
    for (i in 0 until maxOf(x.size, y.size)) (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 }).let { if (it != 0) return it }
    return 0
}

/** Annonce affichée sur l'accueil, écrite par l'équipe sur le site (même fichier que l'app iPhone). */
class LiveConfig(private val raw: JSONObject = JSONObject()) {
    val banner: String? get() = raw.str("banner")?.takeIf { it.isNotBlank() }
    val link: String? get() = raw.str("bannerLink")?.takeIf { it.startsWith("https://") }
    val alert: Boolean get() = raw.str("bannerKind") == "alert"
    val maintenance: String? get() = raw.str("maintenance")?.takeIf { it.isNotBlank() }
    /** Version minimale propre à Android : celle de l'iPhone ne suit pas le même calendrier. */
    val needsUpdate: Boolean get() = raw.str("minVersionAndroid")?.let { compareVersions(BuildConfig.VERSION_NAME, it) < 0 } == true
    val json: String get() = raw.toString(2).replace("\\/", "/")

    companion object {
        private val _state = MutableStateFlow<LiveConfig?>(null)
        val state: StateFlow<LiveConfig?> = _state
        /** Heure de la dernière lecture réussie. */
        var loadedAt = 0L
            private set
        suspend fun refresh(force: Boolean = false) {
            if (_state.value != null && !force) return
            val r = runCatching { Http.request("https://www.takologs.com/app/config.json", method = "GET", timeoutMs = 10_000) }.getOrNull() ?: return
            if (r.status == 200) runCatching { _state.value = LiveConfig(JSONObject(r.body)); loadedAt = System.currentTimeMillis() }
        }
    }
}

/** Bouton de l'accueil créé par l'utilisateur : une prise notée en un appui. */
data class QuickButton(val id: String = newId(), val emoji: String = "⚡", val label: String = "", val substance: String = "", val dose: Double? = null, val unit: String = "mg", val route: String = "Orale") {
    val subtitle: String get() = listOf(dose?.let { "${fmtNumber(it)} $unit" }.orEmpty(), Route.label(route)).filter { it.isNotEmpty() }.joinToString(" · ")
    fun toJson() = JSONObject().put("id", id).put("emoji", emoji).put("label", label).put("substance", substance).put("unit", unit).put("route", route).also { o -> dose?.let { o.put("dose", it) } }

    companion object {
        fun from(o: JSONObject) = QuickButton(o.str("id") ?: newId(), o.str("emoji") ?: "⚡", o.str("label") ?: "", o.str("substance") ?: "", o.dbl("dose"), o.str("unit") ?: "mg", o.str("route") ?: "Orale")
        /** Idées proposées dans l'éditeur. */
        val ideas get() = listOf(
            QuickButton(emoji = "🌿", label = "Joint", substance = "Cannabis", dose = 27.0, route = "Fumée"),
            QuickButton(emoji = "🚬", label = "Cigarette", substance = "Nicotine", dose = 1.0, route = "Fumée"),
            QuickButton(emoji = "❄️", label = tl("Ligne", "Line"), substance = "3-MMC", dose = 50.0, route = "Insufflée"),
            QuickButton(emoji = "☕", label = tl("Café", "Coffee"), substance = "Caféine", dose = 80.0),
            QuickButton(emoji = "🍺", label = tl("Bière", "Beer"), substance = "Alcool", dose = 1.3, unit = "verre"),
        )
        val units = listOf("mg", "µg", "g", "ml", "cl", "verre", "unité", "bouffée", "comprimé")
    }
}

/** Blocs de l'accueil : ordre choisi par l'utilisateur, blocs masqués retirés à l'affichage. */
object HomeLayout {
    val defaultOrder = listOf("quick", "contacts", "care", "stats", "alerts", "blog", "tools", "news", "reports", "nearby", "credits")

    /** Garde l'ordre enregistré, retire les blocs disparus et ajoute les nouveaux à la fin. */
    fun order(saved: List<String>): List<String> {
        val out = saved.filter { it in defaultOrder }.distinct().toMutableList()
        if (out.isNotEmpty() && "contacts" !in out) out.add(out.indexOf("quick") + 1, "contacts")
        return out + defaultOrder.filter { it !in out }
    }

    fun label(k: String): String = when (k) {
        "quick" -> tl("Actions rapides", "Quick actions")
        "contacts" -> tl("Contacts TakoApp", "TakoApp contacts")
        "reports" -> tl("Récits d’expériences", "Experience reports")
        "nearby" -> tl("Analyser un produit / CAARUD", "Drug checking / services")
        "care" -> tl("Pharmacie et soins", "Pharmacy and care")
        "stats" -> tl("Statistiques", "Stats")
        "alerts" -> tl("Alertes labo", "Lab alerts")
        "blog" -> "Blog"
        "tools" -> tl("Outils", "Tools")
        "news" -> tl("Actualités", "News")
        else -> tl("Crédits", "Credits")
    }
}
