package com.takohelp.takologs.core

import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.notify.Planned
import com.takohelp.takologs.notify.Planner
import com.takohelp.takologs.ui.FantasyTheme
import com.takohelp.takologs.ui.screens.AddRequest
import com.takohelp.takologs.ui.screens.pickTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Message de la discussion avec TakoAI. `link` : page proposée sous la réponse. La photo et les prises annulables
 * (`added`) restent en mémoire, elles ne sont jamais enregistrées.
 */
class ChatTurn(
    val id: String = newId(), val role: String, val content: String, val at: Long = System.currentTimeMillis(),
    val link: String? = null, val photo: ByteArray? = null, val added: List<String> = emptyList(),
) {
    val mine: Boolean get() = role == "user"
    fun toJson(): JSONObject = JSONObject().put("id", id).put("role", role).put("content", content).put("at", at).put("link", link ?: "")
    companion object { fun from(o: JSONObject) = ChatTurn(o.optString("id"), o.optString("role"), o.optString("content"), o.optLong("at"), o.str("link")?.ifEmpty { null }) }
}

/** Ce que TakoAI a changé dans l'app, gardé pour que rien ne se fasse en silence. */
data class AIAction(val at: Long, val text: String)

/**
 * TakoAI (Features/Chat.swift et TakoAIActions.swift de l'app iPhone) : la discussion, le contexte joint à une question,
 * et tout ce que l'app sait faire sans réseau (prises, notes, rappels, thèmes, recherche, navigation).
 */
class TakoAssistant(private val app: TakoApp, private val opens: (String) -> Boolean = { DevMode.matches(it) }) {
    private val _turns = MutableStateFlow<List<ChatTurn>>(emptyList())
    val turns: StateFlow<List<ChatTurn>> = _turns
    private val _actions = MutableStateFlow<List<AIAction>>(emptyList())
    val actions: StateFlow<List<AIAction>> = _actions
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy
    /** Question écrite ailleurs (accueil), envoyée à l'ouverture de la discussion. */
    val draft = MutableStateFlow<String?>(null)

    private var file: File? = null
    private val saving = Any()

    /** Le leurre a sa propre discussion, une démonstration n'en garde aucune. */
    fun bind(d: Disguise) = synchronized(saving) {
        file = when (d) { Disguise.NONE -> File(app.filesDir, "takoai.json"); Disguise.DECOY -> File(app.filesDir, "takoai-alt.json"); Disguise.DEMO -> null }
        val o = runCatching { JSONObject(file!!.readText()) }.getOrDefault(JSONObject())
        _turns.value = o.optJSONArray("turns").mapObjects { ChatTurn.from(it) }
        _actions.value = o.optJSONArray("actions").mapObjects { AIAction(it.optLong("at"), it.optString("text")) }
    }

    private fun save() {
        val target = file ?: return
        app.appScope.launch(Dispatchers.IO) {
            synchronized(saving) {
                if (target != file) return@synchronized
                val o = JSONObject().put("turns", JSONArray().also { a -> _turns.value.takeLast(40).forEach { a.put(it.toJson()) } })
                    .put("actions", JSONArray().also { a -> _actions.value.take(300).forEach { a.put(JSONObject().put("at", it.at).put("text", it.text)) } })
                runCatching { target.writeText(o.toString()) }
            }
        }
    }

    fun clear() { _turns.value = emptyList(); save() }
    fun clearActions() { _actions.value = emptyList(); save() }
    /** Efface tout, y compris les fichiers. */
    fun erase() { _turns.value = emptyList(); _actions.value = emptyList(); synchronized(saving) { file?.delete() } }

    private fun add(t: ChatTurn) { _turns.update { it + t }; save() }
    private fun say(text: String, link: String? = null, added: List<String> = emptyList()) = add(ChatTurn(role = "assistant", content = text, link = link, added = added))
    private fun log(text: String) { _actions.update { listOf(AIAction(System.currentTimeMillis(), text)) + it }; save() }

    /** Réponse trouvée sur le téléphone. `open` : page à ouvrir tout de suite ; `link` : page proposée sous la réponse ; `question` : une question reste à poser à TakoAI. */
    class Reply(val text: String, val open: String? = null, val link: String? = null, val added: List<String> = emptyList(), val question: Boolean = false)

