package com.takohelp.takologs.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.core.fmtNumber
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

// Graphiques au style de Swift Charts : repères fins en pointillé, valeurs à droite, barres en dégradé.

/** Le dégradé `.gradient` de SwiftUI : la couleur, un peu plus claire en haut. */
fun softGradient(c: Color): Brush = Brush.verticalGradient(listOf(lerp(c, Color.White, 0.20f), c))

private val GRID = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))

private fun niceStep(max: Float, ticks: Int = 3): Float {
    val raw = (max / ticks).coerceAtLeast(1e-6f)
    val mag = 10f.pow(floor(log10(raw)))
    return listOf(1f, 2f, 5f, 10f).first { it * mag >= raw * 0.999f } * mag
}

private fun DrawScope.label(m: TextMeasurer, text: String, style: TextStyle, x: Float, y: Float, center: Boolean = false, maxWidth: Float = size.width) {
    val l = m.measure(text, style, overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = maxWidth.toInt().coerceAtLeast(1)))
    drawText(l, topLeft = Offset((if (center) x - l.size.width / 2 else x).coerceIn(0f, (size.width - l.size.width).coerceAtLeast(0f)), y))
}

/** Barres verticales. `labels` place les repères de l'axe du bas ; `axis` affiche les valeurs à droite. */
@Composable
fun BarChart(values: List<Float>, labels: Map<Int, String>, description: String, modifier: Modifier = Modifier, height: Dp = 110.dp, radius: Dp = 4.dp, gap: Float = 0.25f, axis: Boolean = true, color: Color = LocalPalette.current.accent) {
    val p = LocalPalette.current
    val m = rememberTextMeasurer()
    val style = TextStyle(fontSize = 10.sp, color = p.secondary)
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        val bottom = 15.dp.toPx(); val right = if (axis) 24.dp.toPx() else 0f
        val w = size.width - right; val h = size.height - bottom
        val peak = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
        val step = maxOf(1f, niceStep(peak)); val top = if (axis) ceil(peak / step) * step else peak
        val grid = p.foreground.copy(alpha = 0.14f)
        if (axis) { var v = 0f; while (v <= top + 1e-3f) { val y = h - h * v / top; drawLine(grid, Offset(0f, y), Offset(w, y), 0.7.dp.toPx()); label(m, fmtNumber(v.toDouble()), style, w + 4.dp.toPx(), (y - 6.dp.toPx()).coerceAtLeast(0f)); v += step } }
        val slot = w / values.size.coerceAtLeast(1)
        labels.forEach { (i, l) ->
            val x = slot * i
            drawLine(grid, Offset(x, 0f), Offset(x, size.height - 3.dp.toPx()), 0.7.dp.toPx(), pathEffect = GRID)
            label(m, l, style, x + 3.dp.toPx(), h + 2.dp.toPx())
        }
        values.forEachIndexed { i, v ->
            if (v > 0) {
                val bh = h * v / top; val bw = slot * (1 - gap); val x = slot * i + slot * gap / 2
                val r = CornerRadius(minOf(radius.toPx(), bw / 2, bh / 2))
                val path = Path().apply { addRoundRect(RoundRect(Rect(x, h - bh, x + bw, h), r, r, CornerRadius(1f), CornerRadius(1f))) }
                drawPath(path, Brush.verticalGradient(listOf(lerp(color, Color.White, 0.20f), color), startY = h - bh, endY = h))
            }
        }
    }
}

/** Classement : barres horizontales, nombre au bout, nom à droite. */
@Composable
fun RankChart(rows: List<Pair<String, Int>>, modifier: Modifier = Modifier, color: Color = LocalPalette.current.accent) {
    val p = LocalPalette.current
    val m = rememberTextMeasurer()
    val style = TextStyle(fontSize = 10.sp, color = p.secondary)
    val strong = MaterialTheme.typography.labelSmall.copy(color = p.foreground)
    val description = rows.joinToString { "${it.first} : ${it.second}" }
    Canvas(modifier.fillMaxWidth().height((rows.size * 30 + 20).dp).semantics { contentDescription = description }) {
        val names = 86.dp.toPx(); val bottom = 18.dp.toPx()
        val w = size.width - names; val h = size.height - bottom
        val peak = (rows.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1).toFloat()
        val step = maxOf(1f, niceStep(peak, 4)); val end = ceil(peak * 1.08f / step) * step
        val grid = p.foreground.copy(alpha = 0.14f)
        var v = 0f
        while (v <= end + 1e-3f) { val x = w * v / end; drawLine(grid, Offset(x, 0f), Offset(x, h), 0.7.dp.toPx(), pathEffect = if (v == 0f) null else GRID); label(m, fmtNumber(v.toDouble()), style, x + 2.dp.toPx(), h + 3.dp.toPx()); v += step }
        val slot = h / rows.size.coerceAtLeast(1)
        rows.forEachIndexed { i, (name, n) ->
            val y = slot * i + slot * 0.18f; val bh = slot * 0.64f
            drawRoundRect(Brush.horizontalGradient(listOf(lerp(color, Color.White, 0.15f), color)), Offset(0f, y), Size(w * n / end, bh), CornerRadius(4.dp.toPx()))
            label(m, "$n", strong, w * n / end + 4.dp.toPx(), y + bh / 2 - 7.dp.toPx())
            label(m, name, style, w + 6.dp.toPx(), y + bh / 2 - 6.dp.toPx(), maxWidth = names - 6.dp.toPx())
        }
    }
}

