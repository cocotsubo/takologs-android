package com.takohelp.takologs.core

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Une prise encore active, prête pour la courbe en direct. */
data class ActiveIngestion(val ingestion: Ingestion, val substance: Substance?, val params: CurveParams, val amplitude: Double)

data class LiveSession(val experience: Experience, val active: List<ActiveIngestion>, val start: Long, val end: Long)

/** Journal local (fichier privé de l'app) : sessions, prises, notes, tolérance. */
class JournalStore(context: Context, private val catalog: Catalog, private val prefs: Prefs) {
    private val file = File(context.filesDir, "journal.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null

    private val _db = MutableStateFlow(JournalDB())
    val db: StateFlow<JournalDB> = _db

    /** Sessions, plus récentes d'abord. */
    val experiences: List<Experience> get() = _db.value.experiences.sortedByDescending { it.lastActivity }
    val allIngestions: List<Ingestion> get() = _db.value.experiences.flatMap { it.ingestions }

    var onChange: (() -> Unit)? = null

    fun load() {
        val loaded = runCatching { JournalDB.from(JSONObject(file.readText())) }.getOrNull()
        if (loaded != null) _db.value = loaded
    }

    private fun set(db: JournalDB) {
        _db.value = db
        scheduleSave()
        onChange?.invoke()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch { delay(250); flush() }
    }

    @Synchronized
    fun flush() {
        val tmp = File(file.parentFile, "journal.json.tmp")
        tmp.writeText(_db.value.toJson().toString())
        tmp.renameTo(file)
    }

    fun experience(id: String?): Experience? = _db.value.experiences.firstOrNull { it.id == id }

    fun upsert(exp: Experience): Experience {
        val e = exp.copy(modifiedAt = System.currentTimeMillis(), ingestions = exp.ingestions.map { it.copy(experienceId = exp.id) })
        val list = _db.value.experiences.toMutableList()
        val i = list.indexOfFirst { it.id == e.id }
        if (i >= 0) list[i] = e else list.add(e)
        set(_db.value.copy(experiences = list))
        rebuildTolerance()
        return e
    }

    fun deleteExperience(id: String) {
        val db = _db.value
        set(db.copy(experiences = db.experiences.filterNot { it.id == id }, deleted = (db.deleted + id).distinct()))
        rebuildTolerance()
    }

    /** Ajoute une prise à la session donnée (ou à une nouvelle session). Renvoie l'id de la session. */
    fun add(ingestion: Ingestion, experienceId: String?): String {
        val exp = experience(experienceId) ?: Experience(
            title = defaultTitle(ingestion.ingestionTime),
            experienceDate = ingestion.ingestionTime,
        )
        prefs.recordUse(ingestion)
        val updated = upsert(exp.copy(ingestions = exp.ingestions + ingestion.copy(experienceId = exp.id)))
        return updated.id
    }

    fun updateIngestion(ing: Ingestion) {
        val exp = _db.value.experiences.firstOrNull { e -> e.ingestions.any { it.id == ing.id } } ?: return
        upsert(exp.copy(ingestions = exp.ingestions.map { if (it.id == ing.id) ing else it }))
    }

    fun deleteIngestion(id: String) {
        val exp = _db.value.experiences.firstOrNull { e -> e.ingestions.any { it.id == id } } ?: return
        upsert(exp.copy(ingestions = exp.ingestions.filterNot { it.id == id }))
    }

    fun addNote(experienceId: String, note: TimedNote) {
        val exp = experience(experienceId) ?: return
        upsert(exp.copy(timedNotes = (exp.timedNotes + note).sortedBy { it.time }))
    }

    fun newSession(title: String = ""): Experience = upsert(Experience(title = title.ifBlank { defaultTitle(System.currentTimeMillis()) }))

    fun defaultTitle(ms: Long): String = tl("Session du ", "Session of ") + L10n.shortDate(ms)

    /** Session « en cours » : dernière activité depuis moins de `sessionGapHours`. */
    fun recentExperience(now: Long = System.currentTimeMillis()): Experience? {
        val gap = (prefs.settings.value.sessionGapHours * 3_600_000).toLong()
        return experiences.firstOrNull { e ->
            val last = e.lastActivity
            now - last < gap && last <= now + 3_600_000
        }
    }

    fun ingestionItems(exp: Experience): List<CurveMath.Item> = exp.sortedIngestions.map { ing ->
        val s = catalog.substance(ing.slug) ?: catalog.find(ing.substanceName)
        CurveMath.Item(
            ing.ingestionTime, s?.curve ?: CurveParams.fallback,
            catalog.amplitude(s, ing.dose, ing.doseUnit, ing.route),
        )
    }

    /** Session dont au moins une prise fait encore effet (estimation), ou session récente. */
    fun liveSession(now: Long = System.currentTimeMillis()): LiveSession? {
        val exp = recentExperience(now) ?: return null
        val active = exp.sortedIngestions.map { ing ->
            val s = catalog.substance(ing.slug) ?: catalog.find(ing.substanceName)
            val p = s?.curve ?: CurveParams.fallback
            ActiveIngestion(ing, s, p, catalog.amplitude(s, ing.dose, ing.doseUnit, ing.route))
        }
        val start = active.minOfOrNull { it.ingestion.ingestionTime } ?: exp.experienceDate
        val end = active.maxOfOrNull { it.ingestion.ingestionTime + (it.params.total * 60_000).toLong() } ?: (start + 4 * 3_600_000)
        return LiveSession(exp, active, start, maxOf(end, now))
    }

    // --- Tolérance (dernière prise par substance) ---

    fun rebuildTolerance() {
        val db = _db.value
        val last = HashMap<String, Long>()
        for (ing in db.experiences.flatMap { it.ingestions }) {
            val k = ing.substanceName.trim()
            if (k.isEmpty()) continue
            if ((last[k] ?: 0) < ing.ingestionTime) last[k] = ing.ingestionTime
        }
        val old = db.tolerance.associateBy { it.substanceName.lowercase() }
        val list = last.map { (name, t) ->
            val prev = old[name.lowercase()]
            ToleranceEntry(prev?.id ?: newId(), name, ISO.day(t), prev?.resetDays ?: 14)
        }.sortedByDescending { it.lastTakenDate }
        _db.value = _db.value.copy(tolerance = list)
        scheduleSave()
    }

    fun setResetDays(id: String, days: Int) {
        _db.value = _db.value.copy(tolerance = _db.value.tolerance.map { if (it.id == id) it.copy(resetDays = days) else it })
        scheduleSave()
    }

    // --- Import / export ---

    fun exportJSON(): String = _db.value.toJson().toString(2)

    fun exportCSV(): String {
        fun esc(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        val sb = StringBuilder("session,date,substance,dose,unit,route,notes\n")
        for (e in experiences) for (i in e.sortedIngestions) {
            sb.append(listOf(esc(e.title), ISO.string(i.ingestionTime), esc(i.substanceName), i.dose?.let { fmtNumber(it) } ?: "",
                i.doseUnit, i.route, esc(i.notes)).joinToString(",")).append('\n')
        }
        return sb.toString()
    }

    /** Importe un export TakoLogs (iOS / site / Android) ou PsychonautWiki Journal. Renvoie le nombre de sessions ajoutées. */
    fun importText(text: String): Int {
        val trimmed = text.trim()
        val incoming: List<Experience> = when {
            trimmed.startsWith("[") -> JSONArray(trimmed).mapObjects { Experience.from(it) }
            else -> {
                val o = JSONObject(trimmed)
                when {
                    o.has("experiences") && isPsychonautWiki(o) -> fromPW(o)
                    o.has("experiences") -> JournalDB.from(o).experiences
                    o.has("journal") -> JournalDB.from(o.getJSONObject("journal")).experiences
                    else -> emptyList()
                }
            }
        }
        val existing = _db.value.experiences.map { it.id }.toSet()
        val added = incoming.filter { it.id !in existing }
        set(_db.value.copy(experiences = _db.value.experiences + added))
        rebuildTolerance()
        return added.size
    }

    private fun isPsychonautWiki(o: JSONObject): Boolean {
        if (o.has("exportSource") || o.has("customUnits")) return true
        val first = o.optJSONArray("experiences")?.optJSONObject(0) ?: return false
        return first.has("sortDate") || first.has("creationDate") || first.has("ingestions") && first.optJSONArray("ingestions")?.optJSONObject(0)?.has("administrationRoute") == true
    }

    private fun fromPW(o: JSONObject): List<Experience> = o.getJSONArray("experiences").mapObjects { e ->
        val id = e.idString() ?: newId()
        val date = e.date("sortDate") ?: e.date("creationDate") ?: System.currentTimeMillis()
        Experience(
            id = "pw-$id",
            title = e.str("title") ?: "",
            experienceDate = date,
            notes = e.str("text") ?: "",
            timedNotes = e.optJSONArray("timedNotes").mapObjects { n ->
                n.str("note")?.takeIf { it.isNotBlank() }?.let { TimedNote(time = n.date("time") ?: date, text = it) }
            },
            ingestions = e.optJSONArray("ingestions").mapObjects { i ->
                Ingestion(
                    substanceName = i.str("substanceName")?.takeIf { it.isNotBlank() } ?: tl("Inconnu", "Unknown"),
                    route = Route.normalize(i.str("administrationRoute") ?: ""),
                    dose = i.dbl("dose"),
                    doseUnit = i.str("units") ?: "mg",
                    ingestionTime = i.date("time") ?: date,
                    notes = i.str("notes") ?: "",
                    experienceId = "pw-$id",
                )
            },
        )
    }

    fun replaceAll(db: JournalDB) { set(db); rebuildTolerance() }

    fun eraseAll() { set(JournalDB(deleted = _db.value.experiences.map { it.id } + _db.value.deleted)) }
}
