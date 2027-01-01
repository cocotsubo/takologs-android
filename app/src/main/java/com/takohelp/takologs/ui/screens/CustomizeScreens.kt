package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import androidx.compose.ui.platform.LocalContext
import com.takohelp.takologs.notify.ContactsWidget
import com.takohelp.takologs.widget.SessionWidget
import com.takohelp.takologs.widget.ToleranceWidget
import com.takohelp.takologs.widget.Widgets
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import com.takohelp.takologs.ui.kit.LazyColumn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// Pages « Mon TakoLogs » et « Affichage personnalisé » de l'app iPhone (Features/Settings.swift, Features/Display.swift).

/** Change de thème complet ; null = « Classique » (teinte libre). */
fun TakoApp.pickTheme(id: String?) {
    prefs.update { it.copy(fantasy = id.orEmpty()) }
    trophies.event(TrophyEvent.THEME)
}

private class Preset(val name: String, val emoji: String, val hue: Float)
private val PRESETS get() = listOf(
    Preset(tl("Sable", "Sand"), "🏜️", 36f), Preset("Terracotta", "🧱", 16f), Preset(tl("Océan", "Ocean"), "🌊", 205f), Preset(tl("Forêt", "Forest"), "🌲", 140f),
    Preset("Violet", "🔮", 275f), Preset(tl("Rose", "Pink"), "🌸", 330f), Preset(tl("Or", "Gold"), "✨", 48f), Preset("Mono", "◐", -1f),
)
private val ACCENTS get() = listOf(
    "#c8964f" to "Camel", "#d9774b" to "Terracotta", "#e0b44a" to tl("Or", "Gold"), "#3e9b6b" to tl("Forêt", "Forest"), "#2f8fb8" to tl("Océan", "Ocean"), "#3d6fe0" to tl("Bleu", "Blue"),
    "#7b5ce0" to "Violet", "#c452b5" to "Magenta", "#e0526e" to tl("Rose", "Pink"), "#d9433b" to tl("Rouge", "Red"), "#8a8f98" to tl("Gris", "Grey"), "#111111" to tl("Noir", "Black"),
)

private val APPEARANCES get() = listOf("system" to tl("Système", "System"), "auto" to tk("common.auto"), "light" to tk("common.light"), "dark" to tk("common.dark"))

