package com.takohelp.takologs.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Texture
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Wallpaper
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.FilledTonalButton
import androidx.compose.material3.Icon
import com.takohelp.takologs.ui.kit.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.takohelp.takologs.ui.kit.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.takohelp.takologs.TakoActivity
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.notify.Notifier
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.inkOn
import com.takohelp.takologs.ui.themePresets
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Version de la présentation : l'augmenter la rejoue une fois après la mise à jour. */
const val TOUR_VERSION = 62

private class Stop(val icon: ImageVector, val title: String, val text: String)

private fun stops() = listOf(
    Stop(Icons.Default.AutoAwesome, tl("Bienvenue dans la 60.2", "Welcome to 60.2"), tl(
        "TakoLogs s’habille de cuir noir, de coutures beiges et de soie noire. Et TakoApp arrive sur Android : messages chiffrés, vocaux, appels et un Salon public. Suis la courbe : chaque arrêt est une nouveauté.",
        "TakoLogs now wears black leather, beige stitching and black silk. And TakoApp comes to Android: encrypted messages, voice notes, calls and a public Salon. Follow the curve: every stop is something new.")),
    Stop(Icons.Default.Texture, tl("Une matière par thème", "A material for every theme"), tl(
        "Cuir, carbone, métal brossé, lin, velours, papier… Les cartes, les boutons, les barres et les bulles prennent la matière du thème à la place du verre. Tu préférais l’ancienne tenue ? Choisis Camel.",
        "Leather, carbon, brushed metal, linen, velvet, paper… Cards, buttons, bars and bubbles take on the theme’s material instead of glass. Liked the old look better? Pick Camel.")),
    Stop(Icons.Default.AutoAwesome, tl("TakoAI fait les choses pour toi", "TakoAI does things for you"), tl(
        "« Ajoute 100 mg de caféine », « Rappelle-moi dans 30 min de boire de l’eau », « Mets l’app en violet » : TakoAI s’en occupe, et chaque action se défait d’un geste. Ton journal n’accompagne tes questions que si tu l’acceptes.",
        "“Add 100 mg of caffeine”, “Remind me in 30 min to drink water”, “Make the app purple”: TakoAI handles it, and every action can be undone in one tap. Your journal only goes with your questions if you agree.")),
    Stop(Icons.Default.Mic, tl("Messages vocaux", "Voice messages"), tl(
        "Touche le micro dans une discussion : un vocal de deux minutes au plus, avec sa forme d’onde et la lecture en 1×, 1,5× ou 2×. Il est chiffré de bout en bout comme le reste.",
        "Tap the mic in a chat: a voice message up to two minutes, with its waveform and 1×, 1.5× or 2× playback. It’s end-to-end encrypted like everything else.")),
    Stop(Icons.AutoMirrored.Filled.Send, tl("Envoyer une session", "Send a session"), tl(
        "Depuis une discussion ou depuis la session elle-même. Tes contacts habituels sont proposés d’abord ; tu choisis d’inclure les doses ou non, et tu peux l’envoyer à plusieurs personnes.",
        "From a chat or from the session itself. Your usual contacts come first; you choose whether to include doses, and you can send it to several people.")),
    Stop(Icons.Default.Call, tl("Appels chiffrés", "Encrypted calls"), tl(
        "Appel vocal ou vidéo, chiffré de bout en bout, avec un code de 4 emojis à comparer. L’app doit être ouverte des deux côtés, l’autre personne peut voir ton adresse IP, et certains réseaux bloquent l’appel direct.",
        "Voice or video call, end-to-end encrypted, with a 4-emoji code to compare. The app must be open on both sides, the other person can see your IP address, and some networks block direct calls.")),
    Stop(Icons.Default.Wallpaper, tl("Fonds d’écran", "Wallpapers"), tl(
        "Un fond pour toutes tes discussions ou pour une seule : motifs, dégradés, couleurs unies, ou ta propre photo, qui reste sur ton téléphone.",
        "A wallpaper for all your chats or just one: patterns, gradients, solid colours, or your own photo, which stays on your phone.")),
    Stop(Icons.Default.Groups, tl("Le Salon", "The Salon"), tl(
        "Un fil public où chacun partage une photo, un texte, une session (sans doses par défaut), un temps fort ou un trophée. On aime, on signale, on masque un auteur ; trois signalements masquent une publication en attendant l’équipe.",
        "A public feed where everyone shares a photo, a text, a session (no doses by default), a highlight or a trophy. Like, report, hide an author; three reports hide a post until the team reviews it.")),
    Stop(Icons.Default.TouchApp, tl("Raccourcis et alertes", "Shortcuts and alerts"), tl(
        "Tes contacts en un geste : un bloc sur l’accueil, l’appui long sur l’icône de l’app et un widget. Et la cloche d’une session partagée te prévient quand un autre membre ajoute une prise.",
        "Your contacts in one tap: a home block, the long-press on the app icon and a widget. And a shared session’s bell alerts you when another member adds a dose.")),
    Stop(Icons.Default.Palette, tl("Nouveaux thèmes", "New themes"), tl(
        "Android reprend les couleurs de ton fond d’écran. Léopard, Encyclopédie, Archives, Futuriste (l’app devient transparente et épurée) et Rétro 1 bit se débloquent chacun avec un trophée.",
        "Android picks up your wallpaper’s colours. Leopard, Encyclopedia, Archives, Futuristic (the app turns transparent and minimal) and 1-bit Retro each unlock with a trophy.")),
    Stop(Icons.Default.History, tl("Logs plus rapides", "Faster logging"), tl(
        "Reprends la dernière prise ou une habituelle en un appui, note une prise sur un intervalle (21 h → 21 h 30), choisis ton café par marque, ta forme de cannabis, et retrouve plus de médicaments.",
        "Re-log the last dose or a usual one in a tap, log a dose over a time span (9 pm → 9:30 pm), pick your coffee by brand, your form of cannabis, and find more medications.")),
    Stop(Icons.Default.AutoStories, tl("Une encyclopédie plus riche", "A richer encyclopedia"), tl(
        "Chaque substance a sa propre courbe, d’après les durées par voie de PsychonautWiki, et sa molécule animée sur la fiche. Le blog arrive aussi, avec des articles en blocs numérotés.",
        "Each substance has its own curve, from PsychonautWiki’s per-route durations, and its animated molecule on the page. The blog is here too, with articles in numbered blocks.")),
    Stop(Icons.Default.NotificationsActive, tl("Les alertes", "Alerts"), tl(
        "Messages, vocaux, prises d’une session suivie : autorise les notifications pour ne rien manquer. Tu peux masquer leur contenu dans les réglages.",
        "Messages, voice notes, doses in a followed session: allow notifications to miss nothing. You can hide their content in settings.")),
    Stop(Icons.Default.Favorite, tl("C’est à toi", "It’s yours"), tl(
        "TakoLogs n’encourage rien : il note, il prévient, il aide à ralentir. En cas de malaise, appelle le 15 ou le 112.",
        "TakoLogs encourages nothing: it logs, it warns, it helps you slow down. In an emergency, call your local emergency number.")),
)

