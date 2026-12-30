package com.takohelp.takologs.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import com.takohelp.takologs.ui.kit.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Wallpaper
import com.takohelp.takologs.ui.kit.AlertDialog
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.DropdownMenu
import com.takohelp.takologs.ui.kit.DropdownMenuItem
import com.takohelp.takologs.ui.kit.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.takohelp.takologs.ui.kit.IconButton
import androidx.compose.material3.MaterialTheme
import com.takohelp.takologs.ui.kit.OutlinedTextField
import androidx.compose.material3.Text
import com.takohelp.takologs.ui.kit.TextButton
import com.takohelp.takologs.ui.kit.ToggleRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.R
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.ChatCrypto
import com.takohelp.takologs.core.Images
import com.takohelp.takologs.core.SocialPerson
import com.takohelp.takologs.core.Trophies
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.notify.Notifier
import com.takohelp.takologs.ui.ChatDates
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.ContactAvatar
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.MyAvatar
import com.takohelp.takologs.ui.ReadTicks
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.cardSurface
import com.takohelp.takologs.ui.inkOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// TakoApp : liste des discussions, contacts, fiche contact et profil.

/** Exécute une action réseau et rend son message d'erreur (null si tout va bien). */
internal suspend fun attempt(f: suspend () -> Unit): String? = try { f(); null } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { e.message ?: tl("Une erreur est survenue. Réessaie.", "Something went wrong. Try again.") }

/** Actions réseau d'un écran : elles reprennent toujours sur le fil principal (navigation, état). */
@Composable
internal fun rememberMainScope() = rememberCoroutineScope { Dispatchers.Main }

@Composable
fun TakoAppScreen(nav: NavHostController, outer: PaddingValues) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val user by app.account.user.collectAsState()
    val contacts by app.social.contacts.collectAsState()
    val threads by app.chat.threads.collectAsState()
    val enabled by app.chat.enabled.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var refused by remember { mutableStateOf<String?>(null) }
    val call = rememberCaller { refused = it }
    LaunchedEffect(user?.id) { app.chat.bind(); app.shared.bind(); app.social.refresh(); app.chat.refresh() }

    val q = query.trim().lowercase()
    val people = contacts.friends.filter { f -> q.isEmpty() || f.display.lowercase().contains(q) || f.name.lowercase().contains(q) || threads[f.id].orEmpty().any { it.text.lowercase().contains(q) } }
        .sortedWith(compareByDescending<SocialPerson> { threads[it.id]?.lastOrNull()?.date ?: 0L }.thenBy { it.display })

    Notice(refused) { refused = null }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = outer.calculateBottomPadding() + 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("TakoApp", style = MaterialTheme.typography.headlineMedium, color = p.foreground)
                    Text(tl("Discussions privées, Salon et Tako AI", "Private chats, Salon and Tako AI"), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                }
                if (user != null) IconButton(onClick = { nav.navigate("contacts") }) { Icon(Icons.Default.Group, tl("Mes contacts", "My contacts"), tint = p.foreground) }
                IconButton(onClick = { nav.navigate("wallpaper?user=") }) { Icon(Icons.Default.Wallpaper, tl("Fond des discussions", "Chat wallpaper"), tint = p.foreground) }
                Box(Modifier.clip(CircleShape).clickable(onClickLabel = tl("Modifier mon profil", "Edit my profile")) { nav.navigate("profile") }) {
                    MyAvatar(46.dp)
                    Box(Modifier.align(Alignment.BottomEnd).size(18.dp).clip(CircleShape).background(p.accent).border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Edit, null, Modifier.size(10.dp), tint = inkOn(p.accent))
                    }
                }
            }
        }
        if (contacts.friends.isNotEmpty()) item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Rechercher", "Search")) }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, radius = 22.dp)
        }
        item {
            Column(Modifier.fillMaxWidth().cardSurface(p, 22.dp)) {
                var first = true
                @Composable fun line() { if (!first) HorizontalDivider(Modifier.padding(start = 82.dp), color = p.foreground.copy(alpha = 0.08f)); first = false }
                if (q.isEmpty() || "tako ai".contains(q)) { line(); TakoAIRow { nav.navigate("takoai") } }
                if (user != null && (q.isEmpty() || "salon".contains(q))) { line(); SalonRow { nav.navigate("salon") } }
                if (enabled) people.forEach { line(); ConversationRow(nav, it, call) }
            }
        }
        item {
            when {
                user == null -> Prompt(tl("Connecte-toi pour écrire à tes contacts.", "Sign in to message your contacts."), tl("Se connecter", "Sign in")) { nav.navigate("account") }
                !enabled -> ActivationCard()
                contacts.friends.isEmpty() -> Prompt(tl("Ajoute un contact pour commencer une discussion.", "Add a contact to start a chat."), tl("Mes contacts", "My contacts")) { nav.navigate("contacts") }
                people.isEmpty() -> Text(tl("Aucun résultat.", "No results."), color = p.secondary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                else -> Text(
                    tl("🔒 Messages chiffrés de bout en bout : ni TakoLogs ni le serveur ne peuvent les lire.", "🔒 End-to-end encrypted messages: neither TakoLogs nor the server can read them."),
                    style = MaterialTheme.typography.labelSmall, color = p.secondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                )
            }
        }
    }
}

