package com.takohelp.takologs.core

import android.content.Context
import android.icu.text.Collator
import android.icu.text.RuleBasedCollator
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

// TakoCloud : les fichiers de l'utilisateur, sur ce téléphone ou sur le serveur TakoLogs (files-api.php, comme sur iPhone).

/** Un élément du gestionnaire : dossier ou fichier. */
data class CloudItem(val name: String, val isFolder: Boolean, val size: Long = 0, val modified: Long = 0) {
    val id: String get() = (if (isFolder) "d:" else "f:") + name
    val ext: String get() = name.substringAfterLast('.', "").lowercase()
    val symbol: String get() = if (isFolder) "folder.fill" else when (ext) {
        "pdf" -> "doc.richtext.fill"
        "jpg", "jpeg", "png", "heic", "gif", "webp" -> "photo.fill"
        "mp3", "m4a", "wav", "aac" -> "waveform"
        "mp4", "mov" -> "film.fill"
        "json", "csv", "txt", "md" -> "doc.text.fill"
        "zip" -> "doc.zipper"
        else -> "doc.fill"
    }
    /** Couleur de l'icône (0xRRGGBB), celle de l'app iPhone. */
    val tint: Int get() = if (isFolder) 0x5AA9F8 else when (ext) {
        "pdf" -> 0xE5534B
        "jpg", "jpeg", "png", "heic", "gif", "webp" -> 0x3FB27F
        "mp3", "m4a", "wav", "aac" -> 0xE0569B
        "json", "csv" -> 0xD9A441
        else -> 0x8A94A6
    }
    val mime: String get() = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
}

enum class CloudPlace { DEVICE, CLOUD }

/** Ce que la fenêtre TakoCloud affiche. */
data class CloudState(
    val place: CloudPlace, val path: List<String> = emptyList(), val items: List<CloudItem> = emptyList(),
    val used: Long = 0, val quota: Long = 0, val busy: Boolean = false, val error: String? = null, val forward: List<List<String>> = emptyList(),
) {
    val title: String get() = path.lastOrNull() ?: if (place == CloudPlace.CLOUD) "TakoCloud" else tl("Sur ce téléphone", "On this phone")
}

class CloudFiles(private val context: Context, private val prefs: Prefs, private val account: AccountStore) {
    private val _state = MutableStateFlow(CloudState(if (account.isSignedIn && prefs.settings.value.autoSync) CloudPlace.CLOUD else CloudPlace.DEVICE))
    val state: StateFlow<CloudState> = _state

    private val root: File get() = File(context.filesDir, "TakoCloud").also { r -> if (!r.exists()) FOLDERS.forEach { File(r, it).mkdirs() } }
    private fun dir(s: CloudState = _state.value): File = s.path.fold(root) { d, n -> File(d, n) }

    // --- Navigation ---