/** Présentation de la version : un point avance d'arrêt en arrêt sur une courbe de session. `onOpen` reçoit une page de l'app. */
@Composable
fun TourScreen(onClose: () -> Unit, onOpen: (String) -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val scope = rememberMainScope()
    val s by app.prefs.settings.collectAsState()
    val stops = remember { stops() }
    val pager = rememberPagerState { stops.size }
    val step = pager.currentPage
    fun go(i: Int) { scope.launch { if (s.reduceMotion) pager.scrollToPage(i) else pager.animateScrollToPage(i) } }
    BackHandler(step > 0) { go(step - 1) }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TourCurve(stops, { pager.currentPage + pager.currentPageOffsetFraction }, step)
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stops[i].title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge, color = p.foreground)
                // Dans une carte : le texte reste net quel que soit le fond du thème.
                TakoCard(spacing = 14.dp) {
                    Text(stops[i].text, style = MaterialTheme.typography.bodyLarge, color = p.foreground.copy(alpha = 0.86f))
                    Control(i, onOpen)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 6.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClose) { Text(tl("Passer", "Skip"), color = p.secondary) }
            Box(Modifier.weight(1f))
            if (step > 0) IconButton({ go(step - 1) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tl("Étape précédente", "Previous step"), tint = p.foreground) }
            Button({ if (step < stops.size - 1) go(step + 1) else onClose() }) { Text(if (step < stops.size - 1) tl("Suivant", "Next") else tl("C’est parti", "Let’s go")) }
        }
    }
}

/** Montée, pic, plateau, descente : la même forme que les courbes de session. */
private fun curve(w: Float, h: Float) = Path().apply {
    moveTo(0f, h); lineTo(w * 0.10f, h)
    cubicTo(w * 0.22f, h * 0.95f, w * 0.28f, h * 0.2f, w * 0.40f, h * 0.16f)
    cubicTo(w * 0.48f, h * 0.12f, w * 0.54f, h * 0.3f, w * 0.62f, h * 0.3f)
    cubicTo(w * 0.78f, h * 0.3f, w * 0.88f, h * 0.84f, w, h * 0.86f)
}

