package com.takohelp.takologs.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import com.takohelp.takologs.ui.kit.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import com.takohelp.takologs.ui.kit.DropdownMenu
import com.takohelp.takologs.ui.kit.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.takohelp.takologs.ui.kit.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.takohelp.takologs.ui.kit.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.ChatMessage
import com.takohelp.takologs.core.ChatStore
import com.takohelp.takologs.core.Images
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.VoicePlayer
import com.takohelp.takologs.core.VoiceRecorder
import com.takohelp.takologs.core.Waveform
import com.takohelp.takologs.core.SessionCard as SessionSummaryCard
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.BubbleShape
import com.takohelp.takologs.ui.ChatBackdrop
import com.takohelp.takologs.ui.ChatDates
import com.takohelp.takologs.ui.ContactAvatar
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.ReadTicks
import com.takohelp.takologs.ui.chatSurface
import com.takohelp.takologs.ui.inkOn
import com.takohelp.takologs.ui.rememberFileImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Une discussion : la liste défile sous un en-tête en bulles et une barre de saisie flottante. */
@Composable
fun ConversationScreen(nav: NavHostController, peer: String) {
    val app = TakoApp.instance
    val chat = app.chat
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberMainScope()
    val contacts by app.social.contacts.collectAsState()
    val person = remember(contacts, peer) { app.social.person(peer) }
    val threads by chat.threads.collectAsState()
    val messages = threads[peer].orEmpty()
    val watching by app.shared.watching.collectAsState()
    val pinned by app.social.pinned.collectAsState()
    val error by chat.error.collectAsState()
    val enabled by chat.enabled.collectAsState()
    var live by remember { mutableStateOf<Pair<String, String>?>(null) }
    var actionsFor by remember { mutableStateOf<ChatMessage?>(null) }
    var photo by remember { mutableStateOf<File?>(null) }
    var menu by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val call = rememberCaller { chat.error.value = it }

    // Relève toutes les 5 s tant que la discussion est affichée ; la session en cours du contact toutes les 30 s.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(peer) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            chat.didOpen(peer)
            try {
                var tick = 0
                while (true) {
                    chat.refresh(peer, force = tick == 0)
                    if (tick++ % 6 == 0) live = chat.presence(peer)
                    delay(5_000)
                }
            } finally { chat.didOpen(null) }
        }
    }
    DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }
    LaunchedEffect(messages.lastOrNull()?.id) { if (messages.isNotEmpty()) list.animateScrollToItem(0) }

    Box(Modifier.fillMaxSize()) {
        ChatBackdrop(peer)
        Column(Modifier.fillMaxSize().imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(Modifier.fillMaxSize(), list, reverseLayout = true, contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 118.dp, bottom = 8.dp)) {
                    val rows = messages.asReversed()
                    itemsIndexed(rows, key = { _, m -> m.id }) { i, m ->
                        val before = rows.getOrNull(i + 1)
                        val newDay = before == null || !ChatDates.sameDay(before.date, m.date)
                        val grouped = !newDay && before?.sender == m.sender && m.date - before.date < 120_000
                        Column(Modifier.fillMaxWidth().padding(top = if (grouped) 3.dp else 8.dp)) {
                            if (newDay) Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(ChatDates.day(m.date), Modifier.chatSurface(CircleShape).padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium, color = p.foreground.copy(alpha = 0.8f))
                            }
                            MessageBubble(m, m.sender == chat.me, !grouped, onLong = { actionsFor = m }, onPhoto = { photo = it }, onSession = { nav.navigate("sessioncard/${Uri.encode(peer)}/${m.id}") }, onLove = { scope.launch { chat.react("❤️", m, peer) } })
                        }
                    }
                    item(key = "notice") {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                tl("🔒 Messages et fichiers chiffrés de bout en bout. Personne en dehors de cette discussion, pas même TakoLogs, ne peut les lire.", "🔒 Messages and files are end-to-end encrypted. No one outside this chat, not even TakoLogs, can read them."),
                                Modifier.chatSurface(RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.labelSmall, color = p.foreground.copy(alpha = 0.85f), textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RoundButton(Icons.AutoMirrored.Filled.ArrowBack, tl("Retour", "Back")) { nav.popBackStack() }
                        Box(Modifier.weight(1f)) { Row(Modifier.chatSurface(CircleShape).clickable(onClickLabel = tl("Infos du contact", "Contact info")) { nav.navigate("chatinfo/${Uri.encode(peer)}") }.padding(start = 5.dp, end = 14.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (person != null) ContactAvatar(person, 34.dp)
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(person?.display ?: tl("Discussion", "Chat"), style = MaterialTheme.typography.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (live != null) tl("en session", "in a session") else tl("chiffré de bout en bout", "end-to-end encrypted"), style = MaterialTheme.typography.labelSmall, color = if (live != null) p.accent else p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } }
                        RoundButton(Icons.Default.Videocam, tl("Appel vidéo", "Video call")) { call(peer, true) }
                        RoundButton(Icons.Default.Call, tl("Appel vocal", "Voice call")) { call(peer, false) }
                        Box {
                            RoundButton(Icons.Default.MoreVert, tl("Plus d’options", "More options")) { menu = true }
                            DropdownMenu(menu, { menu = false }) {
                                @Composable fun entry(label: String, color: Color = p.foreground, f: () -> Unit) = DropdownMenuItem({ Text(label, color = color) }, { menu = false; f() })
                                live?.let { l ->
                                    entry(tl("Voir sa session", "See their session")) { nav.navigate("shared/${Uri.encode(l.first)}") }
                                    entry(if (l.first in watching) tl("Ne plus être prévenu de ses prises", "Stop dose alerts") else tl("Me prévenir de chaque prise", "Alert me on each dose")) { scope.launch { attempt { app.shared.toggleWatch(l.first) }?.let { chat.error.value = it } } }
                                }
                                entry(tl("Partager une session", "Share a session")) { nav.navigate("picksession/${Uri.encode(peer)}") }
                                entry(tl("Fond d’écran", "Wallpaper")) { nav.navigate("wallpaper?user=${Uri.encode(peer)}") }
                                entry(if (peer in pinned) tl("Retirer des raccourcis", "Remove from shortcuts") else tl("Ajouter aux raccourcis", "Add to shortcuts")) { app.social.togglePin(peer) }
                                entry(tl("Infos et sécurité", "Info & security")) { nav.navigate("chatinfo/${Uri.encode(peer)}") }
                                entry(tl("Effacer la discussion", "Clear chat"), p.danger) { scope.launch { chat.clear(peer) } }
                            }
                        }
                    }
                    live?.let { l ->
                        Row(Modifier.fillMaxWidth().chatSurface(CircleShape).clickable { nav.navigate("shared/${Uri.encode(l.first)}") }.padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(p.good))
                            Text(tl("Session en cours : ", "Live session: ") + l.second.ifEmpty { l.first }, Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.labelLarge, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(tl("Voir", "View"), style = MaterialTheme.typography.labelLarge, color = p.accent)
                        }
                    }
                }
            }
            if (enabled) Composer(nav, peer, live) else ActivationBar()
        }
        actionsFor?.let { m -> MessageActions(messages.firstOrNull { it.id == m.id } ?: m, peer) { actionsFor = null } }
        photo?.let { PhotoViewer(it) { photo = null } }
    }
    error?.let { e -> AlertDialog({ chat.error.value = null }, title = { Text("TakoApp") }, text = { Text(e) }, confirmButton = { TextButton({ chat.error.value = null }) { Text("OK") } }) }
}

