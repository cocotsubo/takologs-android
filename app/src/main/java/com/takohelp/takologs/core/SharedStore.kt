package com.takohelp.takologs.core

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

// Sessions partagées en direct : mêmes adresses que l'app iPhone et le site (/cms-api/shared).
// Rien ne part sans une action de l'utilisateur.

data class SharedSummary(val code: String, val title: String, val owner: Boolean, val active: Boolean, val members: List<String>)
data class SharedMember(val id: String, val pseudo: String)
data class SharedDose(val userId: String, val name: String, val dose: Double?, val unit: String, val route: String, val time: Long) {
    val key: String get() = "$userId|${name.lowercase()}|${time / 1000}"
}
data class SharedNote(val pseudo: String, val text: String, val time: Long)
data class SharedDetail(val code: String, val title: String, val owner: String, val active: Boolean, val members: List<SharedMember>, val doses: List<SharedDose>, val notes: List<SharedNote>) {
    fun pseudo(id: String): String? = members.firstOrNull { it.id == id }?.pseudo

    companion object {
        /** Lecture tolérante : le serveur renvoie parfois un nombre, parfois un texte ; une ligne illisible est ignorée. */
        fun from(o: JSONObject) = SharedDetail(
            o.str("code") ?: "", o.str("title") ?: "", o.str("owner") ?: "", o.str("active") !in setOf("0", "false"),
            o.optJSONArray("members").mapObjects { SharedMember(it.str("user_id") ?: "", it.str("pseudo").orEmpty().ifEmpty { tl("Invité", "Guest") }) },
            o.optJSONArray("ingestions").mapObjects { d ->
                val name = d.str("substanceName").orEmpty(); val t = d.date("ingestionTime")
                if (name.isEmpty() || t == null) null else SharedDose(d.str("user_id") ?: "", name, d.dbl("dose"), d.str("doseUnit") ?: "", d.str("route") ?: "", t)
            }.sortedBy { it.time },
            o.optJSONArray("notes").mapObjects { n ->
                val text = listOf(n.str("title").orEmpty(), n.str("text").orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
                if (text.isEmpty()) null else SharedNote(n.str("pseudo") ?: "", text, n.date("time") ?: n.date("created_at") ?: 0)
            }.sortedByDescending { it.time },
        )
    }
}

/** Lien entre une session du journal et une session partagée (mémorisé sur le téléphone). */
data class SharedLink(val code: String, val experienceId: String, val includeDoses: Boolean, val auto: Boolean, val digest: String)

class SharedStore(context: Context, private val api: SocialApi, private val journal: JournalStore, private val trophies: Trophies, private val scope: CoroutineScope) {
    private val sp = context.getSharedPreferences("takologs-shared", Context.MODE_PRIVATE)
    private fun k(name: String) = "${api.myId}/$name"

    private val _sessions = MutableStateFlow<List<SharedSummary>>(emptyList())
    val sessions: StateFlow<List<SharedSummary>> = _sessions
    private val _links = MutableStateFlow<List<SharedLink>>(emptyList())
    val links: StateFlow<List<SharedLink>> = _links
    private val _watching = MutableStateFlow<Set<String>>(emptySet())
    /** Codes des sessions suivies : une notification à chaque prise ajoutée par un autre membre. */
    val watching: StateFlow<Set<String>> = _watching
    /** code, titre, qui, substance, autres prises. */
    var onDose: ((code: String, title: String, who: String, what: String, more: Int) -> Unit)? = null
    private var pushJob: Job? = null
    private var owner: String? = null

    init { bind() }

    /** Suit le compte connecté. */
    @Synchronized
    fun bind() {
        if (owner == api.myId) return
        owner = api.myId
        _sessions.value = emptyList()
        _links.value = runCatching {
            JSONArray(sp.getString(k("links"), "[]")).mapObjects { SharedLink(it.getString("code"), it.getString("exp"), it.getBoolean("doses"), it.getBoolean("auto"), it.getString("digest")) }
        }.getOrDefault(emptyList())
        _watching.value = sp.getStringSet(k("watch"), emptySet())!!.toSet()
    }

    suspend fun refresh() {
        bind()
        if (!api.isSignedIn) return
        val a = JSONArray(api.text("/cms-api/shared/mine"))
        _sessions.value = a.mapObjects { o ->
            SharedSummary(o.str("code") ?: "", o.str("title") ?: "", o.str("owner") in setOf("1", "true"), o.str("active") !in setOf("0", "false"), o.optJSONArray("members").strings())
        }
    }

    suspend fun create(title: String): String {
        val code = api.call("/cms-api/shared/create", JSONObject().put("title", title).put("pseudo", api.myName).put("avatar", "")).text("code")
        quiet { refresh() }
        trophies.event(TrophyEvent.SHARE_SESSION)
        return code
    }

    suspend fun join(raw: String): String {
        val code = normalize(raw)
        if (code.length != 9) throw NetError("code", tl("Le code fait 8 caractères, par exemple A1B2-C3D4.", "The code is 8 characters, for example A1B2-C3D4."))
        api.call("/cms-api/shared/join", JSONObject().put("code", code).put("pseudo", api.myName))
        quiet { refresh() }
        return code
    }

    suspend fun detail(code: String): SharedDetail = SharedDetail.from(api.call("/cms-api/shared/get?code=" + SocialApi.enc(code)))

    suspend fun leave(code: String) {
        api.call("/cms-api/shared/leave", JSONObject().put("code", code))
        setLink(code, null)
        _sessions.update { l -> l.filterNot { it.code == code } }
        setWatching(_watching.value - code)
    }

