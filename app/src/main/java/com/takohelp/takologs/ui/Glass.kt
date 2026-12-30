package com.takohelp.takologs.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.core.tl
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

// Liquid Glass pour Android.
//
// Le fond de l'app est enregistré dans un calque à chaque image. Le verre redessine ce calque à sa place, flouté,
// déformé sur les bords comme une lentille (Android 13 et plus), puis ajoute voile teinté, reflet et liseré.
//  - cartes : elles regardent le fond seul, flouté une fois pour toutes à basse résolution (coût constant, même en longue liste) ;
//  - barres et boutons flottants : ils regardent le fond et le contenu qui défile dessous, chacun avec son propre calque.
// Un élément ne regarde jamais un calque qui le contient (boucle infinie).

/** LIQUID : flou et lentille (Android 13+). FROSTED : flou seul (Android 12). PAINTED : dégradés, sans flou. */
enum class GlassQuality { LIQUID, FROSTED, PAINTED }

fun glassQuality(ctx: Context, compat: String): GlassQuality {
    val lowRam = (ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    return when {
        compat == "on" || Build.VERSION.SDK_INT < 31 || (compat != "off" && lowRam) -> GlassQuality.PAINTED
        Build.VERSION.SDK_INT < 33 -> GlassQuality.FROSTED
        else -> GlassQuality.LIQUID
    }
}

/** Un calque que le verre peut regarder au travers, et sa position à l'écran. */
@Stable
class GlassSource(internal val layer: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassSource(): GlassSource { val l = rememberGraphicsLayer(); return remember(l) { GlassSource(l) } }

/** Enregistre ce contenu pour le verre posé au-dessus de lui. */
fun Modifier.glassSource(source: GlassSource): Modifier = onGloballyPositioned { source.origin = it.positionInRoot() }.drawWithContent {
    source.layer.record { this@drawWithContent.drawContent() }
    drawLayer(source.layer)
}

private const val SMALL = 0.25f

@Stable
class GlassScene(val quality: GlassQuality, internal val raw: GlassSource, internal val frosted: GraphicsLayer)

val LocalGlass = staticCompositionLocalOf<GlassScene?> { null }
/** Calques posés sur le fond (contenu qui défile) que regarde le verre des barres. */
val LocalGlassContent = staticCompositionLocalOf<List<GlassSource>> { emptyList() }
/** Vrai à l'intérieur d'une carte : un verre posé sur du verre n'ajoute que son voile et son liseré. */
val LocalOnGlass = staticCompositionLocalOf { false }

/** Racine : dessine le fond, l'enregistre, et prépare sa version floutée pour les cartes. */
@Composable
fun GlassHost(quality: GlassQuality, background: @Composable () -> Unit, content: @Composable () -> Unit) {
    val raw = rememberGlassSource()
    val small = rememberGraphicsLayer()
    val frosted = rememberGraphicsLayer()
    val scene = remember(quality, raw, frosted) { GlassScene(quality, raw, frosted) }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.matchParentSize().onGloballyPositioned { raw.origin = it.positionInRoot() }.drawWithContent {
                raw.layer.record { this@drawWithContent.drawContent() }
                drawLayer(raw.layer)
                if (quality == GlassQuality.PAINTED) return@drawWithContent
                // Un quart de la taille : le flou coûte seize fois moins et l'agrandissement ne se voit pas.
                val s = IntSize(max(1, ceil(size.width * SMALL).toInt()), max(1, ceil(size.height * SMALL).toInt()))
                val r = 9.dp.toPx() * SMALL
                small.renderEffect = BlurEffect(r, r, TileMode.Clamp)
                small.record(s) { scale(SMALL, SMALL, Offset.Zero) { drawLayer(raw.layer) } }
                frosted.compositingStrategy = CompositingStrategy.Offscreen
                frosted.colorFilter = vibrant
                frosted.record(s) { drawLayer(small) }
            },
        ) { background() }
        CompositionLocalProvider(LocalGlass provides scene) { content() }
    }
}

