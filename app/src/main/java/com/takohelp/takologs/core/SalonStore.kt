package com.takohelp.takologs.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

// Le Salon : fil public de TakoApp, le même que sur iPhone. Rien n'y est chiffré.
// Modération : signalement (masquée après 3), blocage d'un auteur sur ce téléphone, suppression par l'auteur ou l'équipe.

data class SalonPost(
    val id: Long, val author: SocialPerson, val kind: String, val text: String, val payload: String, val date: Long,
    val hidden: Boolean, val reports: Int, val likes: Int, val liked: Boolean, val hasPhoto: Boolean, val mine: Boolean,
) {
    val card: SessionCard? get() = if (kind == "session") SessionCard.decode(payload) else null
    val trophy: Trophy? get() = if (kind == "trophy") Trophies.all.firstOrNull { it.id == payload } else null

    companion object {
        fun from(o: JSONObject) = SalonPost(
            o.optLong("id"), SocialPerson.from(o.getJSONObject("author")), o.text("kind"), o.text("text"), o.text("payload"), o.optLong("created_at") * 1000,
            o.optBoolean("hidden"), o.optInt("reports"), o.optInt("likes"), o.optBoolean("liked"), o.optBoolean("has_photo"), o.optBoolean("mine"),
        )
    }
}

class SalonStore(context: Context, private val api: SocialApi) {
    private val sp = context.getSharedPreferences("takologs-salon", Context.MODE_PRIVATE)
    private val dir = File(context.cacheDir, "salon")

    private val _posts = MutableStateFlow<List<SalonPost>>(emptyList())
    val posts: StateFlow<List<SalonPost>> = _posts
    private val _admin = MutableStateFlow(false)
    val admin: StateFlow<Boolean> = _admin
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading
    private val _end = MutableStateFlow(true)
    /** Vrai quand il n'y a plus rien à charger. */
    val end: StateFlow<Boolean> = _end
    private val _blocked = MutableStateFlow(sp.getStringSet("blocked", emptySet())!!.toSet())
    val blocked: StateFlow<Set<String>> = _blocked
    private val _rules = MutableStateFlow(sp.getBoolean("rules", false))
    val rulesAccepted: StateFlow<Boolean> = _rules
    private var turn = 0

    fun acceptRules(on: Boolean) { _rules.value = on; sp.edit().putBoolean("rules", on).apply() }

    /** mode : "" (tout), "mine" ou "hidden" (équipe). Le dernier chargement demandé l'emporte. */
    suspend fun load(mode: String = "", more: Boolean = false) {
        if (!api.isSignedIn || (more && _loading.value)) return
        val t = ++turn
        _loading.value = true
        try {
            val before = if (more) _posts.value.lastOrNull()?.id ?: 0 else 0
            val o = api.call("/cms-api/social/salon/feed?limit=$PAGE&before=$before&mode=$mode")
            if (t != turn) return
            val list = o.optJSONArray("posts").mapObjects { SalonPost.from(it) }
            _posts.update { old -> if (more) old + list.filter { n -> old.none { it.id == n.id } } else list }
            _end.value = list.size < PAGE
            _admin.value = o.optBoolean("admin")
        } finally { if (t == turn) _loading.value = false }
    }

    suspend fun post(kind: String, text: String, payload: String = "", photo: ByteArray? = null) {
        val b = JSONObject().put("kind", kind).put("text", text.trim().take(1200)).put("payload", payload)
        photo?.let { b.put("photo", ChatCrypto.b64(it)) }
        api.call("/cms-api/social/salon/post", b)
    }

    suspend fun toggleLike(post: SalonPost) {
        val on = !post.liked
        set(post.id) { it.copy(liked = on, likes = maxOf(0, it.likes + if (on) 1 else -1)) }
        try {
            val n = api.call("/cms-api/social/salon/like", JSONObject().put("id", post.id).put("on", on)).optInt("likes")
            set(post.id) { it.copy(likes = n) }
        } catch (e: Throwable) { set(post.id) { it.copy(liked = post.liked, likes = post.likes) }; throw e }
    }

    suspend fun delete(post: SalonPost) { api.call("/cms-api/social/salon/delete", JSONObject().put("id", post.id)); drop(post) }
    suspend fun report(post: SalonPost, reason: String) { api.call("/cms-api/social/salon/report", JSONObject().put("id", post.id).put("reason", reason)); drop(post) }
    suspend fun moderate(post: SalonPost, hide: Boolean) {
        api.call("/cms-api/social/salon/moderate", JSONObject().put("id", post.id).put("hide", hide))
        set(post.id) { it.copy(hidden = hide) }
    }
    private fun drop(post: SalonPost) = _posts.update { l -> l.filterNot { it.id == post.id } }
    private fun set(id: Long, f: (SalonPost) -> SalonPost) = _posts.update { l -> l.map { if (it.id == id) f(it) else it } }

    fun block(userId: String) = setBlocked(_blocked.value + userId)
    fun unblockAll() = setBlocked(emptySet())
    private fun setBlocked(s: Set<String>) { _blocked.value = s; sp.edit().putStringSet("blocked", s).apply() }

    fun cachedPhoto(id: Long): File? = File(dir, "$id.jpg").takeIf { it.exists() }
    suspend fun photo(id: Long): File? = withContext(Dispatchers.IO) {
        cachedPhoto(id) ?: api.bytes("/cms-api/social/salon/photo?id=$id")?.let { d ->
            dir.mkdirs()
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(80)?.forEach { it.delete() }
            File(dir, "$id.jpg").apply { writeBytes(d) }
        }
    }

    companion object {
        const val PAGE = 25
        private const val MAX_PAYLOAD = 6000
        /** Photo réencodée (ni position ni appareil), assez légère pour le serveur (420 000 caractères une fois codée). */
        fun prepare(data: ByteArray): ByteArray? = Images.jpeg(data, 1280, 0.78, 307_000)

        /** Résumé public : sans lieu, sans humeur, sans code de partage ; les dernières prises sautent si c'est trop long. */
        fun publicCard(e: Experience, includeDoses: Boolean): String {
            var c = SessionCard.from(e, includeDoses).copy(location = "", feeling = null, code = null)
            while (c.toJson().length > MAX_PAYLOAD && c.items.isNotEmpty()) c = c.copy(items = c.items.dropLast(1))
            return c.toJson()
        }
        val reasons: List<Pair<String, () -> String>> = listOf(
            "haine" to { tl("Contenu choquant ou haineux", "Shocking or hateful") },
            "vente" to { tl("Vente ou trafic", "Selling or dealing") },
            "danger" to { tl("Mise en danger", "Endangering") },
            "harcelement" to { tl("Harcèlement", "Harassment") },
            "spam" to { "Spam" },
        )
    }
}
