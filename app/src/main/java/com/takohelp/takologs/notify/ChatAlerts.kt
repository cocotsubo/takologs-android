package com.takohelp.takologs.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.takohelp.takologs.R
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.ChatMessage
import com.takohelp.takologs.core.tl
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * TakoApp : relevé des messages et notifications.
 * App ouverte : toutes les 15 s (5 s dans une discussion). App fermée : Android réveille l'app de temps en temps
 * (toutes les 15 min environ) ; les alertes web de takologs.com prennent le relais pour l'instantané.
 */
object ChatAlerts {
    const val CH_CHAT = "chat"
    const val CH_CONTACTS = "contacts"
    const val CH_WATCH = "watch"
    const val ACTION_POLL = "com.takohelp.takologs.CHAT_POLL"
    private const val POLL_MS = 15 * 60_000L
    private var loop: Job? = null

    fun connect(app: TakoApp) {
        app.getSystemService(NotificationManager::class.java).run {
            createNotificationChannel(NotificationChannel(CH_CHAT, tl("Messages TakoApp", "TakoApp messages"), NotificationManager.IMPORTANCE_HIGH))
            createNotificationChannel(NotificationChannel(CH_CONTACTS, tl("Demandes de contact", "Contact requests"), NotificationManager.IMPORTANCE_DEFAULT))
            createNotificationChannel(NotificationChannel(CH_WATCH, tl("Sessions suivies", "Followed sessions"), NotificationManager.IMPORTANCE_HIGH))
        }
        app.shared.onDose = { code, title, who, what, more -> dose(app, code, title, who, what, more) }
        app.chat.onNewMessages = { peer, fresh, count -> message(app, peer, fresh, count) }
        app.chat.onOpened = { peer -> NotificationManagerCompat.from(app).cancel(idFor(peer)) }
        app.social.onRequest = { p ->
            val hide = app.prefs.settings.value.hideNotifications
            post(app, 5_000_000 + (p.id.hashCode() and 0xffff), CH_CONTACTS, if (hide) "TakoLogs" else tl("Demande de contact", "Contact request"),
                if (hide) tl("Ouvre l’app pour voir", "Open the app to see") else tl("${p.display} veut t’ajouter à ses contacts.", "${p.display} wants to add you."), "takologs://contacts", app.getString(R.string.app_name))
        }
    }

    /** Session suivie : une prise vient d'être ajoutée par un autre membre. */
    private fun dose(app: TakoApp, code: String, title: String, who: String, what: String, more: Int) {
        val hide = app.prefs.settings.value.hideNotifications
        post(app, 7_000_000 + (code.hashCode() and 0xfffff), CH_WATCH, if (hide) "TakoLogs" else title.ifEmpty { tl("Session partagée", "Shared session") },
            if (hide) tl("Nouvelle prise dans une session suivie", "New dose in a followed session")
            else tl("$who a ajouté : $what", "$who added: $what") + if (more > 0) tl(" (+ $more autre(s))", " (+ $more more)") else "",
            "takologs://shared?code=$code", tl("Nouvelle activité dans une session suivie", "New activity in a followed session"))
    }

    private fun idFor(peer: String) = 6_000_000 + (peer.hashCode() and 0xfffff)

    /** Une notification par discussion ; toucher ouvre la bonne discussion. */
    private fun message(app: TakoApp, peer: String, fresh: List<ChatMessage>, count: Int) {
        val hide = app.prefs.settings.value.hideNotifications
        val who = app.social.person(peer)?.display ?: "TakoApp"
        val text = when {
            hide -> tl("Nouveau message", "New message")
            fresh.isEmpty() -> if (count > 1) tl("$count nouveaux messages", "$count new messages") else tl("Nouveau message", "New message")
            else -> fresh.takeLast(3).joinToString("\n") { it.preview }
        }
        post(app, idFor(peer), CH_CHAT, if (hide) "TakoApp" else who, text, "takologs://messages?user=${android.net.Uri.encode(peer)}", tl("Nouveau message", "New message"))
    }

    fun post(app: TakoApp, id: Int, channel: String, title: String, text: String, link: String, publicText: String) {
        val n = NotificationCompat.Builder(app, channel).setSmallIcon(R.drawable.ic_stat_tako)
            .setContentTitle(title).setContentText(text.substringAfterLast('\n')).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            // Écran verrouillé : ni nom ni texte.
            .setPublicVersion(NotificationCompat.Builder(app, channel).setSmallIcon(R.drawable.ic_stat_tako).setContentTitle("TakoLogs").setContentText(publicText).build())
            .setAutoCancel(true).setContentIntent(Notifier.deepLink(app, link, id)).build()
        Notifier.post(app, id, n)
    }

    /** App au premier plan : on relève régulièrement. */
    fun start(app: TakoApp) {
        app.chat.activeFor = 40
        loop?.cancel()
        loop = app.appScope.launch {
            var tick = 0
            while (isActive) {
                if (tick % 4 == 0) app.social.refresh()
                app.chat.refresh()
                if (tick == 0) app.shared.syncWatched()
                if (tick % 2 == 0) app.shared.checkWatched()
                tick++
                delay(15_000)
            }
        }
    }

    fun stop(app: TakoApp) {
        loop?.cancel(); loop = null
        app.appScope.launch { app.chat.leaveForeground() }
        schedule(app)
    }

    /** Prochain relevé en arrière-plan (alarme inexacte, permise en veille) ; rien si TakoApp n'est pas activée et qu'aucune session n'est suivie. */
    fun schedule(app: TakoApp) {
        val am = app.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(app, 510, Intent(app, ChatPollReceiver::class.java).setAction(ACTION_POLL), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(pi)
        if (app.account.isSignedIn && (app.chat.enabled.value || app.shared.watching.value.isNotEmpty())) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + POLL_MS, pi)
    }
}

class ChatPollReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext as TakoApp
        val done = goAsync()
        ChatAlerts.schedule(app)
        app.appScope.launch {
            try { withTimeoutOrNull(9_000) { app.chat.refresh(); app.shared.checkWatched(); app.social.refresh() } } finally { done?.finish() }
        }
    }
}
