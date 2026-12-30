package com.takohelp.takologs.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import kotlin.concurrent.thread

/**
 * Réseau TakoLogs miniature : mêmes adresses, mêmes champs et mêmes refus que le serveur en ligne
 * (/cms-api/social, /shared, /social/salon). Le jeton d'un membre est son identifiant.
 */
class FakeSocial {
    class Member(val id: String, var username: String = "", var name: String = "", var pubkey: String = "", var photo: ByteArray? = null, var photoAt: Long = 0, var trophies: List<String> = emptyList())
    class Msg(val id: Long, val sender: String, val recipient: String, val kind: String, val name: String, val body: String, var at: Long, var readAt: Long? = null)
    class Shared(val code: String, val title: String, val owner: String, val members: LinkedHashMap<String, String> = LinkedHashMap(), val doses: MutableMap<String, JSONArray> = HashMap(), val notes: MutableList<JSONObject> = mutableListOf(), val watchers: MutableSet<String> = HashSet())
    /** Membre de l'équipe, pour la modération du Salon. */
    var admin = ""
    class Post(val id: Long, val user: String, val kind: String, val text: String, val payload: String, val photo: String, val at: Long, val likes: MutableSet<String> = HashSet(), var hidden: Boolean = false, var reports: Int = 0)
    /** Code renvoyé à l'envoi d'un message (405 = adresse qui ne sert pas la messagerie). */
    var sendStatus = 200
    /** Demandes reçues par TakoAI, réponse donnée, et code renvoyé. */
    val asked = mutableListOf<JSONObject>()
    var aiAnswer = "Bois de l’eau par petites gorgées, et **reste accompagné**."
    var aiStatus = 200
    private class Refusal(val status: Int, val code: String) : Exception()

    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val url = "http://127.0.0.1:${socket.localPort}"
    val members = LinkedHashMap<String, Member>()
    /** Demandeur → destinataire, accepté ou non. */
    val links = LinkedHashMap<Pair<String, String>, Boolean>()
    val messages = mutableListOf<Msg>()
    val shared = LinkedHashMap<String, Shared>()
    val posts = mutableListOf<Post>()
    val log = mutableListOf<String>()
    private var nextId = 100L
    private fun now() = System.currentTimeMillis() / 1000

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) runCatching { socket.accept() }.getOrNull()?.let { c ->
                thread(isDaemon = true) {
                    c.use { s ->
                        val input = s.getInputStream()
                        val head = StringBuilder()
                        while (!head.endsWith("\r\n\r\n")) { val b = input.read(); if (b < 0) return@use; head.append(b.toChar()) }
                        val line = head.lineSequence().first().split(" ")
                        fun header(n: String) = head.lineSequence().firstOrNull { it.startsWith("$n:", true) }?.substringAfter(':')?.trim()
                        val body = header("Content-Length")?.toIntOrNull()?.let { String(input.readNBytes(it)) } ?: ""
                        val (status, out) = synchronized(this) {
                            try { 200 to handle(line[1], header("Authorization")?.removePrefix("Bearer ") ?: "", body) }
                            catch (e: Refusal) { e.status to """{"ok":false,"error":"${e.code}"}""".toByteArray() }
                        }
                        s.getOutputStream().run { write("HTTP/1.1 $status X\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(out); flush() }
                    }
                }
            }
        }
    }

    private fun friends(a: String, b: String) = links[a to b] == true || links[b to a] == true
    private fun person(m: Member) = JSONObject().put("user_id", m.id).put("username", m.username).put("name", m.name).put("avatar", "").put("photo_at", m.photoAt).put("trophies", JSONArray(m.trophies))
    fun befriend(a: String, b: String) { links[a to b] = true }
    fun put(sender: String, recipient: String, kind: String, name: String, body: String, at: Long = now()): Msg = Msg(++nextId, sender, recipient, kind, name, body, at).also { messages += it }

    private fun handle(target: String, token: String, raw: String): ByteArray {
        val path = target.substringBefore('?')
        val q = target.substringAfter('?', "").split("&").filter { it.contains('=') }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        log += path
        if (path.endsWith("auth-api.php")) return (members[q["token"]]?.let { JSONObject().put("ok", true).put("user", JSONObject().put("id", it.id).put("email", "test@example.test").put("name", it.name)) } ?: JSONObject().put("ok", true)).toString().toByteArray()
        if (path.endsWith("journal-api.php")) return """{"ok":true,"journal":{"experiences":[],"tolerance":[],"deleted":[]}}""".toByteArray()
        if (path.endsWith("ai-send.php")) {
            asked += JSONObject(raw)
            if (aiStatus != 200) throw Refusal(aiStatus, "")
            return JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content", aiAnswer)))).toString().toByteArray()
        }
        val me = members[token] ?: throw Refusal(401, "unauthorized")
        val b = if (raw.isEmpty()) JSONObject() else JSONObject(raw)
        val out: Any = when {
            path.startsWith("/cms-api/social/salon/") -> return salon(path.removePrefix("/cms-api/social/salon/"), me, q, b)
            path.startsWith("/cms-api/social/") -> social(path.removePrefix("/cms-api/social/"), me, q, b)
            path.startsWith("/cms-api/shared/") -> shared(path.removePrefix("/cms-api/shared/"), me, q, b)
            else -> throw Refusal(404, "not_found")
        }
        return if (out is ByteArray) out else out.toString().toByteArray()
    }

    private fun ok() = JSONObject().put("ok", true)
    private fun social(a: String, me: Member, q: Map<String, String>, b: JSONObject): Any = when (a) {
        "me" -> person(me).put("owner", false)
        "trophies" -> { me.trophies = b.getJSONArray("ids").strings().filter { Regex("^[a-z0-9_-]{1,30}$").matches(it) }; ok() }
        "username" -> {
            val u = b.getString("username")
            if (!Regex("^[a-z0-9_.]{3,20}$").matches(u)) throw Refusal(400, "pseudo_invalide")
            if (members.values.any { it !== me && it.username == u }) throw Refusal(409, "pseudo_pris")
            me.username = u; ok().put("username", u)
        }
        "search" -> ok().put("results", JSONArray(members.values.filter { it !== me && it.username.startsWith(q["q"]!!) }.map(::person)))
        "contacts" -> {
            fun l(f: (Pair<String, String>, Boolean) -> String?) = JSONArray(links.entries.mapNotNull { f(it.key, it.value) }.map { person(members[it]!!) })
            ok().put("friends", l { (x, y), acc -> if (!acc) null else if (x == me.id) y else if (y == me.id) x else null })
                .put("incoming", l { (x, y), acc -> if (!acc && y == me.id) x else null }).put("outgoing", l { (x, y), acc -> if (!acc && x == me.id) y else null })
        }
        "request" -> {
            val t = members.values.firstOrNull { it.id == b.optString("user_id") || (it.username.isNotEmpty() && it.username == b.optString("username")) } ?: throw Refusal(404, "pseudo_introuvable")
            if (t === me) throw Refusal(400, "soi_meme")
            if (links.containsKey(t.id to me.id)) links[t.id to me.id] = true else if (!friends(me.id, t.id)) links[me.id to t.id] = false
            ok().put("status", if (friends(me.id, t.id)) "accepted" else "pending")
        }
        "respond" -> { val k = b.getString("user_id") to me.id; if (b.getBoolean("accept")) links[k] = true else links.remove(k); ok() }
        "remove" -> { val u = b.getString("user_id"); links.remove(u to me.id); links.remove(me.id to u); ok() }
        "photo" -> if (b.has("photo")) {
            val s = b.getString("photo")
            if (s.isNotEmpty() && (!s.startsWith("/9j/") || s.length > 200_000)) throw Refusal(400, "photo_invalide")
            me.photo = if (s.isEmpty()) null else ChatCrypto.unb64(s); me.photoAt = if (s.isEmpty()) 0 else now(); ok()
        } else members[q["user_id"]]?.takeIf { it === me || friends(me.id, it.id) }?.photo ?: throw Refusal(404, "aucune_photo")
        "key" -> if (b.has("pubkey")) { me.pubkey = b.getString("pubkey"); ok() }
            else { val u = q["user_id"]!!; if (!friends(me.id, u)) throw Refusal(403, "pas_contact"); ok().put("pubkey", members[u]!!.pubkey) }
        "send" -> {
            if (sendStatus != 200) throw Refusal(sendStatus, "")
            val to = b.getString("user_id")
            if (!friends(me.id, to)) throw Refusal(403, "pas_contact")
            if (b.getString("body").length > 900_000) throw Refusal(413, "message_trop_long")
            check(b.getString("name").length <= 120) { "nom trop long" }
            ok().put("id", put(me.id, to, b.getString("kind"), b.getString("name"), b.getString("body")).id)
        }
        "messages" -> {
            val peer = q["user_id"]; val known = q["known"]?.toLong() ?: 0
            val l = messages.filter { (it.sender == me.id || it.recipient == me.id) && (peer == null || it.sender == peer || it.recipient == peer) }.takeLast(q["limit"]!!.toInt())
            if (peer != null) l.forEach { if (it.recipient == me.id && it.readAt == null) it.readAt = now() }
            ok().put("messages", JSONArray(l.map { JSONObject().put("id", it.id).put("sender", it.sender).put("recipient", it.recipient).put("kind", it.kind).put("name", it.name).put("body", if (it.id <= known) "" else it.body).put("created_at", it.at).put("read_at", it.readAt ?: JSONObject.NULL) }))
        }
        "delete-message" -> { messages.removeAll { it.id == b.getLong("id") && it.sender == me.id }; ok() }
        "unread" -> ok().put("unread", JSONArray(messages.filter { it.recipient == me.id && it.readAt == null && it.kind != "reaction" && it.kind != "call" }.groupBy { it.sender }
            .map { (s, l) -> JSONObject().put("user_id", s).put("count", l.size).put("last_id", l.maxOf { it.id }) }))
        "ring" -> ok().put("rings", JSONArray(messages.filter { it.recipient == me.id && it.kind == "call" && it.name.startsWith("ring:") && now() - it.at < 50 }
            .map { JSONObject().put("id", it.id).put("user_id", it.sender).put("video", it.name == "ring:video").put("created_at", it.at) }))
        "presence" -> ok().put("session", shared.values.firstOrNull { it.members.containsKey(q["user_id"]) }?.let { JSONObject().put("code", it.code).put("title", it.title) } ?: JSONObject.NULL)
        "push-link" -> ok().put("url", "$url/alertes")
        "push-status" -> ok().put("devices", 0)
        "push-test" -> ok().put("sent", 0)
        else -> throw Refusal(404, "not_found")
    }

    private fun shared(a: String, me: Member, q: Map<String, String>, b: JSONObject): Any {
        fun s(code: String) = shared[code] ?: throw Refusal(404, "session_introuvable")
        fun mine(code: String) = s(code).also { if (!it.members.containsKey(me.id)) throw Refusal(403, "pas_membre") }
        return when (a) {
            "mine" -> JSONArray(shared.values.filter { it.members.containsKey(me.id) }.map { JSONObject().put("code", it.code).put("title", it.title).put("owner", it.owner == me.id).put("active", true).put("created_at", now()).put("members", JSONArray(it.members.values)) })
            "create" -> { val c = "ABCD-%04d".format(shared.size + 1); shared[c] = Shared(c, b.getString("title"), me.id).also { it.members[me.id] = b.getString("pseudo") }; ok().put("code", c) }
            "join" -> { s(b.getString("code")).members[me.id] = b.getString("pseudo"); ok() }
            "push" -> { val x = mine(b.getString("code")); if (b.has("ingestions")) x.doses[me.id] = b.getJSONArray("ingestions"); b.optJSONArray("notes").mapObjects { it }.forEach { x.notes += it.put("pseudo", b.getString("pseudo")).put("created_at", now()) }; ok() }
            "watch" -> { mine(b.getString("code")).watchers.let { if (b.getBoolean("on")) it += me.id else it -= me.id }; ok() }
            "watching" -> ok().put("codes", JSONArray(shared.values.filter { me.id in it.watchers }.map { it.code }))
            "get" -> mine(q["code"]!!).let { x ->
                JSONObject().put("code", x.code).put("title", x.title).put("owner", x.owner).put("active", 1)
                    .put("members", JSONArray(x.members.map { (id, p) -> JSONObject().put("user_id", id).put("pseudo", p).put("avatar", "") }))
                    .put("ingestions", JSONArray(x.doses.flatMap { (id, l) -> l.mapObjects { JSONObject(it.toString()).put("user_id", id) } })).put("notes", JSONArray(x.notes))
            }
            "leave" -> { mine(b.getString("code")).run { members.remove(me.id); doses.remove(me.id); watchers -= me.id }; ok() }
            else -> throw Refusal(404, "not_found")
        }
    }

    private fun salon(a: String, me: Member, q: Map<String, String>, b: JSONObject): ByteArray {
        fun view(p: Post) = JSONObject().put("id", p.id).put("author", person(members[p.user]!!)).put("kind", p.kind).put("text", p.text).put("payload", p.payload).put("created_at", p.at)
            .put("hidden", p.hidden).put("reports", if (me.id == admin) p.reports else 0).put("likes", p.likes.size).put("liked", me.id in p.likes).put("has_photo", p.photo.isNotEmpty()).put("mine", p.user == me.id)
        fun post() = posts.firstOrNull { it.id == b.getLong("id") } ?: throw Refusal(404, "introuvable")
        return when (a) {
            "feed" -> JSONObject().put("admin", me.id == admin).put("posts", JSONArray(posts.filter { (!it.hidden || it.user == me.id || me.id == admin) && (q["mode"] != "mine" || it.user == me.id) && (q["mode"] != "hidden" || it.hidden) && it.id < (q["before"]?.toLongOrNull()?.takeIf { n -> n > 0 } ?: Long.MAX_VALUE) }.sortedByDescending { it.id }.take(q["limit"]!!.toInt()).map(::view)))
            "post" -> {
                if (me.username.isEmpty()) throw Refusal(400, "pseudo_requis")
                val photo = b.optString("photo"); if (photo.isNotEmpty() && (!photo.startsWith("/9j/") || photo.length > 420_000)) throw Refusal(400, "photo_invalide")
                if (b.optString("text").isBlank() && photo.isEmpty() && b.optString("payload").isEmpty()) throw Refusal(400, "vide")
                val p = Post(++nextId, me.id, b.getString("kind"), b.optString("text"), b.optString("payload"), photo, now()); posts += p; ok().put("id", p.id)
            }
            "like" -> post().let { if (b.getBoolean("on")) it.likes += me.id else it.likes -= me.id; ok().put("likes", it.likes.size) }
            "delete" -> { posts.removeAll { it.id == b.getLong("id") && (it.user == me.id || me.id == admin) }; ok() }
            "moderate" -> { if (me.id != admin) throw Refusal(403, "interdit"); post().hidden = b.getBoolean("hide"); ok() }
            "report" -> { post().let { it.reports++; if (it.reports >= 3) it.hidden = true }; ok() }
            "photo" -> return posts.firstOrNull { it.id == q["id"]?.toLong() && it.photo.isNotEmpty() }?.let { ChatCrypto.unb64(it.photo) } ?: throw Refusal(404, "introuvable")
            "avatar" -> return members[q["user_id"]]?.photo ?: throw Refusal(404, "aucune_photo")
            else -> throw Refusal(404, "not_found")
        }.toString().toByteArray()
    }

    fun stop() = socket.close()

    companion object {
        /** Connecte l'app de test au compte `id` de ce serveur. */
        fun signIn(app: com.takohelp.takologs.TakoApp, server: FakeSocial, id: String) {
            app.prefs.update { it.copy(serverUrl = server.url, autoSync = false) }
            app.prefs.token = id
            app.prefs.accountJson = JSONObject().put("id", id).put("email", "test@example.test").put("name", server.members[id]!!.name).toString()
        }
    }
}