    /** Envoie une demande. Renvoie la page à ouvrir quand la demande en ouvre une. L'attente du serveur survit à la fermeture de l'écran. */
    suspend fun send(raw: String, photo: ByteArray? = null): String? {
        val text = raw.trim()
        if (text.isEmpty() || !_busy.compareAndSet(false, true)) return null
        var waiting = false
        try {
            if (withContext(Dispatchers.Default) { opens(text) }) {
                app.prefs.setDeveloper(true)
                say(tl("🛠️ Espace développeur débloqué, tous les thèmes sont ouverts. Tu le retrouves en bas de l’onglet Plus.", "🛠️ Developer space unlocked, every theme is open. It’s at the bottom of the More tab."), "developer")
                return null
            }
            if (DevMode.looksLikeCode(text)) {
                say(tl("Ce code n’ouvre rien ici. Je ne l’ai ni gardé ni envoyé. Si c’était une question, écris-la avec des espaces.", "This code doesn’t open anything here. I didn’t keep or send it. If it was a question, write it with spaces."))
                return null
            }
            app.trophies.event(TrophyEvent.ASK_AI)
            add(ChatTurn(role = "user", content = text, photo = photo))
            withContext(Dispatchers.Default) { app.ensureCatalog() }
            urgent(text)?.let { say(it, "resources") }
            if (photo == null) local(text)?.let { r -> say(r.text, r.link, r.added); if (!r.question) return r.open }
            waiting = true
            app.appScope.launch { try { ask(text, photo != null) } finally { _busy.value = false } }
            return null
        } finally { if (!waiting) _busy.value = false }
    }

    private suspend fun ask(text: String, photo: Boolean) {
        val cited = mentioned(text).map { it.name }
        val mix = if (cited.isEmpty()) "" else mixNote(cited + live())?.let { "$it\n\n" }.orEmpty()
        val answer = try {
            AIService.reply(app.account.baseUrl(), _turns.value, context(text)) + if (photo) "\n\n" + tk("chat.photoHint") else ""
        } catch (e: CancellationException) { throw e } catch (_: Exception) {
            if (photo) tk("chat.photoFail") else tk("chat.error") + " " + tl("En cas d’urgence : 15 ou 112.", "In an emergency, call 112.")
        }
        say(mix + answer)
    }

    /** Retire les prises que cette réponse vient d'ajouter, et la session créée pour elles si elle est vide. */
    fun undo(t: ChatTurn) {
        val session = app.journal.experiences.firstOrNull { e -> e.ingestions.any { it.id in t.added } }
        t.added.forEach { app.journal.deleteIngestion(it) }
        app.journal.experience(session?.id)?.let { e -> if (e.ingestions.isEmpty() && e.timedNotes.isEmpty() && e.notes.isBlank() && session!!.ingestions.size == t.added.size) app.journal.deleteExperience(e.id) }
        _turns.update { l -> l.map { if (it.id == t.id) ChatTurn(t.id, t.role, t.content, t.at) else it } }
        log(tl("Ajout annulé", "Addition undone"))
        say(tl("C’est annulé, le journal est revenu comme avant.", "Undone, your journal is back as it was."))
    }

    // ---------------------------------------------------------------- Contexte

    /** Substances citées dans le message : mots seuls, puis paires (« 2C B », « protoxyde d'azote »). */
    fun mentioned(text: String): List<Substance> {
        val w = text.split(Regex("[^\\p{L}\\p{N}-]+")).filter { it.length >= 2 }
        val pairs = w.zipWithNext()
        return (w + pairs.map { (a, b) -> "$a $b" } + pairs.map { (a, b) -> "$a-$b" }).filterNot { norm(it) in COMMON }.mapNotNull { app.catalog.find(it) }.distinctBy { it.slug }.take(5)
    }

    private fun live(): List<String> = app.journal.liveSession()?.active.orEmpty().map { it.ingestion.substanceName }

    private fun mixNote(names: List<String>): String? = app.catalog.interactions(names).take(4).takeIf { it.isNotEmpty() }?.joinToString("\n") {
        if (it.level == Catalog.Level.DANGEROUS) "⚠️ **${it.a} + ${it.b}** : " + tl("combinaison dangereuse", "dangerous combination") else "🟠 **${it.a} + ${it.b}** : " + tl("prudence", "caution")
    }

    private fun shown(i: Ingestion) = "${i.substanceName} ${i.dose?.let(::fmtNumber) ?: "?"} ${i.doseUnit}"

