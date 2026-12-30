package com.takohelp.takologs.ui

import android.content.Context
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.TakoApp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

// Thème « Android » : l'interface d'Android 17 et 18. Couleurs dynamiques du fond d'écran, vrais composants Material 3 Expressive,
// police du système, barre d'onglets flottante dont seul l'onglet ouvert montre son nom.

/** Couleurs du fond d'écran (Android 12 et plus), sinon tons calculés à partir d'une seule couleur. */
fun androidColors(context: Context, accent: Color?, dark: Boolean): ColorScheme {
    if (accent == null && Build.VERSION.SDK_INT >= 31) runCatching { return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context) }
    return tonalScheme(accent ?: Color(0xFF2E6B3A), dark)
}

fun androidPalette(accent: Color?, dark: Boolean): Palette {
    val c = androidColors(TakoApp.instance, accent, dark)
    return Palette(
        accent = c.primary, foreground = c.onSurface, secondary = c.onSurfaceVariant, background = c.surface, card = c.surfaceContainerHigh,
        blob1 = c.primaryContainer.copy(alpha = if (dark) 0.55f else 0.75f), blob2 = c.tertiaryContainer.copy(alpha = if (dark) 0.50f else 0.75f),
        blob3 = c.secondaryContainer.copy(alpha = if (dark) 0.50f else 0.70f),
        good = if (dark) Color(0xFF7BD99A) else Color(0xFF1E6B3E), warn = if (dark) Color(0xFFF2C15A) else Color(0xFF7A5200), danger = c.error,
        isDark = dark, surface = Surface.EXPRESSIVE, menu = c.surfaceContainerHigh, scheme = c,
        fabric = Fabric(c.surfaceContainerHigh, c.surfaceContainerHigh, control = c.secondaryContainer, field = c.surfaceContainerHighest, bar = c.surfaceContainerHighest, shade = 0f, bevel = 0f, cards = true),
    )
}

/** Nuancier tonal façon Material You, calculé en OKLCH : teinte constante, chroma réduite selon le rôle. */
internal fun tonalScheme(seed: Color, dark: Boolean): ColorScheme {
    val lab = seed.convert(ColorSpaces.Oklab)
    val c0 = hypot(lab.green, lab.blue)
    val hue = Math.toDegrees(atan2(lab.blue, lab.green).toDouble()).toFloat()
    val chroma = if (c0 < 0.02f) 0f else c0.coerceAtMost(0.16f)
    fun t(l: Float, k: Float = 1f, shift: Float = 0f) = oklch(l, chroma * k, hue + shift)
    return if (dark) darkColorScheme(
        primary = t(0.82f, 0.75f), onPrimary = t(0.28f, 0.7f), primaryContainer = t(0.42f, 0.8f), onPrimaryContainer = t(0.92f, 0.4f), inversePrimary = t(0.50f),
        secondary = t(0.83f, 0.3f), onSecondary = t(0.30f, 0.25f), secondaryContainer = t(0.40f, 0.3f), onSecondaryContainer = t(0.92f, 0.2f),
        tertiary = t(0.83f, 0.5f, 60f), onTertiary = t(0.30f, 0.4f, 60f), tertiaryContainer = t(0.42f, 0.5f, 60f), onTertiaryContainer = t(0.93f, 0.25f, 60f),
        background = t(0.17f, 0.12f), onBackground = t(0.92f, 0.06f), surface = t(0.17f, 0.12f), onSurface = t(0.92f, 0.06f),
        surfaceVariant = t(0.38f, 0.14f), onSurfaceVariant = t(0.82f, 0.12f), surfaceTint = t(0.82f, 0.75f),
        inverseSurface = t(0.92f, 0.06f), inverseOnSurface = t(0.28f, 0.08f), outline = t(0.65f, 0.12f), outlineVariant = t(0.38f, 0.14f),
        surfaceDim = t(0.17f, 0.12f), surfaceBright = t(0.33f, 0.14f), surfaceContainerLowest = t(0.14f, 0.12f), surfaceContainerLow = t(0.21f, 0.12f),
        surfaceContainer = t(0.23f, 0.13f), surfaceContainerHigh = t(0.27f, 0.13f), surfaceContainerHighest = t(0.31f, 0.14f),
    ) else lightColorScheme(
        primary = t(0.48f), onPrimary = Color.White, primaryContainer = t(0.90f, 0.6f), onPrimaryContainer = t(0.38f), inversePrimary = t(0.82f, 0.75f),
        secondary = t(0.48f, 0.3f), onSecondary = Color.White, secondaryContainer = t(0.89f, 0.34f), onSecondaryContainer = t(0.36f, 0.3f),
        tertiary = t(0.50f, 0.6f, 60f), onTertiary = Color.White, tertiaryContainer = t(0.91f, 0.4f, 60f), onTertiaryContainer = t(0.38f, 0.6f, 60f),
        background = t(0.98f, 0.06f), onBackground = t(0.21f, 0.08f), surface = t(0.98f, 0.06f), onSurface = t(0.21f, 0.08f),
        surfaceVariant = t(0.90f, 0.12f), onSurfaceVariant = t(0.39f, 0.13f), surfaceTint = t(0.48f),
        inverseSurface = t(0.30f, 0.08f), inverseOnSurface = t(0.96f, 0.05f), outline = t(0.57f, 0.12f), outlineVariant = t(0.83f, 0.12f),
        surfaceDim = t(0.89f, 0.08f), surfaceBright = t(0.98f, 0.06f), surfaceContainerLowest = Color.White, surfaceContainerLow = t(0.965f, 0.07f),
        surfaceContainer = t(0.948f, 0.08f), surfaceContainerHigh = t(0.93f, 0.09f), surfaceContainerHighest = t(0.905f, 0.10f),
    )
}

