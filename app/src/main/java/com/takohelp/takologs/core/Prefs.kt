package com.takohelp.takologs.core

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.takohelp.takologs.ui.FantasyTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Réglages et préférences par substance (mêmes clés que l'app iOS quand c'est possible). */
data class Settings(
    val name: String = "",
    val onboarded: Boolean = false,
    /** Teinte 0…360 ; -1 = mono. */
    val hue: Float = 36f,
    /** Thème complet (« retro », « leopard »…) ; vide = teinte simple. */
    val fantasy: String = FantasyTheme.DEFAULT,
    /** Icône de l'app assortie au thème complet. */
    val themeIcon: Boolean = false,
    /** Icône choisie hors thème : vide = classique, sinon un nom de `AppIcons.free`. */
    val appIcon: String = "",
    /** Notifications sans nom ni texte (messages, sessions suivies). */
    val hideNotifications: Boolean = false,
    /** "system", "auto" (sombre de 19 h à 7 h), "light", "dark" */
    val appearance: String = "system",
    val sessionGapHours: Double = 12.0,
    /** Courbe à la couleur de chaque substance (sinon couleur du thème). */
    val curveSubstanceColors: Boolean = true,
    /** TakoAI : l'utilisateur a autorisé l'envoi d'un résumé de son journal au serveur IA. */
    val aiJournalConsent: Boolean = false,
    val ongoingNotification: Boolean = true,
    val serverUrl: String = "",
    val lastSync: Long = 0,
    val reduceMotion: Boolean = false,
    val homeHidden: Set<String> = emptySet(),
    /** Synchronise le journal au lancement et après chaque modification quand un compte est connecté. */
    val autoSync: Boolean = true,
    /** Dernière présentation de version vue. */
    val tour: Int = 0,
    /** Effet verre : "auto" (selon le téléphone), "on" = mode compatibilité (sans flou), "off" = verre complet. */
    val glass: String = "auto",
    val particles: Boolean = true,
    val molecules: Boolean = true,
    /** Ordre des blocs de l'accueil (vide = celui d'origine). */
    val homeOrder: List<String> = emptyList(),
    /** Session en cours suspendue en haut de l'accueil. */
    val pinLive: Boolean = true,
    /** « fr », « en » ou vide : celle du téléphone. */
    val language: String = "",
    val more: Advanced = Advanced(),
    val look: Look = Look(),
    val alerts: Alerts = Alerts(),
    val lock: LockPrefs = LockPrefs(),
)

