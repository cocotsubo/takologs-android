package com.takohelp.takologs.core

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

// TakoApp : messagerie chiffrée de bout en bout, compatible avec l'app iPhone (voir ChatCrypto).
// Le serveur garde le chiffré 60 jours au plus ; l'historique déchiffré reste sur le téléphone.

data class ChatMessage(
    val id: Long, val sender: String, val recipient: String, val kind: String, val name: String = "",
    val date: Long, val text: String = "",
    /** Pièce jointe déchiffrée, dans le dossier privé de l'app. */
    val file: String? = null,
    val failed: Boolean = false, val readAt: Long? = null,
    /** Identifiant du membre → emoji. */
    val reactions: Map<String, String> = emptyMap(),
) {
    /** Durée d'un vocal, lue dans son nom (« vocal-37.m4a »). */
    val voiceSeconds: Int get() = name.substringAfterLast('-', "").takeWhile { it.isDigit() }.toIntOrNull() ?: 0
    val card: SessionCard? get() = if (kind == "session" && !failed) SessionCard.decode(text) else null
    val reactionSummary: List<Pair<String, Int>> get() = reactions.values.groupingBy { it }.eachCount().toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

    /** Aperçu d'une ligne (liste des discussions, notification). */
    val preview: String get() = when {
        failed -> tl("Message illisible", "Unreadable message")
        kind == "photo" -> "📷 Photo"
        kind == "file" -> "📎 " + name.ifEmpty { tl("Fichier", "File") }
        kind == "voice" -> "🎤 " + tl("Message vocal", "Voice message") + if (voiceSeconds > 0) " (${clock(voiceSeconds)})" else ""
        kind == "session" -> "📊 " + tl("Session partagée", "Shared session") + (card?.let { " : ${it.title}" } ?: "")
        else -> text.replace('\n', ' ')
    }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("sender", sender).put("recipient", recipient).put("kind", kind).put("name", name)
        .put("date", date).put("text", text).put("failed", failed).apply {
            file?.let { put("file", it) }; readAt?.let { put("readAt", it) }
            if (reactions.isNotEmpty()) put("reactions", JSONObject(reactions))
        }

    companion object {
        fun clock(s: Int): String = "%d:%02d".format(s / 60, s % 60)
        fun from(o: JSONObject) = ChatMessage(
            o.getLong("id"), o.text("sender"), o.text("recipient"), o.text("kind"), o.text("name"), o.getLong("date"), o.text("text"),
            o.text("file").ifEmpty { null }, o.optBoolean("failed"), if (o.isNull("readAt")) null else o.optLong("readAt"),
            o.optJSONObject("reactions")?.let { r -> r.keys().asSequence().associateWith { r.optString(it) } } ?: emptyMap(),
        )
    }
}

/** Signal d'appel déchiffré (offre, réponse, fin) : jamais affiché en bulle. */
class CallSignal(val id: Long, val peer: String, val data: JSONObject)
class CallRing(val id: Long, val peer: String, val video: Boolean, val at: Long)

class ChatStore(private val context: Context, private val prefs: Prefs, private val api: SocialApi, private val trophies: Trophies) {
    private val sp = context.getSharedPreferences("takologs-chat", Context.MODE_PRIVATE)

    private val _threads = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    /** Messages déchiffrés par contact, du plus ancien au plus récent. */
    val threads: StateFlow<Map<String, List<ChatMessage>>> = _threads
    private val _unread = MutableStateFlow<Map<String, Int>>(emptyMap())
    val unread: StateFlow<Map<String, Int>> = _unread
    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending
    val error = MutableStateFlow<String?>(null)
    private val _enabled = MutableStateFlow(false)
    /** TakoApp activée sur ce téléphone, pour ce compte : sa clé publique est celle que le serveur donne aux contacts. */
    val enabled: StateFlow<Boolean> = _enabled

