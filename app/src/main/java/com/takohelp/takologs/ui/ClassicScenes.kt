package com.takohelp.takologs.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// Décors des thèmes 51.x, portés un pour un de l'app iOS (Core/ThemeEffects.swift). Dessins originaux.
// Les tailles fixes d'iOS sont en points : elles sont multipliées par la densité.

private fun c(hex: Long, a: Float = 1f) = Color(0xFF000000 or hex).copy(alpha = a)
private fun DrawScope.sky(vararg stops: Pair<Float, Color>, bottom: Float = size.height) =
    drawRect(Brush.verticalGradient(colorStops = stops, startY = 0f, endY = bottom))
private fun poly(p: List<Offset>) = Path().apply { p.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }; close() }

internal fun DrawScope.classicScene(s: Scene) = when (s) {
    Scene.SUNSET -> sunset()
    Scene.GOLD -> gold()
    Scene.DESERT -> desert()
    Scene.CODE -> code()
    Scene.PRIDE -> pride()
    Scene.SPACE -> space()
    Scene.SNOWFIELD -> snowfield()
    Scene.PSY -> psy()
    Scene.WEED -> weed()
    Scene.CYBER -> cyber()
    Scene.LEATHER -> leather(c(0x6B3A1C), c(0x2A160A), 0.35f, 0.8f, 5000, 41, 0.16f, 0.05f, c(0xF3D9A8, 0.4f))
    Scene.BLACK_LEATHER -> leather(c(0x34302D), c(0x0B0A09), 0.3f, 0.85f, 5200, 61, 0.35f, 0.045f, c(0xE6DFD3, 0.35f))
    Scene.PINSTRIPE -> pinstripe()
    Scene.DRANK -> drank()
    Scene.AERO -> aero()
    Scene.DUNES -> dunes()
    Scene.FIRE -> fire()
    Scene.RACING -> racing()
    Scene.DUSK -> dusk()
    Scene.BLISS -> bliss()
    else -> Unit
}

private fun DrawScope.sunset() {
    val w = size.width; val h = size.height
    sky(0f to c(0x1B0B3A, .75f), .45f to c(0x6B1F78, .55f), .72f to c(0xE0447F, .55f), .90f to c(0xFF9A4D, .60f), 1f to c(0x2A0D3F))
    val r = w * .30f
    val o = Offset(w * .5f, h * .76f)
    val sun = Brush.verticalGradient(listOf(c(0xFFD36B), c(0xFF5F94)), o.y - r, o.y + r)
    clipPath(Path().apply { addOval(Rect(o, r)) }) {
        val band = r * 2 / 14
        for (i in 0 until 14) {
            val gap = if (i < 6) 0f else (i - 5) * 1.1f * density
            drawRect(sun, Offset(o.x - r, o.y - r + i * band), Size(r * 2, max(band - gap, density) + .5f), .55f)
        }
    }
    drawRect(c(0x1D0A33, .85f), Offset(0f, h * .86f), Size(w, h * .14f))
    for (i in 0 until 9) {
        val lw = w * (.38f - i * .03f)
        drawRect(c(0xFF8FAE, .45f), Offset(w * .5f - lw / 2, h * .87f + i * h * .012f), Size(lw, 1.4f * density))
    }
    palm(Offset(w * .10f, h), h * .40f, w * .08f)
    palm(Offset(w * .92f, h), h * .32f, -w * .07f)
    palm(Offset(w * .80f, h), h * .22f, w * .04f)
}

private fun DrawScope.palm(base: Offset, height: Float, lean: Float) {
    val ink = c(0x12061F, .92f)
    val top = Offset(base.x + lean, base.y - height)
    drawPath(Path().apply { moveTo(base.x, base.y); quadraticTo(base.x - lean * .2f, base.y - height * .55f, top.x, top.y) }, ink,
        style = Stroke(max(4 * density, height * .022f), cap = StrokeCap.Round))
    val len = height * .34f
    var a = -200.0
    while (a <= 20.0) {
        val rad = a * PI / 180
        val cs = cos(rad).toFloat(); val sn = sin(rad).toFloat()
        val tip = Offset(top.x + cs * len, top.y + sn * len * .62f + len * .28f)
        val mid = Offset(top.x + cs * len * .55f, top.y + sn * len * .75f - len * .10f)
        drawPath(Path().apply { moveTo(top.x, top.y); quadraticTo(mid.x, mid.y, tip.x, tip.y); quadraticTo(mid.x, mid.y + len * .20f, top.x, top.y); close() }, ink)
        a += 27.5
    }
}

