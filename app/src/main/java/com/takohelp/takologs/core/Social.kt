package com.takohelp.takologs.core

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder

// Réseau TakoLogs : pseudo, contacts, demandes et photo de profil. Même serveur et mêmes adresses que l'app iPhone.

internal fun JSONObject.text(k: String): String = if (isNull(k)) "" else optString(k)
internal fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

data class SocialPerson(
    val id: String, val username: String = "", val name: String = "", val avatar: String = "",
    val trophies: List<String> = emptyList(),
    /** Date (s) de la photo partagée ; 0 = pas de photo. */
    val photoAt: Long = 0,
) {
    /** Nom affiché : @pseudo, sinon le prénom du compte. */
    val display: String get() = if (username.isNotEmpty()) "@$username" else name.ifEmpty { tl("Membre", "Member") }
    val initial: String get() = username.ifEmpty { name }.take(1).uppercase().ifEmpty { "🐙" }
    fun toJson(): JSONObject = JSONObject().put("user_id", id).put("username", username).put("name", name).put("avatar", avatar)
        .put("trophies", JSONArray(trophies)).put("photo_at", photoAt)

    companion object {
        fun from(o: JSONObject) = SocialPerson(o.text("user_id"), o.text("username"), o.text("name"), o.text("avatar"), o.optJSONArray("trophies").strings(), o.optLong("photo_at"))
    }
}

data class SocialContacts(val friends: List<SocialPerson> = emptyList(), val incoming: List<SocialPerson> = emptyList(), val outgoing: List<SocialPerson> = emptyList()) {
    fun toJson(): JSONObject = JSONObject().apply {
        listOf("friends" to friends, "incoming" to incoming, "outgoing" to outgoing).forEach { (k, l) -> put(k, JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }) }
    }
    companion object {
        fun from(o: JSONObject): SocialContacts {
            fun l(k: String) = o.optJSONArray(k).objects().map(SocialPerson::from).filter { it.id.isNotEmpty() }
            return SocialContacts(l("friends"), l("incoming"), l("outgoing"))
        }
    }
}

/** Appels authentifiés du réseau TakoLogs. */
class SocialApi(private val prefs: Prefs, private val account: AccountStore) {
    val isSignedIn: Boolean get() = account.isSignedIn
    val myId: String get() = account.user.value?.id ?: ""
    val myName: String get() = prefs.settings.value.name.ifBlank { account.user.value?.name ?: "" }

    suspend fun text(path: String, body: JSONObject? = null): String {
        val token = prefs.token ?: throw NetError("unauthorized", message("unauthorized"))
        val r = try {
            Http.request(account.baseUrl() + path, if (body == null) "GET" else "POST", body, token)
        } catch (e: CancellationException) { throw e } catch (e: IOException) { throw NetError("unreachable", message("unreachable")) }
        if (r.status !in 200..299) {
            val code = runCatching { JSONObject(r.body).text("error") }.getOrDefault("").ifEmpty { "http" }
            throw NetError(code, message(code), r.status)
        }
        return r.body
    }

    suspend fun call(path: String, body: JSONObject? = null): JSONObject =
        text(path, body).let { runCatching { JSONObject(it) }.getOrNull() ?: throw NetError("http", message("http")) }

    suspend fun bytes(path: String): ByteArray? {
        val token = prefs.token ?: return null
        return try {
            Http.raw(account.baseUrl() + path, "GET", bearer = token).takeIf { it.status == 200 && it.bytes.isNotEmpty() }?.bytes
        } catch (e: IOException) { null }
    }

    companion object {
        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
        fun message(code: String): String = when (code) {
            "pseudo_invalide" -> tl("3 à 20 caractères : lettres minuscules, chiffres, point ou tiret bas.", "3–20 characters: lowercase letters, digits, dot or underscore.")
            "pseudo_pris" -> tl("Ce pseudo est déjà pris.", "This username is taken.")
            "pseudo_introuvable" -> tl("Aucun membre avec ce pseudo.", "No member with this username.")
            "pseudo_requis" -> tl("Choisis d’abord un pseudo dans tes contacts TakoApp.", "Pick a username in your TakoApp contacts first.")
            "trop_de_posts" -> tl("Tu as beaucoup publié : réessaie dans une heure.", "You’ve posted a lot: try again in an hour.")
            "soi_meme" -> tl("C’est toi !", "That’s you!")
            "pas_contact" -> tl("Cette personne n’est plus dans tes contacts.", "This person is no longer in your contacts.")
            "message_trop_long" -> tl("Fichier trop lourd : 600 Ko maximum.", "File too large: 600 KB maximum.")
            "session_introuvable" -> tl("Aucune session ouverte avec ce code. Vérifie-le avec la personne qui t’a invité.", "No open session with this code. Check it with the person who invited you.")
            "pas_membre" -> tl("Tu ne fais plus partie de cette session.", "You’re no longer part of this session.")
            "unauthorized" -> tl("Ta connexion a expiré. Reconnecte-toi dans Plus › Compte.", "Your sign-in expired. Sign in again in More › Account.")
            else -> AccountStore.message(code)
        }
    }
}