    /** Ce qui part avec la question. Journal, traitements et profil : seulement avec l'accord donné dans la discussion ou les réglages. */
    fun context(text: String): String = buildList {
        val s = app.prefs.settings.value
        val real = app.journal.isReal
        add(tl("Contexte de l’app TakoLogs (privé, ne pas réciter tel quel) :", "TakoLogs app context (private, do not recite verbatim):"))
        if (real && s.lock.aiProfile && s.name.isNotBlank()) add(tl("Prénom de l’utilisateur : ${s.name}.", "User’s first name: ${s.name}."))
        add(tl("Date et heure : ", "Date and time: ") + L10n.dateTime(System.currentTimeMillis()))
        if (s.aiJournalConsent) {
            if (real && s.lock.aiProfile) app.prefs.profile.value.summary.takeIf { it.isNotEmpty() }?.let { add(tl("Profil : ", "Profile: ") + it) }
            app.journal.liveSession()?.let { l ->
                add(tl("Session en cours : ", "Current session: ") + l.active.joinToString(" ; ") { a ->
                    val m = (System.currentTimeMillis() - a.ingestion.ingestionTime) / 60_000
                    shown(a.ingestion) + " ${a.ingestion.route}, " + tl("il y a $m min", "$m min ago") + ", " + CurveMath.phaseLabel(CurveMath.phase(a.params, m.toDouble()))
                })
            }
            app.journal.experiences.flatMap { it.ingestions }.sortedByDescending { it.ingestionTime }.take(12).takeIf { it.isNotEmpty() }
                ?.let { l -> add(tl("Dernières prises : ", "Recent doses: ") + l.joinToString(", ") { L10n.shortDate(it.ingestionTime) + " " + shown(it) }) }
            app.journal.db.value.tolerance.take(8).takeIf { it.isNotEmpty() }
                ?.let { l -> add(tl("Tolérance : ", "Tolerance: ") + l.joinToString(", ") { it.substanceName + tl(" (dernière prise ", " (last dose ") + it.lastTakenDate + ")" }) }
        } else add(tl("L’utilisateur n’a pas autorisé l’accès à son journal : ne suppose rien sur ses données.", "The user did not allow access to their journal: assume nothing about their data."))
        val cited = mentioned(text)
        for (c in cited) add(buildString {
            append(tl("Fiche ", "Card ") + "${c.displayName} [${c.displayClass}]")
            c.doses.firstOrNull()?.let { d -> append(" — ${Route.label(Route.normalize(d.route))} (${d.unit}) : " + listOf("threshold" to d.threshold, "light" to d.light, "common" to d.common, "strong" to d.strong, "heavy" to d.heavy).filter { it.second > 0 }.joinToString(", ") { (k, v) -> tk("dose.$k") + " " + fmtNumber(v) }) }
            fun range(l: List<Double>) = l.takeIf { it.isNotEmpty() }?.let { r -> listOf(r.first(), r.last()).distinct().joinToString("–") { fmtDuration(it) } }
            range(c.onsetMin)?.let { append(tl(" — montée : ", " — onset: ") + it) }
            range(c.totalMin)?.let { append(tl(" — durée totale : ", " — total: ") + it) }
            if (c.interactionsDangerous.isNotEmpty()) append(tl(" — mélanges dangereux : ", " — dangerous mixes: ") + c.interactionsDangerous.take(8).joinToString(", "))
            if (c.interactionsCaution.isNotEmpty()) append(tl(" — prudence : ", " — caution: ") + c.interactionsCaution.take(6).joinToString(", "))
            c.displayRisks.take(3).takeIf { it.isNotEmpty() }?.let { append(tl(" — risques : ", " — risks: ") + it.joinToString(" / ")) }
            if (s.aiJournalConsent && real) app.prefs.profile.value.medicationWarnings(c).takeIf { it.isNotEmpty() }?.let { append(tl(" — ALERTE PROFIL : ", " — PROFILE ALERT: ") + it.joinToString(" ")) }
        })
        mixNote(cited.map { it.name } + if (s.aiJournalConsent) live() else emptyList())?.let { add(tl("Interactions calculées par l’app : ", "Interactions computed by the app: ") + it) }
        add(tl(
            "Règles : réponses courtes (5 à 8 phrases), concrètes, en **gras** pour l’essentiel. Appuie-toi sur les fiches ci-dessus plutôt que sur ta mémoire. Rappelle les signes d’urgence (15 ou 112) si la situation l’exige. Jamais d’incitation, jamais de jugement.",
            "Rules: short answers (5–8 sentences), concrete, **bold** for key points. Rely on the cards above rather than memory. Mention emergency signs (112) when needed. Never encourage, never judge.",
        ))
    }.joinToString("\n")

    // ---------------------------------------------------------------- Demandes comprises sans réseau

    /** Signes de gravité : les bons numéros s'affichent tout de suite, avec ou sans réseau. */
    private fun urgent(text: String): String? {
        val n = norm(text).replace('’', '\'')
        return when {
            DISTRESS.any { it in n } -> tl(
                "💛 Tu comptes. Si tu penses à te faire du mal, appelle le **3114** : gratuit, confidentiel, jour et nuit. En danger immédiat, le **15** ou le **112**.",
                "💛 You matter. If you’re thinking about hurting yourself, call or text a crisis line now (**988** in the US and Canada, **116 123** in the UK, **3114** in France). In immediate danger, call **112** or your local emergency number.",
            )
            EMERGENCY.any { it in n } -> tl(
                "🚨 Une personne qui ne se réveille pas, respire mal, convulse ou a très chaud : appelle le **15** ou le **112** maintenant. Couche-la sur le côté, reste avec elle, dis ce qui a été pris et quand. Les secours sont là pour soigner.",
                "🚨 Someone who won’t wake up, breathes badly, has a seizure or is overheating: call **112** (or your local emergency number) now. Lay them on their side, stay with them, say what was taken and when.",
            )
            else -> null
        }
    }