    suspend fun sendNote(code: String, note: String) {
        api.call("/cms-api/shared/push", JSONObject().put("code", code).put("pseudo", api.myName)
            .put("notes", JSONArray().put(JSONObject().put("text", note.take(1000)).put("time", ISO.string(System.currentTimeMillis())))))
    }

    // --- Mes prises : seuls le nom, la voie, l'heure (et la dose si demandé) partent ---

    fun link(code: String): SharedLink? = _links.value.firstOrNull { it.code == code }
    fun linkFor(experienceId: String): SharedLink? = _links.value.firstOrNull { it.experienceId == experienceId }

    private fun setLink(code: String, l: SharedLink?) {
        _links.update { all -> all.filterNot { it.code == code } + listOfNotNull(l) }
        sp.edit().putString(k("links"), JSONArray().also { a -> _links.value.forEach { a.put(JSONObject().put("code", it.code).put("exp", it.experienceId).put("doses", it.includeDoses).put("auto", it.auto).put("digest", it.digest)) } }.toString()).apply()
    }

    private fun rows(e: Experience, doses: Boolean) = JSONArray().also { a ->
        e.sortedIngestions.forEach { i ->
            a.put(JSONObject().put("substanceName", i.substanceName).put("route", i.route).put("ingestionTime", ISO.string(i.ingestionTime)).apply {
                if (doses && i.dose != null) { put("dose", i.dose); put("doseUnit", i.doseUnit) }
            })
        }
    }
    private fun digest(a: JSONArray) = ChatCrypto.sha256(a.toString().toByteArray()).joinToString("") { "%02x".format(it) }

    suspend fun share(e: Experience, code: String, includeDoses: Boolean, auto: Boolean) {
        val rows = rows(e, includeDoses)
        api.call("/cms-api/shared/push", JSONObject().put("code", code).put("ingestions", rows))
        setLink(code, SharedLink(code, e.id, includeDoses, auto, digest(rows)))
    }

    /** Retire mes prises de la session partagée (j'en reste membre). */
    suspend fun unshare(code: String) {
        api.call("/cms-api/shared/push", JSONObject().put("code", code).put("ingestions", JSONArray()))
        setLink(code, null)
    }

    /** Après une modification du journal : met à jour les sessions pour lesquelles l'utilisateur l'a demandé. */
    fun journalChanged(delayMs: Long = 2_000) {
        if (!api.isSignedIn || !journal.isReal || _links.value.none { it.auto }) return
        pushJob?.cancel()
        pushJob = scope.launch { delay(delayMs); pushLinks() }
    }

    internal suspend fun pushLinks() {
        for (l in _links.value.filter { it.auto }) {
            val e = journal.experience(l.experienceId)
            // Démonstration ou leurre à l'écran : la session n'est pas supprimée, elle est cachée.
            if (!journal.isReal) return
            // Session supprimée du journal : ses prises sont aussi retirées du partage.
            if (e == null) { quiet { unshare(l.code) }; continue }
            if (digest(rows(e, l.includeDoses)) != l.digest) quiet { share(e, l.code, l.includeDoses, true) }
        }
    }

    // --- Sessions suivies ---

    private fun setWatching(codes: Set<String>) {
        _watching.value = codes
        sp.edit().putStringSet(k("watch"), codes).apply()
    }
    private fun seen(code: String): Set<String>? = sp.getStringSet(k("seen/$code"), null)?.toSet()
    private fun setSeen(code: String, keys: Set<String>?) = sp.edit().apply { if (keys == null) remove(k("seen/$code")) else putStringSet(k("seen/$code"), keys) }.apply()

    suspend fun toggleWatch(raw: String) {
        val code = raw.uppercase(); val on = code !in _watching.value
        api.call("/cms-api/shared/watch", JSONObject().put("code", code).put("on", on))
        if (on) { prime(code); setWatching(_watching.value + code) } else { setWatching(_watching.value - code); setSeen(code, null) }
    }

    /** Les prises déjà là ne sonnent pas : seules les suivantes déclenchent une alerte. */
    private suspend fun prime(code: String) { quiet { detail(code) }?.let { d -> setSeen(code, d.doses.map { it.key }.toSet()) } }

    suspend fun syncWatched() {
        bind()
        if (!api.isSignedIn) return
        val fresh = quiet { api.call("/cms-api/shared/watching") }?.optJSONArray("codes")?.strings()?.map { it.uppercase() }?.toSet() ?: return
        for (c in fresh - _watching.value) prime(c)
        setWatching(fresh)
    }

    suspend fun checkWatched(now: Long = System.currentTimeMillis()) {
        if (!api.isSignedIn) return
        for (code in _watching.value) {
            val d = quiet { detail(code) } ?: continue
            val known = seen(code)
            val fresh = d.doses.filter { known != null && it.key !in known }
            setSeen(code, (known ?: emptySet()) + d.doses.map { it.key })
            if (!d.active) setWatching(_watching.value - code)
            val recent = fresh.filter { it.userId != api.myId && now - it.time < 3 * 3_600_000 }
            recent.lastOrNull()?.let { onDose?.invoke(code, d.title, d.pseudo(it.userId) ?: tl("Un membre", "A member"), it.name, recent.size - 1) }
        }
    }

    companion object {
        /** « a1b2c3d4 », « A1B2 C3D4 » ou un lien complet donnent le même code. */
        fun normalize(raw: String): String {
            val s = Regex("[?&]code=([^&]+)").find(raw)?.groupValues?.get(1) ?: raw
            val x = s.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
            return if (x.length == 8) x.take(4) + "-" + x.drop(4) else x
        }
    }
}