    /** Discussion affichée : pas de notification ni de pastille pour elle. */
    @Volatile var openPeer: String? = null
    /** Durée (s) pendant laquelle l'app se dit ouverte : le serveur n'envoie pas d'alerte web en double. */
    @Volatile var activeFor = 0
    var onCallSignals: ((List<CallSignal>) -> Unit)? = null
    /** Contact, messages reçus depuis le dernier relevé, nombre de non-lus. */
    var onNewMessages: ((peer: String, fresh: List<ChatMessage>, count: Int) -> Unit)? = null
    var onOpened: ((peer: String) -> Unit)? = null

    @Volatile private var owner = ""
    private val refreshing = Mutex()
    private val publishing = Mutex()
    private val keys = HashMap<String, ByteArray>()
    private val pubKeys = HashMap<String, String>()

    val me: String get() = api.myId
    val totalUnread: Int get() = _unread.value.values.sum()

    init { bind() }

    // --- Compte : chaque compte a son dossier et ses repères ---

    private fun folder(id: String = owner) = File(context.filesDir, "takoapp/" + id.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.ifEmpty { "local" }).apply { mkdirs() }
    private fun k(name: String) = "$owner/$name"
    fun file(m: ChatMessage): File? = m.file?.let { File(folder(), it) }?.takeIf { it.exists() }

    /** Suit le compte connecté : l'historique d'un compte n'apparaît jamais dans un autre. */
    @Synchronized
    fun bind() {
        if (me == owner) return
        owner = me
        synchronized(keys) { keys.clear(); pubKeys.clear() }
        _unread.value = emptyMap()
        _enabled.value = owner.isNotEmpty() && sp.getBoolean(k("enabled"), false)
        _threads.value = if (owner.isEmpty()) emptyMap() else runCatching {
            val o = JSONObject(File(folder(), "threads.json").readText())
            o.keys().asSequence().associateWith { p -> o.getJSONArray(p).objects().map(ChatMessage::from) }
        }.getOrDefault(emptyMap())
    }

    private val saveLock = Any()
    private fun save() = synchronized(saveLock) {
        if (owner.isEmpty()) return
        val o = JSONObject()
        _threads.value.forEach { (p, l) -> o.put(p, org.json.JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }) }
        val f = File(folder(), "threads.json"); val tmp = File(folder(), "threads.tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
    }

    // --- Clés ---

    private fun myKey(): ByteArray = synchronized(keys) {
        prefs.chatKey?.let { runCatching { ChatCrypto.unb64(it) }.getOrNull() }?.takeIf { it.size == 32 }
            ?: ChatCrypto.newPrivateKey().also { prefs.chatKey = ChatCrypto.b64(it) }
    }
    val myPublicKey: String get() = ChatCrypto.publicKey(myKey())
    fun fingerprint(peer: String): String? = synchronized(keys) { pubKeys[peer] }?.let(ChatCrypto::fingerprint)

    /**
     * Active TakoApp sur ce téléphone. Le serveur ne garde qu'une clé par compte : un autre téléphone du même compte
     * ne pourra plus lire les nouveaux messages. Jamais fait sans l'accord de l'utilisateur.
     */
    suspend fun enable() {
        bind()
        sp.edit().remove(k("pub")).apply()
        publishKey()
        sp.edit().putBoolean(k("enabled"), true).apply()
        _enabled.value = true
        refresh()
    }

    private suspend fun publishKey() = publishing.withLock {
        val mine = myPublicKey
        if (sp.getString(k("pub"), "") == mine) return@withLock
        api.call("/cms-api/social/key", JSONObject().put("pubkey", mine))
        sp.edit().putString(k("pub"), mine).apply()
    }

