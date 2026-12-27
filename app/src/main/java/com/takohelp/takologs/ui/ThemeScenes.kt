package com.takohelp.takologs.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.takohelp.takologs.ui.PixelArt.pixels
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Décors des thèmes de la version 60, portés de l'app iOS (Core/ThemeScenes60.swift). Dessins originaux.

/** Même bruit pseudo-aléatoire que sur iOS : le décor est identique à chaque lancement. */
private fun h(i: Int, salt: Int): Double {
    var x = i.toULong() * 2_246_822_519u + salt.toULong() * 3_266_489_917u
    x = x xor (x shr 15); x *= 0x2c1b3c6du; x = x xor (x shr 12)
    return (x % 10_000u).toDouble() / 10_000
}
private fun hf(i: Int, salt: Int) = h(i, salt).toFloat()

/** Fond d'un thème : décor dessiné une seule fois dans une image, puis particules légères par-dessus. */
@Composable
fun ThemeScene(theme: FantasyTheme, reduceMotion: Boolean) {
    var t by remember { mutableDoubleStateOf(0.0) }
    val moving = theme == FantasyTheme.RETRO || theme == FantasyTheme.LEOPARD
    if (moving && !reduceMotion) LaunchedEffect(theme) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1e9 }
    }
    // Rétro 1 bit : le décor, un peu plus grand que l'écran, glisse lentement (aller-retour en 96 s).
    val (gw, gh) = if (theme == FantasyTheme.RETRO) 1.3f to 1.18f else 1f to 1f
    Box(
        Modifier.fillMaxSize().clipToBounds().drawWithCache {
            val big = Size(size.width * gw, size.height * gh)
            val image = ImageBitmap(max(1, big.width.roundToInt()), max(1, big.height.roundToInt()))
            CanvasDrawScope().draw(this, layoutDirection, Canvas(image), big) { scene(theme) }
            onDrawBehind {
                val k = if (gw > 1f) ((1 - cos(t / 48 * PI)) / 2).toFloat() else 0f
                val o = IntOffset(-((big.width - size.width) * k).roundToInt(), -((big.height - size.height) * k).roundToInt())
                drawImage(image, IntOffset.Zero, IntSize(image.width, image.height), o, filterQuality = FilterQuality.None)
            }
        },
    )
    if (moving) Canvas(Modifier.fillMaxSize()) { if (theme == FantasyTheme.RETRO) pixelIcons(t) else goldDust(t) }
}

private fun DrawScope.scene(theme: FantasyTheme) = when (theme) {
    FantasyTheme.RETRO -> retro()
    FantasyTheme.LEOPARD -> leopard()
    FantasyTheme.ENCYCLO -> encyclo()
    FantasyTheme.ARCHIVES -> archives()
    FantasyTheme.FUTUR -> futur()
}

/** Icônes pixel qui dérivent et étincelles qui clignotent. */
private fun DrawScope.pixelIcons(t: Double) {
    val px = 2.dpx(this).roundToInt().coerceAtLeast(1).toFloat()
    for (i in 0 until 10) {
        val life = 10.0
        val phase = t / life + h(i, 41)
        val n = floor(phase).toInt()
        val a = phase - n
        val x = (h(i + n * 31, 42) * size.width + sin(i.toDouble()) * a * 60 * density).toFloat()
        val y = (h(i + n * 31, 43) * size.height + cos(i * 1.7) * a * 60 * density).toFloat()
        pixels(PixelArt.icons[i], Offset(snap(x, px), snap(y, px)), px, (0.28 * min(1.0, 4 * a) * (1 - a)).toFloat())
    }
    for (i in 0 until 5) {
        val phase = t / 1.8 + h(i, 51)
        val n = floor(phase).toInt()
        val a = phase - n
        pixels(PixelArt.sparkle, Offset(snap(hf(i + n * 17, 52) * size.width, px), snap(hf(i + n * 17, 53) * size.height, px)), px, (0.75 * (1 - a)).toFloat())
    }
}
private fun snap(v: Float, px: Float) = floor(v / px) * px
private fun Int.dpx(d: DrawScope) = this * d.density

/** Poussière d'or du Léopard. */
private fun DrawScope.goldDust(t: Double) {
    for (i in 0 until 34) {
        val life = 5.0 + 3 * h(i, 61)
        val phase = t / life + h(i, 62)
        val n = floor(phase).toInt()
        val a = phase - n
        val x = (h(i + n * 37, 63) * size.width + sin(a * 5 + i) * 10 * density).toFloat()
        val y = (h(i + n * 37, 64) * size.height + a * 24 * density).toFloat()
        val alpha = (sin(a * PI) * 0.8).toFloat()
        val c = Offset(x, y)
        if (i % 4 == 0) {
            val r = 4.5f * density * (0.6f + 0.4f * hf(i, 65))
            drawPath(Path().apply {
                moveTo(x, y - r); quadraticTo(x, y, x + r, y); quadraticTo(x, y, x, y + r); quadraticTo(x, y, x - r, y); quadraticTo(x, y, x, y - r)
            }, Color(0xFFFFE7A0).copy(alpha = alpha))
        } else drawCircle(Color(0xFFF0C070).copy(alpha = alpha), (0.7f + hf(i, 66)) * density, c)
    }
}

