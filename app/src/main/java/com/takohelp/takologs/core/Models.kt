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

/**
 * Champs que cette version de l'app ne connaît pas (ajoutés par l'app iPhone ou le site) : on les garde tels quels
 * et on les renvoie au serveur, sinon la synchro les effacerait pour tous les appareils.
 */
internal fun JSONObject.extras(known: Set<String>): JSONObject {
    val out = JSONObject()
    val it = keys()
    while (it.hasNext()) {
        val k = it.next()
        if (k !in known) out.put(k, opt(k))
    }
    return out
}

internal fun JSONObject.withExtras(extra: JSONObject): JSONObject {
    val it = extra.keys()
    while (it.hasNext()) { val k = it.next(); if (!has(k)) put(k, extra.opt(k)) }
    return this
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
    /** Fin de la prise quand elle s'étale (un verre de 21 h à 21 h 30) ; null = prise ponctuelle. */
    val endTime: Long? = null,
    /** Champs d'une version plus récente de l'app ou du site : conservés à l'identique. */
    val extra: JSONObject = JSONObject(),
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
        endTime?.let { put("endTime", ISO.string(it)) }
    }.withExtras(extra)

    companion object {
        private val KNOWN = setOf("id", "experienceId", "substanceName", "slug", "route", "dose", "doseUnit", "color", "ingestionTime", "notes", "endTime")
        fun from(o: JSONObject) = Ingestion(
            extra = o.extras(KNOWN),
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
            endTime = o.date("endTime")?.takeIf { e -> e > (o.date("ingestionTime") ?: Long.MAX_VALUE) },
        )
    }
}

data class TimedNote(
    val id: String = newId(),
    val time: Long = System.currentTimeMillis(),
    val text: String,
    /** Pièces jointes iOS conservées telles quelles (les fichiers restent sur l'iPhone). */
    val attachments: JSONArray? = null,
    val title: String = "",
    /** Texte mis en forme (RTF en base64, écrit par l'app iPhone). `text` en garde toujours la version brute. */
    val rich: String? = null,
    /** Couleur de fond (#RRGGBB). */
    val background: String? = null,
    /** Thème de note repris d'un thème de l'app. */
    val theme: String? = null,
    /** Champs d'une version plus récente de l'app ou du site : conservés à l'identique. */
    val extra: JSONObject = JSONObject(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("time", ISO.string(time)); put("text", text)
        if (attachments != null && attachments.length() > 0) put("attachments", attachments)
        if (title.isNotEmpty()) put("title", title)
        rich?.let { put("rich", it) }
        background?.let { put("background", it) }
        theme?.let { put("theme", it) }
    }.withExtras(extra)

    companion object {
        private val KNOWN = setOf("id", "time", "text", "note", "attachments", "title", "rich", "background", "theme")
        fun from(o: JSONObject) = TimedNote(
            extra = o.extras(KNOWN),
            id = o.idString() ?: newId(),
            time = o.date("time") ?: System.currentTimeMillis(),
            text = o.str("text") ?: o.str("note") ?: "",
            attachments = o.optJSONArray("attachments"),
            title = o.str("title") ?: "",
            rich = o.str("rich"),
            background = o.str("background"),
            theme = o.str("theme"),
        )
    }
}

/** Échelle de Shulgin : codes partagés avec l'app iPhone et le site (« twoplus »), symboles pour l'affichage (« ++ »). */
object Shulgin {
    val levels = listOf("minus" to "–", "plusminus" to "±", "plus" to "+", "twoplus" to "++", "threeplus" to "+++", "fourplus" to "++++")
    private val symbols = levels.toMap()
    // Les premières versions Android enregistraient le symbole : on le ramène au code commun.
    private val fromSymbol = levels.associate { it.second to it.first } + mapOf("-" to "minus", "+/-" to "plusminus", "plus_minus" to "plusminus", "plusfour" to "fourplus")

    fun code(raw: String): String = raw.trim().let { fromSymbol[it] ?: it }
    fun symbol(raw: String): String = code(raw).let { symbols[it] ?: it }
}

data class ShulginPoint(val time: Long, val level: String) {
    val symbol: String get() = Shulgin.symbol(level)
    fun toJson() = JSONObject().put("time", ISO.string(time)).put("level", level)
    companion object {
        fun from(o: JSONObject) = ShulginPoint(o.date("time") ?: System.currentTimeMillis(), Shulgin.code(o.str("level") ?: ""))
    }
}