/** À la place du champ tant que TakoApp n'est pas activé ici : rien ne partirait, autant le dire et l'activer d'un geste. */
@Composable
private fun ActivationBar() {
    val chat = TakoApp.instance.chat
    val p = LocalPalette.current
    val scope = rememberMainScope()
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp).chatSurface(RoundedCornerShape(23.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(tl("TakoApp n’est pas encore activé sur ce téléphone : tes messages ne partiraient pas.", "TakoApp isn’t turned on yet on this phone: your messages wouldn’t be sent."), style = MaterialTheme.typography.bodyMedium, color = p.foreground)
        Button({ ask = true }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (busy) tl("Activation…", "Turning on…") else tl("Activer TakoApp", "Turn on TakoApp")) }
    }
    if (ask) ActivateDialog({ ask = false }) { ask = false; busy = true; scope.launch { attempt { chat.enable() }?.let { chat.error.value = it }; busy = false } }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, tint: Color? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(46.dp).chatSurface(CircleShape, tint).clickable(enabled = enabled, onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(22.dp), tint = if (tint != null) inkOn(tint) else p.foreground)
    }
}

// --- Bulles ---

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(m: ChatMessage, mine: Boolean, tail: Boolean, onLong: () -> Unit, onPhoto: (File) -> Unit, onSession: () -> Unit, onLove: () -> Unit) {
    val p = LocalPalette.current
    val ink = if (mine) inkOn(p.accent) else p.foreground
    val file = TakoApp.instance.chat.file(m)
    val card = remember(m.text, m.kind) { m.card }
    val isPhoto = m.kind == "photo" && file != null
    val reactions = m.reactionSummary
    Box(Modifier.fillMaxWidth().padding(start = if (mine) 52.dp else 0.dp, end = if (mine) 0.dp else 52.dp), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            Column(
                Modifier.chatSurface(BubbleShape(mine, tail), if (mine) p.accent else null)
                    .combinedClickable(remember { MutableInteractionSource() }, null, onLongClick = onLong, onDoubleClick = { if (!m.failed) onLove() }, onClick = { if (isPhoto) onPhoto(file!!) else if (card != null) onSession() })
                    .padding(start = (if (mine) 0.dp else BubbleShape.TAIL) + if (isPhoto) 4.dp else 11.dp, end = (if (mine) BubbleShape.TAIL else 0.dp) + if (isPhoto) 4.dp else 11.dp, top = if (isPhoto) 4.dp else 8.dp, bottom = 5.dp),
                horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                when {
                    m.kind == "voice" && file != null -> VoiceContent(file, m.voiceSeconds, ink)
                    card != null -> SessionCardContent(card, ink, Modifier.width(236.dp))
                    isPhoto -> {
                        val img = rememberFileImage(file, 900)
                        val ratio = img?.let { it.height.toFloat() / it.width } ?: 1f
                        Box(Modifier.width(230.dp).height((230 * ratio).coerceIn(120f, 300f).dp).clip(RoundedCornerShape(14.dp)).background(ink.copy(alpha = 0.1f))) {
                            if (img != null) Image(img, tl("Photo", "Photo"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                    file != null -> FileContent(m, file, ink)
                    else -> Text(m.text, color = if (m.failed) ink.copy(alpha = 0.7f) else ink, fontStyle = if (m.failed) FontStyle.Italic else null, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), modifier = Modifier.widthIn(min = 40.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = if (isPhoto) 6.dp else 0.dp)) {
                    Text(L10n.time(m.date), fontSize = 11.sp, color = ink.copy(alpha = 0.75f))
                    if (mine) ReadTicks(m.readAt != null, ink.copy(alpha = 0.75f), if (ink == Color.White) Color(0xFFBFEBFF) else Color(0xFF07496D))
                }
            }
            if (reactions.isNotEmpty()) Row(
                Modifier.padding(horizontal = 12.dp).graphicsLayer { translationY = -6.dp.toPx() }.chatSurface(CircleShape).clickable(onClickLabel = tl("Réactions", "Reactions"), onClick = onLong).padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(reactions.take(3).joinToString("") { it.first }, fontSize = 14.sp)
                reactions.sumOf { it.second }.let { if (it > 1) Text(" $it", style = MaterialTheme.typography.labelSmall, color = p.foreground) }
            }
        }
    }
}

@Composable
private fun FileContent(m: ChatMessage, file: File, ink: Color) {
    val ctx = LocalContext.current
    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(ink.copy(alpha = 0.10f)).clickable(onClickLabel = tl("Ouvrir ou partager", "Open or share")) { shareFile(ctx, file, m.name) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Description, null, tint = ink)
        Column(Modifier.padding(start = 10.dp)) {
            Text(m.name.ifEmpty { tl("Fichier", "File") }, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 2)
            Text(android.text.format.Formatter.formatShortFileSize(ctx, file.length()), style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.75f))
        }
    }
}

/** Ouvre la feuille de partage Android ; le fichier garde son vrai nom (copie temporaire). */
internal fun shareFile(ctx: Context, file: File, name: String) {
    val safe = name.replace(Regex("[/\\\\\\p{Cntrl}]"), "_").trim('.').ifEmpty { file.name }
    val copy = File(ctx.cacheDir, "exports").apply { mkdirs() }.resolve(safe)
    runCatching {
        file.copyTo(copy, overwrite = true)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", copy)
        val type = ctx.contentResolver.getType(uri) ?: "application/octet-stream"
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).apply { clipData = ClipData.newRawUri(safe, uri) }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }
}