    suspend fun open(folder: CloudItem) { if (folder.isFolder) go { it.copy(path = it.path + folder.name, forward = emptyList()) } }
    suspend fun back() { if (_state.value.path.isNotEmpty()) go { it.copy(path = it.path.dropLast(1), forward = it.forward + listOf(it.path)) } }
    suspend fun forward() { if (_state.value.forward.isNotEmpty()) go { it.copy(path = it.forward.last(), forward = it.forward.dropLast(1)) } }
    suspend fun goTo(path: List<String>) = go { it.copy(path = path, forward = emptyList()) }
    suspend fun place(p: CloudPlace) = go { CloudState(p) }
    private suspend fun go(f: (CloudState) -> CloudState) { _state.update { f(it).copy(items = emptyList()) }; refresh() }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val at = _state.value
        val next = if (at.place == CloudPlace.DEVICE) local(at) else remote(at)
        // On a changé de dossier pendant la réponse : elle ne concerne plus l'écran.
        _state.update { if (it.place == at.place && it.path == at.path) next.copy(forward = it.forward, busy = false) else it }
    }

    private fun local(at: CloudState): CloudState = at.copy(
        items = dir(at).listFiles().orEmpty().filterNot { it.isHidden }.map { CloudItem(it.name, it.isDirectory, if (it.isFile) it.length() else 0, it.lastModified()) }.sortedWith(ORDER),
        used = root.walkBottomUp().filter { it.isFile }.sumOf { it.length() }, quota = 0, error = null,
    )

    private suspend fun remote(at: CloudState): CloudState {
        if (!account.isSignedIn) return at.copy(items = emptyList(), error = tl("Connecte-toi à ton compte TakoLogs pour utiliser TakoCloud.", "Sign in to your TakoLogs account to use TakoCloud."))
        _state.update { it.copy(busy = true, error = null) }
        return try {
            val o = JSONObject(get("list", at.path.joinToString("/")).toString(Charsets.UTF_8))
            at.copy(
                items = o.optJSONArray("items").objects().map { CloudItem(it.text("name"), it.text("type") == "folder", it.optLong("size"), it.optLong("modified") * 1000) }.sortedWith(ORDER),
                used = o.optLong("used"), quota = o.optLong("quota"), error = null,
            )
        } catch (e: Exception) { at.copy(items = emptyList(), error = why(e)) }
    }

    // --- Actions : chacune se termine par une relecture du dossier ---

    suspend fun makeFolder(raw: String) = act {
        val name = clean(raw) ?: throw NetError("invalid_name", message("invalid_name"))
        if (it.place == CloudPlace.DEVICE) { if (!File(dir(it), name).mkdir()) throw NetError("exists", message("exists")) }
        else post(JSONObject().put("action", "mkdir").put("path", it.path.joinToString("/")).put("name", name))
    }

    suspend fun rename(item: CloudItem, raw: String) = act {
        val name = clean(raw) ?: throw NetError("invalid_name", message("invalid_name"))
        if (name == item.name) return@act
        if (it.place == CloudPlace.DEVICE) {
            val to = File(dir(it), name)
            if (to.exists() || !File(dir(it), item.name).renameTo(to)) throw NetError("exists", message("exists"))
        } else post(JSONObject().put("action", "rename").put("path", (it.path + item.name).joinToString("/")).put("name", name))
    }

    suspend fun delete(item: CloudItem) = act {
        if (it.place == CloudPlace.DEVICE) { if (!File(dir(it), item.name).deleteRecursively()) throw IOException() }
        else post(JSONObject().put("action", "delete").put("path", (it.path + item.name).joinToString("/")))
    }

    suspend fun add(data: ByteArray, raw: String) = act {
        val name = clean(raw) ?: throw NetError("invalid_name", message("invalid_name"))
        if (it.place == CloudPlace.DEVICE) free(dir(it), name).writeBytes(data)
        else {
            if (data.size > MAX_FILE) throw NetError("file_too_large", message("file_too_large"))
            upload(it.path.joinToString("/"), name, data)
        }
    }

    /** Range un export de l'app dans « Exports », sur le téléphone. */
    fun keep(data: ByteArray, name: String, folder: String = "Exports") { clean(name)?.let { n -> free(File(root, folder).apply { mkdirs() }, n).writeBytes(data) } }

    /** Copie prête à être ouverte ou partagée par une autre app. */
    suspend fun export(item: CloudItem): File? = withContext(Dispatchers.IO) {
        val at = _state.value
        val out = File(File(context.cacheDir, "exports").apply { mkdirs() }, item.name)
        try {
            if (at.place == CloudPlace.DEVICE) File(dir(at), item.name).copyTo(out, overwrite = true)
            else {
                _state.update { it.copy(busy = true, error = null) }
                out.writeBytes(get("download", (at.path + item.name).joinToString("/"), 120_000))
            }
            _state.update { it.copy(busy = false) }
            out
        } catch (e: Exception) { _state.update { it.copy(busy = false, error = tl("Téléchargement impossible.", "Download failed.")) }; null }
    }

    private suspend fun act(f: suspend (CloudState) -> Unit) = withContext(Dispatchers.IO) {
        val at = _state.value
        _state.update { it.copy(busy = at.place == CloudPlace.CLOUD, error = null) }
        val error = try { f(at); null } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { why(e) }
        refresh()
        if (error != null) _state.update { it.copy(error = error) }
    }

    // --- Serveur ---

    private fun url(query: String = "") = account.baseUrl() + "/files-api.php" + query
    private fun token(): String = prefs.token ?: throw NetError("missing_token", message("missing_token"))

    private suspend fun get(action: String, path: String, timeoutMs: Int = 25_000): ByteArray =
        checked(Http.raw(url("?action=$action&path=" + SocialApi.enc(path)), "GET", bearer = token(), timeoutMs = timeoutMs))
    private suspend fun post(body: JSONObject) { checked(Http.raw(url(), body = body, bearer = token())) }

    private suspend fun upload(path: String, name: String, data: ByteArray) {
        val mark = "Tako-" + newId()
        val body = ByteArrayOutputStream(data.size + 600)
        fun text(s: String) = body.write(s.toByteArray())
        fun field(k: String, v: String) = text("--$mark\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n")
        field("action", "upload"); field("path", path)
        text("--$mark\r\nContent-Disposition: form-data; name=\"file\"; filename=\"${name.replace("\"", "")}\"\r\nContent-Type: application/octet-stream\r\n\r\n")
        body.write(data); text("\r\n--$mark--\r\n")
        checked(Http.raw(url(), bytes = body.toByteArray(), type = "multipart/form-data; boundary=$mark", bearer = token(), timeoutMs = 120_000))
    }

    private fun checked(r: Http.Raw): ByteArray {
        if (r.status in 200..299) return r.bytes
        val code = runCatching { JSONObject(r.bytes.toString(Charsets.UTF_8)).text("error") }.getOrDefault("").ifEmpty { "${r.status}" }
        throw NetError(code, message(code))
    }
    private fun why(e: Exception): String = (e as? NetError)?.message ?: tl("TakoCloud ne répond pas. Vérifie ta connexion.", "TakoCloud isn’t responding. Check your connection.")

    companion object {
        val FOLDERS = listOf("Documents", "Exports", "Photos", "Rapports")
        const val MAX_FILE = 25 * 1024 * 1024
        /** Ordre du Finder : sans tenir compte des majuscules, et « Photo 2 » avant « Photo 10 ». */
        private val collator = Collator.getInstance().also { (it as? RuleBasedCollator)?.numericCollation = true }
        private val ORDER = compareBy<CloudItem> { !it.isFolder }.thenComparator { a, b -> collator.compare(a.name, b.name) }

        /** Nom sûr, un seul segment ; null s'il n'en reste rien. */
        fun clean(raw: String): String? = raw.replace('/', '-').replace('\\', '-').filterNot { it.isISOControl() }.trim().takeIf { it.isNotEmpty() && !it.startsWith(".") && it.length <= 120 }

        /** « photo.jpg » → « photo (2).jpg » si le nom est pris. */
        private fun free(dir: File, name: String): File {
            val stem = name.substringBeforeLast('.', name); val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
            return generateSequence(1) { it + 1 }.map { File(dir, if (it == 1) name else "$stem ($it)$ext") }.first { !it.exists() }
        }

        fun message(code: String): String = when (code) {
            "invalid_session", "missing_token" -> tl("Session expirée : reconnecte-toi.", "Session expired: sign in again.")
            "quota_exceeded" -> tl("Ton espace TakoCloud est plein (200 Mo).", "Your TakoCloud space is full (200 MB).")
            "file_too_large" -> tl("Fichier trop lourd (25 Mo maximum).", "File too large (25 MB max).")
            "exists" -> tl("Un élément porte déjà ce nom.", "An item with this name already exists.")
            "invalid_name" -> tl("Nom invalide.", "Invalid name.")
            else -> tl("Erreur TakoCloud ($code).", "TakoCloud error ($code).")
        }
    }
}
