package com.takohelp.takologs.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

// Appels vocaux et vidéo, compatibles avec l'app iPhone.
// L'appel passe directement d'un téléphone à l'autre en WebRTC, chiffré par DTLS-SRTP. L'offre et la réponse, qui portent
// l'empreinte des clés, voyagent dans la discussion chiffrée de bout en bout : le serveur sait seulement qu'un appel sonne.
// Pas de relais (TURN) : certains réseaux bloquent l'appel direct, et chacun peut voir l'adresse IP de l'autre.

/** Moteur WebRTC. Les évènements arrivent sur le fil principal. */
interface CallEngine {
    sealed interface Event {
        data class Offer(val sdp: String) : Event
        data class Answer(val sdp: String) : Event
        data class State(val state: String) : Event
        data class Fingerprints(val local: String, val remote: String) : Event
        data class Error(val message: String) : Event
    }
    var onEvent: ((Event) -> Unit)?
    fun startCaller(video: Boolean)
    fun startCallee(video: Boolean, offer: String)
    fun remoteAnswer(sdp: String)
    fun setMuted(on: Boolean)
    fun setCamera(on: Boolean)
    fun flip()
    fun hangup()
}

/** Sonnerie et sortie du son. */
interface CallDevice {
    fun ring(on: Boolean)
    fun begin()
    fun speaker(on: Boolean)
    fun end()
}

