package com.takohelp.takologs.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

// Trophées, les mêmes que dans l'app iPhone (mêmes identifiants), plus « Rat de bibliothèque », propre à Android.
// Aucun thème ne se débloque en notant une prise. Tout reste sur le téléphone.

enum class TrophyEvent {
    ADD_DOSE, QUICK_BUTTON, QUICK_BUTTON_CREATED, NOTE, RICH_NOTE, ATTACHMENT, COMBO, VAPE, ENERGY_DRINK, ALCOHOL, SHARE_SESSION, JOIN_SESSION,
    USERNAME_SET, CONTACT_REQUEST, CONTACT_ADDED, MUSIC, THEME, APP_ICON, FONT, AVATAR, CUSTOMIZE_HOME, WIDGET_SKIN, BLOG_READ, ABOUT_READ,
    CHANGELOG_READ, TAKO_DAY, STATS, TRENDS, EXPORT, REPORT, ASK_AI, PHARMACY_SCAN, PHARMACY_ADD, REMINDER, STUDY_READ, IN_BODY, RECEPTOR_LOAD, USAGE,
    COMPARE, HARM_READ, HISTOIRE_READ, NEURO_READ, EFFECTS_READ, DUDIT_DONE, GOAL, PURITY_CALC, ALCOHOL_CALC, RESOURCES_READ, ALERTS_READ, TIPS_READ,
    COMMUNITY_READ, SYNC, INBOX_READ, LABS_READ, TROPHIES_READ, PARTY_MODE, NOTE_THEME, NOTE_PHOTO, MENTION, ONBOARDING_REPLAY, CARD_READ,
}