class SocialStore(context: Context, private val api: SocialApi, private val trophies: Trophies) {
    private val sp = context.getSharedPreferences("takologs-social", Context.MODE_PRIVATE)
    private val avatarFile = File(context.filesDir, "avatar.jpg")
    private val photoDir = File(context.cacheDir, "contact-photos").apply { mkdirs() }

    private val _username = MutableStateFlow(sp.getString("username", "") ?: "")
    val username: StateFlow<String> = _username
    private val _contacts = MutableStateFlow(runCatching { SocialContacts.from(JSONObject(sp.getString("contacts", "{}")!!)) }.getOrDefault(SocialContacts()))
    val contacts: StateFlow<SocialContacts> = _contacts
    private val _sharePhoto = MutableStateFlow(sp.getBoolean("share-photo", true))
    val sharePhoto: StateFlow<Boolean> = _sharePhoto
    /** Change à chaque nouvelle photo de profil (0 = pas de photo). */
    private val _avatarVersion = MutableStateFlow(if (avatarFile.exists()) avatarFile.lastModified() else 0L)
    val avatarVersion: StateFlow<Long> = _avatarVersion
    private val _pushDevices = MutableStateFlow<Int?>(null)
    val pushDevices: StateFlow<Int?> = _pushDevices

    /** Nouvelle demande de contact reçue (notification). */
    var onRequest: ((SocialPerson) -> Unit)? = null
    var onContacts: (() -> Unit)? = null

    fun person(id: String): SocialPerson? = _contacts.value.friends.firstOrNull { it.id == id }
    fun relation(id: String): String? = _contacts.value.run {
        when {
            friends.any { it.id == id } -> "friend"
            outgoing.any { it.id == id } -> "pending"
            incoming.any { it.id == id } -> "incoming"
            else -> null
        }
    }

    /** Une autre personne se connecte (ou plus personne) : rien de l'ancien compte ne reste affiché. */
    fun accountChanged() {
        if (sp.getString("owner", "") == api.myId) return
        _username.value = ""; _contacts.value = SocialContacts(); _pushDevices.value = null
        sp.edit().remove("username").remove("contacts").remove("seen").remove("photo-hash").putString("owner", api.myId).apply()
        onContacts?.invoke()
    }

    suspend fun refresh() {
        if (!api.isSignedIn) return
        accountChanged()
        quiet { api.call("/cms-api/social/me") }?.let { me ->
            _username.value = me.text("username")
            sp.edit().putString("username", _username.value).apply()
            if (me.optJSONArray("trophies").strings().toSet() != trophies.unlocked.value.keys) syncTrophies()
            syncPhoto(me.optLong("photo_at"))
        }
        quiet { api.call("/cms-api/social/contacts") }?.let { o ->
            val before = _contacts.value.friends.map { it.id }.toSet()
            val c = SocialContacts.from(o)
            _contacts.value = c
            sp.edit().putString("contacts", c.toJson().toString()).apply()
            val seen = sp.getStringSet("seen", emptySet())!!
            val fresh = c.incoming.filter { it.id !in seen }
            if (fresh.isNotEmpty()) {
                sp.edit().putStringSet("seen", seen + fresh.map { it.id }).apply()
                fresh.forEach { onRequest?.invoke(it) }
            }
            if (before.isNotEmpty() && c.friends.any { it.id !in before }) trophies.event(TrophyEvent.CONTACT_ADDED)
            onContacts?.invoke()
        }
    }

    suspend fun setUsername(u: String) {
        _username.value = api.call("/cms-api/social/username", JSONObject().put("username", u.lowercase())).text("username").ifEmpty { u.lowercase() }
        sp.edit().putString("username", _username.value).apply()
        trophies.event(TrophyEvent.USERNAME_SET)
    }

    suspend fun search(q: String): List<SocialPerson> =
        quiet { api.call("/cms-api/social/search?q=" + SocialApi.enc(q)) }?.optJSONArray("results").objects().map(SocialPerson::from)

    /** Demande par pseudo ou par identifiant (membre d'une session partagée). Rend « accepted » ou « pending ». */
    suspend fun request(username: String? = null, userId: String? = null): String {
        val r = api.call("/cms-api/social/request", JSONObject().apply { username?.let { put("username", it) }; userId?.let { put("user_id", it) } }).text("status").ifEmpty { "pending" }
        trophies.event(if (r == "accepted") TrophyEvent.CONTACT_ADDED else TrophyEvent.CONTACT_REQUEST)
        refresh()
        return r
    }

