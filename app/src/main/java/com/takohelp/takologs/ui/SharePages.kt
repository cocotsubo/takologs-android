package com.takohelp.takologs.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.core.tl

/** Ce qu'on partage : une story (360 × 640 points) et les pages A4 d'un PDF. */
class ShareDoc(val title: String, val story: SharePage.() -> Unit, val pages: List<SharePage.() -> Unit>)

/**
 * Page à partager dessinée ligne par ligne, toutes les mesures en points. La même fonction sert à l'aperçu, à l'image et au PDF
 * (où le texte reste du texte). `dry` : la page est seulement mesurée.
 */
class SharePage private constructor(private val d: DrawScope, private val m: TextMeasurer, val p: Palette, private val logo: ImageBitmap, val width: Float, val height: Float, val pdf: Boolean, private var dry: Boolean) {
    private val margin = if (pdf) 40f else 24f
    var y = margin
    private var left = margin
    private var right = width - margin
    val room: Float get() = right - left
    private val u = d.density

    private fun style(size: Float, weight: FontWeight, align: TextAlign, tracking: Float) =
        TextStyle(fontFamily = Josefin, fontWeight = weight, fontSize = (size * 1.06f).sp, lineHeight = (size * 1.22f).sp, textAlign = align, letterSpacing = (tracking / size).em)

    /** Écrit un texte à la hauteur courante et rend sa hauteur ; `y` ne bouge pas. */
    fun put(text: String, size: Float, color: Color = p.foreground, weight: FontWeight = FontWeight.Normal, lines: Int = Int.MAX_VALUE, x: Float = 0f, w: Float = room - x, align: TextAlign = TextAlign.Start, tracking: Float = 0f): Float {
        val px = (w * u).toInt().coerceAtLeast(1)
        val r = m.measure(text, style(size, weight, align, tracking), TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(minWidth = px, maxWidth = px), density = d)
        if (!dry) with(d) { drawText(r, color, Offset((left + x) * u, y * u)) }
        return r.size.height / u
    }
    fun text(text: String, size: Float, color: Color = p.foreground, weight: FontWeight = FontWeight.Normal, lines: Int = Int.MAX_VALUE, tracking: Float = 0f) { y += put(text, size, color, weight, lines, tracking = tracking) }
    /** Texte réduit jusqu'à tenir en largeur (« minimumScaleFactor »). */
    fun fitted(text: String, size: Float, min: Float, weight: FontWeight, x: Float = 0f, lines: Int = 1): Float {
        val px = ((room - x) * u).toInt().coerceAtLeast(1)
        var s = size
        while (s > min && m.measure(text, style(s, weight, TextAlign.Start, 0f), maxLines = lines, constraints = Constraints(maxWidth = px), density = d).hasVisualOverflow) s -= 1f
        return put(text, s, p.foreground, weight, lines, x)
    }

    fun gap(h: Float) { y += h }

    /** Emoji dans un rond de couleur. */
    fun badge(emoji: String, color: Color, box: Float, size: Float) {
        if (!dry) with(d) { drawCircle(color, box / 2 * u, Offset((left + box / 2) * u, (y + box / 2) * u)) }
        val r = m.measure(emoji, TextStyle(fontSize = size.sp), density = d)
        if (!dry) with(d) { drawText(r, topLeft = Offset((left + box / 2) * u - r.size.width / 2, (y + box / 2) * u - r.size.height / 2)) }
    }

    fun card(content: SharePage.() -> Unit) {
        val top = y
        val measuring = dry
        left += 16; right -= 16
        dry = true; y = top + 16; content()
        val bottom = y + 16
        dry = measuring
        if (!dry) with(d) {
            val at = Offset((left - 16) * u, top * u); val box = Size((room + 32) * u, (bottom - top) * u)
            drawRoundRect(Color.White.copy(alpha = if (p.isDark) 0.08f else 0.62f), at, box, CornerRadius(22 * u))
            drawRoundRect(Color.White.copy(alpha = 0.35f), at, box, CornerRadius(22 * u), style = Stroke(0.8f * u))
            y = top + 16; content()
        }
        left -= 16; right += 16
        y = bottom
    }