class Trophy(
    val id: String, val emoji: String, private val fr: String, private val en: String, private val frDetail: String, private val enDetail: String,
    val family: Family, val events: List<TrophyEvent> = emptyList(), val count: Int = 1, val metric: Metric? = null,
) {
    enum class Family { DISCOVERY, JOURNAL, SOBRIETY, MUSIC, SOCIAL;
        val label: String get() = when (this) {
            DISCOVERY -> tl("Découverte", "Discovery")
            JOURNAL -> "Journal"
            SOBRIETY -> tl("Pauses", "Breaks")
            MUSIC -> tl("Musique", "Music")
            SOCIAL -> "Contacts"
        }
    }
    enum class Metric { SESSIONS, DAYS_OFF, NOTES, TRACKS, FEATURES }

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
        val n = t.metric?.let { if (it == Trophy.Metric.FEATURES) counts.size else metrics[it] ?: 0 } ?: t.events.sumOf { counts[it.name] ?: 0 }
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
            Trophy.Metric.TRACKS to db.experiences.sumOf { it.tracks.length() },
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
        private val M = Trophy.Family.MUSIC
        private val C = Trophy.Family.SOCIAL

        val all = listOf(
            Trophy("first-step", "👣", "Premier pas", "First step", "Ajouter une première prise.", "Log a first dose.", D, listOf(TrophyEvent.ADD_DOSE, TrophyEvent.QUICK_BUTTON)),
            Trophy("quick-maker", "⚡", "Raccourci maison", "Home-made shortcut", "Créer une action rapide sur l'accueil.", "Create a quick action on the home page.", D, listOf(TrophyEvent.QUICK_BUTTON_CREATED)),
            Trophy("quick-user", "🎯", "Un geste suffit", "One tap", "Utiliser 10 fois une action rapide.", "Use a quick action 10 times.", D, listOf(TrophyEvent.QUICK_BUTTON), 10),
            Trophy("stylist", "🎨", "Styliste", "Stylist", "Changer de thème.", "Change theme.", D, listOf(TrophyEvent.THEME)),
            Trophy("collector", "🖼️", "Collectionneur d'icônes", "Icon collector", "Changer 5 fois d'icône d'app.", "Change the app icon 5 times.", D, listOf(TrophyEvent.APP_ICON), 5),
            Trophy("typographer", "🔤", "Typographe", "Typographer", "Choisir une autre police.", "Pick another font.", D, listOf(TrophyEvent.FONT)),
            Trophy("portrait", "🪞", "Portrait", "Portrait", "Choisir une photo de profil.", "Pick a profile picture.", D, listOf(TrophyEvent.AVATAR)),
            Trophy("architect", "🧱", "Architecte", "Architect", "Personnaliser l'accueil.", "Customize the home page.", D, listOf(TrophyEvent.CUSTOMIZE_HOME)),
            Trophy("reader", "📰", "Lecteur", "Reader", "Lire 5 articles du blog.", "Read 5 blog posts.", D, listOf(TrophyEvent.BLOG_READ), 5),
            Trophy("curious", "ℹ️", "Curieux", "Curious", "Ouvrir « À propos de TakoLogs » et les nouveautés.", "Open “About TakoLogs” and what's new.", D, listOf(TrophyEvent.ABOUT_READ, TrophyEvent.CHANGELOG_READ), 2),
            Trophy("ai-friend", "🤖", "Bavard", "Chatty", "Poser une question à TakoAI.", "Ask TakoAI a question.", D, listOf(TrophyEvent.ASK_AI)),
            Trophy("pharmacist", "💊", "Pharmacien", "Pharmacist", "Scanner ou ajouter un médicament.", "Scan or add a medicine.", D, listOf(TrophyEvent.PHARMACY_SCAN, TrophyEvent.PHARMACY_ADD)),
            Trophy("storyteller", "🎬", "Conteur", "Storyteller", "Regarder ton TakoDay.", "Watch your TakoDay.", D, listOf(TrophyEvent.TAKO_DAY)),
            Trophy("explorer", "🧭", "Explorateur", "Explorer", "Découvrir 12 fonctions différentes.", "Discover 12 different features.", D, count = 12, metric = Trophy.Metric.FEATURES),
            Trophy("completionist", "🏆", "Tout vu", "Seen it all", "Découvrir 25 fonctions différentes.", "Discover 25 different features.", D, count = 25, metric = Trophy.Metric.FEATURES),
            Trophy("notes", "📝", "Carnet", "Notebook", "Écrire une note pendant une session.", "Write a note during a session.", J, listOf(TrophyEvent.NOTE, TrophyEvent.RICH_NOTE)),
            Trophy("rich", "✒️", "Plume", "Quill", "Mettre en forme une note (titre, couleurs, pièce jointe).", "Format a note (title, colours, attachment).", J, listOf(TrophyEvent.RICH_NOTE, TrophyEvent.ATTACHMENT)),
            Trophy("combo", "🧩", "Associations", "Combos", "Ajouter une association, une vape ou une boisson.", "Log a combo, a vape or a drink.", J, listOf(TrophyEvent.COMBO, TrophyEvent.VAPE, TrophyEvent.ENERGY_DRINK, TrophyEvent.ALCOHOL)),
            Trophy("sessions-10", "📔", "Régulier", "Regular", "10 sessions dans le journal.", "10 sessions in the journal.", J, count = 10, metric = Trophy.Metric.SESSIONS),
            Trophy("sessions-100", "📚", "Archiviste", "Archivist", "100 sessions dans le journal.", "100 sessions in the journal.", J, count = 100, metric = Trophy.Metric.SESSIONS),
            Trophy("notes-20", "🗒️", "Mémorialiste", "Memoirist", "20 notes écrites.", "20 notes written.", J, count = 20, metric = Trophy.Metric.NOTES),
            Trophy("stats", "📈", "Analyste", "Analyst", "Consulter tes statistiques et tendances.", "Check your stats and trends.", J, listOf(TrophyEvent.STATS, TrophyEvent.TRENDS, TrophyEvent.USAGE, TrophyEvent.IN_BODY, TrophyEvent.RECEPTOR_LOAD)),
            Trophy("export", "📦", "Sauvegardé", "Backed up", "Exporter le journal ou un rapport.", "Export the journal or a report.", J, listOf(TrophyEvent.EXPORT, TrophyEvent.REPORT)),
            Trophy("off-1", "🌱", "Une journée", "One day", "24 h sans prise enregistrée.", "24 h with no logged dose.", S, count = 1, metric = Trophy.Metric.DAYS_OFF),
            Trophy("off-3", "🌿", "Trois jours", "Three days", "3 jours de pause.", "A 3-day break.", S, count = 3, metric = Trophy.Metric.DAYS_OFF),
            Trophy("off-7", "🍀", "Une semaine", "One week", "7 jours de pause.", "A 7-day break.", S, count = 7, metric = Trophy.Metric.DAYS_OFF),
            Trophy("off-14", "🌳", "Deux semaines", "Two weeks", "14 jours de pause.", "A 14-day break.", S, count = 14, metric = Trophy.Metric.DAYS_OFF),
            Trophy("off-30", "🏔️", "Un mois", "One month", "30 jours de pause.", "A 30-day break.", S, count = 30, metric = Trophy.Metric.DAYS_OFF),
            Trophy("off-90", "🌄", "Une saison", "A season", "90 jours de pause.", "A 90-day break.", S, count = 90, metric = Trophy.Metric.DAYS_OFF),
            Trophy("music-1", "🎵", "Bande-son", "Soundtrack", "Enregistrer une musique dans une session.", "Save a song in a session.", M, count = 1, metric = Trophy.Metric.TRACKS),
            Trophy("music-10", "🎧", "Playlist", "Playlist", "10 musiques enregistrées.", "10 songs saved.", M, count = 10, metric = Trophy.Metric.TRACKS),
            Trophy("music-50", "💿", "Discothèque", "Record collection", "50 musiques enregistrées.", "50 songs saved.", M, count = 50, metric = Trophy.Metric.TRACKS),
            Trophy("username", "🪪", "Pseudo", "Username", "Créer ton pseudo TakoLogs.", "Create your TakoLogs username.", C, listOf(TrophyEvent.USERNAME_SET)),
            Trophy("share", "🤝", "En équipe", "Team play", "Partager ou rejoindre une session.", "Share or join a session.", C, listOf(TrophyEvent.SHARE_SESSION, TrophyEvent.JOIN_SESSION)),
            Trophy("friend", "💌", "Premier contact", "First contact", "Ajouter un contact.", "Add a contact.", C, listOf(TrophyEvent.CONTACT_ADDED, TrophyEvent.CONTACT_REQUEST)),
            Trophy("friends-5", "👥", "Bien entouré", "Well surrounded", "5 contacts acceptés.", "5 accepted contacts.", C, listOf(TrophyEvent.CONTACT_ADDED), 5),
            Trophy("comparator", "⚖️", "Comparateur", "Comparator", "Comparer deux substances.", "Compare two substances.", D, listOf(TrophyEvent.COMPARE)),
            Trophy("harm-aware", "📊", "Lucide", "Clear-eyed", "Consulter l'échelle de dommages.", "Open the harm scale.", D, listOf(TrophyEvent.HARM_READ)),
            Trophy("historian", "🏛️", "Historien", "Historian", "Lire une page d'histoire des substances.", "Read a substance history page.", D, listOf(TrophyEvent.HISTOIRE_READ)),
            Trophy("neuro", "🧠", "Neuro-curieux", "Neuro-curious", "Ouvrir les neurotransmetteurs et l'index des effets.", "Open neurotransmitters and the effects index.", D, listOf(TrophyEvent.NEURO_READ, TrophyEvent.EFFECTS_READ), 2),
            Trophy("labs", "🔬", "Cobaye", "Test pilot", "Visiter TakoLabs.", "Visit TakoLabs.", D, listOf(TrophyEvent.LABS_READ)),
            Trophy("trophy-hunter", "🥇", "Chasseur de trophées", "Trophy hunter", "Ouvrir la page des trophées.", "Open the trophies page.", D, listOf(TrophyEvent.TROPHIES_READ)),
            Trophy("partygoer", "🪩", "Mode fête", "Party mode", "Trouver le mode caché de l'accueil.", "Find the hidden mode on the home page.", D, listOf(TrophyEvent.PARTY_MODE)),
            Trophy("welcome-back", "🎞️", "Rembobinage", "Rewind", "Revoir l'animation de présentation.", "Replay the intro animation.", D, listOf(TrophyEvent.ONBOARDING_REPLAY)),
            Trophy("harm-reduction", "🧯", "Réflexes RdR", "HR reflexes", "Lire la réduction des risques et les alertes.", "Read harm reduction and alerts.", D, listOf(TrophyEvent.RESOURCES_READ, TrophyEvent.ALERTS_READ), 2),
            Trophy("craving", "💡", "Parade", "Counter-move", "Ouvrir les astuces craving.", "Open the craving tips.", D, listOf(TrophyEvent.TIPS_READ)),
            Trophy("self-check", "✅", "Point honnête", "Honest check-in", "Remplir le questionnaire DUDIT.", "Complete the DUDIT questionnaire.", S, listOf(TrophyEvent.DUDIT_DONE)),
            Trophy("goal", "🎯", "Cap fixé", "Course set", "Fixer un objectif de sevrage.", "Set a quitting goal.", S, listOf(TrophyEvent.GOAL)),
            Trophy("measured", "🧮", "Au gramme près", "To the milligram", "Utiliser le calcul de pureté ou d'alcoolémie.", "Use the purity or blood-alcohol calculator.", S, listOf(TrophyEvent.PURITY_CALC, TrophyEvent.ALCOHOL_CALC)),
            Trophy("off-180", "⛰️", "Six mois", "Six months", "180 jours de pause.", "A 180-day break.", S, count = 180, metric = Trophy.Metric.DAYS_OFF),
            Trophy("off-365", "🎆", "Une année", "A year", "365 jours de pause.", "A 365-day break.", S, count = 365, metric = Trophy.Metric.DAYS_OFF),
            Trophy("note-stylist", "🎨", "Décorateur", "Decorator", "Donner un thème ou une couleur à une note.", "Give a note a theme or a colour.", J, listOf(TrophyEvent.NOTE_THEME)),
            Trophy("note-photo", "📷", "Album", "Album", "Glisser une photo dans une note.", "Drop a photo into a note.", J, listOf(TrophyEvent.NOTE_PHOTO)),
            Trophy("sessions-500", "🗄️", "Bibliothécaire", "Librarian", "500 sessions dans le journal.", "500 sessions in the journal.", J, count = 500, metric = Trophy.Metric.SESSIONS),
            Trophy("cloud", "☁️", "Au chaud", "Safe and sound", "Ouvrir TakoCloud et la boîte de réception.", "Open TakoCloud and the inbox.", J, listOf(TrophyEvent.SYNC, TrophyEvent.INBOX_READ), 2),
            Trophy("mention", "📣", "Mention", "Mention", "Identifier quelqu'un avec son arobase.", "Tag someone with their @username.", C, listOf(TrophyEvent.MENTION)),
            Trophy("cards", "📖", "Rat de bibliothèque", "Bookworm", "Lire 10 fiches de substances.", "Read 10 substance cards.", D, listOf(TrophyEvent.CARD_READ), 10),
        )

        fun find(id: String): Trophy? = all.firstOrNull { it.id == id }
    }
}
