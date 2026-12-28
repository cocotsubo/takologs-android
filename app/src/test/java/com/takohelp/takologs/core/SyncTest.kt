package com.takohelp.takologs.core

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.takohelp.takologs.TakoApp
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * Synchro de bout en bout contre un petit serveur local qui se comporte comme journal-api.php
 * (même fusion : la session la plus récente gagne, les prises des deux versions s'additionnent).
 */
@RunWith(AndroidJUnit4::class)
@Config(application = TakoApp::class)
class SyncTest {
    private lateinit var app: TakoApp
    private lateinit var server: FakeServer

    @Before fun setUp() {
        L10n.isFrench = true
        app = ApplicationProvider.getApplicationContext()
        server = FakeServer()
        app.prefs.update { it.copy(serverUrl = server.url, autoSync = false) }
        app.prefs.token = "jeton-de-test"
        app.prefs.accountJson = """{"id":"1","email":"test@example.test","name":"Test"}"""
    }

    @After fun tearDown() = server.stop()

    private fun account() = AccountStore(app.prefs)
    private fun sync(a: AccountStore = account()) = runBlocking { a.sync(app.journal) }

    private fun session(id: String, vararg doses: String, modifiedAt: String? = null) = JSONObject()
        .put("id", id).put("title", "Session $id").put("experienceDate", "2026-12-01T20:00:00.000Z").put("notes", "")
        .put("ingestions", JSONArray(doses.map { JSONObject().put("id", it).put("substanceName", "Café").put("dose", 80).put("doseUnit", "mg").put("route", "Orale").put("ingestionTime", "2026-12-01T20:00:00.000Z").put("endTime", "2026-12-01T20:30:00.000Z").put("futur", "gardé") }))
        .apply { modifiedAt?.let { put("modifiedAt", it) } }

    /** Stockage plein (un dossier à la place du fichier temporaire) : rien ne plante, rien n'est noté comme fait. */
    @Test fun fullStorageNeitherCrashesNorMarksTheSyncDone() {
        val old = JournalStore(app, app.catalog, app.prefs)
        val block = java.io.File(app.filesDir, "journal.json.tmp").apply { delete(); mkdirs(); java.io.File(this, "x").writeText("x") }
        server.journal = JSONObject().put("experiences", JSONArray(listOf(session("S1", "P1"))))
        val a = account()
        assertFalse(sync(a))
        assertTrue(app.journal.saveFailed.value)
        assertEquals(0L, app.prefs.settings.value.lastSync)
        block.deleteRecursively()
        assertTrue(sync(a))
        assertFalse(app.journal.saveFailed.value)
        assertTrue(app.prefs.settings.value.lastSync > 0)
        old.load(); assertEquals(1, old.db.value.experiences.size)
    }

    @Test fun firstSyncBringsTheWholeJournal() {
        server.journal = JSONObject().put("experiences", JSONArray((1..700).map { session("S$it", *Array(9) { j -> "P$it-$j" }) })).put("tolerance", JSONArray()).put("deleted", JSONArray())
        val a = account()
        assertTrue(sync(a))
        assertEquals(700, app.journal.db.value.experiences.size)
        assertEquals(6300, app.journal.allIngestions.size)
        assertTrue(a.summary.value!!.contains("700 sessions et 6300 prises"))
        // Rien de nouveau ici : le journal complet n'est pas renvoyé.
        assertEquals(0, server.posts)
        // Et il est bien écrit sur le téléphone.
        val again = JournalDB.from(JSONObject(File(app.filesDir, "journal.json").readText()))
        assertEquals(700, again.experiences.size)
        assertEquals("gardé", again.experiences.first().ingestions.first().extra.getString("futur"))
    }

    /** Une prise supprimée puis réimportée depuis une sauvegarde ne doit pas disparaître à la synchro suivante. */
    @Test fun importedBackupSurvivesSyncEvenAfterDeletions() {
        server.journal = JSONObject().put("experiences", JSONArray(listOf(session("S1", "A", "B"))))
        assertTrue(sync())
        val backup = app.journal.exportJSON()
        app.journal.deleteIngestion("A")
        app.journal.deleteExperience("S1")
        assertTrue(sync())
        assertEquals(0, app.journal.allIngestions.size)

        assertEquals(1, app.journal.importText(backup))
        assertTrue(sync())
        assertTrue(sync())
        assertEquals(2, app.journal.allIngestions.size)
        assertEquals(setOf(app.journal.db.value.experiences.single().id), app.journal.allIngestions.map { it.experienceId }.toSet())
    }

    @Test fun localChangesGoUpWithoutLosingUnknownFields() {
        server.journal = JSONObject().put("experiences", JSONArray(listOf(session("S1", "A"))))
        assertTrue(sync())
        app.journal.add(Ingestion(id = "LOCAL", substanceName = "Thé"), "S1")
        assertTrue(app.journal.hasUnsyncedChanges)
        assertTrue(sync())
        assertFalse(app.journal.hasUnsyncedChanges)
        assertEquals(1, server.posts)
        val doses = server.sessionDoses("S1")
        assertEquals(setOf("A", "LOCAL"), doses.keys)
        assertEquals("gardé", doses["A"]!!.getString("futur"))
        assertEquals("2026-12-01T20:30:00.000Z", doses["A"]!!.getString("endTime"))
    }

    /** Défaut de la 50.0 : une modification faite pendant l'envoi était effacée à la synchro suivante. */
    @Test fun editMadeDuringUploadSurvivesNextSync() {
        server.journal = JSONObject().put("experiences", JSONArray(listOf(session("S1", "A"))))
        assertTrue(sync())
        app.journal.upsert(app.journal.experience("S1")!!.copy(title = "avant envoi"))
        server.duringPost = { app.journal.upsert(app.journal.experience("S1")!!.copy(title = "pendant l'envoi")) }
        assertTrue(sync())
        server.duringPost = null
        assertEquals("pendant l'envoi", app.journal.experience("S1")!!.title)
        assertTrue(app.journal.hasUnsyncedChanges)
        assertTrue(sync())
        assertEquals("pendant l'envoi", app.journal.experience("S1")!!.title)
        assertEquals("pendant l'envoi", server.session("S1").getString("title"))
    }

    @Test fun deletedIntakeAndSessionStayDeleted() {
        server.journal = JSONObject().put("experiences", JSONArray(listOf(session("S1", "A", "B"), session("S2", "C"))))
        assertTrue(sync())
        app.journal.deleteIngestion("B")
        app.journal.deleteExperience("S2")
        repeat(3) { assertTrue(sync()) }
        assertEquals(listOf("A"), app.journal.experience("S1")!!.ingestions.map { it.id })
        assertNull(app.journal.experience("S2"))
    }

    @Test fun newerEditFromAnotherDeviceComesIn() {
        server.journal = JSONObject().put("experiences", JSONArray(listOf(session("S1", "A"))))
        assertTrue(sync())
        server.journal = JSONObject().put("experiences", JSONArray(listOf(session("S1", "A", "IPHONE", modifiedAt = "2099-01-01T00:00:00.000Z"))))
        assertTrue(sync())
        assertEquals(setOf("A", "IPHONE"), app.journal.experience("S1")!!.ingestions.map { it.id }.toSet())
    }

    @Test fun refusedSyncOnlySignsOutWhenSessionReallyExpired() {
        val id = app.journal.add(Ingestion(substanceName = "Café"), null)
        server.journalStatus = 401
        server.sessionStatus = 200
        val a = account()
        assertFalse(sync(a))
        assertNotNull(app.prefs.token)
        server.sessionStatus = 401
        assertFalse(sync(a))
        assertNull(app.prefs.token)
        assertNotNull(app.journal.experience(id)) // le journal reste sur le téléphone
    }

    /** Une réponse illisible (page de connexion d'un Wi-Fi public…) ne doit rien effacer ni rien envoyer. */
    @Test fun unreadableAnswerChangesNothing() {
        val id = app.journal.add(Ingestion(substanceName = "Café"), null)
        server.rawAnswer = "<html>Connexion au Wi-Fi</html>"
        assertFalse(sync())
        assertEquals(0, server.posts)
        assertNotNull(app.journal.experience(id))
    }

    @Test fun unreadableFileIsKeptAside() {
        File(app.filesDir, "journal.json").writeText("{ pas du json")
        val store = JournalStore(app, app.catalog, app.prefs)
        store.load()
        assertTrue(store.db.value.experiences.isEmpty())
        assertTrue(app.filesDir.listFiles()!!.any { it.name.startsWith("journal-illisible-") && it.readText() == "{ pas du json" })
    }
}

/** journal-api.php en miniature. */
private class FakeServer {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val url = "http://127.0.0.1:${socket.localPort}"
    @Volatile var journal = JSONObject()
    @Volatile var journalStatus = 200
    @Volatile var sessionStatus = 200
    @Volatile var rawAnswer: String? = null
    @Volatile var posts = 0
    @Volatile var duringPost: (() -> Unit)? = null

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val s = runCatching { socket.accept() }.getOrNull() ?: break
                s.use { c ->
                    val input = c.getInputStream()
                    val head = StringBuilder()
                    while (!head.endsWith("\r\n\r\n")) { val b = input.read(); if (b < 0) break; head.append(b.toChar()) }
                    val lines = head.lines()
                    val length = lines.firstOrNull { it.startsWith("Content-Length:", true) }?.substringAfter(":")?.trim()?.toInt() ?: 0
                    val body = ByteArray(length); var read = 0
                    while (read < length) { val n = input.read(body, read, length - read); if (n < 0) break; read += n }
                    val (status, text) = answer(lines.first(), String(body))
                    val out = text.toByteArray()
                    c.getOutputStream().apply {
                        write("HTTP/1.1 $status OK\r\nContent-Type: application/json\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(out); flush()
                    }
                }
            }
        }
    }

    private fun answer(request: String, body: String): Pair<Int, String> {
        rawAnswer?.let { return 200 to it }
        if (request.contains("auth-api.php")) return sessionStatus to """{"ok":${sessionStatus == 200}}"""
        if (journalStatus != 200) return journalStatus to """{"ok":false}"""
        if (request.startsWith("POST")) {
            posts++
            duringPost?.invoke()
            journal = merge(journal, JSONObject(body).getJSONObject("journal"))
        }
        return 200 to JSONObject().put("ok", true).put("journal", journal).put("updatedAt", 1).toString()
    }

    /** Même règle que `tlMergeJournal` (Worker tako-api). */
    private fun merge(base: JSONObject, inc: JSONObject): JSONObject {
        val out = JSONObject(base.toString())
        val sessions = LinkedHashMap<String, JSONObject>()
        fun modified(o: JSONObject) = ISO.parse(o.optString("modifiedAt")) ?: 0
        fun add(o: JSONObject) {
            val prev = sessions[o.getString("id")]
            if (prev == null) { sessions[o.getString("id")] = o; return }
            if (modified(o) < modified(prev)) return
            val known = o.getJSONArray("ingestions").mapObjects { it.getString("id") }.toSet()
            val merged = JSONObject(o.toString())
            prev.getJSONArray("ingestions").mapObjects { it }.filter { it.getString("id") !in known }.forEach { merged.getJSONArray("ingestions").put(it) }
            sessions[o.getString("id")] = merged
        }
        base.optJSONArray("experiences").mapObjects { it }.forEach(::add)
        inc.optJSONArray("experiences").mapObjects { it }.forEach(::add)
        val deleted = (base.optJSONArray("deleted").strings() + inc.optJSONArray("deleted").strings()).distinct()
        out.put("deleted", JSONArray(deleted))
        out.put("experiences", JSONArray(sessions.values.filter { it.getString("id") !in deleted }))
        inc.keys().forEach { k -> if (k != "deleted" && k != "experiences") out.put(k, inc.get(k)) }
        return out
    }

    fun session(id: String): JSONObject = journal.getJSONArray("experiences").mapObjects { it }.first { it.getString("id") == id }
    fun sessionDoses(id: String): Map<String, JSONObject> = session(id).getJSONArray("ingestions").mapObjects { it }.associateBy { it.getString("id") }
    fun stop() = socket.close()
}