    private suspend fun key(peer: String, fresh: Boolean = false): ByteArray? {
        if (!fresh) synchronized(keys) { keys[peer] }?.let { return it }
        val pub = quiet { api.call("/cms-api/social/key?user_id=" + SocialApi.enc(peer)) }?.text("pubkey")?.ifEmpty { null } ?: synchronized(keys) { pubKeys[peer] } ?: return null
        val key = runCatching { ChatCrypto.conversationKey(myKey(), pub) }.getOrNull() ?: return null
        synchronized(keys) { pubKeys[peer] = pub; keys[peer] = key }
        return key
    }

    // --- Envoi ---

    suspend fun sendText(text: String, peer: String): Boolean = text.trim().let { it.isNotEmpty() && send(it.toByteArray(), "text", "", peer) }
    suspend fun sendPhoto(jpeg: ByteArray, peer: String) = send(jpeg, "photo", "photo.jpg", peer)
    suspend fun sendFile(data: ByteArray, name: String, peer: String) = send(data, "file", name, peer)
    /** La durée voyage dans le nom, chiffré comme les autres noms de fichiers. */
    suspend fun sendVoice(data: ByteArray, seconds: Int, peer: String) = send(data, "voice", "vocal-${maxOf(1, seconds)}.m4a", peer)
    suspend fun sendSession(card: SessionCard, peer: String) = send(card.toJson().toByteArray(), "session", "", peer).also { if (it) trophies.event(TrophyEvent.SHARE_SESSION) }

    /** Signal d'appel. Seul « ring:audio / ring:video » est lisible par le serveur, pour faire sonner l'autre téléphone. */
    suspend fun sendCall(data: JSONObject, peer: String, ring: String = "") = send(data.toString().toByteArray(), "call", ring, peer, quiet = true)

    /** Réagit à un message ; reprendre la même réaction la retire. */
    suspend fun react(emoji: String, m: ChatMessage, peer: String) {
        if (me.isEmpty() || m.failed) return
        val now = _threads.value[peer]?.firstOrNull { it.id == m.id } ?: m
        val next = if (now.reactions[me] == emoji) "" else emoji
        applyReactions(peer, listOf(Triple(m.id, me, next)))
        withContext(Dispatchers.IO) { save() }
        send(JSONObject().put("t", m.id).put("e", next).toString().toByteArray(), "reaction", "", peer, quiet = true)
        refresh(peer, force = true)
    }

    private fun applyReactions(peer: String, list: List<Triple<Long, String, String>>) = _threads.update { all ->
        val l = all[peer] ?: return@update all
        all + (peer to l.map { m ->
            var r = m.reactions
            for ((id, who, e) in list) if (id == m.id) r = if (e.isEmpty()) r - who else r + (who to e)
            if (r === m.reactions) m else m.copy(reactions = r)
        })
    }

    /** Dernier envoi refusé : heure et code, jamais le contenu (espace développeur). */
    var lastFailure: String?
        get() = sp.getString("last-failure", null)
        private set(v) { sp.edit().putString("last-failure", L10n.dateTime(System.currentTimeMillis()) + " · " + v).apply() }