/** Peint le fond de l'app derrière ce contenu, à la bonne place : une page ou un écran posé dessus devient opaque. */
@Composable
fun Modifier.appGround(active: Boolean = true): Modifier {
    val scene = LocalGlass.current
    val ground = LocalPalette.current.background
    var at by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { at = it.positionInRoot() }.drawBehind {
        if (!active) return@drawBehind
        drawRect(ground)
        if (scene != null) clipRect { translate(-at.x, -at.y) { drawLayer(scene.raw.layer) } }
    }
}

// ---------------------------------------------------------------- Réglages du verre

/** Usage de la surface : carte, bouton posé sur une page, barre flottante, bouton teinté plein, champ de saisie (creusé dans la matière des thèmes qui en ont une). */
enum class GlassKind { CARD, CONTROL, BAR, PROMINENT, FIELD }

/** Blanc légèrement teinté par une couleur, comme le voile du verre d'iOS (mesuré sur les captures de l'app). */
private fun tintedWhite(c: Color, k: Float): Color {
    val m = max(c.red, max(c.green, c.blue)).coerceAtLeast(0.2f)
    return lerp(Color.White, Color(c.red / m, c.green / m, c.blue / m), k)
}

private class Veil(val color: Color, val top: Color)

private fun veil(p: Palette, tint: Color?, kind: GlassKind, onGlass: Boolean): Veil {
    if (kind == GlassKind.PROMINENT) return Veil((tint ?: p.accent).copy(alpha = 0.97f), Color.White.copy(alpha = if (p.isDark) 0.10f else 0.04f))
    val light = Color.White.copy(alpha = if (p.isDark) 0.07f else if (kind == GlassKind.CARD) 0.22f else 0.32f)
    if (tint != null) {
        // Une teinte se pose sur le verre avec sa propre force (0,18 = légère, 0,85 = pleine) ; une couleur opaque est ramenée à une teinte.
        val a = if (tint.alpha > 0.95f) 0.20f else (tint.alpha * 1.1f).coerceAtMost(0.96f)
        val white = Color.White.copy(alpha = if (p.isDark) 0.11f else if (kind == GlassKind.BAR) 0.55f else 0.27f)
        return Veil(tint.copy(alpha = a).compositeOver(white), light.copy(alpha = light.alpha * (1 - a)))
    }
    // Force de la teinte réglée dans Mon TakoLogs : 0,35 par défaut, comme sur iPhone.
    val strength = (0.08f + 0.3f * p.glassTint) * p.glassTint / 0.0647f
    val base = tintedWhite(p.accent.copy(alpha = 1f), ((if (p.isDark) 0.08f else 0.10f) + (if (p.isDark) 0.10f else 0.14f) * strength).coerceAtMost(0.8f))
    val a = when {
        p.isDark -> when (kind) { GlassKind.CARD -> 0.17f; GlassKind.BAR -> 0.20f; else -> 0.18f } * (if (onGlass) 0.75f else 1f)
        onGlass -> 0.40f
        kind == GlassKind.BAR -> 0.68f
        // Mesuré sur l'iPhone : la carte n'éclaircit le fond que de quelques points, le liseré fait le reste.
        kind == GlassKind.CARD -> 0.32f
        else -> 0.42f
    }
    // Verre transparent : le fond passe presque tel quel, le liseré fait le reste.
    return if (p.clearGlass && !onGlass) Veil(base.copy(alpha = a * 0.35f), light.copy(alpha = light.alpha * 0.5f)) else Veil(base.copy(alpha = a), light)
}

/** Flou de fond, déformation des bords et couleurs ravivées, en un seul passage. */
internal const val LENS = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float depth;
uniform float amount;
uniform float vibrance;