@Composable
fun CustomizeScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val s by app.prefs.settings.collectAsState()
    val look = s.look
    val trophies = { nav.navigate("trophies") }
    val photo = rememberPhotoPicker { AppWallpaper.set(app, it) }
    SettingsPage(nav, tl("Personnalisation", "Customisation"), tl("Mon TakoLogs", "My TakoLogs"), "paintbrush.fill",
        tl("Thèmes, couleurs, icône, verre, fond d’écran : l’app à ton image.", "Themes, colours, icon, glass, wallpaper: make the app yours.")) {
        item { SCard(tl("Thèmes", "Themes"), "wand.and.stars") { ThemePicker(trophies) } }
        item { AccentCard() }
        item {
            LinkCard("textformat.size", tl("Affichage personnalisé", "Custom display"),
                tl("Taille et graisse du texte, contraste, courbes, doses, animations, vibrations, mode démo", "Text size and weight, contrast, curves, doses, animations, haptics, demo mode")) { nav.navigate("display") }
        }
        item {
            SCard(tk("profile.appearance"), "paintpalette") {
                SegmentedRow(APPEARANCES, s.appearance) { v -> app.prefs.update { it.copy(appearance = v) } }
                Text(tk("common.color"), style = MaterialTheme.typography.labelLarge.bold, color = p.secondary)
                AdaptiveGrid(PRESETS, 74.dp, 10.dp) { pr ->
                    val on = s.fantasy.isEmpty() && s.hue == pr.hue && look.accent.isEmpty()
                    val tint = if (pr.hue < 0) Color(0xFF8C8C8C) else Color.hsl(pr.hue, 0.6f, 0.55f)
                    Column(
                        Modifier.fillMaxWidth().glassClickable(role = Role.RadioButton) {
                            app.prefs.update { it.copy(fantasy = "", hue = pr.hue, look = it.look.copy(accent = "", ground1 = "", ground2 = "", ground3 = "")) }
                        }.controlSurface(p, 18.dp, tint, GlassKind.CONTROL).then(if (on) Modifier.border(2.dp, p.accent, RoundedCornerShape(18.dp)) else Modifier).padding(vertical = 10.dp).semantics { selected = on },
                        Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
                    ) {
                        Text(pr.emoji, fontSize = 22.sp)
                        Text(pr.name, style = MaterialTheme.typography.labelSmall.bold, color = p.foreground, maxLines = 1)
                    }
                }
                Text(tk("common.customHue"), style = MaterialTheme.typography.labelLarge.bold, color = p.secondary)
                Slider(s.hue.coerceAtLeast(0f), { v -> app.prefs.update { it.copy(fantasy = "", hue = v, look = it.look.copy(accent = "")) } }, valueRange = 0f..360f)
                val free = look.accent.isNotEmpty()
                ToggleRow(tl("Couleur d’accent libre", "Free accent colour"), null, free) { on -> app.prefs.updateLook { it.copy(accent = if (on) p.accent.toHex() else "") } }
                if (free) ColorRow(tl("Accent", "Accent"), p.accent) { c -> app.prefs.updateLook { it.copy(accent = c.toHex()) } }
                val grounds = look.ground1.isNotEmpty()
                ToggleRow(tl("Fond personnalisé (aurore)", "Custom background (aurora)"), if (s.fantasy.isEmpty()) null else tl("Passe au thème « Classique ».", "Switches to the “Classic” theme."), grounds && s.fantasy.isEmpty()) { on ->
                    fun hex(c: Color) = c.copy(alpha = 1f).toHex()
                    app.prefs.update { it.copy(fantasy = if (on) "" else it.fantasy, look = if (on) it.look.copy(ground1 = hex(p.blob1), ground2 = hex(p.blob2), ground3 = hex(p.blob3)) else it.look.copy(ground1 = "", ground2 = "", ground3 = "")) }
                }
                if (grounds && s.fantasy.isEmpty()) {
                    ColorRow(tl("Fond 1", "Background 1"), parseHex(look.ground1)) { c -> app.prefs.updateLook { it.copy(ground1 = c.toHex()) } }
                    ColorRow(tl("Fond 2", "Background 2"), parseHex(look.ground2)) { c -> app.prefs.updateLook { it.copy(ground2 = c.toHex()) } }
                    ColorRow(tl("Fond 3", "Background 3"), parseHex(look.ground3)) { c -> app.prefs.updateLook { it.copy(ground3 = c.toHex()) } }
                }
                SliderRow(tl("Intensité des couleurs", "Colour vibrance"), look.vibrance, 0.4f..1.4f, percent(look.vibrance)) { v -> app.prefs.updateLook { it.copy(vibrance = v) } }
            }
        }
        item { SCard(tl("Icône de l’app", "App icon"), "app.badge.fill") { AppIconPicker(trophies) } }
        item {
            SCard("Liquid Glass", "circle.hexagongrid.fill") {
                ToggleRow(tl("Verre transparent (Clear)", "Clear glass"), null, look.clearGlass) { v -> app.prefs.updateLook { it.copy(clearGlass = v) } }
                SliderRow(tl("Teinte du verre", "Glass tint"), look.glassTint, 0f..1f, percent(look.glassTint)) { v -> app.prefs.updateLook { it.copy(glassTint = v) } }
                SliderRow(tl("Arrondi des cartes", "Card corner radius"), look.radius.toFloat(), 10f..40f, "${look.radius} pt") { v -> app.prefs.updateLook { it.copy(radius = v.toInt()) } }
                ToggleRow(tl("Fond aurore animé", "Aurora background"), null, look.aurora) { v -> app.prefs.updateLook { it.copy(aurora = v) } }
                ToggleRow(tk("profile.motion"), null, s.reduceMotion) { v -> app.prefs.update { it.copy(reduceMotion = v) } }
            }
        }
        item {
            SCard(tl("Fond d’écran", "Wallpaper"), "photo.fill") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(photo, Modifier.weight(1f)) { Label(tl("Choisir une photo", "Choose a photo"), "photo.on.rectangle") }
                    if (look.wallpaper > 0) FilledTonalButton({ app.appScope.launch(Dispatchers.IO) { AppWallpaper.set(app, null) } }) { Icon(sf("trash"), tl("Retirer le fond d’écran", "Remove the wallpaper"), Modifier.size(20.dp), tint = p.danger) }
                }
                if (look.wallpaper > 0) {
                    SliderRow(tl("Flou", "Blur"), look.wallpaperBlur, 0f..40f, "${look.wallpaperBlur.toInt()}") { v -> app.prefs.updateLook { it.copy(wallpaperBlur = v) } }
                    SliderRow(tl("Opacité", "Opacity"), look.wallpaperOpacity, 0.1f..1f, percent(look.wallpaperOpacity)) { v -> app.prefs.updateLook { it.copy(wallpaperOpacity = v) } }
                }
            }
        }
        item {
            SCard(tl("Écran d’accueil du téléphone", "Phone home screen"), "square.grid.2x2") {
                Note(tl("Les widgets prennent la matière du thème. Leur contenu reste caché si l’app est verrouillée ou si les notifications masquent leur contenu.", "Widgets take on the theme’s material. Their content stays hidden if the app is locked or notifications hide theirs."))
                val ctx = LocalContext.current
                var manual by remember { mutableStateOf(false) }
                @Composable fun add(label: String, icon: String, type: Class<*>) = LinkRow(icon, label, chevron = false) { manual = !Widgets.pin(ctx, type) }
                add(tl("Session en cours", "Current session"), "waveform.path.ecg", SessionWidget::class.java)
                add(tl("Tolérance", "Tolerance"), "hourglass", ToleranceWidget::class.java)
                add(tl("Contacts TakoApp", "TakoApp contacts"), "person.2.fill", ContactsWidget::class.java)
                // Certains lanceurs n'acceptent pas l'ajout depuis une app.
                if (manual) Note(tl("Appuie longtemps sur ton écran d’accueil, puis choisis « Widgets ».", "Long-press your home screen, then choose “Widgets”."), p.accent)
            }
        }
        item {
            SCard(tl("Substances et fiches", "Substances & cards"), "flask.fill") {
                LinkRow("paintpalette", tl("Couleurs et emojis des substances", "Substance colours and emojis")) { nav.navigate("substancecolors") }
                ToggleRow(tl("Les fiches teintent l’interface à la couleur de la molécule", "Cards tint the interface with the molecule colour"), null, s.more.substanceTint) { v -> app.prefs.updateMore { it.copy(substanceTint = v) } }
                ToggleRow(tl("Léger clignotement sur les fiches dangereuses", "Gentle flash on dangerous cards"), null, s.more.dangerFlash) { v -> app.prefs.updateMore { it.copy(dangerFlash = v) } }
                Note(tl("Le clignotement est coupé si « Supprimer les animations » est activé dans Android.", "The flash is off when Android’s “Remove animations” is on."))
            }
        }
        item { CreditsCard() }
        item { ReplayButtons(nav) }
        item {
            WideButton(tk("common.reset") + " – " + tk("common.theme"), "arrow.counterclockwise", destructive = true) {
                app.appScope.launch(Dispatchers.IO) { AppWallpaper.set(app, null) }
                app.prefs.update { it.copy(fantasy = FantasyTheme.DEFAULT, hue = 36f, appearance = "system", reduceMotion = false, look = Look()) }
            }
        }
    }
}