@Composable
internal fun Notice(text: String?, close: () -> Unit) {
    if (text != null) AlertDialog(close, text = { Text(text) }, confirmButton = { TextButton(close) { Text("OK") } })
}

@Composable
private fun Prompt(text: String, button: String, onClick: () -> Unit) = TakoCard {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Default.Lock, null, Modifier.size(36.dp), tint = p.accent)
        Text(text, textAlign = TextAlign.Center, color = p.foreground)
        Button(onClick) { Text(button) }
    }
}

/** Activation explicite : le serveur ne garde qu'une clé par compte, un autre téléphone cesserait de lire les nouveaux messages. */
@Composable
private fun ActivationCard() {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val scope = rememberMainScope()
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    TakoCard(tint = p.accent) {
        Text(tl("Activer la messagerie sur ce téléphone", "Turn on messaging on this phone"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
        Text(
            tl("Tes messages seront chiffrés de bout en bout : la clé est créée ici et ne quitte pas ce téléphone.", "Your messages will be end-to-end encrypted: the key is created here and never leaves this phone."),
            style = MaterialTheme.typography.bodyMedium, color = p.foreground,
        )
        Text(
            tl("Un seul téléphone par compte. Si tu utilises déjà TakoApp sur un iPhone avec ce compte, il ne pourra plus lire les nouveaux messages.", "One phone per account. If you already use TakoApp on an iPhone with this account, it won’t be able to read new messages."),
            style = MaterialTheme.typography.bodySmall, color = p.secondary,
        )
        error?.let { Text(it, color = p.danger, style = MaterialTheme.typography.bodySmall) }
        Button({ ask = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(if (busy) tl("Activation…", "Turning on…") else tl("Activer TakoApp", "Turn on TakoApp")) }
    }
    if (ask) ActivateDialog({ ask = false }) { ask = false; busy = true; scope.launch { error = attempt { app.chat.enable() }; busy = false } }
}

/** Une clé par compte : activer ici retire la lecture des nouveaux messages à un autre téléphone. L'accord est toujours demandé. */
@Composable
internal fun ActivateDialog(onDismiss: () -> Unit, onActivate: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tl("Utiliser TakoApp sur ce téléphone ?", "Use TakoApp on this phone?")) },
        text = { Text(tl("Les nouveaux messages ne seront lisibles que sur ce téléphone. Un iPhone connecté au même compte garde son historique, mais ne pourra plus lire la suite.", "New messages will only be readable on this phone. An iPhone signed in to the same account keeps its history but can’t read what comes next.")) },
        confirmButton = {
            TextButton(onActivate) { Text(tl("Activer", "Turn on")) }
        },
        dismissButton = { TextButton(onDismiss) { Text(tl("Annuler", "Cancel")) } },
    )
}

