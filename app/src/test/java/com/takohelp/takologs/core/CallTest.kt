package com.takohelp.takologs.core

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.CallCenter.Phase
import com.takohelp.takologs.core.CallEngine.Event
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Moteur d'appel de test : note les commandes, les évènements sont envoyés à la main. */
class FakeEngine : CallEngine {
    override var onEvent: ((Event) -> Unit)? = null
    val log = mutableListOf<String>()
    override fun startCaller(video: Boolean) { log += "caller $video" }
    override fun startCallee(video: Boolean, offer: String) { log += "callee $video $offer" }
    override fun remoteAnswer(sdp: String) { log += "answer $sdp" }
    override fun setMuted(on: Boolean) { log += "mute $on" }
    override fun setCamera(on: Boolean) { log += "camera $on" }
    override fun flip() { log += "flip" }
    override fun hangup() { log += "hangup" }
}
class FakeDevice : CallDevice {
    var ringing = false; var speaker = false; var busy = false
    override fun ring(on: Boolean) { ringing = on }
    override fun begin() { busy = true }
    override fun speaker(on: Boolean) { speaker = on }
    override fun end() { busy = false }
}

/** Appels : signalisation compatible iPhone, sonnerie, délais, occupé. Le WebRTC lui-même est testé à part, dans Chromium. */
@RunWith(AndroidJUnit4::class)
@Config(application = TakoApp::class)
class CallTest {
    private lateinit var app: TakoApp
    private lateinit var server: FakeSocial
    private lateinit var bob: FakePhone
    private lateinit var chat: ChatStore
    private lateinit var calls: CallCenter
    private val engine = FakeEngine()
    private val device = FakeDevice()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val s get() = calls.state.value

    @Before fun setUp() {
        L10n.isFrench = true
        app = ApplicationProvider.getApplicationContext()
        server = FakeSocial()
        listOf("moi", "bob", "zoe").forEach { server.members[it] = FakeSocial.Member(it, it, it) }
        FakeSocial.signIn(app, server, "moi")
        server.befriend("bob", "moi"); server.befriend("zoe", "moi")
        bob = FakePhone(server, "bob").apply { publish() }
        val api = SocialApi(app.prefs, AccountStore(app.prefs))
        chat = ChatStore(app, app.prefs, api, app.trophies)
        runBlocking { chat.enable() }
        calls = CallCenter(chat, api, scope, engine, device)
        chat.onCallSignals = { calls.receive(it) }
    }
    @After fun tearDown() { scope.cancel(); server.stop() }

