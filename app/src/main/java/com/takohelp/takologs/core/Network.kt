package com.takohelp.takologs.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// Même serveur que l'app iOS et le site : auth-api.php (compte), journal-api.php (synchro), ai-send.php (TakoAI).

class NetError(val code: String, message: String) : Exception(message)

object Http {
    data class Resp(val status: Int, val body: String)

    suspend fun request(url: String, method: String = "POST", body: JSONObject? = null, bearer: String? = null, timeoutMs: Int = 25_000): Resp =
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
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("User-Agent", "TakoLogs-Android/50.0")
                    bearer?.let { setRequestProperty("Authorization", "Bearer $it") }
                }
                try {
                    if (body != null) {
                        c.doOutput = true
                        c.outputStream.use { it.write(body.toString().toByteArray()) }
                    }
                    val code = c.responseCode
                    if (code in 300..399) {
                        val loc = c.getHeaderField("Location") ?: return@withContext Resp(code, "")
                        target = URL(URL(target), loc).toString()
                        return@repeat
                    }
                    val stream = if (code >= 400) c.errorStream else c.inputStream
                    return@withContext Resp(code, stream?.bufferedReader()?.use { it.readText() } ?: "")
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
        val candidates = listOf("https://www.takologs.com", "https://takologs.com", "https://takohelp.com", "https://www.takohelp.com")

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
        val s = prefs.settings.value.serverUrl.ifBlank { prefs.detectedServer ?: DEFAULT_URL }
        return s.trim().trimEnd('/')
    }

    private suspend fun probe(base: String): Boolean = runCatching {
        val r = Http.request("${base.trimEnd('/')}/auth-api.php?action=session&token=probe", "GET", timeoutMs = 8000)
        JSONObject(r.body).has("ok")
    }.getOrDefault(false)

    /** Cherche un serveur TakoLogs qui répond (adresse personnalisée d'abord) et le mémorise. */
    suspend fun detect(): String? {
        val list = listOfNotNull(prefs.settings.value.serverUrl.ifBlank { null }) + candidates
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

    /** Récupère le journal serveur, le fusionne avec le local puis renvoie le résultat fusionné. */
    suspend fun sync(journal: JournalStore): Boolean {
        val t = prefs.token ?: return false
        _status.value = tl("Synchronisation…", "Syncing…")
        return try {
            val r = Http.request("${baseUrl()}/journal-api.php", "GET", bearer = t)
            if (r.status == 401) { logout(); _status.value = tl("Session expirée : reconnecte-toi.", "Session expired: sign in again."); return false }
            val remote = runCatching { JSONObject(r.body).optJSONObject("journal") }.getOrNull()
            if (remote != null && remote.length() > 0) {
                val last = prefs.settings.value.lastSync.takeIf { it > 0 }
                journal.replaceAll(mergeJournals(journal.db.value, JournalDB.from(remote), last))
            }
            journal.flush()
            val body = JSONObject().put("token", t).put("journal", journal.db.value.toJson()).put("updatedAt", System.currentTimeMillis() / 1000)
            val r2 = Http.request("${baseUrl()}/journal-api.php", body = body, bearer = t)
            if (r2.status !in 200..299) throw IOException("HTTP ${r2.status}")
            prefs.update { it.copy(lastSync = System.currentTimeMillis()) }
            _status.value = tl("Synchronisé", "Synced")
            true
        } catch (e: Exception) {
            _status.value = tl("Échec de la synchronisation (hors ligne ?). Tes données restent sur le téléphone.", "Sync failed (offline?). Your data stays on the phone.")
            false
        }
    }
}

// --- TakoAI (ai-send.php : la clé IA reste côté serveur) ---

data class ChatTurn(val id: String = newId(), val role: String, val content: String)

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
        history.takeLast(12).forEach { msgs.put(JSONObject().put("role", it.role).put("content", it.content)) }
        val r = Http.request("$baseUrl/ai-send.php", body = JSONObject().put("model", "grok-3").put("messages", msgs), timeoutMs = 45_000)
        if (r.status !in 200..299) throw IOException("HTTP ${r.status}")
        val text = JSONObject(r.body).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
        if (text.isEmpty()) throw IOException("empty")
        return text
    }
}
