package com.takohelp.takologs.core

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.takohelp.takologs.TakoApp
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** TakoApp : chiffrement identique à l'iPhone et messagerie de bout en bout contre un serveur local. */
@RunWith(AndroidJUnit4::class)
@Config(application = TakoApp::class)
class ChatTest {
    private lateinit var app: TakoApp
    private lateinit var server: FakeSocial
    private lateinit var bob: FakePhone
    private lateinit var social: SocialStore
    private lateinit var chat: ChatStore

    @Before fun setUp() {
        L10n.isFrench = true
        app = ApplicationProvider.getApplicationContext()
        server = FakeSocial()
        listOf("moi" to "Alex", "bob" to "Bob", "zoe" to "Zoé").forEach { (id, n) -> server.members[id] = FakeSocial.Member(id, if (id == "moi") "" else id, n) }
        FakeSocial.signIn(app, server, "moi")
        bob = FakePhone(server, "bob").apply { publish() }
        val api = SocialApi(app.prefs, AccountStore(app.prefs))
        social = SocialStore(app, api, app.trophies)
        chat = ChatStore(app, app.prefs, api, app.trophies)
    }
    @After fun tearDown() = server.stop()

    private fun go(f: suspend () -> Unit) = runBlocking { f() }
    private fun thread(peer: String = "bob") = chat.threads.value[peer] ?: emptyList()
    private fun connected() { server.befriend("bob", "moi"); go { chat.enable() } }

    // Valeurs calculées à part (bibliothèque « cryptography » de Python, OpenSSL) avec le protocole de l'app iPhone.
    @Test fun encryptionMatchesTheIosProtocol() {
        val a = ByteArray(32) { (it + 1).toByte() }; val b = ByteArray(32) { (it + 101).toByte() }
        val pubA = "B6N8vBQgk8i3VdwbEOhstCY3StFqqFPtC9/AsrhtHHw="; val pubB = "VxR2nRFr92Q2rnS8eT0sMK0ZA8WaxSc4BcfiaYtBDDY="
        assertEquals(pubA, ChatCrypto.publicKey(a)); assertEquals(pubB, ChatCrypto.publicKey(b))
        val key = ChatCrypto.conversationKey(a, pubB)
        assertEquals("+PVoh/bfbZ2kfAOnPMTOZ0rPTkN4pBLPj8Iqy5+k2Qc=", ChatCrypto.b64(key))
        assertArrayEquals(key, ChatCrypto.conversationKey(b, pubA))
        val sealed = "AAECAwQFBgcICQoLN328CJ4MtMWWIz46+IWU8X2ISgKdKtoqWHUgJEGN6ZWU7ope"
        assertEquals("Salut 🐙, ça va ?", ChatCrypto.open(sealed, key).toString(Charsets.UTF_8))
        assertEquals("AAA8 FFF7 03B5 0B22", ChatCrypto.fingerprint(pubA))
        val again = ChatCrypto.seal("Salut".toByteArray(), key)
        assertEquals(12 + 5 + 16, ChatCrypto.unb64(again).size)
        assertTrue(runCatching { ChatCrypto.open(again, ChatCrypto.conversationKey(a, pubA)) }.isFailure)
    }

    @Test fun sessionCardUsesSwiftDates() {
        val ios = """{"v":1,"title":"Soirée","start":820454400,"items":[{"name":"MDMA","dose":100,"unit":"mg","route":"Orale","time":820454400.5}],"location":"","feeling":4}"""
        val c = SessionCard.decode(ios)!!
        assertEquals(1_798_761_600_000L, c.start)
        assertEquals(1_798_761_600_500L, c.items[0].time)
        assertEquals("100 mg", c.items[0].doseText)
        val back = JSONObject(c.toJson())
        assertEquals(820454400.0, back.getDouble("start"), 0.0)
        assertFalse(back.has("end")); assertFalse(back.has("code"))
        assertEquals(c, SessionCard.decode(c.toJson()))
        val e = Experience(title = "Test", ingestions = listOf(Ingestion(substanceName = "LSD", dose = 100.0, doseUnit = "µg")))
        assertNull(SessionCard.from(e, includeDoses = false).items[0].dose)
        assertFalse(SessionCard.from(e, includeDoses = false).toJson().contains("dose"))
    }

