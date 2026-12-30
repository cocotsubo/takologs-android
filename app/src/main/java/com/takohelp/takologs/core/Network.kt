package com.takohelp.takologs.core

import com.takohelp.takologs.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

// Même serveur que l'app iOS et le site : auth-api.php (compte), journal-api.php (synchro), ai-send.php (TakoAI).

class NetError(val code: String, message: String, val status: Int = 0) : Exception(message)

object Http {
    data class Resp(val status: Int, val body: String)
    class Raw(val status: Int, val bytes: ByteArray)

    suspend fun request(url: String, method: String = "POST", body: JSONObject? = null, bearer: String? = null, timeoutMs: Int = 25_000): Resp =
        raw(url, method, body, bearer, timeoutMs).let { Resp(it.status, it.bytes.toString(Charsets.UTF_8)) }

    /** Réponse brute (photos, fichiers) ; `bytes` remplace le corps JSON pour un envoi de fichier. */
    suspend fun raw(
        url: String, method: String = "POST", body: JSONObject? = null, bearer: String? = null, timeoutMs: Int = 25_000,
        bytes: ByteArray? = body?.toString()?.toByteArray(), type: String = "application/json",
    ): Raw =
        withContext(Dispatchers.IO) {
            var target = url
            // Suit les redirections en conservant la méthode et le corps (http → https, sans www → www…).
            repeat(4) {
                val c = (URL(target).openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    instanceFollowRedirects = false
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Content-Type", type)
                    setRequestProperty("User-Agent", "TakoLogs-Android/${BuildConfig.VERSION_NAME}")
                    bearer?.let { setRequestProperty("Authorization", "Bearer $it") }
                }
                try {
                    if (bytes != null) {
                        c.doOutput = true
                        c.outputStream.use { it.write(bytes) }
                    }
                    val code = c.responseCode
                    if (code in 300..399) {
                        val loc = c.getHeaderField("Location") ?: return@withContext Raw(code, ByteArray(0))
                        target = URL(URL(target), loc).toString()
                        return@repeat
                    }
                    val stream = if (code >= 400) c.errorStream else c.inputStream
                    return@withContext Raw(code, stream?.use { it.readBytes() } ?: ByteArray(0))
                } finally {
                    c.disconnect()
                }
            }
            throw IOException("Too many redirects")
        }
}

data class AccountUser(val id: String, val email: String, val name: String)

class AccountStore(private val prefs: Prefs) {
    private val _user = MutableStateFlow<AccountUser?>(null)
    val user: StateFlow<AccountUser?> = _user
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status

    companion object {
        const val DEFAULT_URL = "https://www.takologs.com"
        /** Un journal complet peut dépasser 1 Mo : on laisse 2 minutes à chaque échange de synchro. */
        const val SYNC_TIMEOUT_MS = 120_000
        private const val NOT_SAVED = "journal non enregistré"
        val candidates = listOf("https://www.takologs.com", "https://takologs.com")

        /**
         * L'ancien nom de domaine ne servait pas la messagerie : une app qui l'avait retenu lisait le compte et le journal,
         * mais aucun message ne partait. Une adresse enregistrée de cette époque devient l'adresse actuelle.
         */
        fun modern(url: String): String = url.trim().trimEnd('/').let { if (Regex("^https?://(www\\.)?takohelp\\.com(/.*)?$", RegexOption.IGNORE_CASE).matches(it)) DEFAULT_URL else it }

        fun message(code: String): String = when (code) {
            "invalid_credentials" -> tl("E-mail ou mot de passe incorrect.", "Wrong email or password.")
            "email_taken" -> tl("Un compte existe déjà avec cet e-mail.", "An account already exists with this email.")
            "weak_password" -> tl("Mot de passe trop faible (8 caractères minimum).", "Password too weak (8 characters minimum).")
            "too_many_attempts", "too_many_signups", "too_many_requests" -> tl("Trop d’essais. Réessaie dans quelques minutes.", "Too many attempts. Try again in a few minutes.")
            "token_expired", "invalid_token" -> tl("Lien expiré. Recommence.", "Link expired. Start again.")
            "invalid_email" -> tl("Adresse e-mail invalide.", "Invalid email address.")
            "invalid_name" -> tl("Indique un prénom ou pseudo (1 à 80 caractères).", "Enter a name (1–80 characters).")
            "missing" -> tl("Remplis tous les champs.", "Please fill in all fields.")
            "email_not_verified" -> tl("Confirme d’abord ton adresse e-mail (lien reçu par mail).", "Please verify your email first (link sent by email).")
            "unreachable" -> tl("Impossible de joindre le serveur TakoLogs. Vérifie ta connexion ou l’adresse dans Réglages › Serveur.", "Can’t reach the TakoLogs server. Check your connection or the address in Settings › Server.")
            "http" -> tl("Le serveur a répondu autre chose que prévu. Vérifie l’adresse dans Réglages › Serveur.", "The server answered unexpectedly. Check the address in Settings › Server.")
            else -> tl("Une erreur est survenue. Réessaie.", "Something went wrong. Try again.")
        }
    }