/** Couleur la plus proche à teinte et clarté constantes : la chroma baisse jusqu'à tenir dans l'écran. */
private fun oklch(l: Float, chroma: Float, hue: Float): Color {
    val a = Math.toRadians(hue.toDouble())
    var c = chroma
    repeat(24) {
        val v = Color(l, (c * cos(a)).toFloat(), (c * sin(a)).toFloat(), 1f, ColorSpaces.Oklab).convert(ColorSpaces.ExtendedSrgb)
        if (listOf(v.red, v.green, v.blue).all { it in -0.002f..1.002f }) return Color(v.red.coerceIn(0f, 1f), v.green.coerceIn(0f, 1f), v.blue.coerceIn(0f, 1f))
        c *= 0.9f
    }
    return Color(l, 0f, 0f, 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}

/** Fond du thème : foyers doux aux couleurs du téléphone. */
@Composable
internal fun AndroidMesh(p: Palette) = Box(
    Modifier.fillMaxSize().drawBehind {
        fun spot(color: Color, x: Float, y: Float, r: Float) {
            val o = Offset(size.width * x, size.height * y)
            val radius = max(size.width, size.height) * r
            drawCircle(Brush.radialGradient(0f to color, 0.45f to color.copy(alpha = color.alpha * 0.55f), 1f to color.copy(alpha = 0f), center = o, radius = radius), radius, o)
        }
        drawRect(p.background)
        spot(p.blob1, 0.02f, 0.02f, 0.46f); spot(p.blob2, 1.02f, 0.16f, 0.42f); spot(p.blob3, 0.10f, 0.66f, 0.40f)
        spot(p.blob1.copy(alpha = p.blob1.alpha * 0.8f), 1f, 0.92f, 0.46f)
    },
)

/**
 * Barre flottante de Material 3 Expressive : seul l'onglet ouvert montre son nom, dans une pilule qui s'ouvre avec un ressort.
 * Quand on descend dans la page, la pastille de session se range derrière la barre.
 */
@Composable
fun ExpressiveTabBar(items: List<TabItem>, selected: Int, state: TabBarState, bottom: Dp, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, pill: (@Composable () -> Unit)?) {
    val c = MaterialTheme.colorScheme
    val z = TabBarSize
    val k by animateFloatAsState(if (state.minimized) 1f else 0f, spring(0.8f, 380f), label = "session rangée")
    Box(modifier.fillMaxWidth().height(z.total(bottom, pill != null))) {
        if (pill != null && k < 0.98f) Box(
            Modifier.align(Alignment.BottomCenter).offset(y = -(bottom + (z.BAR + z.GAP) * (1 - k * 0.7f))).graphicsLayer { alpha = (1 - k * 1.4f).coerceIn(0f, 1f); scaleX = 1 - 0.12f * k; scaleY = scaleX }
                .padding(horizontal = z.SIDE).widthIn(max = 480.dp).fillMaxWidth().height(z.PILL).shadow(3.dp, CircleShape).background(c.surfaceContainerHigh, CircleShape),
        ) { pill() }
        Row(
            Modifier.align(Alignment.BottomCenter).offset(y = -bottom).height(z.BAR).shadow(6.dp, CircleShape).background(c.surfaceContainerHighest, CircleShape).padding(6.dp).selectableGroup(),
            Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
        ) {
            items.forEachIndexed { i, item ->
                val on = i == selected
                val fill by animateColorAsState(if (on) c.primary else c.primary.copy(alpha = 0f), label = "pilule")
                val ink by animateColorAsState(if (on) c.onPrimary else c.onSurfaceVariant, label = "icône")
                val source = remember { MutableInteractionSource() }
                Row(
                    Modifier.pressScale(source, 0.92f).height(50.dp).clip(CircleShape).background(fill).selectable(on, source, ripple(), role = Role.Tab) { onSelect(i) }
                        .semantics { if (!on || item.badge > 0) contentDescription = if (item.badge > 0) "${item.label}, ${item.badge}" else item.label }.padding(horizontal = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        Icon(item.icon, null, Modifier.size(24.dp), tint = ink)
                        if (item.badge > 0) Badge(Modifier.align(Alignment.TopEnd).offset(8.dp, (-5).dp)) { Text(if (item.badge > 99) "99+" else "${item.badge}") }
                    }
                    AnimatedVisibility(on) { Text(item.label, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, softWrap = false) }
                }
            }
        }
        // Une page défilée : toucher à côté de la barre la rouvre, comme sur les autres thèmes.
        if (state.minimized && pill != null) Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(z.PILL).clickable(remember { MutableInteractionSource() }, null) { state.minimized = false })
    }
}