    @Test fun nothingIsPublishedBeforeActivation() {
        server.befriend("bob", "moi")
        go { chat.refresh(); assertFalse(chat.sendText("coucou", "bob")) }
        assertEquals("", server.members["moi"]!!.pubkey)
        assertFalse(server.log.any { it.contains("/social/") })
        go { chat.enable() }
        assertEquals(chat.myPublicKey, server.members["moi"]!!.pubkey)
    }

    @Test fun messagesGoBothWaysAndStayEncrypted() {
        connected()
        go { assertTrue(chat.sendText("  Bien rentré ? 🐙 ", "bob")) }
        val sent = server.messages.single()
        assertFalse(sent.body.contains("rentr"))
        assertEquals("Bien rentré ? 🐙", bob.read(sent))
        bob.send("moi", "Oui, merci !")
        go { chat.refresh() }
        assertEquals(listOf("Bien rentré ? 🐙", "Oui, merci !"), thread().map { it.text })
        assertEquals(1, chat.unread.value["bob"])
        go { chat.didOpen("bob"); chat.refresh("bob") }
        assertNotNull(server.messages.last().readAt)
        assertTrue(chat.unread.value.isEmpty())
        // L'historique déchiffré se relit après un redémarrage, même si le serveur a tout purgé.
        server.messages.clear()
        assertEquals(2, ChatStore(app, app.prefs, SocialApi(app.prefs, AccountStore(app.prefs)), app.trophies).threads.value["bob"]!!.size)
    }

    /** L'ancien domaine ne servait pas la messagerie : une adresse retenue à l'époque devient l'adresse actuelle. */
    @Test fun oldServerAddressIsReplaced() {
        for (old in listOf("https://takohelp.com", "https://www.takohelp.com/", "http://takohelp.com", "https://TakoHelp.com/")) assertEquals(old, AccountStore.DEFAULT_URL, AccountStore.modern(old))
        for (mine in listOf("https://www.takologs.com", "https://exemple.org/tako", "https://takohelp.com.exemple.org", "http://192.168.1.20:8080")) assertEquals(mine, AccountStore.modern("$mine/"))
        app.prefs.update { it.copy(serverUrl = "") }; app.prefs.detectedServer = "https://takohelp.com"
        assertEquals("https://www.takologs.com", AccountStore(app.prefs).baseUrl())
        app.prefs.update { it.copy(serverUrl = "https://www.takohelp.com") }
        assertEquals("https://www.takologs.com", AccountStore(app.prefs).baseUrl())
        assertTrue(AccountStore.candidates.none { "takohelp" in it })
    }

    /** Quoi que réponde le serveur, l'app reste ouverte, dit que le message n'est pas parti et peut réessayer. */
    @Test fun aRefusedMessageIsExplainedAndCanBeRetried() {
        connected()
        for (status in listOf(405, 413, 500, 503)) {
            server.sendStatus = status; chat.error.value = null
            assertFalse(runBlocking { chat.sendText("Bien rentré", "bob") })
            assertNotNull("$status", chat.error.value); assertFalse(chat.sending.value)
        }
        server.sendStatus = 200; chat.error.value = null
        assertTrue(runBlocking { chat.sendText("Bien rentré", "bob") })
        assertNull(chat.error.value); assertEquals("Bien rentré", thread().single().text)
        server.stop()
        assertFalse(runBlocking { chat.sendText("Et toi ?", "bob") })
        assertNotNull(chat.error.value)
    }

