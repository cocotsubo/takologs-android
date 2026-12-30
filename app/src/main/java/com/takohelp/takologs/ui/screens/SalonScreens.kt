package com.takohelp.takologs.ui.screens

import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.takohelp.takologs.ui.kit.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import com.takohelp.takologs.ui.kit.AlertDialog
import com.takohelp.takologs.ui.kit.Button
import androidx.compose.material3.CircularProgressIndicator
import com.takohelp.takologs.ui.kit.DropdownMenu
import com.takohelp.takologs.ui.kit.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import com.takohelp.takologs.ui.kit.FilledTonalButton
import androidx.compose.material3.Icon
import com.takohelp.takologs.ui.kit.IconButton
import androidx.compose.material3.MaterialTheme
import com.takohelp.takologs.ui.kit.OutlinedTextField
import com.takohelp.takologs.ui.kit.RadioButton
import androidx.compose.material3.Text
import com.takohelp.takologs.ui.kit.TextButton
import com.takohelp.takologs.ui.kit.ToggleRow
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Images
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.SalonPost
import com.takohelp.takologs.core.SalonStore
import com.takohelp.takologs.core.Trophies
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.ContactAvatar
import com.takohelp.takologs.ui.EmptyState
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.inkOn
import com.takohelp.takologs.ui.rememberFileImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Le Salon : fil public. Les règles s'affichent avant la première visite.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalonScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val salon = app.salon
    val p = LocalPalette.current
    val scope = rememberMainScope()
    val user by app.account.user.collectAsState()
    val rules by salon.rulesAccepted.collectAsState()
    val posts by salon.posts.collectAsState()
    val blocked by salon.blocked.collectAsState()
    val admin by salon.admin.collectAsState()
    val loading by salon.loading.collectAsState()
    val end by salon.end.collectAsState()
    var mode by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf<SalonPost?>(null) }
    var photo by remember { mutableStateOf<File?>(null) }
    fun run(f: suspend () -> Unit) { scope.launch { error = attempt(f) } }
    LaunchedEffect(user?.id, rules, mode) { if (user != null && rules) error = attempt { salon.load(mode) } }
    val visible = posts.filter { it.author.id !in blocked }

    Box(Modifier.fillMaxSize()) {
        TakoScreen(if (user != null && !rules) tl("Bienvenue dans le Salon", "Welcome to the Salon") else "Salon", { nav.popBackStack() }, actions = {
            if (user != null && rules) Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, tl("Plus d’options", "More options"), tint = p.foreground) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(tl("Règles du Salon", "Salon rules")) }, { menu = false; salon.acceptRules(false) })
                    if (blocked.isNotEmpty()) DropdownMenuItem({ Text(tl("Débloquer tout le monde (${blocked.size})", "Unblock everyone (${blocked.size})")) }, { menu = false; salon.unblockAll() })
                }
            }
        }) { m ->
            when {
                user == null -> Column(m.fillMaxSize().padding(16.dp)) { TakoCard { Text(tl("Connecte-toi pour voir le Salon et y publier.", "Sign in to see and post in the Salon."), color = p.foreground); Button({ nav.navigate("account") }) { Text(tl("Se connecter", "Sign in")) } } }
                !rules -> SalonRules(m) { salon.acceptRules(true) }
                else -> PullToRefreshBox(loading && posts.isNotEmpty(), { run { salon.load(mode) } }, m.fillMaxSize()) {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        item {
                            ChipFlow {
                                TakoChip(tl("Fil", "Feed"), mode == "") { mode = "" }
                                TakoChip(tl("Mes publications", "My posts"), mode == "mine") { mode = "mine" }
                                if (admin) TakoChip(tl("À modérer", "To review"), mode == "hidden") { mode = "hidden" }
                            }
                        }
                        item {
                            TakoCard(onClick = { nav.navigate("salonpost") }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Edit, null, tint = p.accent)
                                    Text(tl("Partage un moment, une photo, une session…", "Share a moment, a photo, a session…"), Modifier.padding(start = 12.dp), color = p.secondary, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        error?.let { item { Text(it, color = p.danger) } }
                        if (visible.isEmpty() && !loading && error == null) item { EmptyState("✨", tl("Rien pour l’instant", "Nothing yet"), if (mode == "mine") tl("Tes publications s’afficheront ici.", "Your posts will show here.") else tl("Lance le Salon avec la première publication !", "Start the Salon with the first post!")) }
                        items(visible, key = { it.id }) { post ->
                            PostCard(post, admin, onPhoto = { photo = it }, onReport = { reporting = post }, run = ::run)
                        }
                        if (loading || (!end && error == null)) item(key = "more-${posts.size}") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = p.accent) }
                            if (!loading) LaunchedEffect(posts.size) { error = attempt { salon.load(mode, more = true) } }
                        }
                    }
                }
            }
        }
        photo?.let { PhotoViewer(it) { photo = null } }
    }
    reporting?.let { post ->
        AlertDialog(
            { reporting = null }, title = { Text(tl("Signaler cette publication", "Report this post")) },
            text = {
                Column {
                    SalonStore.reasons.forEach { (code, label) ->
                        Text(label(), Modifier.fillMaxWidth().clickable { reporting = null; run { salon.report(post, code) } }.padding(vertical = 12.dp), color = p.danger, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            },
            confirmButton = { TextButton({ reporting = null }) { Text(tl("Annuler", "Cancel")) } },
        )
    }
}

@Composable
private fun PostCard(post: SalonPost, admin: Boolean, onPhoto: (File) -> Unit, onReport: () -> Unit, run: (suspend () -> Unit) -> Unit) {
    val salon = TakoApp.instance.salon
    val p = LocalPalette.current
    var menu by remember { mutableStateOf(false) }
    TakoCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ContactAvatar(post.author, 40.dp, salon = true)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(post.author.display, style = MaterialTheme.typography.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(kindLabel(post.kind) + " · " + ago(post.date) + if (post.hidden) tl(" · masquée", " · hidden") else "", style = MaterialTheme.typography.labelSmall, color = if (post.hidden) p.danger else p.secondary)
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, tl("Options de la publication", "Post options"), tint = p.secondary) }
                DropdownMenu(menu, { menu = false }) {
                    @Composable fun entry(label: String, color: Color = p.foreground, f: () -> Unit) = DropdownMenuItem({ Text(label, color = color) }, { menu = false; f() })
                    if (admin) entry(if (post.hidden) tl("Rendre visible", "Unhide") else tl("Masquer", "Hide")) { run { salon.moderate(post, !post.hidden) } }
                    if (!post.mine) {
                        entry(tl("Signaler", "Report"), p.danger, onReport)
                        entry(tl("Ne plus voir ", "Hide ") + post.author.display, p.danger) { salon.block(post.author.id) }
                    }
                    if (post.mine || admin) entry(tl("Supprimer", "Delete"), p.danger) { run { salon.delete(post) } }
                }
            }
        }
        post.trophy?.let { t ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.accent.copy(alpha = 0.12f)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t.emoji, fontSize = 32.sp)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(tl("Trophée débloqué", "Trophy unlocked"), style = MaterialTheme.typography.labelSmall, color = p.accent)
                    Text(t.title, style = MaterialTheme.typography.titleMedium, color = p.foreground)
                }
            }
        }
        if (post.kind == "highlight" && post.payload.isNotEmpty()) Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().clip(CircleShape).background(p.accent))
            Text(post.payload, Modifier.padding(start = 10.dp), fontStyle = FontStyle.Italic, color = p.foreground, style = MaterialTheme.typography.bodyMedium)
        }
        if (post.text.isNotEmpty()) SelectionContainer { Text(post.text, color = p.foreground, style = MaterialTheme.typography.bodyLarge) }
        if (post.hasPhoto) PostPhoto(post.id, onPhoto)
        post.card?.let { Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.foreground.copy(alpha = 0.05f)).padding(12.dp)) { SessionCardContent(it, p.foreground, Modifier.fillMaxWidth()) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(CircleShape).clickable(onClickLabel = if (post.liked) tl("Je n’aime plus", "Unlike") else tl("J’aime", "Like")) { run { salon.toggleLike(post) } }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (post.liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder, if (post.liked) tl("Aimée", "Liked") else tl("J’aime", "Like"), Modifier.size(20.dp), tint = if (post.liked) Color(0xFFE5447A) else p.secondary)
                Text("${post.likes}", Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge, color = if (post.liked) Color(0xFFE5447A) else p.secondary)
            }
            Box(Modifier.weight(1f))
            if (admin && post.reports > 0) Text("🚩 ${post.reports}", style = MaterialTheme.typography.labelMedium, color = p.danger)
        }
    }
}