    init {
        prefs.accountJson?.let { runCatching { JSONObject(it) }.getOrNull() }?.let {
            _user.value = AccountUser(it.optString("id"), it.optString("email"), it.optString("name"))
        }
        if (_user.value == null) prefs.token = null
    }

    val isSignedIn: Boolean get() = prefs.token != null && _user.value != null

    fun baseUrl(): String {
        return modern(prefs.settings.value.serverUrl.ifBlank { prefs.detectedServer ?: DEFAULT_URL })
    }

    private suspend fun probe(base: String): Boolean = runCatching {
        val r = Http.request("${base.trimEnd('/')}/auth-api.php?action=session&token=probe", "GET", timeoutMs = 8000)
        JSONObject(r.body).has("ok")
    }.getOrDefault(false)

    /** Cherche un serveur TakoLogs qui répond (adresse personnalisée d'abord) et le mémorise. */
    suspend fun detect(): String? {
        val list = (listOfNotNull(prefs.settings.value.serverUrl.ifBlank { null }?.let(::modern)) + candidates).distinct()
        for (c in list) if (probe(c)) { prefs.detectedServer = c; return c }
        return null
    }

    private suspend fun call(action: String, body: JSONObject, retried: Boolean = false): JSONObject {
        val url = "${baseUrl()}/auth-api.php?action=" + URLEncoder.encode(action, "UTF-8")
        val r = try {
            Http.request(url, body = body)
        } catch (e: IOException) {
            if (!retried && detect() != null) return call(action, body, true)
            throw NetError("unreachable", message("unreachable"))
        }
        val obj = runCatching { JSONObject(r.body) }.getOrNull()
            ?: run {
                if (!retried && detect() != null) return call(action, body, true)
                throw NetError("http", message("http") + " (HTTP ${r.status})")
            }
        if (!obj.optBoolean("ok")) {
            val code = obj.optString("error", "unknown")
            throw NetError(code, message(code))
        }
        return obj
    }

    private fun store(token: String, u: AccountUser) {
        prefs.token = token
        prefs.accountJson = JSONObject().put("id", u.id).put("email", u.email).put("name", u.name).toString()
        _user.value = u
    }

    private fun parseUser(obj: JSONObject): AccountUser? {
        val u = obj.optJSONObject("user") ?: return null
        val email = u.optString("email")
        return AccountUser(u.optString("id", email), email, u.optString("name", email))
    }

    suspend fun login(email: String, password: String) {
        val obj = call("login", JSONObject().put("email", email.trim().lowercase()).put("password", password))
        val t = obj.optString("token").ifEmpty { throw NetError("invalid", message("invalid")) }
        store(t, parseUser(obj) ?: throw NetError("invalid", message("invalid")))
    }