    suspend fun respond(p: SocialPerson, accept: Boolean) {
        api.call("/cms-api/social/respond", JSONObject().put("user_id", p.id).put("accept", accept))
        if (accept) trophies.event(TrophyEvent.CONTACT_ADDED)
        refresh()
    }

    suspend fun remove(p: SocialPerson) {
        api.call("/cms-api/social/remove", JSONObject().put("user_id", p.id))
        refresh()
    }

    /** Trophées gagnés, visibles sur la fiche contact. */
    suspend fun syncTrophies() { if (api.isSignedIn) quiet { api.call("/cms-api/social/trophies", JSONObject().put("ids", JSONArray(trophies.unlocked.value.keys.sorted()))) } }

    // --- Photo de profil : 384 px, visible des contacts seulement (non chiffrée de bout en bout, contrairement aux messages) ---

    fun avatar(): File? = avatarFile.takeIf { it.exists() }

    suspend fun setAvatar(jpeg: ByteArray?) {
        if (jpeg == null) avatarFile.delete() else avatarFile.writeBytes(jpeg)
        _avatarVersion.value = if (jpeg == null) 0 else System.currentTimeMillis()
        if (jpeg != null) trophies.event(TrophyEvent.AVATAR)
        syncPhoto(1, force = true)
    }

    suspend fun setSharePhoto(on: Boolean) {
        _sharePhoto.value = on
        sp.edit().putBoolean("share-photo", on).apply()
        syncPhoto(1, force = true)
    }

    private suspend fun syncPhoto(serverAt: Long, force: Boolean = false) {
        if (!api.isSignedIn) return
        val sent = sp.getString("photo-hash", null)
        if (!avatarFile.exists() && !force && serverAt > 0 && sent == null) {
            // Photo déjà choisie sur un autre téléphone du même compte : on la reprend ici.
            api.bytes("/cms-api/social/photo?user_id=" + SocialApi.enc(api.myId))?.let {
                avatarFile.writeBytes(it); _avatarVersion.value = serverAt
                sp.edit().putString("photo-hash", hash(it)).apply()
            }
            return
        }
        if (!_sharePhoto.value || !avatarFile.exists()) {
            if (force || sent != null) quiet { api.call("/cms-api/social/photo", JSONObject().put("photo", "")) }?.let { sp.edit().remove("photo-hash").apply() }
            return
        }
        val jpeg = avatarFile.readBytes()
        if (!force && hash(jpeg) == sent && serverAt > 0) return
        quiet { api.call("/cms-api/social/photo", JSONObject().put("photo", ChatCrypto.b64(jpeg))) }?.let { sp.edit().putString("photo-hash", hash(jpeg)).apply() }
    }

    private fun hash(d: ByteArray) = ChatCrypto.sha256(d).joinToString("") { "%02x".format(it) }

    /** Photo d'un contact (gardée en cache, l'ancienne version est effacée). */
    suspend fun photo(p: SocialPerson, path: String = "/cms-api/social/photo?user_id="): File? {
        if (p.photoAt <= 0) return null
        cachedPhoto(p)?.let { return it }
        val d = api.bytes(path + SocialApi.enc(p.id)) ?: return null
        val prefix = safe(p.id) + "-"
        photoDir.listFiles { f -> f.name.startsWith(prefix) }?.forEach { it.delete() }
        return File(photoDir, "$prefix${p.photoAt}.jpg").apply { writeBytes(d) }
    }
    fun cachedPhoto(p: SocialPerson): File? = File(photoDir, "${safe(p.id)}-${p.photoAt}.jpg").takeIf { p.photoAt > 0 && it.exists() }
    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '_' }

    // --- Alertes instantanées quand l'app est fermée (notifications web de takologs.com) ---

    suspend fun refreshPushStatus() { quiet { api.call("/cms-api/social/push-status") }?.let { _pushDevices.value = it.optInt("devices") } }
    suspend fun pushSetupUrl(): String = api.call("/cms-api/social/push-link", JSONObject()).text("url")
    suspend fun sendPushTest(): Int? = quiet { api.call("/cms-api/social/push-test", JSONObject()) }?.optInt("sent")

    // --- Contacts épinglés (accueil, appui long sur l'icône, widget) ---

    private val _pinned = MutableStateFlow(sp.getString("pinned", "")!!.split(",").filter { it.isNotEmpty() })
    val pinned: StateFlow<List<String>> = _pinned
    fun togglePin(id: String) {
        _pinned.update { l -> if (id in l) l - id else (listOf(id) + l).take(8) }
        sp.edit().putString("pinned", _pinned.value.joinToString(",")).apply()
        onContacts?.invoke()
    }
}

/** Exécute un appel réseau dont l'échec n'empêche rien : null si le serveur n'a pas répondu. */
internal suspend fun <T> quiet(f: suspend () -> T): T? = try { f() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
