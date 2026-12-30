package com.takohelp.takologs.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.HeartPoint
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.kit.sf
import kotlin.math.abs
import kotlin.math.roundToInt

/** Une prise de la courbe, pour le détail affiché sous le doigt. */
class CurveEntry(val name: String, val color: Color, val item: CurveMath.Item)

private fun pct(v: Double) = "${(v.coerceIn(0.0, 1.0) * 100).roundToInt()} %"

/**
 * Repères posés sur une courbe de session (montée, pic, descente) et lecture au doigt :
 * un appui long affiche l'heure, l'intensité, le stade de chaque substance et le pouls le plus proche.
 */
@Composable
fun CurveInsight(points: List<Double>, start: Long, end: Long, entries: List<CurveEntry>, heart: List<HeartPoint>, modifier: Modifier = Modifier, first: Float? = null, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    var scrub by remember { mutableStateOf(first) }
    var last by remember { mutableStateOf(0.5f) }
    val n = points.size - 1
    val peak = points.maxOrNull() ?: 0.0
    val top = points.indexOf(peak)
    fun value(f: Double): Double {
        if (n < 1) return points.firstOrNull() ?: 0.0
        val x = f * n; val i = x.toInt().coerceIn(0, n - 1); val r = x - i
        return points[i] * (1 - r) + points[i + 1] * r
    }
    fun date(f: Double) = start + ((end - start) * f).toLong()
    val spoken = if (peak <= 0.02) tl("Courbe de session", "Session curve") else tl(
        "Courbe de session, pic à ${pct(peak)} vers ${L10n.time(date(top.toDouble() / n.coerceAtLeast(1)))}. Appui long pour lire la courbe.",
        "Session curve, peak at ${pct(peak)} around ${L10n.time(date(top.toDouble() / n.coerceAtLeast(1)))}. Long-press to read the curve.",
    )
    Box(
        modifier.pointerInput(points) {
            fun to(x: Float) { last = (x / size.width).coerceIn(0f, 1f); scrub = last }
            detectDragGesturesAfterLongPress(
                onDragStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); to(it.x) },
                onDragEnd = { scrub = null }, onDragCancel = { scrub = null },
            ) { c, _ -> c.consume(); to(c.position.x) }
        }.clearAndSetSemantics { contentDescription = spoken },
    ) {
        content()
        if (scrub == null && n > 1 && peak > 0.02) Markers(points, top, peak)
        AnimatedVisibility(scrub != null, exit = fadeOut()) {
            val f = last.toDouble(); val v = value(f)
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    val x = size.width * last; val inset = 4.dp.toPx()
                    drawRect(p.foreground.copy(alpha = 0.55f), Offset(x - 0.75.dp.toPx(), 0f), Size(1.5.dp.toPx(), size.height))
                    val at = Offset(x, size.height - inset - v.toFloat().coerceIn(0f, 1f) * (size.height - 2 * inset))
                    drawCircle(p.accent, 5.5.dp.toPx(), at); drawCircle(Color.White, 5.5.dp.toPx(), at, style = Stroke(2.dp.toPx()))
                }
                ScrubCard(date(f), stage(points, f, v, peak, ::value), v, entries, heart, Modifier.align(if (last < 0.5f) Alignment.TopEnd else Alignment.TopStart).padding(6.dp))
            }
        }
    }
}

private fun stage(points: List<Double>, f: Double, v: Double, peak: Double, value: (Double) -> Double): String {
    if (v < 0.01) return tl("Sans effet", "No effect")
    val step = 1.0 / (points.size - 1).coerceAtLeast(1)
    val slope = value((f + step).coerceAtMost(1.0)) - value((f - step).coerceAtLeast(0.0))
    return when {
        v >= peak * 0.93 -> tl("Pic", "Peak")
        slope > 0.004 -> tl("Montée", "Come-up")
        slope < -0.004 -> tl("Descente", "Come-down")
        else -> "Plateau"
    }
}

