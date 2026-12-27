package com.takohelp.takologs.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Images : lecture à taille utile, sens de l'appareil photo respecté, sans métadonnées (ni lieu) à l'envoi. */
object Images {
    fun decode(data: ByteArray, maxSide: Int): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, o)
        o.inSampleSize = 1
        while (maxOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= maxSide) o.inSampleSize *= 2
        o.inJustDecodeBounds = false
        val b = BitmapFactory.decodeByteArray(data, 0, data.size, o) ?: return null
        val angle = runCatching {
            when (ExifInterface(data.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
            }
        }.getOrDefault(0f)
        if (angle == 0f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(angle) }, true)
    }.getOrNull()

    private fun scaled(b: Bitmap, side: Int): Bitmap {
        val f = side.toFloat() / maxOf(b.width, b.height)
        return if (f >= 1) b else Bitmap.createScaledBitmap(b, maxOf(1, (b.width * f).toInt()), maxOf(1, (b.height * f).toInt()), true)
    }
    private fun encode(b: Bitmap, q: Double) = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, (q * 100).toInt(), it) }.toByteArray()

    /** JPEG de `side` px au plus, réduit jusqu'à tenir dans `maxBytes`. */
    fun jpeg(data: ByteArray, side: Int = 1600, quality: Double = 0.72, maxBytes: Int = ChatStore.MAX_ATTACHMENT): ByteArray? {
        val src = decode(data, side) ?: return null
        var s = side; var q = quality
        while (true) {
            val out = encode(scaled(src, s), q)
            if (out.size <= maxBytes || s < 64) return out
            s = (s * 0.8).toInt(); q = maxOf(0.45, q - 0.08)
        }
    }

    /** Photo de profil : carré centré de 384 px. */
    fun avatar(data: ByteArray): ByteArray? = decode(data, 1024)?.let(::avatar)
    fun avatar(src: Bitmap): ByteArray {
        val side = minOf(src.width, src.height)
        val sq = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val b = scaled(sq, 384)
        var q = 0.8
        while (true) { val out = encode(b, q); if (out.size <= 145_000 || q <= 0.3) return out; q -= 0.1 }
    }

    fun read(ctx: Context, uri: Uri, max: Long = 40_000_000): ByteArray? = runCatching {
        ctx.contentResolver.openInputStream(uri)?.use { s ->
            val out = ByteArrayOutputStream(); val buf = ByteArray(64 * 1024)
            while (true) { val n = s.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > max) return null }
            out.toByteArray()
        }
    }.getOrNull()
    fun name(ctx: Context, uri: Uri): String = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: tl("Fichier", "File")
}

/** Enregistreur de vocaux : AAC mono 22 kHz à 32 kbit/s, 2 minutes au plus (comme l'iPhone). */
class VoiceRecorder(private val context: Context, private val scope: CoroutineScope) {
    data class State(val recording: Boolean = false, val seconds: Double = 0.0, val levels: List<Float> = emptyList())
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var rec: MediaRecorder? = null
    private var file: File? = null
    private var since = 0L
    private var job: Job? = null

    /** `onLimit` : appelé à 2 minutes, le vocal part tel quel. */
    fun start(onLimit: () -> Unit): Boolean {
        cancel()
        VoicePlayer.stop()
        val f = File(context.cacheDir, "vocal-${System.currentTimeMillis()}.m4a")
        @Suppress("DEPRECATION") val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        return runCatching {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(22_050); r.setAudioChannels(1); r.setAudioEncodingBitRate(32_000)
            r.setOutputFile(f.path)
            r.prepare(); r.start()
            rec = r; file = f; since = SystemClock.elapsedRealtime()
            _state.value = State(recording = true)
            job = scope.launch(Dispatchers.Main) {
                while (isActive) {
                    delay(80)
                    val s = (SystemClock.elapsedRealtime() - since) / 1000.0
                    val level = sqrt((rec?.runCatching { maxAmplitude }?.getOrNull() ?: 0) / 32_767f).coerceIn(0.06f, 1f)
                    _state.value = State(true, s, (_state.value.levels + level).takeLast(60))
                    if (s >= MAX_SECONDS) { onLimit(); break }
                }
            }
            true
        }.getOrElse { runCatching { r.release() }; f.delete(); false }
    }

    /** Fin de l'enregistrement : (fichier, durée), ou null si c'est trop court. */
    fun stop(): Pair<File, Int>? {
        val r = rec ?: return null; val f = file
        val s = (SystemClock.elapsedRealtime() - since) / 1000.0
        val ok = runCatching { r.stop() }.isSuccess
        reset(r)
        if (!ok || f == null || s < 0.8) { f?.delete(); return null }
        return f to maxOf(1, Math.round(s).toInt())
    }
    fun cancel() { rec?.let { r -> runCatching { r.stop() }; reset(r); file?.delete() } }
    private fun reset(r: MediaRecorder) { runCatching { r.release() }; rec = null; job?.cancel(); job = null; _state.value = State() }

