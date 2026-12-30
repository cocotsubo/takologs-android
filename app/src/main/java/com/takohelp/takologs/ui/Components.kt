package com.takohelp.takologs.ui

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.kit.GlassIconButton
import kotlin.math.max
import kotlin.math.min

val TextStyle.bold get() = copy(fontWeight = FontWeight.Bold)
val TextStyle.semi get() = copy(fontWeight = FontWeight.SemiBold)

/** Apparition d'un élément : fondu, léger glissement et zoom, avec le ressort de l'app iOS. */
@Composable
fun Modifier.fadeIn(reduceMotion: Boolean = false, delayMs: Int = 0): Modifier {
    if (reduceMotion || !TakoApp.instance.prefs.settings.value.more.uiAnimations) return this
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (delayMs > 0) kotlinx.coroutines.delay(delayMs.toLong())
        a.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessLow))
    }
    return graphicsLayer { val v = a.value; alpha = v.coerceIn(0f, 1f); translationY = (1 - v) * 14.dp.toPx(); scaleX = 0.985f + 0.015f * v; scaleY = scaleX }
}

// ---------------------------------------------------------------- Matières

/** Grain de cuir et surpiqûre, mis en cache tant que la carte garde sa taille. */
private fun Modifier.leather(p: Palette, radius: Dp, tint: Color?, from: Long, to: Long, tintAlpha: Float, stitch: Color, grain: Float, shade: Float): Modifier {
    val s = RoundedCornerShape(radius)
    return shadow(6.dp, s, ambientColor = Color.Black.copy(alpha = shade), spotColor = Color.Black.copy(alpha = shade)).clip(s).drawWithCache {
        val brush = Brush.linearGradient(listOf(Color(from), Color(to)), Offset.Zero, Offset(size.width, size.height))
        val n = min((size.width * size.height / (90f * density * density)).toInt(), 2500)
        val dark = Path(); val light = Path()
        for (i in 0 until n) {
            val at = Offset(rndf(i, 1) * size.width, rndf(i, 2) * size.height); val r = (1 + rndf(i, 3) * 2.4f) * density
            (if (rndf(i, 4) > 0.5f) dark else light).addOval(androidx.compose.ui.geometry.Rect(at, Size(r, r * 0.8f)))
        }
        val inset = 3.5.dp.toPx()
        val dash = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
        onDrawBehind {
            drawRect(brush)
            if (tint != null) drawRect(tint.copy(alpha = tintAlpha))
            drawPath(dark, Color.Black.copy(alpha = 0.18f * grain)); drawPath(light, Color.White.copy(alpha = 0.07f * grain))
            drawRoundRect(stitch, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), CornerRadius(max(0f, radius.toPx() - inset)), dash)
        }
    }.padding(5.dp)
}

private fun DrawScope.ring(color: Color, radius: Float, width: Float, inset: Float = 0f) {
    val i = inset + width / 2
    drawRoundRect(color, Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(max(0f, radius - i)), Stroke(width))
}

/**
 * Matière d'une carte selon le thème, avec les mêmes règles que l'app iOS (GlassKit) :
 * Liquid Glass par défaut, ou la matière propre au thème (cuir, papier, fenêtre 1 bit, Aero…).
 */
