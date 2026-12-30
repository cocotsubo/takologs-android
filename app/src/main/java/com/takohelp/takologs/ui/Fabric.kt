package com.takohelp.takologs.ui

import android.graphics.BlurMaskFilter
import android.graphics.Matrix
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.R
import com.takohelp.takologs.TakoApp
import kotlin.math.max
import kotlin.math.min

// Matières des thèmes : cuir surpiqué, carbone, métal brossé, toile, velours, tricot, charbon ardent, papier, plastique…
// Un thème qui a la sienne n'utilise pas le Liquid Glass : ses boutons, champs et barres sont taillés dedans, et ses cartes aussi si `cards`.

/** Textures raccordables, posées en transparence sur le dégradé du thème : la même image sert à toutes les teintes. */
enum class Texture(@DrawableRes private val res: Int, private val zoom: Float = 1f) {
    LEATHER(R.drawable.tex_leather), CARBON(R.drawable.tex_carbon, 0.5f), METAL(R.drawable.tex_metal), LINEN(R.drawable.tex_linen),
    VELVET(R.drawable.tex_velvet), EMBER(R.drawable.tex_ember), KNIT(R.drawable.tex_knit);

    private val image by lazy { ImageBitmap.imageResource(TakoApp.instance.resources, res) }

    /** Motif répété. 360 pixels couvrent 120 dp : le grain garde la même taille sur tous les écrans. */
    fun brush(density: Float): Brush {
        val shader = ImageShader(image, TileMode.Repeated, TileMode.Repeated)
        shader.setLocalMatrix(Matrix().apply { (density / 3 * zoom).let { setScale(it, it) } })
        return ShaderBrush(shader)
    }
}

@Immutable
class Fabric(
    /** Dégradé de haut en bas. */
    val top: Color, val bottom: Color,
    val texture: Texture? = null, val grain: Float = 1f,
    /** Couleur de la texture, quand elle n'est pas noire et blanche (fissures du charbon). */
    val ink: Color? = null,
    val edge: Color = Color.Transparent, val edgeWidth: Dp = 0.8.dp,
    val stitch: Color? = null,
    /** Arrondi maximal : une fenêtre de 1984 n'a pas de capsules. */
    val corner: Dp = 1000.dp,
    val shade: Float = 0.5f,
    /** Ombre nette et décalée des vieilles interfaces, au lieu d'une ombre douce. */
    val hard: Boolean = false,
    /** Lumière qui déborde autour (néons, braises). */
    val glow: Color? = null,
    /** Reflet brillant sur la moitié haute. */
    val gloss: Float = 0f,
    /** Relief : arête claire en haut, creux sombre pour les champs. */
    val bevel: Float = 1f,
    /** Couleur des barres, des boutons et des champs quand elle diffère de celle des cartes. */
    val bar: Color? = null, val control: Color? = null, val field: Color? = null,
    /** Vrai : les cartes aussi. Faux : elles gardent leur propre matière. */
    val cards: Boolean = false,
)

private fun c(hex: Long) = Color(hex)

