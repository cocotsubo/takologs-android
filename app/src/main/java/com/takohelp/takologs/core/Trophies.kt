package com.takohelp.takologs.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

// Trophées, comme sur iOS (mêmes identifiants) : on garde ceux dont la fonction existe sur Android.
// Aucun thème ne se débloque en notant une prise. Tout reste sur le téléphone.

enum class TrophyEvent {
    ADD_DOSE, NOTE, THEME, AVATAR, ASK_AI, PHARMACY_ADD, STATS, EXPORT, GOAL, RESOURCES_READ, TROPHIES_READ,
    CARD_READ, SYNC, SHARE_SESSION, USERNAME_SET, CONTACT_REQUEST, CONTACT_ADDED, SALON_POST, CALL,
}

class Trophy(
    val id: String, val emoji: String, private val fr: String, private val en: String, private val frDetail: String, private val enDetail: String,
    val family: Family, val events: List<TrophyEvent> = emptyList(), val count: Int = 1, val metric: Metric? = null,
) {
    enum class Family { DISCOVERY, JOURNAL, SOBRIETY, SOCIAL;
        val label: String get() = when (this) {
            DISCOVERY -> tl("Découverte", "Discovery")
            JOURNAL -> "Journal"
            SOBRIETY -> tl("Pauses", "Breaks")
            SOCIAL -> "Contacts"
        }
    }
    enum class Metric { SESSIONS, DAYS_OFF, NOTES }

    val title: String get() = tl(fr, en)
    val detail: String get() = tl(frDetail, enDetail)
}

class Trophies(context: Context) {
    private val sp = context.getSharedPreferences("takologs-trophies", Context.MODE_PRIVATE)
    private val counts = read("counts") { it.toInt() }.toMutableMap()
    private var metrics = mapOf<Trophy.Metric, Int>()

    private val _unlocked = MutableStateFlow(read("unlocked") { it.toLong() })
    /** Identifiant → date de déblocage. */
    val unlocked: StateFlow<Map<String, Long>> = _unlocked
    private val _celebrating = MutableStateFlow<List<Trophy>>(emptyList())
    /** Trophées à fêter à l'écran, dans l'ordre. */
    val celebrating: StateFlow<List<Trophy>> = _celebrating
    /** Appelé quand la liste change (envoi au profil TakoApp). */
    var onUnlock: (() -> Unit)? = null

    private fun <T> read(key: String, f: (Number) -> T): Map<String, T> = runCatching {
        val o = JSONObject(sp.getString(key, "{}")!!)
        o.keys().asSequence().associateWith { f(o.getDouble(it)) }
    }.getOrDefault(emptyMap())

    fun isUnlocked(id: String) = id in _unlocked.value

    fun progress(t: Trophy): Float {
        if (isUnlocked(t.id)) return 1f
        val n = t.metric?.let { metrics[it] ?: 0 } ?: t.events.sumOf { counts[it.name] ?: 0 }
        return (n.toFloat() / t.count).coerceIn(0f, 1f)
    }

    @Synchronized
    fun event(e: TrophyEvent) {
        counts[e.name] = (counts[e.name] ?: 0) + 1
        sp.edit().putString("counts", JSONObject(counts.toMap()).toString()).apply()
        check()
    }

    /** Mesures calculées depuis le journal : sessions, jours de pause, notes. */
    @Synchronized
    fun evaluate(db: JournalDB, now: Long = System.currentTimeMillis()) {
        val last = db.experiences.flatMap { it.ingestions }.maxOfOrNull { it.ingestionTime }
        metrics = mapOf(
            Trophy.Metric.SESSIONS to db.experiences.size,
            Trophy.Metric.DAYS_OFF to (last?.let { ((now - it) / 86_400_000).toInt().coerceAtLeast(0) } ?: 0),
            Trophy.Metric.NOTES to db.experiences.sumOf { e -> e.timedNotes.size + (if (e.notes.isBlank()) 0 else 1) },
        )
        check()
    }

    private fun check() {
        val fresh = all.filter { !isUnlocked(it.id) && progress(it) >= 1f }
        if (fresh.isEmpty()) return
        _unlocked.value += fresh.associate { it.id to System.currentTimeMillis() }
        _celebrating.value += fresh
        sp.edit().putString("unlocked", JSONObject(_unlocked.value).toString()).apply()
        onUnlock?.invoke()
    }

    fun celebrated() { _celebrating.value = _celebrating.value.drop(1) }