float sd(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}
half4 main(float2 at) {
    float2 b = size * 0.5;
    float2 p = at - b;
    float inside = -sd(p, b, radius);
    float2 to = at;
    float2 split = float2(0.0);
    if (inside < depth) {
        float x = clamp(1.0 - inside / depth, 0.0, 1.0);
        float k = 1.0 - sqrt(max(0.0, 1.0 - x * x));
        float2 q = abs(p) - b + radius;
        float2 n = (max(q.x, q.y) > 0.0) ? normalize(max(q, float2(0.0)) + 0.0001) : ((q.x > q.y) ? float2(1.0, 0.0) : float2(0.0, 1.0));
        n *= sign(p);
        to = at - n * k * amount;
        split = n * k * amount * 0.06;
    }
    half4 c = content.eval(to);
    if (inside < depth) { c.r = content.eval(to - split).r; c.b = content.eval(to + split).b; }
    float l = dot(c.rgb, half3(0.2126, 0.7152, 0.0722));
    c.rgb = clamp(mix(half3(l), c.rgb, vibrance), 0.0, 1.0);
    return c;
}
"""

@RequiresApi(33)
internal object LiquidEffect {
    /** Remplaçable par les tests : le moteur de rendu de Robolectric ne connaît que l'ancienne écriture `sample(content, …)`. */
    internal var source = LENS

    /** Vide si le pilote du téléphone refuse le shader : le verre reste alors simplement flouté. */
    fun create(size: Size, radius: Float, depth: Float, amount: Float, blur: Float): RenderEffect? = runCatching { build(size, radius, depth, amount, blur) }.getOrNull()

    private fun build(size: Size, radius: Float, depth: Float, amount: Float, blur: Float): RenderEffect {
        val s = RuntimeShader(source)
        s.setFloatUniform("size", size.width, size.height)
        s.setFloatUniform("radius", radius)
        s.setFloatUniform("depth", depth)
        s.setFloatUniform("amount", amount)
        s.setFloatUniform("vibrance", 1.35f)
        val lens = RenderEffect.createRuntimeShaderEffect(s, "content")
        return if (blur <= 0f) lens else RenderEffect.createChainEffect(lens, RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP))
    }
}

// ---------------------------------------------------------------- Modificateur

/** Pose du verre derrière le contenu et découpe celui-ci à la forme. `radius` au-delà de la moitié donne une capsule. */
fun Modifier.liquidGlass(p: Palette, radius: Dp, tint: Color? = null, kind: GlassKind = GlassKind.CARD): Modifier = this then GlassElement(p, radius, tint, kind)

private data class GlassElement(val p: Palette, val radius: Dp, val tint: Color?, val kind: GlassKind) : ModifierNodeElement<GlassNode>() {
    override fun create() = GlassNode(p, radius, tint, kind)
    override fun update(node: GlassNode) = node.set(p, radius, tint, kind)
    override fun InspectorInfo.inspectableProperties() { name = "liquidGlass" }
}

private const val GLASS_KEY = "TakoGlass"

private class GlassNode(var p: Palette, var radius: Dp, var tint: Color?, var kind: GlassKind) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode, CompositionLocalConsumerModifierNode, TraversableNode {
    override val traverseKey: Any get() = GLASS_KEY
    /** Position à l'écran. Les cartes ne redessinent pas quand elle change : seul leur calque de fond glisse. */
    private var pos = Offset.Zero
    private var livePos by mutableStateOf(Offset.Zero)
    private var back: GraphicsLayer? = null
    private var backFor: Any? = null
    private var nested: Boolean? = null
    private val path = Path()

    fun set(p: Palette, radius: Dp, tint: Color?, kind: GlassKind) { this.p = p; this.radius = radius; this.tint = tint; if (this.kind != kind) release(); this.kind = kind }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        pos = coordinates.positionInRoot()
        if (kind == GlassKind.BAR) livePos = pos else (backFor as? GlassScene)?.let { slide(it) }
    }
    override fun onDetach() { release(); nested = null }
    private fun release() { back?.let { requireGraphicsContext().releaseGraphicsLayer(it) }; back = null; backFor = null }
    private fun layer() = back ?: requireGraphicsContext().createGraphicsLayer().also { back = it }

    /** Verre posé dans un autre verre : inutile de reflouter le fond. */
    private fun inside() = nested ?: run { var n = false; traverseAncestors(GLASS_KEY) { n = true; false }; nested = n; n }

    override fun ContentDrawScope.draw() {
        val scene = currentValueOf(LocalGlass)
        val onGlass = kind != GlassKind.BAR && (currentValueOf(LocalOnGlass) || inside())
        val r = min(radius.toPx(), min(size.width, size.height) / 2)
        path.rewind(); path.addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(r)))
        glassShadow(path, r, p, kind, onGlass)
        val blurred = kind != GlassKind.PROMINENT && !onGlass && scene != null && scene.quality != GlassQuality.PAINTED
        clipPath(path) {
            when {
                blurred && kind == GlassKind.BAR -> live(scene!!, r)
                blurred -> { frosted(scene!!); drawLayer(layer()) }
                kind == GlassKind.BAR -> drawRect(p.panel.copy(alpha = 0.90f))
            }
            if (p.surface == Surface.AERO && kind == GlassKind.CARD) aeroVeil(p, tint) else if (blurred || onGlass || kind == GlassKind.PROMINENT || kind == GlassKind.BAR) glassVeil(p, tint, kind, onGlass) else paintedVeil(p, tint)
            this@draw.drawContent()
        }
        if (p.surface == Surface.AERO && kind == GlassKind.CARD) aeroRim(r) else glassRim(r, p, kind)
    }

    /** Fond flouté partagé : enregistré une fois, puis simplement décalé quand la carte bouge. */
    private fun DrawScope.frosted(scene: GlassScene) {
        if (backFor !== scene) {
            backFor = scene
            layer().record(scene.raw.layer.size) { scale(1 / SMALL, 1 / SMALL, Offset.Zero) { drawLayer(scene.frosted) } }
        }
        slide(scene)
    }
    private fun slide(scene: GlassScene) = layer().run { val o = pos - scene.raw.origin; translationX = -o.x; translationY = -o.y }

    /** Verre vivant : fond et contenu qui défile, flou léger et bords en lentille. */
    private fun DrawScope.live(scene: GlassScene, r: Float) {
        val layer = layer()
        val key = Triple(size, r, scene.quality)
        if (backFor != key) {
            backFor = key
            val blur = 2.6.dp.toPx()
            val lens = if (Build.VERSION.SDK_INT >= 33 && scene.quality == GlassQuality.LIQUID) {
                val depth = min(18.dp.toPx(), min(size.width, size.height) / 2)
                LiquidEffect.create(size, r, depth, depth * 1.5f, blur)?.asComposeRenderEffect()
            } else null
            layer.renderEffect = lens ?: BlurEffect(blur * 2, blur * 2, TileMode.Clamp)
        }
        val at = livePos
        val sources = currentValueOf(LocalGlassContent)
        layer.record(IntSize(max(1, size.width.toInt()), max(1, size.height.toInt()))) {
            for (s in listOf(scene.raw) + sources) { val o = at - s.origin; translate(-o.x, -o.y) { drawLayer(s.layer) } }
        }
        drawLayer(layer)
    }
}

private val shadowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

internal fun DrawScope.glassShadow(path: Path, r: Float, p: Palette, kind: GlassKind, onGlass: Boolean) {
    if (Build.VERSION.SDK_INT < 28 || (onGlass && kind != GlassKind.PROMINENT)) return
    val blur = (if (kind == GlassKind.BAR) 14.dp else 9.dp).toPx()
    val dy = (if (kind == GlassKind.BAR) 5.dp else 3.dp).toPx()
    val a = when { p.isDark -> 0.26f; kind == GlassKind.BAR -> 0.13f; else -> 0.075f }
    // L'ombre reste autour du verre : elle n'assombrit pas ce qu'on voit au travers.
    clipPath(path, ClipOp.Difference) {
        drawIntoCanvas { c ->
            shadowPaint.color = android.graphics.Color.argb((a * 255).toInt(), 0, 0, 0)
            shadowPaint.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
            c.nativeCanvas.drawRoundRect(0f, dy, size.width, size.height + dy, r, r, shadowPaint)
        }
    }
}

internal fun DrawScope.glassVeil(p: Palette, tint: Color?, kind: GlassKind, onGlass: Boolean) {
    val v = veil(p, tint, kind, onGlass)
    drawRect(v.color)
    // Lumière qui entre par le haut.
    val h = min(size.height * 0.5f, 26.dp.toPx())
    drawRect(Brush.verticalGradient(listOf(v.top, v.top.copy(alpha = 0f)), 0f, h), size = Size(size.width, h))
}

/** Verre « peint » (appareils modestes, mode compatibilité) : dégradés seuls, comme sur iOS. */
private fun DrawScope.paintedVeil(p: Palette, tint: Color?) {
    val hi = if (p.isDark) 0.13f else 0.72f
    val lo = if (p.isDark) 0.05f else 0.46f
    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = hi), Color.White.copy(alpha = lo))))
    drawRect((tint ?: p.accent).copy(alpha = if (tint != null) min(tint.alpha, 0.3f) * 0.7f else if (p.isDark) 0.06f else 0.05f))
}

/** Aero Glass (Windows 7) : verre bleuté, reflet brillant sur la moitié haute. */
private fun DrawScope.aeroVeil(p: Palette, tint: Color?) {
    val a = if (p.isDark) 0.30f else 0.45f
    drawRect(Color.White.copy(alpha = if (p.isDark) 0.10f else 0.35f))
    drawRect(Brush.verticalGradient(listOf(Color(0xFF9FD8FF).copy(alpha = a), Color(0xFF2A7FD4).copy(alpha = if (p.isDark) 0.30f else 0.22f))))
    if (tint != null) drawRect(tint.copy(alpha = 0.15f))
    drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.55f), 0.24f to Color.White.copy(alpha = 0.08f), 0.48f to Color.Transparent))
}
private fun DrawScope.aeroRim(r: Float) {
    val d = density
    drawRoundRect(Color.White.copy(alpha = 0.75f), Offset(1.5f * d, 1.5f * d), Size(size.width - 3 * d, size.height - 3 * d), CornerRadius(max(0f, r - 1.5f * d)), style = Stroke(d))
    drawRoundRect(Color(0xFF0B2A4A).copy(alpha = 0.55f), Offset(d / 2, d / 2), Size(size.width - d, size.height - d), CornerRadius(max(0f, r - d / 2)), style = Stroke(d))
}

/** Liseré : filet sombre à peine visible, puis arête lumineuse en haut à gauche et en bas à droite. */
internal fun DrawScope.glassRim(r: Float, p: Palette, kind: GlassKind) {
    fun ring(inset: Float, width: Float, brush: Brush, alpha: Float = 1f) {
        val i = inset + width / 2
        drawRoundRect(brush, Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(max(0f, r - i)), alpha, Stroke(width))
    }
    val d = density
    val end = Offset(size.width, size.height)
    if (p.isDark) {
        ring(0f, 0.9f * d, Brush.linearGradient(0f to Color.White.copy(alpha = 0.40f), 0.35f to Color.White.copy(alpha = 0.10f), 0.65f to Color.White.copy(alpha = 0.08f), 1f to Color.White.copy(alpha = 0.26f), start = Offset.Zero, end = end))
    } else {
        val edge = lerp(p.foreground, p.accent, 0.5f)
        val a = if (kind == GlassKind.PROMINENT) 0.10f else 0.40f
        ring(0f, 0.6f * d, Brush.verticalGradient(listOf(edge.copy(alpha = a * 0.55f), edge.copy(alpha = a))))
        ring(0.6f * d, 0.9f * d, Brush.linearGradient(0f to Color.White.copy(alpha = 0.95f), 0.4f to Color.White.copy(alpha = 0.20f), 0.7f to Color.White.copy(alpha = 0.12f), 1f to Color.White.copy(alpha = 0.70f), start = Offset.Zero, end = end), if (kind == GlassKind.PROMINENT) 0.45f else 1f)
    }
}

// ---------------------------------------------------------------- Toucher

/** Le verre gonfle légèrement sous le doigt, comme sur iOS (à la place de l'onde grise d'Android). */
@Composable
fun Modifier.pressScale(source: MutableInteractionSource, to: Float = 1.035f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) to else 1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "press")
    return graphicsLayer { scaleX = s; scaleY = s }.drawWithContent {
        drawContent()
        val glow = ((s - 1f) / (to - 1f)).coerceIn(0f, 1f)
        if (glow > 0.01f) drawRoundRect(Color.White.copy(alpha = 0.10f * glow), cornerRadius = CornerRadius(min(size.height / 2, 24.dp.toPx())))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.glassClickable(enabled: Boolean = true, role: Role? = Role.Button, label: String? = null, scale: Float = 1.02f, onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val m = pressScale(source, scale)
    return if (onLongClick == null) m.clickable(source, null, enabled, label, role, onClick)
    else m.combinedClickable(source, null, enabled, label, role, tl("Plus d’options", "More options"), onLongClick, null, onClick = onClick)
}

private val vibrant = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.3f) })