private fun DrawScope.retro() {
    val w = size.width
    val hh = size.height
    val d = density
    drawRect(Color(0xFFDCDCDC))
    // Dégradé tramé : les niveaux de Bayer sont emboîtés, les bandes se cumulent proprement.
    val px = (2 * d).roundToInt().coerceAtLeast(1)
    for (b in 0 until 6) {
        val y0 = hh * (0.34f + 0.09f * b)
        drawRect(PixelArt.dither(1 + b, px, Color(0xFF525252)), Offset(0f, y0), Size(w, hh - y0))
    }
    for (i in 0 until 14) {
        val x = (i % 4 + 0.15f + hf(i, 3) * 0.6f) * w / 4
        val y = (i / 4 + 0.2f + hf(i, 7) * 0.5f) * hh * 0.11f
        pixels(PixelArt.icons[i % PixelArt.icons.size], Offset(x.roundToInt().toFloat(), y.roundToInt().toFloat()), (3 * d).roundToInt().toFloat(), 0.18f)
    }
    // Pavé numérique en perspective (touches blanches, flancs noirs, socle tramé).
    val key = min(w, 430 * d) * 0.135f
    val gap = key * 0.16f
    val step = key + gap
    val a = 0.62f
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER; textSize = key * 0.42f
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
        color = android.graphics.Color.argb((255 * a).toInt(), 0, 0, 0)
    }
    withTransform({ translate(w * 0.60f, hh * 0.78f); rotate(-22f, Offset.Zero); scale(1f, 0.64f, Offset.Zero) }) {
        val base = Offset(-2.3f * step, -2.3f * step)
        val side = Size(4.6f * step, 4.6f * step)
        val r = CornerRadius(key * 0.2f)
        drawRoundRect(Color.Black, base + Offset(0f, key * 0.22f), side, r, alpha = a)
        drawRoundRect(Color.White, base, side, r, alpha = a)
        drawRoundRect(PixelArt.dither(8, px, Color.Black), base, side, r, alpha = a)
        drawRoundRect(Color.Black, base, side, r, Stroke(3 * d), alpha = a)
        val labels = listOf("789−", "456+", "123=", "0·%↵")
        for (row in 0 until 4) for (c in 0 until 4) {
            val o = Offset(c * step - 2 * step + gap / 2, row * step - 2 * step + gap / 2)
            val k = Size(key, key)
            val kr = CornerRadius(key * 0.14f)
            drawRoundRect(Color.Black, o + Offset(0f, key * 0.18f), k, kr, alpha = a)
            drawRoundRect(Color.White, o, k, kr, Fill, alpha = a)
            drawRoundRect(Color.Black, o, k, kr, Stroke(2.5f * d), alpha = a)
            drawContext.canvas.nativeCanvas.drawText(labels[row][c].toString(), o.x + key / 2, o.y + key * 0.65f, paint)
        }
    }
    // Curseur géant qui « pointe » le pavé.
    pixels(PixelArt.cursor, Offset((w * 0.22f).roundToInt().toFloat(), (hh * 0.56f).roundToInt().toFloat()), (4 * d).roundToInt().toFloat(), 0.75f)
}

private fun DrawScope.leopard() {
    val w = size.width
    val hh = size.height
    drawRect(Brush.linearGradient(listOf(Color(0xFFA36A2C), Color(0xFF7A4A1C), Color(0xFF5A3412)), Offset.Zero, Offset(w, hh)))
    val cell = 78 * density
    for (r in 0 until (hh / cell).toInt() + 2) for (c in 0 until (w / cell).toInt() + 2) {
        val i = r * 97 + c
        val cx = (c + (if (r % 2 == 0) 0f else 0.5f) + (hf(i, 1) - 0.5f) * 0.5f) * cell
        val cy = (r + (hf(i, 2) - 0.5f) * 0.5f) * cell
        val rad = cell * (0.22f + 0.12f * hf(i, 3))
        if (h(i, 9) < 0.18) {
            drawOval(Color(0xFF160C04).copy(alpha = 0.85f), Offset(cx - rad * 0.35f, cy - rad * 0.3f), Size(rad * 0.7f, rad * 0.55f))
            continue
        }
        // Cœur plus foncé, puis anneau de 2 à 4 arcs épais et irréguliers (forme en « C » des rosettes).
        drawOval(Color(0xFF6A3A0E).copy(alpha = 0.75f), Offset(cx - rad * 0.8f, cy - rad * 0.7f), Size(rad * 1.6f, rad * 1.4f))
        val n = 2 + (h(i, 4) * 3).toInt()
        val rot = h(i, 6) * 360
        for (k in 0 until n) {
            val span = 360.0 / n
            drawArc(
                Color(0xFF120902).copy(alpha = 0.92f), (rot + k * span + span * 0.12).toFloat(), (span * (0.55 + 0.25 * h(i * 13 + k, 5))).toFloat(), false,
                Offset(cx - rad, cy - rad * 0.86f), Size(rad * 2, rad * 1.72f),
                style = Stroke(rad * (0.32f + 0.18f * hf(i * 5 + k, 8)), cap = StrokeCap.Round),
            )
        }
    }
    // Voile sombre pour la lisibilité.
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.40f), Color.Black.copy(alpha = 0.62f))))
}

