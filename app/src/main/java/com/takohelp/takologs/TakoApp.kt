package com.takohelp.takologs

import android.app.Application
import com.takohelp.takologs.core.AccountStore
import com.takohelp.takologs.core.Catalog
import com.takohelp.takologs.core.JournalStore
import com.takohelp.takologs.core.PharmacyStore
import com.takohelp.takologs.core.Prefs
import com.takohelp.takologs.core.SevrageStore
import com.takohelp.takologs.notify.Notifier
import com.takohelp.takologs.notify.Reminders

/** Point d'entrée : une seule instance de chaque magasin de données (source de vérité commune). */
class TakoApp : Application() {
    lateinit var prefs: Prefs; private set
    lateinit var catalog: Catalog; private set
    lateinit var journal: JournalStore; private set
    lateinit var pharmacy: PharmacyStore; private set
    lateinit var sevrage: SevrageStore; private set
    lateinit var account: AccountStore; private set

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
        Notifier.createChannels(this)
        journal.onChange = {
            Notifier.updateSession(this)
            Reminders.scheduleSessionReminders(this)
        }
        pharmacy.onChange = { Reminders.schedulePharmacy(this) }
    }

    /** Le catalogue (1,6 Mo de JSON) se charge hors du thread principal ; les écrans l'attendent. */
    fun ensureCatalog() = catalog.load()

    companion object {
        lateinit var instance: TakoApp; private set
    }
}