internal fun percent(v: Float) = "${Math.round(v * 100)} %"

/** Couleur libre : la pastille ouvre la roue. */
@Composable
fun ColorRow(text: String, color: Color, onPick: (Color) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().glassClickable(scale = 1.01f) { open = true }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.semi, color = LocalPalette.current.foreground)
        ColorWell(color)
    }
    if (open) ColorDialog(color, { open = false }, onPick)
}

/** Pastille arc-en-ciel d'un choix de couleur. */
@Composable
fun ColorWell(color: Color, modifier: Modifier = Modifier) = Box(
    modifier.size(30.dp).background(Brush.sweepGradient((0..6).map { Color.hsv((it * 60f) % 360f, 0.85f, 1f) }), CircleShape).padding(4.dp).background(Color.White, CircleShape).padding(2.dp).background(color, CircleShape),
)

@Composable
fun LockBadge(modifier: Modifier = Modifier) = Box(modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape).padding(5.dp)) { Icon(sf("lock.fill"), tl("Verrouillé", "Locked"), Modifier.size(11.dp), tint = Color.White) }

/** « Classique » puis les thèmes complets, à faire défiler. */
@Composable
fun ThemePicker(onTrophies: (() -> Unit)?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val s by app.prefs.settings.collectAsState()
    val won by app.trophies.unlocked.collectAsState()
    var locked by remember { mutableStateOf<FantasyTheme?>(null) }
    val list = remember { listOf<FantasyTheme?>(null) + FantasyTheme.entries }
    LazyRow(Modifier.bleed(16.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it?.id ?: "classic" }) { f ->
            val on = s.fantasy == f?.id.orEmpty()
            val open = remember(won) { f?.unlocked() != false } || on
            val shape = RoundedCornerShape(18.dp)
            Column(
                Modifier.width(76.dp).glassClickable(role = Role.RadioButton) { if (open) app.pickTheme(f?.id) else locked = f }.semantics { selected = on },
                Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
            ) {
                Box {
                    Box(
                        Modifier.size(64.dp).background(Brush.linearGradient(f?.blobs?.map { Color(it) } ?: listOf(p.accent, p.accent.copy(alpha = 0.4f))), shape)
                            .border(if (on) 3.dp else 0.5.dp, if (on) p.accent else p.foreground.copy(alpha = 0.12f), shape),
                        Alignment.Center,
                    ) { Text(f?.emoji ?: "✨", fontSize = 28.sp) }
                    if (!open) LockBadge(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp))
                }
                Text(f?.label ?: tl("Classique", "Classic"), style = MaterialTheme.typography.labelSmall.bold, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    ToggleRow(tl("Changer aussi l’icône de l’app", "Also change the app icon"), null, s.themeIcon) { v -> app.prefs.update { it.copy(themeIcon = v) } }
    locked?.let { f -> ThemeUnlockSheet(f, { locked = null }, onTrophies?.let { go -> { locked = null; go() } }) }
}

/** Thème verrouillé : le trophée qui l'ouvre et le chemin déjà fait. */
@Composable
fun ThemeUnlockSheet(theme: FantasyTheme, onDismiss: () -> Unit, onTrophies: (() -> Unit)?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val trophy = theme.trophy?.let { Trophies.find(it) }
    Sheet(onDismiss, spacing = 18.dp) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
            Box {
                Box(Modifier.size(110.dp).background(Brush.linearGradient(theme.blobs.map { Color(it) }), RoundedCornerShape(28.dp)), Alignment.Center) { Text(theme.emoji, fontSize = 56.sp, lineHeight = 70.sp) }
                Box(Modifier.align(Alignment.BottomEnd).offset(8.dp, 8.dp).shadow(4.dp, CircleShape).background(p.panel, CircleShape).padding(9.dp)) { Icon(sf("lock.fill"), null, Modifier.size(20.dp), tint = p.foreground) }
            }
            Text(tl("Thème ${theme.label}", "${theme.label} theme"), style = t.headlineSmall, color = p.foreground, textAlign = TextAlign.Center)
            Text(tl("Il se débloque en gagnant un trophée.", "Unlock it by earning a trophy."), style = t.bodyMedium, color = p.secondary, textAlign = TextAlign.Center)
        }
        if (trophy != null) TakoCard(radius = 20.dp, padding = 14.dp, spacing = 8.dp) {
            CardTitle(tl("Avec un trophée", "With a trophy"), sf("trophy.fill"))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(trophy.emoji, fontSize = 34.sp, lineHeight = 42.sp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(trophy.title, style = t.titleSmall, color = p.foreground)
                    Text(trophy.detail, style = t.labelMedium, color = p.secondary)
                    LinearProgressIndicator({ app.trophies.progress(trophy) }, Modifier.padding(top = 4.dp))
                }
            }
            if (onTrophies != null) FilledTonalButton(onTrophies) { Text(tl("Voir les trophées", "See trophies"), style = t.labelLarge.bold) }
        }
    }
}