private val blackLeather = Fabric(c(0xFF34302D), c(0xFF161412), Texture.LEATHER, stitch = c(0x99E6DFD3), shade = 0.6f, cards = true)
private val brownLeather = Fabric(c(0xFF80451F), c(0xFF542910), Texture.LEATHER, stitch = c(0xBFF3D9A8), shade = 0.45f, cards = true)
private val carbon = Fabric(c(0xFF2B2F30), c(0xFF121515), Texture.CARBON, edge = c(0x734FD6D6), shade = 0.6f, cards = true)
private val racing = Fabric(c(0xFF43141A), c(0xFF1D0609), Texture.CARBON, stitch = c(0xB3FFCF26), shade = 0.5f)
private val gold = Fabric(c(0xFF5E4A22), c(0xFF2A1E0B), Texture.METAL, edge = c(0x99F0D487), shade = 0.5f)
private val steel = Fabric(c(0xFF38442F), c(0xFF171F12), Texture.METAL, edge = c(0x73A6CF4A), shade = 0.5f)
private val christmas = Fabric(c(0xFF5A151C), c(0xFF33090F), Texture.KNIT, stitch = c(0x99FFE9C9), shade = 0.5f)
private val woolDark = Fabric(c(0xFF27405E), c(0xFF14243A), Texture.KNIT, stitch = c(0x80DDF0FF), shade = 0.45f)
private val woolLight = Fabric(c(0xFFFFFFFF), c(0xFFDCEBFA), Texture.KNIT, grain = 0.24f, edge = c(0x336FA3D2), stitch = c(0xB37FB2DE), shade = 0.14f)
private val halloween = Fabric(c(0xFF3D1660), c(0xFF1D0830), Texture.VELVET, stitch = c(0xCCFF8A2A), shade = 0.55f)
private val loveDark = Fabric(c(0xFF55213A), c(0xFF311020), Texture.VELVET, stitch = c(0x99FFB3CB), shade = 0.45f)
private val loveLight = Fabric(c(0xFFFFEAF1), c(0xFFFFCCDC), Texture.VELVET, grain = 0.45f, edge = c(0x40E0457B), stitch = c(0x99E0457B), shade = 0.14f)
private val leopard = Fabric(c(0xFF50341A), c(0xFF29190B), Texture.VELVET, stitch = c(0x99F0C070), shade = 0.5f)
private val hemp = Fabric(c(0xFF3C4D26), c(0xFF1F2C13), Texture.LINEN, stitch = c(0x999BE15D), shade = 0.45f)
private val linen = Fabric(c(0xFFFFFCF5), c(0xFFF0E4CD), Texture.LINEN, grain = 0.42f, edge = c(0x40A27843), stitch = c(0xA6C29A62), shade = 0.14f)
private val coal = Fabric(c(0xFF301A13), c(0xFF150905), Texture.EMBER, grain = 0.45f, ink = c(0xFFFF6A1F), edge = c(0x66FF7A2F), glow = c(0x40FF5A14), shade = 0.4f)
private val book = Fabric(c(0xFF32281A), c(0xFF1C150C), Texture.LINEN, grain = 0.55f, edge = c(0xBF8A7046), edgeWidth = 1.dp, corner = 8.dp, shade = 0.45f)
private val neonTube = Fabric(c(0xF2150C35), c(0xF20A0720), edge = c(0xF23FF3FF), edgeWidth = 1.4.dp, glow = c(0x8CFF3EC8), shade = 0f, bevel = 0f)
private val cyberTube = Fabric(c(0xF21A0A2C), c(0xF20A0214), edge = c(0xF2FF2BD6), edgeWidth = 1.4.dp, corner = 6.dp, glow = c(0x7300F0FF), shade = 0f, bevel = 0f)
private val terminal = Fabric(c(0xF2041A0C), c(0xF2010702), edge = c(0xB33DFF7C), edgeWidth = 1.dp, corner = 4.dp, glow = c(0x333DFF7C), shade = 0f, bevel = 0f)
private val inkDark = Fabric(Color.Black, Color.Black, edge = Color.White, edgeWidth = 1.5.dp, corner = 14.dp, shade = 0f, bevel = 0f)
private val inkLight = Fabric(Color.White, Color.White, edge = Color.Black, edgeWidth = 1.5.dp, corner = 14.dp, shade = 0f, bevel = 0f)
private val oled = Fabric(c(0xFF0B0B0B), Color.Black, edge = c(0x4DFFFFFF), edgeWidth = 1.dp, shade = 0f, bevel = 0f)
private val plastic = Fabric(Color.White, c(0xFFD9DEE3), edge = c(0xFF8F99A4), edgeWidth = 1.dp, corner = 9.dp, shade = 0.22f, gloss = 0.75f, bevel = 0.4f)
private val systemDark = Fabric(c(0xFF2C2C2E), c(0xFF2C2C2E), corner = 12.dp, shade = 0f, bevel = 0f, bar = c(0xFF1C1C1E))
private val systemLight = Fabric(c(0xFFE6E6EB), c(0xFFE6E6EB), edge = c(0x14000000), edgeWidth = 0.5.dp, corner = 12.dp, shade = 0f, bevel = 0f, bar = Color.White)
private val pixel = Fabric(Color.White, Color.White, edge = Color.Black, edgeWidth = 2.dp, corner = 5.dp, shade = 1f, hard = true, bevel = 0f)
private val paper = Fabric(Color.White, c(0xFFF3F4FA), edge = c(0xFFC9CDDF), edgeWidth = 1.dp, corner = 10.dp, shade = 0.12f, bevel = 0f)
private val outline = Fabric(c(0xE60A121A), c(0xE6050A0F), edge = c(0x8C7FE7FF), edgeWidth = 0.8.dp, shade = 0.3f, bevel = 0f)

