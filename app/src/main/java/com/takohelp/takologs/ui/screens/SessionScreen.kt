package com.takohelp.takologs.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import kotlin.math.max
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun SessionScreen(nav: NavHostController, id: String) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    val db by app.journal.db.collectAsState()
    val exp = remember(db, id) { app.journal.experience(id) }
    val now by rememberNow(30_000)
    val back: () -> Unit = { nav.popBackStack() }
    if (exp == null) { TakoPage(back) { item { EmptyState(sf("questionmark.circle"), tk("logs.empty")) } }; return }
    // Toujours relire la session : un champ modifié ne doit pas effacer ce qu'un autre vient d'enregistrer.
    fun save(f: (Experience) -> Experience) { app.journal.experience(id)?.let { app.journal.upsert(f(it)) } }

    var remove by remember { mutableStateOf<Ingestion?>(null) }
    var removeAll by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Ingestion?>(null) }

    TakoPage(back, actions = {
        IconButton({ save { it.copy(favorite = !it.favorite) } }) {
            Icon(sf(if (exp.favorite) "star.fill" else "star"), if (exp.favorite) tl("Retirer des favoris", "Remove from favorites") else tl("Ajouter aux favoris", "Add to favorites"))
        }
        IconButton({ nav.navigate("sharelive/$id?code=") }) { Icon(sf("person.2.fill"), tl("Partager à plusieurs", "Share together")) }
        IconButton({ nav.navigate("sendsession/$id") }) { Icon(sf("paperplane"), tl("Envoyer sur TakoApp", "Send on TakoApp")) }
        IconButton({ nav.navigate("share/session/$id") }) { Icon(sf("square.and.arrow.up"), tl("Partager", "Share")) }
    }) {
        item { TitleField(exp.title) { v -> save { it.copy(title = v) } } }
        curveRange(exp)?.let { (a, b) -> item { CurveCard(exp, a, b, now) } }
        item { InteractionsCard(exp, now) }
        exp.ingestions.firstOrNull { app.catalog.isUltraPotent(it.substanceName) }?.let {
            item {
                RiskBanner(RiskKind.DANGER, tl("Produit à très haut risque", "Very high-risk product"),
                    tl("Les opioïdes de synthèse (fentanyl, nitazènes) peuvent être mortels à des doses invisibles. Ne consomme pas seul·e, garde de la naloxone à portée. Urgence : 15 / 112.",
                        "Synthetic opioids (fentanyl, nitazenes) can kill at invisible doses. Don’t use alone, keep naloxone at hand. Emergency: 112."))
            }
        }
        item {
            TakoCard(padding = 14.dp, spacing = 10.dp) {
                CardTitle(tk("logs.entries")) { SmallButton(tk("common.add"), "plus") { nav.navigate("add?exp=$id&slug=") } }
                val list = exp.sortedIngestions
                list.forEachIndexed { i, ing ->
                    if (i > 0) (ing.ingestionTime - list[i - 1].ingestionTime).takeIf { it >= 60_000 }?.let { gap ->
                        Row(Modifier.padding(start = 12.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                            Icon(sf("arrow.down"), null, Modifier.size(12.dp), tint = p.secondary)
                            Text(tl("${durationText(gap)} plus tard", "${durationText(gap)} later"), style = t.labelSmall.semi, color = p.secondary)
                        }
                    }
                    DoseRow(ing, { nav.navigate(AddRequest(id, edit = ing.id).path) }, { remove = ing }, { preview = ing }) {
                        when (it) {
                            "copy" -> (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("TakoLogs", "${ing.substanceName} · ${doseText(ing)} · ${Route.label(Route.normalize(ing.route))} · ${L10n.dateTime(ing.ingestionTime)}"))
                            "again" -> app.journal.add(ing.copy(id = newId(), ingestionTime = System.currentTimeMillis(), endTime = null), id)
                            "redose" -> nav.navigate(AddRequest(id, substanceOf(ing)?.slug, ing.substanceName, ing.route, ing.doseUnit, ing.dose).path)
                            "card" -> substanceOf(ing)?.let { s -> nav.navigate("substance/${s.slug}") }
                        }
                    }
                }
                if (list.isEmpty()) Text(tl("Aucune prise notée", "No dose logged"), style = t.bodySmall, color = p.secondary)
                if (list.size > 1) {
                    Line()
                    Text(tl("Cumul enregistré", "Recorded total"), style = t.labelLarge.bold, color = p.secondary)
                    totalsOf(exp).forEach { s ->
                        Row {
                            Text("${emojiOf(s.first)} ${nameOf(s.first)}", Modifier.weight(1f), style = t.labelLarge, color = p.foreground)
                            Text(s.text, style = t.bodySmall, color = p.foreground)
                        }
                    }
                    Text(tl("Somme des doses saisies, pas une quantité présente dans le corps.", "Sum of the doses you entered, not an amount present in your body."), style = t.labelSmall, color = p.secondary)
                }
            }
        }
        item {
            TakoCard(padding = 14.dp, spacing = 10.dp) {
                DateTimeRow("Date", exp.experienceDate, "calendar") { v -> save { it.copy(experienceDate = v) } }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(sf("mappin.and.ellipse"), null, Modifier.size(20.dp), tint = p.accent)
                    LiveField(exp.location, tl("Lieu (facultatif)", "Place (optional)"), Modifier.weight(1f)) { v -> save { it.copy(location = v) } }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(sf("fork.knife"), null, Modifier.size(20.dp), tint = p.accent)
                    val codes = listOf(null, "empty", "full")
                    Segmented(listOf(tl("Non précisé", "Not set"), tl("Ventre vide", "Empty"), tl("Ventre plein", "Full")), codes.indexOf(exp.stomach).coerceAtLeast(0), Modifier.weight(1f)) { i -> save { it.copy(stomach = codes[i]) } }
                }
                Text(tl("Le ventre plein peut retarder et étaler la montée des prises orales. Les courbes de TakoLogs n’en tiennent pas compte : ce sont des estimations générales, pas une mesure de ce qui se passe dans ton corps.",
                    "A full stomach can delay and spread out the onset of oral doses. TakoLogs curves don’t account for it: they are general estimates, not a measure of what happens in your body."), style = t.labelSmall, color = p.secondary)
            }
        }
        item {
            TakoCard(padding = 14.dp, spacing = 10.dp) {
                CardTitle(tk("logs.feeling"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..5).forEach { i ->
                        Icon(sf(if ((exp.feeling ?: 0) >= i) "star.fill" else "star"), "$i/5", Modifier.glassClickable(scale = 1.15f) { save { it.copy(feeling = if (it.feeling == i) null else i) } }.size(30.dp), tint = p.warn)
                    }
                }
                Line()
                CardTitle(tk("shulgin.label"))
                Text(tk("shulgin.hint"), style = t.labelMedium, color = p.secondary)
                EdgeRow(14.dp, 8.dp) {
                    Shulgin.levels.forEach { (code, symbol) -> TakoChip(symbol, exp.shulgin == code) { save { it.copy(shulgin = code, shulginLog = it.shulginLog + ShulginPoint(System.currentTimeMillis(), code)) } } }
                }
                if (exp.shulginLog.size > 1) ShulginChart(exp.shulginLog)
            }
        }
        item { MusicCard(exp) { list -> save { it.copy(tracks = list) }; } }
        item { HeartCard(exp) { bpm -> save { it.copy(heartRate = JSONArray(it.heartRate.toString()).put(JSONObject().put("time", ISO.string(System.currentTimeMillis())).put("bpm", bpm))) } } }
        item { NotesCard(nav, exp) { f -> save(f) } }
        item {
            FilledTonalButton({ nav.navigate("sessionreport/$id") }, Modifier.fillMaxWidth()) {
                Icon(sf("doc.text"), null, Modifier.size(19.dp))
                Text("  " + if (exp.report.isEmpty()) tl("Écrire un compte rendu", "Write a report") else tl("Compte rendu (${exp.report.size} sections)", "Report (${exp.report.size} sections)"))
            }
        }
        item {
            FilledTonalButton({ removeAll = true }, Modifier.fillMaxWidth()) { Icon(sf("trash"), null, Modifier.size(19.dp), tint = p.danger); Text("  " + tk("common.delete"), color = p.danger) }
        }
    }

    preview?.let { DosePreview(it, now) { preview = null } }
    remove?.let { ing ->
        AlertDialog(
            { remove = null }, title = { Text(tl("Supprimer cette prise ?", "Delete this dose?")) }, text = { Text("${ing.substanceName} · ${L10n.dateTime(ing.ingestionTime)}") },
            confirmButton = { TextButton({ remove = null; app.journal.deleteIngestion(ing.id) }) { Text(tk("common.delete"), color = p.danger) } },
            dismissButton = { TextButton({ remove = null }) { Text(tk("common.cancel")) } },
        )
    }
    if (removeAll) AlertDialog(
        { removeAll = false }, title = { Text(tk("logs.deleteConfirm")) },
        text = { Text(tl("Les prises et notes de la session seront effacées (y compris après synchronisation).", "The session’s doses and notes will be erased (including after sync).")) },
        confirmButton = { TextButton({ removeAll = false; back(); app.journal.deleteExperience(id) }) { Text(tk("common.delete"), color = p.danger) } },
        dismissButton = { TextButton({ removeAll = false }) { Text(tk("common.cancel")) } },
    )
}