@Composable
private fun VoiceContent(file: File, seconds: Int, ink: Color) {
    val s by VoicePlayer.state.collectAsState()
    val current = s.file == file.path
    val bars by produceState(List(Waveform.BARS) { 0.3f }, file.path) { value = withContext(Dispatchers.Default) { Waveform.of(file) } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(ink.copy(alpha = 0.14f)).clickable { VoicePlayer.toggle(file) }, contentAlignment = Alignment.Center) {
            Icon(if (current && s.playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (current && s.playing) "Pause" else tl("Écouter", "Play"), tint = ink)
        }
        Column(Modifier.padding(start = 10.dp).width(150.dp)) {
            Row(
                Modifier.fillMaxWidth().height(26.dp).pointerInput(file.path) { detectTapGestures { VoicePlayer.seek(file, it.x / size.width) } }
                    .semantics { contentDescription = tl("Message vocal, ", "Voice message, ") + ChatMessage.clock(seconds) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                bars.forEachIndexed { i, h -> Box(Modifier.width(3.dp).height((h * 24).coerceAtLeast(3f).dp).clip(CircleShape).background(if (current && i.toFloat() / bars.size < s.progress) ink else ink.copy(alpha = 0.38f))) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ChatMessage.clock(if (current) (seconds * s.progress).toInt() else seconds), Modifier.weight(1f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ink.copy(alpha = 0.8f))
                if (current) Text(
                    when (s.rate) { 1f -> "1×"; 1.5f -> tl("1,5×", "1.5×"); else -> "2×" }, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ink,
                    modifier = Modifier.clip(CircleShape).background(ink.copy(alpha = 0.15f)).clickable { VoicePlayer.cycleRate() }.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/** Résumé d'une session, dans une bulle ou en grand. */
@Composable
fun SessionCardContent(card: SessionSummaryCard, ink: Color, modifier: Modifier = Modifier, max: Int = 5) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Column {
        Text("📊 " + card.title, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            L10n.longDate(card.start) + " · " + L10n.time(card.start) + (card.end?.takeIf { it > card.start }?.let { " → " + L10n.time(it) } ?: "") + (if (card.location.isNotEmpty()) " · " + card.location else ""),
            style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.78f),
        )
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ink.copy(alpha = 0.09f)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        card.items.take(max).forEach { i ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(L10n.time(i.time), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ink.copy(alpha = 0.75f))
                Text(i.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (i.doseText.isNotEmpty()) Text(i.doseText, style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.8f), maxLines = 1)
                i.end?.takeIf { it > i.time }?.let { Text("→ " + L10n.time(it), style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.7f), maxLines = 1) }
            }
        }
        if (card.items.size > max) Text(tl("+ ${card.items.size - max} autre(s) prise(s)", "+ ${card.items.size - max} more"), style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.75f))
        if (card.items.isEmpty()) Text(tl("Aucune prise pour l’instant", "No doses yet"), style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.75f))
    }
    if (card.code != null) Text(tl("● Session partagée en direct", "● Live shared session"), style = MaterialTheme.typography.labelMedium, color = ink)
}

/** Appui long sur un message : réactions rapides, copie, partage, suppression. */
@Composable
private fun MessageActions(m: ChatMessage, peer: String, onClose: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = app.appScope
    val mine = m.sender == app.chat.me
    val file = app.chat.file(m)
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(remember { MutableInteractionSource() }, null, onClick = onClose), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 330.dp).chatSurface(RoundedCornerShape(24.dp)).clickable(remember { MutableInteractionSource() }, null) {}.padding(vertical = 10.dp)) {
            Text(m.preview, Modifier.padding(horizontal = 18.dp, vertical = 6.dp), maxLines = 3, overflow = TextOverflow.Ellipsis, color = p.secondary, style = MaterialTheme.typography.bodyMedium)
            if (!m.failed) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                ChatStore.QUICK_REACTIONS.forEach { e ->
                    Box(Modifier.size(46.dp).clip(CircleShape).background(if (m.reactions[app.chat.me] == e) p.accent.copy(alpha = 0.3f) else Color.Transparent).clickable { onClose(); scope.launch { app.chat.react(e, m, peer) } }, contentAlignment = Alignment.Center) { Text(e, fontSize = 25.sp) }
                }
            }
            m.reactions.forEach { (who, e) ->
                Text(e + "  " + if (who == app.chat.me) tl("Toi", "You") else app.social.person(who)?.display ?: tl("Contact", "Contact"), Modifier.padding(horizontal = 18.dp, vertical = 2.dp), color = p.foreground, style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = p.foreground.copy(alpha = 0.1f))
            @Composable fun action(label: String, color: Color = p.foreground, f: () -> Unit) = Text(label, Modifier.fillMaxWidth().clickable { onClose(); f() }.padding(horizontal = 18.dp, vertical = 12.dp), color = color, style = MaterialTheme.typography.bodyLarge)
            if (m.kind == "text" && !m.failed) action(tl("Copier", "Copy")) { ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("TakoApp", m.text)) }
            if (file != null) action(tl("Partager le fichier", "Share file")) { shareFile(ctx, file, m.name) }
            action(if (mine) tl("Supprimer pour tous", "Delete for everyone") else tl("Supprimer pour moi", "Delete for me"), p.danger) { scope.launch { app.chat.delete(m, peer) } }
        }
    }
}

