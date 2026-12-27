package com.takohelp.takologs.core

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** Réglages et préférences par substance (mêmes clés que l'app iOS quand c'est possible). */
data class Settings(
    val name: String = "",
    val onboarded: Boolean = false,
    /** Teinte 0…360 ; -1 = mono. */
    val hue: Float = 36f,
    /** Thème complet (« retro », « leopard »…) ; vide = teinte simple. */
    val fantasy: String = "",
    /** Icône de l'app assortie au thème complet. */
    val themeIcon: Boolean = false,
    /** Icône choisie hors thème : vide = classique, sinon un nom de `AppIcons.free`. */
    val appIcon: String = "",
    /** Notifications sans nom ni texte (messages, sessions suivies). */
    val hideNotifications: Boolean = false,
    /** "system", "light", "dark" */
    val appearance: String = "system",
    val sessionGapHours: Double = 12.0,
    /** Courbe à la couleur de chaque substance (sinon couleur du thème). */
    val curveSubstanceColors: Boolean = true,
    /** TakoAI : l'utilisateur a autorisé l'envoi d'un résumé de son journal au serveur IA. */
    val aiJournalConsent: Boolean = false,
    val ongoingNotification: Boolean = true,
    val noteReminderMinutes: Int = 0,
    val checkInReminderMinutes: Int = 0,
    val serverUrl: String = "",
    val lastSync: Long = 0,
    val reduceMotion: Boolean = false,
    val homeHidden: Set<String> = emptySet(),
    /** Synchronise le journal au lancement et après chaque modification quand un compte est connecté. */
    val autoSync: Boolean = true,
    /** Dernière présentation de version vue. */
    val tour: Int = 0,
)

