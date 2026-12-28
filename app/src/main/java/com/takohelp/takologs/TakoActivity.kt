package com.takohelp.takologs

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import com.takohelp.takologs.notify.ChatAlerts
import com.takohelp.takologs.notify.Notifier
import com.takohelp.takologs.notify.Reminders
import com.takohelp.takologs.ui.screens.AppIcons
import com.takohelp.takologs.ui.TakoRoot

class TakoActivity : ComponentActivity() {
    /** Lien profond en attente (raccourci de l'icône, notification) : consommé par la navigation. */
    val pendingLink = mutableStateOf<String?>(null)
    /** Page demandée depuis la présentation de version. */
    val pendingPage = mutableStateOf<String?>(null)

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        Notifier.updateSession(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingLink.value = intent?.dataString
        setContent { TakoRoot(this) }
        Reminders.schedulePharmacy(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { pendingLink.value = it }
    }

    override fun onStart() {
        super.onStart()
        // Comme sur iPhone : le journal est synchronisé à l'ouverture de l'app (si un compte est connecté).
        (application as TakoApp).run { scheduleAutoSync(); ChatAlerts.start(this); calls.startRinging() }
    }

    override fun onPause() {
        super.onPause()
        (application as TakoApp).journal.flush()
    }

    override fun onStop() {
        super.onStop()
        (application as TakoApp).run {
            syncPendingChanges(); calls.stopRinging(); ChatAlerts.stop(this)
            // Changer d'icône ferme l'app : jamais pendant un appel, un choix de photo ou un partage.
            if (!isChangingConfigurations && !elsewhere && calls.state.value.call == null) AppIcons.sync(this)
        }
    }

    /** Vrai quand l'app a elle-même ouvert un autre écran (photo, fichier, partage…) et attend son retour. */
    private var elsewhere = false

    override fun onResume() {
        super.onResume()
        elsewhere = false
    }

    @Deprecated("Point de passage de tous les écrans ouverts par l'app")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        elsewhere = true
        @Suppress("DEPRECATION") super.startActivityForResult(intent, requestCode, options)
    }

    fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
