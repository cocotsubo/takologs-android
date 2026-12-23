package com.takohelp.takologs.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

// Même format de données que l'app iOS et le site (blob `journal` du serveur) :
// un journal exporté d'un appareil s'importe et se synchronise tel quel sur l'autre.

fun newId(): String = UUID.randomUUID().toString().uppercase()

object ISO {
    private val out: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneId.of("UTC"))

    /** Millisecondes epoch, ou null. Accepte ISO avec/sans fraction, date seule, date locale, nombre. */
    fun parse(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        runCatching { return OffsetDateTime.parse(s).toInstant().toEpochMilli() }
        runCatching { return Instant.parse(s).toEpochMilli() }
        if (s.length >= 16) runCatching {
            return LocalDateTime.parse(s.take(16)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        if (s.length >= 10) runCatching {
            return LocalDate.parse(s.take(10)).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        s.toDoubleOrNull()?.let { n -> return if (n > 1e11) n.toLong() else (n * 1000).toLong() }
        return null
    }

    fun string(ms: Long): String = out.format(Instant.ofEpochMilli(ms))
    fun day(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    fun dayDate(s: String): Long? = runCatching {
        LocalDate.parse(s.take(10)).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.getOrNull()
}

// --- Lecture JSON souple (nombres stockés en chaîne, dates en nombre…) ---

internal fun JSONObject.str(key: String): String? =
    if (!has(key) || isNull(key)) null else opt(key)?.let { if (it is String) it else it.toString() }

internal fun JSONObject.dbl(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    return when (val v = opt(key)) {
        is Number -> v.toDouble()
        is String -> v.replace(",", ".").trim().toDoubleOrNull()
        else -> null
    }
}

internal fun JSONObject.date(key: String): Long? {
    if (!has(key) || isNull(key)) return null
    return when (val v = opt(key)) {
        is Number -> v.toDouble().let { if (it > 1e11) it.toLong() else (it * 1000).toLong() }
        is String -> ISO.parse(v)
        else -> null
    }
}

internal fun JSONObject.idString(key: String = "id"): String? = when (val v = opt(key)) {
    is String -> v
    is Number -> v.toLong().toString()
    else -> null
}

internal inline fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T?): List<T> {
    if (this == null) return emptyList()
    val out = ArrayList<T>(length())
    for (i in 0 until length()) optJSONObject(i)?.let { o -> f(o)?.let { out.add(it) } }
    return out
}

internal fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optString(it, null) }
}

// --- Journal ---

data class Ingestion(
    val id: String = newId(),
    val experienceId: String? = null,
    val substanceName: String,
    val slug: String? = null,
    val route: String = "Orale",
    val dose: Double? = null,
    val doseUnit: String = "mg",
    val color: String? = null,
    val ingestionTime: Long = System.currentTimeMillis(),
    val notes: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        experienceId?.let { put("experienceId", it) }
        put("substanceName", substanceName)
        slug?.let { put("slug", it) }
        put("route", route)
        dose?.let { put("dose", it) }
        put("doseUnit", doseUnit)
        color?.let { put("color", it) }
        put("ingestionTime", ISO.string(ingestionTime))
        put("notes", notes)
    }

    companion object {
        fun from(o: JSONObject) = Ingestion(
            id = o.idString() ?: newId(),
            experienceId = o.str("experienceId"),
            substanceName = o.str("substanceName") ?: "",
            slug = o.str("slug"),
            route = o.str("route") ?: "Orale",
            dose = o.dbl("dose"),
            doseUnit = o.str("doseUnit") ?: "mg",
            color = o.str("color"),
            ingestionTime = o.date("ingestionTime") ?: System.currentTimeMillis(),
            notes = o.str("notes") ?: "",
        )
    }
}

data class TimedNote(
    val id: String = newId(),
    val time: Long = System.currentTimeMillis(),
    val text: String,
    /** Pièces jointes iOS conservées telles quelles (les fichiers restent sur l'iPhone). */
    val attachments: JSONArray? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("time", ISO.string(time)); put("text", text)
        if (attachments != null && attachments.length() > 0) put("attachments", attachments)
    }

    companion object {
        fun from(o: JSONObject) = TimedNote(
            id = o.idString() ?: newId(),
            time = o.date("time") ?: System.currentTimeMillis(),
            text = o.str("text") ?: o.str("note") ?: "",
            attachments = o.optJSONArray("attachments"),
        )
    }
}

