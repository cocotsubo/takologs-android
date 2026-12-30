package com.takohelp.takologs.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------- Mise en forme

private val DARK_INK = Color(0xFF291F14)
private fun ratio(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return maxOf(x, y) / minOf(x, y) }

/** Fond d'une note : dégradé d'un thème, couleur unie, ou rien. */
private fun groundOf(theme: String?, background: String?): List<Color>? =
    FantasyTheme.find(theme)?.noteColors?.let { if (it.size > 1) it else it + it } ?: background?.let { listOf(parseHex(it), parseHex(it)) }

private fun inkOf(theme: String?, background: String?, p: Palette): Color {
    val f = FantasyTheme.find(theme)
    val dark = if (f != null) f.noteDark else background?.let { parseHex(it).luminance() < 0.22f } ?: return p.foreground
    return if (dark) Color.White else DARK_INK
}

/** Une couleur enregistrée reste la sienne tant qu'elle se lit sur ce fond ; sinon le texte reprend l'encre de la note. */
private fun RichDoc.annotated(ink: Color, ground: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    runs().forEach { (a, b, s) ->
        val c = s.color?.let { parseHex(it, ink) }?.takeIf { ratio(it, ground) >= 2f } ?: ink
        addStyle(SpanStyle(c, s.size.sp, if (s.bold) FontWeight.Bold else FontWeight.Normal, if (s.italic) FontStyle.Italic else FontStyle.Normal, textDecoration = if (s.underline) TextDecoration.Underline else TextDecoration.None), a, b)
    }
}

/** Contenu d'une note : titre, texte mis en forme, fond choisi et pièces jointes. */
@Composable
fun NoteCard(n: TimedNote, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ground = groundOf(n.theme, n.background)
    val ink = inkOf(n.theme, n.background, p)
    val rich = remember(n.rich) { Rtf.decode(n.rich) }
    Column(
        modifier.fillMaxWidth().then(if (ground != null) Modifier.background(Brush.linearGradient(ground), RoundedCornerShape(16.dp)).padding(12.dp) else Modifier),
        Arrangement.spacedBy(6.dp),
    ) {
        if (n.title.isNotEmpty()) Text(n.title, style = t.titleMedium.bold, color = ink)
        if (rich != null) Text(remember(rich, ink, ground) { rich.annotated(ink, ground?.first() ?: p.background) }, style = TextStyle(fontFamily = FontFamily.Default, lineHeight = 1.25.em()))
        else if (n.text.isNotEmpty()) Text(n.text, style = t.bodyMedium, color = ink)
        if (n.files.isNotEmpty()) AttachmentStrip(n.files)
    }
}
private fun Double.em() = androidx.compose.ui.unit.TextUnit(toFloat(), androidx.compose.ui.unit.TextUnitType.Em)

// ---------------------------------------------------------------- Pièces jointes

private fun openFile(ctx: android.content.Context, a: NoteAttachment) {
    if (!a.file.exists()) return
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", a.file)
    val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(a.file.extension.lowercase()) ?: "*/*"
    runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) }
}

/** Vignettes des pièces jointes : toucher ouvre, appui long supprime. */
@Composable
fun AttachmentStrip(files: List<NoteAttachment>, onDelete: ((NoteAttachment) -> Unit)? = null) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    val playing by VoicePlayer.state.collectAsState()
    var photo by remember { mutableStateOf<NoteAttachment?>(null) }
    ChipFlow {
        files.forEach { a ->
            var menu by remember { mutableStateOf(false) }
            val here = remember(a) { a.file.exists() }
            val img = if (a.kind == NoteAttachment.PHOTO) rememberFileImage(a.file, 300) else null
            val label = when (a.kind) { NoteAttachment.PHOTO -> tl("Photo jointe", "Attached photo"); NoteAttachment.AUDIO -> tl("Vocal joint", "Attached voice note"); else -> a.originalName.ifEmpty { tl("Fichier joint", "Attached file") } }
            Box {
                Box(
                    Modifier.glassClickable(label = label, onLongClick = onDelete?.let { { menu = true } }) {
                        when { !here -> menu = onDelete != null; a.kind == NoteAttachment.PHOTO -> photo = a; a.kind == NoteAttachment.AUDIO -> { Music.stop(); VoicePlayer.toggle(a.file) }; else -> openFile(ctx, a) }
                    }.size(56.dp).then(if (img != null) Modifier.clip(RoundedCornerShape(12.dp)) else Modifier.cardSurface(p, 12.dp)).semantics { contentDescription = label },
                    Alignment.Center,
                ) {
                    if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val on = playing.playing && playing.file == a.file.path
                        Icon(sf(if (a.kind == NoteAttachment.PHOTO) "photo" else if (a.kind != NoteAttachment.AUDIO) "doc.fill" else if (on) "pause.fill" else "waveform"), null, Modifier.size(20.dp), tint = if (here) p.accent else p.secondary)
                        val name = if (!here) tl("sur l’iPhone", "on iPhone") else a.originalName
                        if (name.isNotEmpty()) Text(name, style = t.labelSmall.copy(fontSize = 9.sp), color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (onDelete != null) DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(tk("common.delete"), color = p.danger) }, { menu = false; onDelete(a) }, leadingIcon = { Icon(sf("trash"), null, tint = p.danger) })
                }
            }
        }
    }
    photo?.let { a ->
        androidx.compose.ui.window.Dialog({ photo = null }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { PhotoViewer(a.file) { photo = null } }
    }
}

