package com.takohelp.takologs.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// --- Ma pharmacie : médicaments prescrits, rappels, stock et historique des prises ---
// La posologie est celle du professionnel de santé : l'app ne propose jamais de la modifier.

data class PharmacyItem(
    val id: String = newId(),
    val name: String = "",
    val emoji: String = "💊",
    val form: String = "comprimé",
    val strength: Double? = null,
    val strengthUnit: String = "mg",
    val stock: Double = 0.0,
    val perTake: Double = 1.0,
    val boxSize: Double = 30.0,
    val lowThreshold: Double = 7.0,
    /** "08:00" */
    val times: List<String> = emptyList(),
    /** 1 = lundi … 7 = dimanche (ISO) ; vide = tous les jours. */
    val weekdays: List<Int> = emptyList(),
    val logToJournal: Boolean = false,
    val active: Boolean = true,
    val notes: String = "",
) {
    val isLow: Boolean get() = stock <= lowThreshold
    val daysLeft: Int?
        get() {
            val perDay = perTake * times.size * (if (weekdays.isEmpty()) 1.0 else weekdays.size / 7.0)
            return if (perDay > 0) (stock / perDay).toInt() else null
        }
    val doseText: String
        get() = fmtNumber(perTake) + " " + form + (if (perTake > 1) "s" else "") +
            (strength?.let { " · ${fmtNumber(it * perTake)} $strengthUnit" } ?: "")

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("emoji", emoji); put("form", form)
        strength?.let { put("strength", it) }; put("strengthUnit", strengthUnit)
        put("stock", stock); put("perTake", perTake); put("boxSize", boxSize); put("lowThreshold", lowThreshold)
        put("times", JSONArray(times)); put("weekdays", JSONArray(weekdays))
        put("logToJournal", logToJournal); put("active", active); put("notes", notes)
    }

    companion object {
        val forms = listOf("comprimé", "gélule", "goutte", "ml", "sachet", "patch", "bouffée", "injection")
        fun from(o: JSONObject) = PharmacyItem(
            id = o.str("id") ?: newId(), name = o.str("name") ?: "", emoji = o.str("emoji") ?: "💊",
            form = o.str("form") ?: "comprimé", strength = o.dbl("strength"), strengthUnit = o.str("strengthUnit") ?: "mg",
            stock = o.dbl("stock") ?: 0.0, perTake = o.dbl("perTake") ?: 1.0, boxSize = o.dbl("boxSize") ?: 30.0,
            lowThreshold = o.dbl("lowThreshold") ?: 7.0, times = o.optJSONArray("times").strings(),
            weekdays = o.optJSONArray("weekdays")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: emptyList(),
            logToJournal = o.optBoolean("logToJournal"), active = o.optBoolean("active", true), notes = o.str("notes") ?: "",
        )
    }
}

data class PharmacyTake(val id: String = newId(), val itemId: String, val date: Long, val quantity: Double) {
    fun toJson() = JSONObject().put("id", id).put("itemId", itemId).put("date", ISO.string(date)).put("quantity", quantity)
    companion object {
        fun from(o: JSONObject) = PharmacyTake(o.str("id") ?: newId(), o.str("itemId") ?: "", o.date("date") ?: 0, o.dbl("quantity") ?: 1.0)
    }
}

class PharmacyStore(context: Context) {
    private val file = File(context.filesDir, "pharmacy.json")
    private val _items = MutableStateFlow<List<PharmacyItem>>(emptyList())
    val items: StateFlow<List<PharmacyItem>> = _items
    private val _history = MutableStateFlow<List<PharmacyTake>>(emptyList())
    val history: StateFlow<List<PharmacyTake>> = _history

    var onChange: (() -> Unit)? = null

    init {
        runCatching {
            val o = JSONObject(file.readText())
            _items.value = o.optJSONArray("items").mapObjects { PharmacyItem.from(it) }
            _history.value = o.optJSONArray("history").mapObjects { PharmacyTake.from(it) }
        }
    }

    @Synchronized
    private fun save() {
        val o = JSONObject()
            .put("items", JSONArray().also { a -> _items.value.forEach { a.put(it.toJson()) } })
            .put("history", JSONArray().also { a -> _history.value.takeLast(2000).forEach { a.put(it.toJson()) } })
        file.writeText(o.toString())
        onChange?.invoke()
    }