data class ShulginPoint(val time: Long, val level: String) {
    fun toJson() = JSONObject().put("time", ISO.string(time)).put("level", level)
    companion object {
        fun from(o: JSONObject) = ShulginPoint(o.date("time") ?: System.currentTimeMillis(), o.str("level") ?: "")
    }
}

/**
 * Prise supprimée, gardée dans sa session : sans cette trace, la synchro reprendrait la prise d'une copie plus ancienne.
 * Même format que l'app iOS et le serveur : `deletedIngestions: [{ "id", "at" }]`.
 */
data class DeletedIngestion(val id: String, val at: Long? = null) {
    fun toJson(): JSONObject = JSONObject().put("id", id).apply { at?.let { put("at", ISO.string(it)) } }

    companion object {
        /** Lecture souple : objets `{id, at}` ou simples ids. */
        fun list(a: JSONArray?): List<DeletedIngestion> {
            if (a == null) return emptyList()
            return (0 until a.length()).mapNotNull { i ->
                when (val v = a.opt(i)) {
                    is JSONObject -> v.idString()?.let { DeletedIngestion(it, v.date("at")) }
                    is String -> DeletedIngestion(v)
                    is Number -> DeletedIngestion(v.toLong().toString())
                    else -> null
                }
            }
        }
    }
}

data class Experience(
    val id: String = newId(),
    val title: String = "",
    val experienceDate: Long = System.currentTimeMillis(),
    val notes: String = "",
    val feeling: Int? = null,
    val shulgin: String? = null,
    val shulginLog: List<ShulginPoint> = emptyList(),
    val media: JSONArray = JSONArray(),
    val tracks: JSONArray = JSONArray(),
    val heartRate: JSONArray = JSONArray(),
    val timedNotes: List<TimedNote> = emptyList(),
    val ingestions: List<Ingestion> = emptyList(),
    val favorite: Boolean = false,
    val location: String = "",
    /** "empty" (ventre vide), "full" (ventre plein) ou null. */
    val stomach: String? = null,
    val modifiedAt: Long? = null,
    val report: Map<String, String> = emptyMap(),
    /** Prises supprimées de cette session (voir [DeletedIngestion]). */
    val deletedIngestions: List<DeletedIngestion> = emptyList(),
) {
    val sortedIngestions: List<Ingestion> get() = ingestions.sortedBy { it.ingestionTime }
    val lastActivity: Long get() = ingestions.maxOfOrNull { it.ingestionTime } ?: experienceDate

    /** Retire une prise et garde la trace de sa suppression. */
    fun withoutIngestion(ingestionId: String, at: Long): Experience =
        copy(deletedIngestions = deletedIngestions.filterNot { it.id == ingestionId } + DeletedIngestion(ingestionId, at)).withDeletionsOf()

    /** Ajoute les suppressions des autres versions de la session, puis retire toutes les prises supprimées. */
    fun withDeletionsOf(vararg others: Experience): Experience {
        val gone = LinkedHashMap<String, DeletedIngestion>()
        for (d in deletedIngestions + others.flatMap { it.deletedIngestions }) {
            val known = gone[d.id]
            if (known == null || (d.at ?: 0) > (known.at ?: 0)) gone[d.id] = d
        }
        if (gone.isEmpty()) return this
        return copy(ingestions = ingestions.filterNot { it.id in gone }, deletedIngestions = gone.values.toList())
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("experienceDate", ISO.string(experienceDate))
        put("notes", notes)
        feeling?.let { put("feeling", it) }
        shulgin?.let { put("shulgin", it) }
        put("shulginLog", JSONArray().also { a -> shulginLog.forEach { a.put(it.toJson()) } })
        put("media", media)
        put("tracks", tracks)
        put("heartRate", heartRate)
        put("timedNotes", JSONArray().also { a -> timedNotes.forEach { a.put(it.toJson()) } })
        put("ingestions", JSONArray().also { a -> ingestions.forEach { a.put(it.toJson()) } })
        if (favorite) put("favorite", true)
        if (location.isNotEmpty()) put("location", location)
        stomach?.let { put("stomach", it) }
        modifiedAt?.let { put("modifiedAt", ISO.string(it)) }
        if (report.isNotEmpty()) put("report", JSONObject(report))
        if (deletedIngestions.isNotEmpty()) put("deletedIngestions", JSONArray().also { a -> deletedIngestions.forEach { a.put(it.toJson()) } })
    }

    companion object {
        fun from(o: JSONObject): Experience {
            val id = o.idString() ?: newId()
            val rep = o.optJSONObject("report")
            return Experience(
                id = id,
                title = o.str("title") ?: "",
                experienceDate = o.date("experienceDate") ?: System.currentTimeMillis(),
                notes = o.str("notes") ?: "",
                feeling = o.dbl("feeling")?.let { Math.round(it).toInt() },
                shulgin = o.str("shulgin"),
                shulginLog = o.optJSONArray("shulginLog").mapObjects { ShulginPoint.from(it) },
                media = o.optJSONArray("media") ?: JSONArray(),
                tracks = o.optJSONArray("tracks") ?: JSONArray(),
                heartRate = o.optJSONArray("heartRate") ?: JSONArray(),
                timedNotes = o.optJSONArray("timedNotes").mapObjects { TimedNote.from(it) },
                ingestions = o.optJSONArray("ingestions").mapObjects { Ingestion.from(it).copy(experienceId = id) },
                favorite = o.optBoolean("favorite", false),
                location = o.str("location") ?: "",
                stomach = o.str("stomach"),
                modifiedAt = o.date("modifiedAt"),
                report = rep?.keys()?.asSequence()?.associateWith { rep.optString(it) } ?: emptyMap(),
                deletedIngestions = DeletedIngestion.list(o.optJSONArray("deletedIngestions")),
            )
        }
    }
}

