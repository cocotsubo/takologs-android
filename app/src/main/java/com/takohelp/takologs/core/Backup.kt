package com.takohelp.takologs.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Copie du journal dans un dossier choisi (Drive, carte SD, Nextcloud…), trois secondes après chaque modification, avec 14 jours d'historique.
 * Même principe et mêmes noms de fichiers que « Sauvegarde iCloud » sur iPhone. Rien n'est écrit quand une démonstration ou le leurre est affiché.
 */
class Backup(private val ctx: Context, private val journal: JournalStore, private val scope: CoroutineScope) {
    class State(val folder: String? = null, val last: Long = 0, val error: String? = null, val busy: Boolean = false)

    private val sp = ctx.getSharedPreferences("takologs-backup", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(State(sp.getString("name", null), sp.getLong("last", 0)))
    val state: StateFlow<State> = _state
    private val turn = Mutex()
    private var job: Job? = null
    private val tree: Uri? get() = sp.getString("tree", null)?.let(Uri::parse)

    private fun show(error: String? = _state.value.error, busy: Boolean = false) { _state.value = State(sp.getString("name", null), sp.getLong("last", 0), error, busy) }

    /** Dossier choisi dans le sélecteur du téléphone ; l'accès est gardé après un redémarrage. */
    fun setFolder(uri: Uri) {
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        val name = runCatching { query(DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))).firstOrNull()?.name }.getOrNull() ?: tl("Dossier choisi", "Chosen folder")
        sp.edit().putString("tree", uri.toString()).putString("name", name).apply()
        show(error = null)
        now()
    }

    fun clear() {
        job?.cancel()
        tree?.let { runCatching { ctx.contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } }
        sp.edit().remove("tree").remove("name").apply()
        show(error = null)
    }

    /** Le journal vient de changer. */
    fun schedule() {
        if (tree == null || !journal.isReal) return
        job?.cancel()
        job = scope.launch { delay(3_000); write() }
    }

    fun now() { job?.cancel(); job = scope.launch { write() } }

    private suspend fun write() = turn.withLock {
        val root = tree ?: return@withLock
        if (!journal.isReal) return@withLock
        show(busy = true)
        val error = withContext(Dispatchers.IO) {
            runCatching {
                val text = journal.exportJSON()
                val top = DocumentsContract.getTreeDocumentId(root)
                put(root, top, MAIN, text)
                val history = children(root, top).firstOrNull { it.name == HISTORY && it.folder }?.id
                    ?: DocumentsContract.getDocumentId(DocumentsContract.createDocument(ctx.contentResolver, DocumentsContract.buildDocumentUriUsingTree(root, top), Document.MIME_TYPE_DIR, HISTORY)!!)
                put(root, history, "TakoLogs-${ISO.day(System.currentTimeMillis())}.json", text)
                children(root, history).filter { DAILY.matches(it.name) }.sortedByDescending { it.name }.drop(14)
                    .forEach { runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, DocumentsContract.buildDocumentUriUsingTree(root, it.id)) } }
            }.exceptionOrNull()
        }
        if (error == null) sp.edit().putLong("last", System.currentTimeMillis()).apply()
        show(error?.let { tl("Sauvegarde impossible : le dossier n’est plus accessible. Choisis-le à nouveau.", "Backup failed: the folder can’t be reached any more. Choose it again.") })
    }

    /** Texte de la dernière sauvegarde, ou null. */
    suspend fun latest(): String? = withContext(Dispatchers.IO) {
        val root = tree ?: return@withContext null
        runCatching {
            children(root, DocumentsContract.getTreeDocumentId(root)).firstOrNull { it.name == MAIN }
                ?.let { ctx.contentResolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(root, it.id))?.bufferedReader()?.use { r -> r.readText() } }
        }.getOrNull()
    }

    private class Doc(val id: String, val name: String, val folder: Boolean)

    private fun query(uri: Uri): List<Doc> = ctx.contentResolver.query(uri, arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE), null, null, null)?.use { c ->
        buildList { while (c.moveToNext()) add(Doc(c.getString(0), c.getString(1) ?: "", c.getString(2) == Document.MIME_TYPE_DIR)) }
    }.orEmpty()

    private fun children(root: Uri, id: String): List<Doc> = query(DocumentsContract.buildChildDocumentsUriUsingTree(root, id))

    /** Remplace le contenu du fichier, ou le crée. */
    private fun put(root: Uri, folder: String, name: String, text: String) {
        val file = children(root, folder).firstOrNull { it.name == name }?.let { DocumentsContract.buildDocumentUriUsingTree(root, it.id) }
            ?: DocumentsContract.createDocument(ctx.contentResolver, DocumentsContract.buildDocumentUriUsingTree(root, folder), "application/json", name)!!
        ctx.contentResolver.openOutputStream(file, "wt")!!.use { it.write(text.toByteArray()) }
    }

    private companion object {
        const val MAIN = "TakoLogs-sauvegarde.json"
        const val HISTORY = "Historique"
        val DAILY = Regex("TakoLogs-\\d{4}-\\d{2}-\\d{2}\\.json")
    }
}