/** Étiquettes : pic, mi-montée et mi-descente (moitié du pic). */
@Composable
private fun Markers(points: List<Double>, top: Int, peak: Double) {
    val p = LocalPalette.current
    val rise = (0 until top).lastOrNull { points[it] <= peak / 2 }?.takeIf { it > 0 }
    val fall = (top until points.size).firstOrNull { points[it] <= peak / 2 }?.takeIf { it < points.size - 1 }
    class Tag(val i: Int, val text: String, val icon: String, val strong: Boolean)
    val tags = listOfNotNull(
        Tag(top, tl("Pic", "Peak") + " " + pct(peak), "arrowtriangle.up.fill", true),
        rise?.let { Tag(it, tl("Montée", "Come-up"), "arrow.up.right", false) }, fall?.let { Tag(it, tl("Descente", "Come-down"), "arrow.down.right", false) },
    )
    Canvas(Modifier.fillMaxSize()) {
        val inset = 4.dp.toPx()
        val at = Offset(size.width * top / (points.size - 1), size.height - inset - peak.toFloat().coerceIn(0f, 1f) * (size.height - 2 * inset))
        drawCircle(p.foreground, 3.5.dp.toPx(), at); drawCircle(p.background.copy(alpha = 0.6f), 3.5.dp.toPx(), at, style = Stroke(1.5.dp.toPx()))
    }
    Layout({
        tags.forEach { g ->
            Row(
                Modifier.background(p.panel.copy(alpha = 0.78f), CircleShape).border(0.5.dp, p.foreground.copy(alpha = 0.12f), CircleShape).padding(horizontal = 6.dp, vertical = 2.5.dp),
                Arrangement.spacedBy(3.dp), Alignment.CenterVertically,
            ) {
                Icon(sf(g.icon), null, Modifier.size(9.dp), tint = p.foreground)
                Text(g.text, style = MaterialTheme.typography.labelSmall.let { if (g.strong) it.bold else it.semi }, color = p.foreground, maxLines = 1)
            }
        }
    }, Modifier.fillMaxSize()) { m, c ->
        val w = c.maxWidth; val h = c.maxHeight; val inset = 4.dp.toPx()
        val placed = m.map { it.measure(Constraints()) }
        layout(w, h) {
            placed.forEachIndexed { k, b ->
                val g = tags[k]
                val x = w.toFloat() * g.i / (points.size - 1)
                val y = h - inset - points[g.i].toFloat().coerceIn(0f, 1f) * (h - 2 * inset)
                val cy = if (g.strong) maxOf(y - 16.dp.toPx(), 12.dp.toPx()) else minOf(y - 14.dp.toPx(), h - 12.dp.toPx())
                b.place((x - b.width / 2f).roundToInt().coerceIn(0, maxOf(0, w - b.width)), (cy - b.height / 2f).roundToInt())
            }
        }
    }
}

@Composable
private fun ScrubCard(at: Long, stage: String, v: Double, entries: List<CurveEntry>, heart: List<HeartPoint>, modifier: Modifier) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val shape = RoundedCornerShape(12.dp)
    val rows = entries.sortedByDescending { it.item.start }.mapNotNull { e ->
        val m = (at - e.item.start) / 60_000.0
        val c = e.item.params
        val level = (CurveMath.intensity(c, m) * 100).roundToInt()
        val detail = when (CurveMath.phase(c, m)) {
            "wait" -> tl("Délai", "Onset") + " ${(m / c.onset.coerceAtLeast(0.5) * 100).roundToInt().coerceIn(0, 100)} %"
            "onset" -> tl("Montée", "Come-up") + " $level %"
            "peak" -> tl("Pic", "Peak") + " 100 %"
            "offset" -> tl("Descente", "Come-down") + " $level %"
            else -> return@mapNotNull null
        }
        Triple(e.name, e.color, detail)
    }.distinctBy { it.first }.take(5)
    val beat = heart.minByOrNull { abs(it.time - at) }?.takeIf { abs(it.time - at) <= 12 * 60_000 }
    Column(modifier.width(236.dp).shadow(10.dp, shape).background(p.panel, shape).border(0.5.dp, p.foreground.copy(alpha = 0.12f), shape).padding(9.dp), Arrangement.spacedBy(4.dp)) {
        Row {
            Text(L10n.time(at), Modifier.weight(1f), style = t.labelMedium.bold, color = p.foreground)
            Text(stage, style = t.labelSmall.semi, color = p.accent)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(pct(v), style = t.titleLarge.bold, color = p.foreground); Spacer(Modifier.width(5.dp))
            Text(tl("d’intensité", "intensity"), style = t.labelSmall, color = p.secondary)
        }
        rows.forEach { (name, color, detail) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(color, CircleShape)); Spacer(Modifier.width(5.dp))
                Text(name, Modifier.weight(1f), style = t.labelSmall.semi, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, style = t.labelSmall, color = p.secondary, maxLines = 1)
            }
        }
        if (beat != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(sf("heart.fill"), null, Modifier.size(11.dp), tint = p.danger)
            Text("${beat.bpm} BPM", style = t.labelSmall.bold, color = p.foreground)
            Text("· " + L10n.time(beat.time), style = t.labelSmall, color = p.secondary)
        }
    }
}