/** Couleur d'accent, quel que soit le thème. */
@Composable
fun AccentCard() {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val s by app.prefs.settings.collectAsState()
    val hex = s.look.accent
    fun set(v: String) = app.prefs.updateLook { it.copy(accent = v) }
    TakoCard(spacing = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(sf("eyedropper.halffull"), null, Modifier.size(20.dp), tint = p.accent)
            Text(tl("Couleur d’accent", "Accent colour"), Modifier.weight(1f), style = t.titleMedium, color = p.foreground)
            if (hex.isNotEmpty()) Text(tl("Celle du thème", "Theme colour"), Modifier.glassClickable { set("") }.padding(4.dp), style = t.labelMedium.bold, color = p.accent)
        }
        Note(tl("Boutons, icônes, courbes et liens prennent cette couleur, quel que soit le thème choisi.", "Buttons, icons, curves and links use this colour, whatever theme you pick."))
        AdaptiveGrid(ACCENTS, 44.dp, 10.dp) { (c, name) ->
            val on = hex.equals(c, true)
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                Box(
                    Modifier.glassClickable(role = Role.RadioButton) { set(c) }.semantics { contentDescription = name; selected = on }.size(40.dp).background(parseHex(c), CircleShape)
                        .border(1.dp, p.foreground.copy(alpha = if (on) 0.6f else 0.12f), CircleShape).padding(3.dp).then(if (on) Modifier.border(3.dp, Color.White.copy(alpha = 0.7f), CircleShape) else Modifier),
                )
            }
        }
        ColorRow(tl("Autre couleur…", "Other colour…"), p.accent) { set(it.toHex()) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(p.accent to onAccent(p.accent), p.accent.copy(alpha = 0.18f) to p.accent).forEach { (bg, ink) ->
                Box(Modifier.size(70.dp, 30.dp).background(bg, CircleShape), Alignment.Center) { Text("Aa", style = t.labelMedium.bold, color = ink) }
            }
            Icon(sf("heart.fill"), null, Modifier.size(20.dp), tint = p.accent)
            Text(hex.ifEmpty { tl("Couleur du thème", "Theme colour") }, style = t.labelMedium.copy(fontFamily = FontFamily.Monospace), color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ReplayButtons(nav: NavHostController) = Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    val app = TakoApp.instance
    WideButton(tl("Revoir l’introduction", "Replay the introduction"), "arrow.counterclockwise.circle") { app.trophies.event(TrophyEvent.ONBOARDING_REPLAY); app.replayIntro.value++ }
    WideButton(tl("Revoir la présentation de la mise à jour", "Replay the update tour"), "play.rectangle.on.rectangle") { nav.navigate("tour") }
}

private val TEXT_SIZES get() = listOf(-2 to tl("Très petit", "Extra small"), -1 to tl("Petit", "Small"), 0 to "Android", 1 to tl("Grand", "Large"), 2 to tl("Très grand", "Extra large"), 3 to tl("Énorme", "Huge"))

/** « Affichage personnalisé » : texte, couleurs, courbes, animations, démonstration. */
@Composable
fun DisplayScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val s by app.prefs.settings.collectAsState()
    val disguise by app.journal.disguise.collectAsState()
    val a = s.more
    val look = s.look
    fun more(f: (Advanced) -> Advanced) = app.prefs.updateMore(f)
    fun look(f: (Look) -> Look) = app.prefs.updateLook(f)
    SettingsPage(nav, tl("Mon TakoLogs", "My TakoLogs"), tl("Affichage personnalisé", "Custom display"), "textformat.size") {
        item { AccentCard() }
        item {
            SCard(tl("Texte", "Text")) {
                PickRow(tl("Taille du texte", "Text size"), TEXT_SIZES, a.textSize) { v -> more { it.copy(textSize = v) } }
                ToggleRow(tl("Texte en gras", "Bold text"), null, a.boldText) { v -> more { it.copy(boldText = v) } }
                ToggleRow(tl("Contraste renforcé (texte secondaire plus foncé)", "Higher contrast (darker secondary text)"), null, a.highContrast) { v -> more { it.copy(highContrast = v) } }
                Text(tl("Aperçu : Le journal reste sur ton téléphone.", "Preview: your journal stays on your phone."), style = MaterialTheme.typography.bodyLarge, color = p.secondary)
            }
        }
        item {
            SCard(tl("Couleurs et surfaces", "Colours & surfaces")) {
                SegmentedRow(APPEARANCES, s.appearance) { v -> app.prefs.update { it.copy(appearance = v) } }
                SliderRow(tl("Intensité des couleurs", "Colour vibrance"), look.vibrance, 0.4f..1.4f, percent(look.vibrance)) { v -> look { it.copy(vibrance = v) } }
                SliderRow(tl("Teinte du verre", "Glass tint"), look.glassTint, 0f..1f, percent(look.glassTint)) { v -> look { it.copy(glassTint = v) } }
                SliderRow(tl("Arrondi des cartes", "Card corner radius"), look.radius.toFloat(), 10f..40f, "${look.radius} pt") { v -> look { it.copy(radius = v.toInt()) } }
                ToggleRow(tl("Verre transparent (Clear)", "Clear glass"), null, look.clearGlass) { v -> look { it.copy(clearGlass = v) } }
                ToggleRow(tl("Fond aurore animé", "Animated aurora background"), null, look.aurora) { v -> look { it.copy(aurora = v) } }
            }
        }
        item {
            SCard(tl("Accueil et sessions", "Home & sessions")) {
                ToggleRow(tl("Message de bienvenue avec ton prénom", "Welcome message with your name"), null, a.homeGreeting) { v -> more { it.copy(homeGreeting = v) } }
                SliderRow(tl("Hauteur de la courbe d’une session", "Session curve height"), a.curveHeight.toFloat(), 90f..260f, "${a.curveHeight} pt") { v -> more { it.copy(curveHeight = v.toInt()) } }
                ToggleRow(tl("Courbe à la couleur de la substance", "Curve in the substance colour"), null, s.curveSubstanceColors) { v -> app.prefs.update { it.copy(curveSubstanceColors = v) } }
                StepRow(tl("Décimales des doses : ${a.maxDecimals}", "Dose decimals: ${a.maxDecimals}"), a.maxDecimals, 0..3) { v -> more { it.copy(maxDecimals = v) } }
                ToggleRow(tl("Mode discret : masquer les doses dans les sessions", "Discreet mode: hide doses in sessions"), null, a.discreetDoses) { v -> more { it.copy(discreetDoses = v) } }
            }
        }
        item {
            SCard(tl("Mouvement et retours", "Motion & feedback")) {
                ToggleRow(tl("Animation de lancement", "Launch animation"), null, a.launchIntro) { v -> more { it.copy(launchIntro = v) } }
                ToggleRow(tl("Animations de l’interface", "Interface animations"), null, a.uiAnimations) { v -> more { it.copy(uiAnimations = v) } }
                ToggleRow(tl("Molécules en fond", "Molecules in the background"), null, s.molecules) { v -> app.prefs.update { it.copy(molecules = v) } }
                ToggleRow(tl("Particules des thèmes", "Theme particles"), null, s.particles) { v -> app.prefs.update { it.copy(particles = v) } }
                ToggleRow(tl("Retour haptique (vibrations)", "Haptic feedback"), null, a.haptics) { v -> more { it.copy(haptics = v) } }
                ToggleRow(tl("Clignotement des fiches dangereuses", "Flash on dangerous cards"), null, a.dangerFlash) { v -> more { it.copy(dangerFlash = v) } }
                ToggleRow(tl("Fiches teintées à la couleur de la molécule", "Cards tinted with the molecule colour"), null, a.substanceTint) { v -> more { it.copy(substanceTint = v) } }
            }
        }
        if (disguise != Disguise.DECOY) item {
            SCard(tl("Mode démonstration", "Demo mode")) {
                ToggleRow(tl("Afficher un journal de démonstration", "Show a demo journal"), null, disguise == Disguise.DEMO) { v -> app.journal.disguise(if (v) Disguise.DEMO else Disguise.NONE) }
                Note(tl("Pour présenter l’app (capture, salon, proche, structure de RdR) : 45 jours de données factices et sobres — café, thé, un verre au dîner, CBD, sommeil, antidouleurs, sevrage tabagique. Ton vrai journal reste caché et intact, la synchronisation et les partages sont coupés. La démo s’arrête aussi au prochain lancement.",
                    "To show the app (screenshots, events, friends, harm-reduction services): 45 days of sober fake data. Your real journal stays hidden and untouched; sync and sharing are off. The demo also ends at next launch."))
                if (disguise == Disguise.DEMO) FilledTonalButton({ app.journal.newDemo() }) { Label(tl("Générer d’autres données", "Generate new data"), "dice.fill") }
            }
        }
        item {
            SCard(tl("Aller plus loin", "Go further")) {
                LinkRow("paintbrush.fill", tl("Thèmes, icône et fond d’écran", "Themes, icon & wallpaper")) { nav.navigate("customize") { launchSingleTop = true } }
                LinkRow("paintpalette", tl("Couleurs et emojis des substances", "Substance colours and emojis")) { nav.navigate("substancecolors") }
                LinkRow("sparkles", tl("Animations en détail", "Animations in detail")) { nav.navigate("advanced/animations") }
                LinkRow("speedometer", tl("Mode compatibilité et performances", "Compatibility & performance")) { nav.navigate("advanced/performance") }
            }
        }
        item {
            WideButton(tl("Rétablir l’affichage par défaut", "Reset display to default"), "arrow.counterclockwise", destructive = true) {
                app.prefs.update { it.copy(look = it.look.copy(accent = ""), more = it.more.copy(textSize = 0, boldText = false, highContrast = false, haptics = true, launchIntro = true, curveHeight = 130, maxDecimals = 2, discreetDoses = false, homeGreeting = true)) }
            }
        }
    }
}

