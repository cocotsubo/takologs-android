package com.takohelp.takologs.core

import android.os.Build
import com.takohelp.takologs.BuildConfig
import org.json.JSONObject
import java.io.IOException

/** Contact et newsletter : l'API publique du site, la même que sur iPhone (Core/TakoWeb.swift). */
object TakoWeb {
    const val SITE = "https://www.takologs.com"
    const val NEWSLETTER = "$SITE/app/newsletter/"

    val appVersion: String get() = "TakoLogs ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) Android ${Build.VERSION.RELEASE}"
    val device: String get() = "${Build.MANUFACTURER} ${Build.MODEL}"

    class Failure(val code: String) : Exception(
        when (code) {
            "too_many" -> tl("Trop d’envois en peu de temps. Réessaie dans une heure.", "Too many messages. Try again in an hour.")
            "message_too_short" -> tl("Ton message est trop court.", "Your message is too short.")
            "invalid_email" -> tl("Adresse e-mail invalide.", "Invalid email address.")
            "unreachable" -> tl("Serveur injoignable. Vérifie ta connexion.", "Server unreachable. Check your connection.")
            else -> tl("Erreur du serveur ($code).", "Server error ($code).")
        },
    )

    /** Requête JSON ; lève [Failure] si le serveur répond ok:false. */
    suspend fun call(path: String, body: JSONObject): JSONObject {
        val r = try { Http.request("$SITE/app/api/$path", "POST", body, timeoutMs = 30_000) } catch (_: IOException) { throw Failure("unreachable") }
        val o = runCatching { JSONObject(r.body) }.getOrNull() ?: throw Failure("bad_response")
        if (!o.optBoolean("ok")) throw Failure(o.str("error") ?: "unknown")
        return o
    }
}