class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("takologs", Context.MODE_PRIVATE)

    /** Jeton de session chiffré (Android Keystore), repli sur les préférences privées si le Keystore échoue. */
    private val secure: SharedPreferences = runCatching {
        val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "takologs-secure", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse { context.getSharedPreferences("takologs-secure-fallback", Context.MODE_PRIVATE) }

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<Settings> = _settings

    private val _emojis = MutableStateFlow(readMap("takologs-emojis"))
    val emojis: StateFlow<Map<String, String>> = _emojis
    private val _colors = MutableStateFlow(readMap("takologs-colors"))
    val colors: StateFlow<Map<String, String>> = _colors
    private val _nicknames = MutableStateFlow(readMap("takologs-aliases"))
    val nicknames: StateFlow<Map<String, String>> = _nicknames
    private val _favorites = MutableStateFlow(sp.getStringSet("takologs-favorites", emptySet())!!.toSet())
    val favorites: StateFlow<Set<String>> = _favorites

    private fun readSettings() = Settings(
        name = sp.getString("name", "") ?: "",
        onboarded = sp.getBoolean("onboarded", false),
        hue = sp.getFloat("hue", 36f),
        fantasy = sp.getString("fantasy", "") ?: "",
        themeIcon = sp.getBoolean("themeIcon", false),
        appIcon = sp.getString("appIcon", "") ?: "",
        hideNotifications = sp.getBoolean("hideNotifications", false),
        appearance = sp.getString("appearance", "system") ?: "system",
        sessionGapHours = sp.getFloat("sessionGapHours", 12f).toDouble(),
        curveSubstanceColors = sp.getBoolean("curveSubstanceColors", true),
        aiJournalConsent = sp.getBoolean("aiJournalConsent", false),
        ongoingNotification = sp.getBoolean("ongoingNotification", true),
        noteReminderMinutes = sp.getInt("noteReminderMinutes", 0),
        checkInReminderMinutes = sp.getInt("checkInReminderMinutes", 0),
        serverUrl = sp.getString("serverUrl", "") ?: "",
        lastSync = sp.getLong("lastSync", 0),
        reduceMotion = sp.getBoolean("reduceMotion", false),
        homeHidden = sp.getStringSet("homeHidden", emptySet())!!.toSet(),
        autoSync = sp.getBoolean("autoSync", true),
        tour = sp.getInt("tour", 0),
    )

    fun update(f: (Settings) -> Settings) {
        val s = f(_settings.value)
        _settings.value = s
        sp.edit()
            .putString("name", s.name).putBoolean("onboarded", s.onboarded).putFloat("hue", s.hue)
            .putString("fantasy", s.fantasy).putBoolean("themeIcon", s.themeIcon).putString("appIcon", s.appIcon).putBoolean("hideNotifications", s.hideNotifications)
            .putString("appearance", s.appearance).putFloat("sessionGapHours", s.sessionGapHours.toFloat())
            .putBoolean("curveSubstanceColors", s.curveSubstanceColors).putBoolean("aiJournalConsent", s.aiJournalConsent)
            .putBoolean("ongoingNotification", s.ongoingNotification).putInt("noteReminderMinutes", s.noteReminderMinutes)
            .putInt("checkInReminderMinutes", s.checkInReminderMinutes).putString("serverUrl", s.serverUrl)
            .putLong("lastSync", s.lastSync).putBoolean("reduceMotion", s.reduceMotion)
            .putStringSet("homeHidden", s.homeHidden).putBoolean("autoSync", s.autoSync)
            .putInt("tour", s.tour)
            .apply()
    }

    private fun readMap(key: String): Map<String, String> = runCatching {
        val o = JSONObject(sp.getString(key, "{}")!!)
        o.keys().asSequence().associateWith { o.optString(it) }
    }.getOrDefault(emptyMap())

    private fun writeMap(key: String, m: Map<String, String>) = sp.edit().putString(key, JSONObject(m).toString()).apply()

    fun setEmoji(key: String, emoji: String?) {
        val m = _emojis.value.toMutableMap().apply { if (emoji.isNullOrBlank()) remove(key) else put(key, emoji) }
        _emojis.value = m; writeMap("takologs-emojis", m)
    }
    fun setColor(key: String, hex: String?) {
        val m = _colors.value.toMutableMap().apply { if (hex.isNullOrBlank()) remove(key) else put(key, hex) }
        _colors.value = m; writeMap("takologs-colors", m)
    }
    fun setNickname(key: String, nick: String?) {
        val m = _nicknames.value.toMutableMap().apply { if (nick.isNullOrBlank()) remove(key) else put(key, nick) }
        _nicknames.value = m; writeMap("takologs-aliases", m)
    }
    fun toggleFavorite(slug: String) {
        val s = _favorites.value.toMutableSet().apply { if (!add(slug)) remove(slug) }
        _favorites.value = s; sp.edit().putStringSet("takologs-favorites", s).apply()
    }

    fun lastDose(name: String): Triple<Double, String, String>? = runCatching {
        val o = JSONObject(sp.getString("takologs-last-doses", "{}")!!).optJSONObject(name.lowercase()) ?: return null
        Triple(o.getDouble("dose"), o.getString("unit"), o.getString("route"))
    }.getOrNull()

    fun recordUse(ing: Ingestion) {
        val dose = ing.dose ?: return
        val o = runCatching { JSONObject(sp.getString("takologs-last-doses", "{}")!!) }.getOrDefault(JSONObject())
        o.put(ing.substanceName.lowercase(), JSONObject().put("dose", dose).put("unit", ing.doseUnit).put("route", ing.route))
        sp.edit().putString("takologs-last-doses", o.toString()).apply()
    }

    // --- Source de vérité unique : nom, emoji et couleur affichés partout (Logs, session, accueil, notification) ---

    fun displayName(raw: String, s: Substance?): String {
        if (s != null) _nicknames.value[s.name]?.takeIf { it.isNotBlank() }?.let { return it }
        _nicknames.value[raw]?.takeIf { it.isNotBlank() }?.let { return it }
        return s?.displayName ?: raw
    }

    fun emoji(s: Substance?, name: String, fallback: String = "💊"): String {
        if (s != null) _emojis.value[s.slug]?.takeIf { it.isNotBlank() }?.let { return it }
        _emojis.value[name]?.takeIf { it.isNotBlank() }?.let { return it }
        return s?.emoji ?: fallback
    }

    /** La couleur personnalisée actuelle passe avant celle mémorisée dans la prise. */
    fun colorHex(s: Substance?, name: String, stored: String? = null): String? =
        s?.let { _colors.value[it.slug] } ?: _colors.value[name] ?: stored ?: s?.color

    // --- Jeton de session (stocké à part, effacé à la déconnexion) ---
    var token: String?
        get() = secure.getString("token", null)
        set(v) { secure.edit().apply { if (v == null) remove("token") else putString("token", v) }.apply() }
    /** Clé privée X25519 des messages TakoApp (base64) : elle ne quitte jamais ce téléphone. */
    var chatKey: String?
        get() = secure.getString("chat-private-key", null)
        set(v) { secure.edit().putString("chat-private-key", v).apply() }
    var accountJson: String?
        get() = sp.getString("account", null)
        set(v) { sp.edit().apply { if (v == null) remove("account") else putString("account", v) }.apply() }
    var detectedServer: String?
        get() = sp.getString("detectedServer", null)
        set(v) { sp.edit().putString("detectedServer", v).apply() }
}
