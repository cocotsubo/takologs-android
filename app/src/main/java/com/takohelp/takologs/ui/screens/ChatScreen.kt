package com.takohelp.takologs.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.ChatTurn
import com.takohelp.takologs.core.Images
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.BubbleShape
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.LocalReduceMotion
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoIcons
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.chatSurface
import com.takohelp.takologs.ui.inkOn
import com.takohelp.takologs.ui.kit.DropdownMenu
import com.takohelp.takologs.ui.kit.DropdownMenuItem
import com.takohelp.takologs.ui.kit.FilledTonalButton
import com.takohelp.takologs.ui.kit.GlassIconButton
import com.takohelp.takologs.ui.kit.IconButton
import com.takohelp.takologs.ui.kit.LazyColumn
import com.takohelp.takologs.ui.kit.LocalPageInsets
import com.takohelp.takologs.ui.kit.Sheet
import com.takohelp.takologs.ui.kit.ToggleRow
import com.takohelp.takologs.ui.kit.WideButton
import com.takohelp.takologs.ui.kit.dimmed
import com.takohelp.takologs.ui.kit.rememberPhotoPicker
import com.takohelp.takologs.ui.kit.sf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Tako AI, une discussion de TakoApp (Features/Chat.swift de l'app iPhone). Ce que l'assistant comprend et fait : core/TakoAssistant.kt.

/** Portrait de l'assistant : la courbe TakoLogs sur l'accent, une étincelle en coin. */
@Composable
fun TakoAIAvatar(size: Dp) {
    val p = LocalPalette.current
    Box(Modifier.size(size).clearAndSetSemantics { }) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(p.accent, p.accent.copy(alpha = 0.55f))), CircleShape), Alignment.Center) { Icon(TakoIcons.Curve, null, Modifier.size(size * 0.56f), tint = inkOn(p.accent)) }
        Box(Modifier.align(Alignment.BottomEnd).offset(size * 0.05f, size * 0.05f).size(size * 0.36f).background(p.background, CircleShape), Alignment.Center) { Icon(sf("sparkles"), null, Modifier.size(size * 0.26f), tint = p.accent) }
    }
}

@Composable
fun TakoAIScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val tako = app.assistant
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val scope = rememberMainScope()
    val turns by tako.turns.collectAsState()
    val busy by tako.busy.collectAsState()
    val draft by tako.draft.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var log by remember { mutableStateOf(false) }

    fun send(text: String, photo: ByteArray? = null) { scope.launch { tako.send(text, photo)?.let { nav.navigate(it) { launchSingleTop = true } } } }
    LaunchedEffect(draft) { draft?.let { tako.draft.value = null; send(it) } }
    val pick = rememberPhotoPicker { data ->
        val jpg = Images.jpeg(data, 960, 0.72, 900_000)
        withContext(Dispatchers.Main) {
            send(tl("Décris ce qu’on voit sur cette photo (poudre, cristaux, comprimé) et donne un ordre de grandeur en mg. Rappelle que c’est approximatif.", "Describe what this photo shows (powder, crystals, pill) and give a rough amount in mg. Remind me it’s approximate."), jpg)
        }
    }

    TakoScreen("Tako AI", { nav.popBackStack() }, actions = {
        Box {
            IconButton({ menu = true }) { Icon(sf("ellipsis"), tl("Options", "Options"), tint = p.foreground) }
            DropdownMenu(menu, { menu = false }) {
                @Composable fun entry(label: String, f: () -> Unit) = DropdownMenuItem({ Text(label) }, { menu = false; f() })
                entry(tl("Actions de TakoAI", "TakoAI actions")) { log = true }
                entry(if (settings.aiJournalConsent) tl("Retirer l’accès à mon journal", "Remove access to my journal") else tl("Autoriser l’accès à mon journal", "Allow access to my journal")) { app.prefs.update { it.copy(aiJournalConsent = !it.aiJournalConsent) } }
                if (turns.isNotEmpty()) entry(tl("Effacer la discussion", "Clear chat")) { tako.clear() }
            }
        }
    }, middle = {
        Row(Modifier.semantics(mergeDescendants = true) { heading() }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            TakoAIAvatar(34.dp)
            Column {
                Text("Tako AI", style = t.titleSmall.copy(fontWeight = FontWeight.Bold), color = p.foreground, maxLines = 1)
                Text(if (busy) tl("écrit…", "typing…") else tl("réduction des risques", "harm reduction"), style = t.labelSmall, color = if (busy) p.accent else p.secondary, maxLines = 1)
            }
        }
    }) {
        // La barre du bas n'est pas affichée ici : seule la place de l'en-tête compte, le champ de saisie se réserve la sienne.
        val top = LocalPageInsets.current.calculateTopPadding()
        CompositionLocalProvider(LocalPageInsets provides PaddingValues(top = top)) {
            Column(Modifier.fillMaxSize().imePadding()) {
                val list = rememberLazyListState()
                LaunchedEffect(turns.size, busy) { if (turns.isNotEmpty()) list.animateScrollToItem(0) }
                if (turns.isEmpty()) LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { SectionHeader(tk("chat.kicker"), if (settings.name.isBlank()) tk("chat.hello") else tl("Salut ${settings.name}, je suis Tako.", "Hi ${settings.name}, I’m Tako."), tk("chat.helloBody"), sf("sparkles")) }
                    items(suggestions()) { s -> WideButton(s) { send(s) } }
                    item {
                        TakoCard {
                            ToggleRow(
                                tl("Accès à mon journal", "Access to my journal"),
                                tl("Tes dernières prises et ton profil partent alors avec ta question, pour une réponse adaptée. Sans ton accord, rien n’est envoyé.", "Your recent doses and profile are then sent with your question, for a tailored answer. Without your consent, nothing is sent."),
                                settings.aiJournalConsent,
                            ) { v -> app.prefs.update { it.copy(aiJournalConsent = v) } }
                        }
                    }
                    item { Text(tk("chat.disclaimer"), Modifier.padding(horizontal = 4.dp), style = t.labelMedium, color = p.secondary) }
                } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(12.dp), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
                    if (busy) item(key = "busy") { Typing() }
                    items(turns.asReversed(), key = { it.id }) { turn -> Bubble(turn, turn === turns.last(), { nav.navigate(it) { launchSingleTop = true } }) { tako.undo(turn) } }
                }
                Composer(input, { input = it }, busy, pick) { val q = input; input = ""; send(q) }
            }
        }
    }
    if (log) ActionsSheet { log = false }
}