private const val LEATHER_DEFAULT = "defaultLeather"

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
        fantasy = startingTheme(),
        themeIcon = sp.getBoolean("themeIcon", false),
        appIcon = sp.getString("appIcon", "") ?: "",
        hideNotifications = sp.getBoolean("hideNotifications", false),
        appearance = sp.getString("appearance", "system") ?: "system",
        sessionGapHours = sp.getFloat("sessionGapHours", 12f).toDouble(),
        curveSubstanceColors = sp.getBoolean("curveSubstanceColors", true),
        aiJournalConsent = sp.getBoolean("aiJournalConsent", false),
        ongoingNotification = sp.getBoolean("ongoingNotification", true),
        serverUrl = sp.getString("serverUrl", "") ?: "",
        lastSync = sp.getLong("lastSync", 0),
        reduceMotion = sp.getBoolean("reduceMotion", false),
        homeHidden = sp.getStringSet("homeHidden", emptySet())!!.toSet(),
        autoSync = sp.getBoolean("autoSync", true),
        tour = sp.getInt("tour", 0),
        glass = sp.getString("glass", "auto") ?: "auto",
        particles = sp.getBoolean("particles", true),
        molecules = sp.getBoolean("molecules", true),
        homeOrder = sp.getString("homeOrder", "").orEmpty().split(',').filter { it.isNotEmpty() },
        pinLive = sp.getBoolean("pinLive", true),
        more = runCatching { Advanced.from(JSONObject(sp.getString("advanced", "{}")!!)) }.getOrDefault(Advanced()),
        look = runCatching { Look.from(JSONObject(sp.getString("look", "{}")!!)) }.getOrDefault(Look()),
        language = sp.getString("language", "") ?: "",
        // Les anciens rappels de note (« toutes les N minutes ») deviennent ceux de la page Notifications.
        alerts = runCatching { Alerts.from(JSONObject(sp.getString("alerts", null) ?: "")) }.getOrElse {
            sp.getInt("noteReminderMinutes", 0).let { n -> if (n > 0) Alerts(phases = true, notesEvery = n, chosen = NotifyKind.entries.associate { it.id to (it == NotifyKind.NOTES) }) else Alerts() }
        },
        lock = runCatching { LockPrefs.from(JSONObject(sp.getString("lock", "{}")!!)) }.getOrDefault(LockPrefs()),
    ).also { L10n.decimals = it.more.maxDecimals; if (it.language.isNotEmpty()) L10n.choose(it.language) }

    /**
     * Cuir noir est la tenue de l'app depuis la 60.2. Une installation restée sur l'apparence d'origine (teinte sable, puis Camel) y passe
     * une seule fois ; un thème, une teinte, un accent ou un fond choisis à la main ne bougent pas.
     */
    private fun startingTheme(): String {
        val saved = sp.getString("fantasy", null)
        if (sp.getBoolean(LEATHER_DEFAULT, false)) return saved ?: FantasyTheme.DEFAULT
        val look = runCatching { Look.from(JSONObject(sp.getString("look", "{}")!!)) }.getOrDefault(Look())
        val untouched = look.accent.isEmpty() && look.wallpaper == 0L && if (saved.isNullOrEmpty()) sp.getFloat("hue", 36f) == 36f && !sp.getBoolean("defaultCamel", false) else saved == "camel"
        val theme = if (untouched) FantasyTheme.DEFAULT else saved.orEmpty()
        sp.edit().putBoolean(LEATHER_DEFAULT, true).putBoolean("defaultCamel", true).putString("fantasy", theme).apply()
        return theme
    }

    fun updateMore(f: (Advanced) -> Advanced) = update { it.copy(more = f(it.more)) }
    fun updateLook(f: (Look) -> Look) = update { it.copy(look = f(it.look)) }
    fun updateAlerts(f: (Alerts) -> Alerts) = update { it.copy(alerts = f(it.alerts)) }
    fun updateLock(f: (LockPrefs) -> LockPrefs) = update { it.copy(lock = f(it.lock)) }

    fun update(f: (Settings) -> Settings) {
        val s = f(_settings.value)
        L10n.decimals = s.more.maxDecimals
        if (s.language != _settings.value.language) L10n.choose(s.language)
        _settings.value = s
        sp.edit()
            .putString("name", s.name).putBoolean("onboarded", s.onboarded).putFloat("hue", s.hue)
            .putString("fantasy", s.fantasy).putBoolean("themeIcon", s.themeIcon).putString("appIcon", s.appIcon).putBoolean("hideNotifications", s.hideNotifications)
            .putString("appearance", s.appearance).putFloat("sessionGapHours", s.sessionGapHours.toFloat())
            .putBoolean("curveSubstanceColors", s.curveSubstanceColors).putBoolean("aiJournalConsent", s.aiJournalConsent)
            .putBoolean("ongoingNotification", s.ongoingNotification)
            .putString("serverUrl", s.serverUrl)
            .putLong("lastSync", s.lastSync).putBoolean("reduceMotion", s.reduceMotion)
            .putStringSet("homeHidden", s.homeHidden).putBoolean("autoSync", s.autoSync)
            .putInt("tour", s.tour).putString("glass", s.glass).putBoolean("particles", s.particles).putBoolean("molecules", s.molecules)
            .putString("homeOrder", s.homeOrder.joinToString(",")).putBoolean("pinLive", s.pinLive).putString("advanced", s.more.toJson().toString())
            .putString("look", s.look.toJson().toString()).putString("language", s.language)
            .putString("alerts", s.alerts.toJson().toString()).putString("lock", s.lock.toJson().toString())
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

    private val _quickButtons = MutableStateFlow(runCatching { JSONArray(sp.getString("quickButtons", "[]")).mapObjects { QuickButton.from(it) } }.getOrDefault(emptyList()))
    /** Actions rapides créées par l'utilisateur pour l'accueil. */
    val quickButtons: StateFlow<List<QuickButton>> = _quickButtons

    /** Stories TakoDay déjà vues (« week@20816 » : période et jour). */
    private val _storiesSeen = MutableStateFlow(sp.getStringSet("storiesSeen", emptySet())!!.toSet())
    val storiesSeen: StateFlow<Set<String>> = _storiesSeen
    fun markStorySeen(stamp: String) {
        val day = stamp.substringAfter('@')
        _storiesSeen.value = _storiesSeen.value.filter { it.endsWith("@$day") }.toSet() + stamp
        sp.edit().putStringSet("storiesSeen", _storiesSeen.value).apply()
    }

    private fun saveQuickButtons(l: List<QuickButton>) {
        _quickButtons.value = l
        sp.edit().putString("quickButtons", JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }.toString()).apply()
    }
    fun saveQuickButton(b: QuickButton) = _quickButtons.value.let { l -> saveQuickButtons(if (l.any { it.id == b.id }) l.map { if (it.id == b.id) b else it } else l + b) }
    fun removeQuickButton(id: String) = saveQuickButtons(_quickButtons.value.filterNot { it.id == id })

    private val _profile = MutableStateFlow(runCatching { UserProfile.from(JSONObject(sp.getString("profile", "{}")!!)) }.getOrDefault(UserProfile()))
    val profile: StateFlow<UserProfile> = _profile
    fun updateProfile(f: (UserProfile) -> UserProfile) { _profile.value = f(_profile.value); sp.edit().putString("profile", _profile.value.toJson().toString()).apply() }

    private val _dismissedBanner = MutableStateFlow(sp.getString("dismissedBanner", "") ?: "")
    /** Dernière annonce de l'accueil fermée à la main. */
    val dismissedBanner: StateFlow<String> = _dismissedBanner
    fun dismissBanner(text: String) { _dismissedBanner.value = text; sp.edit().putString("dismissedBanner", text).apply() }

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
    /** Empreintes des codes de verrouillage, chiffrées comme le jeton. */
    fun secret(key: String): String? = secure.getString(key, null)
    fun setSecret(key: String, v: String?) { secure.edit().apply { if (v == null) remove(key) else putString(key, v) }.commit() }
    private val _developer = MutableStateFlow(sp.getBoolean("developer", false))
    /** Espace développeur ouvert depuis TakoAI (voir DevMode). */
    val developer: StateFlow<Boolean> = _developer
    fun setDeveloper(on: Boolean) { _developer.value = on; sp.edit().putBoolean("developer", on).apply() }
    /** Réglages enregistrés, pour l'espace développeur ; tout ce qui touche au compte, aux codes ou au journal est masqué. */
    fun dump(): String = sp.all.toSortedMap().entries.joinToString("\n") { (k, v) ->
        k + " = " + if (listOf("token", "pass", "code", "secret", "key", "pin", "account", "profile", "name", "dose", "newsletter", "alias").any { it in k.lowercase() }) "••••" else v.toString().replace('\n', ' ').take(90)
    }
    /** L'autorisation d'afficher des notifications a déjà été demandée. */
    var askedNotifications: Boolean
        get() = sp.getBoolean("askedNotifications", false)
        set(v) { sp.edit().putBoolean("askedNotifications", v).apply() }
    /** Adresse abonnée à la newsletter depuis ce téléphone. */
    var newsletter: String
        get() = sp.getString("newsletter", "") ?: ""
        set(v) { sp.edit().putString("newsletter", v).apply() }
    /** Le journal leurre est affiché ; il le reste après un redémarrage de l'app. */
    var decoyShown: Boolean
        get() = sp.getBoolean("decoyShown", false)
        set(v) { sp.edit().putBoolean("decoyShown", v).commit() }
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