    /** Réponse sans réseau, ou null si la question doit partir à TakoAI. */
    fun local(text: String): Reply? {
        val n = norm(text).replace('’', '\'')
        return theme(n) ?: color(n) ?: card(text, n) ?: whereAmI(n) ?: stats(n) ?: refuseDelete(n) ?: newSession(n) ?: note(text) ?: remind(text, n) ?: search(n) ?: page(n) ?: doses(text, n)
    }

    private fun starts(n: String, vararg w: String) = w.any { n == it || n.startsWith("$it ") }

    /** Un ordre, pas une question qui contient le même mot (« de quelle couleur est… »). */
    private fun asked(n: String) = starts(n, "mets", "met", "passe", "change", "active", "applique", "theme", "couleur", "set", "use", "switch", "make", "turn", "color", "colour") || WISH.containsMatchIn(n)

    private fun theme(n: String): Reply? {
        if (!asked(n)) return null
        val named = "theme" in n
        val f = THEMES.firstOrNull { (k, _, alone) -> (named || alone) && Regex("(^|[^a-z0-9])${Regex.escape(k)}").containsMatchIn(n) }?.let { FantasyTheme.find(it.second) }
            ?: (if (named) FantasyTheme.entries.firstOrNull { norm(it.label) in n } else null) ?: return null
        if (!f.unlocked()) {
            val t = Trophies.all.firstOrNull { it.id == f.trophy }
            return Reply(tl("🔒 Le thème **${f.label}** est verrouillé. Il s’ouvre avec le trophée « ${t?.title.orEmpty()} » : ${t?.detail.orEmpty()}", "🔒 The **${f.label}** theme is locked. It opens with the “${t?.title.orEmpty()}” trophy: ${t?.detail.orEmpty()}"), link = "trophies")
        }
        app.pickTheme(f.id)
        log(tl("Thème ${f.label} activé", "${f.label} theme on"))
        return Reply(tl("${f.emoji} Thème **${f.label}** activé.", "${f.emoji} **${f.label}** theme on."), link = "customize")
    }

    private fun color(n: String): Reply? {
        if (!asked(n)) return null
        val (name, hue) = COLORS.firstOrNull { (w, _) -> Regex("\\b$w\\b").containsMatchIn(n) } ?: return null
        app.prefs.update { it.copy(fantasy = "", hue = hue, look = it.look.copy(accent = "", ground1 = "", ground2 = "", ground3 = "")) }
        log(tl("Couleur de l’app : $name", "App colour: $name"))
        return Reply(tl("🎨 C’est fait, l’app est passée en **$name**.", "🎨 Done, the app is now **$name**."), link = "customize")
    }

    private fun card(text: String, n: String): Reply? {
        if (!starts(n, "ouvre", "open", "fiche", "montre", "show", "affiche")) return null
        val s = mentioned(text).firstOrNull() ?: return null
        return Reply(tl("📖 J’ouvre la fiche **${s.displayName}**.", "📖 Opening **${s.displayName}**."), "substance/${s.slug}")
    }

    private fun whereAmI(n: String): Reply? {
        if (listOf("ou j'en suis", "ou en est ma session", "ma session en cours", "where am i").none { it in n }) return null
        val l = app.journal.liveSession() ?: return Reply(tl("Aucune session en cours.", "No session running."))
        val now = System.currentTimeMillis()
        return Reply(l.active.joinToString("\n") { a ->
            "• **${a.ingestion.substanceName}** : ${CurveMath.phaseLabel(CurveMath.phase(a.params, (now - a.ingestion.ingestionTime) / 60_000.0))}, " + tl("fin vers ", "ends around ") + L10n.time(a.end)
        }, link = "session/${l.experience.id}")
    }

    private fun stats(n: String): Reply? {
        if (!Regex("^(\\w+ )?(mes |my )stat(s|istiques|istics)\\b|^stat(s|istiques|istics)$").containsMatchIn(n)) return null
        val all = app.journal.experiences.flatMap { it.ingestions }
        if (starts(n, "ouvre", "open", "montre", "show", "va")) return Reply(tl("📊 J’ouvre tes statistiques.", "📊 Opening your stats."), "stats")
        if (all.isEmpty()) return Reply(tk("home.cardsStatsEmpty"))
        val days = all.map { L10n.longDate(it.ingestionTime) }.distinct().size
        val top = all.groupingBy { it.substanceName }.eachCount().entries.sortedByDescending { it.value }.take(3).joinToString(", ") { "${it.key} (${it.value})" }
        return Reply(tl("📊 **${app.journal.experiences.size} sessions**, ${all.size} prises sur $days jours.\nLe plus noté : $top.", "📊 **${app.journal.experiences.size} sessions**, ${all.size} doses over $days days.\nMost logged: $top."), link = "stats")
    }