    private fun until(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 8_000
        while (!ok()) { check(System.currentTimeMillis() < end) { "$what : $s ${engine.log}" }; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); Thread.sleep(10) }
    }
    /** Avance l'horloge du fil principal, par petits pas pour laisser passer le réseau. */
    private fun wait(seconds: Int) = repeat(seconds * 2) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500)); Thread.sleep(8) }
    private fun sent() = server.messages.filter { it.sender == "moi" && it.kind == "call" }.map { JSONObject(bob.read(it)) }
    private fun signal(from: FakePhone, t: String, id: String, name: String = "", at: Long = System.currentTimeMillis() / 1000, more: JSONObject.() -> Unit = {}) = from.send("moi", JSONObject().put("t", t).put("id", id).apply(more).toString(), "call", name, at)
    private fun offer(from: FakePhone, id: String, video: Boolean = false, at: Long = System.currentTimeMillis() / 1000) = signal(from, "offer", id, if (video) "ring:video" else "ring:audio", at) { put("sdp", "sdp-$id"); put("video", video) }

    @Test fun outgoingCall() {
        calls.start("bob", video = false)
        assertEquals(Phase.Outgoing, s.phase); assertEquals(listOf("caller false"), engine.log); assertTrue(device.busy); assertFalse(device.speaker)
        engine.onEvent!!(Event.Offer("mon-offre"))
        until("sonne") { s.phase == Phase.Ringing }
        val o = sent().single(); val id = o.getString("id")
        assertEquals("offer", o.getString("t")); assertEquals("mon-offre", o.getString("sdp")); assertFalse(o.getBoolean("video"))
        assertEquals("ring:audio", server.messages.last().name)
        signal(bob, "answer", id) { put("sdp", "sa-réponse") }
        until("connexion") { s.phase == Phase.Connecting }
        assertEquals("answer sa-réponse", engine.log.last())
        engine.onEvent!!(Event.State("connected")); engine.onEvent!!(Event.Fingerprints("AB:CD:01", "12:34:56"))
        assertEquals(Phase.Active, s.phase); assertEquals("🦜 🕯️ 🐸 💎", s.safetyCode)
        wait(70); assertEquals(Phase.Active, s.phase) // les délais d'attente sont levés
        calls.toggleMute(); calls.toggleSpeaker(); assertTrue(s.muted && device.speaker)
        calls.hangUp()
        assertEquals(Phase.Ended("Appel terminé"), s.phase); assertFalse(device.busy); assertEquals("hangup", engine.log.last())
        until("fin envoyée") { sent().lastOrNull()?.optString("reason") == "hangup" }
        wait(2); assertNull(s.call)
    }

    @Test fun incomingCallRingsThenConnects() {
        offer(bob, "A1", video = true)
        calls.startRinging()
        until("sonnerie") { s.phase == Phase.Incoming }
        assertTrue(device.ringing); assertEquals("bob", s.call!!.peer); assertTrue(s.call!!.video); assertTrue(engine.log.isEmpty())
        calls.accept()
        assertFalse(device.ringing); assertTrue(device.speaker); assertEquals("callee true sdp-A1", engine.log.last())
        engine.onEvent!!(Event.Answer("ma-réponse"))
        until("réponse") { sent().any { it.optString("sdp") == "ma-réponse" && it.getString("id") == "A1" } }
        engine.onEvent!!(Event.State("connected")); assertEquals(Phase.Active, s.phase)
        signal(bob, "end", "A1") { put("reason", "hangup") }
        until("raccroché") { wait(1); s.phase is Phase.Ended || s.call == null }
        wait(3); assertNull(s.call)
        // Le même appel, toujours sur le serveur, ne sonne pas une deuxième fois.
        wait(10); assertNull(s.call); assertFalse(device.ringing)
    }

    @Test fun declinedAndCancelledCalls() {
        offer(bob, "A1"); calls.startRinging(); until("sonnerie") { s.phase == Phase.Incoming }
        calls.decline(); assertFalse(device.ringing)
        until("refus envoyé") { sent().any { it.optString("reason") == "declined" } }
        wait(3); assertNull(s.call)
        // Raccroché avant d'être relevé : ne sonne pas.
        offer(bob, "A2"); signal(bob, "end", "A2") { put("reason", "hangup") }
        wait(12); assertNull(s.call)
        // Trop vieux : ne sonne pas.
        offer(bob, "A3", at = System.currentTimeMillis() / 1000 - 120)
        wait(12); assertNull(s.call)
        assertTrue(engine.log.none { it.startsWith("callee") })
    }

    @Test fun missedCallStopsRinging() {
        offer(bob, "A1"); calls.startRinging(); until("sonnerie") { s.phase == Phase.Incoming }
        wait(49); assertFalse(device.ringing); wait(3); assertNull(s.call); assertTrue(sent().isEmpty())
    }

    @Test fun nobodyAnswers() {
        calls.start("bob", video = true); engine.onEvent!!(Event.Offer("x")); until("sonne") { s.phase == Phase.Ringing }
        wait(56)
        until("manqué envoyé") { sent().lastOrNull()?.optString("reason") == "missed" }
        wait(3); assertNull(s.call)
    }

    @Test fun secondCallerIsToldBusyAndOthersCannotHangUp() {
        val zoe = FakePhone(server, "zoe").apply { publish() }
        offer(bob, "A1"); calls.startRinging(); until("sonnerie") { s.phase == Phase.Incoming }
        offer(zoe, "Z1") // la demande de Zoé arrive avec le relevé général
        val t = Thread { runBlocking { chat.refresh(force = true) } }.apply { start() }
        until("occupé") { !t.isAlive && server.messages.any { it.sender == "moi" && it.recipient == "zoe" } }
        assertEquals("busy", JSONObject(zoe.read(server.messages.last { it.sender == "moi" })).getString("reason"))
        assertEquals("A1", s.call!!.id)
        signal(zoe, "end", "A1")
        val t2 = Thread { runBlocking { chat.refresh(force = true) } }.apply { start() }
        until("relevé") { !t2.isAlive }
        assertEquals(Phase.Incoming, s.phase)
    }

    @Test fun failuresAreExplained() {
        calls.start("bob", false); engine.onEvent!!(Event.Error("NotAllowedError Permission denied"))
        assertTrue((s.phase as Phase.Ended).reason.contains("micro")); wait(3)
        calls.start("bob", false); engine.onEvent!!(Event.State("failed"))
        assertTrue((s.phase as Phase.Ended).reason.contains("réseau")); wait(3)
        // Contact qui n'a jamais ouvert TakoApp : pas de clé, l'offre ne part pas.
        server.members["zoe"]!!.pubkey = ""
        calls.start("zoe", false); engine.onEvent!!(Event.Offer("x"))
        until("injoignable") { s.phase is Phase.Ended }
        assertTrue(server.messages.none { it.recipient == "zoe" })
    }

    @Test fun safetyCodeIsSymmetric() {
        assertEquals(CallCenter.code("AB:CD:01", "12:34:56"), CallCenter.code("12:34:56", "AB:CD:01"))
        assertNotEquals(CallCenter.code("AB:CD:02", "12:34:56"), CallCenter.code("12:34:56", "AB:CD:01"))
        assertNull(CallCenter.code("", "12"))
    }
}
