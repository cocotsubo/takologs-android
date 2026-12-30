package com.takohelp.takologs.core

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.takohelp.takologs.TakoApp
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

/** TakoCloud : dossier privé du téléphone, et le même service de fichiers que l'app iPhone. */
@RunWith(AndroidJUnit4::class)
@Config(application = TakoApp::class)
class CloudTest {
    private val app = ApplicationProvider.getApplicationContext<TakoApp>()
    private lateinit var http: HttpServer
    private val files = sortedMapOf<String, ByteArray>()
    private var quotaLeft = true

    @Before fun server() {
        L10n.isFrench = true
        http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/files-api.php") { answer(it) }; start() }
    }
    @After fun stop() { http.stop(0); app.prefs.token = null }

    private fun answer(x: HttpExchange) {
        fun out(code: Int, b: ByteArray) { x.sendResponseHeaders(code, b.size.toLong()); x.responseBody.use { it.write(b) } }
        fun refuse(code: Int, why: String) = out(code, JSONObject().put("error", why).toString().toByteArray())
        if (x.requestHeaders.getFirst("Authorization") != "Bearer jeton") return refuse(401, "invalid_session")
        val body = x.requestBody.readBytes()
        val q = x.requestURI.query.orEmpty().split('&').filter { '=' in it }.associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        val multipart = x.requestHeaders.getFirst("Content-Type").orEmpty().startsWith("multipart/form-data")
        when {
            q["action"] == "list" -> {
                val at = q["path"].orEmpty().let { if (it.isEmpty()) "" else "$it/" }
                val inside = files.keys.filter { it.startsWith(at) && it != at }.map { it.removePrefix(at) }
                val items = JSONArray()
                inside.map { it.substringBefore('/') to ('/' in it) }.distinct().forEach { (n, d) -> items.put(JSONObject().put("name", n).put("type", if (d) "folder" else "file").put("size", files[at + n]?.size ?: 0).put("modified", 1_766_000_000)) }
                out(200, JSONObject().put("ok", true).put("items", items).put("used", files.values.sumOf { it.size }).put("quota", 200_000_000).toString().toByteArray())
            }
            q["action"] == "download" -> files[q["path"]]?.let { out(200, it) } ?: refuse(404, "not_found")
            multipart -> {
                if (!quotaLeft) return refuse(413, "quota_exceeded")
                val s = body.toString(Charsets.ISO_8859_1)
                val name = Regex("filename=\"([^\"]+)\"").find(s)!!.groupValues[1].toByteArray(Charsets.ISO_8859_1).toString(Charsets.UTF_8)
                val path = Regex("name=\"path\"\r\n\r\n([^\r]*)\r\n").find(s)!!.groupValues[1].toByteArray(Charsets.ISO_8859_1).toString(Charsets.UTF_8)
                val mark = "--" + x.requestHeaders.getFirst("Content-Type").substringAfter("boundary=")
                files[(if (path.isEmpty()) "" else "$path/") + name] = s.substringAfter("application/octet-stream\r\n\r\n").substringBefore("\r\n$mark").toByteArray(Charsets.ISO_8859_1)
                out(200, "{\"ok\":true}".toByteArray())
            }
            else -> {
                val o = JSONObject(body.toString(Charsets.UTF_8)); val path = o.getString("path")
                when (o.getString("action")) {
                    "mkdir" -> files[(if (path.isEmpty()) "" else "$path/") + o.getString("name") + "/"] = ByteArray(0)
                    "rename" -> files[path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" } + o.getString("name")] = files.remove(path)!!
                    "delete" -> files.keys.filter { it == path || it.startsWith("$path/") }.forEach { files.remove(it) }
                }
                out(200, "{\"ok\":true}".toByteArray())
            }
        }
    }

    /** Le compte est lu à la création du magasin : un nouveau magasin pour chaque connexion. */
    private fun signedIn(): CloudFiles {
        app.prefs.update { it.copy(serverUrl = "http://127.0.0.1:${http.address.port}", autoSync = true) }
        app.prefs.token = "jeton"
        app.prefs.accountJson = JSONObject().put("id", "moi").put("email", "test@example.test").put("name", "Alex").toString()
        return CloudFiles(app, app.prefs, AccountStore(app.prefs))
    }

    @Test fun phoneFolderKeepsFilesPrivate() = runBlocking {
        val c = CloudFiles(app, app.prefs, app.account)
        c.place(CloudPlace.DEVICE)
        assertEquals(listOf("Documents", "Exports", "Photos", "Rapports"), c.state.value.items.map { it.name })
        c.open(c.state.value.items.first())
        c.add("bonjour".toByteArray(), "note.txt"); c.add("bis".toByteArray(), "note.txt"); c.makeFolder("Analyses"); c.add(ByteArray(0), "Photo 10.jpg"); c.add(ByteArray(0), "photo 2.jpg")
        // Dossiers d'abord, puis l'ordre naturel ; un nom déjà pris est numéroté, jamais écrasé.
        assertEquals(listOf("Analyses", "note (2).txt", "note.txt", "photo 2.jpg", "Photo 10.jpg"), c.state.value.items.map { it.name })
        c.delete(c.state.value.items.last()); c.delete(c.state.value.items.last())
        assertEquals(10L, c.state.value.used)
        val first = c.state.value.items.last()
        assertEquals("bonjour", c.export(first)!!.readText())
        c.rename(first, "Analyse labo.txt"); assertNotNull(c.state.value.items.firstOrNull { it.name == "Analyse labo.txt" })
        c.rename(c.state.value.items.first { it.name == "note (2).txt" }, "Analyse labo.txt"); assertEquals(CloudFiles.message("exists"), c.state.value.error)
        c.delete(c.state.value.items.first { it.name == "Analyses" })
        assertEquals(setOf("Analyse labo.txt", "note (2).txt"), c.state.value.items.map { it.name }.toSet())
        c.back(); assertTrue(c.state.value.path.isEmpty()); c.forward(); assertEquals(listOf("Documents"), c.state.value.path)
    }

    @Test fun badNamesAreRefused() {
        assertNull(CloudFiles.clean("  ")); assertNull(CloudFiles.clean(".cache")); assertNull(CloudFiles.clean("a".repeat(121)))
        assertEquals("-journal", CloudFiles.clean("/journal")); assertNull(CloudFiles.clean("../journal"))
        assertEquals("a-b-c", CloudFiles.clean("a/b\\c"))
    }

    @Test fun cloudTalksToTheIphoneService() = runBlocking {
        CloudFiles(app, app.prefs, AccountStore(app.prefs)).let { out -> out.place(CloudPlace.CLOUD); assertNotNull(out.state.value.error); assertTrue(out.state.value.items.isEmpty()) }
        val c = signedIn()
        assertEquals(CloudPlace.CLOUD, c.state.value.place)
        val photo = ByteArray(5000) { (it * 31).toByte() }
        c.goTo(emptyList()); assertNull(c.state.value.error)
        c.makeFolder("Été 2026"); c.open(c.state.value.items.single()); assertEquals("Été 2026", c.state.value.title)
        c.add(photo, "Photo d’été.jpg")
        assertArrayEquals(photo, files["Été 2026/Photo d’été.jpg"])
        assertArrayEquals(photo, c.export(c.state.value.items.single())!!.readBytes())
        c.rename(c.state.value.items.single(), "plage.jpg"); assertEquals(listOf("plage.jpg"), c.state.value.items.map { it.name })
        quotaLeft = false; c.add(photo, "encore.jpg"); assertEquals(CloudFiles.message("quota_exceeded"), c.state.value.error); quotaLeft = true
        c.delete(c.state.value.items.single()); assertTrue(files.keys.none { it.endsWith(".jpg") })
        app.prefs.token = "perime"; c.refresh(); assertEquals(CloudFiles.message("invalid_session"), c.state.value.error)
        // Service éteint : un message, jamais une fermeture de l'app.
        app.prefs.token = "jeton"; http.stop(0); c.refresh(); assertTrue(c.state.value.error!!.startsWith("TakoCloud ne répond pas"))
        c.add(photo, "x.jpg"); assertNotNull(c.state.value.error)
    }
}
