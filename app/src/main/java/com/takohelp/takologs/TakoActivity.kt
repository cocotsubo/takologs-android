package com.takohelp.takologs

import android.Manifest
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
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
import kotlin.math.sqrt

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
        (application as TakoApp).run { lock.back(); scheduleAutoSync(); ChatAlerts.start(this); calls.startRinging() }
    }

    override fun onPause() {
        super.onPause()
        shake.stop()
        // Avant Android 13, seule une fenêtre « sécurisée » disparaît de la liste des apps récentes ; elle ne l'est que hors de l'app.
        if (Build.VERSION.SDK_INT < 33 && (application as TakoApp).lock.settings.cover) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        (application as TakoApp).journal.flush()
    }

    override fun onStop() {
        super.onStop()
        (application as TakoApp).run {
            syncPendingChanges(); calls.stopRinging(); ChatAlerts.stop(this)
            if (!isChangingConfigurations) lock.left(elsewhere)
            // Changer d'icône ferme l'app : jamais pendant un appel, un choix de photo ou un partage.
            if (!isChangingConfigurations && !elsewhere && calls.state.value.call == null) AppIcons.sync(this)
        }
    }

    /** Vrai quand l'app a elle-même ouvert un autre écran (photo, fichier, partage…) et attend son retour. */
    private var elsewhere = false

    override fun onResume() {
        super.onResume()
        elsewhere = false
        val lock = (application as TakoApp).lock
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!lock.settings.cover) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (lock.settings.shake) shake.start()
    }

    /** Téléphone secoué trois fois en une seconde : le journal leurre s'affiche. Écouté seulement quand l'app est à l'écran. */
    private val shake by lazy { ShakeSensor(this) { (application as TakoApp).lock.shaken() } }

    @Deprecated("Point de passage de tous les écrans ouverts par l'app")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        elsewhere = true
        @Suppress("DEPRECATION") super.startActivityForResult(intent, requestCode, options)
    }

    fun askNotificationPermission() {
        (application as TakoApp).prefs.askedNotifications = true
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

/** Secousses mesurées par l'accéléromètre. */
private class ShakeSensor(ctx: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sensors = ctx.getSystemService(SensorManager::class.java)
    private val hits = ArrayDeque<Long>()

    fun start() { sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) } }
    fun stop() { sensors?.unregisterListener(this); hits.clear() }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    override fun onSensorChanged(e: SensorEvent) {
        val force = sqrt(e.values.take(3).sumOf { (it * it).toDouble() }) / SensorManager.GRAVITY_EARTH
        val now = SystemClock.elapsedRealtime()
        if (force < 2.3 || hits.isNotEmpty() && now - hits.last() < 120) return
        hits.addLast(now)
        while (now - hits.first() > 1_000) hits.removeFirst()
        if (hits.size >= 3) { hits.clear(); onShake() }
    }
}
