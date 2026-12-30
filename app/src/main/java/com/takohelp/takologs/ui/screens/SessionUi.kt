package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Experience
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.Substance
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.norm
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.CurveSeries
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.Palette
import com.takohelp.takologs.ui.SessionCurve
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.parseHex

fun substanceOf(i: Ingestion): Substance? = TakoApp.instance.catalog.let { it.substance(i.slug) ?: it.find(i.substanceName) }

fun colorOf(i: Ingestion, p: Palette): Color {
    val app = TakoApp.instance
    if (!app.prefs.settings.value.curveSubstanceColors) return p.accent
    val s = substanceOf(i)
    val hex = app.prefs.colorHex(s, i.substanceName, i.color) ?: s?.let { app.catalog.categoryColor(it.category) }
    return parseHex(hex, p.accent)
}

fun nameOf(i: Ingestion): String = TakoApp.instance.prefs.displayName(i.substanceName, substanceOf(i))
fun emojiOf(i: Ingestion): String = TakoApp.instance.prefs.emoji(substanceOf(i), i.substanceName)
fun doseText(i: Ingestion): String = i.dose?.let { "${fmtNumber(it)} ${i.doseUnit}" } ?: tl("dose inconnue", "unknown dose")

/** Une courbe par substance, à sa couleur (même logique que l'app iOS). */
fun seriesFor(exp: Experience, p: Palette): List<CurveSeries> =
    exp.sortedIngestions.zip(TakoApp.instance.journal.ingestionItems(exp)).groupBy { norm(it.first.substanceName) }.values.map { list ->
        val first = list.first().first
        CurveSeries("${emojiOf(first)} ${nameOf(first)}", colorOf(first, p), list.map { it.second })
    }

fun sessionRange(exp: Experience): Pair<Long, Long> {
    val items = TakoApp.instance.journal.ingestionItems(exp)
    if (items.isEmpty()) return exp.experienceDate to exp.experienceDate + 4 * 3_600_000
    val start = items.first().start - 10 * 60_000
    return start to maxOf(items.maxOf { it.end }, start + 60 * 60_000)
}

/** Première prise et fin estimée de la dernière. */
fun curveRange(exp: Experience): Pair<Long, Long>? =
    TakoApp.instance.journal.ingestionItems(exp).takeIf { it.isNotEmpty() }?.let { l -> (l.minOf { it.start } to l.maxOf { it.end }).takeIf { it.second > it.first } }

/** Dose cumulée d'une substance dans une session ; `text` : « 150 mg (2×) », ou « 2× » si les unités diffèrent. */
class SubstanceTotal(val first: Ingestion, val count: Int, val total: Double?, val mixed: Boolean) {
    val text: String get() = if (mixed || total == null) "$count×" else "${fmtNumber(total)} ${first.doseUnit}" + if (count > 1) " ($count×)" else ""
}
fun totalsOf(exp: Experience): List<SubstanceTotal> = exp.sortedIngestions.groupBy { substanceOf(it)?.slug ?: norm(it.substanceName) }.values.map { l ->
    SubstanceTotal(l[0], l.size, if (l.all { it.dose != null }) l.sumOf { it.dose!! } else null, l.map { it.doseUnit.lowercase() }.distinct().size > 1)
}

/** « 21:00 », ou « 21:00 → 21:30 » pour une prise étalée. */
fun timeText(i: Ingestion): String = L10n.time(i.ingestionTime) + (i.endTime?.takeIf { it > i.ingestionTime }?.let { " → " + L10n.time(it) } ?: "")

/** « 45 min », « 2 h », « 2 h 05 ». */
fun durationText(ms: Long): String {
    val m = Math.round(ms / 60_000.0).toInt().coerceAtLeast(0)
    return if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60} h %02d".format(m % 60)
}

/** Dosage cumulé par substance (« 150 mg MDMA · 2 g Alcool »). */
fun cumulative(exp: Experience): List<String> =
    exp.ingestions.groupBy { norm(it.substanceName) to it.doseUnit }.values.map { l ->
        val total = l.mapNotNull { it.dose }.sum()
        val f = l.first()
        "${emojiOf(f)} ${nameOf(f)}" + if (total > 0) " · ${fmtNumber(total)} ${f.doseUnit}" else ""
    }

@Composable
fun SessionCard(exp: Experience, onClick: () -> Unit) {
    val p = LocalPalette.current
    TakoCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(exp.title.ifBlank { tl("Session sans titre", "Untitled session") }, style = MaterialTheme.typography.titleMedium, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    L10n.dateTime(exp.sortedIngestions.firstOrNull()?.ingestionTime ?: exp.experienceDate) +
                        (if (exp.location.isNotBlank()) " · 📍 ${exp.location}" else ""),
                    style = MaterialTheme.typography.bodySmall, color = p.secondary,
                )
            }
            if (exp.favorite) Icon(Icons.Default.Star, tl("Favori", "Favourite"), tint = p.warn)
        }
        if (exp.ingestions.isNotEmpty()) {
            val (from, to) = sessionRange(exp)
            SessionCurve(seriesFor(exp, p), from, to, null, height = 70.dp, showAxis = false)
            Text(cumulative(exp).joinToString("  ·  "), style = MaterialTheme.typography.bodySmall, color = p.foreground)
        } else {
            Text(tl("Aucune prise notée", "No dose logged"), style = MaterialTheme.typography.bodySmall, color = p.secondary)
        }
    }
}

@Composable
fun IngestionLine(i: Ingestion, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val app = TakoApp.instance
    val s = substanceOf(i)
    val level = app.catalog.doseLevel(s, i.dose, i.doseUnit, i.route)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(colorOf(i, p).copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
            Text(emojiOf(i), fontSize = 18.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(nameOf(i), style = MaterialTheme.typography.titleSmall, color = p.foreground)
            Text("${doseText(i)} · ${com.takohelp.takologs.core.Route.label(i.route)} · ${timeText(i)}", style = MaterialTheme.typography.bodySmall, color = p.secondary)
            if (i.notes.isNotBlank()) Text(i.notes, style = MaterialTheme.typography.bodySmall, color = p.secondary, maxLines = 2)
        }
        if (level != null) {
            Text(
                level.label, style = MaterialTheme.typography.labelSmall, color = Color.White,
                modifier = Modifier.clip(CircleShape).background(Color(level.color)).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
fun Gap(h: Int = 8) = Spacer(Modifier.size(h.dp))

@Composable
fun HSpace(w: Int = 8) = Spacer(Modifier.width(w.dp))