/** Un morceau attaché à une session (même forme que sur l'iPhone et le site). */
data class SessionTrack(
    val id: String, val provider: String, val url: String, val title: String, val artist: String, val artwork: String?, val previewUrl: String?,
    val appleId: String? = null, val file: String? = null,
) {
    /** Fichier audio importé dans ce téléphone. */
    fun localFile(folder: java.io.File): java.io.File? = file?.let { java.io.File(folder, java.io.File(it).name) }
    fun toJson(): JSONObject = JSONObject().put("id", id).put("provider", provider).put("url", url).put("title", title).put("artist", artist).apply {
        artwork?.let { put("artwork", it) }; previewUrl?.let { put("previewUrl", it) }; appleId?.let { put("appleId", it) }; file?.let { put("file", it) }
    }

    val subtitle: String get() = when (provider) {
        "file" -> artist.ifEmpty { tl("Fichier", "File") }
        "youtube" -> "YouTube"
        "spotify" -> "Spotify"
        else -> artist.ifEmpty { "Apple Music" }
    }
    companion object {
        fun from(o: JSONObject) = SessionTrack(
            id = o.idString() ?: newId(), provider = o.str("provider") ?: "apple", url = o.str("url") ?: "",
            title = o.str("title")?.takeIf { it.isNotBlank() } ?: tl("Musique", "Music"), artist = o.str("artist") ?: "",
            artwork = o.str("artwork")?.takeIf { it.isNotBlank() }, previewUrl = o.str("previewUrl")?.takeIf { it.isNotBlank() },
            appleId = o.str("appleId") ?: o.optLong("trackId").takeIf { it > 0 }?.toString(), file = o.str("file")?.takeIf { it.isNotBlank() },
        )
    }
}

