package com.takohelp.takologs.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.takohelp.takologs.ui.kit.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.Checkbox
import com.takohelp.takologs.ui.kit.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.takohelp.takologs.ui.kit.OutlinedTextField
import com.takohelp.takologs.ui.kit.Slider
import androidx.compose.material3.Text
import com.takohelp.takologs.ui.kit.TextButton
import com.takohelp.takologs.ui.kit.ToggleRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.ChatCrypto
import com.takohelp.takologs.core.Images
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.Route
import com.takohelp.takologs.core.SessionCard as SessionSummaryCard
import com.takohelp.takologs.core.Trophies
import com.takohelp.takologs.core.rankContacts
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ChatBackdrop
import com.takohelp.takologs.ui.ContactAvatar
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.WallpaperArt
import com.takohelp.takologs.ui.Wallpapers
import com.takohelp.takologs.ui.chatSurface
import com.takohelp.takologs.ui.inkOn
import com.takohelp.takologs.ui.parseHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Pages autour d'une discussion : infos et sécurité, sessions, fond d'écran.

@Composable
fun ChatInfoScreen(nav: NavHostController, peer: String) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val person = app.social.person(peer)
    TakoScreen(tl("Infos et sécurité", "Info & security"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (person != null) item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContactAvatar(person, 96.dp)
                    Text(person.display, style = MaterialTheme.typography.headlineSmall, color = p.foreground)
                    val t = person.trophies.toSet().let { s -> Trophies.all.filter { it.id in s } }
                    if (t.isNotEmpty()) Text(t.take(8).joinToString(" ") { it.emoji })
                    FilledTonalButton({ nav.navigate("contact/${Uri.encode(peer)}") }) { Text(tl("Fiche du contact", "Contact card")) }
                }
            }
            item {
                TakoCard {
                    Text(tl("Chiffrement", "Encryption"), style = MaterialTheme.typography.titleMedium, color = p.accent)
                    Text(tl("Empreinte de ton contact", "Your contact’s fingerprint"), style = MaterialTheme.typography.labelLarge, color = p.secondary)
                    Text(app.chat.fingerprint(peer) ?: "—", fontFamily = FontFamily.Monospace, color = p.foreground)
                    Text(tl("Ton empreinte", "Your fingerprint"), style = MaterialTheme.typography.labelLarge, color = p.secondary)
                    Text(ChatCrypto.fingerprint(app.chat.myPublicKey), fontFamily = FontFamily.Monospace, color = p.foreground)
                    Text(tl("Comparez ces empreintes de vive voix : si elles correspondent des deux côtés, personne ne s’est glissé entre vous.", "Compare these fingerprints in person: if they match on both sides, nobody is in between."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                }
            }
            item {
                TakoCard {
                    Text(tl("Comment c’est chiffré", "How it’s encrypted"), style = MaterialTheme.typography.titleMedium, color = p.accent)
                    Text(
                        tl("Ton téléphone crée une clé privée qui ne le quitte jamais. Avec la clé publique de ton contact, il calcule une clé de conversation de 256 bits (X25519 puis HKDF-SHA256) que vous êtes seuls à connaître. Chaque message, photo ou fichier, et le nom des fichiers, est chiffré et authentifié (ChaCha20-Poly1305) avant de partir.",
                            "Your phone creates a private key that never leaves it. With your contact’s public key, it computes a 256-bit conversation key (X25519 then HKDF-SHA256) that only the two of you know. Every message, photo or file, and file names, are encrypted and authenticated (ChaCha20-Poly1305) before leaving."),
                        style = MaterialTheme.typography.bodySmall, color = p.foreground,
                    )
                    Text(
                        tl("Le serveur ne voit que qui écrit à qui et quand. Les messages y restent 60 jours au plus, chiffrés, et sont gardés sur ce téléphone. Pièces jointes : 600 Ko maximum.",
                            "The server only sees who writes to whom and when. Messages stay there 60 days at most, encrypted, and are kept on this phone. Attachments: 600 KB max."),
                        style = MaterialTheme.typography.bodySmall, color = p.secondary,
                    )
                }
            }
        }
    }
}

