package com.takohelp.takologs.ui

import androidx.compose.ui.platform.LocalContext
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Fond de toutes les pages, porté de l'app iOS (GlassBackground, MoleculeBackdrop, ParticleOverlay) :
// taches de couleur qui dérivent, décor du thème, molécules réelles qui tournent lentement, particules.

/** Bruit pseudo-aléatoire des décors et particules : le même à chaque lancement. */
internal fun rnd(i: Int, salt: Int): Double {
    var x = (i.toLong() * 2_654_435_761L + salt.toLong() * 40_503L).toULong()
    x = x xor (x shr 13); x *= 0x5bd1e995u; x = x xor (x shr 15)
    return (x % 10_000u).toDouble() / 10_000
}
internal fun rndf(i: Int, salt: Int) = rnd(i, salt).toFloat()

/** Horloge des particules, plafonnée à 30 images par seconde pour ménager la batterie. */
@Composable
internal fun rememberClock(running: Boolean): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    if (running) LaunchedEffect(Unit) {
        var last = 0L
        val start = withFrameNanos { it } - (t.floatValue * 1e9).toLong()
        while (true) withFrameNanos { now ->
            if (now - last >= 32_000_000L) { last = now; t.floatValue = (now - start) / 1e9f }
        }
    }
    return t
}

/** Fond d'écran de l'app choisi dans Mon TakoLogs : gardé sur le téléphone. */
object AppWallpaper {
    fun file(ctx: android.content.Context) = java.io.File(ctx.filesDir, "app-wallpaper.jpg")

    /** Enregistre la photo (réduite) ou l'efface ; à appeler hors du fil principal. */
    fun set(app: com.takohelp.takologs.TakoApp, data: ByteArray?) {
        val f = file(app)
        val jpeg = data?.let { com.takohelp.takologs.core.Images.jpeg(it, 1800, 0.85, 4_000_000) }
        if (jpeg != null) f.writeBytes(jpeg) else f.delete()
        app.prefs.updateLook { it.copy(wallpaper = if (jpeg != null) System.currentTimeMillis() else 0) }
    }
}

/** Fond de l'app pour ces réglages ; `lite` = verre simplifié, sans animation ni flou. */
@Composable
fun GlassBackground(settings: com.takohelp.takologs.core.Settings, still: Boolean, lite: Boolean = false, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val fantasy = FantasyTheme.find(settings.fantasy)
    val look = settings.look
    val wallpaper = rememberFileImage(if (look.wallpaper > 0) AppWallpaper.file(LocalContext.current) else null, 1600, look.wallpaper)
    val reduceMotion = still || lite
    BoxWithConstraints(modifier.fillMaxSize().background(p.background).clipToBounds(), contentAlignment = Alignment.Center) {
        val w = maxWidth
        val h = maxHeight
        if (look.aurora && fantasy?.noAurora != true) {
            val drift = drift(!reduceMotion)
            Canvas(
                Modifier.requiredSize(w * 1.4f, h * 1.2f).graphicsLayer {
                    val k = drift.value * 2 - 1
                    translationX = w.toPx() * 0.06f * k
                    translationY = -h.toPx() * 0.03f * k
                    val s = 1f + 0.06f * drift.value
                    scaleX = s; scaleY = s
                },
            ) {
                fun blob(c: Color, d: Float, dx: Float, dy: Float) {
                    val o = center + Offset(dx * w.toPx(), dy * h.toPx())
                    val r = w.toPx() * d / 2
                    drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), o, r), r, o)
                }
                blob(p.blob1, 1.0f, -0.25f, -0.30f)
                blob(p.blob2, 0.9f, 0.30f, 0.05f)
                blob(p.blob3, 1.1f, -0.10f, 0.38f)
            }
        }
        if (wallpaper != null) Image(wallpaper, null, Modifier.fillMaxSize().then(if (lite || look.wallpaperBlur < 0.5f) Modifier else Modifier.blur(look.wallpaperBlur.dp)), contentScale = ContentScale.Crop, alpha = look.wallpaperOpacity)
        if (fantasy?.scene != null && wallpaper == null) ThemeScene(fantasy.scene, reduceMotion)
        if (settings.molecules && fantasy?.scene == null && fantasy?.noMolecules != true && fantasy?.id != "oled") {
            MoleculeBackdrop(p.foreground.copy(alpha = if (p.isDark) 0.10f else 0.09f), !reduceMotion && settings.more.uiAnimations)
        }
        val fx = fantasy?.particles
        if (settings.particles && !lite && fx != null) ParticleOverlay(fx, p.accent, !reduceMotion)
    }
}

