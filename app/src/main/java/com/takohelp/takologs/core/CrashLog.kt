package com.takohelp.takologs.core

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.takohelp.takologs.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Un arrêt inattendu de l'app. */
data class Crash(val at: Long, val version: String, val what: String, val trace: String)

/**
 * Derniers plantages, écrits sur le téléphone pour l'espace développeur. Rien n'est envoyé : le rapport ne sort de l'app
 * que si l'utilisateur le partage. Les messages d'erreur sont raccourcis, ils peuvent citer un morceau de journal.
 */
object CrashLog {
    private const val KEEP = 8
    private const val FRAMES = 30
    private var file: File? = null

    fun install(ctx: Context) {
        file = File(ctx.filesDir, "crashes.json")
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> note(e); next?.uncaughtException(t, e) }
    }

    fun note(e: Throwable) {
        runCatching {
            val f = file ?: return
            val list = JSONArray().put(JSONObject().put("at", System.currentTimeMillis()).put("version", BuildConfig.VERSION_NAME).put("what", short(e)).put("trace", trace(e)))
            entries().take(KEEP - 1).forEach { list.put(JSONObject().put("at", it.at).put("version", it.version).put("what", it.what).put("trace", it.trace)) }
            f.writeText(list.toString())
        }
    }

    fun entries(): List<Crash> = runCatching {
        JSONArray(file!!.readText()).mapObjects { Crash(it.optLong("at"), it.optString("version"), it.optString("what"), it.optString("trace")) }
    }.getOrDefault(emptyList())

    fun clear() { file?.delete() }

    private fun short(e: Throwable) = e.javaClass.name.substringAfterLast('.') + (e.message?.let { " : " + it.replace('\n', ' ').take(160) } ?: "")
    private fun trace(e: Throwable): String = buildString {
        var c: Throwable? = e; var n = 0
        while (c != null && n++ < 4) {
            append(if (n == 1) "" else "\nCaused by ").append(short(c))
            c.stackTrace.take(FRAMES).forEach { append("\n  at ").append(it) }
            c = c.cause.takeIf { it !== c }
        }
    }

    /** Ce qu'Android a retenu des dernières fermetures : plantage, blocage, manque de mémoire. */
    fun exits(ctx: Context): List<Crash> = if (Build.VERSION.SDK_INT < 30) emptyList() else runCatching {
        ctx.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(ctx.packageName, 0, 12).mapNotNull { i ->
            val why = when (i.reason) {
                ApplicationExitInfo.REASON_CRASH -> tl("plantage", "crash")
                ApplicationExitInfo.REASON_CRASH_NATIVE -> tl("plantage du système graphique ou natif", "native crash")
                ApplicationExitInfo.REASON_ANR -> tl("app bloquée", "app not responding")
                ApplicationExitInfo.REASON_LOW_MEMORY -> tl("mémoire insuffisante", "low memory")
                ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> tl("échec au démarrage", "failed to start")
                else -> return@mapNotNull null
            }
            Crash(i.timestamp, "", why, i.description.orEmpty())
        }
    }.getOrDefault(emptyList())

    /** Texte à partager : version, téléphone et piles d'appels, sans compte ni journal. */
    fun report(ctx: Context): String = buildString {
        append("TakoLogs ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}\n")
        entries().forEach { append("\n— ${ISO.string(it.at)} · ${it.version}\n${it.trace}\n") }
        exits(ctx).forEach { append("\n— ${ISO.string(it.at)} · ${it.what} ${it.trace}\n") }
    }
}
