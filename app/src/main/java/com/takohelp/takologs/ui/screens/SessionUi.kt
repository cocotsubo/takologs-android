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
import com.takohelp.takologs.core.Catalog
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.CurveParams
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
fun seriesFor(exp: Experience, p: Palette): List<CurveSeries> {
    val cat: Catalog = TakoApp.instance.catalog
    return exp.sortedIngestions.groupBy { norm(it.substanceName) }.values.map { list ->
        val first = list.first()
        val s = substanceOf(first)
        CurveSeries(
            label = "${emojiOf(first)} ${nameOf(first)}",
            color = colorOf(first, p),
            items = list.map { CurveMath.Item(it.ingestionTime, s?.curve ?: CurveParams.fallback, cat.amplitude(s, it.dose, it.doseUnit, it.route)) },
        )
    }
}

fun sessionRange(exp: Experience): Pair<Long, Long> {
    val ings = exp.sortedIngestions
    if (ings.isEmpty()) return exp.experienceDate to exp.experienceDate + 4 * 3_600_000
    val start = ings.first().ingestionTime - 10 * 60_000
    val end = ings.maxOf { it.ingestionTime + ((substanceOf(it)?.curve ?: CurveParams.fallback).total * 60_000).toLong() }
    return start to maxOf(end, start + 60 * 60_000)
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
            Text("${doseText(i)} · ${com.takohelp.takologs.core.Route.label(i.route)} · ${L10n.time(i.ingestionTime)}", style = MaterialTheme.typography.bodySmall, color = p.secondary)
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