    private suspend fun send(data: ByteArray, kind: String, name: String, peer: String, quiet: Boolean = false): Boolean = withContext(Dispatchers.Default) {
        if (!_enabled.value) {
            lastFailure = "inactif"
            if (!quiet) error.value = tl("Active d’abord TakoApp sur ce téléphone : onglet TakoApp › Activer TakoApp.", "Turn on TakoApp on this phone first: TakoApp tab › Turn on TakoApp.")
            return@withContext false
        }
        if (data.size > MAX_ATTACHMENT) { error.value = SocialApi.message("message_trop_long"); return@withContext false }
        if (!quiet) _sending.value = true
        try {
            publishKey()
            val k = key(peer, fresh = true) ?: run {
                lastFailure = "contact sans clé"
                if (kind != "call") error.value = tl("Cette personne n’a pas encore ouvert TakoApp sur la dernière version de l’app. Le message n’est pas parti.",
                    "This person hasn’t opened TakoApp on the latest app version yet. The message wasn’t sent.")
                return@withContext false
            }
            // Le nom d'une pièce jointe est chiffré aussi. 56 octets au plus : scellé, il tient dans les 120 caractères du serveur.
            var short = name
            while (short.toByteArray().size > 56) short = short.dropLast(if (short.last().isLowSurrogate()) 2 else 1)
            val sealedName = if (name.isEmpty() || kind == "call") name else "enc:" + ChatCrypto.seal(short.toByteArray(), k)
            api.call("/cms-api/social/send", JSONObject().put("user_id", peer).put("kind", kind).put("name", sealedName).put("body", ChatCrypto.seal(data, k)))
            if (!quiet) refresh(peer, force = true)
            true
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            lastFailure = (e as? NetError)?.run { code + if (status > 0) " (HTTP $status)" else "" } ?: e.javaClass.simpleName
            // Réseau, clé illisible, stockage plein… : le message reste dans le champ et l'app reste ouverte.
            if (kind != "call") error.value = (e as? NetError)?.message ?: tl("Le message n’est pas parti. Réessaie dans un instant.", "The message wasn’t sent. Try again in a moment.")
            false
        } finally { if (!quiet) _sending.value = false }
    }

    /** Supprime un message : pour tout le monde si c'est le mien, sinon seulement ici. */
    suspend fun delete(m: ChatMessage, peer: String) {
        if (m.sender == me && quiet { api.call("/cms-api/social/delete-message", JSONObject().put("id", m.id)) } == null) {
            error.value = tl("Le message n’a pas pu être supprimé. Vérifie ta connexion.", "The message couldn’t be deleted. Check your connection.")
            return
        }
        hide(listOf(m))
        _threads.update { it + (peer to (it[peer] ?: emptyList()).filterNot { x -> x.id == m.id }) }
        withContext(Dispatchers.IO) { save() }
    }

    /** Efface la discussion sur ce téléphone. */
    suspend fun clear(peer: String) {
        hide(_threads.value[peer] ?: return)
        _threads.update { it + (peer to emptyList()) }
        withContext(Dispatchers.IO) { save() }
    }

