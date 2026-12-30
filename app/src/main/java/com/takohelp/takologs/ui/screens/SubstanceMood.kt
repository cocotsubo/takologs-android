package com.takohelp.takologs.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.core.Substance
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.kit.sf
import com.takohelp.takologs.ui.rememberClock
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Ambiance d'une fiche : squelette de la molécule en fond, pastille qui flotte, bord rouge bref sur un produit très dangereux.

/** Nombre de cycles dessinés, d'après la famille chimique. */
private fun rings(chem: String): Int = chem.lowercase().let { c ->
    fun any(vararg k: String) = k.any { it in c }
    if (any("ergoline", "lysergamide")) 4 else if (any("benzodiazép", "tricyclique", "phénothiazine", "morphinane")) 3
    else if (any("indole", "tryptamine", "benzimidazole", "benzofurane", "naphtyl")) 2 else 1
}

/** Cycles accolés et chaîne latérale qui tournent très lentement derrière la fiche. */
@Composable
fun MoleculeSkeleton(s: Substance, color: Color, animated: Boolean, modifier: Modifier = Modifier) {
    val time = rememberClock(animated)
    val n = remember(s.slug) { rings(s.chemicalClass) }
    Canvas(modifier) {
        val t = time.value
        val glow = Offset(size.width * (0.5f + 0.15f * sin(t * 0.3f)), size.height * 0.15f)
        drawRect(Brush.radialGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0f)), glow, min(380.dp.toPx(), size.height - glow.y)))
        val r = min(size.width, size.height) * 0.11f
        val c = Offset(size.width * 0.72f, size.height * 0.32f)
        val a0 = t * 0.12f
        fun place(x: Float, y: Float) = Offset(c.x + x * cos(a0) - y * sin(a0), c.y + x * sin(a0) + y * cos(a0))
        val w = r * sqrt(3f)
        val bonds = Path(); val atoms = ArrayList<Offset>()
        fun line(a: Offset, b: Offset) { place(a.x, a.y).let { bonds.moveTo(it.x, it.y) }; place(b.x, b.y).let { bonds.lineTo(it.x, it.y) } }
        repeat(n) { k ->
            val cx = k * w - (n - 1) * w / 2
            val hex = List(6) { i -> (i * PI / 3 + PI / 6).toFloat().let { Offset(cx + r * cos(it), r * sin(it)) } }
            hex.forEachIndexed { i, o -> line(o, hex[(i + 1) % 6]); atoms += o }
            val inner = hex.map { Offset(cx + (it.x - cx) * 0.72f, it.y * 0.72f) }
            line(inner[0], inner[1]); line(inner[2], inner[3]); line(inner[4], inner[5])
        }
        var p = atoms.last()
        repeat(3) { j ->
            val a = (if (j % 2 == 0) -0.5f else 0.5f) + sin(t * 0.8f + j) * 0.15f
            val q = Offset(p.x + r * cos(a), p.y + r * sin(a) + r * 0.3f)
            line(p, q); atoms += q; p = q
        }
        drawPath(bonds, color.copy(alpha = 0.32f), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        atoms.forEachIndexed { i, a -> drawCircle(color.copy(alpha = 0.55f), 2.5.dp.toPx() * (1 + 0.25f * sin(t * 1.6f + i)), place(a.x, a.y)) }
    }
}

/** Bord rouge qui respire quelques secondes, puis disparaît. */
@Composable
fun DangerPulse() {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        repeat(5) { i -> a.animateTo(if (i % 2 == 0) 1f else 0f, tween(700, easing = FastOutSlowInEasing)) }
        a.animateTo(0f, tween(600, 100))
    }
    Canvas(Modifier.fillMaxSize()) {
        val v = a.value
        if (v <= 0f) return@Canvas
        val red = Color.Red
        drawRect(red.copy(alpha = 0.06f * v))
        val e = 26.dp.toPx()
        val fade = listOf(red.copy(alpha = 0.42f * v), red.copy(alpha = 0.16f * v), Color.Transparent)
        drawRect(Brush.verticalGradient(fade, 0f, e), size = Size(size.width, e))
        drawRect(Brush.verticalGradient(fade.reversed(), size.height - e, size.height), Offset(0f, size.height - e), Size(size.width, e))
        drawRect(Brush.horizontalGradient(fade, 0f, e), size = Size(e, size.height))
        drawRect(Brush.horizontalGradient(fade.reversed(), size.width - e, size.width), Offset(size.width - e, 0f), Size(e, size.height))
    }
}

/** Pastille de la fiche : flotte dans un halo, avec trois petits signes de la famille qui s'élèvent (éclairs, « z », flocons…). */
@Composable
fun FloatingBadge(emoji: String, color: Color, category: String, animated: Boolean) {
    val p = LocalPalette.current
    val move = if (animated) rememberInfiniteTransition(label = "badge") else null
    val up by move?.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "up") ?: remember { mutableFloatStateOf(0.5f) }
    val sign = when (category) {
        "stimulant" -> "bolt.fill"; "depressant", "opioid", "medication" -> "zzz"; "psychedelic" -> "hurricane"; "dissociative" -> "snowflake"
        "empathogen" -> "heart.fill"; "cannabinoid" -> "leaf.fill"; "nootropic" -> "brain.head.profile"; else -> null
    }
    Box(Modifier.size(64.dp)) {
        Canvas(Modifier.size(64.dp)) {
            val r = size.width / 2 * (0.95f + 0.3f * up) + 14.dp.toPx()
            drawCircle(Brush.radialGradient(0f to p.accent.copy(alpha = 0.08f + 0.2f * up), 0.55f to p.accent.copy(alpha = (0.08f + 0.2f * up) * 0.8f), 1f to p.accent.copy(alpha = 0f), radius = r), r)
        }
        SubstanceBadge(emoji, color, 64.dp, Modifier.graphicsLayer { translationY = (2f - 5f * up) * density; rotationZ = -3f + 6f * up })
        if (move != null && sign != null) repeat(3) { i ->
            val k by move.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearOutSlowInEasing), initialStartOffset = StartOffset(i * 500)), label = "sign$i")
            Icon(
                sf(sign), null,
                Modifier.align(Alignment.TopEnd).offset(10.dp, (-4).dp).size((11 + i * 3).dp).graphicsLayer { translationX = (i * 7 + 6 * k) * density; translationY = -(18 + i * 6) * k * density; alpha = 0.85f * (1 - k) },
                tint = p.secondary,
            )
        }
    }
}