private fun DrawScope.gold() {
    val w = size.width; val h = size.height
    for ((x, width, o) in listOf(Triple(.10f, .16f, .16f), Triple(.42f, .07f, .10f), Triple(.70f, .24f, .14f))) {
        val x0 = w * x; val bw = w * width; val slant = h * .30f
        drawPath(poly(listOf(Offset(x0 + slant, 0f), Offset(x0 + slant + bw, 0f), Offset(x0 - slant + bw, h), Offset(x0 - slant, h))),
            Brush.horizontalGradient(listOf(Color.Transparent, c(0xF4D27A, o), Color.Transparent), x0, x0 + bw))
    }
    // Éventails art déco.
    val r = w / 4
    var row = 0
    var y = h
    while (y > h * .62f) {
        var x = if (row % 2 == 0) 0f else r
        val a = .16f * ((y - h * .55f) / (h * .45f))
        while (x <= w + r) {
            for (k in 1..4) { val rr = r * k / 4; drawArc(c(0xE9C05A, a), 180f, 180f, false, Offset(x - rr, y - rr), Size(rr * 2, rr * 2), style = Stroke(density)) }
            x += r * 2
        }
        y -= r * .5f; row++
    }
}

private fun DrawScope.desert() {
    val w = size.width; val h = size.height
    sky(0f to c(0x16301A, .7f), .6f to c(0x5C6B1E, .45f), .84f to c(0xC79A2A, .55f), 1f to c(0x3A2A10))
    fun mesa(color: Color, vararg p: Pair<Float, Float>) =
        drawPath(poly(listOf(Offset(0f, h), *p.map { Offset(w * it.first, h * it.second) }.toTypedArray(), Offset(w, h))), color)
    mesa(c(0x6B4A1C, .65f), 0f to .84f, .10f to .84f, .14f to .77f, .34f to .77f, .39f to .85f, .60f to .86f, .66f to .80f, .86f to .80f, .91f to .86f, 1f to .86f)
    mesa(c(0x2C1E0B, .9f), 0f to .91f, .22f to .89f, .46f to .93f, .72f to .90f, 1f to .93f)
    // Cases du tableau périodique.
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    fun cell(sym: String, num: String, name: String, x: Float, y: Float, o: Float) {
        val side = w * .21f
        val at = Offset(w * x, h * y)
        val ink = c(0xB9DC6A, o)
        drawRect(c(0x1D5230, o), at, Size(side, side))
        drawRect(ink, at, Size(side, side), style = Stroke(1.5f * density))
        paint.color = ink.toArgb()
        fun text(t: String, dx: Float, dy: Float, s: Float) { paint.textSize = side * s; drawContext.canvas.nativeCanvas.drawText(t, at.x + side * dx, at.y + side * dy + paint.textSize * .36f, paint) }
        text(sym, .5f, .52f, .46f); text(num, .84f, .14f, .15f); text(name, .5f, .88f, .11f)
    }
    cell("Br", "35", "Brome", .08f, .13f, .30f)
    cell("Ba", "56", "Baryum", .70f, .40f, .26f)
}

private fun DrawScope.code() {
    val step = 19 * density; val line = 16 * density
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE; textSize = 13 * density }
    for (col in 0..(size.width / step).toInt()) {
        val length = 8 + (rnd(col, 1) * 22).toInt()
        val start = rndf(col, 2) * size.height - 120 * density
        for (i in 0 until length) {
            paint.color = c(0x3DFF7C, .03f + .24f * i / length).toArgb()
            val g = CodeGlyphs.ALL[(rnd(col * 97 + i, 3) * CodeGlyphs.ALL.length).toInt() % CodeGlyphs.ALL.length]
            drawContext.canvas.nativeCanvas.drawText(g.toString(), col * step + step / 2, start + i * line, paint)
        }
    }
}