@Composable
internal fun Line() = Box(Modifier.fillMaxWidth().height(0.6.dp).background(LocalPalette.current.foreground.copy(alpha = 0.14f)))

/** Bouton de verre compact, à droite d'un titre de carte. */
@Composable
internal fun SmallButton(text: String, icon: String? = null, onClick: () -> Unit) = FilledTonalButton(onClick, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
    if (icon != null) { Icon(sf(icon), null, Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)) }
    Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false)
}

/** Texte modifiable sur place ; enregistré peu après la dernière frappe, et toujours en quittant la page. */
@Composable
private fun LiveField(value: String, placeholder: String, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge, lines: IntRange = 1..1, onSave: (String) -> Unit) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf(value) }
    var saved by remember { mutableStateOf(value) }
    val store by rememberUpdatedState(onSave)
    fun flush() { if (text != saved) { saved = text; store(text.trim()) } }
    LaunchedEffect(text) { if (text != saved) { delay(600); flush() } }
    LaunchedEffect(value) { if (value != saved.trim() && text == saved) { text = value; saved = value } }
    DisposableEffect(Unit) { onDispose { flush() } }
    val st = style.copy(color = p.foreground)
    BasicTextField(
        text, { text = it }, modifier.semantics { contentDescription = placeholder }, textStyle = st, singleLine = lines.last == 1, minLines = lines.first, maxLines = lines.last, cursorBrush = SolidColor(p.accent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), decorationBox = { f -> Box { if (text.isEmpty()) Text(placeholder, style = st, color = p.foreground.copy(alpha = 0.34f)); f() } },
    )
}