    companion object { const val MAX_SECONDS = 120 }
}

/** Lecture d'un seul vocal à la fois, avec avance et vitesse. */
object VoicePlayer {
    data class State(val file: String? = null, val playing: Boolean = false, val progress: Float = 0f, val rate: Float = 1f)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var mp: MediaPlayer? = null
    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    fun toggle(f: File) {
        val cur = mp
        if (cur != null && _state.value.file == f.path) {
            if (_state.value.playing) { cur.pause(); _state.value = _state.value.copy(playing = false) } else play(cur)
            return
        }
        load(f)?.let(::play)
    }
    private fun load(f: File): MediaPlayer? {
        val rate = _state.value.rate
        stop()
        return runCatching {
            MediaPlayer().apply {
                setDataSource(f.path)
                setOnCompletionListener { _state.value = _state.value.copy(playing = false, progress = 0f); seekTo(0); job?.cancel() }
                prepare()
            }
        }.getOrNull()?.also { mp = it; _state.value = State(f.path, rate = rate) }
    }
    private fun play(p: MediaPlayer) {
        runCatching { p.playbackParams = p.playbackParams.setSpeed(_state.value.rate) }
        runCatching { p.start() }
        _state.value = _state.value.copy(playing = true)
        job?.cancel()
        job = scope.launch {
            while (isActive && _state.value.playing) {
                runCatching { _state.value = _state.value.copy(progress = p.currentPosition.toFloat() / maxOf(1, p.duration)) }
                delay(80)
            }
        }
    }
    fun seek(f: File, at: Float) {
        val p = if (_state.value.file == f.path) mp else load(f)
        p ?: return
        runCatching { p.seekTo((at.coerceIn(0f, 1f) * p.duration).toInt()) }
        _state.value = _state.value.copy(progress = at.coerceIn(0f, 1f))
        if (!_state.value.playing) play(p)
    }
    fun cycleRate() {
        val r = when (_state.value.rate) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f }
        _state.value = _state.value.copy(rate = r)
        if (_state.value.playing) mp?.runCatching { playbackParams = playbackParams.setSpeed(r) }
    }
    fun stop() { job?.cancel(); mp?.runCatching { release() }; mp = null; _state.value = State(rate = _state.value.rate) }
}

object Waveform {
    const val BARS = 30
    private val cache = HashMap<String, List<Float>>()

    /** Barres (0…1) d'une suite d'échantillons : volume moyen de chaque tranche, rapporté au plus fort. */
    fun bars(samples: ShortArray, count: Int = BARS): List<Float> {
        if (samples.size <= count) return List(count) { 0.3f }
        val step = samples.size / count
        val raw = List(count) { b -> var sum = 0.0; var n = 0; for (i in b * step until (b + 1) * step step 4) { val v = samples[i] / 32768.0; sum += v * v; n++ }; sqrt(sum / maxOf(1, n)).toFloat() }
        val mx = raw.max()
        return raw.map { if (mx > 0) maxOf(0.1f, it / mx) else 0.2f }
    }

    /** À appeler hors du fil principal. */
    fun of(f: File): List<Float> = synchronized(cache) { cache[f.path] } ?: bars(runCatching { samples(f) }.getOrDefault(ShortArray(0))).also { synchronized(cache) { cache[f.path] = it } }

    private fun samples(f: File): ShortArray {
        val ex = MediaExtractor().apply { setDataSource(f.path) }
        val track = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        val out = ByteArrayOutputStream()
        try {
            codec.configure(fmt, null, null, 0); codec.start()
            val info = MediaCodec.BufferInfo(); var eof = false
            val deadline = SystemClock.elapsedRealtime() + 8_000
            while (SystemClock.elapsedRealtime() < deadline) {
                if (!eof) codec.dequeueInputBuffer(10_000).takeIf { it >= 0 }?.let { i ->
                    val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (n < 0) { eof = true; codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM) } else { codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o >= 0) {
                    val b = ByteArray(info.size); codec.getOutputBuffer(o)!!.apply { position(info.offset) }.get(b); out.write(b)
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally { runCatching { codec.stop() }; codec.release(); ex.release() }
        val bytes = out.toByteArray()
        return ShortArray(bytes.size / 2).also { java.nio.ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder()).asShortBuffer().get(it) }
    }
}
