package com.takohelp.takologs.ui.screens

import android.net.Uri
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PersonAdd
import com.takohelp.takologs.ui.kit.AlertDialog
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.DropdownMenu
import com.takohelp.takologs.ui.kit.DropdownMenuItem
import com.takohelp.takologs.ui.kit.FilledTonalButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.CurveParams
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.Route
import com.takohelp.takologs.core.SharedDetail
import com.takohelp.takologs.core.curveFor
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.CurveSeries
import com.takohelp.takologs.ui.EmptyState
import com.takohelp.takologs.ui.Legend
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.SessionCurve
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.parseHex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Sessions à plusieurs : liste, page en direct, invitation, partage d'une session du journal.

@Composable
fun SharedHubScreen(nav: NavHostController, code0: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val scope = rememberMainScope()
    val user by app.account.user.collectAsState()
    val sessions by app.shared.sessions.collectAsState()
    var code by rememberSaveable { mutableStateOf(code0 ?: "") }
    var title by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun run(f: suspend () -> Unit) { busy = true; scope.launch { error = attempt(f); busy = false } }
    LaunchedEffect(user?.id) { if (user != null) error = attempt { app.shared.refresh() } }

    TakoScreen(tl("Sessions à plusieurs", "Shared sessions"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize().imePadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(tl("Suivez une session ensemble, en direct. Rien n’est envoyé sans ton accord.", "Follow a session together, live. Nothing is sent without your consent."), color = p.secondary, style = MaterialTheme.typography.bodyMedium) }
            if (user == null) {
                item { TakoCard { Text(tl("Connecte-toi pour partager une session.", "Sign in to share a session."), color = p.foreground); Button({ nav.navigate("account") }) { Text(tl("Se connecter", "Sign in")) } } }
                return@LazyColumn
            }
            item {
                TakoCard {
                    Text(tl("Rejoindre avec un code", "Join with a code"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(code, { code = it }, Modifier.weight(1f), placeholder = { Text("A1B2-C3D4") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false))
                        Button({ run { val c = app.shared.join(code); code = ""; nav.navigate("shared/${Uri.encode(c)}") } }, enabled = code.isNotBlank() && !busy) { Text(tl("Rejoindre", "Join")) }
                    }
                    Text(tl("Les membres verront ton prénom « ${app.socialApi.myName} ». Tes prises ne sont envoyées que si tu le choisis ensuite.", "Members will see your name “${app.socialApi.myName}”. Your doses are only sent if you choose to afterwards."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                }
            }
            item {
                TakoCard {
                    Text(tl("Créer une session vide", "Create an empty session"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(title, { title = it }, Modifier.weight(1f), placeholder = { Text(tl("Nom de la session", "Session name")) }, singleLine = true)
                        Button({ run { val c = app.shared.create(title.trim()); title = ""; nav.navigate("shared/${Uri.encode(c)}") } }, enabled = title.isNotBlank() && !busy) { Text(tl("Créer", "Create")) }
                    }
                    Text(tl("Pour partager une session de ton journal, ouvre-la puis touche le bouton Partager.", "To share a session from your journal, open it and tap the Share button."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                }
            }
            error?.let { item { Text(it, color = p.danger) } }
            item { Text(tl("Mes sessions partagées", "My shared sessions"), style = MaterialTheme.typography.titleMedium, color = p.accent) }
            if (sessions.isEmpty()) item { EmptyState("👥", tl("Aucune session partagée", "No shared session"), tl("Crée-en une, ou rejoins celle d’un proche avec son code.", "Create one, or join a friend’s with their code.")) }
            items(sessions, key = { it.code }) { s ->
                TakoCard(onClick = { nav.navigate("shared/${Uri.encode(s.code)}") }, padding = 14.dp) {
                    Text((if (s.owner) "⭐ " else "👥 ") + s.title.ifEmpty { s.code }, style = MaterialTheme.typography.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.members.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private val hues = listOf("#ff6fb5", "#4fc3f7", "#ffb74d", "#81c784", "#ba9cff", "#ff8a65", "#4dd0e1", "#dce775").map { parseHex(it) }

@Composable
fun SharedSessionScreen(nav: NavHostController, code: String) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val scope = rememberMainScope()
    val watching by app.shared.watching.collectAsState()
    val links by app.shared.links.collectAsState()
    val contacts by app.social.contacts.collectAsState()
    var d by remember { mutableStateOf<SharedDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var leaving by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    suspend fun load() { val e = attempt { d = app.shared.detail(code) }; error = e }
    // Rafraîchi toutes les 10 s, seulement quand la page est affichée.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(code) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { load(); delay(10_000) } } }
    fun color(id: String) = hues[(d?.members?.indexOfFirst { it.id == id }?.takeIf { it >= 0 } ?: 7) % hues.size]
    val watched = code.uppercase() in watching

    TakoScreen(d?.title?.ifEmpty { code } ?: tl("Session partagée", "Shared session"), { nav.popBackStack() }, actions = {
        IconButton({ scope.launch { attempt { app.shared.toggleWatch(code) }?.let { error = it } } }) {
            Icon(if (watched) Icons.Default.Notifications else Icons.Default.NotificationsNone, if (watched) tl("Ne plus être prévenu des prises", "Stop dose alerts") else tl("Me prévenir de chaque prise", "Alert me on each dose"), tint = if (watched) p.accent else p.foreground)
        }
        IconButton({ nav.navigate("invite/${Uri.encode(code)}") }) { Icon(Icons.Default.PersonAdd, tl("Inviter", "Invite"), tint = p.foreground) }
        IconButton({ leaving = true }) { Icon(Icons.AutoMirrored.Filled.Logout, tl("Quitter la session", "Leave session"), tint = p.foreground) }
    }) { m ->
        LazyColumn(m.fillMaxSize().imePadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            error?.let { item { Text(it, color = p.danger) } }
            val x = d ?: return@LazyColumn
            item {
                TakoCard {
                    x.members.forEach { mb ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(color(mb.id)))
                            Text(mb.pseudo + (if (mb.id == x.owner) " ⭐" else "") + if (mb.id == app.socialApi.myId) tl(" (toi)", " (you)") else "", Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                            contacts.let {
                                if (mb.id != app.socialApi.myId) when (app.social.relation(mb.id)) {
                                    "friend" -> Text("✓", color = p.accent)
                                    "pending" -> Text("⏳")
                                    else -> TextButton({ scope.launch { attempt { app.social.request(userId = mb.id) }?.let { error = it } } }) { Text(tl("Ajouter", "Add")) }
                                }
                            }
                        }
                    }
                }
            }
            memberCurves(x, ::color)?.let { (series, from, to) ->
                item {
                    TakoCard {
                        val now = System.currentTimeMillis()
                        SessionCurve(series, from, to, if (now in from..to) now else null, height = 150.dp)
                        Legend(series)
                        Text(tl("Estimation générale : elle ne dit pas comment va la personne. En cas de malaise, appelle le 15 ou le 112.", "General estimate: it doesn’t tell how the person is doing. In an emergency, call your local number (112 in Europe)."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                    }
                }
            }
            item {
                TakoCard {
                    val l = links.firstOrNull { it.code == code }
                    val e = l?.let { app.journal.experience(it.experienceId) }
                    if (e != null) {
                        Text(tl("✓ Tu partages « ${e.title.ifBlank { "Session" }} »", "✓ You share “${e.title.ifBlank { "Session" }}”"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                        Text((if (l.auto) tl("Mise à jour automatique", "Automatic updates") else tl("Mise à jour manuelle", "Manual updates")) + " · " + if (l.includeDoses) tl("doses visibles", "doses visible") else tl("doses masquées", "doses hidden"), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                        FilledTonalButton({ nav.navigate("sharelive/${e.id}?code=$code") }, Modifier.fillMaxWidth()) { Text(tl("Modifier le partage", "Change sharing")) }
                    } else {
                        val recent = app.journal.experiences.filter { it.ingestions.isNotEmpty() }.take(5)
                        Text(tl("Tu ne partages rien ici", "You share nothing here"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                        if (recent.isEmpty()) Text(tl("Ajoute une prise à ton journal pour pouvoir la partager.", "Add a dose to your journal to share it."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                        else Box {
                            Button({ choosing = true }, Modifier.fillMaxWidth()) { Text(tl("Partager une session de mon journal", "Share a session from my journal")) }
                            DropdownMenu(choosing, { choosing = false }) { recent.forEach { r -> DropdownMenuItem({ Text(r.title.ifBlank { L10n.longDate(r.experienceDate) }) }, { choosing = false; nav.navigate("sharelive/${r.id}?code=$code") }) } }
                        }
                    }
                }
            }
            item { Text(tl("Prises partagées", "Shared doses"), style = MaterialTheme.typography.titleMedium, color = p.accent) }
            if (x.doses.isEmpty()) item { Text(tl("Personne n’a encore partagé de prise.", "Nobody has shared a dose yet."), color = p.secondary) }
            items(x.doses.asReversed()) { o ->
                TakoCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(5.dp).height(34.dp).clip(RoundedCornerShape(3.dp)).background(color(o.userId)))
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(o.name, style = MaterialTheme.typography.titleSmall, color = p.foreground)
                            Text(listOfNotNull(x.pseudo(o.userId) ?: tl("Ancien membre", "Former member"), o.dose?.let { "${fmtNumber(it)} ${o.unit}" }, o.route.ifEmpty { null }?.let { Route.label(Route.normalize(it)) }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                        }
                        Text(L10n.dateTime(o.time), style = MaterialTheme.typography.labelSmall, color = p.secondary)
                    }
                }
            }
            item {
                Text(tl("Messages", "Messages"), style = MaterialTheme.typography.titleMedium, color = p.accent)
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(note, { note = it }, Modifier.weight(1f), placeholder = { Text(tl("Comment ça va ? De l’eau, une pause…", "How are you? Water, a break…")) }, maxLines = 4)
                    IconButton({ val t = note.trim(); note = ""; scope.launch { val e = attempt { app.shared.sendNote(code, t) }; if (e != null) { if (note.isEmpty()) note = t; error = e } else load() } }, enabled = note.isNotBlank()) { Icon(Icons.AutoMirrored.Filled.Send, tl("Envoyer", "Send"), tint = p.accent) }
                }
            }
            items(x.notes) { n ->
                TakoCard(padding = 12.dp) {
                    Row { Text(n.pseudo, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = p.accent); Text(L10n.dateTime(n.time), style = MaterialTheme.typography.labelSmall, color = p.secondary) }
                    Text(n.text, color = p.foreground)
                }
            }
        }
    }
    if (leaving) AlertDialog(
        { leaving = false }, title = { Text(tl("Quitter cette session ?", "Leave this session?")) },
        text = { Text(tl("Tes prises seront retirées du serveur. Les messages déjà envoyés restent visibles pour les autres.", "Your doses will be removed from the server. Messages you already sent stay visible to others.")) },
        confirmButton = { TextButton({ leaving = false; scope.launch { val e = attempt { app.shared.leave(code) }; if (e == null) nav.popBackStack() else error = e } }) { Text(tl("Quitter", "Leave"), color = p.danger) } },
        dismissButton = { TextButton({ leaving = false }) { Text(tl("Annuler", "Cancel")) } },
    )
}

/** Une courbe par membre, sur le même axe. Seules les prises des 48 h avant la plus récente comptent. */
private fun memberCurves(d: SharedDetail, color: (String) -> Color): Triple<List<CurveSeries>, Long, Long>? {
    val app = TakoApp.instance
    val last = d.doses.lastOrNull()?.time ?: return null
    val doses = d.doses.filter { last - it.time < 48 * 3_600_000L }
    val subs = doses.map { app.catalog.find(it.name) }
    val amps = CurveMath.normalize(doses.mapIndexed { i, x -> app.catalog.amplitude(subs[i], x.dose, x.unit, Route.normalize(x.route)) })
    val items = doses.mapIndexed { i, x -> CurveMath.Item(x.time, subs[i]?.curveFor(Route.normalize(x.route)) ?: CurveParams.fallback, amps[i]) }
    val from = doses.first().time - 10 * 60_000; val to = maxOf(items.maxOf { it.end }, from + 60 * 60_000)
    val series = doses.indices.groupBy { doses[it].userId }.map { (id, l) -> CurveSeries(d.pseudo(id) ?: tl("Ancien membre", "Former member"), color(id), l.map { items[it] }) }
    return Triple(series, from, to)
}

@Composable
fun InviteScreen(nav: NavHostController, code: String) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val link = "takologs://join?code=$code"
    val qr = remember(code) {
        val m = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
        Bitmap.createBitmap(m.width, m.height, Bitmap.Config.ARGB_8888).also { b -> for (y in 0 until m.height) for (x in 0 until m.width) b.setPixel(x, y, if (m[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()) }.asImageBitmap()
    }
    TakoScreen(tl("Inviter", "Invite"), { nav.popBackStack() }) { m ->
        Column(m.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White).padding(18.dp)) { Image(qr, tl("QR code d’invitation", "Invitation QR code"), Modifier.size(210.dp), filterQuality = FilterQuality.None) }
            SelectionContainer { Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = p.foreground) }
            Button({
                val text = tl("Rejoins ma session sur TakoLogs : Plus › Sessions à plusieurs, code $code\n$link", "Join my session on TakoLogs: More › Shared sessions, code $code\n$link")
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
            }, Modifier.fillMaxWidth()) { Text(tl("Envoyer l’invitation", "Send the invitation")) }
            Text(tl("À scanner avec l’appareil photo. Toute personne qui a ce code peut voir la session : ne le donne qu’à des proches.", "Scan it with the camera. Anyone with this code can see the session: only give it to people you trust."), style = MaterialTheme.typography.bodySmall, color = p.secondary, textAlign = TextAlign.Center)
        }
    }
}

/** Partager une session du journal en direct, à plusieurs. */
@Composable
fun ShareLiveScreen(nav: NavHostController, expId: String, code0: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val scope = rememberMainScope()
    val user by app.account.user.collectAsState()
    val links by app.shared.links.collectAsState()
    val e = app.journal.experience(expId)
    val link = links.firstOrNull { if (code0 != null) it.code == code0 else it.experienceId == expId }
    var doses by rememberSaveable { mutableStateOf(link?.includeDoses ?: false) }
    var auto by rememberSaveable { mutableStateOf(link?.auto ?: false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun run(f: suspend () -> Unit) { busy = true; scope.launch { error = attempt(f); busy = false } }
    TakoScreen(tl("Partager à plusieurs", "Share together"), { nav.popBackStack() }) { m ->
        if (e == null) return@TakoScreen
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (user == null) { item { TakoCard { Text(tl("Connecte-toi pour partager une session.", "Sign in to share a session."), color = p.foreground); Button({ nav.navigate("account") }) { Text(tl("Se connecter", "Sign in")) } } }; return@LazyColumn }
            val title = e.title.ifBlank { L10n.longDate(e.experienceDate) }
            item {
                TakoCard {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = p.foreground)
                    Text(tl("Sera envoyé : le titre de la session, ton prénom, le nom des substances, la voie et l’heure. Tes notes, photos, humeur et lieu restent sur ton téléphone.", "Will be sent: the session title, your name, substance names, route and time. Your notes, photos, mood and place stay on your phone."), style = MaterialTheme.typography.bodyMedium, color = p.secondary)
                    ToggleRow(tl("Montrer aussi les doses", "Also show doses"), null, doses) { doses = it }
                    ToggleRow(tl("Mettre à jour automatiquement", "Update automatically"), tl("Chaque prise ajoutée, modifiée ou supprimée dans cette session est envoyée aux membres.", "Every dose added, changed or deleted in this session is sent to members."), auto) { auto = it }
                }
            }
            error?.let { item { Text(it, color = p.danger) } }
            item {
                Button({
                    run {
                        val known = link?.code ?: code0
                        val c = known ?: app.shared.create(title)
                        app.shared.share(e, c, doses, auto)
                        if (known != null) nav.popBackStack() else nav.navigate("invite/${Uri.encode(c)}") { popUpTo("sharelive/{exp}?code={code}") { inclusive = true } }
                    }
                }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (link != null) tl("Mettre à jour le partage", "Update sharing") else if (code0 != null) tl("Partager dans cette session", "Share in this session") else tl("Créer la session partagée", "Create the shared session")) }
            }
            if (link != null) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ nav.navigate("shared/${Uri.encode(link.code)}") }, Modifier.fillMaxWidth()) { Text(tl("Voir la session partagée", "See the shared session")) }
                    FilledTonalButton({ nav.navigate("invite/${Uri.encode(link.code)}") }, Modifier.fillMaxWidth()) { Text(tl("Inviter (code ${link.code})", "Invite (code ${link.code})")) }
                    TextButton({ run { app.shared.unshare(link.code); nav.popBackStack() } }, enabled = !busy) { Text(tl("Arrêter de partager mes prises", "Stop sharing my doses"), color = p.danger) }
                }
            }
            item { Text(tl("La session partagée se retrouve dans Plus › Sessions à plusieurs.", "Find the shared session in More › Shared sessions."), style = MaterialTheme.typography.bodySmall, color = p.secondary) }
        }
    }
}
