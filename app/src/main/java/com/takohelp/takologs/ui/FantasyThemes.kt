package com.takohelp.takologs.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import com.takohelp.takologs.core.tl

/** Matière des cartes : `GLASS` = Liquid Glass ; les autres remplacent le verre dans toute l'app. */
enum class Surface { GLASS, FLAT, SKEUO, LEATHER, SYSTEM, AERO, BLACK_LEATHER, PIXEL, WIKI, ARCHIVE, CLEAR, EXPRESSIVE }

/** Particules animées par-dessus le fond. */
enum class Particles { SNOW, HEARTS, BUBBLES, EMBERS, STARS, GLITTER, NEON_DUST, GOLD_DUST, CRYSTALS, CODE_RAIN, RAINBOW, SMOKE, PSYCHE, NEON_BITS, PIXEL_ICONS }

/** Décor fixe dessiné derrière l'app, une seule fois. */
enum class Scene { SUNSET, GOLD, DESERT, CODE, PRIDE, SPACE, SNOWFIELD, PSY, WEED, CYBER, LEATHER, PINSTRIPE, DRANK, AERO, DUNES, FIRE, BLACK_LEATHER, RACING, DUSK, BLISS, RETRO, LEOPARD, ENCYCLO, ARCHIVES, FUTUR, SILK, MESH }

/**
 * Thèmes complets, repris tels quels de l'app iOS (Core/FantasyThemes.swift) : palette, particules, décor,
 * matière des cartes, police et icône assortie. `trophy` = null : thème libre.
 */
