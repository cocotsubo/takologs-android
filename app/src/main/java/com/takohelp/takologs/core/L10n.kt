package com.takohelp.takologs.core

import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Français par défaut, anglais si le téléphone n'est pas en français (comme l'app iOS). */
object L10n {
    /** Décimales affichées pour les doses (réglage de l'app). */
    @Volatile var decimals = 2
    var isFrench: Boolean = Locale.getDefault().language == "fr"

    /** Langue choisie dans les réglages : « fr », « en », ou vide pour celle du téléphone. */
    fun choose(language: String) { isFrench = (language.ifEmpty { Locale.getDefault().language }) == "fr" }
    val locale: Locale get() = if (isFrench) Locale.FRENCH else Locale.ENGLISH

    private fun fmt(p: String) = DateTimeFormatter.ofPattern(p, locale).withZone(ZoneId.systemDefault())

    fun time(ms: Long): String = fmt("HH:mm").format(Instant.ofEpochMilli(ms))
    fun shortDate(ms: Long): String = fmt(if (isFrench) "d MMM" else "MMM d").format(Instant.ofEpochMilli(ms))
    fun longDate(ms: Long): String = fmt(if (isFrench) "EEEE d MMMM yyyy" else "EEEE, MMMM d, yyyy").format(Instant.ofEpochMilli(ms))
    fun dateTime(ms: Long): String = fmt(if (isFrench) "d MMM yyyy · HH:mm" else "MMM d, yyyy · HH:mm").format(Instant.ofEpochMilli(ms))
    fun monthYear(ms: Long): String = fmt("MMMM yyyy").format(Instant.ofEpochMilli(ms)).replaceFirstChar { it.uppercase() }
}

fun tl(fr: String, en: String): String = if (L10n.isFrench) fr else en

/** Nombre court : 2.5 → "2,5", 100.0 → "100". */
fun fmtNumber(v: Double): String {
    val s = if (v == Math.floor(v) && kotlin.math.abs(v) < 1e12) v.toLong().toString()
    else String.format(Locale.US, "%.${L10n.decimals.coerceIn(0, 3)}f", v).let { if ('.' in it) it.trimEnd('0').trimEnd('.') else it }
    return if (L10n.isFrench) s.replace('.', ',') else s
}

fun fmtDuration(minutes: Double): String {
    val m = minutes.toInt().coerceAtLeast(0)
    val h = m / 60
    val r = m % 60
    return when {
        h == 0 -> "$r min"
        r == 0 -> "$h h"
        else -> "$h h ${r.toString().padStart(2, '0')}"
    }
}

fun fmtElapsed(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

/** Normalisation pour la recherche : minuscules et sans accents (même règle que `norm` de l'app iOS). */
fun norm(s: String): String {
    val t = s.trim().lowercase()
    // Appelée des milliers de fois par recherche : rien à retirer d'un texte sans accent.
    return if (t.all { it.code < 128 }) t else Normalizer.normalize(t, Normalizer.Form.NFD).replace(accents, "")
}
private val accents = Regex("\\p{M}+")
