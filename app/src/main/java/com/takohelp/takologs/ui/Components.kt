package com.takohelp.takologs.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tl
import kotlin.math.cos
import kotlin.math.sin

/** Fond « aurore » animé (taches de couleur du thème), figé si l'utilisateur réduit les animations. */
@Composable
fun AuroraBackground(reduceMotion: Boolean, fantasy: FantasyTheme? = null, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    if (fantasy != null) {
        Box(Modifier.fillMaxSize().background(p.background)) { ThemeScene(fantasy, reduceMotion); content() }
        return
    }
    val t = if (reduceMotion) 0f else {
        val inf = rememberInfiniteTransition(label = "aurora")
        val v by inf.animateFloat(0f, 6.2832f, infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Restart), label = "t")
        v
    }
    Box(Modifier.fillMaxSize().background(p.background)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun blob(c: Color, cx: Float, cy: Float, r: Float) =
                drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), Offset(cx, cy), r), r, Offset(cx, cy))
            blob(p.blob1, w * (0.15f + 0.08f * cos(t)), h * (0.10f + 0.05f * sin(t)), w * 0.85f)
            blob(p.blob2, w * (0.95f + 0.06f * sin(t * 1.3f)), h * (0.42f + 0.06f * cos(t)), w * 0.75f)
            blob(p.blob3, w * (0.30f + 0.07f * sin(t * 0.8f)), h * (0.95f + 0.04f * cos(t * 1.1f)), w * 0.9f)
        }
        content()
    }
}

/** Apparition en fondu (et léger glissement) quand l'élément entre à l'écran. */
@Composable
fun Modifier.fadeIn(reduceMotion: Boolean = false, delayMs: Int = 0): Modifier {
    if (reduceMotion) return this
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(380, delayMillis = delayMs)) }
    return graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 24f }
}

/**
 * Matière d'une carte selon le thème : carte translucide d'origine, fenêtre 1 bit à ombre dure (Rétro),
 * bloc de page (Encyclopédie), papier à double filet doré (Archives) ou simple filet (Futuriste).
 */
fun Modifier.cardSurface(p: Palette, radius: Dp, tint: Color? = null): Modifier {
    fun shape(max: Dp) = RoundedCornerShape(minOf(radius, max))
    return when (p.surface) {
        Surface.GLASS -> shape(radius).let { s ->
            clip(s).background(if (tint != null) p.background.copy(alpha = if (p.menu != null) 0.78f else 0f) else Color.Transparent)
                .background(if (tint != null) tint.copy(alpha = if (p.isDark) 0.22f else 0.16f) else p.card)
                .border(1.dp, Color.White.copy(alpha = if (p.isDark) 0.08f else 0.55f), s)
        }
        Surface.PIXEL -> shape(5.dp).let { s ->
            drawBehind { drawRoundRect(Color.Black, Offset(3.dp.toPx(), 3.dp.toPx()), size, CornerRadius(minOf(radius, 5.dp).toPx())) }
                .clip(s).background(Color.White).background((tint ?: Color.Transparent).copy(alpha = if (tint != null) 0.14f else 0f)).border(2.dp, Color.Black, s)
        }
        Surface.WIKI -> shape(10.dp).let { s ->
            shadow(3.dp, s, spotColor = Color(0x331D1F2B), ambientColor = Color(0x221D1F2B)).background(Color.White)
                .background((tint ?: Color.Transparent).copy(alpha = if (tint != null) 0.10f else 0f)).border(1.dp, Color(0xFFD3D6E4), s)
        }
        Surface.ARCHIVE -> shape(6.dp).let { s ->
            clip(s).background(Brush.verticalGradient(listOf(Color(0xFF241D13), Color(0xFF18130C)))).background((tint ?: Color.Transparent).copy(alpha = if (tint != null) 0.14f else 0f))
                .border(1.dp, Color(0xBF8A7046), s)
                .drawBehind {
                    val i = 3.5.dp.toPx()
                    drawRoundRect(Color(0x478A7046), Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(3.dp.toPx()), Stroke(0.6.dp.toPx()))
                }
        }
        Surface.CLEAR -> shape(radius).let { s ->
            clip(s).background((tint ?: Color.Transparent).copy(alpha = if (tint != null) 0.10f else 0f))
                .border(0.8.dp, Brush.linearGradient(listOf(p.foreground.copy(alpha = 0.30f), p.foreground.copy(alpha = 0.06f), p.accent.copy(alpha = 0.24f))), s)
        }
    }
}

@Composable
fun TakoCard(
    modifier: Modifier = Modifier,
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    Column(
        modifier
            .fillMaxWidth()
            .cardSurface(p, 24.dp, tint)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun SectionHeader(kicker: String, title: String, subtitle: String? = null) {
    val p = LocalPalette.current
    Column(Modifier.padding(top = 4.dp, bottom = 2.dp)) {
        Text(kicker.uppercase(L10n.locale), style = MaterialTheme.typography.labelMedium, color = p.accent, letterSpacing = 1.4.sp)
        Text(title, style = MaterialTheme.typography.headlineMedium, color = p.foreground)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = p.secondary)
    }
}

@Composable
fun TakoChip(text: String, selected: Boolean, color: Color? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val c = color ?: p.accent
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) c else c.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text, style = MaterialTheme.typography.labelLarge,
            color = if (selected) (if (p.isDark && color == null) p.background else Color.White) else p.foreground,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

enum class RiskKind { INFO, CAUTION, DANGER }

@Composable
fun RiskBanner(kind: RiskKind, title: String, message: String) {
    val p = LocalPalette.current
    val c = when (kind) { RiskKind.INFO -> p.accent; RiskKind.CAUTION -> p.warn; RiskKind.DANGER -> p.danger }
    TakoCard(tint = c) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, null, tint = c, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = c)
        }
        Text(message, style = MaterialTheme.typography.bodyMedium, color = p.foreground)
    }
}