/** Idées de questions, selon ce qui se passe. */
private fun suggestions(): List<String> {
    val live = TakoApp.instance.journal.liveSession()?.active?.lastOrNull()?.ingestion?.substanceName
    return listOfNotNull(
        live?.let { tl("Où j’en suis avec $it ?", "Where am I with $it?") }, tl("Ajoute 100 mg de caféine", "Add 100 mg of caffeine"), tk("chat.s3"),
        if (live != null) tl("J’évite quoi pendant ma session ?", "What should I avoid during my session?") else tl("MDMA et alcool, c’est risqué ?", "Is MDMA with alcohol risky?"),
        tl("Rappelle-moi dans 30 min de boire de l’eau", "Remind me in 30 min to drink water"), tl("Mets l’app en violet", "Make the app purple"),
    )
}

/** **gras**, *italique* : la seule mise en forme que TakoAI utilise. */
internal fun inlineMarks(s: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    for (m in Regex("\\*\\*(.+?)\\*\\*|(?<![\\w*])\\*([^*\\s][^*\\n]*?)\\*(?![\\w*])").findAll(s)) {
        append(s, i, m.range.first)
        if (m.groups[1] != null) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) } else withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(m.groupValues[2]) }
        i = m.range.last + 1
    }
    append(s, i, s.length)
}

private fun linkLabel(route: String): String = when {
    route.startsWith("session/") -> tk("chat.seeLog")
    route == "resources" -> tl("Aide et urgences", "Help and emergencies")
    route == "developer" -> tl("Ouvrir l’espace développeur", "Open the developer space")
    route == "trophies" -> tl("Voir les trophées", "See trophies")
    route == "stats" -> tl("Voir mes statistiques", "See my stats")
    route == "customize" -> tl("Changer d’habillage", "Change the look")
    else -> tl("Ouvrir", "Open")
}