@Composable
internal fun PhotoViewer(file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val img = rememberFileImage(file, 2400)
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTransformGestures { _, d, z, _ -> zoom = (zoom * z).coerceIn(1f, 5f); pan = if (zoom > 1f) pan + d else Offset.Zero } }
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { zoom = if (zoom > 1f) 1f else 2.5f; pan = Offset.Zero }) }) {
        if (img != null) Image(img, tl("Photo", "Photo"), Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y }, contentScale = ContentScale.Fit)
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClose) { Icon(Icons.Default.Close, tl("Fermer", "Close"), tint = Color.White) }
            IconButton({ shareFile(ctx, file, "photo.jpg") }) { Icon(Icons.Default.Share, tl("Partager", "Share"), tint = Color.White) }
        }
    }
}

// --- Saisie ---

@Composable
private fun Composer(nav: NavHostController, peer: String, live: Pair<String, String>?) {
    val app = TakoApp.instance
    val chat = app.chat
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var draft by rememberSaveable(peer) { mutableStateOf("") }
    val sending by chat.sending.collectAsState()
    // L'envoi continue si on quitte la discussion.
    val scope = app.appScope
    val recorder = remember { VoiceRecorder(ctx.applicationContext, scope) }
    val rec by recorder.state.collectAsState()
    var attach by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    val unreadable = tl("Ce fichier n’a pas pu être lu.", "This file couldn’t be read.")
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch(Dispatchers.IO) { Images.read(ctx, uri)?.let { Images.jpeg(it) }?.let { chat.sendPhoto(it, peer) } ?: run { chat.error.value = unreadable } }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch(Dispatchers.IO) { Images.read(ctx, uri)?.let { chat.sendFile(it, Images.name(ctx, uri), peer) } ?: run { chat.error.value = unreadable } }
    }
    fun finish() { recorder.stop()?.let { (f, s) -> scope.launch(Dispatchers.IO) { chat.sendVoice(f.readBytes(), s, peer); f.delete() } } }
    fun startRecording() { if (!recorder.start(::finish)) chat.error.value = tl("Le micro n’est pas disponible.", "The microphone isn’t available.") }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startRecording() else chat.error.value = tl("Autorise le micro pour TakoLogs dans les réglages d’Android pour envoyer un vocal.", "Allow the microphone for TakoLogs in Android settings to send voice messages.")
    }
    fun record() { if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording() else askMic.launch(Manifest.permission.RECORD_AUDIO) }
    val photos = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (rec.recording) {
            RoundButton(Icons.Default.Delete, tl("Annuler le vocal", "Cancel voice message")) { recorder.cancel() }
            Row(Modifier.weight(1f).height(46.dp).chatSurface(CircleShape).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(p.danger))
                Text(ChatMessage.clock(rec.seconds.toInt()), Modifier.padding(horizontal = 8.dp), color = p.foreground, fontWeight = FontWeight.SemiBold)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    rec.levels.takeLast(30).forEach { Box(Modifier.width(3.dp).height((it * 26).coerceAtLeast(3f).dp).clip(CircleShape).background(p.accent)) }
                }
            }
            RoundButton(Icons.AutoMirrored.Filled.Send, tl("Envoyer le vocal", "Send voice message"), p.accent) { finish() }
            return@Row
        }
        Box {
            RoundButton(Icons.Default.Add, tl("Joindre", "Attach")) { attach = true }
            DropdownMenu(attach, { attach = false }) {
                @Composable fun entry(label: String, f: () -> Unit) = DropdownMenuItem({ Text(label) }, { attach = false; f() })
                entry("🖼️  Photos") { photos() }
                entry("📄  " + tl("Document", "Document")) { pickFile.launch(arrayOf("*/*")) }
                entry("📊  " + tl("Une de mes sessions", "One of my sessions")) { nav.navigate("picksession/${Uri.encode(peer)}") }
                entry("🎤  " + tl("Message vocal", "Voice message")) { record() }
                live?.let { l -> entry("💬  " + tl("Parler de sa session", "Mention their session")) { draft += (if (draft.isEmpty()) "" else " ") + tl("Je regarde ta session « ${l.second.ifEmpty { l.first }} »", "Looking at your session “${l.second.ifEmpty { l.first }}”") } }
            }
        }
        val empty = draft.isBlank()
        Row(Modifier.weight(1f).heightIn(min = 46.dp).chatSurface(RoundedCornerShape(23.dp)).padding(start = 16.dp, end = if (empty) 4.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(vertical = 11.dp)) {
                if (draft.isEmpty()) Text(tl("Message", "Message"), color = p.secondary, style = MaterialTheme.typography.bodyLarge)
                BasicTextField(draft, { draft = it }, Modifier.fillMaxWidth().semantics { contentDescription = tl("Écrire un message", "Write a message") }, textStyle = MaterialTheme.typography.bodyLarge.copy(color = p.foreground), cursorBrush = SolidColor(p.accent), maxLines = 5)
            }
            if (empty) IconButton(photos) { Icon(Icons.Default.CameraAlt, tl("Photo", "Photo"), tint = p.foreground.copy(alpha = 0.7f)) }
        }
        if (empty) RoundButton(Icons.Default.Mic, tl("Enregistrer un vocal", "Record a voice message")) { record() }
        else if (sending) Box(Modifier.size(46.dp).chatSurface(CircleShape, p.accent), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), color = inkOn(p.accent), strokeWidth = 2.dp) }
        else RoundButton(Icons.AutoMirrored.Filled.Send, tl("Envoyer", "Send"), p.accent) {
            val t = draft; draft = ""
            // Message non parti : le texte revient dans le champ.
            scope.launch { if (!chat.sendText(t, peer)) withContext(Dispatchers.Main) { if (draft.isEmpty()) draft = t } }
        }
    }
}
