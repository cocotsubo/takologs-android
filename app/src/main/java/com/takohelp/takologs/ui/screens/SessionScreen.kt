package com.takohelp.takologs.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Catalog
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.Experience
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.Shulgin
import com.takohelp.takologs.core.ShulginPoint
import com.takohelp.takologs.core.curveParams
import com.takohelp.takologs.core.fmtDuration
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.KeyValue
import com.takohelp.takologs.ui.Legend
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.RiskBanner
import com.takohelp.takologs.ui.RiskKind
import com.takohelp.takologs.ui.SessionCurve
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoScreen
import kotlinx.coroutines.delay

@Composable
fun SessionScreen(nav: NavHostController, id: String) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val db by app.journal.db.collectAsState()
    val exp = remember(db, id) { app.journal.experience(id) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var editIngestion by remember { mutableStateOf<Ingestion?>(null) }

    if (exp == null) {
        TakoScreen(tl("Session", "Session"), { nav.popBackStack() }) { m ->
            Column(m.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) { Text(tl("Session introuvable.", "Session not found.")) }
        }
        return
    }
    fun save(e: Experience) = app.journal.upsert(e)

    TakoScreen(
        exp.title.ifBlank { tl("Session", "Session") }, { nav.popBackStack() },
        actions = {
            IconButton(onClick = { save(exp.copy(favorite = !exp.favorite)) }) {
                Icon(if (exp.favorite) Icons.Default.Star else Icons.Default.StarBorder, tl("Favori", "Favourite"), tint = if (exp.favorite) p.warn else p.foreground)
            }
            Box {
                IconButton(onClick = { sharing = true }) { Icon(Icons.Default.Share, tl("Partager", "Share")) }
                DropdownMenu(sharing, { sharing = false }) {
                    DropdownMenuItem({ Text(tl("Envoyer sur TakoApp", "Send on TakoApp")) }, { sharing = false; nav.navigate("sendsession/${exp.id}") })
                    DropdownMenuItem({ Text(tl("Partager à plusieurs, en direct", "Share together, live")) }, { sharing = false; nav.navigate("sharelive/${exp.id}?code=") })
                    DropdownMenuItem({ Text(tl("Partager en texte", "Share as text")) }, {
                        sharing = false
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(exp)), null))
                    })
                }
            }
            IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, tl("Modifier", "Edit")) }
        },
    ) { m ->
        LazyColumn(
            m.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    L10n.longDate(exp.sortedIngestions.firstOrNull()?.ingestionTime ?: exp.experienceDate).replaceFirstChar { it.uppercase() } +
                        (if (exp.location.isNotBlank()) " · 📍 ${exp.location}" else "") +
                        when (exp.stomach) { "empty" -> tl(" · ventre vide", " · empty stomach"); "full" -> tl(" · ventre plein", " · full stomach"); else -> "" },
                    style = MaterialTheme.typography.bodyMedium, color = p.secondary,
                )
            }
            if (exp.ingestions.isNotEmpty()) item {
                val (from, to) = sessionRange(exp)
                val series = seriesFor(exp, p)
                TakoCard {
                    SessionCurve(series, from, to, if (now in from..to) now else null, height = 170.dp)
                    Legend(series)
                    Text(
                        tl("Estimation théorique à partir des durées moyennes des fiches (montée, pic, durée totale), pondérée par la dose. Ce n’est pas une mesure de concentration dans ton corps : la nourriture, le poids, la tolérance et le produit réel changent tout.",
                            "Theoretical estimate from the average durations on the cards (onset, peak, total), weighted by dose. It isn’t a measurement of concentration in your body: food, weight, tolerance and the actual product change everything."),
                        style = MaterialTheme.typography.labelSmall, color = p.secondary,
                    )
                }
            }
            val inter = app.catalog.interactions(exp.ingestions.map { it.substanceName })
            items(inter) { i ->
                RiskBanner(
                    if (i.level == Catalog.Level.DANGEROUS) RiskKind.DANGER else RiskKind.CAUTION,
                    (if (i.level == Catalog.Level.DANGEROUS) tl("Mélange dangereux : ", "Dangerous mix: ") else tl("Prudence : ", "Caution: ")) + "${i.a} + ${i.b}",
                    i.note + tl("\nSource : fiches TakoLogs. Information indicative, jamais une garantie.", "\nSource: TakoLogs cards. Indicative only, never a guarantee."),
                )
            }
            exp.ingestions.firstOrNull { app.catalog.isUltraPotent(it.substanceName) }?.let {
                item {
                    RiskBanner(RiskKind.DANGER, tl("Produit à très haut risque", "Very high-risk product"),
                        tl("Les opioïdes de synthèse (fentanyl, nitazènes) peuvent être mortels à des doses invisibles. Ne consomme pas seul·e, garde de la naloxone à portée. Urgence : 15 / 112.",
                            "Synthetic opioids (fentanyl, nitazenes) can kill at invisible doses. Don’t use alone, keep naloxone at hand. Emergency: 112."))
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { nav.navigate("add?exp=${exp.id}&slug=") }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Add, null); Text(tl(" Prise", " Dose"), maxLines = 1, softWrap = false) }
                    FilledTonalButton(onClick = { nav.navigate("note/${exp.id}") }, modifier = Modifier.weight(1f)) { Text(tl("Note", "Note")) }
                    FilledTonalButton(onClick = { nav.navigate("checkin/${exp.id}") }, modifier = Modifier.weight(1.3f), contentPadding = PaddingValues(horizontal = 6.dp)) { Text(tl("Faire un point", "Check in"), maxLines = 1, softWrap = false) }
                }
            }

            if (exp.ingestions.isNotEmpty()) item {
                TakoCard {
                    Text(tl("Prises", "Doses"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    val sorted = exp.sortedIngestions
                    sorted.forEachIndexed { idx, i ->
                        IngestionLine(i, Modifier.fillMaxWidth().clickable { editIngestion = i })
                        val s = substanceOf(i)
                        val params = s?.let { i.curveParams(it) }
                        if (params != null) {
                            val t = (now - i.ingestionTime) / 60_000.0
                            Text(
                                tl("Montée ~${fmtDuration(params.onset)} · pic ~${fmtDuration(params.peakStart)} · durée ~${fmtDuration(params.total)} · ",
                                    "Onset ~${fmtDuration(params.onset)} · peak ~${fmtDuration(params.peakStart)} · total ~${fmtDuration(params.total)} · ") +
                                    CurveMath.phaseLabel(CurveMath.phase(params, t)),
                                style = MaterialTheme.typography.labelSmall, color = p.secondary,
                            )
                        }
                        if (idx > 0) {
                            val gap = (i.ingestionTime - sorted[idx - 1].ingestionTime) / 60_000.0
                            Text(tl("↳ ${fmtDuration(gap)} après la prise précédente", "↳ ${fmtDuration(gap)} after the previous dose"), style = MaterialTheme.typography.labelSmall, color = p.secondary)
                        }
                    }
                    Text(tl("Touche une prise pour la modifier.", "Tap a dose to edit it."), style = MaterialTheme.typography.labelSmall, color = p.secondary)
                }
            }

            item {
                TakoCard {
                    Text(tl("Échelle de Shulgin (ressenti)", "Shulgin scale (felt)"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    ChipFlow {
                        Shulgin.levels.forEach { (code, symbol) ->
                            TakoChip(symbol, exp.shulgin == code) {
                                save(exp.copy(shulgin = code, shulginLog = exp.shulginLog + ShulginPoint(System.currentTimeMillis(), code)))
                            }
                        }
                    }
                    if (exp.shulginLog.isNotEmpty()) {
                        Text(exp.shulginLog.takeLast(6).joinToString("  ·  ") { "${L10n.time(it.time)} ${it.symbol}" }, style = MaterialTheme.typography.bodySmall, color = p.secondary)
                    }
                    Text(tl("Ton ressenti, noté par toi : ce n’est jamais un objectif ni une recommandation de dose.", "Your own rating: never a goal or a dose recommendation."),
                        style = MaterialTheme.typography.labelSmall, color = p.secondary)
                }
            }

            item {
                TakoCard {
                    Text(tl("Chronologie", "Timeline"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    val events = exp.ingestions.map { it.ingestionTime to "${emojiOf(it)} ${nameOf(it)} · ${doseText(it)}" } +
                        exp.timedNotes.map { it.time to "📝 " + it.text } +
                        exp.shulginLog.map { it.time to "📈 Shulgin ${it.symbol}" }
                    if (events.isEmpty()) Text(tl("Rien pour l’instant.", "Nothing yet."), color = p.secondary)
                    events.sortedBy { it.first }.forEach { (t, label) ->
                        Row {
                            Text(L10n.time(t), style = MaterialTheme.typography.labelMedium, color = p.accent, modifier = Modifier.fillMaxWidth(0.18f))
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = p.foreground)
                        }
                    }
                    exp.timedNotes.forEach { n ->
                        TextButton(onClick = { nav.navigate("note/${exp.id}?note=${n.id}") }) {
                            Text(tl("Modifier la note de ${L10n.time(n.time)}", "Edit the ${L10n.time(n.time)} note"))
                        }
                    }
                }
            }

            if (exp.notes.isNotBlank()) item {
                TakoCard {
                    Text("Notes", style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    Text(exp.notes, style = MaterialTheme.typography.bodyMedium, color = p.foreground)
                }
            }

            item {
                TakoCard {
                    val (from, to) = sessionRange(exp)
                    KeyValue(tl("Début", "Start"), L10n.dateTime(exp.sortedIngestions.firstOrNull()?.ingestionTime ?: exp.experienceDate))
                    if (exp.ingestions.isNotEmpty()) KeyValue(tl("Durée estimée", "Estimated length"), fmtDuration((to - from) / 60_000.0))
                    KeyValue(tl("Prises", "Doses"), exp.ingestions.size.toString())
                    cumulative(exp).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = p.foreground) }
                }
            }
            item {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.navigationBarsPadding()) {
                    Icon(Icons.Default.Delete, null, tint = p.danger); Text(tl(" Supprimer la session", " Delete session"), color = p.danger)
                }
            }
        }
    }

    if (editing) EditSessionDialog(exp, onDismiss = { editing = false }) { save(it); editing = false }
    editIngestion?.let { ing ->
        EditIngestionDialog(ing, onDismiss = { editIngestion = null }, onDelete = { app.journal.deleteIngestion(ing.id); editIngestion = null }) {
            app.journal.updateIngestion(it); editIngestion = null
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(tl("Supprimer cette session ?", "Delete this session?")) },
        text = { Text(tl("Les prises et notes de la session seront effacées (y compris après synchronisation).", "The session’s doses and notes will be erased (including after sync).")) },
        confirmButton = { TextButton(onClick = { app.journal.deleteExperience(exp.id); confirmDelete = false; nav.popBackStack() }) { Text(tl("Supprimer", "Delete"), color = p.danger) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tl("Annuler", "Cancel")) } },
    )
}