    /** L'assistant ne supprime jamais rien : ce geste reste à l'utilisateur, avec sa confirmation. */
    private fun refuseDelete(n: String): Reply? = if (!starts(n, "supprime", "efface", "delete", "remove")) null else Reply(tl(
        "🛡️ Je ne supprime rien moi-même. Ouvre la session dans **Logs**, puis « Supprimer » : une confirmation te sera demandée.",
        "🛡️ I never delete anything myself. Open the session in **Logs**, then “Delete”: you’ll be asked to confirm."), link = "logs")

    private fun newSession(n: String): Reply? {
        if (!Regex("^((cree|creer|commence|demarre|lance|start|create) (une |a )?(nouvelle |new )?session|((ouvre|open) )?((une|a) )?(nouvelle|new) session)\\b").containsMatchIn(n)) return null
        val e = app.journal.newSession()
        log(tl("Session créée : ${e.title}", "Session created: ${e.title}"))
        return Reply(tl("🆕 **${e.title}** est créée, je l’ouvre.", "🆕 **${e.title}** created, opening it."), "session/${e.id}")
    }

    private fun note(text: String): Reply? {
        val lower = text.lowercase()
        val head = listOf("ajoute une note :", "ajoute une note:", "ajoute une note", "note :", "note:", "add a note:", "add a note").firstOrNull { lower.startsWith(it) } ?: return null
        val body = text.drop(head.length).trim().trimStart(':').trim().ifEmpty { return Reply(tl("Que veux-tu noter ? Par exemple « note : j’ai chaud ».", "What should I write down? For example “note: feeling warm”.")) }
        val e = app.journal.recentExperience() ?: return Reply(tl("Aucune session récente pour y mettre cette note. Dis « nouvelle session » d’abord.", "No recent session for this note. Say “new session” first."))
        app.journal.addNote(e.id, TimedNote(text = body))
        log(tl("Note ajoutée à « ${e.title} »", "Note added to “${e.title}”"))
        return Reply(tl("📝 Note ajoutée à **${e.title}** (${L10n.time(System.currentTimeMillis())}).", "📝 Note added to **${e.title}** (${L10n.time(System.currentTimeMillis())})."), link = "session/${e.id}")
    }

    /** « Rappelle-moi dans 30 min de boire de l'eau ». */
    private fun remind(text: String, n: String): Reply? {
        if (!n.startsWith("rappelle") && !n.startsWith("remind")) return null
        val (minutes, m) = delay(text) ?: return Reply(tl("Dis-moi quand : par exemple « rappelle-moi dans 30 min de boire de l’eau ».", "Tell me when: e.g. “remind me in 30 min to drink water”."))
        if (minutes !in 1..48 * 60) return Reply(tl("Choisis entre 1 minute et 48 heures.", "Pick between 1 minute and 48 hours."))
        // « … dans 30 min de boire » ou « … de boire dans 30 min ».
        val before = text.substring(0, m.first).replace(Regex("^\\S+(\\s+me\\b)?|\\s+(dans|in|à|at|vers)\\s*$", RegexOption.IGNORE_CASE), "")
        val what = listOf(text.substring(m.last + 1), before).map { it.trim(' ', ',', '.', '!').replace(Regex("^(de |d['’]|pour |que |to |for )", RegexOption.IGNORE_CASE), "").trim() }.firstOrNull { it.isNotEmpty() } ?: tl("point sur ta session", "check in on your session")
        val at = System.currentTimeMillis() + minutes * 60_000
        val hide = app.prefs.settings.value.hideNotifications
        Planner.remind(app, Planned("tako-" + newId(), at, if (hide) "TakoLogs" else "⏰ " + what.replaceFirstChar { it.uppercase() }, if (hide) tl("Nouveau rappel.", "New reminder.") else tl("Rappel demandé à TakoAI.", "Reminder set with TakoAI."), "checkin"))
        log(tl("Rappel à ${L10n.time(at)} : $what", "Reminder at ${L10n.time(at)}: $what"))
        return Reply(tl("⏰ C’est noté : rappel vers **${L10n.time(at)}**, $what.", "⏰ Done: reminder around **${L10n.time(at)}**, $what."))
    }

    /** Délai demandé, en minutes, et sa place dans la phrase : « 30 min », « 1 h 30 », « une demi-heure », « à 22 h ». */
    private fun delay(text: String): Pair<Long, IntRange>? {
        val i = RegexOption.IGNORE_CASE
        Regex("(?<=\\s(?:à|a|at|vers)\\s)(\\d{1,2})\\s*(?:h|:)\\s*(\\d{2})?\\b", i).find(text)?.let { m ->
            val now = java.time.ZonedDateTime.now()
            val h = m.groupValues[1].toInt(); val min = m.groupValues[2].toIntOrNull() ?: 0
            if (h > 23 || min > 59) return null
            val at = now.withHour(h).withMinute(min).withSecond(0).let { if (it.isAfter(now)) it else it.plusDays(1) }
            return java.time.Duration.between(now, at).toMinutes().coerceAtLeast(1) to m.range
        }
        Regex("(\\d{1,2})\\s*h\\s*(\\d{2})\\b", i).find(text)?.let { return it.groupValues[1].toLong() * 60 + it.groupValues[2].toLong() to it.range }
        Regex("(\\d{1,6})\\s*(minutes?|min|mn|heures?|hours?|h)\\b", i).find(text)?.let { return it.groupValues[1].toLong() * (if (it.groupValues[2].startsWith("h", true)) 60 else 1) to it.range }
        Regex("\\b(une )?demi[- ]heure\\b|\\bhalf (an )?hour\\b", i).find(text)?.let { return 30L to it.range }
        return Regex("\\b(une heure|an hour)\\b", i).find(text)?.let { 60L to it.range }
    }

