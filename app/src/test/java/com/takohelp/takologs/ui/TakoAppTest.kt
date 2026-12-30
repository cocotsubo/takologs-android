package com.takohelp.takologs.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.takohelp.takologs.core.ChatCrypto
import com.takohelp.takologs.core.FakePhone
import com.takohelp.takologs.core.FakeSocial
import com.takohelp.takologs.core.SessionCard
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/** TakoApp à l'écran, contre un serveur local : activation, discussion, contacts, profil, sessions partagées. */
@RunWith(AndroidJUnit4::class)
class TakoAppTest : DemoTest() {
    private lateinit var server: FakeSocial
    private lateinit var lea: FakePhone

    @Before fun people() {
        server = FakeSocial()
        fun add(id: String, pseudo: String, name: String, vararg t: String) { server.members[id] = FakeSocial.Member(id, pseudo, name, trophies = t.toList()) }
        add("moi", "alex.75", "Alex"); add("lea", "lea_h2o", "Léa", "first-step", "off-7", "harm-reduction", "friend"); add("sam", "sam", "Sam", "notes"); add("noe", "noe.b", "Noé"); add("ines", "ines", "Inès")
        server.befriend("lea", "moi"); server.befriend("moi", "sam"); server.links["noe" to "moi"] = false; server.links["moi" to "ines"] = false
        server.members["lea"]!!.run { photo = picture(200, 200, 0xFFFFB199.toInt(), 0xFFB0305A.toInt()); photoAt = 5 }
        lea = FakePhone(server, "lea").apply { publish() }
        FakePhone(server, "sam").publish()
        FakeSocial.signIn(app, server, "moi")
        // Le compte est lu à la création du magasin : on le relit pour ce test.
        app.account.javaClass.getDeclaredField("_user").apply { isAccessible = true }.let { f ->
            @Suppress("UNCHECKED_CAST") (f.get(app.account) as kotlinx.coroutines.flow.MutableStateFlow<com.takohelp.takologs.core.AccountUser?>).value = com.takohelp.takologs.core.AccountUser("moi", "test@example.test", "Alex")
        }
        app.chat.bind(); app.shared.bind()
    }
    @After fun stop() = server.stop()