    /** Messages effacés ici : ils ne reviennent pas au relevé suivant. */
    private fun hide(list: List<ChatMessage>) {
        list.forEach { file(it)?.delete() }
        sp.edit().putStringSet(k("hidden"), hidden().map { it.toString() }.toSet() + list.map { it.id.toString() }).apply()
    }
    private fun hidden(): Set<Long> = sp.getStringSet(k("hidden"), emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()

    // --- Réception ---

    /** Relève une discussion, ou toutes (liste, pastilles, notifications). */
    suspend fun refresh(peer: String? = null, force: Boolean = false) {
        bind()
        if (!api.isSignedIn || !_enabled.value) return
        if (refreshing.isLocked && !force) return
        withContext(Dispatchers.Default) { refreshing.withLock { quiet { publishKey(); pull(peer) } } }
    }

    private suspend fun pull(peer: String?) {
        // `known` = dernier message déjà déchiffré : le serveur renvoie les plus anciens sans leur chiffré (photos lourdes).
        val local = _threads.value
        val localMax = (if (peer != null) listOf(peer) else local.keys).flatMap { local[it] ?: emptyList() }.filter { !it.failed }.maxOfOrNull { it.id } ?: 0
        val known = if (peer == null) minOf(sp.getLong(k("fetched"), 0), localMax) else localMax
        val raw = api.call("/cms-api/social/messages?limit=$PAGE&known=$known" + (peer?.let { "&user_id=" + SocialApi.enc(it) } ?: "")).optJSONArray("messages").objects()
        val me = this.me
        val hidden = hidden()
        val incoming = LinkedHashMap<String, MutableList<ChatMessage>>()
        val reactions = LinkedHashMap<String, MutableList<Triple<Long, String, String>>>()
        val signals = mutableListOf<CallSignal>()
        val retried = HashSet<String>()

        for (o in raw) {
            val id = o.optLong("id"); if (id in hidden) continue
            val sender = o.text("sender"); val recipient = o.text("recipient"); val kind = o.text("kind"); val body = o.text("body"); val sealedName = o.text("name")
            val other = if (sender == me) recipient else sender
            val at = (o.optDouble("created_at", 0.0) * 1000).toLong()
            val read = o.optLong("read_at").takeIf { it > 0 }?.let { it * 1000 }
            fun openJson(k: ByteArray?) = k?.let { runCatching { JSONObject(ChatCrypto.open(body, it).toString(Charsets.UTF_8)) }.getOrNull() }
            if (kind == "reaction") {
                if (body.isEmpty()) continue
                val r = openJson(key(other)) ?: continue
                if (r.optLong("t") > 0) reactions.getOrPut(other) { mutableListOf() } += Triple(r.optLong("t"), sender, r.text("e"))
                continue
            }
            if (kind == "call") {
                if (sender == me || body.isEmpty() || System.currentTimeMillis() - at > 90_000) continue
                openJson(key(other))?.let { signals += CallSignal(id, other, it) }
                continue
            }
            val seen = local[other]?.firstOrNull { it.id == id }
            if (seen != null && !seen.failed) { incoming.getOrPut(other) { mutableListOf() } += seen.copy(readAt = read ?: seen.readAt); continue }
            if (body.isEmpty()) continue
            var data = key(other)?.let { runCatching { ChatCrypto.open(body, it) }.getOrNull() }
            // La clé du contact a pu changer (nouveau téléphone) : on la relit une fois.
            if (data == null && retried.add(other)) data = key(other, fresh = true)?.let { runCatching { ChatCrypto.open(body, it) }.getOrNull() }
            val name = if (!sealedName.startsWith("enc:")) sealedName
                else key(other)?.let { runCatching { ChatCrypto.open(sealedName.drop(4), it).toString(Charsets.UTF_8) }.getOrNull() } ?: if (kind == "photo") "photo.jpg" else tl("Fichier", "File")
            var m = ChatMessage(id, sender, recipient, kind, name, at, readAt = read)
            m = when {
                data == null -> m.copy(failed = true, text = tl("Message illisible sur ce téléphone (clé différente).", "Unreadable on this phone (different key)."))
                kind == "text" || kind == "session" -> m.copy(text = data.toString(Charsets.UTF_8))
                else -> {
                    // Extension nettoyée (le nom vient du contact) : lettres et chiffres seulement.
                    val ext = name.substringAfterLast('.', "").filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }.take(8)
                        .ifEmpty { when (kind) { "photo" -> "jpg"; "voice" -> "m4a"; else -> "dat" } }
                    File(folder(), "$id.$ext").writeBytes(data)
                    m.copy(file = "$id.$ext", text = name)
                }
            }
            incoming.getOrPut(other) { mutableListOf() } += m
        }
        if (me != this.me) return // compte changé pendant le relevé

        _threads.update { all ->
            val out = all.toMutableMap()
            for ((p, l) in incoming) {
                val byId = (out[p] ?: emptyList()).associateBy { it.id }.toMutableMap()
                for (m in l) {
                    val old = byId[m.id]
                    if (old != null && !old.failed && m.failed) continue
                    byId[m.id] = m.copy(readAt = m.readAt ?: old?.readAt, reactions = m.reactions.ifEmpty { old?.reactions ?: emptyMap() })
                }
                out[p] = byId.values.sortedBy { it.id }
            }
            // Messages supprimés par leur auteur : retirés aussi d'ici (dans la fenêtre relue).
            val regular = raw.filter { it.text("kind") != "reaction" && it.text("kind") != "call" }.map { it.optLong("id") }
            if (peer != null && regular.isNotEmpty() && raw.size < PAGE) {
                val min = regular.min(); val alive = regular.toSet()
                out[peer] = (out[peer] ?: emptyList()).filterNot { it.id >= min && it.id !in alive && it.sender == peer }
            }
            out
        }
        for ((p, l) in reactions) applyReactions(p, l)
        if (peer == null) raw.maxOfOrNull { it.optLong("id") }?.let { if (it > sp.getLong(k("fetched"), 0)) sp.edit().putLong(k("fetched"), it).apply() }
        withContext(Dispatchers.IO) { save() }
        if (signals.isNotEmpty()) withContext(Dispatchers.Main) { onCallSignals?.invoke(signals) }
        pullUnread(notify = peer == null)
    }