    /** Renvoie true si l'e-mail de vérification est parti. */
    suspend fun signup(email: String, name: String, password: String): Boolean {
        val n = name.trim().ifEmpty { prefs.settings.value.name.ifEmpty { email.substringBefore('@') } }
        val obj = call("signup", JSONObject().put("email", email.trim().lowercase()).put("name", n).put("password", password))
        return obj.optBoolean("emailSent")
    }

    suspend fun forgot(email: String) { call("forgot-password", JSONObject().put("email", email.trim())) }

    /** Nouveau mot de passe avec le code du lien reçu par e-mail. */
    suspend fun reset(token: String, password: String) {
        if (password.length < 8) throw NetError("weak_password", message("weak_password"))
        call("reset-password", JSONObject().put("token", token.trim()).put("password", password))
    }

    suspend fun logout() {
        prefs.token?.let { t -> runCatching { call("logout", JSONObject().put("token", t)) } }
        prefs.token = null
        prefs.accountJson = null
        _user.value = null
    }

    /** Vérifie au lancement que le jeton est toujours valide. Une erreur réseau ne déconnecte pas. */
    suspend fun validateSession() {
        val t = prefs.token ?: return
        val r = runCatching {
            Http.request("${baseUrl()}/auth-api.php?action=session&token=" + URLEncoder.encode(t, "UTF-8"), "GET")
        }.getOrNull() ?: return
        if (r.status == 401) { logout(); return }
        runCatching { parseUser(JSONObject(r.body)) }.getOrNull()?.let { _user.value = it }
    }

    private val syncMutex = Mutex()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing

    /** Résumé affiché sous « Dernière synchro » (ce téléphone / serveur). */
    private val _summary = MutableStateFlow<String?>(null)
    val summary: StateFlow<String?> = _summary

    val canAutoSync: Boolean get() = isSignedIn && prefs.settings.value.autoSync

    /** Synchro automatique : le rythme (délai, espacement) est géré par `TakoApp.scheduleAutoSync`. */
    suspend fun autoSync(journal: JournalStore): Boolean = canAutoSync && sync(journal)

