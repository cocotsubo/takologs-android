package com.takohelp.takologs

import android.app.Application
import android.util.Log
import com.takohelp.takologs.core.AccountStore
import com.takohelp.takologs.core.AppLock
import com.takohelp.takologs.core.Backup
import com.takohelp.takologs.core.InboxStore
import com.takohelp.takologs.core.Catalog
import com.takohelp.takologs.core.ChatStore
import com.takohelp.takologs.core.CloudFiles
import com.takohelp.takologs.core.ComboStore
import com.takohelp.takologs.core.CrashLog
import com.takohelp.takologs.core.JournalStore
import com.takohelp.takologs.core.PharmacyStore
import com.takohelp.takologs.core.Prefs
import com.takohelp.takologs.core.SevrageStore
import com.takohelp.takologs.core.BlogStore
import com.takohelp.takologs.core.CallCenter
import com.takohelp.takologs.core.SalonStore
import com.takohelp.takologs.ui.PhoneCallDevice
import com.takohelp.takologs.ui.WebCallEngine
import com.takohelp.takologs.core.SharedStore
import com.takohelp.takologs.core.TakoAssistant
import com.takohelp.takologs.core.SocialApi
import com.takohelp.takologs.core.SocialStore
import com.takohelp.takologs.core.Trophies
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.notify.ChatAlerts
import com.takohelp.takologs.notify.ContactShortcuts
import com.takohelp.takologs.notify.Notifier
import com.takohelp.takologs.notify.Planner
import com.takohelp.takologs.notify.Reminders
import com.takohelp.takologs.ui.Wallpapers
import com.takohelp.takologs.widget.Widgets
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Point d'entrée : une seule instance de chaque magasin de données (source de vérité commune). */
class TakoApp : Application() {
    lateinit var prefs: Prefs; private set
    lateinit var catalog: Catalog; private set
    lateinit var journal: JournalStore; private set
    lateinit var pharmacy: PharmacyStore; private set
    lateinit var sevrage: SevrageStore; private set
    lateinit var account: AccountStore; private set
    lateinit var trophies: Trophies; private set
    lateinit var socialApi: SocialApi; private set
    lateinit var social: SocialStore; private set
    lateinit var chat: ChatStore; private set
    lateinit var shared: SharedStore; private set
    lateinit var inbox: InboxStore; private set
    lateinit var combos: ComboStore; private set
    lateinit var lock: AppLock; private set
    lateinit var backup: Backup; private set
    lateinit var assistant: TakoAssistant; private set
    /** Augmente quand on demande à revoir l'introduction. */
    val replayIntro = MutableStateFlow(0)
    /** Appels chiffrés ; tout se passe sur le fil principal. */
    val calls by lazy { CallCenter(chat, socialApi, CoroutineScope(SupervisorJob() + Dispatchers.Main), WebCallEngine(this), PhoneCallDevice(this)) }
    val salon by lazy { SalonStore(this, socialApi) }
    val cloud by lazy { CloudFiles(this, prefs, account) }
    val blog by lazy { BlogStore(this) }
    val wallpapers by lazy { Wallpapers(this) }

    /** Tâches de fond. Une erreur imprévue y est notée puis oubliée : elle ne doit jamais fermer l'app. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.w("TakoLogs", "Tâche de fond interrompue", e); CrashLog.note(e) })
    private var autoSyncJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        CrashLog.install(this)
        prefs = Prefs(this)
        catalog = Catalog(this)
        inbox = InboxStore(this)
        combos = ComboStore(this)
        journal = JournalStore(this, catalog, prefs)
        lock = AppLock(prefs, journal)
        backup = Backup(this, journal, appScope)
        journal.load()
        assistant = TakoAssistant(this).also { a -> a.bind(journal.disguise.value); journal.onDisguise = a::bind }
        pharmacy = PharmacyStore(this)
        sevrage = SevrageStore(this)
        account = AccountStore(prefs)
        trophies = Trophies(this)
        socialApi = SocialApi(prefs, account)
        social = SocialStore(this, socialApi, trophies)
        chat = ChatStore(this, prefs, socialApi, trophies)
        shared = SharedStore(this, socialApi, journal, trophies, appScope)
        trophies.onUnlock = { appScope.launch { social.syncTrophies() } }
        chat.onCallSignals = { calls.receive(it) }
        ChatAlerts.connect(this)
        ContactShortcuts.connect(this)
        Notifier.createChannels(this)
        journal.onChange = { fromSync ->
            Notifier.updateSession(this)
            Widgets.refresh(this)
            Planner.refresh(this)
            backup.schedule()
            shared.journalChanged()
            if (journal.isReal) appScope.launch { trophies.evaluate(journal.db.value) }
            if (!fromSync) scheduleAutoSync(delayMs = 20_000)
        }
        // Un changement de thème, de langue ou de verrouillage se voit aussi sur les widgets.
        appScope.launch { prefs.settings.drop(1).map { listOf(it.fantasy, it.hue, it.look, it.appearance, it.language, it.hideNotifications, it.lock.enabled, it.name) }.distinctUntilChanged().collect { Widgets.refresh(this@TakoApp) } }
        pharmacy.onChange = { Reminders.schedulePharmacy(this); Planner.refresh(this) }
    }

    private var lastAutoSyncAt = 0L

    /**
     * Synchronise le journal (compte connecté + réglage actif). Les modifications rapprochées sont regroupées en une
     * seule synchro, et deux synchros automatiques restent espacées de `minGapMs` (un journal complet pèse plus d'1 Mo).
     */
    @Synchronized
    fun scheduleAutoSync(delayMs: Long = 0, minGapMs: Long = 60_000) {
        if (!account.canAutoSync || !journal.isReal) return
        val wait = maxOf(delayMs, lastAutoSyncAt + minGapMs - System.currentTimeMillis())
        autoSyncJob?.cancel()
        autoSyncJob = appScope.launch {
            if (wait > 0) delay(wait)
            lastAutoSyncAt = System.currentTimeMillis()
            // Une nouvelle modification annule l'attente, jamais un échange déjà commencé.
            withContext(NonCancellable) { if (account.autoSync(journal)) trophies.event(TrophyEvent.SYNC) }
        }
    }

    /** L'app passe en arrière-plan : les modifications pas encore envoyées partent tout de suite. */
    fun syncPendingChanges() { if (journal.hasUnsyncedChanges) scheduleAutoSync(minGapMs = 0) }

    /** Le catalogue (1,6 Mo de JSON) se charge hors du thread principal ; les écrans l'attendent. */
    fun ensureCatalog() = catalog.load()

    companion object {
        lateinit var instance: TakoApp; private set
    }
}