/** Une barre de temps par élément, regroupées par nom. */
data class TimeBar(val name: String, val start: Long, val end: Long, val color: Color)

@Composable
fun TimelineChart(bars: List<TimeBar>, label: (Long) -> String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val m = rememberTextMeasurer()
    val style = TextStyle(fontSize = 10.sp, color = p.secondary)
    val names = bars.map { it.name }.distinct()
    val from = bars.minOfOrNull { it.start } ?: 0; val to = (bars.maxOfOrNull { it.end } ?: 1).coerceAtLeast(from + 1)
    val description = bars.joinToString { "${it.name} : ${label(it.start)} – ${label(it.end)}" }
    Canvas(modifier.fillMaxWidth().height((names.size * 36 + 40).dp).semantics { contentDescription = description }) {
        val side = 80.dp.toPx(); val bottom = 20.dp.toPx(); val w = size.width - side; val h = size.height - bottom
        val grid = p.foreground.copy(alpha = 0.14f)
        for (i in 0..3) { val x = w * i / 3; drawLine(grid, Offset(x, 0f), Offset(x, h + 6.dp.toPx()), 0.7.dp.toPx(), pathEffect = GRID); if (i < 3) label(m, label(from + (to - from) * i / 3), style, x + 3.dp.toPx(), h + 5.dp.toPx()) }
        val slot = h / names.size.coerceAtLeast(1)
        names.forEachIndexed { i, n -> label(m, n, style, w + 6.dp.toPx(), slot * i + slot / 2 - 7.dp.toPx(), maxWidth = side - 6.dp.toPx()) }
        bars.forEach { b ->
            val y = slot * names.indexOf(b.name) + slot / 2 - 8.dp.toPx()
            val x0 = w * ((b.start - from).toFloat() / (to - from)); val x1 = w * ((b.end - from).toFloat() / (to - from))
            drawRoundRect(Brush.verticalGradient(listOf(lerp(b.color, Color.White, 0.2f), b.color), y, y + 16.dp.toPx()), Offset(x0, y), Size((x1 - x0).coerceAtLeast(4.dp.toPx()), 16.dp.toPx()), CornerRadius(8.dp.toPx()))
        }
    }
}

private val SECTORS = listOf(0xFF007AFF, 0xFF34C759, 0xFFFF9500, 0xFFAF52DE, 0xFFFF3B30, 0xFF32ADE6, 0xFFFFCC00, 0xFFA2845E).map { Color(it) }

/** Anneau de répartition et sa légende. */
@Composable
fun DonutChart(parts: List<Pair<String, Int>>, modifier: Modifier = Modifier, size: Dp = 140.dp) {
    val p = LocalPalette.current
    val total = parts.sumOf { it.second }.coerceAtLeast(1)
    val description = parts.joinToString { "${it.first} : ${it.second}" }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Canvas(Modifier.size(size).semantics { contentDescription = description }) {
            val width = this.size.width * 0.225f
            var at = -90f
            parts.forEachIndexed { i, (_, n) ->
                val sweep = 360f * n / total
                val cut = if (parts.size > 1) 1.6f else 0f
                drawArc(SECTORS[i % SECTORS.size], at + cut / 2, (sweep - cut).coerceAtLeast(0.5f), false, Offset(width / 2, width / 2), Size(this.size.width - width, this.size.height - width), style = Stroke(width))
                at += sweep
            }
        }
        ChipFlow(12.dp) {
            parts.forEachIndexed { i, (name, n) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(SECTORS[i % SECTORS.size])); Text("$name · $n", style = MaterialTheme.typography.labelSmall, color = p.secondary)
                }
            }
        }
    }
}