    private fun search(n: String): Reply? {
        if (!starts(n, "cherche", "recherche", "retrouve", "search", "find")) return null
        val q = n.split(' ').drop(1).filterNot { it in SMALL }.joinToString(" ")
        if (q.isEmpty()) return Reply(tl("Que veux-tu chercher ?", "What should I look for?"))
        val hits = app.journal.experiences.filter { e -> (listOf(e.title, e.notes, e.location) + e.timedNotes.map { it.text } + e.ingestions.map { it.substanceName }).any { q in norm(it) } }
        if (hits.isEmpty()) return Reply(tl("🔎 Rien trouvé pour « $q ».", "🔎 Nothing found for “$q”."))
        return Reply(tl("🔎 ${hits.size} session(s) trouvée(s) :\n", "🔎 ${hits.size} session(s) found:\n") + hits.take(5).joinToString("\n") { "• **${it.title}**, ${L10n.shortDate(it.lastActivity)}" }, link = "session/${hits.first().id}")
    }

    private fun page(n: String): Reply? {
        if (Regex("^(ouvre|cree|creer|prepare|genere|fais|montre|open|create|make|show)\\b.*\\b(rapport|report)\\b").containsMatchIn(n)) return Reply(tl("📄 J’ouvre le rapport pour un médecin : choisis la période, relis-le, puis partage-le si tu veux.", "📄 Opening the doctor report: pick the period, check it, then share it if you want."), "report")
        if (!starts(n, "ouvre", "va", "open", "go to", "go", "montre", "show", "affiche")) return null
        val (_, route, name) = PAGES.firstOrNull { (k, _, _) -> k in n } ?: return null
        return Reply(tl("➡️ J’ouvre **${name()}**.", "➡️ Opening **${name()}**."), route)
    }

    /** « Ajoute 100 mg de caféine et 1 g de magnésium », avec la voie (« par le nez ») et l'heure (« il y a 20 min ») si elles sont dites. */
    private fun doses(text: String, n: String): Reply? {
        val polite = starts(n, "tu peux ajouter", "peux-tu ajouter", "peux tu ajouter", "can you add")
        val told = starts(n, "j'ai pris", "j'ai bu", "i took", "i drank")
        if (!polite && !told && !starts(n, "ajoute", "add", "log", "note")) return null
        var rest = n
        val route = ROUTES.firstNotNullOfOrNull { (r, name) -> r.find(rest)?.let { rest = rest.replace(r, " "); name } }
        val ago = Regex("\\b(?:il y a |depuis )?(\\d+)\\s*(minutes?|min|heures?|hours?|h)\\b(?:\\s*ago)?").find(rest)?.let { m ->
            rest = rest.replace(m.value, " "); m.groupValues[1].take(4).toLong() * if (m.groupValues[2].startsWith("h")) 60 else 1
        } ?: 0
        val found = DOSE.findAll(rest.trim()).toList()
        if (found.isEmpty()) {
            // Substance reconnue mais quantité absente ou incomprise : la saisie s'ouvre, rien n'est deviné.
            if (!polite && ('?' in n || !starts(n, "ajoute", "add", "log"))) return null
            val s = mentioned(text).firstOrNull() ?: return null
            return Reply(tl("Il me manque la quantité. J’ouvre la saisie pour **${s.displayName}**.", "I’m missing the amount. Opening the form for **${s.displayName}**."), AddRequest(exp = app.journal.recentExperience()?.id, slug = s.slug).path)
        }
        // « J'ai pris 100 mg de… et je me sens mal » : la phrase demande une réponse, pas une saisie.
        if (told && ('?' in n || DOSE.replace(rest, " ").split(Regex("[^\\p{L}]+")).count { it.length > 1 && it !in SMALL } > 3)) return null
        var target = app.journal.recentExperience()?.id
        val ids = mutableListOf<String>(); val lines = mutableListOf<String>(); val names = mutableListOf<String>(); val warn = mutableListOf<String>()
        for (m in found) {
            val dose = m.groupValues[1].let { NUMBERS[it] ?: it.replace(',', '.').toDouble() }
            val unit = UNITS.firstOrNull { (r, _) -> r.matches(m.groupValues[2]) }?.second ?: m.groupValues[2]
            val raw = m.groupValues[3].trim()
            val s = app.catalog.find(raw)
            val name = s?.name ?: written(text, raw).replaceFirstChar { it.uppercase() }
            val r = route ?: app.prefs.lastDose(name)?.third ?: s?.doses?.firstOrNull()?.route?.let { Route.normalize(it) } ?: "Orale"
            val i = Ingestion(substanceName = name, slug = s?.slug, route = r, dose = dose, doseUnit = unit, ingestionTime = System.currentTimeMillis() - ago * 60_000)
            target = app.journal.add(i, target)
            ids += i.id; names += name; lines += "${fmtNumber(dose)} $unit ${s?.displayName ?: name} (${Route.label(r).lowercase()})"
            if (app.catalog.doseLevel(s, dose, unit, r) == DoseLevel.HEAVY) warn += tk("risk.heavyBody", "name" to (s?.displayName ?: name))
            if (app.journal.isReal) warn += app.prefs.profile.value.medicationWarnings(s)
        }
        log(tl("Prise ajoutée : ", "Dose added: ") + lines.joinToString(", "))
        val mix = mixNote(names + live())
        return Reply("✅ ${tk("ai.done")} : " + lines.joinToString(", ") + (mix?.let { "\n\n$it" } ?: "") + (if (warn.isEmpty()) "" else "\n\n⚠️ " + warn.distinct().joinToString("\n⚠️ ")), link = "session/$target", added = ids, question = '?' in n && !polite)
    }