private fun DrawScope.pride() {
    val cols = listOf(0xE40303L, 0xFF8C00L, 0xFFED00L, 0x008026L, 0x004DFFL, 0x750787L)
    val band = size.height * .5f / cols.size
    cols.forEachIndexed { i, hex ->
        val y = size.height * .55f + i * band
        val d = 20 * density
        drawPath(Path().apply { moveTo(-d, y + size.height * .08f); quadraticTo(size.width * .5f, y - size.height * .12f, size.width + d, y - size.height * .06f) },
            c(hex, .22f), style = Stroke(band + density))
    }
}

private fun DrawScope.space() {
    val w = size.width; val h = size.height
    sky(0f to c(0x02030C), .5f to c(0x0B1030, .8f), 1f to c(0x1D2B64, .6f))
    for (i in 0 until 160) drawCircle(Color.White, (.3f + rndf(i, 13) * .9f) * density, Offset(rndf(i, 11) * w, rndf(i, 12) * h), .25f + rndf(i, 14) * .6f)
    // Planète avec anneau.
    val pr = w * .16f
    val pc = Offset(w * .78f, h * .16f)
    drawCircle(Brush.linearGradient(listOf(c(0xF6C27A), c(0xA0522D)), pc - Offset(pr, pr), pc + Offset(pr, pr)), pr, pc)
    rotate(-.35f * 180 / PI.toFloat(), pc) { drawOval(c(0xF6E2B8, .7f), Offset(pc.x - pr * 1.8f, pc.y - pr * .35f), Size(pr * 3.6f, pr * .7f), style = Stroke(3 * density)) }
    // Horizon de la Terre en bas.
    val er = w * 1.4f
    val ec = Offset(w / 2, h * .9f + er)
    drawCircle(Brush.radialGradient(0f to c(0x2F7FD8, .75f), .8f to c(0x2F7FD8, .75f), 1f to c(0x0B2A5A, .9f), center = ec, radius = er), er, ec)
    drawCircle(c(0x8FD0FF, .6f), er, ec, style = Stroke(3 * density))
}

private fun DrawScope.snowfield() {
    val w = size.width; val h = size.height
    fun hill(y0: Float, amp: Float, color: Color, salt: Int) =
        drawPath(poly(listOf(Offset(0f, h), *(0..6).map { Offset(w * it / 6, h * (y0 + amp * (rndf(it, salt) - .5f))) }.toTypedArray(), Offset(w, h))), color)
    hill(.78f, .08f, c(0xCFE6FB, .7f), 21)
    hill(.86f, .05f, Color.White.copy(alpha = .9f), 22)
    for ((x, sc) in listOf(.12f to 1f, .2f to .7f, .84f to .9f)) {
        val bx = w * x; val by = h * .86f; val th = h * .12f * sc
        drawPath(poly(listOf(Offset(bx, by - th), Offset(bx + th * .32f, by), Offset(bx - th * .32f, by))), c(0x2E5D7A, .55f))
    }
}

private fun DrawScope.psy() {
    val cols = listOf(0xFF3CACL, 0x784BA0L, 0x2B86C5L, 0x00F5A0L, 0xF9F871L, 0xFF8C42L)
    val o = Offset(size.width * .5f, size.height * .42f)
    val maxR = max(size.width, size.height) * .9f
    var r = maxR
    var i = 0
    while (r > 8 * density) {
        drawOval(c(cols[i % cols.size], .13f), Offset(o.x - r, o.y - r * .85f), Size(r * 2, r * 1.7f))
        r -= maxR / 22; i++
    }
}

private fun DrawScope.weed() {
    // Feuilles à 7 folioles en filigrane.
    listOf(Triple(.15f, .22f, 1f), Triple(.85f, .5f, 1.3f), Triple(.3f, .85f, 1.1f), Triple(.75f, .12f, .7f)).forEachIndexed { i, (x, y, sc) ->
        val len = size.width * .18f * sc
        for (k in 0 until 7) withTransform({
            translate(size.width * x, size.height * y)
            rotate((i * .7f - .6f + (k - 3) * .42f) * 180 / PI.toFloat(), Offset.Zero)
        }) {
            val fl = len * (1 - abs(k - 3) * .18f)
            drawPath(Path().apply { moveTo(0f, 0f); quadraticTo(fl * .22f, -fl * .5f, 0f, -fl); quadraticTo(-fl * .22f, -fl * .5f, 0f, 0f) }, c(0x9BE15D, .10f))
        }
    }
}

