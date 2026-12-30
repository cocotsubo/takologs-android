package com.takohelp.takologs.notify

import android.app.AlarmManager
import android.content.Context
import android.content.SharedPreferences
import com.takohelp.takologs.BuildConfig
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields

/** Notification prévue. `level` : -1 discrète, 0 normale, 1 sécurité. */
data class Planned(val id: String, val at: Long, val title: String, val body: String, val kind: String, val level: Int = 0, val link: String = Planner.link(kind)) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("at", at).put("title", title).put("body", body).put("kind", kind).put("level", level).put("link", link)

    companion object {
        fun from(o: JSONObject) = Planned(o.str("id") ?: "", o.optLong("at"), o.str("title") ?: "", o.str("body") ?: "", o.str("kind") ?: "", o.optInt("level"), o.str("link") ?: "takologs://current")
    }
}

/**
 * Notifications de phase et de suivi, les mêmes que sur iPhone (Core/Notifications.swift et Core/CareScheduler.swift).
 * Le plan est recalculé à chaque changement du journal et gardé sur le téléphone ; une seule alarme sonne, pour la suivante.
 */
object Planner {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    private var job: Job? = null

    private fun sp(ctx: Context): SharedPreferences = ctx.getSharedPreferences("takologs-planned", Context.MODE_PRIVATE)
    private const val PLAN = "list"
    private const val ASKED = "asked"
    private fun read(ctx: Context, key: String): List<Planned> = runCatching { JSONArray(sp(ctx).getString(key, "[]")).mapObjects { Planned.from(it) } }.getOrDefault(emptyList())
    fun pending(ctx: Context): List<Planned> = read(ctx, PLAN) + read(ctx, ASKED)
    private fun keep(ctx: Context, list: List<Planned>, key: String = PLAN) = sp(ctx).edit().putString(key, JSONArray().also { a -> list.forEach { a.put(it.toJson()) } }.toString()).apply()

    /** Rappel demandé à TakoAI, gardé à part : le recalcul du plan ne l'efface pas. */
    @Synchronized
    fun remind(app: TakoApp, p: Planned) { keep(app, read(app, ASKED) + p, ASKED); arm(app) }

    /** Page ouverte en touchant la notification. */
    fun link(kind: String): String = "takologs://" + when (kind) {
        "pharma", "low" -> "pharmacy"
        "tolerance" -> "tolerance"
        "tip", "craving" -> "tips"
        "weekly" -> "logs"
        "update" -> "changelog"
        "story" -> "takoday"
        "testing" -> "labs"
        "lab" -> "alerts"
        "checkin" -> "checkin"
        "notes" -> "note"
        else -> "current"
    }

    /** Recalcule le plan un peu plus tard : plusieurs changements rapprochés ne comptent qu'une fois. */
    fun refresh(app: TakoApp, delayMs: Long = 1_500) {
        job?.cancel()
        job = app.appScope.launch {
            delay(delayMs)
            app.ensureCatalog()
            deliver(app)
            val now = System.currentTimeMillis()
            // Une démonstration ou le leurre ne déclenche rien.
            val s = app.prefs.settings.value
            val list = if (!app.journal.isReal) emptyList() else plan(app.journal.db.value, app.catalog, s, app.pharmacy.items.value, now)
            keep(app, list.filter { it.at > now + 2_000 }.sortedBy { it.at }.take(200))
            if (app.journal.isReal && s.alerts.phases) immediate(app, s, now).forEach { p -> if (fire(app, p.id)) post(app, p) }
            arm(app)
        }
    }

    /** Envoie ce qui est dû. Un rappel vieux de plus de deux heures (téléphone éteint) n'a plus d'intérêt. */
    @Synchronized
    fun deliver(app: TakoApp) {
        val now = System.currentTimeMillis()
        for (key in listOf(PLAN, ASKED)) {
            val (due, later) = read(app, key).partition { it.at <= now + 20_000 }
            if (due.isEmpty()) continue
            keep(app, later, key)
            due.filter { it.at > now - 2 * HOUR }.forEach { post(app, it) }
        }
    }