@Composable
private fun drift(animate: Boolean): State<Float> {
    if (!animate) return remember { mutableFloatStateOf(0f) }
    return rememberInfiniteTransition(label = "aurora")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(16_000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "drift")
}

// ---------------------------------------------------------------- Molécules (formules topologiques réelles)

private class Atom(val x: Float, val y: Float, val label: String = "")
private class Bond(val a: Int, val b: Int, val order: Int = 1)
private class BackMolecule(val atoms: List<Atom>, val bonds: List<Bond>, val aromatic: List<Offset> = emptyList())

private val caffeine = BackMolecule(
    listOf(Atom(.866f, .5f), Atom(0f, 1f), Atom(-.866f, .5f, "N"), Atom(-.866f, -.5f), Atom(0f, -1f, "N"), Atom(.866f, -.5f), Atom(1.817f, -.809f, "N"),
        Atom(2.405f, 0f), Atom(1.817f, .809f, "N"), Atom(0f, 2f, "O"), Atom(-1.732f, -1f, "O"), Atom(-1.732f, 1f), Atom(0f, -2f), Atom(2.113f, 1.764f)),
    listOf(Bond(0, 1), Bond(1, 2), Bond(2, 3), Bond(3, 4), Bond(4, 5), Bond(5, 0, 2), Bond(5, 6), Bond(6, 7, 2), Bond(7, 8), Bond(8, 0),
        Bond(1, 9, 2), Bond(3, 10, 2), Bond(2, 11), Bond(4, 12), Bond(8, 13)),
)
private val mdma = BackMolecule(
    listOf(Atom(0f, 1f), Atom(-.866f, .5f), Atom(-.866f, -.5f), Atom(0f, -1f), Atom(.866f, -.5f), Atom(.866f, .5f), Atom(-1.817f, -.809f, "O"),
        Atom(-2.405f, 0f), Atom(-1.817f, .809f, "O"), Atom(1.732f, 1f), Atom(2.598f, .5f), Atom(2.598f, -.5f), Atom(3.464f, 1f, "NH"), Atom(4.33f, .5f)),
    listOf(Bond(0, 1), Bond(1, 2), Bond(2, 3), Bond(3, 4), Bond(4, 5), Bond(5, 0), Bond(2, 6), Bond(6, 7), Bond(7, 8), Bond(8, 1), Bond(5, 9),
        Bond(9, 10), Bond(10, 11), Bond(10, 12), Bond(12, 13)),
    listOf(Offset.Zero),
)
private val serotonin = BackMolecule(
    listOf(Atom(0f, 1f), Atom(-.866f, .5f), Atom(-.866f, -.5f), Atom(0f, -1f), Atom(.866f, -.5f), Atom(.866f, .5f), Atom(1.817f, -.809f, "NH"),
        Atom(2.405f, 0f), Atom(1.817f, .809f), Atom(2.317f, 1.675f), Atom(3.317f, 1.675f), Atom(3.817f, 2.541f, "NH₂"), Atom(-1.732f, 1f, "HO")),
    listOf(Bond(0, 1), Bond(1, 2), Bond(2, 3), Bond(3, 4), Bond(4, 5), Bond(5, 0), Bond(4, 6), Bond(6, 7), Bond(7, 8, 2), Bond(8, 5), Bond(8, 9),
        Bond(9, 10), Bond(10, 11), Bond(1, 12)),
    listOf(Offset.Zero),
)

