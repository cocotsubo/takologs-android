package com.takohelp.takologs.core

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.takohelp.takologs.TakoApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import kotlin.math.sin

/** Sessions à plusieurs (contre un serveur local), images et onde des vocaux. */
@RunWith(AndroidJUnit4::class)
@Config(application = TakoApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SharedTest {
    private lateinit var app: TakoApp
    private lateinit var server: FakeSocial
    private lateinit var shared: SharedStore
    private val now = System.currentTimeMillis()

    @Before fun setUp() {
        L10n.isFrench = true
        app = ApplicationProvider.getApplicationContext()
        server = FakeSocial()
        listOf("moi" to "Alex", "bob" to "Bob").forEach { (id, n) -> server.members[id] = FakeSocial.Member(id, id, n) }
        FakeSocial.signIn(app, server, "moi")
        shared = store()
    }
    @After fun tearDown() = server.stop()

    private fun store() = SharedStore(app, SocialApi(app.prefs, AccountStore(app.prefs)), app.journal, app.trophies, CoroutineScope(Dispatchers.Unconfined))
    private fun go(f: suspend () -> Unit) = runBlocking { f() }
    private fun session() = Experience(title = "Soirée", location = "Chez Sam", notes = "secret", ingestions = listOf(
        Ingestion(substanceName = "Alcool", dose = 2.0, doseUnit = "verre", route = "Orale", ingestionTime = now - 3_600_000, notes = "secret"),
        Ingestion(substanceName = "Caféine", dose = 80.0, doseUnit = "mg", route = "Orale", ingestionTime = now - 60_000),
    )).let { app.journal.upsert(it) }
    private fun sent(code: String) = server.shared[code]!!.doses["moi"]
    private fun bobDose(name: String, at: Long) = JSONObject().put("substanceName", name).put("route", "Orale").put("ingestionTime", ISO.string(at))

    @Test fun codesAreReadHoweverTheyAreTyped() {
        for (s in listOf("a1b2c3d4", "A1B2 C3D4", "A1B2-C3D4", "takologs://join?code=A1B2-C3D4", "https://takologs.com/x?y=1&code=a1b2-c3d4")) assertEquals(s, "A1B2-C3D4", SharedStore.normalize(s))
        assertEquals("code", runCatching { runBlocking { shared.join("abc") } }.exceptionOrNull().let { (it as NetError).code })
    }

    @Test fun onlyTheNecessaryIsSent() = go {
        val e = session(); val code = shared.create("Soirée")
        shared.share(e, code, includeDoses = false, auto = false)
        val s = sent(code).toString()
        assertEquals(2, sent(code)!!.length())
        for (word in listOf("secret", "Chez Sam", "dose", "verre")) assertFalse(word, s.contains(word))
        shared.share(e, code, includeDoses = true, auto = false)
        assertEquals(2.0, sent(code)!!.getJSONObject(0).getDouble("dose"), 0.0)
    }

    @Test fun deletedDoseLeavesTheSharedSession() = go {
        val e = session(); val code = shared.create("Soirée")
        shared.share(e, code, includeDoses = true, auto = true)
        app.journal.deleteIngestion(e.ingestions[1].id); shared.pushLinks()
        assertEquals(listOf("Alcool"), sent(code).mapObjects { it.getString("substanceName") })
        // Le lien survit au redémarrage de l'app.
        val again = store()
        assertEquals(e.id, again.link(code)?.experienceId)
        app.journal.deleteExperience(e.id); again.pushLinks()
        assertEquals(0, sent(code)!!.length()); assertNull(again.link(code))
    }

    @Test fun manualShareIsNotUpdatedAlone() = go {
        val e = session(); val code = shared.create("Soirée")
        shared.share(e, code, includeDoses = false, auto = false)
        app.journal.deleteIngestion(e.ingestions[1].id); shared.pushLinks()
        assertEquals(2, sent(code)!!.length())
        shared.unshare(code); assertEquals(0, sent(code)!!.length())
        shared.leave(code); assertFalse("moi" in server.shared[code]!!.members); assertTrue(shared.sessions.value.isEmpty())
    }

    @Test fun watchedSessionRingsOnlyForNewDosesOfOthers() = go {
        val x = FakeSocial.Shared("ABCD-0009", "Festival", "bob").apply { members["bob"] = "Bob"; members["moi"] = "Alex" }
        server.shared["ABCD-0009"] = x
        x.doses["bob"] = JSONArray().put(bobDose("MDMA", now - 600_000))
        val rung = mutableListOf<String>()
        shared.onDose = { _, title, who, what, more -> rung += "$title|$who|$what|$more" }
        shared.toggleWatch("ABCD-0009"); shared.checkWatched(now)
        assertTrue(rung.isEmpty())
        x.doses["bob"] = JSONArray().put(bobDose("MDMA", now - 600_000)).put(bobDose("Caféine", now - 60_000))
        x.doses["moi"] = JSONArray().put(bobDose("Alcool", now - 30_000))
        shared.checkWatched(now); shared.checkWatched(now)
        assertEquals(listOf("Festival|Bob|Caféine|0"), rung)
        // Une prise ancienne ajoutée après coup ne sonne pas.
        x.doses["bob"]!!.put(bobDose("THC", now - 5 * 3_600_000)); shared.checkWatched(now)
        assertEquals(1, rung.size)
        shared.toggleWatch("ABCD-0009"); x.doses["bob"]!!.put(bobDose("LSD", now)); shared.checkWatched(now)
        assertEquals(1, rung.size)
    }

    @Test fun picturesAreShrunkAndCleaned() {
        val b = Bitmap.createBitmap(3000, 1500, Bitmap.Config.ARGB_8888).apply { for (x in 0 until 3000 step 7) for (y in 0 until 1500 step 5) setPixel(x, y, Color.rgb(x % 256, y % 256, (x * y) % 256)) }
        val src = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
        val out = Images.jpeg(src, 1280, 0.78, 300_000)!!
        assertTrue(out.size <= 300_000)
        val r = Images.decode(out, 4000)!!
        assertTrue(maxOf(r.width, r.height) <= 1280); assertEquals(2.0, r.width.toDouble() / r.height, 0.02)
        val a = Images.decode(Images.avatar(src)!!, 4000)!!
        assertEquals(384, a.width); assertEquals(384, a.height)
        assertNull(Images.jpeg("pas une image".toByteArray()))
    }

    @Test fun waveformFollowsTheVolume() {
        val n = 30_000
        val bars = Waveform.bars(ShortArray(n) { (sin(it / 5.0) * 20_000 * it / n).toInt().toShort() })
        assertEquals(Waveform.BARS, bars.size); assertEquals(1f, bars.last(), 0f); assertTrue(bars[3] < bars[15] && bars[15] < bars[29])
        assertEquals(List(30) { 0.2f }, Waveform.bars(ShortArray(n)))
        assertNotNull(Waveform.bars(ShortArray(0)))
    }
}