/** À utiliser depuis le fil principal. */
class CallCenter(private val chat: ChatStore, private val api: SocialApi, private val scope: CoroutineScope, engine: CallEngine, private val device: CallDevice) {
    sealed interface Phase {
        data object Idle : Phase
        data object Outgoing : Phase
        data object Ringing : Phase
        data object Incoming : Phase
        data object Connecting : Phase
        data object Active : Phase
        data class Ended(val reason: String) : Phase
    }
    data class Call(val id: String, val peer: String, val video: Boolean, val outgoing: Boolean, val offer: String? = null)
    data class State(
        val call: Call? = null, val phase: Phase = Phase.Idle, val muted: Boolean = false, val cameraOn: Boolean = false, val speaker: Boolean = false,
        val startedAt: Long? = null, val safetyCode: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    var engine: CallEngine = engine
        internal set(e) { field = e; e.onEvent = ::onEngine }
    private val handled = HashSet<Long>()
    private val finished = HashSet<String>()
    private var rings: Job? = null
    private var signals: Job? = null
    private var timeout: Job? = null
    private val call get() = _state.value.call

    init { engine.onEvent = ::onEngine }

    // --- Appels entrants, app ouverte ---

    fun startRinging() {
        rings?.cancel()
        rings = scope.launch {
            while (isActive) {
                if (call == null) for (r in chat.rings()) {
                    // L'offre chiffrée est dans la discussion : la relever la transmet à `receive`.
                    if (r.id !in handled && System.currentTimeMillis() - r.at < 45_000) chat.refresh(r.peer, force = true)
                }
                delay(if (call == null) 4_000 else 8_000)
            }
        }
    }
    fun stopRinging() { if (call == null) { rings?.cancel(); rings = null } }

    // --- Commandes ---

    fun start(peer: String, video: Boolean) {
        if (call != null || !api.isSignedIn) return
        _state.value = State(Call(UUID.randomUUID().toString().uppercase(), peer, video, outgoing = true), Phase.Outgoing, cameraOn = video, speaker = video)
        device.begin(); device.speaker(video)
        engine.startCaller(video)
        armTimeout(55, tl("Pas de réponse", "No answer"), "missed")
    }

    fun accept() {
        val c = call ?: return
        if (_state.value.phase != Phase.Incoming) return
        device.ring(false); device.begin(); device.speaker(c.video)
        _state.value = _state.value.copy(phase = Phase.Connecting)
        engine.startCallee(c.video, c.offer ?: return)
        armTimeout(30, tl("Connexion impossible", "Couldn’t connect"), "failed")
    }

    fun decline() { call?.let { end(it, "declined") }; finish(tl("Appel refusé", "Call declined")) }
    fun hangUp() { call?.let { end(it, "hangup") }; finish(if (_state.value.phase == Phase.Active) tl("Appel terminé", "Call ended") else tl("Appel annulé", "Call cancelled")) }
    /** Micro ou caméra refusés par Android. */
    fun refused() { call?.let { end(it, "failed") }; finish(permissionText) }

    fun toggleMute() { _state.value = _state.value.let { it.copy(muted = !it.muted) }; engine.setMuted(_state.value.muted) }
    fun toggleCamera() { _state.value = _state.value.let { it.copy(cameraOn = !it.cameraOn) }; engine.setCamera(_state.value.cameraOn) }
    fun flipCamera() = engine.flip()
    fun toggleSpeaker() { _state.value = _state.value.let { it.copy(speaker = !it.speaker) }; device.speaker(_state.value.speaker) }

    // --- Signaux reçus, déchiffrés par ChatStore ---

    fun receive(list: List<CallSignal>) {
        // Un appel déjà raccroché par l'appelant ne doit pas sonner : on lit d'abord les fins.
        val ended = list.filter { it.data.text("t") == "end" }.map { it.data.text("id") }.toSet()
        for (s in list) {
            if (!handled.add(s.id)) continue
            val id = s.data.text("id"); val sdp = s.data.text("sdp"); val c = call
            if (id.isEmpty()) continue
            when (s.data.text("t")) {
                "offer" -> {
                    if (id in ended || id in finished || sdp.isEmpty() || c?.id == id) continue
                    if (c != null) { send(JSONObject().put("t", "end").put("id", id).put("reason", "busy"), s.peer); continue }
                    val video = s.data.optBoolean("video")
                    _state.value = State(Call(id, s.peer, video, outgoing = false, offer = sdp), Phase.Incoming, cameraOn = video, speaker = video)
                    device.ring(true)
                    poll(s.peer, 2_000)
                    armTimeout(48, tl("Appel manqué", "Missed call"), null)
                }
                "answer" -> {
                    if (c == null || !c.outgoing || c.id != id || c.peer != s.peer || sdp.isEmpty() || _state.value.phase is Phase.Ended) continue
                    _state.value = _state.value.copy(phase = Phase.Connecting)
                    engine.remoteAnswer(sdp)
                    armTimeout(30, tl("Connexion impossible", "Couldn’t connect"), "failed")
                }
                "end" -> {
                    if (c == null || c.id != id || c.peer != s.peer) { finished += id; continue }
                    finish(when (s.data.text("reason")) {
                        "declined" -> tl("Appel refusé", "Call declined")
                        "busy" -> tl("Déjà en ligne", "Busy")
                        "missed" -> tl("Appel manqué", "Missed call")
                        else -> tl("Appel terminé", "Call ended")
                    })
                }
            }
        }
    }

    // --- Moteur ---

    private fun onEngine(e: CallEngine.Event) {
        val c = call ?: return
        if (_state.value.phase is Phase.Ended) return
        when (e) {
            is CallEngine.Event.Offer -> scope.launch {
                val ok = chat.sendCall(JSONObject().put("t", "offer").put("id", c.id).put("sdp", e.sdp).put("video", c.video), c.peer, if (c.video) "ring:video" else "ring:audio")
                if (call?.id != c.id || _state.value.phase != Phase.Outgoing) return@launch
                if (ok) { _state.value = _state.value.copy(phase = Phase.Ringing); poll(c.peer, 1_500) }
                else finish(tl("Impossible de joindre ce contact", "Couldn’t reach this contact"))
            }
            is CallEngine.Event.Answer -> scope.launch {
                val ok = chat.sendCall(JSONObject().put("t", "answer").put("id", c.id).put("sdp", e.sdp), c.peer)
                if (call?.id != c.id) return@launch
                if (ok) poll(c.peer, 3_000) else finish(tl("Connexion impossible", "Couldn’t connect"))
            }
            is CallEngine.Event.State -> when (e.state) {
                "connected" -> {
                    if (_state.value.phase != Phase.Active) {
                        timeout?.cancel(); device.ring(false)
                        _state.value = _state.value.copy(phase = Phase.Active, startedAt = System.currentTimeMillis())
                        // Le moteur a pu changer la sortie du son en ouvrant le micro.
                        device.speaker(_state.value.speaker)
                    }
                    poll(c.peer, 5_000)
                }
                "failed" -> { end(c, "failed"); finish(tl("Connexion impossible : ce réseau bloque l’appel direct", "Couldn’t connect: this network blocks direct calls")) }
                "closed" -> if (_state.value.phase == Phase.Active) finish(tl("Appel terminé", "Call ended"))
            }
            is CallEngine.Event.Fingerprints -> _state.value = _state.value.copy(safetyCode = code(e.local, e.remote))
            is CallEngine.Event.Error -> {
                end(c, "failed")
                finish(e.message.lowercase().let { if ("notallowed" in it || "permission" in it) permissionText else tl("L’appel n’a pas pu démarrer", "The call couldn’t start") })
            }
        }
    }

    private val permissionText get() = tl("Autorise le micro (et la caméra) pour TakoLogs dans les réglages d’Android", "Allow the microphone (and camera) for TakoLogs in Android settings")

    private fun send(o: JSONObject, peer: String) { scope.launch { chat.sendCall(o, peer) } }
    private fun end(c: Call, reason: String) { if (_state.value.phase !is Phase.Ended) send(JSONObject().put("t", "end").put("id", c.id).put("reason", reason), c.peer) }

    private fun poll(peer: String, every: Long) {
        signals?.cancel()
        signals = scope.launch { while (isActive && call?.peer == peer) { chat.refresh(peer, force = true); delay(every) } }
    }

    private fun armTimeout(seconds: Long, reason: String, notify: String?) {
        timeout?.cancel()
        val id = call?.id
        timeout = scope.launch {
            delay(seconds * 1000)
            val c = call ?: return@launch
            if (c.id != id || _state.value.phase == Phase.Active) return@launch
            notify?.let { end(c, it) }
            finish(reason)
        }
    }

    private fun finish(reason: String) {
        val c = call ?: return
        if (_state.value.phase is Phase.Ended) return
        finished += c.id
        engine.hangup()
        device.ring(false); device.end()
        _state.value = _state.value.copy(phase = Phase.Ended(reason), safetyCode = null)
        scope.launch { delay(1_600); if (call?.id == c.id) _state.value = State() }
        signals?.cancel()
        // En dernier : `finish` peut être appelé depuis cette tâche.
        timeout?.cancel()
    }

    companion object {
        /** Mêmes emojis, dans le même ordre, que l'app iPhone. */
        private val EMOJIS = "🐙 🦊 🐼 🐸 🦉 🐢 🦋 🐝 🌵 🍄 🌈 ⭐️ 🌙 ☀️ 🔥 💧 🍉 🍋 🍒 🥑 🎧 🎲 🎈 🎁 🔑 🔒 ⚓️ 🚀 🛸 ⛵️ 🚲 🏔️ 🌊 🌻 🌹 🍀 🍁 ❄️ ⚡️ 🎸 🎺 🥁 🎨 📚 🧩 🪁 🧭 ⌛️ 💎 🧲 🔔 🕯️ 🧸 🪐 🦄 🐳 🦀 🐞 🦒 🦔 🐿️ 🦜 🐧".split(" ")

        /** Code de sécurité identique des deux côtés : 4 emojis tirés des deux empreintes DTLS. */
        fun code(a: String, b: String): String? {
            if (a.isEmpty() || b.isEmpty()) return null
            val h = ChatCrypto.sha256(listOf(a, b).sorted().joinToString("|").toByteArray())
            return (0..3).joinToString(" ") { EMOJIS[(h[it].toInt() and 0xff) % EMOJIS.size] }
        }
    }
}