fun Modifier.cardSurface(p: Palette, radius: Dp, tint: Color? = null): Modifier {
    // Une couleur pleine reçue comme teinte est ramenée à la force d'une carte teintée.
    val t = tint?.let { if (it.alpha > 0.95f) it.copy(alpha = 0.20f) else it }
    fun plain(max: Dp, fill: Brush, tintAlpha: Float, border: DrawScope.(Float) -> Unit): Modifier {
        val r = minOf(radius, max)
        return clip(RoundedCornerShape(r)).drawBehind {
            drawRect(fill)
            if (t != null) drawRect(t.copy(alpha = tintAlpha))
        }.drawWithCache { val px = r.toPx(); onDrawWithContent { drawContent(); border(px) } }
    }
    fun solid(c: Color) = Brush.verticalGradient(listOf(c, c))
    return when (p.surface) {
        Surface.GLASS -> liquidGlass(p, radius, t)
        Surface.AERO -> liquidGlass(p, minOf(radius, 10.dp), t)
        Surface.FLAT -> plain(14.dp, solid(p.background), 0.25f) { ring(p.foreground, it, 1.5.dp.toPx()) }
        Surface.SKEUO -> {
            val s = RoundedCornerShape(minOf(radius, 11.dp))
            shadow(2.dp, s).then(plain(11.dp, Brush.verticalGradient(listOf(Color.White, Color(0xFFF0F0F0))), 0.18f) {
                ring(Color(0xFFA7B0BB), it, 1.dp.toPx())
                drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.9f), 0.5f to Color.Transparent), Offset(density * 1.5f, density * 1.5f), Size(size.width - 3 * density, size.height - 3 * density), CornerRadius(max(0f, it - 1.5f * density)), style = Stroke(density))
            })
        }
        Surface.LEATHER -> leather(p, radius, t, 0xFF7A4120, 0xFF55290F, 0.22f, Color(0xBFF3D9A8), 0.5f, 0.45f)
        Surface.BLACK_LEATHER -> leather(p, radius, t, 0xFF2E2B29, 0xFF121110, 0.18f, Color(0x99E6DFD3), 0.55f, 0.6f)
        Surface.SYSTEM -> plain(12.dp, solid(if (p.isDark) Color(0xFF1C1C1E) else Color.White), 0.14f) {}
        Surface.PIXEL -> drawBehind { val d = 3.dp.toPx(); drawRoundRect(Color.Black, Offset(d, d), size, CornerRadius(minOf(radius, 5.dp).toPx())) }
            .then(plain(5.dp, solid(Color.White), 0.14f) { ring(Color.Black, it, 2.dp.toPx()) })
        Surface.WIKI -> shadow(3.dp, RoundedCornerShape(minOf(radius, 10.dp)), spotColor = Color(0x331D1F2B), ambientColor = Color(0x221D1F2B))
            .then(plain(10.dp, solid(if (p.isDark) Color(0xFF1B1D2A) else Color.White), 0.10f) { ring(if (p.isDark) Color(0xFF2E3246) else Color(0xFFD3D6E4), it, 1.dp.toPx()) })
        Surface.ARCHIVE -> plain(6.dp, Brush.verticalGradient(listOf(Color(0xFF241D13), Color(0xFF18130C))), 0.14f) {
            ring(Color(0xBF8A7046), it, 1.dp.toPx()); ring(Color(0x478A7046), it, 0.6.dp.toPx(), 3.5.dp.toPx())
        }
        Surface.CLEAR -> plain(radius, solid(Color.Transparent), 0.06f) {
            val w = 0.8.dp.toPx()
            drawRoundRect(Brush.linearGradient(listOf(p.foreground.copy(alpha = 0.30f), p.foreground.copy(alpha = 0.05f), p.accent.copy(alpha = 0.22f)), Offset.Zero, Offset(size.width, size.height)),
                Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(it), style = Stroke(w))
        }
    }
}

/** Boutons, puces et capsules : toujours en verre, quel que soit le thème (comme `glassEffect` sur iOS). */
fun Modifier.controlSurface(p: Palette, radius: Dp, tint: Color? = null, kind: GlassKind = GlassKind.CONTROL): Modifier = liquidGlass(p, radius, tint, kind)

@Composable
fun TakoCard(
    modifier: Modifier = Modifier,
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    /** Arrondi choisi dans Mon TakoLogs si rien n'est demandé. */
    radius: Dp? = null,
    spacing: Dp = 10.dp,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    Column(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.glassClickable(onLongClick = onLongClick, onClick = onClick) else Modifier).cardSurface(p, radius ?: p.radius, tint).padding(padding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

// ---------------------------------------------------------------- Titres, puces, tuiles

@Composable
fun SectionHeader(kicker: String, title: String, subtitle: String? = null, icon: ImageVector? = null) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.controlSurface(p, 100.dp, p.accent.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = p.accent)
            Text(kicker.uppercase(L10n.locale), style = t.labelMedium.bold, color = p.accent, letterSpacing = 1.2.sp)
        }
        Text(title, style = t.headlineLarge, color = p.foreground)
        if (subtitle != null) Text(subtitle, style = t.bodyMedium, color = p.secondary)
    }
}

/** Icône et titre d'accent en tête d'une carte. */
@Composable
fun CardTitle(text: String, icon: ImageVector? = null, trailing: @Composable () -> Unit = {}) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (icon != null) Icon(icon, null, Modifier.size(19.dp), tint = p.accent)
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = p.accent)
        trailing()
    }
}