/** Matière d'un thème, ou `null` s'il est en Liquid Glass. */
internal fun fabricOf(theme: String, dark: Boolean): Fabric? = when (theme) {
    "cuirnoir" -> blackLeather
    "hermes" -> brownLeather
    "developpeur" -> carbon
    "bolide" -> racing
    "gold" -> gold
    "breakingbad" -> steel
    "noel" -> christmas
    "neige" -> if (dark) woolDark else woolLight
    "halloween" -> halloween
    "amour" -> if (dark) loveDark else loveLight
    "leopard" -> leopard
    "weed" -> hemp
    "sable" -> linen
    "feu" -> coal
    "archives" -> book
    "neon" -> neonTube
    "cyberpunk" -> cyberTube
    "matrix" -> terminal
    "minimal" -> if (dark) inkDark else inkLight
    "oled" -> oled
    "skeuo" -> plastic
    "ios" -> if (dark) systemDark else systemLight
    "retro" -> pixel
    "encyclo" -> paper
    "futur" -> outline
    else -> null
}

/** Taille des points d'une couture : fine sur une puce, large sur une carte. */
private fun Density.stitchOf(height: Float, sunk: Boolean): Triple<Float, Float, FloatArray> {
    val small = height < 40.dp.toPx()
    val inset = (if (small) 2.6.dp else 3.8.dp).toPx()
    val width = (if (small) 0.9.dp else 1.2.dp).toPx()
    return Triple(inset, width, if (small) floatArrayOf(3.6.dp.toPx(), 2.8.dp.toPx()) else floatArrayOf(6.dp.toPx(), if (sunk) 5.dp.toPx() else 4.dp.toPx()))
}

/**
 * Pose la matière derrière le contenu et découpe celui-ci à la forme. `radius` au-delà de la moitié donne une capsule ;
 * `shape` remplace le rectangle arrondi (bulles de discussion), sans couture.
 */
