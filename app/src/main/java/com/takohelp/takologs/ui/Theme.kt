package com.takohelp.takologs.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.takohelp.takologs.R
import com.takohelp.takologs.core.Look
import com.takohelp.takologs.core.Settings
import kotlin.math.abs

// Identité TakoLogs : police Josefin Sans partout, palette dérivée d'une teinte (comme l'app iOS et le site).

val Josefin = FontFamily(
    Font(R.font.josefin_regular, FontWeight.Normal),
    Font(R.font.josefin_semibold, FontWeight.SemiBold),
    Font(R.font.josefin_semibold, FontWeight.Medium),
    Font(R.font.josefin_bold, FontWeight.Bold),
)

@Immutable
data class Palette(
    val accent: Color,
    val foreground: Color,
    val secondary: Color,
    val background: Color,
    val card: Color,
    val blob1: Color,
    val blob2: Color,
    val blob3: Color,
    val good: Color = Color(0xFF3D8A5E),
    val warn: Color = Color(0xFFC9992E),
    val danger: Color = Color(0xFFC94A40),
    val isDark: Boolean,
    /** Matière des cartes (thèmes complets). */
    val surface: Surface = Surface.GLASS,
    /** Matière des boutons, champs et barres du thème ; `null` = Liquid Glass. */
    val fabric: Fabric? = null,
    /** Fond opaque des menus, dialogues et de la barre d'onglets (thèmes complets). */
    val menu: Color? = null,
    /** Teinte du verre (0 à 1), verre transparent et arrondi des cartes choisis dans Mon TakoLogs. */
    val glassTint: Float = 0.35f,
    val clearGlass: Boolean = false,
    val radius: Dp = 26.dp,
    /** Nuancier Material complet du thème Android ; les autres thèmes en déduisent un de leur accent. */
    val scheme: ColorScheme? = null,
) {
    /** Fond presque opaque des menus, feuilles et dialogues. */
    val panel: Color get() = menu ?: lerp(background, Color.White, if (isDark) 0.10f else 0.55f)
}

fun hsl(h: Float, s: Float, l: Float, a: Float = 1f): Color {
    val hh = ((h % 360f) + 360f) % 360f
    val c = (1 - abs(2 * l - 1)) * s
    val x = c * (1 - abs((hh / 60f) % 2 - 1))
    val m = l - c / 2
    val (r, g, b) = when {
        hh < 60 -> Triple(c, x, 0f)
        hh < 120 -> Triple(x, c, 0f)
        hh < 180 -> Triple(0f, c, x)
        hh < 240 -> Triple(0f, x, c)
        hh < 300 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(r + m, g + m, b + m, a)
}

fun hueOf(c: Color): Float = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }[0]

fun makePalette(hue: Float, dark: Boolean, look: Look = Look()): Palette {
    val chosen = look.accent.ifEmpty { null }?.let { parseHex(it) }
    val mono = hue < 0 && chosen == null
    val h = if (mono) 0f else if (chosen != null) hueOf(chosen) else hue
    fun sat(s: Float) = if (mono) 0f else (s * look.vibrance).coerceAtMost(1f)
    fun ground(hex: String, other: Color) = if (hex.isEmpty()) other else parseHex(hex)
    val accent = when {
        chosen != null -> chosen
        mono -> if (dark) Color(0xFFF0F0F0) else Color(0xFF121212)
        dark -> hsl(h, sat(0.52f), 0.58f)
        else -> hsl(h, sat(0.38f), 0.48f)
    }
    return Palette(
        accent = accent,
        foreground = if (dark) hsl(h, sat(0.40f), 0.92f) else hsl(h, sat(0.35f), 0.24f),
        secondary = if (dark) hsl(h, sat(0.20f), 0.70f) else hsl(h, sat(0.25f), 0.40f),
        background = if (dark) hsl(h, sat(0.28f), 0.08f) else hsl(h, sat(0.52f), 0.91f),
        card = if (dark) hsl(h, sat(0.25f), 0.14f, 0.92f) else Color(1f, 1f, 1f, 0.62f),
        blob1 = ground(look.ground1, if (dark) hsl(h, sat(0.42f), 0.38f, 0.55f) else hsl(h, sat(0.46f), 0.63f, 0.55f)),
        blob2 = ground(look.ground2, if (dark) hsl(h - 20, sat(0.51f), 0.46f, 0.40f) else hsl(h - 20, sat(0.58f), 0.64f, 0.45f)),
        blob3 = ground(look.ground3, if (dark) hsl(h, sat(0.35f), 0.27f, 0.60f) else hsl(h, sat(0.44f), 0.54f, 0.45f)),
        isDark = dark,
    )
}

/** Couleurs de l'app pour ces réglages : thème complet ou teinte simple, puis accent, verre et contraste choisis à la main. */
fun palette(s: Settings, wanted: Boolean): Palette {
    val theme = FantasyTheme.find(s.fantasy)
    val look = s.look
    val base = when {
        theme == null -> makePalette(s.hue, wanted, look)
        look.accent.isEmpty() -> theme.palette(wanted)
        // Le thème Android recompose toutes ses couleurs à partir de l'accent.
        theme.surface == Surface.EXPRESSIVE -> androidPalette(parseHex(look.accent), wanted)
        else -> theme.palette(wanted).copy(accent = parseHex(look.accent))
    }
    return base.copy(
        secondary = if (s.more.highContrast) base.foreground.copy(alpha = 0.86f) else base.secondary,
        glassTint = look.glassTint, clearGlass = look.clearGlass, radius = look.radius.dp,
    )
}