private fun DrawScope.cyber() {
    val w = size.width; val h = size.height; val horizon = h * .72f; val d = density
    sky(0f to c(0x07010F), .5f to c(0x2A0A4A, .8f), 1f to c(0xFF2BD6, .25f), bottom = horizon)
    var x = 0f
    var i = 0
    while (x < w) {
        val bw = w * (.05f + rndf(i, 31) * .07f); val bh = h * (.08f + rndf(i, 32) * .22f)
        val top = horizon - bh
        drawRect(c(0x0D0420, .95f), Offset(x, top), Size(bw, bh))
        for (j in 0 until (bh / (14 * d)).toInt()) if (rnd(i * 13 + j, 33) > .55)
            drawRect(c(if (rnd(j, i) > .5) 0x00F0FF else 0xFF2BD6, .45f), Offset(x + 3 * d, top + j * 14 * d + 4 * d), Size(max(1f, bw - 6 * d), 2 * d))
        x += bw + 2 * d; i++
    }
    drawRect(c(0x05010F), Offset(0f, horizon), Size(w, h - horizon))
    for (k in 0..12) { val t = k / 12f; val y = horizon + (h - horizon) * t * t; drawLine(c(0xFF2BD6, .4f), Offset(0f, y), Offset(w, y), d) }
    for (k in -8..18) drawLine(c(0x00F0FF, .3f), Offset(w / 2, horizon), Offset(k * w / 10, h), d)
}

private fun DrawScope.leather(center: Color, edge: Color, cy: Float, r: Float, grains: Int, salt: Int, dark: Float, light: Float, stitch: Color) {
    val d = density
    drawRect(Brush.radialGradient(listOf(center, edge), Offset(size.width / 2, size.height * cy), size.height * r))
    for (i in 0 until grains) {
        val s = (1 + rndf(i, salt + 2) * 2.5f) * d
        drawOval(if (rnd(i, salt + 3) > .5) Color.Black.copy(alpha = dark) else Color.White.copy(alpha = light), Offset(rndf(i, salt) * size.width, rndf(i, salt + 1) * size.height), Size(s, s * .8f))
    }
    // Surpiqûre sur le pourtour.
    drawRoundRect(stitch, Offset(5 * d, 5 * d), Size(size.width - 10 * d, size.height - 10 * d), CornerRadius(50 * d),
        Stroke(1.5f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8 * d, 6 * d))))
}

/** Fond rayé vertical des listes groupées d'iOS 6. */
private fun DrawScope.pinstripe() {
    drawRect(c(0xCBD2D8))
    var x = 0f
    while (x < size.width) { drawRect(c(0xC5CCD4), Offset(x, 0f), Size(3 * density, size.height)); x += 7 * density }
}

private fun DrawScope.drank() {
    val w = size.width; val h = size.height; val d = density
    sky(0f to c(0x12061F), .5f to c(0x2A0A4A), 1f to c(0x4B1380))
    fun wave(k: Int, y0: Float, amp: Float, color: Color) = drawPath(poly(listOf(Offset(0f, h),
        *(0..40).map { Offset(w * it / 40, h * (y0 + amp * sin(it / 40f * PI.toFloat() * 3 + k))) }.toTypedArray(), Offset(w, h))), color)
    wave(0, .70f, .025f, c(0x7A2FD1, .55f)); wave(1, .78f, .03f, c(0x9B4DFF, .5f)); wave(2, .86f, .02f, c(0x5A1A9A, .8f))
    // Gobelet stylisé.
    val cw = w * .34f; val ch = h * .3f; val cx = w * .72f; val cy = h * .22f
    val cup = poly(listOf(Offset(cx - cw / 2, cy), Offset(cx + cw / 2, cy), Offset(cx + cw * .36f, cy + ch), Offset(cx - cw * .36f, cy + ch)))
    drawPath(cup, Color.White.copy(alpha = .06f)); drawPath(cup, c(0xD9B8FF, .22f), style = Stroke(2 * d))
    drawPath(poly(listOf(Offset(cx - cw * .44f, cy + ch * .35f), Offset(cx + cw * .44f, cy + ch * .35f), Offset(cx + cw * .36f, cy + ch), Offset(cx - cw * .36f, cy + ch))), c(0x9B4DFF, .22f))
    for (i in 0 until 26) { val r = (2 + rndf(i, 3) * 7) * d; drawCircle(c(0xE2C8FF, .18f), r, Offset(w * rndf(i, 1) + r, h * (.35f + .6f * rndf(i, 2)) + r), style = Stroke(d)) }
}