    @Test fun attachmentsAndNamesAreEncrypted() {
        connected()
        val long = "un très long nom de fichier avec des accents éèà et une fin bien trop longue.pdf"
        go { chat.sendFile(ByteArray(5000) { it.toByte() }, long, "bob") }
        val m = server.messages.last()
        assertTrue(m.name.startsWith("enc:") && m.name.length <= 120)
        assertTrue(long.startsWith(bob.name(m)))
        bob.send("moi", byteArrayOf(1, 2, 3), "voice", "vocal-37.m4a")
        bob.send("moi", byteArrayOf(4, 5), "file", "../../evil.s/h")
        go { chat.refresh() }
        val (voice, file) = thread().takeLast(2)
        assertEquals(37, voice.voiceSeconds)
        assertEquals("🎤 Message vocal (0:37)", voice.preview)
        assertArrayEquals(byteArrayOf(1, 2, 3), chat.file(voice)!!.readBytes())
        assertEquals("${file.id}.sh", file.file)
        go { assertFalse(chat.sendFile(ByteArray(600_001), "x", "bob")) }
        assertEquals("Fichier trop lourd : 600 Ko maximum.", chat.error.value)
    }

    @Test fun reactionsReplaceAndToggle() {
        connected()
        go { chat.sendText("Regarde", "bob") }
        val id = thread().single().id
        bob.send("moi", """{"t":$id,"e":"😂"}""", "reaction"); bob.send("moi", """{"t":$id,"e":"❤️"}""", "reaction")
        go { chat.refresh("bob") }
        assertEquals(mapOf("bob" to "❤️"), thread().single().reactions)
        go { chat.react("❤️", thread().single(), "bob") }
        assertEquals(listOf("❤️" to 2), thread().single().reactionSummary)
        assertEquals("""{"t":$id,"e":"❤️"}""", bob.read(server.messages.last()))
        go { chat.react("❤️", thread().single(), "bob") }
        assertEquals(mapOf("bob" to "❤️"), thread().single().reactions)
        assertEquals(1, thread().size)
    }

    @Test fun deletedMessagesStayDeleted() {
        connected()
        go { chat.sendText("à moi", "bob") }
        bob.send("moi", "de Bob"); bob.send("moi", "retiré par Bob")
        go { chat.refresh("bob") }
        go { chat.delete(thread()[0], "bob"); chat.delete(thread().first { it.text == "de Bob" }, "bob") }
        assertEquals(listOf("de Bob", "retiré par Bob"), server.messages.map { bob.read(it) }) // le sien part du serveur, celui de Bob reste chez Bob
        go { chat.refresh("bob"); chat.refresh() }
        assertEquals(listOf("retiré par Bob"), thread().map { it.text })
        bob.send("moi", "encore là")
        server.messages.removeAll { bob.read(it) == "retiré par Bob" }
        go { chat.refresh("bob") }
        assertEquals(listOf("encore là"), thread().map { it.text })
        go { chat.clear("bob"); chat.refresh("bob") }
        assertTrue(thread().isEmpty())
    }

    @Test fun aNewPeerKeyIsPickedUp() {
        connected()
        bob.send("moi", "avant")
        go { chat.refresh() }
        bob.key = ChatCrypto.newPrivateKey(); bob.publish()
        bob.send("moi", "nouveau téléphone")
        go { chat.refresh(); chat.sendText("reçu", "bob") }
        assertEquals(listOf("avant", "nouveau téléphone", "reçu"), thread().map { it.text })
        assertEquals("reçu", bob.read(server.messages.last()))
        assertEquals(ChatCrypto.fingerprint(server.members["bob"]!!.pubkey), chat.fingerprint("bob"))
    }

    @Test fun unreadableMessagesAreShownAndRecovered() {
        connected()
        val key = ChatCrypto.newPrivateKey()
        val k = ChatCrypto.conversationKey(bob.key, ChatCrypto.publicKey(key))
        server.put("bob", "moi", "text", "", ChatCrypto.seal("pour l’iPhone".toByteArray(), k))
        go { chat.refresh() }
        assertTrue(thread().single().failed)
        app.prefs.chatKey = ChatCrypto.b64(key)
        val again = ChatStore(app, app.prefs, SocialApi(app.prefs, AccountStore(app.prefs)), app.trophies)
        go { again.refresh() }
        assertEquals("pour l’iPhone", again.threads.value["bob"]!!.single().text)
        assertFalse(again.threads.value["bob"]!!.single().failed)
    }