@Composable
private fun TakoAIRow(onClick: () -> Unit) {
    val p = LocalPalette.current
    val last = aiHistory.lastOrNull()
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) { Icon(Icons.Default.AutoAwesome, null, Modifier.size(26.dp), tint = inkOn(p.accent)) }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tako AI", style = MaterialTheme.typography.titleMedium, color = p.foreground)
                Icon(Icons.Default.Verified, null, Modifier.padding(start = 4.dp).size(14.dp), tint = p.accent)
            }
            Text(
                last?.let { (if (it.role == "user") tl("Toi : ", "You: ") else "") + it.content.replace('\n', ' ') } ?: tl("Pose-moi tes questions, je réponds 24 h/24.", "Ask me anything, any time."),
                style = MaterialTheme.typography.bodyMedium, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Default.PushPin, tl("Épinglée", "Pinned"), Modifier.size(14.dp), tint = p.secondary)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(nav: NavHostController, person: SocialPerson, call: (String, Boolean) -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val scope = rememberMainScope()
    val threads by app.chat.threads.collectAsState()
    val unread by app.chat.unread.collectAsState()
    val pinned by app.social.pinned.collectAsState()
    val last = threads[person.id]?.lastOrNull()
    val n = unread[person.id] ?: 0
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = { menu = true }, onClick = { nav.navigate("messages/${Uri.encode(person.id)}") }).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            ContactAvatar(person, 54.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(person.display, style = MaterialTheme.typography.titleMedium, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (last != null) Text(ChatDates.short(last.date), style = MaterialTheme.typography.labelSmall, color = if (n > 0) p.accent else p.secondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (last != null && last.sender == app.chat.me) ReadTicks(last.readAt != null, p.secondary)
                    Text(last?.preview ?: tl("Touche pour écrire", "Tap to write"), style = MaterialTheme.typography.bodyMedium, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (person.id in pinned) Icon(Icons.Default.PushPin, tl("Raccourci", "Shortcut"), Modifier.size(13.dp), tint = p.secondary)
                    if (n > 0) Box(Modifier.clip(CircleShape).background(p.accent).widthIn(min = 22.dp).padding(horizontal = 6.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                        Text("$n", fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = inkOn(p.accent))
                    }
                }
            }
        }
        DropdownMenu(menu, { menu = false }) {
            ContactMenuItems(nav, person.id, { menu = false }, call)
            DropdownMenuItem({ Text(tl("Effacer la discussion sur ce téléphone", "Clear chat on this phone"), color = p.danger) }, { menu = false; scope.launch { app.chat.clear(person.id) } })
        }
    }
}

// --- Contacts ---

@Composable
private fun PersonRow(person: SocialPerson, onClick: () -> Unit, trailing: @Composable RowScope.() -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().cardSurface(p, 16.dp).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ContactAvatar(person, 40.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(person.display, style = MaterialTheme.typography.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (person.username.isNotEmpty() && person.name.isNotEmpty()) Text(person.name, style = MaterialTheme.typography.bodySmall, color = p.secondary, maxLines = 1)
            val t = badges(person)
            if (t.isNotEmpty()) Text(t.take(6).joinToString("") { it.emoji } + "  ${person.trophies.size} 🏆", style = MaterialTheme.typography.labelSmall, color = p.secondary)
        }
        trailing()
    }
}

/** Trophées connus de cette version (l'iPhone en a quelques-uns de plus). */
private fun badges(person: SocialPerson) = person.trophies.toSet().let { s -> Trophies.all.filter { it.id in s } }