@Composable
private fun Bubble(turn: ChatTurn, last: Boolean, open: (String) -> Unit, undo: () -> Unit) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val mine = turn.mine
    val ink = if (mine) inkOn(p.accent) else p.foreground
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), if (mine) Alignment.End else Alignment.Start) {
        Column(
            Modifier.widthIn(max = 330.dp).chatSurface(BubbleShape(mine, true), if (mine) p.accent else null)
                .padding(start = if (mine) 14.dp else 20.dp, end = if (mine) 20.dp else 14.dp, top = 10.dp, bottom = 8.dp),
            Arrangement.spacedBy(6.dp),
        ) {
            turn.photo?.let { data ->
                val img by produceState<ImageBitmap?>(null, turn.id) { value = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(data, 0, data.size)?.asImageBitmap() } }
                img?.let { Image(it, tl("Photo envoyée", "Photo sent"), Modifier.size(200.dp, 132.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop) }
            }
            SelectionContainer { Text(remember(turn.content) { inlineMarks(turn.content) }, style = t.bodyMedium, color = ink) }
            Text(L10n.time(turn.at), Modifier.align(Alignment.End), style = t.labelSmall, color = ink.copy(alpha = 0.6f))
        }
        if (!mine && (turn.link != null || last && turn.added.isNotEmpty())) Row(Modifier.padding(start = 8.dp), Arrangement.spacedBy(8.dp)) {
            turn.link?.let { route -> FilledTonalButton({ open(route) }) { Text(linkLabel(route)) } }
            if (last && turn.added.isNotEmpty()) FilledTonalButton(undo) { Text(tl("Annuler l’ajout", "Undo")) }
        }
    }
}

/** Trois points qui respirent pendant que la réponse arrive. */
@Composable
private fun Typing() {
    val p = LocalPalette.current
    val still = LocalReduceMotion.current
    val beat = rememberInfiniteTransition(label = "typing")
    val at by beat.animateFloat(0f, 1f, infiniteRepeatable(tween(1_200), RepeatMode.Restart), label = "dot")
    Row(
        Modifier.chatSurface(BubbleShape(mine = false, tail = true)).padding(start = 20.dp, end = 14.dp, top = 14.dp, bottom = 14.dp).semantics { contentDescription = tl("Tako réfléchit…", "Tako is thinking…") },
        Arrangement.spacedBy(5.dp),
    ) {
        repeat(3) { i ->
            val d = ((at - i * 0.18f) % 1f + 1f) % 1f
            Box(Modifier.size(8.dp).alpha(if (still) 0.6f else 0.3f + 0.7f * (1f - kotlin.math.abs(d - 0.25f) * 4f).coerceIn(0f, 1f)).background(p.accent, CircleShape))
        }
    }
}

@Composable
private fun Composer(text: String, onText: (String) -> Unit, busy: Boolean, onPhoto: () -> Unit, onSend: () -> Unit) {
    val p = LocalPalette.current
    val ready = text.isNotBlank() && !busy
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        GlassIconButton({ if (!busy) onPhoto() }, size = 46.dp, label = tl("Joindre une photo", "Attach a photo")) { Icon(sf("camera.fill"), null, Modifier.size(22.dp)) }
        Box(Modifier.weight(1f).heightIn(min = 46.dp).chatSurface(RoundedCornerShape(23.dp)).padding(horizontal = 16.dp, vertical = 12.dp), Alignment.CenterStart) {
            if (text.isEmpty()) Text(tk("chat.placeholder"), style = MaterialTheme.typography.bodyLarge, color = p.secondary, maxLines = 1)
            BasicTextField(
                text, onText, Modifier.fillMaxWidth().semantics { contentDescription = tl("Écrire à Tako", "Write to Tako") }, textStyle = MaterialTheme.typography.bodyLarge.copy(color = p.foreground),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), maxLines = 5, cursorBrush = SolidColor(p.accent),
            )
        }
        GlassIconButton({ if (ready) onSend() }, Modifier.dimmed(!ready, 0.5f), 46.dp, prominent = true, label = tk("chat.send")) { Icon(sf("arrow.up"), null, Modifier.size(22.dp)) }
    }
}

/** Tout ce que l'assistant a changé dans l'app, du plus récent au plus ancien. */
@Composable
private fun ActionsSheet(onDismiss: () -> Unit) {
    val tako = TakoApp.instance.assistant
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val list by tako.actions.collectAsState()
    Sheet(onDismiss, tl("Actions de TakoAI", "TakoAI actions")) {
        if (list.isEmpty()) Text(tl("TakoAI n’a encore rien modifié.", "TakoAI hasn’t changed anything yet."), style = t.bodyMedium, color = p.secondary)
        list.take(60).forEach { a ->
            Column {
                Text(a.text, style = t.bodyMedium, color = p.foreground)
                Text(L10n.dateTime(a.at), style = t.labelSmall, color = p.secondary)
            }
        }
        if (list.isNotEmpty()) WideButton(tl("Effacer cette liste", "Clear this list"), "trash", destructive = true) { tako.clearActions() }
    }
}