    /** Arme l'alarme de la prochaine notification. Inexacte : pas besoin de la permission « alarmes exactes ». */
    fun arm(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val p = Reminders.pi(ctx, Reminders.ACTION_PLAN, 510)
        val next = pending(ctx).minOfOrNull { it.at }
        if (next == null) am.cancel(p) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, p)
    }

    private fun post(app: TakoApp, p: Planned) {
        val s = app.prefs.settings.value
        val channel = when { p.level < 0 -> Notifier.CH_QUIET; p.level > 0 && s.more.urgentNotifications -> Notifier.CH_SAFETY; else -> Notifier.CH_SESSION_REMINDERS }
        Notifier.simple(app, 60_000 + (p.id.hashCode() and 0xffff), channel, p.title, p.body, p.link)
        if (app.journal.isReal) app.inbox.add(InboxItem(p.id, p.title, p.body, System.currentTimeMillis(), p.kind))
    }

    /** Vrai la première fois : une alerte de sécurité ne se répète pas. */
    private fun fire(ctx: Context, id: String): Boolean {
        val fired = sp(ctx).getString("fired", "").orEmpty().split('\n').filter { it.isNotEmpty() }
        if (id in fired) return false
        sp(ctx).edit().putString("fired", (fired + id).takeLast(500).joinToString("\n")).apply()
        return true
    }

    fun test(app: TakoApp) = Notifier.simple(app, 59_999, Notifier.CH_SESSION_REMINDERS, "TakoLogs", tl("Les notifications de phase sont actives.", "Phase notifications are on."), "takologs://current")

    // ---------------------------------------------------------------- Le plan

    private fun zone() = ZoneId.systemDefault()
    private fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone()).toLocalDate()
    private fun LocalDate.at(h: Int, m: Int = 0): Long = atTime(LocalTime.of(h, m)).atZone(zone()).toInstant().toEpochMilli()
    private fun nextSunday(now: Long, h: Int, m: Int): Long = day(now).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).let { d -> d.at(h, m).takeIf { it > now } ?: d.plusWeeks(1).at(h, m) }

    /** Tout ce qui est prévu à partir de maintenant pour ce journal. */
    fun plan(db: JournalDB, catalog: Catalog, s: Settings, pharmacy: List<PharmacyItem>, now: Long): List<Planned> = buildList {
        val a = s.alerts
        fun curve(i: Ingestion) = i.curveParams(catalog.substance(i.slug) ?: catalog.find(i.substanceName))
        fun min(m: Double) = (m * 60_000).toLong()
        val sessions = db.experiences.sortedByDescending { it.lastActivity }
        if (a.phases) {
            for (i in db.experiences.flatMap { it.ingestions }.filter { it.ingestionTime > now - DAY }) {
                val c = curve(i)
                val name = i.substanceName
                fun phase(k: NotifyKind, minutes: Double) {
                    if (!a.isOn(k)) return
                    val lead = if (k == NotifyKind.ONSET) minOf(5.0, minutes / 3) else 0.0
                    val at = i.ingestionTime + min(minutes - lead)
                    add(Planned("plan-${k.id}-${i.id}", at, tk("notify.${k.id}", "name" to name, "dename" to deDu(name)), tk("notify.${k.id}Body", "name" to name, "dename" to deDu(name), "time" to L10n.time(at)), k.id))
                }
                phase(NotifyKind.ONSET, c.onset); phase(NotifyKind.PEAK, c.peakStart); phase(NotifyKind.OFFSET, c.peakEnd)
            }
            if (a.isOn(NotifyKind.STORY)) add(Planned("story-weekly-" + day(now), nextSunday(now, 18, 40), tk("notify.storyWeekly"), tk("notify.storyWeeklyBody"), "story", -1))
            val live = sessions.firstOrNull()?.takeIf { it.ingestions.isNotEmpty() && now - it.lastActivity < (s.sessionGapHours * HOUR).toLong() }
            if (live != null) {
                val ings = live.sortedIngestions
                val first = ings.first()
                val last = ings.last()
                val end = maxOf(ings.maxOf { it.ingestionTime + min(curve(it).total) }, now)
                val e = live.id
                fun one(k: NotifyKind, id: String, at: Long, title: String, body: String, level: Int = if (k.urgent) 1 else 0) { if (a.isOn(k)) add(Planned("plan-${k.id}-$id", at, title, body, k.id, level)) }
                if (end > now) for (n in 1..12) (last.ingestionTime + n * HOUR).takeIf { it <= end }?.let { one(NotifyKind.HYDRATE, "$e-$n", it, tk("notify.hydrate"), tk("notify.hydrateBody")) }
                (last.ingestionTime + 3 * HOUR).takeIf { it < end + 60_000 }?.let { one(NotifyKind.IDLE, e, it, tk("notify.idle"), tk("notify.idleBody")) }
                if (end > now) for (n in 1..24) (first.ingestionTime + n * a.notesEvery.coerceAtLeast(15) * 60_000L).takeIf { it <= end }?.let {
                    one(NotifyKind.NOTES, "$e-$n", it, tl("📝 Une note sur ta session ?", "📝 A note on your session?"), tl("Ressenti, effets, environnement : quelques mots suffisent.", "Feelings, effects, setting: a few words are enough."), -1)
                }
                one(NotifyKind.CHECKIN, "$e-${last.id}", last.ingestionTime + min(curve(last).peakStart), tl("🫶 Faire un point ?", "🫶 Check in?"), tl("Comment tu te sens ? Ouvre la session et touche « Faire un point ».", "How do you feel? Open the session and tap “Check in”."))
                if (end > now) one(NotifyKind.DRIVE, e, end, tk("notify.drive"), tk("notify.driveBody"))
                one(NotifyKind.REST, e, end + HOUR, tk("notify.rest"), tk("notify.restBody"))
                ings.firstOrNull { (catalog.substance(it.slug) ?: catalog.find(it.substanceName))?.category in setOf("psychedelic", "dissociative") }?.let { one(NotifyKind.SITTER, e, it.ingestionTime + min(curve(it).onset), tk("notify.sitter"), tk("notify.sitterBody")) }
                day(end + HOUR).let { d -> d.at(11).takeIf { it > end + HOUR } ?: d.plusDays(1).at(11) }.let { one(NotifyKind.STORY, e, it, tk("notify.story"), tk("notify.storyBody"), -1) }
                if (live.tracks.length() == 0) (first.ingestionTime + 20 * 60_000).takeIf { it < end }?.let { one(NotifyKind.MUSIC, e, it, tk("notify.music"), tk("notify.musicBody"), -1) }
            }
        }
        // Suivi : la première session est la plus récente.
        val last = sessions.firstOrNull()?.sortedIngestions?.lastOrNull()
        if (a.followUp && last != null && now - last.ingestionTime < 2 * DAY) {
            val title = sessions.first().title
            val at = awake(last.ingestionTime + min(curve(last).total) + 12 * HOUR)
            add(Planned("care-followup-${sessions.first().id}", at, if (s.name.isBlank()) tl("Comment ça va ?", "How are you?") else tl("Comment ça va, ${s.name} ?", "How are you, ${s.name}?"),
                tl("Ta session « $title » est terminée. Mange, bois, repose-toi. Tu veux noter comment tu te sens ?", "Your session “$title” is over. Eat, drink, rest. Want to note how you feel?"), "checkin", link = "takologs://session/${sessions.first().id}"))
        }
        for (n in 0..4) {
            val d = day(now).plusDays(n.toLong())
            if (a.dailyTip) Tips.ofTheDay(d).let { add(Planned("care-tip-$d", d.at(a.tipHour), "${it.emoji} ${it.title}", it.body, "tip")) }
            if (a.cravingSupport) Tips.ofTheDay(d, Tip.Kind.CRAVING).let { add(Planned("care-craving-$d", d.at(a.cravingHour, 30), tl("Une envie ce soir ?", "A craving tonight?"), "${it.emoji} ${it.title} — ${it.body}", "craving")) }
        }
        if (a.weeklyRecap && db.experiences.isNotEmpty()) {
            val at = nextSunday(now, 19, 0)
            val week = db.experiences.flatMap { it.ingestions }.filter { it.ingestionTime >= at - 7 * DAY }
            val days = week.map { ISO.day(it.ingestionTime) }.distinct().size
            add(Planned("care-weekly-" + day(at), at, tl("Ton bilan de la semaine", "Your weekly recap"),
                if (week.isEmpty()) tl("Aucune prise notée cette semaine.", "No doses logged this week.") else tl("${week.size} prises sur $days jours. Ouvre TakoLogs pour le détail.", "${week.size} doses over $days days. Open TakoLogs for details."), "weekly"))
        }
        if (a.toleranceBack) for (t in db.tolerance.take(20)) {
            val back = runCatching { LocalDate.parse(t.lastTakenDate.take(10)) }.getOrNull()?.plusDays(t.resetDays.toLong()) ?: continue
            add(Planned("care-tol-${t.id}-$back", back.at(11), tl("Tolérance revenue : ${t.substanceName}", "Tolerance back: ${t.substanceName}"),
                tl("Si tu en reprends, repars sur une dose légère : ton corps n’y est plus habitué.", "If you use again, start with a light dose: your body is no longer used to it."), "tolerance"))
        }
        if (a.pharmacyReminders) pharmacy.filter { it.active }.forEach { addAll(stock(it, now)) }
    }.filter { it.at > now }

    /** Entre 10 h et 22 h. */
    private fun awake(ms: Long): Long = Instant.ofEpochMilli(ms).atZone(zone()).let { if (it.hour < 10) it.toLocalDate().at(10) else if (it.hour >= 22) it.toLocalDate().plusDays(1).at(10) else ms }

    /** Stock bas ou épuisé d'un traitement. */
    private fun stock(i: PharmacyItem, now: Long): List<Planned> {
        fun morning(d: Long): Long = day(now).plusDays(d).at(10).let { if (it > now + 60_000) it else day(now).plusDays(d + 1).at(10) }
        fun out(k: Int, at: Long, body: String) = Planned("care-pharma-out-${i.id}-$k-${day(at)}", at, tl("🚨 Rupture de stock : ${i.name}", "🚨 Out of stock: ${i.name}"), body, "low")
        fun low(k: Int, at: Long, title: String, body: String) = Planned("care-pharma-low-${i.id}-$k-${day(at)}", at, title, body, "low")
        val left = fmtNumber(i.stock)
        if (i.stock <= 0) return (0..2).map {
            out(it, morning(it.toLong()), tl("Tu n’as plus de ${i.name}. Passe à la pharmacie ou demande une ordonnance à ton médecin, n’arrête pas un traitement brutalement sans avis médical.",
                "You’re out of ${i.name}. Visit a pharmacy or ask your doctor for a prescription; don’t stop a treatment abruptly without medical advice."))
        }
        if (i.isLow) {
            val days = i.daysLeft?.let { tl(" (environ $it j)", " (about $it d)") }.orEmpty()
            return (0..2).map {
                low(it, morning(it.toLong()), tl("💊 Stock bas : ${i.name}", "💊 Low stock: ${i.name}"), tl("Il te reste $left ${i.form}(s)$days. Pense à renouveler avant la rupture.", "$left ${i.form}(s) left$days. Refill before you run out."))
            } + listOfNotNull(i.daysLeft?.takeIf { it >= 1 }?.let { out(0, morning(it.toLong()), tl("D’après ton pilulier, ton stock de ${i.name} est épuisé aujourd’hui.", "Based on your schedule, your ${i.name} runs out today.")) })
        }
        val perDay = i.perTake * i.times.size * (if (i.weekdays.isEmpty()) 1.0 else i.weekdays.size / 7.0)
        if (perDay <= 0) return emptyList()
        val toLow = Math.floor((i.stock - i.lowThreshold) / perDay).toLong()
        if (toLow !in 0..59) return emptyList()
        val remaining = Math.floor(i.lowThreshold / perDay).toInt().coerceAtLeast(0)
        return listOf(low(0, morning(toLow), tl("💊 Bientôt en rupture : ${i.name}", "💊 Running low soon: ${i.name}"),
            tl("Il ne te restera qu’environ $remaining jour(s) de traitement. Pense à renouveler ton stock.", "Only about $remaining day(s) of treatment left. Remember to refill.")))
    }

    /** Alertes à donner tout de suite pour la session en cours ; `fire` évite de les répéter. */
    private fun immediate(app: TakoApp, s: Settings, now: Long): List<Planned> = buildList {
        val a = s.alerts
        val key = sp(app)
        val before = key.getString("version", null)
        key.edit().putString("version", BuildConfig.VERSION_NAME).apply()
        if (before != null && before != BuildConfig.VERSION_NAME && a.isOn(NotifyKind.UPDATE)) add(Planned("update-${BuildConfig.VERSION_NAME}", now, tk("notify.update"), tk("notify.updateBody", "version" to BuildConfig.VERSION_NAME), "update"))
        val live = app.journal.liveSession(now)?.experience ?: return@buildList
        val ings = live.sortedIngestions
        val e = live.id
        fun sub(i: Ingestion) = app.catalog.substance(i.slug) ?: app.catalog.find(i.substanceName)
        if (a.isOn(NotifyKind.CARE)) for (n in listOf(3, 6, 9, 12)) if (ings.size >= n) add(Planned("care-$e-$n", now, tk("notify.care$n"), tk("notify.care${n}Body"), if (n == 12) "sos" else "care"))
        if (a.isOn(NotifyKind.REDOSE)) ings.groupBy { it.substanceName.lowercase() }.forEach { (k, l) ->
            if (l.size < 2) return@forEach
            val (prev, last) = l.takeLast(2)
            if (last.ingestionTime - prev.ingestionTime < prev.curveParams(sub(prev)).total * 60_000) add(Planned("redose-$e-$k-${l.size}", now, tk("notify.redose", "name" to last.substanceName), tk("notify.redoseBody", "name" to last.substanceName), "redose", 1))
        }
        if (a.isOn(NotifyKind.TESTING)) {
            val week = day(now).get(WeekFields.ISO.weekOfWeekBasedYear())
            ings.filter { now - it.ingestionTime < 6 * HOUR && sub(it)?.category in setOf("stimulant", "empathogen", "psychedelic", "opioid", "dissociative") }.distinctBy { it.substanceName.lowercase() }.forEach {
                add(Planned("testing-${it.substanceName.lowercase()}-$week", now, tk("notify.testing"), tk("notify.testingBody", "name" to it.substanceName, "dename" to deDu(it.substanceName)), "testing"))
            }
        }
        if (a.isOn(NotifyKind.MIX)) app.catalog.interactions(ings.map { it.substanceName }).filter { it.level == Catalog.Level.DANGEROUS }.takeIf { it.isNotEmpty() }?.let { l ->
            add(Planned("mix-$e-" + l.joinToString("") { it.a + it.b }, now, tk("notify.mix"), tk("notify.mixBody", "pair" to l.joinToString(", ") { "${it.a} + ${it.b}" }), "mix", 1))
        }
        if (a.isOn(NotifyKind.LAB)) ings.distinctBy { it.substanceName }.forEach { i ->
            Content.recentAlert(i.substanceName)?.let { add(Planned("lab-$e-${i.substanceName}", now, tk("notify.lab", "name" to i.substanceName), tk("notify.labBody", "detail" to it.summary), "lab", 1)) }
        }
    }

    private val feminine = listOf("mdma", "mda", "mmc", "mdpv", "dmt", "weed", "beuh", "methadone", "mephedrone", "ayahuasca", "salvia", "psilo", "kratom-", "pregabaline", "vape", "chicha", "cigarette", "biere", "vodka", "tequila")
    private val masculine = listOf("seresta", "xanax", "valium", "lexomil", "tramadol", "lsd", "ghb", "gbl", "thc", "cbd", "cannabis", "tabac", "kratom", "2c-b", "poppers", "protoxyde", "joint", "vin", "rhum", "whisky", "gin", "champagne")

    /** « de l’alcool », « de la MDMA », « du LSD » ; rien à changer en anglais. */
    fun deDu(name: String): String {
        if (!L10n.isFrench) return name
        val n = name.trim()
        val word = norm(n).split(' ', '(').first()
        return when {
            word.firstOrNull()?.let { it in "aeiouyh" } == true -> "de l’$n"
            masculine.any { word.startsWith(it) } -> "du $n"
            feminine.any { it in word } || word.endsWith("ine") || word.endsWith("one") -> "de la $n"
            else -> "du $n"
        }
    }
}