@Composable
fun ContactsScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val scope = rememberMainScope()
    val user by app.account.user.collectAsState()
    val username by app.social.username.collectAsState()
    val contacts by app.social.contacts.collectAsState()
    var pseudo by rememberSaveable(username) { mutableStateOf(username) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SocialPerson>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { app.social.refresh() }

    fun run(f: suspend () -> String?) { busy = true; scope.launch { val e = attempt { message = f() }; if (e != null) message = e; busy = false } }
    fun request(username: String? = null, id: String? = null) = run {
        if (app.social.request(username?.lowercase()?.trim(' ', '@'), id) == "accepted") tl("Vous êtes maintenant en contact.", "You’re now connected.") else tl("Demande envoyée.", "Request sent.")
    }
    fun search() {
        val q = query.trim().trim('@'); if (q.length < 2) return
        run { results = app.social.search(q); if (results.isEmpty()) tl("Aucun résultat pour « $q ».", "No results for “$q”.") else null }
    }

    TakoScreen(tl("Contacts", "Contacts"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(tl("Ajoute les personnes avec qui tu partages tes sessions. Rien n’est public : seul ton pseudo est visible.", "Add the people you share sessions with. Nothing is public: only your username is visible."), style = MaterialTheme.typography.bodyMedium, color = p.secondary)
            }
            if (user == null) {
                item { Prompt(tl("Connecte-toi à ton compte TakoLogs pour créer un pseudo et ajouter des contacts.", "Sign in to your TakoLogs account to create a username and add contacts."), tl("Se connecter", "Sign in")) { nav.navigate("account") } }
                return@LazyColumn
            }
            item {
                TakoCard {
                    Text(if (username.isEmpty()) tl("Choisis ton pseudo", "Choose your username") else tl("Ton pseudo", "Your username"), style = MaterialTheme.typography.titleMedium, color = p.accent)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            pseudo, { v -> pseudo = v.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '.' }.take(20) }, Modifier.weight(1f), prefix = { Text("@") },
                            placeholder = { Text("tako.fan") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                        )
                        Button({ run { app.social.setUsername(pseudo); tl("Pseudo enregistré : @${app.social.username.value}", "Username saved: @${app.social.username.value}") } }, enabled = !busy && pseudo.length >= 3 && pseudo != username) { Text(tl("Enregistrer", "Save"), maxLines = 1) }
                    }
                    Text(tl("3 à 20 caractères : lettres minuscules, chiffres, point ou tiret bas. Les autres membres te trouvent avec.", "3–20 characters: lowercase letters, digits, dot or underscore. Other members find you with it."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                }
            }
            message?.let { item { Text(it, color = p.foreground, style = MaterialTheme.typography.bodyMedium) } }
            if (username.isEmpty()) return@LazyColumn
            item {
                TakoCard {
                    Text(tl("Ajouter un contact", "Add a contact"), style = MaterialTheme.typography.titleMedium, color = p.accent)
                    OutlinedTextField(
                        query, { query = it; results = emptyList() }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Pseudo", "Username")) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search), keyboardActions = KeyboardActions { search() },
                        trailingIcon = { IconButton({ search() }, enabled = query.trim().length >= 2) { Icon(Icons.Default.Search, tl("Chercher", "Search")) } },
                    )
                    results.forEach { r -> PersonRow(r, { nav.navigate("contact/${Uri.encode(r.id)}") }) { Relation(r, { request(id = r.id) }) { run { app.social.respond(r, true); null } } } }
                    if (results.isEmpty() && query.trim().length >= 3) FilledTonalButton({ request(username = query) }, enabled = !busy) {
                        Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(16.dp)); Text(tl(" Envoyer une demande à @", " Send a request to @") + query.trim(' ', '@').lowercase(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (contacts.incoming.isNotEmpty()) {
                item { Text(tl("Demandes reçues", "Requests received"), style = MaterialTheme.typography.titleMedium, color = p.accent) }
                items(contacts.incoming, key = { "in" + it.id }) { r ->
                    PersonRow(r, { nav.navigate("contact/${Uri.encode(r.id)}") }) {
                        IconButton({ run { app.social.respond(r, false); null } }) { Icon(Icons.Default.Close, tl("Refuser", "Decline"), tint = p.secondary) }
                        IconButton({ run { app.social.respond(r, true); null } }) { Icon(Icons.Default.Check, tl("Accepter", "Accept"), tint = p.good) }
                    }
                }
            }
            item { Text(tl("Mes contacts", "My contacts") + " · ${contacts.friends.size}", style = MaterialTheme.typography.titleMedium, color = p.accent) }
            if (contacts.friends.isEmpty()) item { Text(tl("Pas encore de contact. Cherche un pseudo, ou ajoute un membre depuis une session partagée.", "No contacts yet. Search a username, or add a member from a shared session."), style = MaterialTheme.typography.bodyMedium, color = p.secondary) }
            items(contacts.friends, key = { "ok" + it.id }) { r ->
                PersonRow(r, { nav.navigate("contact/${Uri.encode(r.id)}") }) { IconButton({ nav.navigate("messages/${Uri.encode(r.id)}") }) { Icon(Icons.AutoMirrored.Filled.Send, tl("Écrire", "Message"), tint = p.accent) } }
            }
            if (contacts.outgoing.isNotEmpty()) {
                item { Text(tl("En attente", "Pending"), style = MaterialTheme.typography.titleMedium, color = p.accent) }
                items(contacts.outgoing, key = { "out" + it.id }) { r -> PersonRow(r, { nav.navigate("contact/${Uri.encode(r.id)}") }) { TextButton({ run { app.social.remove(r); null } }) { Text(tl("Annuler", "Cancel")) } } }
            }
        }
    }
}

@Composable
private fun Relation(person: SocialPerson, onAdd: () -> Unit, onAccept: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    app.social.contacts.collectAsState().value
    when (app.social.relation(person.id)) {
        "friend" -> Text(tl("✓ Contact", "✓ Contact"), style = MaterialTheme.typography.labelLarge, color = p.accent)
        "pending" -> Text(tl("Envoyée", "Sent"), style = MaterialTheme.typography.labelLarge, color = p.secondary)
        "incoming" -> Button(onAccept) { Text(tl("Accepter", "Accept")) }
        else -> if (person.id == app.socialApi.myId) Text(tl("Toi", "You"), color = p.secondary) else IconButton(onAdd) { Icon(Icons.Default.PersonAdd, tl("Ajouter aux contacts", "Add to contacts"), tint = p.accent) }
    }
}

/** Fiche d'un contact : photo, nom, trophées, actions. */
@Composable
fun ContactCardScreen(nav: NavHostController, id: String) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val scope = rememberMainScope()
    val contacts by app.social.contacts.collectAsState()
    val pinned by app.social.pinned.collectAsState()
    val person = remember(contacts) { contacts.run { friends + incoming + outgoing }.firstOrNull { it.id == id } }
    var confirm by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val friend = contacts.friends.any { it.id == id }
    TakoScreen(tl("Contact", "Contact"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (person == null) { item { Text(tl("Cette personne n’est plus dans tes contacts.", "This person is no longer in your contacts."), color = p.secondary) }; return@LazyColumn }
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContactAvatar(person, 96.dp)
                    Text(person.display, style = MaterialTheme.typography.headlineSmall, color = p.foreground)
                    if (person.username.isNotEmpty() && person.name.isNotEmpty()) Text(person.name, color = p.secondary)
                }
            }
            if (friend) item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ nav.navigate("messages/${Uri.encode(id)}") { popUpTo("messages/{id}") { inclusive = true } } }, Modifier.weight(1f)) { Text(tl("Écrire", "Message"), maxLines = 1) }
                    FilledTonalButton({ app.social.togglePin(id) }, Modifier.weight(1.4f)) { Text(if (id in pinned) tl("Retirer du raccourci", "Unpin") else tl("Mettre en raccourci", "Add shortcut"), maxLines = 1) }
                }
            }
            item {
                TakoCard {
                    val list = badges(person)
                    Text(tl("Trophées · ${list.size} sur ${Trophies.all.size}", "Trophies · ${list.size} of ${Trophies.all.size}"), style = MaterialTheme.typography.titleMedium, color = p.accent)
                    if (list.isEmpty()) Text(tl("Pas encore de trophée affiché.", "No trophies shown yet."), color = p.secondary)
                    list.forEach { t -> Text("${t.emoji}  ${t.title}", color = p.foreground, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            error?.let { item { Text(it, color = p.danger) } }
            if (friend) item { TextButton({ confirm = true }) { Text(tl("Retirer des contacts", "Remove contact"), color = p.danger) } }
        }
    }
    if (confirm && person != null) AlertDialog(
        onDismissRequest = { confirm = false }, title = { Text(tl("Retirer ${person.display} ?", "Remove ${person.display}?")) },
        text = { Text(tl("Vous ne pourrez plus vous écrire. La discussion reste sur ce téléphone.", "You won’t be able to message each other. The chat stays on this phone.")) },
        confirmButton = { TextButton({ confirm = false; scope.launch { error = attempt { app.social.remove(person) } } }) { Text(tl("Retirer", "Remove"), color = p.danger) } },
        dismissButton = { TextButton({ confirm = false }) { Text(tl("Annuler", "Cancel")) } },
    )
}

// --- Mon profil ---

@Composable
fun ProfileScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberMainScope()
    val s by app.prefs.settings.collectAsState()
    val user by app.account.user.collectAsState()
    val username by app.social.username.collectAsState()
    val share by app.social.sharePhoto.collectAsState()
    val avatar by app.social.avatarVersion.collectAsState()
    val enabled by app.chat.enabled.collectAsState()
    val devices by app.social.pushDevices.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var notif by remember { mutableStateOf(Notifier.canPost(ctx)) }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notif = Notifier.canPost(ctx) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val jpeg = withContext(Dispatchers.IO) { Images.read(ctx, uri)?.let(Images::avatar) }
            if (jpeg == null) message = tl("Cette image n’a pas pu être lue.", "This picture couldn’t be read.") else app.social.setAvatar(jpeg)
        }
    }
    LaunchedEffect(user?.id) { if (user != null) app.social.refreshPushStatus() }
    val choose = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    TakoScreen(tl("Mon profil", "My profile"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                TakoCard {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // La pastille déborde du rond : seul l'avatar est découpé, pas la zone tactile.
                        Box(Modifier.clickable(onClickLabel = tl("Changer ma photo", "Change my photo"), onClick = choose)) {
                            MyAvatar(116.dp)
                            Box(Modifier.align(Alignment.BottomEnd).size(36.dp).clip(CircleShape).background(p.accent).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Default.CameraAlt, null, Modifier.size(18.dp), tint = inkOn(p.accent)) }
                        }
                        Text(if (username.isNotEmpty()) "@$username" else s.name.ifBlank { tl("Mon profil", "My profile") }, style = MaterialTheme.typography.titleLarge, color = p.foreground)
                        ChipFlow {
                            FilledTonalButton(choose) { Text(tl("Choisir une photo", "Choose a photo")) }
                            if (avatar > 0) FilledTonalButton({ scope.launch { app.social.setAvatar(null) } }) { Icon(Icons.Default.Delete, null, Modifier.size(16.dp)); Text(tl(" Retirer", " Remove")) }
                        }
                        Text(tl("Avatars TakoLogs", "TakoLogs avatars"), style = MaterialTheme.typography.labelLarge, color = p.secondary)
                        ChipFlow {
                            LogoAvatar.all.forEach { a ->
                                Box(Modifier.clickable(onClickLabel = tl("Choisir l’avatar ${a.name}", "Pick the ${a.name} avatar")) { scope.launch { app.social.setAvatar(withContext(Dispatchers.Default) { a.jpeg() }) } }) { LogoAvatarImage(a, 46.dp) }
                            }
                        }
                    }
                    message?.let { Text(it, color = p.danger) }
                }
            }
            item {
                TakoCard {
                    OutlinedTextField(s.name, { v -> app.prefs.update { it.copy(name = v) } }, Modifier.fillMaxWidth(), label = { Text(tl("Prénom ou surnom", "First name or nickname")) }, singleLine = true)
                    if (user != null) {
                        ToggleRow(tl("Montrer ma photo à mes contacts", "Show my photo to my contacts"),
                            tl("Seuls tes contacts TakoApp la voient. Elle est gardée sur le serveur TakoLogs ; tes messages, eux, restent chiffrés de bout en bout.", "Only your TakoApp contacts see it. It’s kept on the TakoLogs server; your messages stay end-to-end encrypted."),
                            share) { v -> scope.launch { app.social.setSharePhoto(v) } }
                        FilledTonalButton({ nav.navigate("contacts") }, Modifier.fillMaxWidth()) { Text(if (username.isEmpty()) tl("Choisir mon pseudo", "Choose my username") else tl("Mon pseudo et mes contacts", "My username and contacts")) }
                    } else Button({ nav.navigate("account") }, Modifier.fillMaxWidth()) { Text(tl("Se connecter", "Sign in")) }
                }
            }
            item {
                TakoCard {
                    Text(tl("Être prévenu des messages", "Message alerts"), style = MaterialTheme.typography.titleMedium, color = p.accent)
                    if (notif) Text(tl("✓ Notifications autorisées. App fermée, Android relève les messages toutes les 15 minutes environ.", "✓ Notifications allowed. When the app is closed, Android checks messages about every 15 minutes."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                    else Button({ if (Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS) }, Modifier.fillMaxWidth()) { Text(tl("Autoriser les notifications", "Allow notifications")) }
                    ToggleRow(tl("Masquer le contenu", "Hide content"), tl("Les notifications n’affichent ni le nom ni le texte.", "Notifications show neither the name nor the text."), s.hideNotifications) { v -> app.prefs.update { it.copy(hideNotifications = v) } }
                    if (enabled) {
                        Text(tl("Alertes instantanées", "Instant alerts"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                        Text(
                            if ((devices ?: 0) > 0) tl("Actives sur ${devices} appareil(s), par les notifications web de takologs.com.", "On for $devices device(s), through takologs.com web notifications.")
                            else tl("Pour être prévenu tout de suite même app fermée, active les notifications web de takologs.com dans ton navigateur.", "To be alerted right away even when the app is closed, turn on takologs.com web notifications in your browser."),
                            style = MaterialTheme.typography.bodySmall, color = p.secondary,
                        )
                        ChipFlow {
                            FilledTonalButton({ scope.launch { message = attempt { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.social.pushSetupUrl()))) } } }) { Text(tl("Configurer", "Set up")) }
                            if ((devices ?: 0) > 0) FilledTonalButton({ scope.launch { message = app.social.sendPushTest().let { if (it == null || it == 0) tl("Le test n’est pas parti.", "The test wasn’t sent.") else null } } }) { Text(tl("Tester", "Test")) }
                        }
                    }
                }
            }
            if (enabled) item {
                TakoCard {
                    Text(tl("Chiffrement", "Encryption"), style = MaterialTheme.typography.titleMedium, color = p.accent)
                    Text(tl("Ton empreinte", "Your fingerprint"), style = MaterialTheme.typography.labelLarge, color = p.secondary)
                    Text(ChatCrypto.fingerprint(app.chat.myPublicKey), fontFamily = FontFamily.Monospace, color = p.foreground)
                    Text(tl("Tu as rouvert TakoApp sur un autre téléphone et les nouveaux messages sont illisibles ici ? Reprends la messagerie sur celui-ci.", "Did you open TakoApp on another phone and new messages are unreadable here? Take messaging back to this one."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                    FilledTonalButton({ scope.launch { message = attempt { app.chat.enable() } } }) { Text(tl("Reprendre ici", "Take back here")) }
                }
            }
        }
    }
}