    private suspend fun pullUnread(notify: Boolean) {
        val hide = if (prefs.settings.value.hideNotifications) 1 else 0
        val list = api.call("/cms-api/social/unread?app=1&for=$activeFor&hide=$hide").optJSONArray("unread").objects()
        val open = openPeer
        _unread.value = list.associate { it.text("user_id") to it.optInt("count") }.filterKeys { it != open }
        val since = sp.getLong(k("last"), 0)
        list.maxOfOrNull { it.optLong("last_id") }?.let { if (it > since) sp.edit().putLong(k("last"), it).apply() }
        // Premier relevé : on prend le repère sans notifier d'un coup tout l'historique non lu.
        val ready = sp.getBoolean(k("ready"), false)
        if (!ready) sp.edit().putBoolean(k("ready"), true).apply()
        if (!notify || !ready) return
        for (u in list) {
            val p = u.text("user_id")
            if (u.optLong("last_id") <= since || p == open) continue
            onNewMessages?.invoke(p, (_threads.value[p] ?: emptyList()).filter { it.id > since && it.sender == p }, u.optInt("count"))
        }
    }

    /** L'app se ferme : le serveur reprend aussitôt les alertes web. */
    suspend fun leaveForeground() { activeFor = 0; if (_enabled.value && api.isSignedIn) quiet { pullUnread(notify = false) } }

    fun didOpen(peer: String?) {
        openPeer = peer ?: return
        _unread.update { it - peer }
        onOpened?.invoke(peer)
    }

    /** Appels qui sonnent pour moi (moins de 50 s). */
    suspend fun rings(): List<CallRing> = if (!_enabled.value || !api.isSignedIn) emptyList() else
        quiet { api.call("/cms-api/social/ring") }?.optJSONArray("rings").objects().map { CallRing(it.optLong("id"), it.text("user_id"), it.optBoolean("video"), it.optLong("created_at") * 1000) }

    /** Session partagée en cours d'un contact : code et titre. */
    suspend fun presence(peer: String): Pair<String, String>? =
        quiet { api.call("/cms-api/social/presence?user_id=" + SocialApi.enc(peer)) }?.optJSONObject("session")?.let { it.text("code") to it.text("title") }?.takeIf { it.first.isNotEmpty() }

    companion object {
        const val MAX_ATTACHMENT = 600_000
        private const val PAGE = 150
        val QUICK_REACTIONS = listOf("❤️", "😂", "😮", "😢", "🙏", "👍")
    }
}

/** Contacts classés : épinglés, puis discussions récentes et fréquentes, puis sessions déjà échangées. */
fun rankContacts(friends: List<SocialPerson>, threads: Map<String, List<ChatMessage>>, pinned: List<String>, now: Long = System.currentTimeMillis()): List<SocialPerson> {
    val day = 86_400_000.0
    val score = friends.associate { p ->
        val l = threads[p.id] ?: emptyList()
        val days = l.lastOrNull()?.let { (now - it.date) / day } ?: 365.0
        p.id to (if (p.id in pinned) 100.0 else 0.0) + minOf(40, l.count { now - it.date < 30 * day }) + l.count { it.kind == "session" } * 6 + maxOf(0.0, 30 - days * 2)
    }
    return friends.sortedWith(compareByDescending<SocialPerson> { score[it.id] }.thenBy { it.display })
}
