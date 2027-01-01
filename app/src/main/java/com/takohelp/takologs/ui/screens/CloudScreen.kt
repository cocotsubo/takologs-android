package com.takohelp.takologs.ui.screens

import android.content.Intent
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** TakoCloud : une fenêtre de fichiers posée sur un paysage, comme sur iPhone. */
@Composable
fun CloudScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val cloud = app.cloud
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = app.appScope
    val s by cloud.state.collectAsState()
    var grid by rememberSaveable { mutableStateOf(true) }
    var search by rememberSaveable(s.path) { mutableStateOf("") }
    var add by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf<CloudItem?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CloudItem?>(null) }
    LaunchedEffect(Unit) { cloud.refresh() }
    BackHandler(s.path.isNotEmpty()) { scope.launch { cloud.back() } }

    fun import(uris: List<android.net.Uri>, photo: Boolean) {
        scope.launch(Dispatchers.IO) {
            uris.forEachIndexed { i, u ->
                val data = runCatching { ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } }.getOrNull() ?: return@forEachIndexed
                val name = if (photo) "Photo ${ISO.day(System.currentTimeMillis())} ${L10n.time(System.currentTimeMillis()).replace(':', '-')}${if (uris.size > 1) "-${i + 1}" else ""}.jpg" else Images.name(ctx, u)
                cloud.add(data, name)
            }
        }
    }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { import(it, false) }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { import(it, true) }
    fun view(item: CloudItem, share: Boolean) { scope.launch { cloud.export(item)?.let { f -> withContext(Dispatchers.Main) { openFile(ctx, f, item, share) } } } }
    fun activate(item: CloudItem) { if (item.isFolder) scope.launch { cloud.open(item) } else view(item, false) }

    Box(Modifier.fillMaxSize()) {
        // Un thème en matière garde son propre fond, et la fenêtre est taillée dedans.
        val stuff = p.fabric?.texture != null
        if (!stuff) CloudLandscape(Modifier.fillMaxSize())
        val shape = RoundedCornerShape(if (stuff) 24.dp else 16.dp)
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = (LocalBottomBar.current ?: 0.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
                .shadow(24.dp, shape).background(p.panel.copy(alpha = 1f), shape).clip(shape)
                .then(if (stuff) Modifier.fabricGround(p, 24.dp).padding(6.dp) else Modifier.border(0.8.dp, Color.White.copy(alpha = 0.35f), shape)),
        ) {
            CompositionLocalProvider(LocalOnGlass provides true) {
                // Barre de titre : pastilles, navigation, nom du dossier, affichage et ajout.
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                    Row(Modifier.padding(end = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Light(0xFFFF5F57, tl("Fermer", "Close")) { nav.popBackStack() }
                        Light(0xFFFEBC2E, tl("Dossier principal", "Main folder")) { scope.launch { cloud.goTo(emptyList()) } }
                        Light(0xFF28C840, tl("Changer de vue", "Switch view")) { grid = !grid }
                    }
                    IconButton({ scope.launch { cloud.back() } }, Modifier.size(34.dp), enabled = s.path.isNotEmpty()) { Icon(sf("chevron.left"), tl("Dossier précédent", "Previous folder"), Modifier.size(20.dp)) }
                    IconButton({ scope.launch { cloud.forward() } }, Modifier.size(34.dp), enabled = s.forward.isNotEmpty()) { Icon(sf("chevron.right"), tl("Dossier suivant", "Next folder"), Modifier.size(20.dp)) }
                    Text(s.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (s.busy) CircularProgressIndicator(Modifier.size(18.dp), color = p.accent, strokeWidth = 2.dp)
                    IconButton({ grid = !grid }, Modifier.size(40.dp)) { Icon(sf(if (grid) "list.bullet" else "square.grid.2x2"), if (grid) tl("Afficher en liste", "Show as list") else tl("Afficher en icônes", "Show as icons"), Modifier.size(22.dp)) }
                    Box {
                        IconButton({ add = true }, Modifier.size(40.dp)) { Icon(sf("plus.circle.fill"), tl("Ajouter", "Add"), Modifier.size(24.dp), tint = p.accent) }
                        DropdownMenu(add, { add = false }) {
                            @Composable fun entry(icon: String, label: String, f: () -> Unit) = DropdownMenuItem({ Text(label) }, { add = false; f() }, leadingIcon = { Icon(sf(icon), null, Modifier.size(20.dp)) })
                            entry("folder.badge.plus", tl("Nouveau dossier", "New folder")) { newFolder = true }
                            entry("doc.badge.plus", tl("Importer des fichiers", "Import files")) { pickFiles.launch(arrayOf("*/*")) }
                            entry("photo.badge.plus", tl("Importer des photos", "Import photos")) { pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        }
                    }
                }
                HorizontalDivider(color = p.foreground.copy(alpha = 0.12f))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                    TakoChip("TakoCloud", s.place == CloudPlace.CLOUD, icon = sf("icloud.fill")) { scope.launch { cloud.place(CloudPlace.CLOUD) } }
                    TakoChip(tl("Sur ce téléphone", "On this phone"), s.place == CloudPlace.DEVICE, icon = sf("iphone")) { scope.launch { cloud.place(CloudPlace.DEVICE) } }
                    if (s.place == CloudPlace.DEVICE) CloudFiles.FOLDERS.forEach { f -> TakoChip(f, s.path == listOf(f), icon = sf("folder")) { scope.launch { cloud.goTo(listOf(f)) } } }
                }
                GlassField(search, { search = it }, tl("Rechercher", "Search"), Modifier.padding(horizontal = 12.dp), radius = 12.dp, horizontal = 12.dp, vertical = 9.dp)
                if (s.path.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                    @Composable fun crumb(text: String, path: List<String>) = Text(text, Modifier.glassClickable { scope.launch { cloud.goTo(path) } }.padding(vertical = 4.dp), style = MaterialTheme.typography.labelMedium.semi, color = p.accent)
                    crumb(if (s.place == CloudPlace.CLOUD) "TakoCloud" else tl("Téléphone", "Phone"), emptyList())
                    s.path.forEachIndexed { i, seg -> Icon(sf("chevron.right"), null, Modifier.size(13.dp), tint = p.secondary); crumb(seg, s.path.take(i + 1)) }
                }
                s.error?.let { e ->
                    Column(Modifier.padding(12.dp, 8.dp, 12.dp, 0.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.warn.copy(alpha = 0.14f)).padding(12.dp), Arrangement.spacedBy(8.dp)) {
                        Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Icon(sf("exclamationmark.icloud.fill"), null, Modifier.size(20.dp), tint = p.warn)
                            Text(e, style = MaterialTheme.typography.labelLarge, color = p.foreground)
                        }
                        if (s.place == CloudPlace.CLOUD && !app.account.isSignedIn) FilledTonalButton({ nav.navigate("account") }) { Text(tl("Se connecter", "Sign in")) }
                    }
                }
                val items = if (search.isBlank()) s.items else s.items.filter { norm(it.name).contains(norm(search)) }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (items.isEmpty()) { if (s.error == null && !s.busy) Column(Modifier.fillMaxWidth().padding(top = 54.dp, start = 24.dp, end = 24.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                        Icon(sf("folder"), null, Modifier.size(46.dp), tint = if (LocalPalette.current.fabric?.texture != null) LocalPalette.current.accent else Color(0xFF5AA9F8))
                        Text(if (search.isBlank()) tl("Dossier vide", "Empty folder") else tl("Aucun résultat", "No results"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                        if (search.isBlank()) Text(tl("Touche + pour ajouter des fichiers, des photos ou un dossier.", "Tap + to add files, photos or a folder."), style = MaterialTheme.typography.labelMedium, color = p.secondary, textAlign = TextAlign.Center)
                    } } else if (grid) LazyVerticalGrid(GridCells.Adaptive(92.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(items, key = { it.id }) { f -> CloudEntry(f, true, { activate(f) }, { view(f, true) }, { naming = f }, { deleting = f }) }
                    } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp)) {
                        items(items, key = { it.id }) { f -> CloudEntry(f, false, { activate(f) }, { view(f, true) }, { naming = f }, { deleting = f }); HorizontalDivider(color = p.foreground.copy(alpha = 0.08f)) }
                    }
                }
                Row(Modifier.fillMaxWidth().background(p.foreground.copy(alpha = 0.04f)).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.SpaceBetween) {
                    val style = MaterialTheme.typography.labelSmall
                    Text("${s.items.size} " + if (s.items.size > 1) tl("éléments", "items") else tl("élément", "item"), style = style, color = p.secondary)
                    fun size(b: Long) = Formatter.formatShortFileSize(ctx, b)
                    Text(if (s.quota > 0) tl("${size((s.quota - s.used).coerceAtLeast(0))} disponibles sur ${size(s.quota)}", "${size((s.quota - s.used).coerceAtLeast(0))} free of ${size(s.quota)}") else if (s.place == CloudPlace.DEVICE) tl("${size(s.used)} sur ce téléphone · privé", "${size(s.used)} on this phone · private") else "", style = style, color = p.secondary)
                }
            }
        }
    }
    if (newFolder) NameDialog(tl("Nouveau dossier", "New folder"), "", tl("Créer", "Create"), { newFolder = false }) { n -> newFolder = false; scope.launch { cloud.makeFolder(n) } }
    naming?.let { f -> NameDialog(tl("Renommer", "Rename"), f.name, tl("Renommer", "Rename"), { naming = null }) { n -> naming = null; scope.launch { cloud.rename(f, n) } } }
    deleting?.let { f ->
        AlertDialog(
            { deleting = null }, title = { Text(tl("Supprimer « ${f.name} » ?", "Delete “${f.name}”?")) },
            text = { Text(if (f.isFolder) tl("Le dossier et tout son contenu seront supprimés.", "The folder and everything in it will be deleted.") else tl("Cette action est définitive.", "This can’t be undone.")) },
            confirmButton = { TextButton({ deleting = null; scope.launch { cloud.delete(f) } }) { Text(tl("Supprimer", "Delete"), color = p.danger) } },
            dismissButton = { TextButton({ deleting = null }) { Text(tl("Annuler", "Cancel")) } },
        )
    }
}

