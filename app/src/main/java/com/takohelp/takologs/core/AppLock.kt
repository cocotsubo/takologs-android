package com.takohelp.takologs.core

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/** Verrouillage et discrétion (page Confidentialité). */
data class LockPrefs(
    val enabled: Boolean = false,
    val biometrics: Boolean = true,
    /** Secondes hors de l'app avant de redemander le code. */
    val delay: Int = 0,
    val decoy: Boolean = false,
    /** Secouer le téléphone affiche le leurre. */
    val shake: Boolean = false,
    /** Aperçu de l'app caché dans la liste des apps récentes. */
    val cover: Boolean = true,
    /** TakoAI peut voir le profil (poids, tolérances, traitements). */
    val aiProfile: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().put("enabled", enabled).put("biometrics", biometrics).put("delay", delay).put("decoy", decoy).put("shake", shake).put("cover", cover).put("aiProfile", aiProfile)

    companion object {
        fun from(o: JSONObject): LockPrefs = LockPrefs().let { d ->
            LockPrefs(o.optBoolean("enabled"), o.optBoolean("biometrics", d.biometrics), o.optInt("delay"), o.optBoolean("decoy"), o.optBoolean("shake"), o.optBoolean("cover", d.cover), o.optBoolean("aiProfile", d.aiProfile))
        }
    }
}

/**
 * Code de verrouillage et journal leurre. Seules les empreintes salées des codes sont gardées, chiffrées par le Keystore.
 * Quand le leurre est affiché, l'app se comporte comme si son code était le seul : rien n'y trahit l'existence du vrai journal.
 */
class AppLock(private val prefs: Prefs, private val journal: JournalStore) {
    enum class Result { REAL, DECOY, WRONG }

    private val _locked = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = _locked
    private var leftAt = 0L
    private var grace = 0
    private var wrong = 0
    private val _waitUntil = MutableStateFlow(0L)
    /** Après cinq codes faux, il faut attendre (horloge du téléphone allumé). */
    val waitUntil: StateFlow<Long> = _waitUntil

    val settings: LockPrefs get() = prefs.settings.value.lock
    val hasPin: Boolean get() = prefs.secret(PIN) != null
    val isOn: Boolean get() = settings.enabled && hasPin
    private val inDecoy: Boolean get() = journal.disguise.value == Disguise.DECOY

    init { _locked.value = isOn }

    private fun hash(pin: String): String {
        val salt = prefs.secret(SALT) ?: ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }.also { prefs.setSecret(SALT, it) }
        return MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun check(pin: String): Result {
        val h = hash(pin)
        return when {
            h == prefs.secret(PIN) -> Result.REAL
            settings.decoy && h == prefs.secret(DECOY) -> Result.DECOY
            else -> Result.WRONG
        }
    }

    /** Essaie un code ; `final` : il n'y aura pas d'autre chiffre. */
    fun tryUnlock(pin: String, final: Boolean): Result {
        if (SystemClock.elapsedRealtime() < _waitUntil.value) return Result.WRONG
        val r = check(pin)
        if (r == Result.WRONG) { if (final && ++wrong >= 5) _waitUntil.value = SystemClock.elapsedRealtime() + 30_000L * (wrong - 4) } else open(r)
        return r
    }

    /** Ouvre l'app. Le vrai journal ne revient qu'avec le vrai code ou la biométrie. */
    fun open(r: Result) {
        if (r == Result.WRONG) return
        journal.disguise(if (r == Result.DECOY) Disguise.DECOY else if (journal.disguise.value == Disguise.DEMO) Disguise.DEMO else Disguise.NONE)
        wrong = 0
        _waitUntil.value = 0
        _locked.value = false
    }

    /** Active le verrouillage ou change le code. Dans le leurre, le vrai code redonne le vrai journal et tout autre code devient celui du leurre. */
    fun setPin(pin: String) {
        val h = hash(pin)
        if (inDecoy) { if (h == prefs.secret(PIN)) journal.disguise(Disguise.NONE) else prefs.setSecret(DECOY, h) } else prefs.setSecret(PIN, h)
        prefs.updateLock { it.copy(enabled = true) }
    }

    /** Coupe le verrouillage ; `pin` = code actuel. Dans le leurre, le vrai code reste enregistré et le vrai journal reste caché. */
    fun disable(pin: String): Boolean {
        val r = check(pin)
        if (r != if (inDecoy) Result.DECOY else Result.REAL) return false
        if (!inDecoy) { prefs.setSecret(PIN, null); prefs.setSecret(DECOY, null) }
        prefs.updateLock { it.copy(enabled = false, decoy = inDecoy && it.decoy) }
        _locked.value = false
        return true
    }

    /** Second code ; refusé s'il est identique au premier. */
    fun setDecoy(pin: String?): Boolean {
        if (pin != null && hash(pin) == prefs.secret(PIN)) return false
        prefs.setSecret(DECOY, pin?.let { hash(it) })
        prefs.updateLock { it.copy(decoy = pin != null, shake = it.shake && pin != null) }
        return true
    }

    fun lockNow() { if (isOn) _locked.value = true }
    /** L'app passe en arrière-plan. `errand` : elle a ouvert elle-même un choix de photo ou un partage, elle laisse alors deux minutes pour revenir. */
    fun left(errand: Boolean) {
        leftAt = SystemClock.elapsedRealtime()
        grace = if (errand) maxOf(settings.delay, 120) else settings.delay
        if (grace == 0) lockNow()
    }
    fun back() { if (isOn && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt >= grace * 1000L) _locked.value = true; leftAt = 0 }

    /** Téléphone secoué : le leurre remplace le journal. */
    fun shaken(): Boolean = isOn && settings.shake && settings.decoy && !_locked.value && journal.isReal && journal.disguise(Disguise.DECOY)

    /** Empreinte ou visage utilisable. Dans le leurre, la biométrie ouvrirait le vrai journal : elle n'est proposée que sur l'écran verrouillé. */
    fun canUseBiometrics(ctx: Context): Boolean = when {
        Build.VERSION.SDK_INT >= 30 -> ctx.getSystemService(BiometricManager::class.java)?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        Build.VERSION.SDK_INT == 29 -> @Suppress("DEPRECATION") (ctx.getSystemService(BiometricManager::class.java)?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS)
        Build.VERSION.SDK_INT == 28 -> ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        else -> false
    }

    fun askBiometrics(activity: Activity, onDone: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 28 || !settings.biometrics || !canUseBiometrics(activity)) return
        val main = activity.mainExecutor
        BiometricPrompt.Builder(activity).setTitle(tl("Déverrouiller TakoLogs", "Unlock TakoLogs"))
            .setNegativeButton(tl("Utiliser le code", "Use passcode"), main) { _, _ -> onDone(false) }.build()
            .authenticate(CancellationSignal(), main, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { open(Result.REAL); onDone(true) }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = onDone(false)
            })
    }

    private companion object {
        const val PIN = "pin-hash"
        const val DECOY = "decoy-pin-hash"
        const val SALT = "pin-salt"
    }
}