    /** Courbe : valeurs de 0 à 1, dégradé dessous. */
    fun curve(values: List<Double>, color: Color, h: Float) {
        if (!dry && values.size > 1) with(d) {
            translate(left * u, y * u) {
                val inner = CanvasDrawScope()
                inner.draw(this, layoutDirection, drawContext.canvas, Size(room * u, h * u)) {
                    val v = values.toDoubleArray()
                    drawPath(curvePath(v, true), Brush.verticalGradient(listOf(color.copy(alpha = 0.38f), color.copy(alpha = 0.03f))))
                    drawPath(curvePath(v, false), color, style = Stroke(2.4f * u, cap = StrokeCap.Round))
                }
            }
        }
        y += h
    }

    fun bar(h: Float, parts: List<Triple<Float, Float, Color>>) {
        if (!dry) with(d) {
            val box = RoundRect(Rect(Offset(left * u, y * u), Size(room * u, h * u)), CornerRadius(h / 2 * u))
            clipPath(Path().apply { addRoundRect(box) }) { parts.forEach { (a, b, c) -> drawRect(c, Offset((left + a * room) * u, y * u), Size((b - a) * room * u, h * u)) } }
        }
        y += h
    }

    /** Bas de page : ce qui précède la signature, puis l'icône et l'adresse du site. */
    fun footer(above: (SharePage.() -> Unit)? = null) {
        y = height - margin - 18f
        if (!dry) with(d) {
            clipPath(Path().apply { addRoundRect(RoundRect(Rect(Offset(left * u, y * u), Size(18 * u, 18 * u)), CornerRadius(4f * u))) }) {
                drawImage(logo, dstOffset = IntOffset((left * u).toInt(), (y * u).toInt()), dstSize = IntSize((18 * u).toInt(), (18 * u).toInt()))
            }
            val name = m.measure(buildAnnotatedString { append("Tako"); withStyle(SpanStyle(color = p.accent)) { append("Logs") } }, style(13.3f, FontWeight.Bold, TextAlign.Start, 0f), density = d)
            drawText(name, p.foreground, Offset((left + 23) * u, (y + 9) * u - name.size.height / 2f))
        }
        y += 3f; put("takologs.com", 11f, p.secondary, FontWeight.Bold, align = TextAlign.End)
        if (above != null) {
            val foot = height - margin - 18f
            val measuring = dry
            dry = true; y = 0f; above(); val h = y
            dry = measuring; y = foot - 10f - h; above()
        }
    }

    private fun ground() = with(d) {
        drawRect(p.background)
        fun blob(c: Color, size: Float, dx: Float, dy: Float) {
            val o = Offset((width / 2 + dx) * u, (height / 2 + dy) * u); val r = (size / 2 + 90) * u
            drawCircle(Brush.radialGradient(0f to c, 0.35f to c.copy(alpha = c.alpha * 0.82f), 0.7f to c.copy(alpha = c.alpha * 0.28f), 1f to c.copy(alpha = 0f), center = o, radius = r), r, o)
        }
        blob(p.blob1.copy(alpha = 0.55f), 420f, -140f, -240f); blob(p.blob2.copy(alpha = 0.45f), 380f, 160f, 120f); blob(p.blob3.copy(alpha = 0.35f), 300f, -60f, 320f)
    }

    /** Hauteur prise par un contenu, sans rien dessiner. */
    fun heightOf(content: SharePage.() -> Unit): Float { val was = dry; val at = y; dry = true; content(); val h = y - at; dry = was; y = at; return h }
    /** Place libre au-dessus du bas de page. */
    fun space(footer: Float): Float = height - margin - 18f - 10f - footer - y

    companion object {
        /** Dessine une page sur `canvas` ; `scale` = pixels par point. */
        fun draw(canvas: Canvas, scale: Float, m: TextMeasurer, p: Palette, logo: ImageBitmap, pdf: Boolean, content: SharePage.() -> Unit) {
            val w = if (pdf) 595f else 360f; val h = if (pdf) 842f else 640f
            CanvasDrawScope().draw(Density(scale), LayoutDirection.Ltr, canvas, Size(w * scale, h * scale)) {
                SharePage(this, m, p, logo, w, h, pdf, false).run { ground(); content() }
            }
        }

        val disclaimer get() = tl("Information de réduction des risques, pas un avis médical.", "Harm-reduction information, not medical advice.")
    }
}