    fun upsert(item: PharmacyItem) {
        val l = _items.value.toMutableList()
        val i = l.indexOfFirst { it.id == item.id }
        if (i >= 0) l[i] = item else l.add(0, item)
        _items.value = l; save()
    }

    fun delete(id: String) {
        _items.value = _items.value.filterNot { it.id == id }
        save()
    }

    fun item(id: String) = _items.value.firstOrNull { it.id == id }

    fun addBox(id: String, count: Double = 1.0) {
        _items.value = _items.value.map { if (it.id == id) it.copy(stock = it.stock + it.boxSize * count) else it }
        save()
    }

    /** Note une prise : décrémente le stock. Renvoie l'élément mis à jour. */
    fun take(id: String, at: Long = System.currentTimeMillis()): PharmacyItem? {
        val it = item(id) ?: return null
        val upd = it.copy(stock = maxOf(0.0, it.stock - it.perTake))
        _items.value = _items.value.map { x -> if (x.id == id) upd else x }
        _history.value = _history.value + PharmacyTake(itemId = id, date = at, quantity = it.perTake)
        save()
        return upd
    }

    fun undoTake(t: PharmacyTake) {
        _history.value = _history.value.filterNot { it.id == t.id }
        _items.value = _items.value.map { if (it.id == t.itemId) it.copy(stock = it.stock + t.quantity) else it }
        save()
    }

    fun takes(id: String) = _history.value.filter { it.itemId == id }.sortedByDescending { it.date }

    fun takenToday(id: String): Int {
        val today = LocalDate.now()
        return _history.value.count { it.itemId == id && Instant.ofEpochMilli(it.date).atZone(ZoneId.systemDefault()).toLocalDate() == today }
    }

    /** Prochaine prise prévue dans les 8 prochains jours. */
    fun nextDose(item: PharmacyItem, now: Long = System.currentTimeMillis()): Long? {
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (d in 0..7) {
            val day = start.plusDays(d.toLong())
            if (item.weekdays.isNotEmpty() && day.dayOfWeek.value !in item.weekdays) continue
            val best = item.times.mapNotNull { t -> runCatching { LocalTime.parse(t) }.getOrNull() }
                .map { day.atTime(it).atZone(zone).toInstant().toEpochMilli() }
                .filter { it > now }.minOrNull()
            if (best != null) return best
        }
        return null
    }

    fun dayLabel(d: Int): String = DayOfWeek.of(d).getDisplayName(java.time.format.TextStyle.SHORT, L10n.locale)
}

// --- Sevrage : objectifs, journal quotidien, calendrier de progression ---

data class SevrageGoal(
    val id: String = newId(),
    val substance: String = "",
    /** "stop", "reduce", "pause" */
    val kind: String = "stop",
    val start: Long = System.currentTimeMillis(),
    val targetDays: Int = 30,
    val maxDaysPerWeek: Int = 2,
    val why: String = "",
    val active: Boolean = true,
) {
    fun toJson() = JSONObject().put("id", id).put("substance", substance).put("kind", kind).put("start", ISO.string(start))
        .put("targetDays", targetDays).put("maxDaysPerWeek", maxDaysPerWeek).put("why", why).put("active", active)
    companion object {
        fun from(o: JSONObject) = SevrageGoal(
            o.str("id") ?: newId(), o.str("substance") ?: "", o.str("kind") ?: "stop", o.date("start") ?: System.currentTimeMillis(),
            o.optInt("targetDays", 30), o.optInt("maxDaysPerWeek", 2), o.str("why") ?: "", o.optBoolean("active", true),
        )
    }
}

data class SevrageEntry(
    val id: String = newId(),
    val date: Long = System.currentTimeMillis(),
    val goalId: String,
    /** 0…10 */
    val craving: Int = 0,
    /** 1…5 */
    val mood: Int = 3,
    val used: Boolean = false,
    val note: String = "",
) {
    fun toJson() = JSONObject().put("id", id).put("date", ISO.string(date)).put("goalId", goalId).put("craving", craving)
        .put("mood", mood).put("used", used).put("note", note)
    companion object {
        fun from(o: JSONObject) = SevrageEntry(
            o.str("id") ?: newId(), o.date("date") ?: 0, o.str("goalId") ?: "", o.optInt("craving"), o.optInt("mood", 3),
            o.optBoolean("used"), o.str("note") ?: "",
        )
    }
}

/** État d'un jour dans le calendrier de progression. */
enum class DayStatus { NONE, CLEAN, USED, FUTURE }