data class HeartPoint(val time: Long, val bpm: Int)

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
    /** Champs d'une version plus récente de l'app ou du site : conservés à l'identique. */
    val extra: JSONObject = JSONObject(),
) {
    val sortedIngestions: List<Ingestion> get() = ingestions.sortedBy { it.ingestionTime }
    val lastActivity: Long get() = ingestions.maxOfOrNull { it.endTime ?: it.ingestionTime } ?: experienceDate
    val sessionTracks: List<SessionTrack> get() = tracks.mapObjects { SessionTrack.from(it) }
    val heartPoints: List<HeartPoint> get() = heartRate.mapObjects { o ->
        val t = o.date("time"); val b = o.dbl("bpm")
        if (t == null || b == null || b <= 0) null else HeartPoint(t, Math.round(b).toInt())
    }.sortedBy { it.time }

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
    }.withExtras(extra)

    companion object {
        private val KNOWN = setOf("id", "title", "experienceDate", "notes", "feeling", "shulgin", "shulginLog", "media", "tracks", "heartRate",
            "timedNotes", "ingestions", "favorite", "location", "stomach", "modifiedAt", "report")
        fun from(o: JSONObject): Experience {
            val id = o.idString() ?: newId()
            val rep = o.optJSONObject("report")
            return Experience(
                extra = o.extras(KNOWN),
                id = id,
                title = o.str("title") ?: "",
                experienceDate = o.date("experienceDate") ?: System.currentTimeMillis(),
                notes = o.str("notes") ?: "",
                feeling = o.dbl("feeling")?.let { Math.round(it).toInt() },
                shulgin = o.str("shulgin")?.let { Shulgin.code(it) },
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
    val extra: JSONObject = JSONObject(),
) {
    fun toJson() = JSONObject().put("id", id).put("substanceName", substanceName)
        .put("lastTakenDate", lastTakenDate).put("resetDays", resetDays).withExtras(extra)

    companion object {
        private val KNOWN = setOf("id", "substanceName", "lastTakenDate", "resetDays")
        fun from(o: JSONObject): ToleranceEntry {
            val raw = o.str("lastTakenDate") ?: ""
            return ToleranceEntry(
                extra = o.extras(KNOWN),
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
    /** Autres blocs du journal (ajoutés par une version plus récente) : conservés à l'identique. */
    val extra: JSONObject = JSONObject(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("experiences", JSONArray().also { a -> experiences.forEach { a.put(it.toJson()) } })
        put("tolerance", JSONArray().also { a -> tolerance.forEach { a.put(it.toJson()) } })
        put("deleted", JSONArray(deleted))
    }.withExtras(extra)

    companion object {
        private val KNOWN = setOf("experiences", "tolerance", "deleted")
        fun from(o: JSONObject) = JournalDB(
            extra = o.extras(KNOWN),
            experiences = o.optJSONArray("experiences").mapObjects { Experience.from(it) },
            tolerance = o.optJSONArray("tolerance").mapObjects { ToleranceEntry.from(it) },
            deleted = o.optJSONArray("deleted").strings(),
        )
    }
}

/**
 * Résultat d'une fusion. `localContributed` : ce téléphone apporte quelque chose que le serveur n'a pas
 * (sinon, inutile de lui renvoyer un journal de plus d'1 Mo).
 */
data class MergeResult(val db: JournalDB, val localContributed: Boolean)

/**
 * Fusion utilisée par la synchronisation.
 * - Même session des deux côtés : la version modifiée le plus récemment gagne ; une session modifiée ici depuis
 *   la dernière synchro n'est jamais écrasée par la copie du serveur.
 * - Les prises notées d'un seul côté sont ajoutées à la version gagnante (rien ne disparaît en cas de modification des deux côtés).
 * - Les suppressions des deux côtés sont respectées : `deleted` contient des identifiants de sessions et de prises.
 */
fun mergeJournals(local: JournalDB, remote: JournalDB, lastSync: Long?): MergeResult {
    val deleted = LinkedHashSet<String>(local.deleted).apply { addAll(remote.deleted) }
    var contributed = !remote.deleted.containsAll(local.deleted)
    val remoteIds = remote.experiences.mapTo(HashSet()) { it.id }
    val byId = LinkedHashMap<String, Experience>()
    for (l in local.experiences) {
        if (byId.putIfAbsent(l.id, l) == null && l.id !in remoteIds && l.id !in deleted) contributed = true
    }
    for (r in remote.experiences) {
        val l = byId[r.id]
        if (l == null) { byId[r.id] = r; continue }
        val lm = l.modifiedAt ?: Long.MIN_VALUE
        val rm = r.modifiedAt ?: Long.MIN_VALUE
        val keepLocal = rm <= lm && lm > (lastSync ?: Long.MIN_VALUE)
        val (win, other) = if (keepLocal) l to r else r to l
        if (keepLocal) contributed = true
        val known = win.ingestions.mapTo(HashSet()) { it.id }
        val missing = other.ingestions.filter { it.id !in known && it.id !in deleted }
        if (missing.isNotEmpty() && !keepLocal) contributed = true
        byId[r.id] = if (missing.isEmpty()) win else win.copy(ingestions = win.ingestions + missing)
    }
    val sessions = byId.values.filter { it.id !in deleted }.map { e ->
        if (deleted.isNotEmpty() && e.ingestions.any { it.id in deleted }) e.copy(ingestions = e.ingestions.filterNot { it.id in deleted }) else e
    }

    // Tolérance : une ligne par substance, avec l'identifiant du serveur (sinon chaque appareil y ajoute les siennes).
    val remoteTol = LinkedHashMap<String, ToleranceEntry>()
    remote.tolerance.forEach { remoteTol.putIfAbsent(it.substanceName.trim().lowercase(), it) }
    val tolerance = LinkedHashMap<String, ToleranceEntry>()
    for (l in local.tolerance) {
        val k = l.substanceName.trim().lowercase()
        val r = remoteTol[k]
        // 14 jours = valeur par défaut : une durée personnalisée sur un autre appareil l'emporte.
        val days = if (r != null && l.resetDays == 14) r.resetDays else l.resetDays
        if (r != null && days != r.resetDays) contributed = true
        tolerance.putIfAbsent(k, l.copy(id = r?.id ?: l.id, resetDays = days, extra = JSONObject().withExtras(l.extra).also { x -> r?.let { x.withExtras(it.extra) } }))
    }
    remoteTol.forEach { (k, r) -> tolerance.putIfAbsent(k, r) }

    // Blocs inconnus : ceux de ce téléphone d'abord, complétés par ceux du serveur.
    val extra = JSONObject().withExtras(local.extra).withExtras(remote.extra)
    return MergeResult(JournalDB(sessions, tolerance.values.toList(), deleted.toList(), extra), contributed)
}