private fun DrawScope.aero() {
    val w = size.width; val h = size.height
    sky(0f to c(0x6FB6EC), .5f to c(0xA5DAF8), 1f to c(0xE4F5FF))
    Offset(w * .6f, h * .25f + w * .45f).let { drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .45f), Color.White.copy(alpha = 0f)), it, w * .45f), w * .45f, it) }
    listOf(Triple(.55f, 0x7FE0C8L, .35f), Triple(.62f, 0xB6F0FFL, .30f), Triple(.70f, 0x4FD18BL, .25f)).forEachIndexed { k, (y0, hex, o) ->
        val path = Path().apply { moveTo(-w * .1f, h * (y0 + .08f)); cubicTo(w * .3f, h * (y0 - .15f + .03f * k), w * .65f, h * (y0 + .12f), w * 1.1f, h * (y0 - .12f)) }
        drawPath(path, c(hex, o), style = Stroke(h * .03f, cap = StrokeCap.Round))
        drawPath(path, Color.White.copy(alpha = o * .8f), style = Stroke(1.5f * density, cap = StrokeCap.Round))
    }
}

private fun DrawScope.dunes() {
    val w = size.width; val h = size.height
    sky(0f to c(0xFFFDF8), 1f to c(0xFBF3E6))
    for ((y0, amp, hex) in listOf(Triple(.78f, .05f, 0xEFDFC4L), Triple(.85f, .04f, 0xE6CFA9L), Triple(.92f, .03f, 0xD9BD90L)))
        drawPath(Path().apply {
            moveTo(0f, h); lineTo(0f, h * y0)
            cubicTo(w * .35f, h * (y0 - amp * 2), w * .6f, h * (y0 + amp), w, h * (y0 - amp * .5f)); lineTo(w, h); close()
        }, c(hex, .7f))
    drawCircle(c(0xF3DCB4, .55f), w * .1f, Offset(w * .78f, h * .08f + w * .1f))
}

private fun DrawScope.fire() {
    val w = size.width; val h = size.height
    sky(0f to c(0x140603), .55f to c(0x2A0904), .85f to c(0x7A1A05), 1f to c(0xC23A0A))
    listOf(Triple(0xFF3D00L, .55f, .26f), Triple(0xFF7A1FL, .55f, .19f), Triple(0xFFC04DL, .6f, .11f)).forEachIndexed { layer, (hex, o, hgt) ->
        val n = 14
        val valley = h * (1 - hgt * .35f)
        drawPath(Path().apply {
            moveTo(0f, h); lineTo(0f, valley)
            for (i in 1..n) quadraticTo(w * i / n - w / n / 2, h * (1 - hgt * (.55f + .45f * rndf(i, layer + 7))), w * i / n, valley)
            lineTo(w, h); close()
        }, c(hex, o))
    }
}

private fun DrawScope.racing() {
    val w = size.width; val h = size.height
    drawRect(Brush.linearGradient(listOf(c(0x3A0008), c(0x8E0A17), c(0x2A0306)), Offset.Zero, Offset(w, h)))
    for (i in 0 until 38) {
        val y = rndf(i, 71) * h * .85f; val len = (.2f + rndf(i, 72) * .5f) * w; val x = rndf(i, 73) * w
        drawLine(Color.White.copy(alpha = .05f + rndf(i, 74) * .08f), Offset(x, y), Offset(x + len, y - len * .08f), (1 + rndf(i, 75) * 2) * density)
    }
    fun bolt(at: Offset, k: Float, a: Float) {
        val pts = listOf(0f to 0f, .45f to 0f, .25f to .42f, .62f to .42f, .05f to 1.1f, .22f to .55f, -.12f to .55f).map { at + Offset(it.first * k, it.second * k) }
        drawPath(poly(pts), Brush.linearGradient(listOf(c(0xFFF07A), c(0xFF9A00)), pts[0], pts[4]), a)
    }
    bolt(Offset(w * .68f, h * .12f), w * .42f, .2f)
    bolt(Offset(w * .06f, h * .46f), w * .26f, .12f)
    // Damier d'arrivée.
    val cell = max(14 * density, w / 14)
    for (r in 0 until 3) for (k in 0..(w / cell).toInt())
        drawRect(if ((r + k) % 2 == 0) Color.White.copy(alpha = .16f) else Color.Black.copy(alpha = .35f), Offset(k * cell, h - cell * (3 - r)), Size(cell, cell))
}