@Composable
private fun TitleField(value: String, onSave: (String) -> Unit) = LiveField(value, tk("logs.title"), Modifier.fillMaxWidth(), MaterialTheme.typography.headlineMedium.bold, 1..3, onSave)

/** Carte de la courbe : une par substance, repères, lecture au doigt, légende. */
@Composable
private fun CurveCard(exp: Experience, from: Long, to: Long, now: Long) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val settings by app.prefs.settings.collectAsState()
    val music by Music.state.collectAsState()
    val series = remember(exp, p) { seriesFor(exp, p) }
    val items = remember(exp) { app.journal.ingestionItems(exp) }
    val points = remember(items, from, to) { CurveMath.samples(items, from, to, 96) }
    val entries = remember(items, p) { exp.sortedIngestions.zip(items).map { (i, c) -> CurveEntry(nameOf(i), colorOf(i, p), c) } }
    val live = now.takeIf { it in from..to }
    TakoCard(padding = 14.dp, spacing = 8.dp) {
        CurveInsight(points, from, to, entries, exp.heartPoints, Modifier.fillMaxWidth().height(settings.more.curveHeight.dp)) {
            if (music.playing && music.experienceId == exp.id) DancingCurve(points, music.levels, series.singleOrNull()?.color ?: p.accent) else MiniCurve(series, from, to, live, Modifier.fillMaxSize(), samples = 96)
        }
        Text(tl("Reste appuyé sur la courbe pour lire l’heure, l’intensité, le stade de chaque substance et tes BPM.", "Press and hold the curve to read the time, intensity, each substance’s stage and your BPM."), style = t.labelSmall, color = p.secondary)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { listOf(from, to).forEach { Text(L10n.dateTime(it), style = t.labelSmall, color = p.secondary) } }
        if (series.size > 1) ChipFlow(6.dp) {
            series.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(8.dp).background(s.color, CircleShape)); Text(s.label.substringAfter(' '), style = t.labelSmall.semi, color = p.foreground)
                }
            }
        }
        Text(tl("Estimation théorique à partir des durées moyennes des fiches et des doses notées. Ce n’est pas une mesure de ce qui se passe dans ton corps : poids, tolérance, estomac, interactions et produit réel changent tout.",
            "Theoretical estimate from the cards’ average durations and the doses you logged. It is not a measure of what happens in your body: weight, tolerance, stomach, interactions and the actual product change everything."), style = t.labelSmall, color = p.secondary)
    }
}

