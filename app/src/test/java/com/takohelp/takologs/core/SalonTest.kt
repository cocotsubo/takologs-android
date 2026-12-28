package com.takohelp.takologs.core

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.takohelp.takologs.TakoApp
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Le Salon contre un serveur local : fil, publication, signalement, blocage, modération. */
@RunWith(AndroidJUnit4::class)
@Config(application = TakoApp::class)
class SalonTest {
    private lateinit var app: TakoApp
    private lateinit var server: FakeSocial
    private lateinit var salon: SalonStore

    @Before fun setUp() {
        L10n.isFrench = true
        app = ApplicationProvider.getApplicationContext()
        server = FakeSocial()
        listOf("moi", "bob", "zoe").forEach { server.members[it] = FakeSocial.Member(it, it, it) }
        FakeSocial.signIn(app, server, "moi")
        salon = store()
    }
    @After fun tearDown() = server.stop()

    private fun store() = SalonStore(app, SocialApi(app.prefs, AccountStore(app.prefs)))
    private fun go(f: suspend () -> Unit) = runBlocking { f() }
    private fun add(user: String, n: Int = 1) = repeat(n) { server.posts += FakeSocial.Post(server.posts.size + 1L, user, "text", "p${server.posts.size + 1}", "", "", 1_798_000_000) }
    private val ids get() = salon.posts.value.map { it.id }

    @Test fun feedLoadsByPages() = go {
        add("bob", 60)
        salon.load(); assertEquals(25, ids.size); assertEquals(60L, ids.first()); assertFalse(salon.end.value)
        salon.load(more = true); assertEquals(50, ids.size)
        salon.load(more = true); assertEquals((60L downTo 1L).toList(), ids); assertTrue(salon.end.value)
        salon.load("mine"); assertTrue(ids.isEmpty())
    }

    @Test fun likeIsUndoneWhenTheServerRefuses() = go {
        add("bob"); salon.load()
        salon.toggleLike(salon.posts.value[0]); assertEquals(setOf("moi"), server.posts[0].likes); assertEquals(1, salon.posts.value[0].likes)
        server.posts.clear()
        assertTrue(runCatching { salon.toggleLike(salon.posts.value[0]) }.isFailure)
        assertTrue(salon.posts.value[0].liked); assertEquals(1, salon.posts.value[0].likes)
    }

    @Test fun reportBlockAndDelete() = go {
        add("bob", 2); add("zoe"); salon.load()
        salon.report(salon.posts.value.first { it.id == 1L }, "spam")
        assertEquals(1, server.posts[0].reports); assertEquals(listOf(3L, 2L), ids)
        salon.block("bob"); assertEquals(setOf("bob"), store().blocked.value)
        salon.unblockAll(); assertTrue(store().blocked.value.isEmpty())
        salon.post("text", "  bonjour  "); salon.load()
        assertEquals("bonjour", salon.posts.value[0].text); assertTrue(salon.posts.value[0].mine)
        salon.delete(salon.posts.value[0]); assertFalse(server.posts.any { it.user == "moi" })
    }

    @Test fun onlyTheTeamModerates() = go {
        add("bob"); salon.load(); assertFalse(salon.admin.value)
        assertTrue(runCatching { salon.moderate(salon.posts.value[0], true) }.isFailure)
        assertFalse(salon.posts.value[0].hidden)
        server.admin = "moi"; salon.load(); assertTrue(salon.admin.value)
        salon.moderate(salon.posts.value[0], true); assertTrue(server.posts[0].hidden)
        salon.load("hidden"); assertEquals(listOf(1L), ids)
    }

    @Test fun postingNeedsAUsername() = go {
        server.members["moi"]!!.username = ""
        assertEquals("pseudo_requis", runCatching { runBlocking { salon.post("text", "coucou") } }.exceptionOrNull().let { (it as NetError).code })
        assertTrue(server.posts.isEmpty())
    }

    @Test fun publicSessionHidesPrivateDetails() {
        val e = Experience(title = "Soirée", location = "Chez Sam", feeling = 4, notes = "secret", ingestions = List(200) { Ingestion(substanceName = "Substance $it", dose = 10.0, doseUnit = "mg", route = "Orale", ingestionTime = 1_798_000_000_000 + it * 60_000, notes = "secret") })
        val s = SalonStore.publicCard(e, includeDoses = false)
        for (word in listOf("Chez Sam", "secret", "feeling", "dose", "code")) assertFalse(word, s.contains("\"$word\"") || s.contains("Chez Sam") || s.contains("secret"))
        // Toujours lisible par le serveur (6 000 caractères) et par l'iPhone.
        assertTrue(s.length <= 6000)
        val c = SessionCard.decode(s)!!
        assertTrue(c.items.size in 10..199); assertNull(c.items[0].dose)
        assertEquals("10 mg", SessionCard.decode(SalonStore.publicCard(e, includeDoses = true))!!.items[0].doseText)
    }
}