/** L'autre téléphone (un iPhone) : il chiffre et déchiffre avec le même protocole, sans passer par ChatStore. */
class FakePhone(private val server: FakeSocial, val id: String) {
    var key: ByteArray = ChatCrypto.newPrivateKey()
    fun publish() { server.members[id]!!.pubkey = ChatCrypto.publicKey(key) }
    private fun k(peer: String) = ChatCrypto.conversationKey(key, server.members[peer]!!.pubkey)
    fun send(peer: String, text: String, kind: String = "text", name: String = "", at: Long = System.currentTimeMillis() / 1000) = send(peer, text.toByteArray(), kind, name, at)
    fun send(peer: String, data: ByteArray, kind: String, name: String = "", at: Long = System.currentTimeMillis() / 1000) =
        server.put(id, peer, kind, if (name.isEmpty() || kind == "call") name else "enc:" + ChatCrypto.seal(name.toByteArray(), k(peer)), ChatCrypto.seal(data, k(peer)), at)
    fun read(m: FakeSocial.Msg): String = ChatCrypto.open(m.body, k(if (m.sender == id) m.recipient else m.sender)).toString(Charsets.UTF_8)
    fun name(m: FakeSocial.Msg): String = ChatCrypto.open(m.name.removePrefix("enc:"), k(m.sender)).toString(Charsets.UTF_8)
}