private fun DrawScope.molecule(m: BackMolecule, color: Color) {
    val minX = m.atoms.minOf { it.x }; val maxX = m.atoms.maxOf { it.x }
    val minY = m.atoms.minOf { it.y }; val maxY = m.atoms.maxOf { it.y }
    val scale = min(size.width / (maxX - minX + 1.6f), size.height / (maxY - minY + 1.6f))
    val cx = (minX + maxX) / 2; val cy = (minY + maxY) / 2
    fun pt(x: Float, y: Float) = Offset(size.width / 2 + (x - cx) * scale, size.height / 2 - (y - cy) * scale)
    // Un seul tracé pour toute la molécule : les traits qui se croisent ne se cumulent pas en plus foncé.
    val path = Path()
    for (b in m.bonds) {
        val a = m.atoms[b.a]; val z = m.atoms[b.b]
        var p = pt(a.x, a.y); var q = pt(z.x, z.y)
        val d = q - p
        val len = max(hypot(d.x, d.y), 0.001f)
        val u = Offset(d.x / len, d.y / len)
        if (a.label.isNotEmpty()) p += u * (scale * 0.32f)
        if (z.label.isNotEmpty()) q -= u * (scale * 0.32f)
        path.moveTo(p.x, p.y); path.lineTo(q.x, q.y)
        if (b.order == 2) {
            val off = scale * 0.13f
            path.moveTo(p.x - u.y * off, p.y + u.x * off); path.lineTo(q.x - u.y * off, q.y + u.x * off)
        }
    }
    val lw = max(density, scale * 0.06f)
    drawPath(path, color, style = Stroke(lw, cap = StrokeCap.Round))
    for (c in m.aromatic) drawCircle(color, scale * 0.58f, pt(c.x, c.y), style = Stroke(lw))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb(); textAlign = Paint.Align.CENTER; textSize = scale * 0.42f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    for (a in m.atoms) if (a.label.isNotEmpty()) pt(a.x, a.y).let { drawContext.canvas.nativeCanvas.drawText(a.label, it.x, it.y + paint.textSize * 0.36f, paint) }
}

/** (molécule, x, y, taille / largeur, sens, secondes par tour) : même disposition que sur iOS. */
private class Spot(val m: BackMolecule, val x: Float, val y: Float, val side: Float, val dir: Int, val seconds: Int)
private val spots = listOf(
    Spot(caffeine, .18f, .14f, .42f, 1, 90), Spot(mdma, .82f, .34f, .50f, -1, 120), Spot(serotonin, .22f, .62f, .48f, 1, 105),
    Spot(caffeine, .78f, .82f, .38f, -1, 80), Spot(mdma, .30f, .95f, .40f, 1, 140),
)

@Composable
private fun MoleculeBackdrop(color: Color, animate: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val inf = if (animate) rememberInfiniteTransition(label = "molecules") else null
    for (s in spots) {
        val spin = inf?.animateFloat(0f, 360f * s.dir, infiniteRepeatable(tween(s.seconds * 1000, easing = LinearEasing)), label = "spin")
            ?: remember { mutableFloatStateOf(0f) }
        val side = maxWidth * s.side
        // Dessinée une fois ; seule la rotation change ensuite.
        Canvas(Modifier.offset(maxWidth * s.x - side / 2, maxHeight * s.y - side / 2).size(side).graphicsLayer { rotationZ = spin.value }) { molecule(s.m, color) }
    }
}

// ---------------------------------------------------------------- Particules

private enum class From { TOP, BOTTOM, EVERYWHERE }
private enum class Sprite { DOT, RING, TEXT, BLUR, BAR, CRYSTAL, CODE }

/** Une famille de particules : `count` = nombre moyen à l'écran, `speed` en points par seconde (négatif = monte). */
private class Cell(
    val sprite: Sprite, val color: Color, val count: Int, val speed: Float, val scale: Float, val alpha: Float,
    val from: From = From.BOTTOM, val sway: Float = 8f, val spin: Float = 0f, val life: Float? = null, val text: String = "", val base: Float = 14f, val seed: Int = 0,
)