/** La courbe danse sur la musique de la session. */
@Composable
private fun DancingCurve(points: List<Double>, levels: List<Float>, color: androidx.compose.ui.graphics.Color) {
    val clock = rememberClock(true)
    Canvas(Modifier.fillMaxSize()) {
        val w = (size.width - 3.dp.toPx() * (levels.size - 1)) / levels.size
        levels.forEachIndexed { i, l -> val h = max(2.dp.toPx(), 60.dp.toPx() * l); drawRoundRect(color.copy(alpha = 0.16f), Offset(i * (w + 3.dp.toPx()), size.height - h), Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 2)) }
        val wave = DoubleArray(points.size) { i ->
            val f = i.toFloat() / (points.size - 1); val l = levels[(f * (levels.size - 1)).toInt()]
            (points[i] + 0.42 * l * 0.22 * sin(f * 26 + clock.value * 5) * (0.35 + points[i])).coerceIn(0.0, 1.0)
        }
        drawPath(curvePath(wave, true), Brush.verticalGradient(listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0.04f))))
        drawPath(curvePath(wave, false), color, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Mélanges de la session : ce qui se chevauche, et ce qui est actif maintenant. */
@Composable
private fun InteractionsCard(exp: Experience, now: Long) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val list = remember(exp) { app.catalog.interactions(exp.ingestions.map { it.substanceName }).sortedBy { if (it.level == Catalog.Level.DANGEROUS) 0 else 1 } }
    if (list.isEmpty()) return
    val items = remember(exp) { exp.sortedIngestions.zip(app.journal.ingestionItems(exp)) }
    fun of(n: String) = items.filter { it.first.substanceName == n || nameOf(it.first) == n }.map { it.second }
    val orange = p.warn
    TakoCard(padding = 14.dp, spacing = 10.dp) {
        val danger = list.any { it.level == Catalog.Level.DANGEROUS }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            val c = if (danger) p.danger else orange
            Icon(sf("exclamationmark.triangle.fill"), null, Modifier.size(20.dp), tint = c)
            Text(tl("Interactions dans cette session", "Interactions in this session"), style = t.titleMedium, color = c)
        }
        list.forEach { x ->
            val bad = x.level == Catalog.Level.DANGEROUS
            val c = if (bad) p.danger else orange
            val a = of(x.a); val b = of(x.b)
            val live = a.any { now in it.start until it.end } && b.any { now in it.start until it.end }
            val overlap = a.any { i -> b.any { j -> i.start < j.end && j.start < i.end } }
            Column(Modifier.fillMaxWidth().background(c.copy(alpha = if (live) 0.16f else 0.08f), RoundedCornerShape(14.dp)).padding(10.dp), Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${x.a} + ${x.b}", Modifier.weight(1f), style = t.titleSmall, color = p.foreground)
                    Text(if (bad) tl("Dangereux", "Dangerous") else tl("Prudence", "Caution"), Modifier.background(c.copy(alpha = 0.22f), CircleShape).padding(horizontal = 8.dp, vertical = 3.dp), style = t.labelSmall.bold, color = p.foreground)
                }
                if (live) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(sf("dot.radiowaves.left.and.right"), null, Modifier.size(15.dp), tint = p.danger)
                    Text(tl("En cours : les deux sont actifs maintenant", "Ongoing: both are active right now"), style = t.labelMedium.bold, color = p.danger)
                } else if (overlap) Text(tl("Les effets se sont chevauchés pendant la session.", "Their effects overlapped during the session."), style = t.labelMedium.semi, color = p.secondary)
                if (x.note.isNotBlank()) Text(x.note, style = t.labelMedium, color = p.secondary)
            }
        }
        Text(tl("Source : fiches TakoLogs. Information indicative, jamais une garantie.", "Source: TakoLogs cards. Indicative only, never a guarantee."), style = t.labelSmall, color = p.secondary)
    }
}

