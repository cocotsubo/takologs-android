package com.takohelp.takologs.core

import com.takohelp.takologs.TakoApp
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Pièce jointe d'une note, au même format que sur l'iPhone. Le fichier reste dans le téléphone où il a été ajouté. */
data class NoteAttachment(val id: String = newId(), val kind: String, val fileName: String, val originalName: String = "") {
    /** Seul le nom compte : un journal importé ne peut pas désigner un fichier hors du dossier des notes. */
    val file: File get() = File(NoteMedia.folder, File(fileName).name)
    fun toJson(): JSONObject = JSONObject().put("id", id).put("kind", kind).put("fileName", fileName).put("originalName", originalName)

    companion object {
        const val PHOTO = "photo"
        const val AUDIO = "audio"
        const val FILE = "file"
        fun from(o: JSONObject): NoteAttachment? = o.str("fileName")?.takeIf { it.isNotBlank() }?.let { NoteAttachment(o.idString() ?: newId(), o.str("kind") ?: FILE, it, o.str("originalName") ?: "") }
    }
}

val TimedNote.files: List<NoteAttachment> get() = attachments.mapObjects { NoteAttachment.from(it) }
fun TimedNote.withFiles(l: List<NoteAttachment>): TimedNote = copy(attachments = if (l.isEmpty()) null else JSONArray().also { a -> l.forEach { a.put(it.toJson()) } })

/** Fichiers des notes : photos, vocaux, documents. */
object NoteMedia {
    val folder: File get() = File(TakoApp.instance.filesDir, "NoteMedia").apply { mkdirs() }

    fun save(data: ByteArray, ext: String, kind: String, originalName: String = ""): NoteAttachment? = runCatching {
        val name = newId() + "." + ext.filter { it.isLetterOrDigit() }.take(8).ifEmpty { "bin" }
        File(folder, name).writeBytes(data)
        NoteAttachment(kind = kind, fileName = name, originalName = originalName)
    }.getOrNull()

    fun delete(a: NoteAttachment) { runCatching { a.file.delete() } }
}