/** Clair ou sombre demandé par le réglage d'apparence. */
@Composable
fun wantsDark(appearance: String): Boolean = when (appearance) {
    "dark" -> true
    "light" -> false
    "auto" -> java.time.LocalTime.now().hour.let { it >= 19 || it < 7 }
    else -> isSystemInDarkTheme()
}

/** Agrandissement du texte pour chaque taille du réglage « Taille du texte ». */
private val TEXT_SCALE = mapOf(-2 to 0.84f, -1 to 0.92f, 1 to 1.12f, 2 to 1.24f, 3 to 1.38f)

val LocalPalette = staticCompositionLocalOf { makePalette(36f, false) }

data class ThemePreset(val name: String, val hue: Float, val emoji: String)

val themePresets = listOf(
    ThemePreset("Sable", 36f, "🏜️"), ThemePreset("Terracotta", 16f, "🧱"), ThemePreset("Océan", 205f, "🌊"),
    ThemePreset("Forêt", 140f, "🌲"), ThemePreset("Violet", 275f, "🔮"), ThemePreset("Rose", 330f, "🌸"),
    ThemePreset("Or", 48f, "✨"), ThemePreset("Mono", -1f, "◐"),
)

fun parseHex(hex: String?, fallback: Color = Color(0xFFA87C45)): Color {
    if (hex.isNullOrBlank()) return fallback
    var s = hex.trim().removePrefix("#")
    if (s.length == 3) s = s.map { "$it$it" }.joinToString("")
    return s.take(6).toLongOrNull(16)?.let { Color(0xFF000000 or it) } ?: fallback
}

fun Color.toHex(): String {
    fun c(v: Float) = (v * 255).toInt().coerceIn(0, 255)
    return "#%02x%02x%02x".format(c(red), c(green), c(blue))
}

/**
 * Échelle typographique d'iOS (largeTitle 34 … caption2 11) posée sur les noms de Material :
 * titres en Josefin gras × 1,08, texte courant × 1,06, interligne serré.
 */
private fun typography(font: FontFamily, heavy: Boolean, zoom: Float): Typography {
    val josefin = font == Josefin
    fun t(size: Float, weight: FontWeight, heading: Boolean = false): TextStyle {
        val s = size * zoom * (if (!josefin) 1f else if (heading) 1.08f else 1.06f)
        return TextStyle(fontFamily = font, fontWeight = weight, fontSize = s.sp, lineHeight = (s * if (josefin) 1.10f else 1.22f).sp, letterSpacing = 0.sp,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    }
    val bold = FontWeight.Bold
    val semi = if (heavy) FontWeight.Bold else FontWeight.SemiBold
    val normal = if (heavy) FontWeight.SemiBold else FontWeight.Normal
    return Typography(
        displayLarge = t(48f, bold, true), displayMedium = t(44f, bold, true), displaySmall = t(38f, bold, true),
        headlineLarge = t(34f, bold, true), headlineMedium = t(28f, bold, true), headlineSmall = t(22f, bold, true),
        titleLarge = t(20f, bold, true), titleMedium = t(17f, bold, true), titleSmall = t(15f, bold),
        bodyLarge = t(17f, normal), bodyMedium = t(15f, normal), bodySmall = t(13f, normal),
        labelLarge = t(13f, semi), labelMedium = t(12f, normal), labelSmall = t(11f, normal),
    )
}

@Composable
fun TakoTheme(settings: Settings, content: @Composable () -> Unit) {
    val fantasy = FantasyTheme.find(settings.fantasy)
    val wanted = wantsDark(settings.appearance)
    val p = remember(settings.fantasy, settings.hue, settings.look, settings.more.highContrast, wanted) { palette(settings, wanted) }
    val dark = p.isDark
    // Icônes de la barre d'état lisibles même quand le thème impose le clair ou le sombre.
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        }
    }
    val panel = p.panel
    val scheme = p.scheme ?: if (dark) darkColorScheme(
        primary = p.accent, onPrimary = p.background, background = p.background, onBackground = p.foreground,
        surface = panel, onSurface = p.foreground, surfaceVariant = p.card, onSurfaceVariant = p.secondary,
        secondary = p.accent, error = p.danger, surfaceContainer = panel, surfaceContainerHigh = panel, surfaceContainerLow = panel,
        primaryContainer = p.accent, onPrimaryContainer = p.background, secondaryContainer = p.accent.copy(alpha = 0.35f), onSecondaryContainer = p.foreground, tertiary = p.accent,
    ) else lightColorScheme(
        primary = p.accent, onPrimary = Color.White, background = p.background, onBackground = p.foreground,
        surface = panel, onSurface = p.foreground, surfaceVariant = Color(1f, 1f, 1f, 0.7f), onSurfaceVariant = p.secondary,
        secondary = p.accent, error = p.danger, surfaceContainer = panel, surfaceContainerHigh = panel, surfaceContainerLow = panel,
        primaryContainer = p.accent, onPrimaryContainer = Color.White, secondaryContainer = p.accent.copy(alpha = 0.25f), onSecondaryContainer = p.foreground, tertiary = p.accent,
    )
    val heavy = settings.more.boldText
    // Dans les styles plutôt que dans la densité : les dialogues et les menus, qui ont la leur, suivent aussi.
    val zoom = TEXT_SCALE[settings.more.textSize] ?: 1f
    val typo = remember(fantasy, heavy, zoom) { typography(fantasy?.font ?: Josefin, heavy, zoom) }
    CompositionLocalProvider(LocalPalette provides p) {
        val inked: @Composable () -> Unit = { CompositionLocalProvider(LocalContentColor provides p.foreground, content = content) }
        if (p.surface == Surface.EXPRESSIVE) MaterialExpressiveTheme(scheme, MotionScheme.expressive(), typography = typo, content = inked) else MaterialTheme(scheme, typography = typo, content = inked)
    }
}