fun Modifier.fabric(f: Fabric, p: Palette, radius: Dp, tint: Color? = null, kind: GlassKind = GlassKind.CARD, shape: Shape? = null): Modifier = drawWithCache {
    val r = min(minOf(radius, f.corner).toPx(), size.minDimension / 2)
    val path = when (val o = shape?.createOutline(size, layoutDirection, this)) {
        is Outline.Generic -> o.path
        is Outline.Rounded -> Path().apply { addRoundRect(o.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(o.rect) }
        null -> Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(r))) }
    }
    val full = kind == GlassKind.PROMINENT
    val sunk = kind == GlassKind.FIELD
    val dark = p.isDark
    // Bouton plein : la même matière, teinte dans l'accent.
    val dye = (tint ?: p.accent).copy(alpha = 1f)
    var top = f.top; var bottom = f.bottom
    if (full) { top = if (f.texture == null && f.gloss == 0f) dye else lerp(dye, Color.White, 0.12f); bottom = if (f.texture == null && f.gloss == 0f) dye else lerp(dye, Color.Black, 0.20f) }
    else if (kind == GlassKind.CONTROL && f.bevel > 0f && dark) { top = lerp(top, Color.White, 0.07f); bottom = lerp(bottom, Color.White, 0.045f) }
    else if (sunk && f.texture != null) { top = lerp(top, Color.Black, if (dark) 0.46f else 0.05f); bottom = lerp(bottom, Color.Black, if (dark) 0.22f else 0f) }
    when (kind) { GlassKind.BAR -> f.bar; GlassKind.CONTROL -> f.control; GlassKind.FIELD -> f.field; else -> null }?.let { top = it; bottom = it }
    val fill = Brush.verticalGradient(listOf(top, bottom))
    // Une couleur pleine reçue comme teinte est ramenée à une teinte légère.
    val wash = if (full) null else tint?.let { if (it.alpha > 0.95f) it.copy(alpha = 0.20f) else it.copy(alpha = it.alpha * 0.75f) }
    val weave = f.texture?.brush(density)
    val filter = f.ink?.let { ColorFilter.tint(if (full) Color.White else it, BlendMode.SrcIn) }
    val h = min(size.height * 0.5f, 22.dp.toPx())
    val light = Brush.verticalGradient(listOf(Color.White.copy(alpha = (if (dark) 0.075f else 0.35f) * f.bevel), Color.Transparent), 0f, h)
    val hollow = if (sunk && f.bevel > 0f) Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (dark) 0.42f else 0.13f), Color.Transparent), 0f, min(size.height, 9.dp.toPx())) else null
    val rim = if (f.bevel <= 0f) null else if (sunk) Brush.verticalGradient(0f to Color.Black.copy(alpha = if (dark) 0.55f else 0.16f), 0.5f to Color.Transparent, 1f to Color.White.copy(alpha = if (dark) 0.16f else 0.9f))
    else Brush.verticalGradient(0f to Color.White.copy(alpha = (if (dark) 0.26f else 0.95f) * f.bevel), 0.42f to Color.White.copy(alpha = 0.03f), 1f to Color.Black.copy(alpha = (if (dark) 0.45f else 0.10f) * f.bevel))
    val shine = if (f.gloss > 0f) Brush.verticalGradient(listOf(Color.White.copy(alpha = f.gloss), Color.White.copy(alpha = f.gloss * 0.25f)), 0f, size.height / 2) else null
    val (inset, thread, dash) = stitchOf(size.height, sunk)
    val sewn = if (shape == null) f.stitch else null
    // Sur un bouton plein, un fil sombre ou clair selon la teinte.
    val yarn = if (sewn == null) null else if (full) (if (dye.luminance() > 0.22f) Color.Black.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.55f)) else if (sunk) sewn.copy(alpha = sewn.alpha * 0.55f) else sewn
    val seam = Stroke(thread, pathEffect = PathEffect.dashPathEffect(dash))
    val line = Stroke(f.edgeWidth.toPx())
    onDrawWithContent {
        if (shape == null) fabricShadow(f, r, kind, p)
        clipPath(path) {
            drawRect(fill)
            if (wash != null) drawRect(wash)
            if (weave != null) drawRect(weave, alpha = (if (full) 0.75f else if (sunk) 0.6f else 1f) * f.grain, colorFilter = filter)
            if (f.bevel > 0f && !sunk) drawRect(light, size = Size(size.width, h))
            if (hollow != null) drawRect(hollow)
            if (shine != null) drawRect(shine, size = Size(size.width, size.height / 2))
            this@onDrawWithContent.drawContent()
        }
        if (shape != null) { if (f.edge.alpha > 0f) drawPath(path, f.edge, style = line) else if (f.stitch != null) drawPath(path, f.stitch.copy(alpha = f.stitch.alpha * 0.45f), style = line); return@onDrawWithContent }
        fun ring(brush: Brush, width: Float, at: Float = 0f) { val i = at + width / 2; drawRoundRect(brush, Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(max(0f, r - i)), style = Stroke(width)) }
        if (rim != null) ring(rim, 0.9f * density)
        if (f.edge.alpha > 0f) { val i = line.width / 2; drawRoundRect(f.edge, Offset(i, i), Size(size.width - line.width, size.height - line.width), CornerRadius(max(0f, r - i)), style = line) }
        if (yarn != null && size.minDimension > 4 * inset) drawRoundRect(yarn, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), CornerRadius(max(0f, r - inset)), style = seam)
    }
}