/** Choix d'une session du journal à envoyer, depuis la discussion. */
@Composable
fun SessionPickerScreen(nav: NavHostController, peer: String) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    var doses by rememberSaveable { mutableStateOf(true) }
    val sessions = remember { app.journal.experiences.take(40) }
    TakoScreen(tl("Partager une session", "Share a session"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { TakoCard { ToggleRow(tl("Inclure les doses", "Include doses"), tl("Le résumé part chiffré de bout en bout.", "The summary is sent end-to-end encrypted."), doses) { doses = it } } }
            if (sessions.isEmpty()) item { Text(tl("Aucune session dans ton journal.", "No sessions in your journal."), color = p.secondary) }
            items(sessions, key = { it.id }) { e ->
                TakoCard(onClick = { app.appScope.launch { app.chat.sendSession(SessionSummaryCard.from(e, doses, app.shared.linkFor(e.id)?.code), peer) }; nav.popBackStack() }, padding = 14.dp) {
                    Text(e.title.ifBlank { "Session" }, style = MaterialTheme.typography.titleSmall, color = p.foreground)
                    Text(L10n.longDate(e.experienceDate) + " · " + e.sortedIngestions.map { nameOf(it) }.distinct().take(4).joinToString(", "), style = MaterialTheme.typography.bodySmall, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Session reçue ou envoyée, en grand. */
@Composable
fun SessionCardScreen(nav: NavHostController, peer: String, id: Long) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val m0 = remember { app.chat.threads.value[peer]?.firstOrNull { it.id == id } }
    val card = remember { m0?.card }
    TakoScreen(card?.title ?: tl("Session partagée", "Shared session"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (card == null) { item { Text(tl("Ce résumé n’est plus disponible.", "This summary is no longer available."), color = p.secondary) }; return@LazyColumn }
            item {
                Text(tl("Partagée par ", "Shared by ") + (if (m0?.sender == app.chat.me) tl("toi", "you") else app.social.person(peer)?.display ?: tl("ton contact", "your contact")) + " · " + L10n.longDate(card.start), color = p.secondary, style = MaterialTheme.typography.bodyMedium)
            }
            card.code?.let { c -> item { Button({ nav.navigate("shared/${Uri.encode(c)}") }, Modifier.fillMaxWidth()) { Text(tl("Suivre la session en direct", "Follow the live session")) } } }
            item {
                TakoCard {
                    if (card.items.isEmpty()) Text(tl("Aucune prise pour l’instant", "No doses yet"), color = p.secondary)
                    card.items.forEach { i ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(L10n.time(i.time), Modifier.width(52.dp), style = MaterialTheme.typography.labelLarge, color = p.accent)
                            Column {
                                Text(i.name, style = MaterialTheme.typography.titleSmall, color = p.foreground)
                                Text(listOf(i.doseText, Route.label(Route.normalize(i.route)), i.end?.let { tl("jusqu’à ", "until ") + L10n.time(it) } ?: "").filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                            }
                        }
                    }
                }
            }
            item { Text(tl("Ce résumé a été envoyé chiffré de bout en bout. Il reste sur ton téléphone, dans la discussion.", "This summary was sent end-to-end encrypted. It stays on your phone, in the chat."), style = MaterialTheme.typography.bodySmall, color = p.secondary) }
        }
    }
}

/** Envoi d'une session à un ou plusieurs contacts, depuis la session elle-même. */
@Composable
fun SendSessionScreen(nav: NavHostController, expId: String) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val scope = rememberMainScope()
    val contacts by app.social.contacts.collectAsState()
    val threads by app.chat.threads.collectAsState()
    val pinned by app.social.pinned.collectAsState()
    val enabled by app.chat.enabled.collectAsState()
    val user by app.account.user.collectAsState()
    val exp = app.journal.experience(expId)
    var doses by rememberSaveable { mutableStateOf(true) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var sending by remember { mutableStateOf(false) }
    val error by app.chat.error.collectAsState()
    LaunchedEffect(Unit) { app.social.refresh() }
    val ranked = remember(contacts, pinned) { rankContacts(contacts.friends, threads, pinned) }
    val q = query.trim().lowercase()
    fun toggle(id: String) { selected = if (id in selected) selected - id else selected + id }

    TakoScreen(tl("Envoyer sur TakoApp", "Send on TakoApp"), { app.chat.error.value = null; nav.popBackStack() }) { m ->
        if (exp == null) return@TakoScreen
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { TakoCard { SessionCardContent(SessionSummaryCard.from(exp, doses), p.foreground, Modifier.fillMaxWidth(), 3) } }
            item { TakoCard { ToggleRow(tl("Inclure les doses", "Include doses"), null, doses) { doses = it } } }
            when {
                user == null -> item { Text(tl("Connecte-toi à ton compte TakoLogs pour envoyer ta session dans TakoApp.", "Sign in to your TakoLogs account to send your session in TakoApp."), color = p.secondary) }
                !enabled -> item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(tl("Active d’abord TakoApp sur ce téléphone.", "Turn on TakoApp on this phone first."), color = p.secondary); Button({ nav.navigate("chat") }) { Text(tl("Ouvrir TakoApp", "Open TakoApp")) } } }
                ranked.isEmpty() -> item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(tl("Ajoute des contacts dans TakoApp pour leur envoyer tes sessions.", "Add contacts in TakoApp to send them your sessions."), color = p.secondary); Button({ nav.navigate("contacts") }) { Text(tl("Mes contacts", "My contacts")) } } }
                else -> {
                    item {
                        Text(tl("Suggestions", "Suggestions"), style = MaterialTheme.typography.titleMedium, color = p.accent)
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            ranked.take(6).forEach { c ->
                                Column(Modifier.width(66.dp).clickable { toggle(c.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box { ContactAvatar(c, 56.dp); if (c.id in selected) Box(Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, tl("Choisi", "Selected"), Modifier.size(15.dp), tint = inkOn(p.accent)) } }
                                    Text(c.display, style = MaterialTheme.typography.labelSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    if (ranked.size > 6) item { OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Rechercher un contact", "Search contacts")) }, singleLine = true) }
                    item {
                        TakoCard(padding = 8.dp) {
                            ranked.filter { q.isEmpty() || it.display.lowercase().contains(q) || it.name.lowercase().contains(q) }.forEach { c ->
                                Row(Modifier.fillMaxWidth().clickable { toggle(c.id) }.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ContactAvatar(c, 38.dp)
                                    Text(c.display, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleSmall, color = p.foreground, maxLines = 1)
                                    Checkbox(c.id in selected, { toggle(c.id) })
                                }
                            }
                        }
                    }
                    error?.let { item { Text(it, color = p.danger) } }
                    item {
                        Button({
                            sending = true; app.chat.error.value = null
                            scope.launch {
                                val card = SessionSummaryCard.from(exp, doses, app.shared.linkFor(exp.id)?.code)
                                val left = selected.filterNot { app.chat.sendSession(card, it) }
                                sending = false; selected = left.toSet()
                                if (left.isEmpty()) nav.popBackStack()
                            }
                        }, Modifier.fillMaxWidth(), enabled = selected.isNotEmpty() && !sending) {
                            Text(if (sending) tl("Envoi…", "Sending…") else tl("Envoyer", "Send") + if (selected.isEmpty()) "" else " (${selected.size})")
                        }
                    }
                }
            }
            item { Text(tl("Le résumé part chiffré de bout en bout : seuls tes destinataires peuvent le lire.", "The summary is end-to-end encrypted: only your recipients can read it."), style = MaterialTheme.typography.bodySmall, color = p.secondary) }
        }
    }
}

// --- Fond d'écran ---

@Composable
fun WallpaperScreen(nav: NavHostController, peer: String?) {
    val app = TakoApp.instance
    val walls = app.wallpapers
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberMainScope()
    val s by walls.state.collectAsState()
    var only by rememberSaveable { mutableStateOf(peer != null && walls.hasOwn(peer)) }
    val target = if (only) peer else null
    val current = walls.choice(target)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { Images.read(ctx, uri)?.let { walls.setPhoto(it, target) } } }
    }

    @Composable fun tile(id: String, label: String, modifier: Modifier) {
        val on = current == id
        Column(modifier.clickable { walls.set(id, target) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(14.dp)).background(p.background).border(if (on) 2.5.dp else 1.dp, if (on) p.accent else p.foreground.copy(alpha = 0.15f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                WallpaperArt(id)
                if (on) Box(Modifier.size(26.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, tl("Choisi", "Selected"), Modifier.size(18.dp), tint = inkOn(p.accent)) }
            }
            if (label.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelSmall, color = p.foreground, maxLines = 1)
        }
    }
    @Composable fun grid(title: String, tiles: List<Pair<String, String>>) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = p.accent)
        tiles.chunked(4).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { (id, l) -> tile(id, l, Modifier.weight(1f)) }; repeat(4 - row.size) { Box(Modifier.weight(1f)) } } }
    }

    TakoScreen(tl("Fond d’écran", "Wallpaper"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item {
                Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(22.dp)).background(p.background)) {
                    ChatBackdrop(target)
                    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                        Text(tl("Coucou, ça va ce soir ?", "Hey, how’s tonight going?"), Modifier.chatSurface(RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp), color = p.foreground, style = MaterialTheme.typography.bodyMedium)
                        Text(tl("Tranquille, j’ai bu de l’eau 💧", "Chill, I drank water 💧"), Modifier.align(Alignment.End).chatSurface(RoundedCornerShape(16.dp), p.accent).padding(horizontal = 12.dp, vertical = 8.dp), color = inkOn(p.accent), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (peer != null) item { ToggleRow(tl("Seulement pour cette discussion", "Only for this chat"), app.social.person(peer)?.display, only) { only = it } }
            item { grid(tl("Motifs", "Patterns"), Wallpapers.patterns.map { it.first to it.second() }) }
            item { grid(tl("Dégradés", "Gradients"), Wallpapers.gradients.map { it.id to it.label }) }
            item { grid(tl("Couleurs unies", "Solid colors"), Wallpapers.solids.map { "uni:$it" to "" }) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tl("Ta photo", "Your photo"), style = MaterialTheme.typography.titleMedium, color = p.accent)
                    FilledTonalButton({ pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth()) { Text(tl("Choisir une photo…", "Choose a photo…")) }
                    if (current == "photo") {
                        Slider(s.dim, { walls.setDim(it) }, valueRange = 0f..0.7f)
                        Text(tl("Assombris la photo pour que les messages restent lisibles. Elle reste sur ton téléphone.", "Darken the photo so messages stay readable. It stays on your phone."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                    }
                    if (peer != null && walls.hasOwn(peer)) TextButton({ walls.reset(peer); only = false }) { Text(tl("Reprendre le fond commun", "Use the shared wallpaper")) }
                }
            }
        }
    }
}