private fun cells(kind: Particles, accent: Color): List<Cell> {
    fun c(hex: Long) = Color(hex)
    return when (kind) {
        Particles.SNOW -> listOf(Cell(Sprite.DOT, Color.White, 34, 36f, .45f, .6f, From.TOP))
        Particles.HEARTS -> listOf(Cell(Sprite.TEXT, accent, 20, -34f, .8f, .4f, text = "♥", base = 20f))
        Particles.BUBBLES -> listOf(Cell(Sprite.RING, accent, 22, -34f, .7f, .45f, base = 22f))
        Particles.EMBERS -> listOf(Cell(Sprite.DOT, accent, 24, -32f, .4f, .55f))
        Particles.STARS -> listOf(Cell(Sprite.DOT, Color.White, 46, 1f, .28f, .8f, From.EVERYWHERE, life = 4f))
        Particles.GLITTER -> listOf(0xFFFF5FAE, 0xFFFFA25C, 0xFFB48BFF, 0xFFFFFFFF).mapIndexed { i, h ->
            Cell(Sprite.TEXT, c(h), 7, -30f, .75f, .65f, spin = .3f, text = if (i == 0) "♡" else "✦", base = 18f, seed = i)
        }
        Particles.NEON_DUST -> listOf(0xFFFF6FB5, 0xFFFFB066, 0xFF4FE3E0).mapIndexed { i, h -> Cell(Sprite.DOT, c(h), 9, -22f, .38f, .6f, sway = 20f, seed = i) }
        Particles.GOLD_DUST -> listOf(
            Cell(Sprite.TEXT, c(0xFFFFE7A0), 14, 6f, .6f, .9f, From.EVERYWHERE, spin = .4f, life = 3.5f, text = "✦", base = 18f),
            Cell(Sprite.DOT, accent, 30, 10f, .22f, .8f, From.EVERYWHERE, sway = 60f, life = 6f, seed = 1),
        )
        Particles.CRYSTALS -> listOf(Cell(Sprite.CRYSTAL, Color(0xFF6BCCF5), 20, 30f, .6f, .6f, From.TOP, spin = .6f, base = 26f))
        Particles.CODE_RAIN -> (0 until 6).map { Cell(Sprite.CODE, Color(0xFF3DFF7C), 5, 90f + it * 22f, .9f, .55f, From.TOP, sway = 0f, base = 170f, seed = it) }
        Particles.RAINBOW -> listOf(0xFFE40303, 0xFFFF8C00, 0xFFFFED00, 0xFF008026, 0xFF004DFF, 0xFF750787).mapIndexed { i, h ->
            Cell(Sprite.TEXT, c(h), 4, -28f, .75f, .55f, sway = 14f, text = "♥", base = 16f, seed = i)
        }
        Particles.SMOKE -> listOf(
            Cell(Sprite.BLUR, c(0xFFD8F5C4), 10, -18f, 1.4f, .16f, sway = 30f, base = 40f),
            Cell(Sprite.DOT, accent, 10, -22f, .3f, .45f, sway = 20f, seed = 1),
        )
        Particles.PSYCHE -> listOf(0xFFFF3CAC, 0xFF784BA0, 0xFF2B86C5, 0xFF00F5A0, 0xFFF9F871).mapIndexed { i, h ->
            Cell(Sprite.RING, c(h), 5, 8f, .9f, .7f, From.EVERYWHERE, sway = 60f, spin = .5f, life = 5f, base = 22f, seed = i)
        }
        Particles.NEON_BITS -> listOf(0xFF00F0FF, 0xFFFF2BD6).mapIndexed { i, h -> Cell(Sprite.BAR, c(h), 7, 120f, .8f, .55f, From.TOP, sway = 0f, base = 34f, seed = i) }
        Particles.PIXEL_ICONS -> emptyList()
    }
}

@Composable
private fun ParticleOverlay(kind: Particles, accent: Color, animate: Boolean) {
    val t = rememberClock(animate)
    val cells = remember(kind, accent) { cells(kind, accent) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD } }
    Canvas(Modifier.fillMaxSize()) {
        // Départ « déjà en cours » : l'écran n'est pas vide pendant les premières secondes.
        val now = t.value + 60f
        if (kind == Particles.PIXEL_ICONS) pixelIcons(now.toDouble()) else cells.forEachIndexed { i, c -> emit(c, i * 100 + c.seed * 1000, now, paint) }
    }
}