@Composable
fun EmptyState(emoji: String, title: String, message: String) {
    val p = LocalPalette.current
    TakoCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, fontSize = 40.sp)
            Spacer(Modifier.height(6.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = p.foreground)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = p.secondary)
        }
    }
}

/** Sélecteur numérique TakoLogs (− valeur +), à la place des champs noirs. */
@Composable
fun NumberStepper(label: String, value: Double, step: Double, min: Double = 0.0, max: Double = 1e6, unit: String = "", onChange: (Double) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = p.foreground, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { onChange((value - step).coerceIn(min, max)) }) { Icon(Icons.Default.Remove, tl("Moins", "Less")) }
        Text(
            fmtNumber(value) + if (unit.isNotEmpty()) " $unit" else "",
            style = MaterialTheme.typography.titleMedium, color = p.foreground,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        FilledTonalIconButton(onClick = { onChange((value + step).coerceIn(min, max)) }) { Icon(Icons.Default.Add, tl("Plus", "More")) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TakoScreen(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable () -> Unit = {},
    floating: @Composable () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    val p = LocalPalette.current
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tl("Retour", "Back")) }
                },
                actions = { actions() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = p.foreground),
            )
        },
        floatingActionButton = floating,
    ) { pad -> content(Modifier.padding(pad)) }
}

/** Une série de la courbe : une substance, sa couleur, ses prises. */
data class CurveSeries(val label: String, val color: Color, val items: List<CurveMath.Item>)

/**
 * Courbe d'une session : une courbe par substance à sa couleur, la ligne « maintenant »,
 * et les heures en bas. C'est une estimation théorique (durées moyennes), pas une mesure.
 */
@Composable
fun SessionCurve(series: List<CurveSeries>, from: Long, to: Long, now: Long?, modifier: Modifier = Modifier, height: Dp = 160.dp, showAxis: Boolean = true) {
    val p = LocalPalette.current
    val desc = tl("Courbe estimée de la session", "Estimated session curve")
    Column(modifier.semantics { contentDescription = desc }) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val w = size.width
            val h = size.height
            val n = 90
            // Grille légère
            for (i in 1..3) drawLine(p.secondary.copy(alpha = 0.15f), Offset(0f, h * i / 4f), Offset(w, h * i / 4f), 1f)
            for (s in series) {
                val values = CurveMath.samples(s.items, from, to, n)
                val path = Path()
                val fill = Path()
                values.forEachIndexed { i, v ->
                    val x = w * i / (n - 1)
                    val y = h - (v.toFloat() * h * 0.92f)
                    if (i == 0) { path.moveTo(x, y); fill.moveTo(x, h); fill.lineTo(x, y) } else { path.lineTo(x, y); fill.lineTo(x, y) }
                }
                fill.lineTo(w, h); fill.close()
                drawPath(fill, Brush.verticalGradient(listOf(s.color.copy(alpha = 0.35f), s.color.copy(alpha = 0.02f))))
                drawPath(path, s.color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            }
            // Marques des prises
            for (s in series) for (it in s.items) {
                if (it.start in from..to) {
                    val x = w * (it.start - from).toFloat() / (to - from).toFloat()
                    drawCircle(s.color, 4.dp.toPx(), Offset(x, h - 2.dp.toPx()))
                }
            }
            if (now != null && now in from..to) {
                val x = w * (now - from).toFloat() / (to - from).toFloat()
                drawLine(p.foreground.copy(alpha = 0.7f), Offset(x, 0f), Offset(x, h), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            }
        }
        if (showAxis) Row(Modifier.fillMaxWidth()) {
            Text(L10n.time(from), style = MaterialTheme.typography.labelSmall, color = p.secondary)
            Spacer(Modifier.weight(1f))
            Text(L10n.time(from + (to - from) / 2), style = MaterialTheme.typography.labelSmall, color = p.secondary)
            Spacer(Modifier.weight(1f))
            Text(L10n.time(to), style = MaterialTheme.typography.labelSmall, color = p.secondary)
        }
    }
}

@Composable
fun Legend(series: List<CurveSeries>) {
    val p = LocalPalette.current
    ChipFlow {
        series.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(s.color))
                Spacer(Modifier.width(4.dp))
                Text(s.label, style = MaterialTheme.typography.labelMedium, color = p.foreground)
                Spacer(Modifier.width(8.dp))
            }
        }
    }
}

@Composable
fun KeyValue(label: String, value: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = p.secondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = p.foreground, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, color: Color? = null) {
    val p = LocalPalette.current
    Column(
        modifier.cardSurface(p, 20.dp).padding(12.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = color ?: p.accent)
        Text(label, style = MaterialTheme.typography.labelMedium, color = p.secondary, maxLines = 2)
    }
}