    /**
     * Récupère le journal du serveur, le fusionne avec celui du téléphone, puis renvoie le résultat si ce téléphone
     * apporte quelque chose. Un journal complet pèse plus d'1 Mo : délais longs, JSON traité hors du fil principal,
     * et tous les champs d'une version plus récente de l'app (iPhone, site) sont conservés.
     */
    suspend fun sync(journal: JournalStore): Boolean = syncMutex.withLock {
        val t = prefs.token ?: return@withLock false
        if (!journal.isReal) return@withLock false
        _syncing.value = true
        _status.value = tl("Synchronisation…", "Syncing…")
        try {
            withContext(Dispatchers.Default) {
                val r = Http.request("${baseUrl()}/journal-api.php", "GET", bearer = t, timeoutMs = SYNC_TIMEOUT_MS)
                if (r.status == 401) return@withContext refused(t)
                if (r.status !in 200..299) throw IOException("HTTP ${r.status}")
                // Réponse illisible = échec : on n'envoie surtout pas un journal partiel par-dessus.
                val remoteJson = JSONObject(r.body).optJSONObject("journal") ?: JSONObject()
                val remote = JournalDB.from(remoteJson)

                // Tout ce qui est modifié après cet instant repartira à la synchro suivante.
                val snapshotAt = System.currentTimeMillis()
                val revision = journal.revision
                val merge = journal.mergeFromServer(remote, prefs.settings.value.lastSync.takeIf { it > 0 }) ?: return@withContext false
                // Journal non enregistré ici : la synchro ne doit pas se noter comme faite.
                if (!journal.flush()) throw IOException(NOT_SAVED)

                var serverSessions = remote.experiences.size
                if (merge.localContributed) {
                    val body = JSONObject().put("token", t).put("journal", merge.db.toJson()).put("updatedAt", snapshotAt / 1000)
                    val r2 = Http.request("${baseUrl()}/journal-api.php", body = body, bearer = t, timeoutMs = SYNC_TIMEOUT_MS)
                    if (r2.status !in 200..299) throw IOException("HTTP ${r2.status}")
                    serverSessions = JSONObject(r2.body).optJSONObject("journal")?.optJSONArray("experiences")?.length() ?: merge.db.experiences.size
                }
                journal.markSynced(revision)
                prefs.update { it.copy(lastSync = snapshotAt) }
                val here = merge.db.experiences.size
                val doses = merge.db.experiences.sumOf { it.ingestions.size }
                _summary.value = tl("$here sessions et $doses prises sur ce téléphone · $serverSessions sessions sur le serveur",
                    "$here sessions and $doses doses on this phone · $serverSessions sessions on the server")
                _status.value = tl("Synchronisé", "Synced")
                true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val why = when {
                e is SocketTimeoutException -> tl("délai dépassé", "timed out")
                e is UnknownHostException -> tl("pas de connexion", "no connection")
                e.message == NOT_SAVED -> tl("stockage du téléphone plein ?", "phone storage full?")
                e.message?.startsWith("HTTP") == true -> e.message
                else -> null
            }
            _status.value = tl("Échec de la synchronisation", "Sync failed") + (why?.let { " ($it)" } ?: "") +
                tl(". Tes données restent sur le téléphone.", ". Your data stays on the phone.")
            false
        } finally {
            _syncing.value = false
        }
    }

    /** Synchro refusée (401) : on ne déconnecte que si le serveur des comptes confirme que la session a expiré. */
    private suspend fun refused(token: String): Boolean {
        val check = runCatching {
            Http.request("${baseUrl()}/auth-api.php?action=session&token=" + URLEncoder.encode(token, "UTF-8"), "GET").status
        }.getOrNull()
        if (check == 401) {
            logout()
            _status.value = tl("Session expirée : reconnecte-toi. Ton journal reste sur le téléphone.", "Session expired: sign in again. Your journal stays on the phone.")
        } else {
            _status.value = tl("Synchro indisponible pour l’instant (ton compte reste connecté).", "Sync unavailable for now (you stay signed in).")
        }
        return false
    }
}

// --- TakoAI (ai-send.php : la clé IA reste côté serveur) ---

object AIService {
    fun systemPrompt(digest: String): String = listOf(
        tl(
            "Tu es TakoAI, assistant de TakoLogs (réduction des risques). Tu réponds à toute question en plus du journal.",
            "You are TakoAI, the TakoLogs assistant (harm reduction). You answer any question as well as the journal.",
        ),
        tl(
            "Pas de conseil médical personnalisé, jamais d’incitation ni de conseil pour augmenter une dose. Distingue les faits documentés, les estimations et les données personnelles. Ne garantis jamais qu’un mélange est sûr. En cas de symptôme grave, oriente vers le 15 ou le 112. Réponds en français naturel et concis, sans JSON.",
            "No personalised medical advice, never encourage use or suggest increasing a dose. Separate documented facts, estimates and personal data. Never guarantee a combination is safe. For serious symptoms, point to emergency services. Natural, concise English, no JSON.",
        ),
        digest,
    ).filter { it.isNotBlank() }.joinToString("\n")

    suspend fun reply(baseUrl: String, history: List<ChatTurn>, digest: String): String {
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", systemPrompt(digest)))
        history.takeLast(12).forEach { t ->
            // La photo part avec la question qui l'accompagne, une seule fois.
            val content: Any = t.photo?.takeIf { t === history.last() }?.let { jpg ->
                JSONArray().put(JSONObject().put("type", "text").put("text", t.content))
                    .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64," + java.util.Base64.getEncoder().encodeToString(jpg))))
            } ?: t.content
            msgs.put(JSONObject().put("role", t.role).put("content", content))
        }
        val r = Http.request("$baseUrl/ai-send.php", body = JSONObject().put("model", "grok-3").put("messages", msgs), timeoutMs = 45_000)
        if (r.status !in 200..299) throw IOException("HTTP ${r.status}")
        val text = JSONObject(r.body).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
        if (text.isEmpty()) throw IOException("empty")
        return text
    }
}
