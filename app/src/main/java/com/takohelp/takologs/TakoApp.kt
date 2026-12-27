package com.takohelp.takologs

import android.app.Application
import com.takohelp.takologs.core.AccountStore
import com.takohelp.takologs.core.Catalog
import com.takohelp.takologs.core.ChatStore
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
import com.takohelp.takologs.core.SocialApi
import com.takohelp.takologs.core.SocialStore
import com.takohelp.takologs.core.Trophies
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.notify.ChatAlerts
import com.takohelp.takologs.notify.ContactShortcuts
import com.takohelp.takologs.notify.Notifier
import com.takohelp.takologs.notify.Reminders
import com.takohelp.takologs.ui.Wallpapers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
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
    /** Appels chiffrés ; tout se passe sur le fil principal. */
    val calls by lazy { CallCenter(chat, socialApi, CoroutineScope(SupervisorJob() + Dispatchers.Main), WebCallEngine(this), PhoneCallDevice(this)) }
    val salon by lazy { SalonStore(this, socialApi) }
    val blog by lazy { BlogStore(this) }
    val wallpapers by lazy { Wallpapers(this) }

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var autoSyncJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        catalog = Catalog(this)
        journal = JournalStore(this, catalog, prefs)
        journal.load()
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
            Reminders.scheduleSessionReminders(this)
            shared.journalChanged()
            if (!fromSync) scheduleAutoSync(delayMs = 20_000)
        }
        pharmacy.onChange = { Reminders.schedulePharmacy(this) }
    }

    private var lastAutoSyncAt = 0L

    /**
     * Synchronise le journal (compte connecté + réglage actif). Les modifications rapprochées sont regroupées en une
     * seule synchro, et deux synchros automatiques restent espacées de `minGapMs` (un journal complet pèse plus d'1 Mo).
     */
    @Synchronized
    fun scheduleAutoSync(delayMs: Long = 0, minGapMs: Long = 60_000) {
        if (!account.canAutoSync) return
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