/** Une prise : toucher pour modifier, appui long pour voir sa courbe, menu « … ». */
@Composable
private fun DoseRow(ing: Ingestion, onEdit: () -> Unit, onDelete: () -> Unit, onPreview: () -> Unit, action: (String) -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val settings by app.prefs.settings.collectAsState()
    val s = substanceOf(ing)
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.glassClickable(label = tk("common.edit"), scale = 1.01f, onLongClick = onPreview, onClick = onEdit).fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        SubstanceBadge(emojiOf(ing), colorOf(ing, p), 38.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text((if (ing.vapeTag != null) "💨 Vape · " else "") + nameOf(ing), style = t.titleSmall, color = p.foreground)
            Text("${if (settings.more.discreetDoses) "•••" else ing.dose?.let { doseText(ing) } ?: "–"} · ${Route.label(Route.normalize(ing.route))} · ${timeText(ing)}", style = t.labelMedium, color = p.secondary)
            if (ing.notes.isNotBlank()) Text(ing.notes, style = t.labelMedium, color = p.secondary)
            if (s != null && s.onsetMin.isNotEmpty() && s.totalMin.isNotEmpty()) {
                val c = ing.curveParams(s)
                fun at(m: Double) = L10n.time(ing.ingestionTime + (m * 60_000).toLong())
                Text(tl("Estimation (fiche) : montée vers ${at(c.onset)}, pic ${at(c.peakStart)}–${at(c.peakEnd)}, fin vers ${at(c.total)}", "Estimate (card): onset around ${at(c.onset)}, peak ${at(c.peakStart)}–${at(c.peakEnd)}, ends around ${at(c.total)}"), style = t.labelSmall, color = p.secondary)
            }
        }
        app.catalog.doseLevel(s, ing.dose, ing.doseUnit, ing.route)?.let { Text(it.text, style = t.labelSmall.bold, color = it.tint) }
        Box {
            Icon(sf("ellipsis.circle.fill"), tl("Actions", "Actions"), Modifier.glassClickable { menu = true }.size(36.dp).padding(6.dp), tint = p.secondary)
            DropdownMenu(menu, { menu = false }) {
                @Composable fun entry(text: String, icon: String, danger: Boolean = false, f: () -> Unit) =
                    DropdownMenuItem({ Text(text, color = if (danger) p.danger else p.foreground) }, { menu = false; f() }, leadingIcon = { Icon(sf(icon), null, Modifier.size(20.dp), tint = if (danger) p.danger else p.foreground) })
                if (s != null) entry(tl("Voir la fiche", "View card"), "doc.text.magnifyingglass") { action("card") }
                entry(tl("Voir la courbe", "View curve"), "waveform.path.ecg", f = onPreview)
                entry(tl("Dupliquer maintenant", "Duplicate now"), "plus.square.on.square") { action("again") }
                entry(tl("Redoser…", "Redose…"), "arrow.clockwise") { action("redose") }
                entry(tk("common.edit"), "pencil", f = onEdit)
                entry(tl("Copier", "Copy"), "doc.on.doc") { action("copy") }
                entry(tk("common.delete"), "trash", true, onDelete)
            }
        }
    }
}

