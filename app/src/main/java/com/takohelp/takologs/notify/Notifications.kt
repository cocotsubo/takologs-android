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
    private const val ID_SESSION = 1

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_SESSION, tl("Session en cours", "Current session"), NotificationManager.IMPORTANCE_LOW).apply {
            description = tl("Chrono et substances de la session en cours.", "Timer and substances of the current session.")
            setShowBadge(false)
        })
        nm.createNotificationChannel(NotificationChannel(CH_MEDS, tl("Rappels de médicaments", "Medication reminders"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SESSION_REMINDERS, tl("Rappels pendant une session", "Session reminders"), NotificationManager.IMPORTANCE_DEFAULT))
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
        val live = app.journal.liveSession()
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

    fun doseText(i: Ingestion) = i.dose?.let { "${fmtNumber(it)} ${i.doseUnit}" } ?: tl("dose ?", "dose ?")

    @android.annotation.SuppressLint("MissingPermission") // vérifié par canPost()
    fun post(ctx: Context, id: Int, n: android.app.Notification) {
        if (canPost(ctx)) runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}

object Reminders {
    const val ACTION_MED = "com.takohelp.takologs.MED"
    const val ACTION_MED_TAKEN = "com.takohelp.takologs.MED_TAKEN"
    const val ACTION_SESSION_NOTE = "com.takohelp.takologs.SESSION_NOTE"
    const val ACTION_SESSION_CHECKIN = "com.takohelp.takologs.SESSION_CHECKIN"

    private fun pi(ctx: Context, action: String, req: Int, extra: String? = null): PendingIntent =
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
            if (!item.active) continue
            val at = app.pharmacy.nextDose(item) ?: continue
            // Alarme inexacte autorisée en veille : pas besoin de la permission « alarmes exactes ».
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
        }
    }

    /** Rappels pendant une session : prendre une note / faire un point, toutes les N minutes après la dernière prise. */
    fun scheduleSessionReminders(ctx: Context) {
        val app = ctx.applicationContext as TakoApp
        val am = ctx.getSystemService(AlarmManager::class.java)
        val s = app.prefs.settings.value
        val live = app.journal.liveSession()
        val note = pi(ctx, ACTION_SESSION_NOTE, 501)
        val check = pi(ctx, ACTION_SESSION_CHECKIN, 502)
        am.cancel(note); am.cancel(check)
        if (live == null || live.active.isEmpty()) return
        val now = System.currentTimeMillis()
        if (s.noteReminderMinutes > 0) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + s.noteReminderMinutes * 60_000L, note)
        if (s.checkInReminderMinutes > 0) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + s.checkInReminderMinutes * 60_000L, check)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext as TakoApp
        when (intent.action) {
            Reminders.ACTION_MED -> {
                val id = intent.getStringExtra("id") ?: return
                val item = app.pharmacy.item(id) ?: return
                val taken = PendingIntent.getBroadcast(
                    ctx, 7000 + (id.hashCode() and 0xffff),
                    Intent(ctx, ReminderReceiver::class.java).setAction(Reminders.ACTION_MED_TAKEN).putExtra("id", id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val n = NotificationCompat.Builder(ctx, Notifier.CH_MEDS)
                    .setSmallIcon(R.drawable.ic_stat_tako)
                    .setContentTitle("${item.emoji} ${item.name}")
                    .setContentText(tl("C’est l’heure : ", "It’s time: ") + item.doseText)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setAutoCancel(true)
                    .setContentIntent(Notifier.deepLink(ctx, "takologs://pharmacy", 20))
                    .addAction(0, tl("Pris", "Taken"), taken)
                    .build()
                Notifier.post(ctx, 3000 + (id.hashCode() and 0xffff), n)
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
                NotificationManagerCompat.from(ctx).cancel(3000 + (id.hashCode() and 0xffff))
                if (upd.isLow) {
                    Notifier.post(
                        ctx, 4000 + (id.hashCode() and 0xffff),
                        NotificationCompat.Builder(ctx, Notifier.CH_MEDS).setSmallIcon(R.drawable.ic_stat_tako)
                            .setContentTitle(tl("Stock bas : ", "Low stock: ") + upd.name)
                            .setContentText(tl("Il reste ${fmtNumber(upd.stock)} ${upd.form}(s).", "${fmtNumber(upd.stock)} ${upd.form}(s) left."))
                            .setAutoCancel(true).build(),
                    )
                }
            }
            Reminders.ACTION_SESSION_NOTE, Reminders.ACTION_SESSION_CHECKIN -> {
                if (app.journal.liveSession() == null) return
                val isNote = intent.action == Reminders.ACTION_SESSION_NOTE
                val n = NotificationCompat.Builder(ctx, Notifier.CH_SESSION_REMINDERS)
                    .setSmallIcon(R.drawable.ic_stat_tako)
                    .setContentTitle(if (isNote) tl("Un mot sur ta session ?", "A word about your session?") else tl("Faire un point", "Check in"))
                    .setContentText(
                        if (isNote) tl("Note ce que tu ressens, ça aide à comprendre ensuite.", "Note how you feel, it helps later.")
                        else tl("Comment vont ton corps et ton moral ? Bois un peu d’eau.", "How are your body and mind? Have some water."),
                    )
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setAutoCancel(true)
                    .setContentIntent(Notifier.deepLink(ctx, if (isNote) "takologs://note" else "takologs://checkin", if (isNote) 30 else 31))
                    .build()
                Notifier.post(ctx, if (isNote) 501 else 502, n)
                Reminders.scheduleSessionReminders(ctx)
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Reminders.schedulePharmacy(ctx)
        Reminders.scheduleSessionReminders(ctx)
        Notifier.updateSession(ctx)
        ChatAlerts.schedule(ctx.applicationContext as TakoApp)
    }
}