@Composable
private fun TourCurve(stops: List<Stop>, at: () -> Float, step: Int) {
    val p = LocalPalette.current
    val label = tl("Étape ${step + 1} sur ${stops.size}", "Step ${step + 1} of ${stops.size}")
    Column(Modifier.fillMaxWidth().padding(horizontal = 30.dp).padding(top = 34.dp).semantics(mergeDescendants = true) { contentDescription = label }) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(130.dp)) {
            val density = LocalDensity.current
            val w = constraints.maxWidth.toFloat(); val h = with(density) { 110.dp.toPx() }
            val path = remember(w, h) { curve(w, h) }
            val measure = remember(path) { PathMeasure().apply { setPath(path, false) } }
            val marks = remember(path) { stops.indices.map { measure.getPosition(measure.length * it / (stops.size - 1)) } }
            fun now() = (at() / (stops.size - 1)).coerceIn(0f, 1f) * measure.length
            Canvas(Modifier.fillMaxSize()) {
                val line = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
                drawPath(path, p.foreground.copy(alpha = 0.16f), style = line)
                drawPath(Path().also { measure.getSegment(0f, now(), it, true) }, p.accent, style = line)
                marks.forEachIndexed { i, o -> drawCircle(if (i <= at()) p.accent else p.background, 5.dp.toPx(), o); drawCircle(p.accent.copy(alpha = 0.6f), 5.dp.toPx(), o, style = Stroke(1.5.dp.toPx())) }
            }
            val r = with(density) { 24.dp.toPx() }
            Box(Modifier.offset { val o: Offset = measure.getPosition(now()); IntOffset((o.x - r).roundToInt(), (o.y - r).roundToInt()) }.size(48.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) {
                Icon(stops[step].icon, null, Modifier.size(24.dp), tint = inkOn(p.accent))
            }
        }
        Text("${step + 1} / ${stops.size}", Modifier.padding(top = 14.dp).align(Alignment.CenterHorizontally), style = MaterialTheme.typography.labelMedium, color = p.secondary)
    }
}

/** Chaque arrêt donne accès à ce qu'il présente. */
@Composable
private fun Control(i: Int, open: (String) -> Unit) {
    val app = TakoApp.instance
    val ctx = LocalContext.current
    val s by app.prefs.settings.collectAsState()
    val user by app.account.user.collectAsState()
    @Composable fun link(label: String, page: String) = FilledTonalButton({ open(page) }, Modifier.fillMaxWidth()) { Text(label) }
    when (i) {
        1 -> link(tl("Mon TakoLogs", "My TakoLogs"), "customize")
        2 -> link(tl("Ouvrir TakoAI", "Open TakoAI"), "takoai")
        3, 4 -> link(tl("Ouvrir TakoApp", "Open TakoApp"), "chat")
        5 -> if (user == null) link(tl("Me connecter pour appeler", "Sign in to call"), "account") else link(tl("Mes contacts", "My contacts"), "contacts")
        6 -> link(tl("Choisir un fond d’écran", "Choose a wallpaper"), "wallpaper?user=")
        7 -> link(tl("Découvrir le Salon", "Discover the Salon"), "salon")
        8 -> link(tl("Mes contacts", "My contacts"), "contacts")
        9 -> {
            ThemePicker(null)
        }
        10 -> link(tl("Ajouter une prise", "Add a dose"), "add?exp=&slug=")
        11 -> { link(tl("Ouvrir l’encyclopédie", "Open the encyclopedia"), "substances"); link(tl("Lire le blog", "Read the blog"), "blog") }
        12 -> {
            var on by remember { mutableStateOf(Notifier.canPost(ctx)) }
            LifecycleResumeEffect(Unit) { on = Notifier.canPost(ctx); onPauseOrDispose { } }
            FilledTonalButton({ (ctx as? TakoActivity)?.askNotificationPermission() }, Modifier.fillMaxWidth(), enabled = !on) { Text(if (on) tl("Notifications activées", "Notifications on") else tl("Autoriser les notifications", "Allow notifications")) }
        }
    }
}

/** Montrée une fois : à la mise à jour, ou après le premier lancement. */
@Composable
fun FirstTour(onOpen: (String) -> Unit) {
    val app = TakoApp.instance
    fun seen() = app.prefs.update { it.copy(tour = TOUR_VERSION) }
    TourScreen({ seen() }) { onOpen(it); seen() }
}