private fun DrawScope.encyclo() {
    val w = size.width
    val hh = size.height
    val d = density
    val violet = Color(0xFF5A4FCF)
    drawRect(Color(0xFFF5F6FA))
    var x = 0f
    while (x <= w) { drawLine(violet.copy(alpha = 0.06f), Offset(x, 0f), Offset(x, hh), 0.5f * d); x += 24 * d }
    var y = 0f
    while (y <= hh) { drawLine(violet.copy(alpha = 0.06f), Offset(0f, y), Offset(w, y), 0.5f * d); y += 24 * d }
    // Quelques cycles (hexagones liés) en filigrane.
    for (m in 0 until 5) {
        val cx = hf(m, 11) * w
        val cy = (0.1f + 0.85f * hf(m, 12)) * hh
        val r = (26 + 18 * hf(m, 13)) * d
        val mol = Path()
        for (ring in 0 until 2) for (k in 0..6) {
            val ang = k / 6.0 * 2 * PI + PI / 6
            val px = cx + ring * r * 1.732f + cos(ang).toFloat() * r
            val py = cy + sin(ang).toFloat() * r
            if (k == 0) mol.moveTo(px, py) else mol.lineTo(px, py)
        }
        val sx = cx + r * 1.732f * 1.5f
        val sy = cy - r * 0.5f
        mol.moveTo(sx, sy); mol.lineTo(sx + r * 0.87f, sy - r * 0.5f); mol.lineTo(sx + r * 1.73f, sy)
        drawPath(mol, violet.copy(alpha = 0.10f), style = Stroke(2 * d))
    }
    drawRect(Brush.horizontalGradient(listOf(violet, Color(0xFF2FA4D8))), Offset.Zero, Size(w, 3 * d))
}

private fun DrawScope.archives() {
    val w = size.width
    val hh = size.height
    val d = density
    drawRect(Brush.verticalGradient(listOf(Color(0xFF1D170F), Color(0xFF120E08))))
    var y = 120 * d
    while (y <= hh) { drawLine(Color(0xFFD9B26F).copy(alpha = 0.05f), Offset(0f, y), Offset(w, y), 0.7f * d); y += 30 * d }
    drawLine(Color(0xFFA0452E).copy(alpha = 0.18f), Offset(34 * d, 0f), Offset(34 * d, hh), d)
    for (i in 0 until 420) {
        val o = Offset(hf(i, 21) * w, hf(i, 22) * hh)
        val l = (4 + 10 * hf(i, 23)) * d
        val a = h(i, 24) * PI
        drawLine(Color(0xFFE8D3A8).copy(alpha = 0.035f), o, o + Offset(cos(a).toFloat() * l, sin(a).toFloat() * l), 0.6f * d)
    }
    // Taches d'encre et pliure.
    for (i in 0 until 6) {
        val r = (30 + 70 * hf(i, 31)) * d
        val c = Offset(hf(i, 32) * w, hf(i, 33) * hh)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF3A2C18).copy(alpha = 0.35f), Color.Transparent), c, r), r, c)
    }
    drawLine(Color.Black.copy(alpha = 0.25f), Offset(0f, hh / 2), Offset(w, hh / 2), 1.2f * d)
    val outer = max(w, hh) * 0.75f
    drawRect(Brush.radialGradient(0f to Color.Transparent, min(w, hh) * 0.35f / outer to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f), center = Offset(w / 2, hh * 0.45f), radius = outer))
}

private fun DrawScope.futur() {
    val w = size.width
    val hh = size.height
    val d = density
    val glow = Color(0xFF7FE7FF)
    drawRect(Color(0xFF030509))
    drawRect(Brush.radialGradient(listOf(glow.copy(alpha = 0.10f), Color.Transparent), Offset(w / 2, -hh * 0.05f), hh * 0.55f))
    val horizon = hh * 0.74f
    val fade = Brush.verticalGradient(listOf(glow.copy(alpha = 0.22f), glow.copy(alpha = 0.04f)), horizon, hh)
    clipRect(0f, horizon, w, hh) {
        for (i in -12..12) drawLine(fade, Offset(w / 2 + i * w * 0.02f, horizon), Offset(w / 2 + i * w * 0.22f, hh), 0.6f * d)
        var y = horizon
        var step = 3 * d
        while (y < hh) { drawLine(fade, Offset(0f, y), Offset(w, y), 0.6f * d); y += step; step *= 1.35f }
    }
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, glow.copy(alpha = 0.55f), Color.Transparent)), Offset(0f, horizon - d / 2), Size(w, d))
}