/** Courbe d'une seule prise, avec son stade et ses heures clés. */
@Composable
private fun DosePreview(ing: Ingestion, now: Long, onDismiss: () -> Unit) = Sheet(onDismiss) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val s = substanceOf(ing)
    val c = ing.curveParams(s)
    val color = colorOf(ing, p)
    val m = (now - ing.ingestionTime) / 60_000.0
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(emojiOf(ing), fontSize = 30.sp)
        Column(Modifier.weight(1f)) {
            Text(nameOf(ing), style = t.titleMedium, color = p.foreground)
            Text("${doseText(ing)} · ${Route.label(Route.normalize(ing.route))} · ${L10n.time(ing.ingestionTime)}", style = t.labelMedium, color = p.secondary)
        }
        Text(CurveMath.phaseLabel(CurveMath.phase(c, m)), Modifier.background(color.copy(alpha = 0.2f), CircleShape).padding(horizontal = 8.dp, vertical = 4.dp), style = t.labelMedium.bold, color = p.foreground)
    }
    val item = remember(ing) { CurveMath.Item(ing.ingestionTime, c, 1.0) }
    MiniCurve(listOf(CurveSeries(nameOf(ing), color, listOf(item))), item.start, item.end, now.takeIf { it in item.start..item.end }, Modifier.fillMaxWidth().height(120.dp), 3.dp, 80)
    Row {
        listOf(tl("Montée", "Onset") to c.onset, tl("Pic", "Peak") to c.peakStart, tl("Descente", "Come-down") to c.peakEnd, tl("Fin", "End") to c.total).forEach { (l, at) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(l, style = t.labelSmall, color = p.secondary); Text(L10n.time(ing.ingestionTime + (at * 60_000).toLong()), style = t.labelMedium.bold, color = p.foreground)
            }
        }
    }
}