private fun DrawScope.emit(c: Cell, salt: Int, now: Float, paint: Paint) {
    val h = size.height / density
    val w = size.width / density
    for (i in 0 until c.count) {
        val k = salt + i
        val speed = abs(c.speed) * (0.75f + 0.5f * rndf(k, 1))
        val life = c.life?.let { it * (0.85f + 0.3f * rndf(k, 2)) } ?: ((h + c.base * 2) / max(speed, 1f))
        val phase = now / life + rndf(k, 3)
        val turn = floor(phase)
        val a = phase - turn
        val n = k + turn.toInt() * 7919
        val angle = (rndf(n, 4) - 0.5f) * c.sway / 30f
        val travel = a * life * speed
        val x0 = rndf(n, 5) * w
        val y: Float
        val x: Float
        when (c.from) {
            From.EVERYWHERE -> { val d = rndf(n, 6) * 2 * PI.toFloat(); x = x0 + cos(d) * travel; y = rndf(n, 7) * h + sin(d) * travel }
            From.TOP -> { x = x0 + sin(angle) * travel; y = travel - c.base }
            From.BOTTOM -> { x = x0 + sin(angle) * travel; y = h + c.base - travel }
        }
        val alpha = (c.alpha * (0.75f + 0.5f * rndf(k, 8)) * (if (c.life != null) 1 - a else 1f)).coerceIn(0f, 1f)
        val s = c.scale * (0.75f + 0.5f * rndf(k, 9)) * density
        val o = Offset(x * density, y * density)
        when (c.sprite) {
            Sprite.DOT -> drawCircle(c.color, 6 * s, o, alpha)
            Sprite.RING -> drawCircle(c.color, 9 * s, o, alpha, Stroke(1.6f * s))
            Sprite.BLUR -> drawCircle(Brush.radialGradient(listOf(c.color, c.color.copy(alpha = 0f)), o, 20 * s), 20 * s, o, alpha)
            Sprite.BAR -> drawRect(Brush.verticalGradient(listOf(c.color.copy(alpha = 0f), c.color), o.y, o.y + 34 * s), o, Size(3 * s, 34 * s), alpha)
            Sprite.TEXT, Sprite.CRYSTAL -> withTransform({ translate(o.x, o.y); if (c.spin != 0f) rotate(c.spin * a * life * 57.3f * (0.5f + rndf(k, 10)), Offset.Zero) }) {
                if (c.sprite == Sprite.TEXT) {
                    paint.color = c.color.copy(alpha = alpha).toArgb(); paint.textSize = c.base * s
                    drawContext.canvas.nativeCanvas.drawText(c.text, 0f, c.base * s * 0.35f, paint)
                } else crystal(s, alpha)
            }
            Sprite.CODE -> {
                val glyphs = 9 + c.seed % 4
                paint.typeface = Typeface.MONOSPACE; paint.textSize = 13 * s
                for (g in 0 until glyphs) {
                    val head = g == glyphs - 1
                    paint.color = (if (head) Color(0xFFD9FFE6) else c.color.copy(alpha = (g + 1f) / glyphs * 0.8f)).let { it.copy(alpha = it.alpha * alpha) }.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(CodeGlyphs.at(c.seed * 31 + g).toString(), o.x, o.y + g * 15 * s, paint)
                }
            }
        }
    }
}

private fun DrawScope.crystal(s: Float, alpha: Float) {
    fun pt(x: Float, y: Float) = Offset((x - 9) * s, (y - 13) * s)
    val body = Path().apply {
        listOf(pt(9f, 1f), pt(17f, 9f), pt(13f, 25f), pt(5f, 25f), pt(1f, 9f)).forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
        close()
    }
    drawPath(body, Color(0xFF6BCCF5).copy(alpha = 0.75f * alpha))
    val line = Color.White.copy(alpha = 0.7f * alpha)
    drawLine(line, pt(9f, 1f), pt(9f, 25f), s); drawLine(line, pt(1f, 9f), pt(17f, 9f), s)
}

internal object CodeGlyphs {
    const val ALL = "ｱｲｳｴｵｶｷｸｹｺｻｼｽｾｿﾀﾁﾂﾃﾄﾅﾆﾇﾈﾉ0123456789"
    fun at(i: Int) = ALL[(i * 17 + 5) % ALL.length]
}