private fun DrawScope.dusk() {
    val w = size.width; val h = size.height; val horizon = h * .68f; val d = density
    drawRect(Brush.verticalGradient(0f to c(0x1D1446), .35f to c(0x5B2A7A), .65f to c(0xD4506B), .88f to c(0xFF9A4D), 1f to c(0xFFD27A), startY = 0f, endY = horizon), Offset.Zero, Size(w, horizon))
    val r = w * .26f
    val o = Offset(w / 2, horizon)
    drawCircle(Brush.radialGradient(0f to c(0xFFD27A, .55f), .33f to c(0xFFD27A, .55f), 1f to c(0xFFD27A, 0f), center = o, radius = r * 1.8f), r * 1.8f, o)
    drawCircle(Brush.verticalGradient(listOf(c(0xFFF1B0), c(0xFF8A3D)), horizon - r, horizon), r, o)
    for (i in 0 until 7) {
        val cw = w * (.3f + rndf(i, 82) * .5f)
        drawRoundRect(c(0xFFB3A0, .18f), Offset(rndf(i, 83) * w - cw / 3, horizon * (.25f + rndf(i, 81) * .6f)), Size(cw, (5 + rndf(i, 84) * 6) * d), CornerRadius(6 * d))
    }
    drawRect(Brush.verticalGradient(listOf(c(0x5A2A5E), c(0x1D0F2E)), horizon, h), Offset(0f, horizon), Size(w, h - horizon))
    for (i in 0 until 26) {
        val spread = r * (.5f + i * .05f)
        drawRoundRect(c(0xFFC070, .55f - i * .018f), Offset(w / 2 - spread / 2 + (rndf(i, 85) - .5f) * 20 * d, horizon + 6 * d + i * (h - horizon) / 26),
            Size(spread * (.4f + rndf(i, 86) * .6f), 2.5f * d), CornerRadius(1.2f * d))
    }
    drawRect(Brush.verticalGradient(listOf(c(0x1D0F2E, 0f), c(0x1D0F2E, .55f)), h * .55f, h), Offset(0f, h * .55f), Size(w, h * .45f))
}

private fun DrawScope.bliss() {
    val w = size.width; val h = size.height
    sky(0f to c(0x2A6FDB), .5f to c(0x5AA9FF), 1f to c(0xB9DCFF), bottom = h * .7f)
    for (i in 0 until 9) {
        val cx = rndf(i, 91) * w; val cy = h * (.08f + rndf(i, 92) * .38f); val cw = w * (.18f + rndf(i, 93) * .25f)
        for (k in 0 until 4) {
            val ch = cw * (.32f + rndf(i * 7 + k, 94) * .2f)
            drawOval(Color.White.copy(alpha = .55f), Offset(cx + (k - 1.5f) * cw * .28f - cw * .25f, cy - ch / 2 - (if (k == 1 || k == 2) ch * .25f else 0f)), Size(cw * .5f, ch))
        }
    }
    drawPath(Path().apply { moveTo(0f, h * .70f); cubicTo(w * .35f, h * .58f, w * .7f, h * .70f, w, h * .62f); lineTo(w, h); lineTo(0f, h); close() },
        Brush.verticalGradient(listOf(c(0x4F9A3A), c(0x2F6B22)), h * .6f, h))
    val hill = Path().apply { moveTo(0f, h * .80f); cubicTo(w * .3f, h * .62f, w * .62f, h * .64f, w, h * .74f); lineTo(w, h); lineTo(0f, h); close() }
    drawPath(hill, Brush.linearGradient(listOf(c(0x8FD14F), c(0x4F9A2A), c(0x2E6A1A)), Offset(w * .3f, h * .66f), Offset(w * .5f, h)))
    drawPath(hill, Brush.radialGradient(listOf(Color.White.copy(alpha = .22f), Color.White.copy(alpha = 0f)), Offset(w * .45f, h * .68f), w * .5f))
}