/** Boutons « Photo », « Vocal », « Fichier » et les vignettes déjà ajoutées. */
@Composable
fun AttachmentPicker(files: List<NoteAttachment>, onChange: (List<NoteAttachment>) -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(files)
    val change by rememberUpdatedState(onChange)
    var refused by remember { mutableStateOf(false) }
    val recorder = remember { VoiceRecorder(ctx.applicationContext, scope) }
    val rec by recorder.state.collectAsState()
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }
    fun add(a: NoteAttachment?) { if (a != null) { change(current + a); app.trophies.event(TrophyEvent.ATTACHMENT); if (a.kind == NoteAttachment.PHOTO) app.trophies.event(TrophyEvent.NOTE_PHOTO) } }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { add(withContext(Dispatchers.IO) { Images.read(ctx, uri)?.let { Images.jpeg(it) }?.let { NoteMedia.save(it, "jpg", NoteAttachment.PHOTO) } }) }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch { add(withContext(Dispatchers.IO) { Images.read(ctx, uri)?.let { val n = Images.name(ctx, uri); NoteMedia.save(it, n.substringAfterLast('.', "bin"), NoteAttachment.FILE, n) } }) }
    }
    fun finish() { recorder.stop()?.let { (f, _) -> scope.launch { add(withContext(Dispatchers.IO) { NoteMedia.save(f.readBytes(), "m4a", NoteAttachment.AUDIO).also { f.delete() } }) } } }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> refused = !ok; if (ok) recorder.start(::finish) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChipFlow {
            @Composable fun entry(text: String, icon: String, color: Color = p.foreground, f: () -> Unit) = FilledTonalButton(f, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                Icon(sf(icon), null, Modifier.size(17.dp), tint = color); Text("  $text", style = t.labelLarge, color = color)
            }
            entry(tl("Photo", "Photo"), "photo") { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            entry(if (rec.recording) "Stop · ${rec.seconds.toInt()} s" else tl("Vocal", "Voice"), if (rec.recording) "stop.circle.fill" else "mic.fill", if (rec.recording) p.danger else p.foreground) {
                if (rec.recording) finish()
                else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) recorder.start(::finish) else mic.launch(Manifest.permission.RECORD_AUDIO)
            }
            entry(tl("Fichier", "File"), "paperclip") { file.launch(arrayOf("*/*")) }
        }
        if (refused) Text(tl("Micro refusé : autorise-le dans les réglages d’Android › TakoLogs.", "Microphone denied: allow it in Android settings › TakoLogs."), style = t.labelSmall, color = p.danger)
        if (files.isNotEmpty()) AttachmentStrip(files) { a -> NoteMedia.delete(a); onChange(files.filterNot { it.id == a.id }) }
    }
}

// ---------------------------------------------------------------- Éditeur

