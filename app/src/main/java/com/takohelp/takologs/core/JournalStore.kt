package com.takohelp.takologs.core

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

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

    /** Appelé après chaque changement ; `fromSync` = changement reçu du serveur (à ne pas lui renvoyer). */
    var onChange: ((fromSync: Boolean) -> Unit)? = null

    /** Numéro de la dernière modification faite sur ce téléphone, et de la dernière déjà envoyée au serveur. */
    private val localRevision = AtomicLong(0)
    @Volatile private var syncedRevision = 0L
    @Volatile private var savedDb: JournalDB? = null

    val revision: Long get() = localRevision.get()
    val hasUnsyncedChanges: Boolean get() = localRevision.get() > syncedRevision
    fun markSynced(revision: Long) { syncedRevision = maxOf(syncedRevision, revision) }

    fun load() {
        if (!file.exists()) return
        val loaded = runCatching { JournalDB.from(JSONObject(file.readText())) }.getOrNull()
        if (loaded != null) {
            _db.value = loaded
            savedDb = loaded
        } else if (file.length() > 0) {
            // Fichier illisible : on le met de côté au lieu de l'écraser par un journal vide.
            runCatching { file.copyTo(File(file.parentFile, "journal-illisible-${System.currentTimeMillis()}.json")) }
        }
    }

    /** Toute modification passe par ici. Atomique : l'interface et la synchro peuvent écrire en même temps. */
    private fun mutate(fromSync: Boolean = false, f: (JournalDB) -> JournalDB) {
        _db.update { withTolerance(f(it)) }
        if (!fromSync) localRevision.incrementAndGet()
        scheduleSave()
        onChange?.invoke(fromSync)
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(250)
            // Stockage plein : on réessaie, de plus en plus rarement, tant que l'app est ouverte.
            var wait = 2_000L
            while (!flush()) { delay(wait); wait = (wait * 2).coerceAtMost(60_000) }
        }
    }

    /** Vrai tant que la dernière modification n'a pas pu être écrite sur le téléphone. */
    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed

    /**
     * Écrit le journal sur le téléphone, seulement s'il a changé (un journal complet pèse plus d'1 Mo).
     * Renvoie faux si l'écriture échoue (stockage plein…) : le fichier précédent reste intact.
     */
    @Synchronized
    fun flush(): Boolean {
        val db = _db.value
        if (db === savedDb) return true
        val tmp = File(file.parentFile, "journal.json.tmp")
        val ok = try { tmp.writeText(db.toJson().toString()); tmp.renameTo(file) } catch (_: IOException) { false }
        if (ok) savedDb = db else tmp.delete()
        _saveFailed.value = !ok
        return ok
    }

    /** Fusionne la copie du serveur sans perdre une modification faite pendant l'échange. */
    fun mergeFromServer(remote: JournalDB, lastSync: Long?): MergeResult {
        var result = MergeResult(_db.value, true)
        mutate(fromSync = true) { local -> mergeJournals(local, remote, lastSync).also { result = it }.db }
        return result
    }

    fun experience(id: String?): Experience? = _db.value.experiences.firstOrNull { it.id == id }

    fun upsert(exp: Experience): Experience {
        val e = exp.copy(modifiedAt = System.currentTimeMillis(), ingestions = exp.ingestions.map { it.copy(experienceId = exp.id) })
        mutate { db ->
            val list = db.experiences.toMutableList()
            val i = list.indexOfFirst { it.id == e.id }
            if (i >= 0) list[i] = e else list.add(e)
            db.copy(experiences = list)
        }
        return e
    }

    fun deleteExperience(id: String) = mutate { db ->
        db.copy(experiences = db.experiences.filterNot { it.id == id }, deleted = (db.deleted + id).distinct())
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

    /** L'identifiant de la prise rejoint `deleted` : sans cela, le serveur la remettait à la synchro suivante. */
    fun deleteIngestion(id: String) = mutate { db ->
        val now = System.currentTimeMillis()
        if (db.experiences.none { e -> e.ingestions.any { it.id == id } }) db
        else db.copy(
            experiences = db.experiences.map { e -> if (e.ingestions.any { it.id == id }) e.copy(ingestions = e.ingestions.filterNot { it.id == id }, modifiedAt = now) else e },
            deleted = (db.deleted + id).distinct(),
        )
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

    /** Prises prêtes à être tracées : jalons par voie et par durée de prise, amplitudes normalisées ensemble. */
    fun ingestionItems(exp: Experience): List<CurveMath.Item> {
        val ings = exp.sortedIngestions
        val subs = ings.map { catalog.substance(it.slug) ?: catalog.find(it.substanceName) }
        val amps = CurveMath.normalize(ings.zip(subs) { ing, s -> catalog.amplitude(s, ing.dose, ing.doseUnit, ing.route) })
        return ings.indices.map { CurveMath.Item(ings[it].ingestionTime, ings[it].curveParams(subs[it]), amps[it]) }
    }

    /** Session dont au moins une prise fait encore effet (estimation), ou session récente. */
    fun liveSession(now: Long = System.currentTimeMillis()): LiveSession? {
        val exp = recentExperience(now) ?: return null
        val active = exp.sortedIngestions.map { ing ->
            val s = catalog.substance(ing.slug) ?: catalog.find(ing.substanceName)
            val p = ing.curveParams(s)
            ActiveIngestion(ing, s, p, catalog.amplitude(s, ing.dose, ing.doseUnit, ing.route))
        }
        val start = active.minOfOrNull { it.ingestion.ingestionTime } ?: exp.experienceDate
        val end = active.maxOfOrNull { it.ingestion.ingestionTime + (it.params.total * 60_000).toLong() } ?: (start + 4 * 3_600_000)
        return LiveSession(exp, active, start, maxOf(end, now))
    }

    // --- Tolérance (dernière prise par substance) ---

    private fun withTolerance(db: JournalDB): JournalDB {
        val last = HashMap<String, Long>()
        for (e in db.experiences) for (ing in e.ingestions) {
            val k = ing.substanceName.trim()
            if (k.isEmpty()) continue
            if ((last[k] ?: 0) < ing.ingestionTime) last[k] = ing.ingestionTime
        }
        val old = db.tolerance.associateBy { it.substanceName.trim().lowercase() }
        val list = last.map { (name, t) ->
            val prev = old[name.lowercase()]
            ToleranceEntry(prev?.id ?: newId(), name, ISO.day(t), prev?.resetDays ?: 14, prev?.extra ?: JSONObject())
        }.sortedByDescending { it.lastTakenDate }
        return db.copy(tolerance = list)
    }

    fun setResetDays(id: String, days: Int) = mutate { db ->
        db.copy(tolerance = db.tolerance.map { if (it.id == id) it.copy(resetDays = days) else it })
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
        // Une session ou une prise importée après avoir été supprimée doit pouvoir revenir : nouvel identifiant.
        val gone = _db.value.deleted.toSet()
        val added = incoming.filter { it.id !in existing }.map { e ->
            val id = if (e.id in gone) newId() else e.id
            e.copy(id = id, ingestions = e.ingestions.map { it.copy(id = if (it.id in gone) newId() else it.id, experienceId = id) })
        }
        if (added.isNotEmpty()) mutate { db -> db.copy(experiences = db.experiences + added) }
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

    fun eraseAll() = mutate { db -> JournalDB(deleted = (db.experiences.map { it.id } + db.deleted).distinct()) }
}