@Composable
fun TakoChip(text: String, selected: Boolean = false, color: Color? = null, icon: ImageVector? = null, onClick: (() -> Unit)? = null) {
    val p = LocalPalette.current
    val c = color ?: p.accent
    val ink = if (selected) Color.White else color ?: p.foreground
    Row(
        (if (onClick != null) Modifier.glassClickable(scale = 1.05f, onClick = onClick) else Modifier)
            .controlSurface(p, 100.dp, if (selected) c.copy(alpha = 0.85f) else null, if (selected) GlassKind.PROMINENT else GlassKind.CONTROL)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = ink)
        Text(text, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun TakoChip(text: String, selected: Boolean, color: Color? = null, onClick: () -> Unit) = TakoChip(text, selected, color, null, onClick)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(spacing: Dp = 8.dp, content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing), verticalArrangement = Arrangement.spacedBy(spacing)) { content() }
}

enum class RiskKind { INFO, CAUTION, DANGER }

@Composable
fun RiskBanner(kind: RiskKind, title: String, message: String) {
    val p = LocalPalette.current
    val c = when (kind) { RiskKind.INFO -> p.accent; RiskKind.CAUTION -> p.warn; RiskKind.DANGER -> p.danger }
    Row(Modifier.fillMaxWidth().cardSurface(p, 18.dp, c.copy(alpha = 0.22f)).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(if (kind == RiskKind.INFO) Icons.Rounded.Info else Icons.Rounded.Warning, null, Modifier.size(20.dp), tint = c)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // Couleur foncée vers le texte : l'orangé pur serait illisible sur un verre clair.
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (p.isDark) c else androidx.compose.ui.graphics.lerp(c, p.foreground, 0.35f))
            Text(message, style = MaterialTheme.typography.bodySmall, color = p.foreground)
        }
    }
}

@Composable
private fun Empty(title: String, message: String?, icon: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().cardSurface(p, 26.dp).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        icon()
        Text(title, style = MaterialTheme.typography.titleMedium, color = p.foreground, textAlign = TextAlign.Center)
        if (message != null) Text(message, style = MaterialTheme.typography.bodyMedium, color = p.secondary, textAlign = TextAlign.Center)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String? = null) = Empty(title, message) { Icon(icon, null, Modifier.size(40.dp), tint = LocalPalette.current.accent) }

@Composable
fun EmptyState(emoji: String, title: String, message: String) = Empty(title, message) { Text(emoji, fontSize = 36.sp) }

/** Sélecteur numérique : boutons − et + en verre autour de la valeur. */
@Composable
fun NumberStepper(label: String, value: Double, step: Double, min: Double = 0.0, max: Double = 1e6, unit: String = "", onChange: (Double) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = p.foreground, modifier = Modifier.weight(1f))
        GlassIconButton({ onChange((value - step).coerceIn(min, max)) }, size = 40.dp) { Icon(Icons.Rounded.Remove, tl("Moins", "Less"), Modifier.size(20.dp)) }
        Text(fmtNumber(value) + if (unit.isNotEmpty()) " $unit" else "", style = MaterialTheme.typography.titleMedium, color = p.foreground, textAlign = TextAlign.Center)
        GlassIconButton({ onChange((value + step).coerceIn(min, max)) }, size = 40.dp) { Icon(Icons.Rounded.Add, tl("Plus", "More"), Modifier.size(20.dp)) }
    }
}

@Composable
fun KeyValue(label: String, value: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = p.secondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium.semi, color = p.foreground)
    }
}