    companion object {
        private val D = Trophy.Family.DISCOVERY
        private val J = Trophy.Family.JOURNAL
        private val S = Trophy.Family.SOBRIETY
        private val C = Trophy.Family.SOCIAL
        private fun off(id: String, emoji: String, fr: String, en: String, days: Int) = Trophy(
            id, emoji, fr, en, if (days == 1) "24 h sans prise enregistrée." else "$days jours de pause.",
            if (days == 1) "24 h with no logged dose." else "A $days-day break.", S, count = days, metric = Trophy.Metric.DAYS_OFF,
        )

        val all = listOf(
            Trophy("first-step", "👣", "Premier pas", "First step", "Ajouter une première prise.", "Log a first dose.", D, listOf(TrophyEvent.ADD_DOSE)),
            Trophy("stylist", "🎨", "Styliste", "Stylist", "Changer de thème.", "Change theme.", D, listOf(TrophyEvent.THEME)),
            Trophy("portrait", "🪞", "Portrait", "Portrait", "Choisir une photo de profil.", "Pick a profile picture.", D, listOf(TrophyEvent.AVATAR)),
            Trophy("cards", "📖", "Rat de bibliothèque", "Bookworm", "Lire 10 fiches de substances.", "Read 10 substance cards.", D, listOf(TrophyEvent.CARD_READ), 10),
            Trophy("ai-friend", "🤖", "Bavard", "Chatty", "Poser une question à TakoAI.", "Ask TakoAI a question.", D, listOf(TrophyEvent.ASK_AI)),
            Trophy("pharmacist", "💊", "Pharmacien", "Pharmacist", "Ajouter un médicament.", "Add a medicine.", D, listOf(TrophyEvent.PHARMACY_ADD)),
            Trophy("harm-reduction", "🧯", "Réflexes RdR", "HR reflexes", "Lire la page Urgences et ressources.", "Read the Emergency and resources page.", D, listOf(TrophyEvent.RESOURCES_READ)),
            Trophy("trophy-hunter", "🥇", "Chasseur de trophées", "Trophy hunter", "Ouvrir la page des trophées.", "Open the trophies page.", D, listOf(TrophyEvent.TROPHIES_READ)),
            Trophy("notes", "📝", "Carnet", "Notebook", "Écrire une note pendant une session.", "Write a note during a session.", J, listOf(TrophyEvent.NOTE)),
            Trophy("notes-20", "🗒️", "Mémorialiste", "Memoirist", "20 notes écrites.", "20 notes written.", J, count = 20, metric = Trophy.Metric.NOTES),
            Trophy("sessions-10", "📔", "Régulier", "Regular", "10 sessions dans le journal.", "10 sessions in the journal.", J, count = 10, metric = Trophy.Metric.SESSIONS),
            Trophy("sessions-100", "📚", "Archiviste", "Archivist", "100 sessions dans le journal.", "100 sessions in the journal.", J, count = 100, metric = Trophy.Metric.SESSIONS),
            Trophy("stats", "📈", "Analyste", "Analyst", "Consulter tes statistiques.", "Check your statistics.", J, listOf(TrophyEvent.STATS)),
            Trophy("export", "📦", "Sauvegardé", "Backed up", "Exporter le journal.", "Export the journal.", J, listOf(TrophyEvent.EXPORT)),
            Trophy("cloud", "☁️", "Au chaud", "Safe and sound", "Synchroniser le journal avec ton compte.", "Sync the journal with your account.", J, listOf(TrophyEvent.SYNC)),
            off("off-1", "🌱", "Une journée", "One day", 1), off("off-3", "🌿", "Trois jours", "Three days", 3),
            off("off-7", "🍀", "Une semaine", "One week", 7), off("off-14", "🌳", "Deux semaines", "Two weeks", 14),
            off("off-30", "🏔️", "Un mois", "One month", 30), off("off-90", "🌄", "Une saison", "A season", 90),
            off("off-180", "⛰️", "Six mois", "Six months", 180), off("off-365", "🎆", "Une année", "A year", 365),
            Trophy("goal", "🎯", "Cap fixé", "Course set", "Fixer un objectif de sevrage.", "Set a quitting goal.", S, listOf(TrophyEvent.GOAL)),
            Trophy("username", "🪪", "Pseudo", "Username", "Créer ton pseudo TakoLogs.", "Create your TakoLogs username.", C, listOf(TrophyEvent.USERNAME_SET)),
            Trophy("friend", "💌", "Premier contact", "First contact", "Ajouter un contact.", "Add a contact.", C, listOf(TrophyEvent.CONTACT_ADDED, TrophyEvent.CONTACT_REQUEST)),
            Trophy("friends-5", "👥", "Bien entouré", "Well surrounded", "5 contacts acceptés.", "5 accepted contacts.", C, listOf(TrophyEvent.CONTACT_ADDED), 5),
            Trophy("share", "🤝", "En équipe", "Team play", "Partager une session avec un contact.", "Share a session with a contact.", C, listOf(TrophyEvent.SHARE_SESSION)),
        )

        fun find(id: String): Trophy? = all.firstOrNull { it.id == id }
    }
}