/** Pastille de fenêtre ; la zone tactile est plus large que le dessin. */
@Composable
private fun Light(color: Long, label: String, onClick: () -> Unit) = Box(Modifier.glassClickable(label = label, onClick = onClick).size(20.dp, 36.dp).semantics { contentDescription = label }, Alignment.Center) {
    Box(Modifier.size(13.dp).background(Color(color), CircleShape).border(0.5.dp, Color.Black.copy(alpha = 0.18f), CircleShape))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CloudEntry(f: CloudItem, grid: Boolean, open: () -> Unit, share: () -> Unit, rename: () -> Unit, delete: () -> Unit) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val tint = Color(0xFF000000 or f.tint.toLong())
    val size = if (f.isFolder) "" else Formatter.formatShortFileSize(ctx, f.size)
    Box {
        val press = Modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(onLongClickLabel = tl("Options", "Options"), onLongClick = { menu = true }, onClickLabel = tl("Ouvrir", "Open"), onClick = open)
        if (grid) Column(press.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
            Icon(sf(f.symbol), null, Modifier.size(if (f.isFolder) 58.dp else 50.dp), tint = tint)
            Text(f.name, style = t.labelMedium.semi, color = p.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            if (size.isNotEmpty()) Text(size, style = t.labelSmall, color = p.secondary)
        } else Row(press.fillMaxWidth().padding(vertical = 9.dp, horizontal = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(sf(f.symbol), null, Modifier.size(30.dp), tint = tint)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(f.name, style = t.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(L10n.shortDate(f.modified) + (if (size.isEmpty()) "" else " · $size"), style = t.labelSmall, color = p.secondary)
            }
            if (f.isFolder) Icon(sf("chevron.right"), null, Modifier.size(16.dp), tint = p.secondary)
        }
        DropdownMenu(menu, { menu = false }) {
            @Composable fun entry(icon: String, label: String, color: Color = p.foreground, act: () -> Unit) = DropdownMenuItem({ Text(label, color = color) }, { menu = false; act() }, leadingIcon = { Icon(sf(icon), null, Modifier.size(20.dp), tint = color) })
            entry("arrow.up.forward.app", tl("Ouvrir", "Open"), act = open)
            if (!f.isFolder) entry("square.and.arrow.up", tl("Partager", "Share"), act = share)
            entry("pencil", tl("Renommer", "Rename"), act = rename)
            entry("trash", tl("Supprimer", "Delete"), p.danger, delete)
        }
    }
}

@Composable
private fun NameDialog(title: String, start: String, ok: String, close: () -> Unit, done: (String) -> Unit) {
    var name by remember { mutableStateOf(start) }
    AlertDialog(
        close, title = { Text(title) }, text = { OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Nom", "Name")) }, singleLine = true) },
        confirmButton = { TextButton({ done(name) }, enabled = name.isNotBlank()) { Text(ok) } }, dismissButton = { TextButton(close) { Text(tl("Annuler", "Cancel")) } },
    )
}

/** Ouvre le fichier dans une app du téléphone, ou la feuille de partage (aussi quand rien ne sait l'ouvrir). */
private fun openFile(ctx: android.content.Context, f: File, item: CloudItem, share: Boolean) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    val send = Intent.createChooser(Intent(Intent.ACTION_SEND).setType(item.mime).putExtra(Intent.EXTRA_STREAM, uri).apply { clipData = android.content.ClipData.newRawUri(item.name, uri) }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, item.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { ctx.startActivity(if (share) send else view) }.onFailure { runCatching { ctx.startActivity(send) } }
}

/** Le pont au coucher du soleil, derrière la fenêtre. */
@Composable
private fun CloudLandscape(modifier: Modifier) = Canvas(modifier) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(0f to Color(0xFF2B3A67), 0.38f to Color(0xFFA45A7A), 0.60f to Color(0xFFF29A5B), 0.68f to Color(0xFFF7C56B), 0.70f to Color(0xFF3B5D7A), 1f to Color(0xFF16283D)))
    val sun = Offset(w * 0.73f, h * 0.56f + w * 0.11f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF2C2), Color(0x00FFB36B)), sun, w * 0.132f), w * 0.11f, sun)
    drawPath(Path().apply {
        moveTo(0f, h * 0.7f); cubicTo(w * 0.1f, h * 0.6f, w * 0.25f, h * 0.62f, w * 0.35f, h * 0.66f); lineTo(w * 0.35f, h * 0.7f); close()
    }, Color(0xD93A2F4A))
    val orange = Color(0xFFC0362C)
    val deck = h * 0.68f; val t1 = w * 0.22f; val t2 = w * 0.78f; val top = h * 0.34f; val u = w / 390f
    for (tx in listOf(t1, t2)) {
        for (dx in listOf(-w * 0.018f, w * 0.018f)) drawRect(orange, Offset(tx + dx - 3 * u, top), Size(6 * u, deck - top + h * 0.04f))
        for (k in 0 until 4) drawRect(orange, Offset(tx - w * 0.022f, top + k * (deck - top) / 4 + 6 * u), Size(w * 0.044f, 4 * u))
    }
    drawPath(Path().apply {
        moveTo(-w * 0.1f, deck - h * 0.08f)
        quadraticTo(t1 * 0.5f, deck - h * 0.02f, t1, top + 4 * u); quadraticTo(w / 2, deck + h * 0.06f, t2, top + 4 * u); quadraticTo((t2 + w) / 2, deck - h * 0.02f, w * 1.1f, deck - h * 0.08f)
    }, orange, style = Stroke(2.5f * u))
    var x = t1 + 8 * u
    while (x < t2 - 4 * u) {
        val k = (x - t1) / (t2 - t1)
        // Même courbe que le câble : Bézier quadratique entre les deux pylônes.
        val y = (1 - k) * (1 - k) * (top + 4 * u) + 2 * k * (1 - k) * (deck + h * 0.06f) + k * k * (top + 4 * u)
        drawLine(orange.copy(alpha = 0.7f), Offset(x, minOf(y, deck)), Offset(x, deck), 0.8f * u)
        x += 9 * u
    }
    drawRect(Color(0xFF8E2A22), Offset(0f, deck), Size(w, 5 * u))
    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), deck, deck + h * 0.08f), Offset(0f, deck + 2 * u), Size(w, h * 0.08f))
}