@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, color: Color? = null, icon: ImageVector? = null) {
    val p = LocalPalette.current
    Column(modifier.cardSurface(p, 20.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = p.accent)
        MaterialTheme.typography.headlineSmall.let { s -> Text(value, style = s, color = color ?: p.foreground, maxLines = 1, autoSize = TextAutoSize.StepBased(12.sp, s.fontSize, 1.sp)) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = p.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Barre horizontale ; `value` de 0 à 100. */
@Composable
fun ProgressBar(value: Double, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(color.copy(alpha = 0.18f))) {
        Box(Modifier.fillMaxWidth((value / 100).toFloat().coerceIn(0f, 1f)).height(height).clip(CircleShape).background(color))
    }
}

// ---------------------------------------------------------------- Courbes

/** Une série de la courbe : une substance, sa couleur, ses prises. */
data class CurveSeries(val label: String, val color: Color, val items: List<CurveMath.Item>)

/** Trace des valeurs 0…1 lissées par points médians (même tracé que l'app iOS). */
internal fun DrawScope.curvePath(values: DoubleArray, closed: Boolean, inset: Float = 4.dp.toPx()): Path {
    val path = Path()
    val n = values.size
    if (n < 2) return path
    val h = max(size.height - inset * 2, 1f)
    fun x(i: Int) = size.width * i / (n - 1)
    fun y(i: Int) = size.height - inset - values[i].toFloat().coerceIn(0f, 1f) * h
    path.moveTo(x(0), y(0))
    for (i in 1 until n) path.quadraticTo(x(i - 1), y(i - 1), (x(i - 1) + x(i)) / 2, (y(i - 1) + y(i)) / 2)
    path.lineTo(x(n - 1), y(n - 1))
    if (closed) { path.lineTo(size.width, size.height); path.lineTo(0f, size.height); path.close() }
    return path
}

/** Courbe seule (sans axe) : une par substance, repère « maintenant ». */
@Composable
fun MiniCurve(series: List<CurveSeries>, from: Long, to: Long, now: Long?, modifier: Modifier = Modifier, line: Dp = 2.2.dp, samples: Int = 64) {
    val p = LocalPalette.current
    val desc = tl("Courbe estimée de la session", "Estimated session curve")
    val values = remember(series, from, to, samples) { series.map { s -> CurveMath.samples(s.items, from, to, samples).let { l -> DoubleArray(l.size) { i -> l[i] } } } }
    Canvas(modifier.semantics { contentDescription = desc }) {
        val single = series.size == 1
        val x = now?.let { size.width * ((it - from).toFloat() / (to - from).coerceAtLeast(1)).coerceIn(0f, 1f) }
        series.forEachIndexed { i, s ->
            val area = curvePath(values[i], true)
            drawPath(area, Brush.verticalGradient(listOf(s.color.copy(alpha = if (single) 0.45f else 0.32f), s.color.copy(alpha = 0.04f))))
            // Part déjà vécue, un peu plus marquée.
            if (single && x != null) clipRect(right = x) { drawPath(area, s.color.copy(alpha = 0.22f)) }
            drawPath(curvePath(values[i], false), s.color, style = Stroke(line.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (x != null && now in from..to) {
            val c = if (single) series[0].color else p.foreground.copy(alpha = 0.8f)
            drawRect(c, Offset(x - 0.75.dp.toPx(), 0f), Size(1.5.dp.toPx(), size.height))
            if (single) {
                val v = values[0]; val f = x / size.width * (v.size - 1); val i = f.toInt().coerceAtMost(v.size - 2); val k = f - i
                val y = size.height - 4.dp.toPx() - ((v[i] * (1 - k) + v[i + 1] * k).toFloat().coerceIn(0f, 1f)) * (size.height - 8.dp.toPx())
                drawCircle(c, 3.5.dp.toPx(), Offset(x, y))
            }
        }
    }
}

/**
 * Courbe d'une session : une courbe par substance à sa couleur, la ligne « maintenant »,
 * et les heures en bas. C'est une estimation théorique (durées moyennes), pas une mesure.
 */
@Composable
fun SessionCurve(series: List<CurveSeries>, from: Long, to: Long, now: Long?, modifier: Modifier = Modifier, height: Dp = 160.dp, showAxis: Boolean = true) {
    val p = LocalPalette.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        MiniCurve(series, from, to, now, Modifier.fillMaxWidth().height(height), samples = 90)
        if (showAxis) Row(Modifier.fillMaxWidth()) {
            listOf(from, from + (to - from) / 2, to).forEachIndexed { i, at ->
                if (i > 0) Spacer(Modifier.weight(1f))
                Text(L10n.time(at), style = MaterialTheme.typography.labelSmall, color = p.secondary)
            }
        }
    }
}

@Composable
fun Legend(series: List<CurveSeries>) {
    val p = LocalPalette.current
    ChipFlow {
        series.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(s.color))
                Spacer(Modifier.width(5.dp))
                Text(s.label, style = MaterialTheme.typography.labelMedium, color = p.foreground)
            }
        }
    }
}