class SevrageStore(context: Context) {
    private val file = File(context.filesDir, "sevrage.json")
    private val _goals = MutableStateFlow<List<SevrageGoal>>(emptyList())
    val goals: StateFlow<List<SevrageGoal>> = _goals
    private val _entries = MutableStateFlow<List<SevrageEntry>>(emptyList())
    val entries: StateFlow<List<SevrageEntry>> = _entries

    init {
        runCatching {
            val o = JSONObject(file.readText())
            _goals.value = o.optJSONArray("goals").mapObjects { SevrageGoal.from(it) }
            _entries.value = o.optJSONArray("entries").mapObjects { SevrageEntry.from(it) }
        }
    }

    @Synchronized
    private fun save() {
        file.writeText(
            JSONObject()
                .put("goals", JSONArray().also { a -> _goals.value.forEach { a.put(it.toJson()) } })
                .put("entries", JSONArray().also { a -> _entries.value.forEach { a.put(it.toJson()) } })
                .toString(),
        )
    }

    fun upsertGoal(g: SevrageGoal) {
        val l = _goals.value.toMutableList()
        val i = l.indexOfFirst { it.id == g.id }
        if (i >= 0) l[i] = g else l.add(0, g)
        _goals.value = l; save()
    }

    fun deleteGoal(id: String) {
        _goals.value = _goals.value.filterNot { it.id == id }
        _entries.value = _entries.value.filterNot { it.goalId == id }
        save()
    }

    fun addEntry(e: SevrageEntry) {
        // Une seule note par jour et par objectif : la nouvelle remplace l'ancienne.
        val day = localDay(e.date)
        _entries.value = _entries.value.filterNot { it.goalId == e.goalId && localDay(it.date) == day } + e
        save()
    }

    fun deleteEntry(id: String) { _entries.value = _entries.value.filterNot { it.id == id }; save() }

    fun entries(g: SevrageGoal) = _entries.value.filter { it.goalId == g.id }.sortedBy { it.date }

    private fun localDay(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

    /** Jours de consommation : prises du journal + jours notés « j'en ai pris ». */
    fun usedDays(g: SevrageGoal, journal: List<Ingestion>): Set<LocalDate> {
        val n = norm(g.substance)
        val fromJournal = journal.filter { norm(it.substanceName) == n && it.ingestionTime >= g.start }.map { localDay(it.ingestionTime) }
        val fromEntries = entries(g).filter { it.used }.map { localDay(it.date) }
        return (fromJournal + fromEntries).toSet()
    }

    fun streak(g: SevrageGoal, journal: List<Ingestion>, today: LocalDate = LocalDate.now()): Int {
        val last = usedDays(g, journal).maxOrNull() ?: localDay(g.start)
        return ChronoUnit.DAYS.between(maxOf(last, localDay(g.start)), today).toInt().coerceAtLeast(0)
    }

    fun usedDaysThisWeek(g: SevrageGoal, journal: List<Ingestion>): Int {
        val from = LocalDate.now().minusDays(6)
        return usedDays(g, journal).count { !it.isBefore(from) }
    }

    fun dayStatus(g: SevrageGoal, journal: List<Ingestion>, day: LocalDate): DayStatus {
        if (day.isAfter(LocalDate.now())) return DayStatus.FUTURE
        if (day.isBefore(localDay(g.start))) return DayStatus.NONE
        return if (day in usedDays(g, journal)) DayStatus.USED else DayStatus.CLEAN
    }

    data class Stats(val daysSinceStart: Int, val cleanDays: Int, val usedDays: Int, val bestStreak: Int, val avgCraving: Double?, val avgMood: Double?)

    fun stats(g: SevrageGoal, journal: List<Ingestion>): Stats {
        val start = localDay(g.start)
        val today = LocalDate.now()
        val total = (ChronoUnit.DAYS.between(start, today).toInt() + 1).coerceAtLeast(1)
        val used = usedDays(g, journal).filter { !it.isBefore(start) && !it.isAfter(today) }.toSet()
        var best = 0
        var cur = 0
        var d = start
        while (!d.isAfter(today)) {
            if (d in used) cur = 0 else { cur++; best = maxOf(best, cur) }
            d = d.plusDays(1)
        }
        val es = entries(g)
        return Stats(
            total, total - used.size, used.size, best,
            es.takeIf { it.isNotEmpty() }?.map { it.craving }?.average(),
            es.takeIf { it.isNotEmpty() }?.map { it.mood }?.average(),
        )
    }
}
