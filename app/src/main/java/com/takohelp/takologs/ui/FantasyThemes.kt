package com.takohelp.takologs.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import com.takohelp.takologs.core.tl

/** Matière des cartes : `GLASS` = cartes translucides d'origine, les autres les remplacent dans toute l'app. */
enum class Surface { GLASS, PIXEL, WIKI, ARCHIVE, CLEAR }

/** Thèmes complets de la version 60 (palette, décor dessiné, matière des cartes, police, icône assortie), repris de l'app iOS. */
enum class FantasyTheme(
    val id: String, private val fr: String, private val en: String, val emoji: String, val trophy: String,
    /** Thème toujours sombre, ou toujours clair. */
    val dark: Boolean,
    private val accent: Long, private val background: Long, private val foreground: Long,
    val blobs: List<Long>, val surface: Surface, val font: FontFamily,
) {
    RETRO("retro", "Rétro 1 bit", "1-bit Retro", "🖱️", "trophy-hunter", false, 0xFF111111, 0xFFDCDCDC, 0xFF000000,
        listOf(0xFFFFFFFF, 0xFF9A9A9A, 0xFF000000), Surface.PIXEL, FontFamily.Monospace),
    LEOPARD("leopard", "Léopard", "Leopard", "🐆", "portrait", true, 0xFFF0C070, 0xFF1C1108, 0xFFF0F0F0,
        listOf(0xFFC98A3A, 0xFF6B4320, 0xFFE8C27A), Surface.GLASS, Josefin),
    ENCYCLO("encyclo", "Encyclopédie", "Encyclopedia", "📚", "cards", false, 0xFF5A4FCF, 0xFFF5F6FA, 0xFF1D1F2B,
        listOf(0xFF5A4FCF, 0xFF2FA4D8, 0xFFFFFFFF), Surface.WIKI, FontFamily.SansSerif),
    ARCHIVES("archives", "Archives", "Archives", "🗄️", "notes", true, 0xFFD9B26F, 0xFF14100A, 0xFFF0F0F0,
        listOf(0xFF3B2A17, 0xFF5A4426, 0xFF2A2016), Surface.ARCHIVE, FontFamily.Serif),
    FUTUR("futur", "Futuriste", "Futuristic", "🛸", "cloud", true, 0xFF7FE7FF, 0xFF030509, 0xFFFFFFFF,
        listOf(0xFF030509, 0xFF0B1A26, 0xFF7FE7FF), Surface.CLEAR, FontFamily.SansSerif);

    val label: String get() = tl(fr, en)

    val palette: Palette by lazy {
        val fg = Color(foreground)
        val bg = Color(background)
        Palette(
            accent = Color(accent), foreground = fg, secondary = fg.copy(alpha = if (surface == Surface.PIXEL) 0.74f else 0.66f), background = bg,
            card = when (surface) {
                Surface.GLASS -> lerp(bg, Color(blobs[0]), 0.18f).copy(alpha = 0.86f)
                Surface.PIXEL, Surface.WIKI -> Color.White
                Surface.ARCHIVE -> Color(0xFF1E1810)
                Surface.CLEAR -> Color(0x14FFFFFF)
            },
            blob1 = Color.Transparent, blob2 = Color.Transparent, blob3 = Color.Transparent,
            good = if (dark) Color(0xFF4DB873) else Color(0xFF2E7D4F),
            warn = if (dark) Color(0xFFF2B338) else Color(0xFF9A6A00),
            danger = if (dark) Color(0xFFF25C52) else Color(0xFFC0362C),
            isDark = dark, surface = surface, menu = lerp(bg, fg, 0.09f),
        )
    }

    companion object {
        fun find(id: String?): FantasyTheme? = entries.firstOrNull { it.id == id }
    }
}