/** Ressenti noté au fil de la session : une marche par niveau. */
@Composable
private fun ShulginChart(log: List<ShulginPoint>) {
    val p = LocalPalette.current
    val l = log.sortedBy { it.time }
    val spoken = tl("Ressenti au fil du temps : ", "Rating over time: ") + l.joinToString { "${L10n.time(it.time)} ${it.symbol}" }
    Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
        Canvas(Modifier.fillMaxWidth().height(80.dp)) {
            val a = l.first().time; val span = (l.last().time - a).coerceAtLeast(1)
            fun at(x: ShulginPoint) = Offset(5.dp.toPx() + (size.width - 10.dp.toPx()) * (x.time - a) / span, size.height - 6.dp.toPx() - (size.height - 12.dp.toPx()) * Shulgin.levels.indexOfFirst { it.first == x.level }.coerceAtLeast(0) / 5f)
            val path = Path()
            l.forEachIndexed { i, x -> val o = at(x); if (i == 0) path.moveTo(o.x, o.y) else { path.lineTo(o.x, at(l[i - 1]).y); path.lineTo(o.x, o.y) } }
            drawPath(path, p.accent, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
            l.forEach { drawCircle(p.accent, 4.dp.toPx(), at(it)) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { listOf(l.first(), l.last()).forEach { Text(L10n.time(it.time), style = MaterialTheme.typography.labelSmall, color = p.secondary) } }
    }
}

/** « ♥ BPM » : points saisis ou importés, et ajout d'une mesure. */
@Composable
private fun HeartCard(exp: Experience, onAdd: (Int) -> Unit) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var text by remember { mutableStateOf("") }
    val pts = remember(exp.heartRate) { exp.heartPoints }
    TakoCard(padding = 14.dp, spacing = 10.dp) {
        CardTitle("♥ BPM")
        if (pts.isEmpty()) Text(tk("home.liveBpmNone"), style = t.labelMedium, color = p.secondary)
        else {
            val lo = pts.minOf { it.bpm }; val hi = pts.maxOf { it.bpm }
            Row {
                Canvas(Modifier.weight(1f).height(100.dp).semantics { contentDescription = tl("Pouls : de $lo à $hi battements par minute", "Heart rate: $lo to $hi beats per minute") }) {
                    val a = pts.first().time; val span = (pts.last().time - a).coerceAtLeast(1)
                    fun at(h: HeartPoint) = Offset(4.dp.toPx() + (size.width - 8.dp.toPx()) * (if (pts.size == 1) 0.5f else (h.time - a).toFloat() / span), 6.dp.toPx() + (size.height - 12.dp.toPx()) * (hi - h.bpm) / (hi - lo).coerceAtLeast(1))
                    (0..2).forEach { i -> val y = 6.dp.toPx() + (size.height - 12.dp.toPx()) * i / 2; drawLine(p.foreground.copy(alpha = 0.1f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx()) }
                    val path = Path(); pts.forEachIndexed { i, h -> val o = at(h); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
                    drawPath(path, p.danger, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    if (pts.size < 25) pts.forEach { drawCircle(p.danger, 3.dp.toPx(), at(it)) }
                }
                Column(Modifier.height(100.dp).padding(start = 6.dp), Arrangement.SpaceBetween) { listOf(hi, lo).distinct().forEach { Text("$it", style = t.labelSmall, color = p.secondary) } }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { listOf(pts.first(), pts.last()).distinct().forEach { Text(L10n.time(it.time), style = t.labelSmall, color = p.secondary) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, { text = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), placeholder = { Text("BPM") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            SmallButton(tk("common.add")) { text.toIntOrNull()?.takeIf { it in 21..249 }?.let { onAdd(it); text = "" } }
        }
    }
}

@Composable
private fun NotesCard(nav: NavHostController, exp: Experience, save: ((Experience) -> Experience) -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var text by remember { mutableStateOf("") }
    var at by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var files by remember { mutableStateOf<List<NoteAttachment>>(emptyList()) }
    fun drop(n: TimedNote) { n.files.forEach(NoteMedia::delete); save { e -> e.copy(timedNotes = e.timedNotes.filterNot { it.id == n.id }) } }
    TakoCard(padding = 14.dp, spacing = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tk("nav.notes"), Modifier.weight(1f), style = t.titleMedium, color = p.foreground, maxLines = 1)
            SmallButton("Note", "square.and.pencil") { nav.navigate("note/${exp.id}") }
            SmallButton(tl("Faire un point", "Check in"), "heart.text.square") { nav.navigate("checkin/${exp.id}") }
        }
        exp.timedNotes.sortedBy { it.time }.forEach { n ->
            Row(Modifier.glassClickable(label = tl("Modifier la note", "Edit note"), scale = 1.01f) { nav.navigate("note/${exp.id}?note=${n.id}") }, Arrangement.spacedBy(6.dp)) {
                Text(L10n.time(n.time), Modifier.width(44.dp), style = t.labelMedium.bold, color = p.accent)
                NoteCard(n, Modifier.weight(1f))
                Icon(sf("xmark.circle.fill"), tl("Supprimer la note", "Delete note"), Modifier.glassClickable { drop(n) }.size(22.dp), tint = p.secondary)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text(tk("add.notesPh"), maxLines = 1, overflow = TextOverflow.Ellipsis) }, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
            SmallButton(tk("common.add")) {
                if (text.isNotBlank() || files.isNotEmpty()) {
                    val n = TimedNote(time = at, text = text.trim()).withFiles(files)
                    save { it.copy(timedNotes = (it.timedNotes + n).sortedBy { x -> x.time }) }
                    app.trophies.event(TrophyEvent.NOTE)
                    text = ""; files = emptyList(); at = System.currentTimeMillis()
                }
            }
        }
        AttachmentPicker(files) { files = it }
        DateTimeRow(tl("Heure de la note", "Note time"), at) { at = it }
        Line()
        LiveField(exp.notes, tk("add.notes"), Modifier.fillMaxWidth().background(p.foreground.copy(alpha = 0.06f), RoundedCornerShape(14.dp)).padding(12.dp), lines = 3..12) { v -> save { it.copy(notes = v) } }
    }
}

// ---------------------------------------------------------------- Musique

@Composable
private fun MusicCard(exp: Experience, onChange: (JSONArray) -> Unit) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    val music by Music.state.collectAsState()
    var adding by remember { mutableStateOf(false) }
    val tracks = remember(exp.tracks) { exp.sessionTracks }
    // Les morceaux gardent leurs champs d'origine : seuls l'ajout et le retrait changent la liste.
    fun without(id: String) = JSONArray().also { a -> (0 until exp.tracks.length()).mapNotNull { exp.tracks.optJSONObject(it) }.filterNot { it.optString("id") == id }.forEach { a.put(it) } }
    TakoCard(padding = 14.dp, spacing = 12.dp) {
        CardTitle(tk("music.label"), sf("music.note")) { SmallButton(tk("music.add"), "plus") { adding = true } }
        if (tracks.isEmpty()) Text(tl("Ajoute un morceau : la courbe dansera dessus pendant la lecture.", "Add a track: the curve will dance to it while playing."), style = t.bodySmall, color = p.secondary)
        tracks.forEach { x ->
            val here = music.current?.id == x.id
            var menu by remember { mutableStateOf(false) }
            Box {
                Row(Modifier.glassClickable(scale = 1.01f, onLongClick = { menu = true }) { menu = true }.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Artwork(x, 46)
                    Column(Modifier.weight(1f)) {
                        Text(x.title, style = t.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(x.subtitle, style = t.labelMedium, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val playable = Music.canPlay(x)
                    GlassIconButton({ if (playable) Music.toggle(x, tracks, exp.id) else if (x.url.startsWith("http")) openLink(ctx, x.url) }, size = 38.dp, prominent = true, label = if (here && music.playing) tl("Pause", "Pause") else tl("Écouter", "Play")) {
                        Icon(sf(if (here && music.playing) "pause.fill" else if (playable) "play.fill" else "arrow.up.right.square"), null, Modifier.size(19.dp))
                    }
                }
                DropdownMenu(menu, { menu = false }) {
                    if (x.url.startsWith("http")) DropdownMenuItem({ Text(tk("music.openApple")) }, { menu = false; openLink(ctx, x.url) }, leadingIcon = { Icon(sf("arrow.up.right.square"), null, Modifier.size(20.dp)) })
                    DropdownMenuItem({ Text(tk("common.delete"), color = p.danger) }, { menu = false; if (here) Music.stop(); onChange(without(x.id)) }, leadingIcon = { Icon(sf("trash"), null, Modifier.size(20.dp), tint = p.danger) })
                }
            }
        }
        if (music.experienceId == exp.id && music.current != null) Row(verticalAlignment = Alignment.CenterVertically) {
            SmallButton(tl("Arrêter", "Stop"), "stop.fill") { Music.stop() }
            Text(tl("Rythme simulé", "Simulated beat"), Modifier.weight(1f), style = t.labelSmall, color = p.secondary, textAlign = TextAlign.End)
        }
        music.error?.let { Text(it, style = t.labelMedium, color = p.danger) }
    }
    if (adding) MusicSheet({ adding = false }) { x -> adding = false; onChange(JSONArray(exp.tracks.toString()).put(x.toJson())); TakoApp.instance.trophies.event(TrophyEvent.MUSIC) }
}

@Composable
private fun Artwork(x: SessionTrack, size: Int) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.size(size.dp).clip(shape).background(p.accent.copy(alpha = 0.15f)), Alignment.Center) {
        if (x.artwork != null) Picture(x.artwork, size.dp, "🎵", p.accent) else Icon(sf(if (x.provider == "file") "waveform" else "music.note"), null, Modifier.size(22.dp), tint = p.accent)
    }
}

@Composable
private fun MusicSheet(onDismiss: () -> Unit, onPick: (SessionTrack) -> Unit) = Sheet(onDismiss, tk("music.label"), 12.dp) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SessionTrack>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    val link = remember(q) { Music.fromLink(q) }
    LaunchedEffect(q) {
        if (link != null || q.trim().length < 2) { results = emptyList(); loading = false; return@LaunchedEffect }
        delay(350); loading = true; results = Music.search(q); loading = false
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { Music.importFile(ctx, uri) }?.let(onPick) }
    }
    GlassField(q, { q = it }, tk("music.ph"), radius = 20.dp)
    Text(tk("music.hint"), style = t.labelMedium, color = p.secondary)
    if (link != null) Button({ onPick(link) }, Modifier.fillMaxWidth()) { Icon(sf("link"), null, Modifier.size(18.dp)); Text("  " + tl("Ajouter ce lien ${link.title}", "Add this ${link.title} link")) }
    FilledTonalButton({ file.launch(arrayOf("audio/*")) }, Modifier.fillMaxWidth()) { Icon(sf("folder"), null, Modifier.size(18.dp)); Text("  " + tl("Importer un fichier audio", "Import an audio file")) }
    if (loading) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).size(26.dp), color = p.accent, strokeWidth = 2.5.dp)
    results.forEach { x ->
        Row(Modifier.glassClickable { onPick(x) }.fillMaxWidth().cardSurface(p, 18.dp).padding(10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Artwork(x, 48)
            Column(Modifier.weight(1f)) {
                Text(x.title, style = t.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(x.artist, style = t.labelMedium, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(sf("plus.circle.fill"), null, tint = p.accent)
        }
    }
}