private fun shareText(e: Experience): String = buildString {
    append(e.title.ifBlank { "Session" }).append('\n')
    append(L10n.dateTime(e.sortedIngestions.firstOrNull()?.ingestionTime ?: e.experienceDate)).append('\n')
    e.sortedIngestions.forEach { append("• ${L10n.time(it.ingestionTime)} ${nameOf(it)} ${doseText(it)} (${com.takohelp.takologs.core.Route.label(it.route)})\n") }
    e.timedNotes.forEach { append("📝 ${L10n.time(it.time)} ${it.text}\n") }
    append(tl("\nPartagé depuis TakoLogs", "\nShared from TakoLogs"))
}

@Composable
private fun EditSessionDialog(exp: Experience, onDismiss: () -> Unit, onSave: (Experience) -> Unit) {
    var title by remember { mutableStateOf(exp.title) }
    var location by remember { mutableStateOf(exp.location) }
    var notes by remember { mutableStateOf(exp.notes) }
    var stomach by remember { mutableStateOf(exp.stomach) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tl("Modifier la session", "Edit session")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text(tl("Titre", "Title")) }, singleLine = true)
                OutlinedTextField(location, { location = it }, label = { Text(tl("Lieu (facultatif)", "Place (optional)")) }, singleLine = true)
                Text(tl("Estomac", "Stomach"))
                ChipFlow {
                    TakoChip(tl("Non renseigné", "Not set"), stomach == null) { stomach = null }
                    TakoChip(tl("Ventre vide", "Empty"), stomach == "empty") { stomach = "empty" }
                    TakoChip(tl("Ventre plein", "Full"), stomach == "full") { stomach = "full" }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, minLines = 3)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(exp.copy(title = title.trim(), location = location.trim(), notes = notes, stomach = stomach)) }) { Text(tl("Enregistrer", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tl("Annuler", "Cancel")) } },
    )
}