    /** Un nom inconnu du catalogue garde les accents écrits par l'utilisateur. */
    private fun written(text: String, raw: String): String {
        val words = text.split(Regex("[\\s,.;]+")); val n = raw.split(' ').size
        return words.windowed(n).map { it.joinToString(" ") }.firstOrNull { norm(it).substringAfter('\'') == raw || norm(it) == raw }?.let { if (norm(it) == raw) it else it.drop(it.length - raw.length) } ?: raw
    }

    private companion object {
        val WISH = Regex("\\b(peux[- ]tu|tu peux|je veux|je voudrais|j'aimerais|can you|i want|i'd like)\\b.*\\b(mettre|passer|changer|activer|theme|couleur|l'app|set|switch|the app|color|colour)\\b")
        val NUMBERS = mapOf("un" to 1.0, "une" to 1.0, "deux" to 2.0, "trois" to 3.0, "quatre" to 4.0, "cinq" to 5.0, "a" to 1.0, "an" to 1.0, "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0)
        /** Unités de l'app, telles qu'on les dit. */
        val UNITS = listOf(
            Regex("ug|mcg|\\u00b5g|\\u03bcg|microgrammes?|micrograms?") to "µg", Regex("mg|milligrammes?|milligrams?") to "mg", Regex("g|gr|grammes?|grams?") to "g", Regex("ml|millilitres?|milliliters?") to "ml", Regex("cl|centilitres?") to "cl",
            Regex("verres?|glass(?:es)?") to "verre", Regex("comprimes?|cachets?|gelules?|pilules?|tablets?|pills?") to "comprimé", Regex("bouffees?|taffes?|lattes?|puffs?|hits?") to "bouffée", Regex("unites?|units?") to "unité",
        )
        val DOSE = Regex("(\\d+(?:[.,]\\d+)?|\\b(?:${NUMBERS.keys.sortedByDescending { it.length }.joinToString("|")})\\b)\\s*(${UNITS.joinToString("|") { it.first.pattern }})\\s+(?:de |d'|of )?\\s*([\\p{L}0-9+\\- ]+?)(?=\\s+et\\s|\\s+and\\s|\\s*[,;:.!?]|\\s*$)")
        /** Mot reconnu, thème, et s'il suffit sans le mot « thème » (« mets noël ») : LSD ou weed sont aussi des substances. */
        val THEMES = listOf(
            Triple("cuir noir", "cuirnoir", true), Triple("black leather", "cuirnoir", true), Triple("noel", "noel", true), Triple("christmas", "noel", true), Triple("labo", "labo", true), Triple("oled", "oled", true),
            Triple("halloween", "halloween", true), Triple("neon", "neon", true), Triple("galax", "galaxie", true), Triple("camel", "camel", true), Triple("amour", "amour", false), Triple("love", "amour", false),
            Triple("eden", "eden", false), Triple("gta", "gta6", false), Triple("vice city", "gta6", false), Triple("gold", "gold", false), Triple("breaking", "breakingbad", false), Triple("heisenberg", "breakingbad", false), Triple("matrix", "matrix", false),
            Triple("lgbt", "pride", false), Triple("fierte", "pride", false), Triple("pride", "pride", false), Triple("minimal", "minimal", false), Triple("astronaut", "astronaute", false), Triple("psyche", "lsd", false),
            Triple("neige", "neige", false), Triple("snow", "neige", false), Triple("weed", "weed", false), Triple("cyberpunk", "cyberpunk", false), Triple("develop", "developpeur", false), Triple("hermes", "hermes", false), Triple("cuir", "hermes", false),
            Triple("bolide", "bolide", false), Triple("course", "bolide", false), Triple("coucher", "coucher", false), Triple("sunset", "coucher", false), Triple("bliss", "bliss", false), Triple("purple", "purpledrank", false), Triple("aero", "aero", false),
            Triple("feu", "feu", false), Triple("skeuo", "skeuo", false), Triple("ios 6", "skeuo", false),
        )
        val COLORS = listOf(
            "violet" to 275f, "mauve" to 285f, "purple" to 275f, "rose" to 330f, "pink" to 330f, "rouge" to 4f, "red" to 4f, "orange" to 24f, "terracotta" to 16f, "jaune" to 48f, "or" to 46f, "gold" to 46f, "yellow" to 48f,
            "vert" to 140f, "green" to 140f, "bleu" to 210f, "blue" to 210f, "ocean" to 205f, "turquoise" to 178f, "cyan" to 186f, "sable" to 36f, "sand" to 36f, "noir" to -1f, "black" to -1f, "mono" to -1f, "blanc" to -1f, "white" to -1f,
        )
        val PAGES: List<Triple<String, String, () -> String>> = listOf(
            Triple("pharma", "pharmacy") { tl("Ma pharmacie", "My pharmacy") }, Triple("medic", "pharmacy") { tl("Ma pharmacie", "My pharmacy") },
            Triple("sevrage", "sevrage") { tl("Sevrage", "Quitting") }, Triple("objectif", "sevrage") { tl("Sevrage", "Quitting") }, Triple("goal", "sevrage") { "Quitting" }, Triple("quitting", "sevrage") { "Quitting" },
            Triple("reglage", "settings") { tl("Réglages", "Settings") }, Triple("setting", "settings") { "Settings" }, Triple("astuce", "tips") { tl("Astuces", "Tips") }, Triple("tips", "tips") { "Tips" },
            Triple("tolerance", "tolerance") { tl("Tolérance", "Tolerance") }, Triple("cloud", "cloud") { "TakoCloud" }, Triple("fichier", "cloud") { "TakoCloud" }, Triple("blog", "blog") { "Blog" }, Triple("trophee", "trophies") { tl("Trophées", "Trophies") },
            Triple("trophies", "trophies") { "Trophies" }, Triple("contact", "contacts") { "Contacts" }, Triple("salon", "salon") { "Salon" }, Triple("urgence", "resources") { tl("Aide et urgences", "Help and emergencies") }, Triple("emergency", "resources") { "Help and emergencies" },
            Triple("aide", "resources") { tl("Aide et urgences", "Help and emergencies") }, Triple("help", "resources") { "Help and emergencies" }, Triple("theme", "customize") { tl("Mon TakoLogs", "My TakoLogs") }, Triple("journal", "logs") { "Logs" }, Triple("logs", "logs") { "Logs" },
        )
        val ROUTES = listOf(
            Regex("\\b(en |in )?(sniff\\w*|snort\\w*|intranasal\\w*|nasal\\w*|insuffl\\w*|traces?)\\b|\\bpar le nez\\b") to "Insufflée",
            Regex("\\b(fumee?s?|smoked|en joint)\\b") to "Fumée", Regex("\\b(en )?(vapo\\w*|vaped?)\\b") to "Vaporisée", Regex("\\b(en )?sublingual\\w*\\b|\\bsous la langue\\b") to "Sublinguale",
            Regex("\\b(en )?(rectal\\w*|plug\\w*)\\b") to "Rectale", Regex("\\b(en )?(intraveineu\\w*|intravenous)\\b") to "Intraveineuse", Regex("\\b(en )?intramuscul\\w*\\b") to "Intramusculaire",
            Regex("\\b(a l'|en |par voie )?(oral\\w*|gelules?|parachute|avalee?s?|swallowed)\\b") to "Orale",
        )
        val EMERGENCY = listOf("respire plus", "respire mal", "respire pas", "inconscien", "ne se reveille pas", "reveille plus", "perdu connaissance", "convuls", "overdose", "surdose", "levres bleues", "levres violettes", "not breathing", "unconscious", "won't wake", "seizure", "passed out", "blue lips")
        val DISTRESS = listOf("suicid", "me tuer", "envie de mourir", "en finir avec la vie", "mettre fin a mes jours", "kill myself", "want to die", "end my life")
        /** Mots courants qui sont aussi des alias du catalogue. */
        val COMMON = setOf("sel", "or", "mal", "bien", "ma", "mes", "la", "le", "les", "de", "du", "des", "et", "en", "un", "une", "je", "tu", "il", "on", "to", "in", "at", "my", "me", "is", "it", "am", "do", "go", "so", "no", "ok")
        val SMALL = setOf("la", "le", "les", "une", "un", "session", "sessions", "experience", "the", "my", "mes", "ma", "a", "sur", "avec", "for")
    }
}
