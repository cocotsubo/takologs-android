package com.takohelp.takologs.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.takohelp.takologs.R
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
    /** Fond opaque des menus, dialogues et de la barre d'onglets (thèmes complets). */
    val menu: Color? = null,
)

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

fun makePalette(hue: Float, dark: Boolean): Palette {
    val mono = hue < 0
    val h = if (mono) 0f else hue
    fun sat(s: Float) = if (mono) 0f else s.coerceAtMost(1f)
    val accent = when {
        mono -> if (dark) Color(0xFFF0F0F0) else Color(0xFF121212)
        dark -> hsl(h, sat(0.52f), 0.58f)
        else -> hsl(h, sat(0.38f), 0.48f)
    }
    return Palette(
        accent = accent,
        foreground = if (dark) hsl(h, sat(0.40f), 0.92f) else hsl(h, sat(0.35f), 0.22f),
        secondary = if (dark) hsl(h, sat(0.20f), 0.70f) else hsl(h, sat(0.25f), 0.40f),
        background = if (dark) hsl(h, sat(0.28f), 0.08f) else hsl(h, sat(0.52f), 0.91f),
        card = if (dark) hsl(h, sat(0.25f), 0.14f, 0.92f) else Color(1f, 1f, 1f, 0.62f),
        blob1 = if (dark) hsl(h, sat(0.42f), 0.38f, 0.55f) else hsl(h, sat(0.46f), 0.63f, 0.55f),
        blob2 = if (dark) hsl(h - 20, sat(0.51f), 0.46f, 0.40f) else hsl(h - 20, sat(0.58f), 0.64f, 0.45f),
        blob3 = if (dark) hsl(h, sat(0.35f), 0.27f, 0.60f) else hsl(h, sat(0.44f), 0.54f, 0.45f),
        isDark = dark,
    )
}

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

@Composable
fun TakoTheme(hue: Float, appearance: String, fantasy: FantasyTheme? = null, content: @Composable () -> Unit) {
    val dark = fantasy?.dark ?: when (appearance) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val p = fantasy?.palette ?: makePalette(hue, dark)
    // Icônes de la barre d'état lisibles même quand le thème impose le clair ou le sombre.
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        }
    }
    val scheme = if (dark) darkColorScheme(
        primary = p.accent, onPrimary = p.background, background = p.background, onBackground = p.foreground,
        surface = p.background, onSurface = p.foreground, surfaceVariant = p.card, onSurfaceVariant = p.secondary,
        secondary = p.accent, error = p.danger, surfaceContainer = p.menu ?: hsl(if (hue < 0) 0f else hue, if (hue < 0) 0f else 0.25f, 0.12f),
        surfaceContainerHigh = p.menu ?: hsl(if (hue < 0) 0f else hue, if (hue < 0) 0f else 0.25f, 0.14f),
        primaryContainer = p.accent, onPrimaryContainer = p.background, secondaryContainer = p.accent.copy(alpha = 0.35f), onSecondaryContainer = p.foreground, tertiary = p.accent,
    ) else lightColorScheme(
        primary = p.accent, onPrimary = Color.White, background = p.background, onBackground = p.foreground,
        surface = p.background, onSurface = p.foreground, surfaceVariant = Color(1f, 1f, 1f, 0.7f), onSurfaceVariant = p.secondary,
        secondary = p.accent, error = p.danger, surfaceContainer = p.menu ?: hsl(if (hue < 0) 0f else hue, if (hue < 0) 0f else 0.45f, 0.95f),
        surfaceContainerHigh = p.menu ?: hsl(if (hue < 0) 0f else hue, if (hue < 0) 0f else 0.45f, 0.95f),
        primaryContainer = p.accent, onPrimaryContainer = Color.White, secondaryContainer = p.accent.copy(alpha = 0.25f), onSecondaryContainer = p.foreground, tertiary = p.accent,
    )
    val base = Typography()
    fun TextStyle.j() = copy(fontFamily = fantasy?.font ?: Josefin)
    val typo = Typography(
        displayLarge = base.displayLarge.j(), displayMedium = base.displayMedium.j(), displaySmall = base.displaySmall.j(),
        headlineLarge = base.headlineLarge.j().copy(fontWeight = FontWeight.Bold),
        headlineMedium = base.headlineMedium.j().copy(fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.j().copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.j().copy(fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.j().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.j().copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.j().copy(fontSize = 17.sp), bodyMedium = base.bodyMedium.j().copy(fontSize = 15.sp),
        bodySmall = base.bodySmall.j(), labelLarge = base.labelLarge.j().copy(fontWeight = FontWeight.SemiBold),
        labelMedium = base.labelMedium.j(), labelSmall = base.labelSmall.j(),
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = typo, content = content)
    }
}