@Immutable
class FantasyTheme(
    val id: String, private val fr: String, private val en: String, val emoji: String, val icon: String, val trophy: String?,
    private val accent: Long, private val accentLight: Long, private val bgDark: Long, private val bgLight: Long, private val fgLight: Long,
    val blobs: List<Long>,
    val particles: Particles? = null, val scene: Scene? = null, val surface: Surface = Surface.GLASS,
    /** Thème toujours sombre, ou toujours clair. */
    private val forceDark: Boolean = false, private val forceLight: Boolean = false,
    val noAurora: Boolean = false, val noMolecules: Boolean = false, val font: FontFamily = Josefin,
) {
    val label: String get() = tl(fr, en)
    /** Couleur du thème, pour ses pastilles. */
    val tint: Color get() = Color(accent)

    fun isDark(wanted: Boolean) = if (forceLight) false else wanted || forceDark
    /** Ouvert : thème libre, trophée gagné, ou espace développeur débloqué. */
    fun unlocked(): Boolean = trophy == null || com.takohelp.takologs.TakoApp.instance.run { prefs.developer.value || trophies.isUnlocked(trophy) }

    /** Fond et encre d'une note habillée de ce thème. */
    val noteColors: List<Color> get() = blobs.ifEmpty { listOf(bgDark, accent) }.map { Color(it) }
    val noteDark: Boolean get() = !forceLight

    private val light by lazy { build(false) }
    private val dark by lazy { build(true) }
    /** Le thème Android suit le fond d'écran du téléphone : ses couleurs sont relues à chaque fois. */
    fun palette(wanted: Boolean): Palette = if (surface == Surface.EXPRESSIVE) androidPalette(null, wanted) else if (isDark(wanted)) dark else light

    private fun build(d: Boolean): Palette {
        val bg = Color(if (d) bgDark else bgLight)
        val plain = surface == Surface.FLAT || surface == Surface.SYSTEM || surface == Surface.CLEAR
        val fg = if (d) (if (plain) Color.White else Color(0xFFF0F0F0)) else Color(fgLight)
        val acc = Color(if (d) accent else accentLight)
        fun blob(i: Int, a: Float) = Color(blobs[i]).copy(alpha = a)
        val card = when (surface) {
            Surface.PIXEL, Surface.WIKI -> Color.White
            Surface.SYSTEM -> if (d) Color(0xFF1C1C1E) else Color.White
            Surface.FLAT -> bg
            Surface.SKEUO -> Color(0xFFF8F8F8)
            Surface.ARCHIVE -> Color(0xFF1E1810)
            Surface.LEATHER -> Color(0xFF683519)
            Surface.BLACK_LEATHER -> Color(0xFF1F1D1B)
            Surface.CLEAR -> Color(0x14FFFFFF)
            else -> if (d) Color.White.copy(alpha = 0.09f).compositeOver(bg) else Color.White.copy(alpha = 0.60f)
        }
        val seen = card.compositeOver(bg)
        return Palette(
            accent = acc, foreground = fg,
            // Un peu plus soutenu que sur iOS (0,62) : le texte secondaire reste au-dessus de 4,5:1.
            secondary = fg.copy(alpha = if (surface == Surface.FLAT || surface == Surface.PIXEL) 0.74f else if (d) 0.64f else 0.70f),
            background = bg,
            card = card,
            blob1 = blob(0, if (d) 0.55f else 0.45f), blob2 = blob(1, if (d) 0.45f else 0.40f), blob3 = blob(2, if (d) 0.45f else 0.35f),
            good = (if (d) Color(0xFF4DB873) else Color(0xFF2F7D51)).legible(seen), warn = (if (d) Color(0xFFF2B338) else Color(0xFF9A6A0C)).legible(seen),
            danger = (if (d) Color(0xFFF26B60) else Color(0xFFBF392F)).legible(seen),
            isDark = d, surface = surface, fabric = fabricOf(id, d),
            menu = if (d) lerp(bg, Color.White, 0.10f) else lerp(bg, Color.White, 0.55f),
        )
    }

    companion object {
        /** Alerte trop proche du fond (cuir orangé) : éclaircie ou assombrie juste assez pour rester lisible. */
        private fun Color.legible(on: Color): Color {
            val to = if (on.luminance() < 0.18f) Color.White else Color.Black
            return (0..10).asSequence().map { lerp(this, to, it / 12f) }.first { c ->
                val a = c.luminance() + 0.05f; val b = on.luminance() + 0.05f
                maxOf(a, b) / minOf(a, b) >= 4.1f || c == lerp(this, to, 10 / 12f)
            }
        }

        /** Cuir noir, beige et soie noire : la tenue de TakoLogs depuis la 60.2. */
        const val DEFAULT = "cuirnoir"

        val entries: List<FantasyTheme> = listOf(
            FantasyTheme("noel", "Noël", "Christmas", "🎄", "IconNoel", "architect",
                0xFFE8524A, 0xFFC8332F, 0xFF0D1A14, 0xFFF6EFE6, 0xFF3A1A17, listOf(0xFFC8332F, 0xFF1F6B46, 0xFFD9A441), particles = Particles.SNOW, forceDark = true),
            FantasyTheme("amour", "Amour", "Love", "💗", "IconLove", "friend",
                0xFFFF6F9F, 0xFFE0457B, 0xFF22101A, 0xFFFFF0F5, 0xFF5A1F36, listOf(0xFFFF8FB1, 0xFFFFB3A7, 0xFFE0457B), particles = Particles.HEARTS),
            FantasyTheme("labo", "Laboratoire", "Laboratory", "🧪", "IconLab", "pharmacist",
                0xFF5FF2D0, 0xFF159C85, 0xFF061517, 0xFFEEF8F6, 0xFF0F3B3D, listOf(0xFF1A6F6A, 0xFF2BC4A6, 0xFF7FDC6A), particles = Particles.BUBBLES, forceDark = true),
            FantasyTheme("oled", "OLED", "OLED", "⚫️", "IconOLED", null,
                0xFFF2F2F2, 0xFF111111, 0xFF000000, 0xFF000000, 0xFFF2F2F2, listOf(0xFF000000, 0xFF000000, 0xFF000000), forceDark = true, noAurora = true),
            FantasyTheme("halloween", "Halloween", "Halloween", "🎃", "IconHalloween", "curious",
                0xFFFF8A2A, 0xFFD9620D, 0xFF120819, 0xFFFBF0E6, 0xFF3B1259, listOf(0xFF5B1D8C, 0xFFFF8A2A, 0xFF2B0D44), particles = Particles.EMBERS, forceDark = true),
            FantasyTheme("neon", "Néon", "Neon", "🌃", "IconNeon", "music-10",
                0xFF3FF3FF, 0xFF0AA6C4, 0xFF07051A, 0xFFF1EFFF, 0xFF1A0630, listOf(0xFFFF3EC8, 0xFF3FF3FF, 0xFF6B2CFF), particles = Particles.STARS, forceDark = true),
            FantasyTheme("galaxie", "Galaxie", "Galaxy", "🌌", "IconGalaxy", "off-30",
                0xFFB9A2FF, 0xFF5B3FC4, 0xFF07061A, 0xFFEFEAFF, 0xFF241A52, listOf(0xFF4B2A8C, 0xFF1D3A8A, 0xFF8C2A7A), particles = Particles.STARS, forceDark = true),
            FantasyTheme("eden", "Eden", "Eden", "😼", "IconEden", "off-7",
                0xFFFF5FAE, 0xFFE0237F, 0xFF1C0716, 0xFFFFEAF5, 0xFF4D0F36, listOf(0xFFFF3E96, 0xFFFF8C46, 0xFF9655FF), particles = Particles.GLITTER),
            FantasyTheme("camel", "Camel", "Camel", "🐪", "AppIcon", null,
                0xFFD6B07E, 0xFF9C7142, 0xFF1D1611, 0xFFF4EBDF, 0xFF3A2A1C, listOf(0xFFC19A6B, 0xFF8A5A3B, 0xFFE8D6BD), particles = Particles.EMBERS),
            FantasyTheme("gta6", "GTA VI", "GTA VI", "🌴", "IconGTA6", "collector",
                0xFFFF6FB5, 0xFFD8347F, 0xFF170A2B, 0xFFFFEEF2, 0xFF3D1247, listOf(0xFFFF4F9A, 0xFFFF9A4D, 0xFF6A35D9), particles = Particles.NEON_DUST, scene = Scene.SUNSET, forceDark = true),
            FantasyTheme("gold", "Gold", "Gold", "🏆", "IconGold", "stylist",
                0xFFE9C05A, 0xFFA67A16, 0xFF0F0B04, 0xFFFBF4E1, 0xFF3B2A08, listOf(0xFFB98A24, 0xFF5F430F, 0xFFF0D487), particles = Particles.GOLD_DUST, scene = Scene.GOLD, forceDark = true),
            FantasyTheme("breakingbad", "Breaking Bad", "Breaking Bad", "⚗️", "IconBreakingBad", "notes",
                0xFFA6CF4A, 0xFF4F7D1C, 0xFF0C1409, 0xFFF5F3DF, 0xFF22330F, listOf(0xFF3F7A2C, 0xFFC9A227, 0xFF1C4A38), particles = Particles.CRYSTALS, scene = Scene.DESERT, forceDark = true),
            FantasyTheme("matrix", "Matrix", "Matrix", "💊", "IconMatrix", "ai-friend",
                0xFF3DFF7C, 0xFF0F8A3C, 0xFF010502, 0xFFEAFBF0, 0xFF06331A, listOf(0xFF0B4A22, 0xFF06331A, 0xFF0F6B31), particles = Particles.CODE_RAIN, scene = Scene.CODE, forceDark = true),
            FantasyTheme("pride", "Fiertés", "Pride", "🏳️‍🌈", "IconPride", "share",
                0xFFC13CFF, 0xFF8A1FD1, 0xFF140B1F, 0xFFFFF7FB, 0xFF2A1238, listOf(0xFFFF5A5A, 0xFFFFD23F, 0xFF3FA7FF), particles = Particles.RAINBOW, scene = Scene.PRIDE),
            FantasyTheme("minimal", "Minimal", "Minimal", "◻️", "IconMinimal", null,
                0xFFFFFFFF, 0xFF000000, 0xFF000000, 0xFFFFFFFF, 0xFF000000, listOf(0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF), surface = Surface.FLAT, noAurora = true, noMolecules = true),
            FantasyTheme("astronaute", "Astronaute", "Astronaut", "🧑‍🚀", "IconAstronaut", "off-90",
                0xFF9FC3FF, 0xFF3A63C9, 0xFF050818, 0xFFEEF2FF, 0xFF101A3D, listOf(0xFF1D2B64, 0xFF3A1D64, 0xFF0B3A5A), particles = Particles.STARS, scene = Scene.SPACE, forceDark = true),
            FantasyTheme("lsd", "LSD", "LSD", "🌀", "IconLSD", "music-1",
                0xFFFFF06A, 0xFFB85CFF, 0xFF140720, 0xFFFFF6FF, 0xFF3A0D4D, listOf(0xFFFF3CAC, 0xFF2B86C5, 0xFF00F5A0), particles = Particles.PSYCHE, scene = Scene.PSY, forceDark = true),
            FantasyTheme("neige", "Neige", "Snow", "❄️", "IconSnow", "off-3",
                0xFF7CC4FF, 0xFF2F6FB8, 0xFF0B1624, 0xFFF2F8FF, 0xFF16304D, listOf(0xFFBFE3FF, 0xFFE6F3FF, 0xFF9CC9F0), particles = Particles.SNOW, scene = Scene.SNOWFIELD),
            FantasyTheme("weed", "Weed", "Weed", "🌿", "IconWeed", "quick-maker",
                0xFF9BE15D, 0xFF3F8A1F, 0xFF0A1608, 0xFFF1F8E8, 0xFF1D3A12, listOf(0xFF2F6B2A, 0xFF6FAE3A, 0xFF163D17), particles = Particles.SMOKE, scene = Scene.WEED, forceDark = true),
            FantasyTheme("cyberpunk", "Cyberpunk", "Cyberpunk", "🌆", "IconCyberpunk", "music-50",
                0xFF00F0FF, 0xFF008EA0, 0xFF07010F, 0xFFF2EEFF, 0xFF1A0633, listOf(0xFFFF2BD6, 0xFF00F0FF, 0xFF5B1AFF), particles = Particles.NEON_BITS, scene = Scene.CYBER, forceDark = true),
            FantasyTheme("hermes", "Hermès", "Hermès", "👜", "IconLeather", "friends-5",
                0xFFF37021, 0xFFC4520F, 0xFF2A160A, 0xFFF3E4CF, 0xFF3B1F0C, listOf(0xFF8A4B23, 0xFF5C2F14, 0xFFB06A35), scene = Scene.LEATHER, surface = Surface.LEATHER, forceDark = true, noAurora = true, noMolecules = true),
            FantasyTheme("skeuo", "Skéomorphisme", "Skeuomorphism", "📱", "IconSkeuo", "notes-20",
                0xFF2F6FD6, 0xFF2A62C4, 0xFFC5CCD4, 0xFFC5CCD4, 0xFF1D2430, listOf(0xFFC5CCD4, 0xFFC5CCD4, 0xFFC5CCD4), scene = Scene.PINSTRIPE, surface = Surface.SKEUO, forceLight = true, noAurora = true, noMolecules = true, font = FontFamily.SansSerif),
            FantasyTheme("purpledrank", "Purple Drank", "Purple Drank", "🥤", "IconDrank", "off-7",
                0xFFC08CFF, 0xFF7A2FD1, 0xFF12061F, 0xFFF6EEFF, 0xFF2C0B4D, listOf(0xFF6A1FB5, 0xFFB04DFF, 0xFF2A0A4A), particles = Particles.BUBBLES, scene = Scene.DRANK, forceDark = true),
            FantasyTheme("ios", "iOS classique", "Classic iOS", "🔵", "IconClassic", null,
                0xFF0A84FF, 0xFF007AFF, 0xFF000000, 0xFFF2F2F7, 0xFF000000, listOf(0xFFF2F2F7, 0xFFF2F2F7, 0xFFF2F2F7), surface = Surface.SYSTEM, noAurora = true, noMolecules = true, font = FontFamily.SansSerif),
            FantasyTheme("aero", "Aero Glass", "Aero Glass", "🪟", "IconAero", "username",
                0xFF5FC8FF, 0xFF1565C0, 0xFF0B2A4A, 0xFFDCEFFF, 0xFF0A2540, listOf(0xFF3FA9F5, 0xFF7FE0C8, 0xFF1E5AA8), scene = Scene.AERO, surface = Surface.AERO, forceLight = true, noMolecules = true),
            FantasyTheme("sable", "Blanc / sable", "White / sand", "🏝️", "IconDune", "off-14",
                0xFFD2AB7C, 0xFFA27843, 0xFF1C1712, 0xFFFFFDF8, 0xFF3A2C1C, listOf(0xFFEFE2CC, 0xFFE2CFAE, 0xFFFFF6E6), scene = Scene.DUNES, forceLight = true, noAurora = true),
            FantasyTheme("feu", "Feu", "Fire", "🔥", "IconFire", "reader",
                0xFFFF7A2F, 0xFFD9430F, 0xFF140603, 0xFFFFF1E8, 0xFF3B0F05, listOf(0xFFFF3D00, 0xFFFF9A1F, 0xFF7A0C00), particles = Particles.EMBERS, scene = Scene.FIRE, forceDark = true),
            FantasyTheme("cuirnoir", "Cuir noir", "Black leather", "🖤", "IconLeatherBlack", null,
                0xFFD6B98A, 0xFF8C6A3A, 0xFF0C0B0A, 0xFFEFEAE2, 0xFF1A1714, listOf(0xFF2B2826, 0xFF151312, 0xFF3A3633), scene = Scene.SILK, surface = Surface.BLACK_LEATHER, forceDark = true, noAurora = true, noMolecules = true),
            FantasyTheme("android", "Android", "Android", "🤖", "AppIcon", null,
                0xFF9ED6A0, 0xFF2E6B3A, 0xFF101510, 0xFFF6FBF1, 0xFF181D17, listOf(0xFF6FCF8A, 0xFF7FB6FF, 0xFFC9A6FF), scene = Scene.MESH, surface = Surface.EXPRESSIVE, noAurora = true, noMolecules = true, font = FontFamily.Default),
            FantasyTheme("developpeur", "Développeur", "Developer", "🧑‍💻", "IconDeveloper", "explorer",
                0xFF4FD6D6, 0xFF1D8A91, 0xFF0B0C0C, 0xFFE8EEEE, 0xFF121A1A, listOf(0xFF1F2A2B, 0xFF111415, 0xFF233536), scene = Scene.BLACK_LEATHER, surface = Surface.BLACK_LEATHER, forceDark = true, noAurora = true, noMolecules = true),
            FantasyTheme("bolide", "Bolide", "Racer", "🏎️", "IconRacer", "off-1",
                0xFFFFCF26, 0xFFD3121F, 0xFF1A0306, 0xFFFFF2EE, 0xFF3D0A0F, listOf(0xFFD3121F, 0xFFFFB000, 0xFF7A0010), particles = Particles.EMBERS, scene = Scene.RACING, forceDark = true),
            FantasyTheme("coucher", "Coucher de soleil", "Sunset", "🌅", "IconDusk", "storyteller",
                0xFFFFB45C, 0xFFD8592A, 0xFF1D0F2E, 0xFFFFF1E4, 0xFF3D1A24, listOf(0xFFFF7A59, 0xFFFFB45C, 0xFF7B4BB3), scene = Scene.DUSK, forceDark = true, noAurora = true),
            FantasyTheme("bliss", "Bliss", "Bliss", "🏞️", "IconBliss", "export",
                0xFF5AA9FF, 0xFF1F5FBF, 0xFF0D2442, 0xFFE6F2FF, 0xFF0F2A4A, listOf(0xFF4AA3FF, 0xFF5CBF4A, 0xFFFFFFFF), scene = Scene.BLISS, forceLight = true, noAurora = true, noMolecules = true),
            FantasyTheme("retro", "Rétro 1 bit", "1-bit Retro", "🖱️", "IconRetro", "trophy-hunter",
                0xFF111111, 0xFF111111, 0xFFDCDCDC, 0xFFDCDCDC, 0xFF000000, listOf(0xFFFFFFFF, 0xFF9A9A9A, 0xFF000000), particles = Particles.PIXEL_ICONS, scene = Scene.RETRO, surface = Surface.PIXEL, forceLight = true, noAurora = true, noMolecules = true, font = FontFamily.Monospace),
            FantasyTheme("leopard", "Léopard", "Leopard", "🐆", "IconLeopard", "portrait",
                0xFFF0C070, 0xFFA8661F, 0xFF1C1108, 0xFFFBF1E2, 0xFF3A2410, listOf(0xFFC98A3A, 0xFF6B4320, 0xFFE8C27A), particles = Particles.GOLD_DUST, scene = Scene.LEOPARD, forceDark = true, noAurora = true, noMolecules = true),
            FantasyTheme("encyclo", "Encyclopédie", "Encyclopedia", "📚", "IconEncyclo", "neuro",
                0xFF9D8CFF, 0xFF5A4FCF, 0xFF12131C, 0xFFF5F6FA, 0xFF1D1F2B, listOf(0xFF5A4FCF, 0xFF2FA4D8, 0xFFFFFFFF), scene = Scene.ENCYCLO, surface = Surface.WIKI, forceLight = true, noAurora = true, noMolecules = true, font = FontFamily.SansSerif),
            FantasyTheme("archives", "Archives", "Archives", "🗄️", "IconArchives", "historian",
                0xFFD9B26F, 0xFF8A6A2F, 0xFF14100A, 0xFFF3EAD8, 0xFF2A2116, listOf(0xFF3B2A17, 0xFF5A4426, 0xFF2A2016), scene = Scene.ARCHIVES, surface = Surface.ARCHIVE, forceDark = true, noAurora = true, noMolecules = true, font = FontFamily.Serif),
            FantasyTheme("futur", "Futuriste", "Futuristic", "🛸", "IconFutur", "cloud",
                0xFF7FE7FF, 0xFF0A84FF, 0xFF030509, 0xFF030509, 0xFFFFFFFF, listOf(0xFF030509, 0xFF0B1A26, 0xFF7FE7FF), scene = Scene.FUTUR, surface = Surface.CLEAR, forceDark = true, noAurora = true, noMolecules = true, font = FontFamily.SansSerif),
        )

        fun find(id: String?): FantasyTheme? = entries.firstOrNull { it.id == id }
    }
}