    @Test fun backlogIsNotNotifiedButNewMessagesAre() {
        connected()
        val seen = mutableListOf<Pair<String, Int>>()
        bob.send("moi", "vieux")
        val fresh = ChatStore(app, app.prefs, SocialApi(app.prefs, AccountStore(app.prefs)), app.trophies)
        fresh.onNewMessages = { p, l, _ -> seen += p to l.size }
        app.getSharedPreferences("takologs-chat", 0).edit().remove("moi/ready").remove("moi/last").commit()
        go { fresh.refresh() }
        assertTrue(seen.isEmpty())
        bob.send("moi", "a"); bob.send("moi", "b")
        go { fresh.refresh(); fresh.refresh() }
        assertEquals(listOf("bob" to 2), seen)
        fresh.openPeer = "bob"; bob.send("moi", "c")
        go { fresh.refresh() }
        assertEquals(1, seen.size)
    }

    @Test fun oneAccountNeverSeesAnother() {
        connected()
        go { chat.sendText("secret", "bob") }
        app.prefs.token = "zoe"; app.prefs.accountJson = """{"id":"zoe","email":"z@example.test","name":"Zoé"}"""
        val api = SocialApi(app.prefs, AccountStore(app.prefs))
        val other = ChatStore(app, app.prefs, api, app.trophies)
        assertTrue(other.threads.value.isEmpty()); assertFalse(other.enabled.value)
        val people = SocialStore(app, api, app.trophies)
        go { social.refresh() }
        people.accountChanged()
        assertTrue(people.contacts.value.friends.isEmpty())
    }

    @Test fun contactsFollowTheServer() {
        val asked = mutableListOf<String>()
        social.onRequest = { asked += it.id }
        go {
            social.setUsername("Alex.75")
            assertEquals("pseudo_pris", runCatching { social.setUsername("bob") }.exceptionOrNull().let { (it as NetError).code })
            assertEquals(listOf("zoe"), social.search("zo").map { it.id })
            assertEquals("pending", social.request(username = "zoe"))
        }
        assertEquals("alex.75", social.username.value)
        assertEquals("pending", social.relation("zoe"))
        server.links["bob" to "moi"] = false
        go { social.refresh(); social.refresh() }
        assertEquals(listOf("bob"), asked)
        go { social.respond(social.contacts.value.incoming.single(), true) }
        assertEquals("friend", social.relation("bob"))
        assertTrue(app.trophies.isUnlocked("friend"))
        go { social.remove(social.person("bob")!!) }
        assertNull(social.relation("bob"))
    }

    @Test fun profilePhotoIsSharedOnlyIfWanted() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(50)
        go { social.setAvatar(jpeg) }
        assertArrayEquals(jpeg, server.members["moi"]!!.photo)
        assertTrue(app.trophies.isUnlocked("portrait")) // thème Léopard
        go { social.setSharePhoto(false) }
        assertNull(server.members["moi"]!!.photo)
        assertNotNull(social.avatar())
        go { social.refresh() }
        assertNull(server.members["moi"]!!.photo)
    }

    @Test fun rankingPutsPinnedThenRecentFirst() {
        val now = 1_000L * 86_400_000
        fun m(p: String, days: Int, kind: String = "text") = ChatMessage(1, p, "moi", kind, date = now - days * 86_400_000L)
        val people = listOf("a", "b", "c", "d").map { SocialPerson(it, it) }
        val r = rankContacts(people, mapOf("b" to List(5) { m("b", 1) }, "c" to listOf(m("c", 20, "session"))), listOf("d"), now)
        assertEquals(listOf("d", "b", "c", "a"), r.map { it.id })
    }
}
