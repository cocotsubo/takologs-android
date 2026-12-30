package com.takohelp.takologs.core

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import com.takohelp.takologs.TakoApp
import java.io.File
import java.net.URL
import java.net.URLEncoder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Musique des sessions : extraits de 30 s (recherche iTunes), fichiers du téléphone, liens ouverts dans leur app. */
object Music {
    data class State(
        val current: SessionTrack? = null, val playing: Boolean = false, val experienceId: String? = null,
        val levels: List<Float> = List(16) { 0f }, val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: MediaPlayer? = null
    private var queue: List<SessionTrack> = emptyList()
    private var job: Job? = null
    private var tick = 0.0

    private val folder: File get() = File(TakoApp.instance.filesDir, "Musique").apply { mkdirs() }

    suspend fun search(term: String): List<SessionTrack> = withContext(Dispatchers.IO) {
        val q = term.trim()
        if (q.length < 2) return@withContext emptyList()
        runCatching {
            val url = "https://itunes.apple.com/search?term=${URLEncoder.encode(q, "UTF-8")}&entity=song&limit=15&country=${if (L10n.isFrench) "fr" else "us"}"
            JSONObject(URL(url).openConnection().apply { connectTimeout = 8000; readTimeout = 8000 }.getInputStream().bufferedReader().use { it.readText() })
                .optJSONArray("results").mapObjects { o ->
                    val title = o.str("trackName") ?: return@mapObjects null
                    SessionTrack(
                        newId(), "apple", o.str("trackViewUrl") ?: "", title, o.str("artistName") ?: "",
                        o.str("artworkUrl100")?.replace("100x100", "600x600"), o.str("previewUrl"), o.optLong("trackId").takeIf { it > 0 }?.toString(),
                    )
                }
        }.getOrDefault(emptyList())
    }

    /** Lien YouTube, Spotify ou Apple Music collé tel quel. */
    fun fromLink(raw: String): SessionTrack? {
        val t = raw.trim()
        val u = runCatching { Uri.parse(t) }.getOrNull() ?: return null
        val host = u.host?.lowercase() ?: return null
        if (u.scheme != "https" && u.scheme != "http") return null
        fun on(d: String) = host == d || host.endsWith(".$d")
        return when {
            on("youtube.com") || on("youtu.be") -> SessionTrack(newId(), "youtube", t, "YouTube", "", null, null)
            on("spotify.com") -> SessionTrack(newId(), "spotify", t, "Spotify", "", null, null)
            on("music.apple.com") -> SessionTrack(newId(), "apple", t, "Apple Music", "", null, null, u.getQueryParameter("i"))
            else -> null
        }
    }

    fun importFile(ctx: Context, uri: Uri): SessionTrack? = runCatching {
        val name = Images.name(ctx, uri)
        val file = newId().take(8) + "-" + name.filter { it.isLetterOrDigit() || it in " ._-" }.takeLast(60)
        val dest = File(folder, file)
        ctx.contentResolver.openInputStream(uri)!!.use { i -> dest.outputStream().use { i.copyTo(it) } }
        val meta = MediaMetadataRetriever()
        val (title, artist) = runCatching {
            meta.setDataSource(dest.path)
            meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE) to meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
        }.getOrDefault(null to null)
        runCatching { meta.release() }
        SessionTrack(newId(), "file", "", title?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.'), artist ?: "", null, null, null, file)
    }.getOrNull()

    fun canPlay(t: SessionTrack) = t.previewUrl != null || t.localFile(folder)?.exists() == true

    fun toggle(t: SessionTrack, all: List<SessionTrack>, exp: String) {
        val p = player
        if (_state.value.current?.id == t.id && p != null) {
            if (_state.value.playing) { p.pause(); job?.cancel(); _state.value = _state.value.copy(playing = false, levels = _state.value.levels.map { it * 0.3f }) }
            else { p.start(); _state.value = _state.value.copy(playing = true); beat() }
        } else play(t, all, exp)
    }

    fun play(t: SessionTrack, all: List<SessionTrack>, exp: String) {
        release()
        VoicePlayer.stop()
        queue = all
        _state.value = State(t, false, exp)
        scope.launch {
            val source = t.localFile(folder)?.takeIf { it.exists() } ?: t.previewUrl?.let { preview(it, t.appleId ?: t.id) }
            if (_state.value.current?.id != t.id) return@launch
            if (source == null) { _state.value = State(error = tl("Impossible de charger l’extrait.", "Couldn’t load the preview.")); return@launch }
            runCatching {
                player = MediaPlayer().apply {
                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    setDataSource(source.path)
                    setOnCompletionListener { next() }
                    prepare(); start()
                }
                _state.value = _state.value.copy(playing = true)
                beat()
            }.onFailure { release(); _state.value = State(error = tl("Lecture impossible.", "Couldn’t play this.")) }
        }
    }

    fun stop() { release(); _state.value = State() }
    private fun release() { job?.cancel(); player?.runCatching { release() }; player = null }
    private fun next() {
        val s = _state.value
        val rest = queue.dropWhile { it.id != s.current?.id }.drop(1).firstOrNull { canPlay(it) }
        if (rest != null && s.experienceId != null) play(rest, queue, s.experienceId) else stop()
    }

    private suspend fun preview(url: String, id: String): File? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext null
        val f = File(File(TakoApp.instance.cacheDir, "previews").apply { mkdirs() }, id.filter { it.isLetterOrDigit() || it == '-' } + ".m4a")
        if (f.exists() && f.length() > 0) return@withContext f
        runCatching {
            val tmp = File(f.path + ".part")
            URL(url).openConnection().apply { connectTimeout = 10_000; readTimeout = 15_000 }.getInputStream().use { i -> tmp.outputStream().use { i.copyTo(it) } }
            tmp.renameTo(f); f
        }.getOrNull()
    }

    /** Battement simulé : lire le vrai niveau sonore demanderait l'accès au micro. */
    private fun beat() {
        job?.cancel()
        job = scope.launch {
            while (isActive) {
                tick += 0.05
                val k = abs(sin(tick * PI * 118 / 60)).pow(6)
                val level = (0.35 + 0.55 * k + Random.nextDouble(-0.08, 0.08)).coerceIn(0.0, 1.0).toFloat()
                _state.value = _state.value.copy(levels = _state.value.levels.drop(1) + level)
                delay(50)
            }
        }
    }
}