@Composable
private fun PostPhoto(id: Long, onPhoto: (File) -> Unit) {
    val salon = TakoApp.instance.salon
    val p = LocalPalette.current
    val file by produceState(salon.cachedPhoto(id), id) { if (value == null) value = salon.photo(id) }
    val img = rememberFileImage(file, 1280)
    val ratio = img?.let { (it.width.toFloat() / it.height).coerceIn(0.62f, 2.4f) } ?: 1.5f
    Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(16.dp)).background(p.foreground.copy(alpha = 0.06f)).clickable(enabled = img != null, onClickLabel = tl("Agrandir", "Enlarge")) { file?.let(onPhoto) }) {
        if (img != null) Image(img, tl("Photo publiée", "Posted photo"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

private fun ago(ms: Long): String {
    val d = System.currentTimeMillis() - ms
    val m = d / DateUtils.MINUTE_IN_MILLIS
    return when {
        m < 1 -> tl("à l’instant", "just now")
        m < 60 -> tl("il y a $m min", "$m min ago")
        m < 24 * 60 -> tl("il y a ${m / 60} h", "${m / 60} h ago")
        m < 7 * 24 * 60 -> tl("il y a ${m / 1440} j", "${m / 1440} d ago")
        else -> L10n.shortDate(ms)
    }
}

private fun kindLabel(kind: String) = when (kind) {
    "photo" -> tl("Photo", "Photo"); "session" -> tl("Session", "Session"); "highlight" -> tl("Temps fort", "Highlight"); "trophy" -> tl("Trophée", "Trophy")
    else -> tl("Message", "Post")
}

@Composable
private fun SalonRules(modifier: Modifier, onAccept: () -> Unit) {
    val p = LocalPalette.current
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text(tl("Le Salon est public : tous les membres de TakoLogs voient ce que tu publies, avec ton pseudo. Rien n’y est chiffré, contrairement à tes discussions.", "The Salon is public: every TakoLogs member sees what you post, with your username. Nothing here is encrypted, unlike your chats."), color = p.foreground) }
        items(listOf(
            "🤝" to tl("Bienveillance : pas de haine, pas de harcèlement, pas de moquerie.", "Kindness: no hate, harassment or mockery."),
            "🚫" to tl("Aucune vente, aucun échange, aucun contact pour se procurer quoi que ce soit.", "No selling, trading or sourcing of any kind."),
            "🩹" to tl("Réduction des risques : partage ce qui protège, jamais d’incitation.", "Harm reduction: share what protects, never encourage."),
            "🙈" to tl("Pas de visages ni d’infos privées d’autres personnes sans leur accord. Les photos sont nettoyées (position, appareil) avant l’envoi.", "No faces or private info of others without consent. Photos are stripped (location, device) before upload."),
            "🚩" to tl("Signale ce qui pose problème : une publication signalée plusieurs fois est masquée en attendant l’équipe.", "Report problems: a post reported several times is hidden until the team reviews it."),
        )) { (e, t) -> Row { Text(e, Modifier.width(34.dp), fontSize = 20.sp); Text(t, color = p.foreground) } }
        item { Text(tl("Les sessions sont publiées sans doses, sauf si tu choisis de les montrer. Les publications sont effacées au bout de 6 mois.", "Sessions are posted without doses unless you choose to show them. Posts are deleted after 6 months."), color = p.secondary, style = MaterialTheme.typography.bodyMedium) }
        item { Button(onAccept, Modifier.fillMaxWidth()) { Text(tl("J’ai compris", "Got it")) } }
    }
}

@Composable
fun SalonComposerScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberMainScope()
    val username by app.social.username.collectAsState()
    var kind by rememberSaveable { mutableStateOf("text") }
    var text by rememberSaveable { mutableStateOf("") }
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    var expId by rememberSaveable { mutableStateOf<String?>(null) }
    var doses by rememberSaveable { mutableStateOf(false) }
    var highlight by rememberSaveable { mutableStateOf<String?>(null) }
    var trophy by rememberSaveable { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val recent = remember { app.journal.experiences.sortedByDescending { it.experienceDate }.take(20) }
    val notes = remember { recent.take(8).flatMap { e -> e.timedNotes.map { it.text.trim().take(400) } }.filter { it.isNotEmpty() }.distinct() }
    val mine = remember { Trophies.all.filter { app.trophies.isUnlocked(it.id) } }
    LaunchedEffect(Unit) { app.social.refresh() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val d = withContext(Dispatchers.IO) { Images.read(ctx, uri)?.let { SalonStore.prepare(it) } }
            if (d != null) photo = d else error = tl("Cette photo n’a pas pu être lue.", "This photo couldn’t be read.")
        }
    }
    val ready = when (kind) { "photo" -> photo != null; "session" -> expId != null; "highlight" -> highlight != null; "trophy" -> trophy != null; else -> text.isNotBlank() }

    TakoScreen(tl("Publier", "New post"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize().imePadding(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (username.isEmpty()) item {
                TakoCard(tint = p.accent) {
                    Text(tl("Il te faut un pseudo pour publier : c’est lui que les autres verront.", "You need a username to post: that’s what others will see."), color = p.foreground)
                    Button({ nav.navigate("contacts") }) { Text(tl("Choisir un pseudo", "Pick a username")) }
                }
            }
            item {
                ChipFlow { listOf("text" to tl("Texte", "Text"), "photo" to tl("Photo", "Photo"), "session" to tl("Session", "Session"), "highlight" to tl("Temps fort", "Highlight"), "trophy" to tl("Trophée", "Trophy")).forEach { (k, l) -> TakoChip(l, kind == k) { kind = k } } }
            }
            when (kind) {
                "photo" -> item {
                    val img = remember(photo) { photo?.let { Images.decode(it, 1280)?.asImageBitmap() } }
                    if (img != null) Image(img, tl("Photo choisie", "Chosen photo"), Modifier.fillMaxWidth().aspectRatio(img.width.toFloat() / img.height).clip(RoundedCornerShape(16.dp)))
                    FilledTonalButton({ pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(if (photo == null) tl("Choisir une photo", "Choose a photo") else tl("Changer de photo", "Change photo")) }
                }
                "session" -> {
                    item { TakoCard { ToggleRow(tl("Montrer les doses", "Show doses"), tl("Le lieu, l’humeur et tes notes ne sont jamais publiés.", "Place, mood and notes are never posted."), doses) { doses = it } } }
                    if (recent.isEmpty()) item { Text(tl("Aucune session dans ton journal.", "No sessions in your journal."), color = p.secondary) }
                    items(recent, key = { it.id }) { e -> Choice(e.title.ifBlank { "Session" }, L10n.longDate(e.experienceDate), expId == e.id) { expId = e.id } }
                }
                "highlight" -> {
                    if (notes.isEmpty()) item { Text(tl("Écris des notes dans tes sessions pour pouvoir en partager un temps fort.", "Write notes in your sessions to share a highlight."), color = p.secondary) }
                    items(notes) { n -> Choice(n, null, highlight == n) { highlight = n } }
                }
                "trophy" -> {
                    if (mine.isEmpty()) item { Text(tl("Débloque un trophée pour le partager ici.", "Unlock a trophy to share it here."), color = p.secondary) }
                    items(mine.chunked(3)) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { t ->
                                Column(Modifier.weight(1f).height(96.dp).clip(RoundedCornerShape(14.dp)).border(if (trophy == t.id) 2.5.dp else 1.dp, if (trophy == t.id) p.accent else p.foreground.copy(alpha = 0.12f), RoundedCornerShape(14.dp)).clickable { trophy = t.id }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(t.emoji, fontSize = 28.sp)
                                    Text(t.title, style = MaterialTheme.typography.labelSmall, color = p.foreground, maxLines = 2, textAlign = TextAlign.Center)
                                }
                            }
                            repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            item { OutlinedTextField(text, { text = it.take(1200) }, Modifier.fillMaxWidth(), placeholder = { Text(if (kind == "text") tl("Qu’as-tu envie de partager ?", "What would you like to share?") else tl("Ajoute un mot (facultatif)", "Add a caption (optional)")) }, minLines = 3, maxLines = 10) }
            item { Text(tl("Public : tous les membres verront cette publication avec ton pseudo", "Public: every member will see this post with your username") + if (username.isEmpty()) "." else " @$username.", style = MaterialTheme.typography.bodySmall, color = p.secondary) }
            error?.let { item { Text(it, color = p.danger) } }
            item {
                Button({
                    sending = true
                    scope.launch {
                        error = attempt {
                            val payload = when (kind) { "session" -> SalonStore.publicCard(app.journal.experience(expId)!!, doses); "highlight" -> highlight!!; "trophy" -> trophy!!; else -> "" }
                            app.salon.post(kind, text, payload, photo.takeIf { kind == "photo" })
                        }
                        sending = false
                        if (error == null) nav.popBackStack() // le fil se recharge en se réaffichant
                    }
                }, Modifier.fillMaxWidth(), enabled = ready && !sending && username.isNotEmpty()) { Text(if (sending) tl("Envoi…", "Sending…") else tl("Publier", "Post")) }
            }
        }
    }
}

@Composable
private fun Choice(title: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    TakoCard(onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = p.foreground, maxLines = 4, overflow = TextOverflow.Ellipsis)
                detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = p.secondary) }
            }
            RadioButton(selected, onClick)
        }
    }
}

/** Ligne épinglée « Salon » dans TakoApp. */
@Composable
internal fun SalonRow(onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.75f)), contentAlignment = Alignment.Center) { Icon(Icons.Default.Groups, null, Modifier.size(28.dp), tint = inkOn(p.accent)) }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Salon", style = MaterialTheme.typography.titleMedium, color = p.foreground)
                Text("public", Modifier.padding(start = 8.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall, color = p.accent)
            }
            Text(tl("Photos, sessions et temps forts de la communauté", "Photos, sessions and highlights from the community"), style = MaterialTheme.typography.bodyMedium, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
