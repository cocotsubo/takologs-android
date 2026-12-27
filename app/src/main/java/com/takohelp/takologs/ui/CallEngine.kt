package com.takohelp.takologs.ui

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.takohelp.takologs.core.CallDevice
import com.takohelp.takologs.core.CallEngine
import com.takohelp.takologs.core.CallEngine.Event
import com.takohelp.takologs.core.text
import org.json.JSONObject

/** Moteur WebRTC : la page locale `call.html` dans une WebView (micro, caméra et connexion directe), pilotée par l'app. */
class WebCallEngine(private val context: Context) : CallEngine {
    override var onEvent: ((Event) -> Unit)? = null
    var view: WebView? = null
        private set
    private var loaded = false
    private val queue = mutableListOf<String>()
    private val main = Handler(Looper.getMainLooper())

    private inner class Bridge(private val from: WebView) {
        /** Appelé par la page sur un fil à part. */
        @JavascriptInterface
        fun post(json: String) { main.post { if (view === from) event(json) } }
    }

    private fun event(json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        onEvent?.invoke(when (o.text("type")) {
            "offer" -> Event.Offer(o.text("sdp"))
            "answer" -> Event.Answer(o.text("sdp"))
            "state" -> Event.State(o.text("state"))
            "fp" -> Event.Fingerprints(o.text("local"), o.text("remote"))
            "error" -> Event.Error(o.text("message"))
            else -> return
        })
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun prepare(): Boolean {
        if (view != null) return true
        // Un téléphone peut ne pas avoir de WebView (en cours de mise à jour, désactivée).
        val w = runCatching { WebView(context) }.getOrElse { main.post { onEvent?.invoke(Event.Error("WebView")) }; return false }
        w.settings.run { javaScriptEnabled = true; mediaPlaybackRequiresUserGesture = false; allowFileAccess = false; allowContentAccess = false }
        w.setBackgroundColor(0)
        w.addJavascriptInterface(Bridge(w), "tako")
        w.webChromeClient = object : WebChromeClient() {
            // La page d'appel est la nôtre ; Android a déjà demandé l'accès au micro et à la caméra.
            override fun onPermissionRequest(r: PermissionRequest) {
                val ok = setOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE, PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                if (r.origin.host == "takologs.com" && r.resources.all { it in ok }) r.grant(r.resources) else r.deny()
            }
        }
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = true
            override fun onPageFinished(v: WebView, url: String?) {
                if (v !== view) return
                loaded = true
                val l = queue.toList(); queue.clear()
                l.forEach { v.evaluateJavascript(it, null) }
            }
        }
        loaded = false
        view = w
        w.loadDataWithBaseURL("https://takologs.com/takoapp-call/", context.assets.open("call.html").bufferedReader().use { it.readText() }, "text/html", "utf-8", null)
        return true
    }

    private fun run(js: String) { if (loaded) view?.evaluateJavascript(js, null) else queue += js }

    override fun startCaller(video: Boolean) { if (prepare()) run("TL.caller($video)") }
    override fun startCallee(video: Boolean, offer: String) { if (prepare()) run("TL.callee($video, ${JSONObject.quote(offer)})") }
    override fun remoteAnswer(sdp: String) = run("TL.answer(${JSONObject.quote(sdp)})")
    override fun setMuted(on: Boolean) = run("TL.mute($on)")
    override fun setCamera(on: Boolean) = run("TL.camera($on)")
    override fun flip() = run("TL.flip()")

    override fun hangup() {
        queue.clear()
        val w = view ?: return
        view = null
        if (loaded) w.evaluateJavascript("TL.hangup()", null)
        loaded = false
        main.postDelayed({ (w.parent as? ViewGroup)?.removeView(w); w.destroy() }, 500)
    }
}

class PhoneCallDevice(context: Context) : CallDevice {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var tone: Ringtone? = null
    @Suppress("DEPRECATION")
    private val vibrator = app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    private val again = object : Runnable {
        override fun run() { tone?.let { if (!it.isPlaying) it.play() }; main.postDelayed(this, 1_000) }
    }

    /** Sonnerie du téléphone, au volume de la sonnerie ; vibreur sauf en mode silencieux. */
    override fun ring(on: Boolean) {
        main.removeCallbacks(again)
        runCatching { tone?.stop() }; tone = null
        runCatching { vibrator.cancel() }
        if (!on) return
        runCatching {
            tone = RingtoneManager.getRingtone(app, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.apply {
                audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            }
            main.post(again)
            if (audio.ringerMode != AudioManager.RINGER_MODE_SILENT) vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 1_300), 0))
        }
    }

    override fun begin() { runCatching { audio.mode = AudioManager.MODE_IN_COMMUNICATION } }

    @Suppress("DEPRECATION")
    override fun speaker(on: Boolean) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                val all = audio.availableCommunicationDevices
                val d = if (on) all.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    // Sans haut-parleur : un casque branché ou connecté passe avant l'écouteur.
                    else all.firstOrNull { it.type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER && it.type != AudioDeviceInfo.TYPE_BUILTIN_EARPIECE } ?: all.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                if (d != null) audio.setCommunicationDevice(d) else audio.clearCommunicationDevice()
            } else audio.isSpeakerphoneOn = on
        }
    }

    @Suppress("DEPRECATION")
    override fun end() {
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) audio.clearCommunicationDevice() else audio.isSpeakerphoneOn = false
            audio.mode = AudioManager.MODE_NORMAL
        }
    }
}