data class ToleranceEntry(
    val id: String = newId(),
    val substanceName: String,
    /** yyyy-MM-dd */
    val lastTakenDate: String,
    val resetDays: Int = 14,
) {
    fun toJson() = JSONObject().put("id", id).put("substanceName", substanceName)
        .put("lastTakenDate", lastTakenDate).put("resetDays", resetDays)

    companion object {
        fun from(o: JSONObject): ToleranceEntry {
            val raw = o.str("lastTakenDate") ?: ""
            return ToleranceEntry(
                id = o.idString() ?: newId(),
                substanceName = o.str("substanceName") ?: "",
                lastTakenDate = if (raw.isEmpty()) ISO.day(System.currentTimeMillis()) else raw.take(10),
                resetDays = o.dbl("resetDays")?.let { Math.round(it).toInt() } ?: 14,
            )
        }
    }
}

data class JournalDB(
    val experiences: List<Experience> = emptyList(),
    val tolerance: List<ToleranceEntry> = emptyList(),
    /** Ids des sessions supprimées (sinon la synchro les ferait revenir). */
    val deleted: List<String> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("experiences", JSONArray().also { a -> experiences.forEach { a.put(it.toJson()) } })
        put("tolerance", JSONArray().also { a -> tolerance.forEach { a.put(it.toJson()) } })
        put("deleted", JSONArray(deleted))
    }

    companion object {
        fun from(o: JSONObject) = JournalDB(
            experiences = o.optJSONArray("experiences").mapObjects { Experience.from(it) },
            tolerance = o.optJSONArray("tolerance").mapObjects { ToleranceEntry.from(it) },
            deleted = o.optJSONArray("deleted").strings(),
        )
    }
}

/**
 * Fusion utilisée par la synchronisation (même règle que l'app iOS). Quelle que soit la version gardée,
 * une prise supprimée dans l'une des deux ne revient pas.
 */
fun mergeJournals(local: JournalDB, remote: JournalDB, lastSync: Long?): JournalDB {
    val deleted = (local.deleted + remote.deleted).toSet()
    val byId = LinkedHashMap<String, Experience>()
    local.experiences.forEach { byId.putIfAbsent(it.id, it) }
    for (r in remote.experiences) {
        val l = byId[r.id]
        if (l == null) { byId[r.id] = r.withDeletionsOf(); continue }
        val lm = l.modifiedAt ?: Long.MIN_VALUE
        val rm = r.modifiedAt ?: Long.MIN_VALUE
        // Modifiée ici depuis la dernière synchro et au moins aussi récente : on garde la version locale.
        val keepLocal = rm <= lm && lm > (lastSync ?: Long.MIN_VALUE)
        byId[r.id] = if (keepLocal) l.withDeletionsOf(r) else r.withDeletionsOf(l)
    }
    deleted.forEach { byId.remove(it) }
    return local.copy(experiences = byId.values.toList(), deleted = deleted.toList())
}