private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

/** Ombre portée, et lueur des matières lumineuses. Un champ creusé n'en a pas. */
private fun DrawScope.fabricShadow(f: Fabric, r: Float, kind: GlassKind, p: Palette) {
    if (kind == GlassKind.FIELD && f.glow == null) return
    val bar = kind == GlassKind.BAR
    drawIntoCanvas { canvas ->
        if (f.hard) {
            val d = 2.5.dp.toPx()
            paint.maskFilter = null; paint.color = Color.Black.toArgb()
            canvas.nativeCanvas.drawRoundRect(d, d, size.width + d, size.height + d, r, r, paint)
            return@drawIntoCanvas
        }
        if (Build.VERSION.SDK_INT < 28) return@drawIntoCanvas
        if (f.shade > 0f) {
            val dy = (if (bar) 5.dp else if (kind == GlassKind.CARD) 3.dp else 1.5.dp).toPx()
            paint.maskFilter = BlurMaskFilter((if (bar) 12.dp else if (kind == GlassKind.CARD) 7.dp else 3.5.dp).toPx(), BlurMaskFilter.Blur.NORMAL)
            paint.color = Color.Black.copy(alpha = f.shade * (if (bar) 1.1f else 0.85f).coerceAtMost(1f)).toArgb()
            canvas.nativeCanvas.drawRoundRect(0f, dy, size.width, size.height + dy, r, r, paint)
        }
        if (f.glow != null) {
            val tint = if (kind == GlassKind.PROMINENT) p.accent.copy(alpha = f.glow.alpha) else f.glow
            paint.maskFilter = BlurMaskFilter((if (bar) 10.dp else 6.dp).toPx(), BlurMaskFilter.Blur.NORMAL)
            paint.color = tint.toArgb()
            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, paint)
        }
    }
}

/**
 * Fond d'une feuille, d'une fenêtre ou d'un menu : la matière du thème, un peu plus sourde que sur les cartes posées dessus.
 * La couture suit le bord ; celle d'une feuille reste ouverte en bas (`open`).
 */
internal fun Modifier.fabricGround(p: Palette, radius: Dp, open: Boolean = false, seam: Boolean = true): Modifier {
    val f = p.fabric?.takeIf { it.texture != null } ?: return this
    return drawWithCache {
        val r = radius.toPx()
        val far = if (open) size.height + 60.dp.toPx() else size.height
        val fill = Brush.verticalGradient(listOf(lerp(f.top, p.background, 0.25f), lerp(f.bottom, p.background, 0.35f)))
        val weave = f.texture!!.brush(density)
        val filter = f.ink?.let { ColorFilter.tint(it, BlendMode.SrcIn) }
        val i = 6.dp.toPx()
        val line = Stroke(1.1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
        val rim = Brush.verticalGradient(0f to Color.White.copy(alpha = (if (p.isDark) 0.22f else 0.8f) * f.bevel), 1f to Color.Transparent, endY = r * 1.5f)
        onDrawBehind {
            drawRect(fill)
            drawRect(weave, alpha = 0.8f * f.grain, colorFilter = filter)
            drawRoundRect(rim, Offset(density / 2, density / 2), Size(size.width - density, far - density), CornerRadius(r), style = Stroke(density))
            if (seam && f.stitch != null) drawRoundRect(f.stitch.copy(alpha = f.stitch.alpha * 0.8f), Offset(i, i), Size(size.width - 2 * i, far - 2 * i), CornerRadius(max(0f, r - i)), line)
        }
    }
}

/** Marge qui garde le contenu d'une carte loin de sa couture. */
internal fun Modifier.seamPadding(f: Fabric): Modifier = if (f.stitch != null) padding(5.dp) else this
