package com.takohelp.takologs.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.takohelp.takologs.TakoActivity
import com.takohelp.takologs.R
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.Disguise
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tl

/**
 * Notifications Android :
 *  - « Session en cours » : notification permanente avec chrono (équivalent de la Live Activity iOS) ;
 *  - rappels de médicaments avec bouton « Pris » utilisable depuis l'écran verrouillé ;
 *  - rappels pendant une session (prendre une note, faire un point).
 * Toucher une notification ouvre la bonne page via un lien takologs://.
 */
object Notifier {
    const val CH_SESSION = "session"
    const val CH_MEDS = "meds"
    const val CH_SESSION_REMINDERS = "session_reminders"
    const val CH_QUIET = "quiet"
    const val CH_SAFETY = "safety"
    private const val ID_SESSION = 1

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_SESSION, tl("Session en cours", "Current session"), NotificationManager.IMPORTANCE_LOW).apply {
            description = tl("Chrono et substances de la session en cours.", "Timer and substances of the current session.")
            setShowBadge(false)
        })
        nm.createNotificationChannel(NotificationChannel(CH_MEDS, tl("Rappels de médicaments", "Medication reminders"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SESSION_REMINDERS, tl("Phases, rappels et suivi", "Phases, reminders and follow-up"), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_QUIET, tl("Notes, musique et stories", "Notes, music and stories"), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_SAFETY, tl("Alertes de sécurité", "Safety alerts"), NotificationManager.IMPORTANCE_HIGH).apply {
            description = tl("Mélange dangereux, alerte labo, redose, trip-sitter et conduite.", "Dangerous mixes, lab alerts, redosing, trip-sitter and driving.")
        })
    }

    fun canPost(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun deepLink(ctx: Context, link: String, req: Int): PendingIntent =
        PendingIntent.getActivity(
            ctx, req,
            Intent(Intent.ACTION_VIEW, Uri.parse(link), ctx, TakoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Met à jour (ou retire) la notification « Session en cours ». */
    @android.annotation.SuppressLint("MissingPermission") // vérifié par canPost()
    fun updateSession(ctx: Context) {
        val app = ctx.applicationContext as TakoApp
        val nm = NotificationManagerCompat.from(ctx)
        val live = app.journal.liveSession().takeIf { app.journal.isReal }
        if (!app.prefs.settings.value.ongoingNotification || live == null || live.active.isEmpty() || !canPost(ctx)) {
            nm.cancel(ID_SESSION); return
        }
        val now = System.currentTimeMillis()
        val lines = live.active.takeLast(5).map { a ->
            val name = app.prefs.displayName(a.ingestion.substanceName, a.substance)
            val emoji = app.prefs.emoji(a.substance, a.ingestion.substanceName)
            val phase = CurveMath.phaseLabel(CurveMath.phase(a.params, (now - a.ingestion.ingestionTime) / 60_000.0))
            "$emoji $name · ${doseText(a.ingestion)} · ${L10n.time(a.ingestion.ingestionTime)} · $phase"
        }
        val title = live.experience.title.ifBlank { tl("Session en cours", "Current session") }
        val style = NotificationCompat.InboxStyle().also { s -> lines.forEach { s.addLine(it) } }
            .setSummaryText(tl("Estimation théorique, pas une mesure", "Theoretical estimate, not a measurement"))
        val n = NotificationCompat.Builder(ctx, CH_SESSION)
            .setSmallIcon(R.drawable.ic_stat_tako)
            .setContentTitle(title)
            .setContentText(lines.lastOrNull() ?: "")
            .setStyle(style)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setUsesChronometer(true)
            .setWhen(live.start)
            .setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(ctx, CH_SESSION).setSmallIcon(R.drawable.ic_stat_tako)
                    .setContentTitle(tl("Session en cours", "Current session")).setUsesChronometer(true).setWhen(live.start).build(),
            )
            .setContentIntent(deepLink(ctx, "takologs://current", 10))
            .addAction(0, tl("Ajouter une prise", "Add a dose"), deepLink(ctx, "takologs://add", 11))
            .addAction(0, tl("Note", "Note"), deepLink(ctx, "takologs://note", 12))
            .addAction(0, tl("Faire un point", "Check in"), deepLink(ctx, "takologs://checkin", 13))
            .build()
        if (canPost(ctx)) runCatching { nm.notify(ID_SESSION, n) }
    }

    /** Notification simple qui ouvre une page. Contenu remplacé par un texte neutre si l'utilisateur l'a demandé, ou si le leurre est affiché. */
    fun simple(ctx: Context, id: Int, channel: String, title: String, body: String, link: String, more: NotificationCompat.Builder.() -> Unit = {}) {
        val app = ctx.applicationContext as TakoApp
        val hide = app.prefs.settings.value.hideNotifications || app.journal.disguise.value == Disguise.DECOY
        val neutral = tl("Nouveau rappel.", "New reminder.")
        val b = NotificationCompat.Builder(ctx, channel).setSmallIcon(R.drawable.ic_stat_tako)
            .setContentTitle(if (hide) "TakoLogs" else title).setContentText(if (hide) neutral else body)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(ctx, channel).setSmallIcon(R.drawable.ic_stat_tako).setContentTitle("TakoLogs").setContentText(neutral).build())
            .setAutoCancel(true).setContentIntent(deepLink(ctx, link, id))
        if (!hide) b.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        if (channel == CH_SAFETY) b.setPriority(NotificationCompat.PRIORITY_HIGH)
        post(ctx, id, b.apply(more).build())
    }

    fun doseText(i: Ingestion) = i.dose?.let { "${fmtNumber(it)} ${i.doseUnit}" } ?: tl("dose ?", "dose ?")

    @android.annotation.SuppressLint("MissingPermission") // vérifié par canPost()
    fun post(ctx: Context, id: Int, n: android.app.Notification) {
        if (canPost(ctx)) runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}

object Reminders {
    const val ACTION_MED = "com.takohelp.takologs.MED"
    const val ACTION_MED_TAKEN = "com.takohelp.takologs.MED_TAKEN"
    const val ACTION_MED_LATER = "com.takohelp.takologs.MED_LATER"
    const val ACTION_PLAN = "com.takohelp.takologs.PLAN"

    internal fun pi(ctx: Context, action: String, req: Int, extra: String? = null): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, req, Intent(ctx, ReminderReceiver::class.java).setAction(action).apply { extra?.let { putExtra("id", it) } },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun reqFor(id: String) = 1000 + (id.hashCode() and 0x3fffffff) % 500_000

    /** Programme la prochaine prise de chaque médicament actif (une alarme par médicament, reprogrammée à chaque rappel). */
    fun schedulePharmacy(ctx: Context) {
        val app = ctx.applicationContext as TakoApp
        val am = ctx.getSystemService(AlarmManager::class.java)
        for (item in app.pharmacy.items.value) {
            val p = pi(ctx, ACTION_MED, reqFor(item.id), item.id)
            am.cancel(p)
            if (!item.active || !app.prefs.settings.value.alerts.pharmacyReminders) continue
            val at = app.pharmacy.nextDose(item) ?: continue
            // Alarme inexacte autorisée en veille : pas besoin de la permission « alarmes exactes ».
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
        }
    }

    /** « Dans 15 min » : le même rappel, un peu plus tard. */
    fun snooze(ctx: Context, id: String) = ctx.getSystemService(AlarmManager::class.java)
        .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 15 * 60_000, pi(ctx, ACTION_MED, reqFor(id) + 500_000, id))
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext as TakoApp
        when (intent.action) {
            Reminders.ACTION_MED -> {
                val id = intent.getStringExtra("id") ?: return
                val item = app.pharmacy.item(id) ?: return
                fun act(action: String, req: Int) = PendingIntent.getBroadcast(
                    ctx, req + (id.hashCode() and 0xffff), Intent(ctx, ReminderReceiver::class.java).setAction(action).putExtra("id", id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                Notifier.simple(ctx, medId(id), Notifier.CH_MEDS, "${item.emoji} ${item.name}",
                    tl("C’est l’heure : ${item.doseText}. Stock : ${fmtNumber(item.stock)}.", "Time for ${item.doseText}. Stock: ${fmtNumber(item.stock)}."), "takologs://pharmacy") {
                    addAction(0, tl("✓ Pris", "✓ Taken"), act(Reminders.ACTION_MED_TAKEN, 7000))
                    addAction(0, tl("Dans 15 min", "In 15 min"), act(Reminders.ACTION_MED_LATER, 80_000))
                }
                Reminders.schedulePharmacy(ctx)
            }
            Reminders.ACTION_MED_TAKEN -> {
                val id = intent.getStringExtra("id") ?: return
                val upd = app.pharmacy.take(id) ?: return
                if (upd.logToJournal) {
                    app.journal.add(
                        Ingestion(substanceName = upd.name, route = "Orale", dose = upd.strength?.let { it * upd.perTake },
                            doseUnit = upd.strengthUnit, notes = tl("Depuis Ma pharmacie", "From My pharmacy")),
                        app.journal.recentExperience()?.id,
                    )
                }
                NotificationManagerCompat.from(ctx).cancel(medId(id))
                if (upd.isLow) Notifier.simple(ctx, 4000 + (id.hashCode() and 0xffff), Notifier.CH_MEDS, tl("Stock bas : ", "Low stock: ") + upd.name,
                    tl("Il reste ${fmtNumber(upd.stock)} ${upd.form}(s). Pense à renouveler.", "${fmtNumber(upd.stock)} ${upd.form}(s) left. Time to refill."), "takologs://pharmacy")
            }
            Reminders.ACTION_MED_LATER -> {
                val id = intent.getStringExtra("id") ?: return
                NotificationManagerCompat.from(ctx).cancel(medId(id))
                Reminders.snooze(ctx, id)
            }
            Reminders.ACTION_PLAN -> { Planner.deliver(app); Planner.arm(ctx) }
        }
    }

    private fun medId(id: String) = 3000 + (id.hashCode() and 0xffff)
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Reminders.schedulePharmacy(ctx)
        Planner.arm(ctx)
        Notifier.updateSession(ctx)
        ChatAlerts.schedule(ctx.applicationContext as TakoApp)
    }
}