/** Date et heure modifiables, sur une ligne. */
@Composable
fun DateTimeRow(text: String, at: Long, icon: String? = null, onChange: (Long) -> Unit) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (icon != null) Icon(sf(icon), null, Modifier.size(20.dp), tint = p.accent)
        Text(text, Modifier.weight(1f), style = t.bodyLarge, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        @Composable fun value(s: String, f: () -> Unit) = Text(s, Modifier.clip(CircleShape).background(p.foreground.copy(alpha = 0.08f)).clickable(onClick = f).padding(horizontal = 12.dp, vertical = 7.dp), style = t.bodyLarge, color = p.foreground, maxLines = 1)
        value(L10n.shortDate(at)) { pickDate(ctx, at, onChange) }
        value(L10n.time(at)) { pickTime(ctx, at, onChange) }
    }
}

/** Note horodatée d'une session : titre, texte mis en forme, couleurs, thème et pièces jointes. */
@Composable
fun NoteScreen(nav: NavHostController, expId: String, noteId: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val exp = app.journal.experience(expId)
    val existing = remember { exp?.timedNotes?.firstOrNull { it.id == noteId } }
    val back: () -> Unit = { nav.popBackStack() }
    if (exp == null) { TakoPage(back) { item { EmptyState(sf("questionmark.circle"), tl("Session introuvable.", "Session not found.")) } }; return }

    var title by remember { mutableStateOf(existing?.title ?: "") }
    var time by remember { mutableLongStateOf(existing?.time ?: System.currentTimeMillis()) }
    var theme by remember { mutableStateOf(existing?.theme) }
    var background by remember { mutableStateOf(existing?.background) }
    var files by remember { mutableStateOf(existing?.files.orEmpty()) }
    var doc by remember { mutableStateOf(Rtf.decode(existing?.rich) ?: RichDoc.of(existing?.text ?: "")) }
    var value by remember { mutableStateOf(TextFieldValue(doc.text, TextRange(doc.text.length))) }
    var typing by remember { mutableStateOf(doc.styles.lastOrNull() ?: Ink()) }
    var mention by remember { mutableStateOf(false) }
    val ground = groundOf(theme, background)
    val ink = inkOf(theme, background, p)

    fun style(f: (Ink) -> Ink) {
        val r = value.selection
        if (r.collapsed) typing = f(typing) else { doc = doc.change(r.min, r.max, f); typing = f(typing) }
    }
    fun insert(s: String, with: Ink) {
        val r = value.selection
        val text = value.text.replaceRange(r.min, r.max, s)
        doc = doc.edit(text, r.min + s.length, with); value = TextFieldValue(text, TextRange(r.min + s.length))
    }
    fun save() {
        val e = app.journal.experience(expId) ?: return back()
        val rich = if (doc.plain) null else Rtf.encode(doc, ink.toHex())
        val n = (existing ?: TimedNote(text = "")).copy(time = time, text = doc.text.trim(), title = title.trim(), rich = rich, background = background, theme = theme).withFiles(files)
        app.journal.upsert(e.copy(timedNotes = (e.timedNotes.filterNot { it.id == n.id } + n).sortedBy { it.time }))
        app.trophies.event(if (rich != null || n.title.isNotEmpty()) TrophyEvent.RICH_NOTE else TrophyEvent.NOTE)
        back()
    }
    val ready = doc.text.isNotBlank() || files.isNotEmpty() || title.isNotBlank()

    TakoPage(null, if (existing == null) tl("Nouvelle note", "New note") else tl("Modifier la note", "Edit note"), lead = { BarButton(tk("common.cancel"), onClick = back) }, trail = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassIconButton({ mention = true }, kind = GlassKind.BAR, size = 40.dp, label = tl("Identifier un contact", "Tag a contact")) { Icon(sf("at"), null, Modifier.size(20.dp)) }
            BarButton(tk("common.save"), true, ready) { save() }
        }
    }) {
        item {
            Column(Modifier.fillMaxWidth().cardSurface(p, 20.dp).then(if (ground != null) Modifier.background(Brush.linearGradient(ground), RoundedCornerShape(20.dp)) else Modifier)) {
                val head = t.titleLarge.bold.copy(color = ink)
                BasicTextField(
                    title, { title = it }, Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp), textStyle = head, cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), decorationBox = { f -> Box { if (title.isEmpty()) Text(tl("Titre", "Title"), style = head, color = ink.copy(alpha = 0.35f)); f() } },
                )
                val body = TextStyle(color = ink, fontFamily = FontFamily.Default, fontSize = 17.sp, lineHeight = 1.25.em())
                BasicTextField(
                    value, { v ->
                        if (v.text != doc.text) doc = doc.edit(v.text, v.selection.end, typing)
                        else if (v.selection != value.selection) typing = doc.styles.getOrNull(if (v.selection.collapsed) v.selection.start - 1 else v.selection.min) ?: doc.styles.firstOrNull() ?: typing
                        value = v
                    },
                    Modifier.fillMaxWidth().heightIn(min = 260.dp).padding(horizontal = 14.dp, vertical = 12.dp), textStyle = body, cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                    visualTransformation = { s -> TransformedText(if (s.text == doc.text) doc.annotated(ink, ground?.first() ?: p.background) else s, OffsetMapping.Identity) },
                    decorationBox = { f -> Box { if (value.text.isEmpty()) Text(tk("add.notesPh"), style = body, color = ink.copy(alpha = 0.35f)); f() } },
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth().cardSurface(p, 18.dp).padding(10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                @Composable fun tool(icon: String, label: String, on: Boolean = false, f: () -> Unit) = Box(
                    Modifier.size(44.dp, 38.dp).clip(RoundedCornerShape(10.dp)).background(if (on) p.accent.copy(alpha = 0.25f) else Color.Transparent).clickable(onClick = f).semantics { contentDescription = label; selected = on }, Alignment.Center,
                ) { Icon(sf(icon), null, Modifier.size(22.dp), tint = p.foreground) }
                tool("bold", tl("Gras", "Bold"), typing.bold) { val v = !typing.bold; style { it.copy(bold = v) } }
                tool("italic", tl("Italique", "Italic"), typing.italic) { val v = !typing.italic; style { it.copy(italic = v) } }
                tool("underline", tl("Souligné", "Underline"), typing.underline) { val v = !typing.underline; style { it.copy(underline = v) } }
                Box(Modifier.size(1.dp, 28.dp).background(p.foreground.copy(alpha = 0.15f)))
                tool("textformat.size.smaller", tl("Texte plus petit", "Smaller text")) { style { it.copy(size = (it.size - 2).coerceAtLeast(11f)) } }
                tool("textformat.size.larger", tl("Texte plus grand", "Larger text")) { style { it.copy(size = (it.size + 2).coerceAtMost(40f)) } }
            }
        }
        item {
            Panel(tl("Couleur du texte", "Text colour")) {
                Swatches(NotePalette.inks, typing.color) { c -> style { it.copy(color = c) } }
                Text(tl("Sélectionne du texte pour le colorer, ou choisis une couleur avant d’écrire.", "Select text to colour it, or pick a colour before typing."), style = t.labelSmall, color = p.secondary)
            }
        }
        item {
            Panel(tl("Couleur de la note", "Note colour")) {
                Swatches(NotePalette.backgrounds, if (theme == null) background else "") { c -> background = c; theme = null; if (c != null) app.trophies.event(TrophyEvent.NOTE_THEME) }
            }
        }
        item {
            Panel(tl("Thème de la note", "Note theme")) {
                val open = remember { FantasyTheme.entries.filter { it.unlocked() } }
                EdgeRow(14.dp, 10.dp) {
                    @Composable fun entry(name: String, on: Boolean, ground: Brush, emoji: String?, f: () -> Unit) = Column(Modifier.glassClickable(label = name, onClick = f).width(58.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                        val shape = RoundedCornerShape(12.dp)
                        Box(Modifier.size(52.dp).background(ground, shape).border(if (on) 2.dp else 0.dp, if (on) p.accent else Color.Transparent, shape), Alignment.Center) { if (emoji != null) Text(emoji, style = t.titleLarge) }
                        Text(name, style = t.labelSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                    entry(tl("Aucun", "None"), theme == null, SolidColor(p.foreground.copy(alpha = 0.08f)), null) { theme = null }
                    open.forEach { f -> entry(f.label, theme == f.id, Brush.linearGradient(groundOf(f.id, null)!!), f.emoji) { theme = f.id; background = null; app.trophies.event(TrophyEvent.NOTE_THEME) } }
                }
                Text(tl("Les thèmes verrouillés apparaissent une fois débloqués.", "Locked themes show up once unlocked."), style = t.labelSmall, color = p.secondary)
            }
        }
        item { Panel(tl("Pièces jointes", "Attachments"), 10) { AttachmentPicker(files) { files = it } } }
        item { TakoCard(padding = 14.dp, radius = 20.dp) { DateTimeRow(tl("Heure", "Time"), time) { time = it } } }
        if (existing != null) item {
            FilledTonalButton({ app.journal.experience(expId)?.let { e -> app.journal.upsert(e.copy(timedNotes = e.timedNotes.filterNot { it.id == existing.id })) }; existing.files.forEach(NoteMedia::delete); back() }, Modifier.fillMaxWidth()) {
                Icon(sf("trash"), null, Modifier.size(18.dp), tint = p.danger); Text("  " + tl("Supprimer la note", "Delete note"), color = p.danger)
            }
        }
    }
    if (mention) MentionSheet({ mention = false }) { who -> mention = false; insert("@$who ", typing.copy(bold = true, color = p.accent.toHex())); typing = typing.copy(bold = false, color = null); app.trophies.event(TrophyEvent.MENTION) }
}

@Composable
private fun Panel(title: String, spacing: Int = 8, content: @Composable () -> Unit) = TakoCard(padding = 14.dp, radius = 20.dp, spacing = spacing.dp) {
    Text(title, style = MaterialTheme.typography.labelLarge.bold, color = LocalPalette.current.secondary); content()
}

@Composable
private fun Swatches(list: List<String?>, selected: String?, onPick: (String?) -> Unit) {
    val p = LocalPalette.current
    EdgeRow(14.dp, 10.dp) {
        list.forEach { hex ->
            val on = hex.equals(selected, ignoreCase = true)
            Box(
                Modifier.glassClickable(label = hex ?: tl("Aucune couleur", "No colour")) { onPick(hex) }.size(32.dp).background(hex?.let { parseHex(it) } ?: p.foreground.copy(alpha = 0.08f), CircleShape)
                    .border(if (on) 3.dp else 1.dp, if (on) p.accent else p.foreground.copy(alpha = 0.15f), CircleShape).semantics { this.selected = on; contentDescription = hex ?: tl("Aucune couleur", "No colour") },
                Alignment.Center,
            ) { if (hex == null) Icon(sf("circle.slash"), null, Modifier.size(16.dp), tint = p.secondary) }
        }
    }
}

/** « Identifier quelqu'un » : contacts, puis recherche d'un pseudo exact. */
@Composable
fun MentionSheet(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val scope = rememberCoroutineScope()
    val contacts by app.social.contacts.collectAsState()
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<SocialPerson>>(emptyList()) }
    LaunchedEffect(Unit) { if (app.socialApi.isSignedIn) runCatching { app.social.refresh() } }
    val q = query.lowercase().trim(' ', '@')
    val mine = contacts.friends.filter { q.isEmpty() || q in it.username.lowercase() || q in it.name.lowercase() }
    fun search() { if (q.length >= 2) scope.launch { found = runCatching { app.social.search(q) }.getOrDefault(emptyList()) } }
    Sheet(onDismiss, tl("Identifier", "Tag")) {
        SectionHeader(tl("Mention", "Mention"), tl("Identifier quelqu’un", "Tag someone"), tl("Son pseudo s’insère dans la note. Rien n’est envoyé : la note reste privée.", "Their username goes into the note. Nothing is sent: the note stays private."), sf("at"))
        GlassField(query, { query = it }, tl("Pseudo", "Username"), icon = sf("at"), radius = 14.dp, vertical = 11.dp) { search() }
        @Composable fun row(who: SocialPerson) = Row(
            Modifier.glassClickable { onPick(who.username.ifEmpty { who.name }) }.fillMaxWidth().cardSurface(p, 16.dp).padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            ContactAvatar(who, 34.dp); Text(who.display, Modifier.weight(1f), style = t.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(sf("plus.circle.fill"), null, tint = p.accent)
        }
        mine.forEach { row(it) }
        val others = found.filter { f -> mine.none { it.id == f.id } }
        if (others.isNotEmpty()) { Text(tl("Autres membres", "Other members"), style = t.labelLarge.bold, color = p.secondary); others.forEach { row(it) } }
        if (mine.isEmpty() && others.isEmpty()) FilledTonalButton({ search() }, enabled = q.length >= 2) { Icon(sf("magnifyingglass"), null, Modifier.size(18.dp)); Text("  " + tl("Chercher @$q", "Search @$q")) }
    }
}