/** Couleur et emoji de chaque substance déjà notée ou en favori. */
@Composable
fun SubstanceColorsScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val db by app.journal.db.collectAsState()
    val favorites by app.prefs.favorites.collectAsState()
    val colors by app.prefs.colors.collectAsState()
    val emojis by app.prefs.emojis.collectAsState()
    val names by app.prefs.nicknames.collectAsState()
    var q by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Substance?>(null) }
    val list = remember(q, db, favorites) {
        if (q.isNotBlank()) app.catalog.search(q, limit = 30)
        else (app.journal.allIngestions.mapNotNull { app.catalog.substance(it.slug) ?: app.catalog.find(it.substanceName) } + favorites.mapNotNull { app.catalog.substance(it) }).distinctBy { it.slug }
    }
    fun colorOf(s: Substance) = parseHex(app.prefs.colorHex(s, s.name) ?: app.catalog.categoryColor(s.category), p.accent)
    SettingsPage(nav, tl("Personnalisation", "Customisation"), tl("Couleurs des substances", "Substance colours"), "paintpalette.fill",
        tl("La couleur sert sur les courbes, les puces et les partages.", "The colour is used on curves, chips and shares.")) {
        item { GlassField(q, { q = it }, tk("common.search"), icon = sf("magnifyingglass")) }
        if (list.isEmpty()) item { EmptyState(sf("paintpalette"), tl("Cherche une substance pour la personnaliser.", "Search a substance to customise it.")) }
        items(list, key = { it.slug }) { s ->
            val color = remember(colors, s) { colorOf(s) }
            TakoCard(radius = 20.dp, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SubstanceBadge(remember(emojis, s) { app.prefs.emoji(s, s.name) }, color, 40.dp)
                    Text(remember(names, s) { app.prefs.displayName(s.name, s) }, Modifier.weight(1f), style = t.titleMedium, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    ColorWell(color, Modifier.glassClickable(label = tl("Changer la couleur", "Change colour")) { editing = s })
                    FilledTonalButton({ nav.navigate("substylesheet/${s.slug}") }, contentPadding = PaddingValues(8.dp)) { Icon(sf("face.smiling"), tl("Emoji et surnom", "Emoji and nickname"), Modifier.size(20.dp)) }
                }
            }
        }
        if (colors.isNotEmpty()) item { WideButton(tl("Réinitialiser toutes les couleurs", "Reset all colours"), destructive = true) { colors.keys.toList().forEach { app.prefs.setColor(it, null) } } }
    }
    editing?.let { s -> ColorDialog(colorOf(s), { editing = null }) { app.prefs.setColor(s.slug, it.toHex()) } }
}