    private fun picture(w: Int, h: Int, a: Int, b: Int): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP) })
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    }
    /** Laisse arriver les réponses du serveur local et les images. */
    private fun settle(ms: Long = 500) { repeat(4) { Thread.sleep(ms / 4); compose.mainClock.advanceTimeBy(300); compose.waitForIdle() } }
    private fun until(what: () -> Boolean) { val end = System.currentTimeMillis() + 8_000; while (!what() && System.currentTimeMillis() < end) settle(80); assertTrue(what()) }
    private fun conversation() {
        runBlocking { app.social.refresh(); app.chat.enable() }
        val now = System.currentTimeMillis() / 1000
        val me = ChatCrypto.conversationKey(ChatCrypto.unb64(app.prefs.chatKey!!), server.members["lea"]!!.pubkey)
        fun mine(text: String, at: Long) = server.put("moi", "lea", "text", "", ChatCrypto.seal(text.toByteArray(), me), at)
        lea.send("moi", "Bien rentrée hier, merci d’avoir attendu avec moi 💛", at = now - 86_400)
        val m = mine("Avec plaisir ! Pense à dormir un peu.", now - 86_000).also { it.readAt = now - 85_000 }
        lea.send("moi", """{"t":${m.id},"e":"❤️"}""", "reaction", at = now - 85_900)
        lea.send("moi", picture(400, 300, 0xFF6BC6FF.toInt(), 0xFF17694A.toInt()), "photo", "photo.jpg", now - 900)
        lea.send("moi", ByteArray(3000), "voice", "vocal-37.m4a", now - 800)
        val card = SessionCard("Soirée chez Sam", now * 1000 - 5_400_000, now * 1000 - 1_800_000, listOf(SessionCard.Item("Alcool", 2.0, "verre", "Orale", now * 1000 - 5_400_000, now * 1000 - 2_700_000), SessionCard.Item("Caféine", 80.0, "mg", "Orale", now * 1000 - 1_800_000)))
        server.put("moi", "lea", "session", "", ChatCrypto.seal(card.toJson().toByteArray(), me), now - 600)
        lea.send("moi", ByteArray(84_000), "file", "analyse-labo.pdf", now - 500)
        lea.send("moi", "Tu as bu de l’eau ?", at = now - 60); lea.send("moi", "On fait un point à 23 h", at = now - 50)
    }

    @Test fun activationIsExplicit() = launch { sc ->
        open(sc, "messages"); settle()
        shot("70-takoapp-activation")
        assertEquals("", server.members["moi"]!!.pubkey)
        tap("Activer TakoApp", scroll = true)
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/71-takoapp-avertissement.png")
        assertEquals("", server.members["moi"]!!.pubkey)
        compose.onAllNodesWithText("Activer").onLast().performClick()
        until { app.chat.enabled.value }
        assertEquals(app.chat.myPublicKey, server.members["moi"]!!.pubkey)
    }

    /** Écrire avant d'avoir activé TakoApp : le bouton est dans la discussion. L'identifiant du contact peut contenir n'importe quoi. */
    @Test fun activationFromAConversation() {
        val id = "zoé/1 %2F?a=b&c+d#e|@x"
        server.members[id] = FakeSocial.Member(id, "zoe.k", "Zoé"); server.befriend("moi", id)
        val zoe = FakePhone(server, id).apply { publish() }
        runBlocking { app.social.refresh() }
        launch { sc ->
            open(sc, "messages?user=" + android.net.Uri.encode(id)); settle(800); shot("79-discussion-a-activer")
            assertTrue(compose.onAllNodes(hasContentDescription("Écrire un message")).fetchSemanticsNodes().isEmpty())
            compose.onAllNodesWithText("Activer TakoApp").onLast().performClick(); settle()
            assertEquals("", server.members["moi"]!!.pubkey)
            compose.onAllNodesWithText("Activer").onLast().performClick()
            until { app.chat.enabled.value }; settle(800)
            compose.onNode(hasContentDescription("Écrire un message")).performTextInput("Coucou Zoé")
            settle(); compose.onNodeWithContentDescription("Envoyer").performClick()
            until { server.messages.lastOrNull()?.recipient == id }
            assertEquals("Coucou Zoé", zoe.read(server.messages.last()))
            // Refus du serveur : le texte revient dans le champ et l'app l'explique.
            server.sendStatus = 405
            compose.onNode(hasContentDescription("Écrire un message")).performTextInput("Tu es là ?")
            settle(); compose.onNodeWithContentDescription("Envoyer").performClick()
            until { app.chat.error.value != null }; settle(); compose.onAllNodesWithText("OK").onLast().performClick(); settle()
            assertTrue(compose.onAllNodesWithText("Tu es là ?").fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test fun conversationScreens() {
        conversation()
        launch { sc ->
            open(sc, "messages"); settle(1200); shot("72-takoapp-liste")
            open(sc, "messages?user=lea"); settle(1500); shot("73-discussion")
            compose.onNode(hasContentDescription("Écrire un message")).performTextInput("Oui, deux verres ! Et toi ?")
            settle(); compose.onNodeWithContentDescription("Envoyer").performClick()
            until { server.messages.last().sender == "moi" && server.messages.last().kind == "text" }
            assertEquals("Oui, deux verres ! Et toi ?", lea.read(server.messages.last()))
            until { compose.onAllNodesWithText("Oui, deux verres", substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodesWithText("On fait un point", substring = true).onFirst().performTouchInput { longClick() }
            settle(); shot("74-message-actions")
            compose.onAllNodesWithText("👍").onFirst().performClick()
            until { server.messages.last().kind == "reaction" }
            settle(1200); shot("75-discussion-reaction")
            open(sc, "contacts"); settle(); shot("76-contacts")
            open(sc, "profile"); settle(); shot("77-profil")
        }
    }

    @Test fun conversationFollowsThemesAndWallpapers() {
        conversation()
        runBlocking { app.chat.refresh("lea", force = true) }
        for (t in listOf("retro", "leopard", "encyclo", "archives", "futur")) assertTrue(t, FantasyTheme.find(t) != null)
        launch { sc ->
            for (t in listOf("retro", "leopard", "encyclo", "archives", "futur")) {
                app.prefs.update { it.copy(fantasy = t) }
                open(sc, "messages?user=lea"); settle(700); shot("78-discussion-$t")
                sc.onActivity { it.onBackPressedDispatcher.onBackPressed() }; settle(200)
            }
            app.prefs.update { it.copy(fantasy = "", appearance = "dark") }
            app.wallpapers.set("aurore", null)
            open(sc, "messages?user=lea"); settle(700); shot("78-discussion-sombre-aurore")
        }
    }

    @Test fun sharedSessionScreens() {
        server.shared["ABCD-1234"] = FakeSocial.Shared("ABCD-1234", "Festival", "lea").apply {
            members["lea"] = "Léa"; members["moi"] = "Alex"
            val t = System.currentTimeMillis()
            doses["lea"] = JSONArray().put(JSONObject().put("substanceName", "MDMA").put("dose", 80).put("doseUnit", "mg").put("route", "Orale").put("ingestionTime", com.takohelp.takologs.core.ISO.string(t - 3_600_000)))
            notes += JSONObject().put("pseudo", "Léa").put("text", "On est près de la scène, on fait une pause eau").put("time", com.takohelp.takologs.core.ISO.string(t - 600_000))
        }
        conversation()
        val exp = app.journal.experiences.first().id
        launch { sc ->
            open(sc, "shared?code=ABCD-1234"); settle(1000); shot("80-session-partagee")
            compose.onNodeWithContentDescription("Me prévenir de chaque prise").performClick()
            until { "ABCD-1234" in app.shared.watching.value }
            compose.onNodeWithContentDescription("Inviter").performClick(); settle(); shot("81-invitation")
            open(sc, "session/$exp"); settle()
            compose.onNodeWithContentDescription("Envoyer sur TakoApp").performClick(); settle(800); shot("82-envoyer-session")
            tap("@sam", scroll = true); tap("Envoyer (1)", scroll = true)
            until { server.messages.last().let { it.kind == "session" && it.recipient == "sam" } }
            open(sc, "messages?user=lea"); settle(1000); shot("83-discussion-en-session")
        }
        runBlocking { app.shared.share(app.journal.experience(exp)!!, "ABCD-1234", includeDoses = false, auto = true) }
        val rows = server.shared["ABCD-1234"]!!.doses["moi"]!!
        assertEquals(2, rows.length()); assertFalse(rows.toString().contains("dose"))
    }

    private fun shortcuts() = androidx.core.content.pm.ShortcutManagerCompat.getDynamicShortcuts(app).sortedBy { it.rank }

    @Test fun contactsAreOneTapAway() {
        conversation()
        runBlocking { app.chat.refresh() }
        // Accueil
        launch { sc ->
            settle(1200); shot("93-accueil-contacts")
            reach("@sam"); compose.onAllNodesWithText("@sam").onFirst().performTouchInput { longClick() }; settle()
            compose.onAllNodesWithText("Ajouter aux raccourcis").onFirst().performClick(); settle()
            assertEquals(listOf("sam"), app.social.pinned.value)
            compose.onAllNodesWithText("@lea_h2o").onFirst().performClick(); settle(800)
            compose.onNode(hasContentDescription("Écrire un message")).assertExists()
        }
        // Appui long sur l'icône : deux contacts, l'épinglé d'abord, liés à l'icône active.
        runBlocking { com.takohelp.takologs.notify.ContactShortcuts.refresh(app) }
        assertEquals(listOf("@sam", "@lea_h2o"), shortcuts().map { it.shortLabel.toString() })
        assertEquals("takologs://messages?user=sam", shortcuts()[0].intent.dataString)
        assertEquals("com.takohelp.takologs.MainActivity", shortcuts()[0].activity!!.className)
        com.takohelp.takologs.ui.screens.AppIcons.apply(app, "retro")
        runBlocking { com.takohelp.takologs.notify.ContactShortcuts.refresh(app) }
        assertEquals("com.takohelp.takologs.IconRetro", shortcuts()[0].activity!!.className)
        com.takohelp.takologs.ui.screens.AppIcons.apply(app, "")
        // Widget
        fun widget(people: List<com.takohelp.takologs.core.SocialPerson>, name: String): android.view.View {
            val host = android.widget.FrameLayout(app)
            val v = com.takohelp.takologs.notify.ContactsWidget.views(app, people).apply(app, host)
            val w = android.view.View.MeasureSpec.makeMeasureSpec(720, android.view.View.MeasureSpec.EXACTLY); val h = android.view.View.MeasureSpec.makeMeasureSpec(190, android.view.View.MeasureSpec.EXACTLY)
            host.addView(v, android.widget.FrameLayout.LayoutParams(-1, -1)); host.measure(w, h); host.layout(0, 0, 720, 190)
            val b = Bitmap.createBitmap(720, 190, Bitmap.Config.ARGB_8888); host.draw(Canvas(b))
            java.io.File("build/outputs/roborazzi/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return v
        }
        val top = com.takohelp.takologs.notify.ContactShortcuts.top(app, 4)
        val v = widget(top, "94-widget")
        assertEquals("@sam", v.findViewById<android.widget.TextView>(com.takohelp.takologs.R.id.name1).text.toString())
        assertEquals(android.view.View.GONE, v.findViewById<android.view.View>(com.takohelp.takologs.R.id.slot3).visibility)
        widget(emptyList(), "95-widget-vide")
        // Déconnecté : plus aucun contact hors de l'app.
        app.prefs.token = null
        runBlocking { com.takohelp.takologs.notify.ContactShortcuts.refresh(app) }
        assertTrue(shortcuts().isEmpty())
    }

    @Test fun callScreens() {
        conversation()
        val engine = com.takohelp.takologs.core.FakeEngine()
        app.calls.engine = engine
        fun signal(t: String, id: String, name: String, video: Boolean) = lea.send("moi", JSONObject().put("t", t).put("id", id).put("sdp", "x").put("video", video).toString(), "call", name)
        launch { sc ->
            signal("offer", "A1", "ring:audio", false)
            until { app.calls.state.value.phase == com.takohelp.takologs.core.CallCenter.Phase.Incoming }
            settle(); shot("90-appel-entrant")
            sc.onActivity { app.calls.accept(); engine.onEvent!!(com.takohelp.takologs.core.CallEngine.Event.State("connected")); engine.onEvent!!(com.takohelp.takologs.core.CallEngine.Event.Fingerprints("AB:CD:01", "12:34:56")) }
            settle(); shot("91-appel-en-cours")
            sc.onActivity { it.onBackPressedDispatcher.onBackPressed() }; settle()
            assertTrue(app.calls.state.value.call != null)
            compose.onNodeWithContentDescription("Raccrocher").performClick()
            until { app.calls.state.value.call == null }
            // Sans l'accord d'Android pour le micro, l'appel ne part pas et l'app l'explique.
            open(sc, "messages?user=lea"); settle(800); shot("92-discussion-appels")
        }
        app.calls.engine = WebCallEngine(app)
    }

    @Test fun salonScreens() {
        val now = System.currentTimeMillis() / 1000
        fun post(user: String, kind: String, text: String, payload: String = "", photo: ByteArray? = null, min: Int, likes: Int = 0) {
            server.posts += FakeSocial.Post(server.posts.size + 1L, user, kind, text, payload, photo?.let { ChatCrypto.b64(it) } ?: "", now - min * 60, likes = (1..likes).map { "x$it" }.toMutableSet())
        }
        post("sam", "text", "Pensez à faire analyser avant ce week-end, les labos sont ouverts jusqu’à 19 h.", min = 1500, likes = 12)
        post("noe", "highlight", "", "Coucher de soleil, tout le monde a bu de l’eau", min = 300, likes = 4)
        post("lea", "photo", "Une semaine sans rien, et cette vue ce matin", photo = picture(600, 400, 0xFFFFC371.toInt(), 0xFF5F2C82.toInt()), min = 40, likes = 7)
        post("ines", "trophy", "", "off-7", min = 5)
        launch { sc ->
            open(sc, "salon"); settle(); shot("85-salon-regles")
            assertTrue(app.salon.posts.value.isEmpty())
            tap("J’ai compris", scroll = true)
            until { app.salon.posts.value.size == 4 }
            settle(1200); shot("86-salon")
            compose.onAllNodes(hasContentDescription("J’aime")).onFirst().performClick()
            until { "moi" in server.posts.last().likes }
            compose.onAllNodesWithText("Partage un moment", substring = true).onFirst().performClick(); settle()
            until { app.social.username.value == "alex.75" }
            tap("Session"); settle(); tap("Soirée chez Sam", scroll = true); settle(); shot("87-salon-publier")
            compose.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onFirst().performScrollToNode(hasText("Publier") and androidx.compose.ui.test.hasClickAction())
            compose.onNode(hasText("Publier") and androidx.compose.ui.test.hasClickAction()).performClick()
            until { server.posts.last().let { it.user == "moi" && it.kind == "session" } }
            until { app.salon.posts.value.firstOrNull()?.mine == true }
            settle(800); shot("88-salon-session")
        }
        val sent = server.posts.last().payload
        for (word in listOf("dose", "feeling", "Chez", "code")) assertFalse(word, JSONObject(sent).apply { remove("title") }.let { o -> word in o.keys().asSequence().toList() || o.toString().contains("\"dose\"") })
    }

    @Test fun wallpaperScreen() = launch { sc ->
        sc.onActivity { }
        open(sc, "messages"); settle()
        compose.onNodeWithContentDescription("Fond des discussions").performClick(); settle(); shot("84-fonds")
        tap("Océan", scroll = true)
        assertEquals("ocean", app.wallpapers.choice(null)); assertEquals("ocean", app.wallpapers.choice("lea"))
        app.wallpapers.set("tako", "lea")
        assertEquals("ocean", app.wallpapers.choice(null)); assertEquals("tako", app.wallpapers.choice("lea"))
        app.wallpapers.reset("lea"); assertEquals("ocean", app.wallpapers.choice("lea"))
    }
}
