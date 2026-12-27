package com.takohelp.takologs.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.DayStatus
import com.takohelp.takologs.core.ISO
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.PharmacyItem
import com.takohelp.takologs.core.SevrageEntry
import com.takohelp.takologs.core.SevrageGoal
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.EmptyState
import com.takohelp.takologs.ui.KeyValue
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.NumberStepper
import com.takohelp.takologs.ui.RiskBanner
import com.takohelp.takologs.ui.RiskKind
import com.takohelp.takologs.ui.StatTile
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoScreen
import org.json.JSONArray
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// ---------------- Pharmacie ----------------

@Composable
fun PharmacyScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val items by app.pharmacy.items.collectAsState()
    app.pharmacy.history.collectAsState().value
    TakoScreen(tl("Ma pharmacie", "My pharmacy"), { nav.popBackStack() }, floating = {
        ExtendedFloatingActionButton(onClick = { nav.navigate("pharmacy/edit?id=") }, icon = { Icon(Icons.Default.Add, null) }, text = { Text(tl("Médicament", "Medication")) })
    }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(tl("Pilulier et rappels. La posologie est celle prescrite par ton médecin : TakoLogs ne la modifie jamais.",
                    "Pill box and reminders. The dosage is the one your doctor prescribed: TakoLogs never changes it."),
                    style = MaterialTheme.typography.bodyMedium, color = p.secondary)
            }
            if (items.isEmpty()) item { EmptyState("💊", tl("Aucun médicament", "No medication"), tl("Ajoute un traitement pour recevoir des rappels avec un bouton « Pris ».", "Add a treatment to get reminders with a “Taken” button.")) }
            items(items, key = { it.id }) { it2 ->
                val next = app.pharmacy.nextDose(it2)
                TakoCard(onClick = { nav.navigate("pharmacy/edit?id=${it2.id}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(it2.emoji, fontSize = 26.sp)
                        Column(Modifier.padding(start = 10.dp).weight(1f)) {
                            Text(it2.name, style = MaterialTheme.typography.titleMedium, color = p.foreground)
                            Text(it2.doseText + (if (it2.times.isNotEmpty()) " · " + it2.times.joinToString(", ") else ""), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                        }
                        Button(onClick = { app.pharmacy.take(it2.id) }) { Text(tl("Pris", "Taken")) }
                    }
                    Text(
                        tl("Stock : ${fmtNumber(it2.stock)}", "Stock: ${fmtNumber(it2.stock)}") + (it2.daysLeft?.let { d -> tl(" (~$d j)", " (~$d d)") } ?: "") +
                            tl(" · aujourd’hui : ${app.pharmacy.takenToday(it2.id)}", " · today: ${app.pharmacy.takenToday(it2.id)}") +
                            (next?.let { n -> tl(" · prochain : ", " · next: ") + L10n.shortDate(n) + " " + L10n.time(n) } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = if (it2.isLow) p.warn else p.secondary,
                    )
                    if (!it2.active) Text(tl("Rappels en pause", "Reminders paused"), style = MaterialTheme.typography.labelSmall, color = p.secondary)
                }
            }
        }
    }
}

@Composable
fun PharmacyEditScreen(nav: NavHostController, id: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val existing = id?.takeIf { it.isNotBlank() }?.let { app.pharmacy.item(it) }
    var item by remember { mutableStateOf(existing ?: PharmacyItem()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val history by app.pharmacy.history.collectAsState()
    TakoScreen(if (existing != null) item.name else tl("Nouveau médicament", "New medication"), { nav.popBackStack() }) { m ->
        Column(m.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TakoCard {
                OutlinedTextField(item.name, { item = item.copy(name = it) }, Modifier.fillMaxWidth(), label = { Text(tl("Nom", "Name")) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(item.emoji, { item = item.copy(emoji = it.take(4)) }, Modifier.weight(1f), label = { Text("Emoji") }, singleLine = true)
                    OutlinedTextField(item.strength?.let { fmtNumber(it) } ?: "", { item = item.copy(strength = it.replace(',', '.').toDoubleOrNull()) }, Modifier.weight(1f),
                        label = { Text(tl("Dosage/unité", "Strength")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(item.strengthUnit, { item = item.copy(strengthUnit = it) }, Modifier.weight(1f), label = { Text(tl("Unité", "Unit")) }, singleLine = true)
                }
                ChipFlow { PharmacyItem.forms.forEach { f -> TakoChip(f, item.form == f) { item = item.copy(form = f) } } }
                NumberStepper(tl("Par prise", "Per dose"), item.perTake, 0.5, 0.5, 20.0, item.form) { item = item.copy(perTake = it) }
            }
            TakoCard {
                Text(tl("Stock", "Stock"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                NumberStepper(tl("Restant", "Left"), item.stock, 1.0) { item = item.copy(stock = it) }
                NumberStepper(tl("Par boîte", "Per box"), item.boxSize, 1.0, 1.0) { item = item.copy(boxSize = it) }
                NumberStepper(tl("Alerte stock bas", "Low stock alert"), item.lowThreshold, 1.0) { item = item.copy(lowThreshold = it) }
                FilledTonalButton(onClick = { item = item.copy(stock = item.stock + item.boxSize) }) { Text(tl("+1 boîte", "+1 box")) }
            }
            TakoCard {
                Text(tl("Rappels", "Reminders"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                ChipFlow {
                    item.times.sorted().forEach { t -> TakoChip("$t ✕", true) { item = item.copy(times = item.times - t) } }
                    TakoChip("+ " + tl("heure", "time"), false) {
                        pickTime(ctx, System.currentTimeMillis()) { ms ->
                            val z = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
                            val s = "%02d:%02d".format(z.hour, z.minute)
                            if (s !in item.times) item = item.copy(times = item.times + s)
                        }
                    }
                }
                Text(tl("Jours (aucun = tous les jours)", "Days (none = every day)"), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                ChipFlow {
                    (1..7).forEach { d -> TakoChip(app.pharmacy.dayLabel(d), d in item.weekdays) { item = item.copy(weekdays = if (d in item.weekdays) item.weekdays - d else item.weekdays + d) } }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tl("Rappels actifs", "Reminders on"), Modifier.weight(1f), color = p.foreground)
                    Switch(item.active, { item = item.copy(active = it) })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tl("Ajouter chaque prise au journal", "Add each dose to the journal"), Modifier.weight(1f), color = p.foreground)
                    Switch(item.logToJournal, { item = item.copy(logToJournal = it) })
                }
            }
            OutlinedTextField(item.notes, { item = item.copy(notes = it) }, Modifier.fillMaxWidth(), label = { Text(tl("Notes (prescription, médecin…)", "Notes (prescription, doctor…)")) })
            if (existing != null) {
                val takes = history.filter { it.itemId == item.id }.sortedByDescending { it.date }.take(20)
                TakoCard {
                    Text(tl("Historique des prises", "Dose history"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    if (takes.isEmpty()) Text(tl("Aucune prise notée.", "No dose logged."), color = p.secondary)
                    takes.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(L10n.dateTime(t.date) + " · ${fmtNumber(t.quantity)}", Modifier.weight(1f), color = p.foreground)
                            TextButton(onClick = { app.pharmacy.undoTake(t); item = app.pharmacy.item(item.id) ?: item }) { Text(tl("Annuler", "Undo")) }
                        }
                    }
                }
            }
            Button(onClick = { app.pharmacy.upsert(item.copy(name = item.name.trim())); app.trophies.event(TrophyEvent.PHARMACY_ADD); nav.popBackStack() }, enabled = item.name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Text(tl("Enregistrer", "Save"))
            }
            if (existing != null) TextButton(onClick = { confirmDelete = true }) { Text(tl("Supprimer", "Delete"), color = p.danger) }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(tl("Supprimer ${item.name} ?", "Delete ${item.name}?")) },
        confirmButton = { TextButton(onClick = { app.pharmacy.delete(item.id); nav.popBackStack() }) { Text(tl("Supprimer", "Delete"), color = p.danger) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tl("Annuler", "Cancel")) } },
    )
}

// ---------------- Sevrage ----------------

@Composable
fun SevrageScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val goals by app.sevrage.goals.collectAsState()
    val entries by app.sevrage.entries.collectAsState()
    val db by app.journal.db.collectAsState()
    val journal = remember(db) { app.journal.allIngestions }
    var editing by remember { mutableStateOf<SevrageGoal?>(null) }
    var logging by remember { mutableStateOf<SevrageGoal?>(null) }
    entries.size

    TakoScreen(tl("Sevrage et objectifs", "Quitting & goals"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(tl("Arrêter, faire une pause ou réduire, à ton rythme et sans jugement.", "Stop, take a break or cut down, at your pace and without judgement."),
                    style = MaterialTheme.typography.bodyMedium, color = p.secondary)
            }
            item {
                RiskBanner(RiskKind.CAUTION, tl("Certains sevrages demandent un médecin", "Some withdrawals need a doctor"),
                    tl("Arrêter brutalement l’alcool, les benzodiazépines, le GHB/GBL ou les opioïdes après un usage régulier peut être dangereux (convulsions, malaises). Parles-en à un médecin ou à un CSAPA avant.",
                        "Stopping alcohol, benzodiazepines, GHB/GBL or opioids abruptly after regular use can be dangerous (seizures, collapse). Talk to a doctor or an addiction service first."))
            }
            item { Button(onClick = { editing = SevrageGoal() }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Text(tl(" Nouvel objectif", " New goal")) } }
            if (goals.isEmpty()) item {
                EmptyState("🏁", tl("Aucun objectif pour l’instant", "No goal yet"), tl("Choisis une substance et ce que tu veux changer. Tu pourras noter chaque jour tes envies et ton humeur.", "Pick a substance and what you want to change. You can log cravings and mood each day."))
            }
            items(goals, key = { it.id }) { g -> GoalCard(g, journal, onEdit = { editing = g }, onLog = { logging = g }) }
            item { HelpLines() }
        }
    }
    editing?.let { g -> GoalDialog(g, journal) { editing = null } }
    logging?.let { g -> DailyDialog(g) { logging = null } }
}

@Composable
private fun GoalCard(g: SevrageGoal, journal: List<com.takohelp.takologs.core.Ingestion>, onEdit: () -> Unit, onLog: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    var month by remember { mutableStateOf(YearMonth.now()) }
    val stats = app.sevrage.stats(g, journal)
    val streak = app.sevrage.streak(g, journal)
    TakoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(g.substance, style = MaterialTheme.typography.titleLarge, color = p.foreground, modifier = Modifier.weight(1f))
            Text(kindLabel(g.kind), style = MaterialTheme.typography.labelMedium, color = p.accent)
            TextButton(onClick = onEdit) { Text(tl("Modifier", "Edit")) }
        }
        if (g.kind == "reduce") {
            val used = app.sevrage.usedDaysThisWeek(g, journal)
            Text(tl("$used jour(s) de consommation sur 7 · objectif ≤ ${g.maxDaysPerWeek}", "$used day(s) of use out of 7 · goal ≤ ${g.maxDaysPerWeek}"),
                color = if (used <= g.maxDaysPerWeek) p.good else p.warn, style = MaterialTheme.typography.titleSmall)
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$streak", style = MaterialTheme.typography.displaySmall, color = p.accent)
                Text(tl("  jour(s) sans", "  day(s) without"), color = p.foreground, modifier = Modifier.padding(bottom = 8.dp))
            }
            if (g.targetDays > 0) {
                androidx.compose.material3.LinearProgressIndicator(progress = { (streak.toFloat() / g.targetDays).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Text(tl("Objectif : ${g.targetDays} jours", "Goal: ${g.targetDays} days"), style = MaterialTheme.typography.labelSmall, color = p.secondary)
            }
        }
        if (g.why.isNotBlank()) Text("« ${g.why} »", style = MaterialTheme.typography.bodySmall, color = p.secondary)

        // Calendrier de progression
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Default.ChevronLeft, tl("Mois précédent", "Previous month")) }
            Text(L10n.monthYear(month.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()), Modifier.weight(1f), textAlign = TextAlign.Center, color = p.foreground, style = MaterialTheme.typography.titleSmall)
            IconButton(onClick = { month = month.plusMonths(1) }, enabled = month < YearMonth.now()) { Icon(Icons.Default.ChevronRight, tl("Mois suivant", "Next month")) }
        }
        val first = month.atDay(1)
        val offset = first.dayOfWeek.value - 1
        val cells = (0 until offset).map { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until 7).forEach { i ->
                    val d = week.getOrNull(i)
                    val st = d?.let { app.sevrage.dayStatus(g, journal, it) }
                    val bg = when (st) { DayStatus.CLEAN -> p.good.copy(alpha = 0.55f); DayStatus.USED -> p.danger.copy(alpha = 0.55f); else -> Color.Transparent }
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(bg), contentAlignment = Alignment.Center) {
                        if (d != null) Text("${d.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = if (d == LocalDate.now()) p.accent else p.foreground)
                    }
                }
            }
        }
        Text(tl("Vert : jour sans · rouge : jour avec consommation (journal ou note du jour)", "Green: day without · red: day of use (journal or daily entry)"), style = MaterialTheme.typography.labelSmall, color = p.secondary)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("${stats.cleanDays}/${stats.daysSinceStart}", tl("jours sans", "days without"), Modifier.weight(1f), p.good)
            StatTile("${stats.bestStreak}", tl("meilleure série", "best streak"), Modifier.weight(1f))
            StatTile(stats.avgCraving?.let { fmtNumber(Math.round(it * 10) / 10.0) } ?: "—", tl("envie moyenne /10", "avg craving /10"), Modifier.weight(1f), p.warn)
        }

        val es = app.sevrage.entries(g).takeLast(5).reversed()
        if (es.isNotEmpty()) {
            Text(tl("Journal quotidien", "Daily journal"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
            es.forEach { e ->
                Text("${L10n.shortDate(e.date)} · ${listOf("😣", "😕", "😐", "🙂", "😄")[(e.mood - 1).coerceIn(0, 4)]} · ${tl("envie", "craving")} ${e.craving}/10" + (if (e.used) tl(" · consommé", " · used") else "") +
                    (if (e.note.isNotBlank()) "\n   ${e.note}" else ""), style = MaterialTheme.typography.bodySmall, color = p.foreground)
            }
        }
        FilledTonalButton(onClick = onLog, modifier = Modifier.fillMaxWidth()) { Text(tl("Noter ma journée", "Log my day")) }
    }
}

private fun kindLabel(k: String) = when (k) { "reduce" -> tl("Réduction", "Cut down"); "pause" -> tl("Pause", "Break"); else -> tl("Arrêt", "Stop") }

@Composable
private fun GoalDialog(goal: SevrageGoal, journal: List<com.takohelp.takologs.core.Ingestion>, onDismiss: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var g by remember { mutableStateOf(goal) }
    val exists = remember { app.sevrage.goals.value.any { it.id == goal.id } }
    val names = remember { journal.map { it.substanceName }.distinct().sorted().take(12) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) g.substance else tl("Nouvel objectif", "New goal")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(g.substance, { g = g.copy(substance = it) }, label = { Text(tl("Substance (ex. Alcool)", "Substance (e.g. Alcohol)")) }, singleLine = true)
                if (names.isNotEmpty()) ChipFlow { names.forEach { n -> TakoChip(n, g.substance == n) { g = g.copy(substance = n) } } }
                ChipFlow { listOf("stop", "pause", "reduce").forEach { k -> TakoChip(kindLabel(k), g.kind == k) { g = g.copy(kind = k) } } }
                FilledTonalButton(onClick = { pickDate(ctx, g.start) { g = g.copy(start = it) } }) { Text(tl("Début : ", "Start: ") + L10n.shortDate(g.start)) }
                if (g.kind == "reduce") NumberStepper(tl("Jours max / semaine", "Max days / week"), g.maxDaysPerWeek.toDouble(), 1.0, 0.0, 6.0) { g = g.copy(maxDaysPerWeek = it.toInt()) }
                else NumberStepper(tl("Objectif (jours, 0 = sans fin)", "Goal (days, 0 = open)"), g.targetDays.toDouble(), 7.0, 0.0, 365.0) { g = g.copy(targetDays = it.toInt()) }
                OutlinedTextField(g.why, { g = g.copy(why = it) }, label = { Text(tl("Pourquoi c’est important pour toi", "Why it matters to you")) })
                if (exists) TextButton(onClick = { app.sevrage.deleteGoal(g.id); onDismiss() }) { Text(tl("Supprimer l’objectif et son journal", "Delete goal and its log"), color = p.danger) }
            }
        },
        confirmButton = { TextButton(onClick = { app.sevrage.upsertGoal(g.copy(substance = g.substance.trim())); app.trophies.event(TrophyEvent.GOAL); onDismiss() }, enabled = g.substance.isNotBlank()) { Text(tl("Enregistrer", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tl("Annuler", "Cancel")) } },
    )
}

@Composable
private fun DailyDialog(goal: SevrageGoal, onDismiss: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var date by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var craving by remember { mutableFloatStateOf(0f) }
    var mood by remember { mutableFloatStateOf(3f) }
    var used by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(goal.substance) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(onClick = { pickDate(ctx, date) { date = it } }) { Text(L10n.shortDate(date)) }
                Text(tl("Envie : ${craving.toInt()}/10", "Craving: ${craving.toInt()}/10"))
                Slider(craving, { craving = it }, valueRange = 0f..10f, steps = 9)
                Text(tl("Humeur ", "Mood ") + listOf("😣", "😕", "😐", "🙂", "😄")[mood.toInt() - 1])
                Slider(mood, { mood = it }, valueRange = 1f..5f, steps = 3)
                Row(verticalAlignment = Alignment.CenterVertically) { Text(tl("J’en ai pris aujourd’hui", "I used today"), Modifier.weight(1f)); Switch(used, { used = it }) }
                if (used) Text(tl("Ça arrive. Ce n’est pas un échec : note ce qui s’est passé, ça aide à comprendre.", "It happens. It’s not a failure: note what happened, it helps you understand."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                OutlinedTextField(note, { note = it }, label = { Text(tl("Difficultés, ressentis, ce qui a aidé…", "Struggles, feelings, what helped…")) }, minLines = 2)
            }
        },
        confirmButton = { TextButton(onClick = { app.sevrage.addEntry(SevrageEntry(date = date, goalId = goal.id, craving = craving.toInt(), mood = mood.toInt(), used = used, note = note.trim())); onDismiss() }) { Text(tl("Enregistrer", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tl("Annuler", "Cancel")) } },
    )
}

@Composable
private fun HelpLines() {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    TakoCard {
        Text(tl("Parler à quelqu’un (France, anonyme)", "Talk to someone (France, anonymous)"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
        listOf("Drogues Info Service" to "0800231313", "Alcool Info Service" to "0980980930", "Écoute Cannabis" to "0980980940", "Tabac Info Service" to "3989").forEach { (n, t) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(n, Modifier.weight(1f), color = p.foreground)
                TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$t"))) }) { Text(t.chunked(2).joinToString(" ")) }
            }
        }
        Text(tl("En cas d’urgence : 15 (SAMU) ou 112.", "Emergency: 15 (SAMU) or 112."), color = p.danger, style = MaterialTheme.typography.titleSmall)
    }
}

// ---------------- Tolérance ----------------

@Composable
fun ToleranceScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val db by app.journal.db.collectAsState()
    TakoScreen(tl("Tolérance", "Tolerance"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                RiskBanner(RiskKind.INFO, tl("Limites de ce suivi", "Limits of this tracker"),
                    tl("Le retour à la normale est un repère général (souvent 1 à 2 semaines pour les psychédéliques), réglable par toi. Ce n’est jamais une mesure, ni une incitation à augmenter la dose : une tolérance en baisse rend une dose habituelle plus forte, surtout pour les opioïdes et dépresseurs.",
                        "Return to baseline is a general guide (often 1–2 weeks for psychedelics) that you can adjust. It’s never a measurement, nor a reason to increase a dose: falling tolerance makes a usual dose stronger, especially for opioids and depressants."))
            }
            if (db.tolerance.isEmpty()) item { EmptyState("⏳", tl("Rien à suivre", "Nothing to track"), tl("La tolérance se remplit à partir de tes prises.", "Tolerance fills in from your doses.")) }
            items(db.tolerance, key = { it.id }) { t ->
                val last = ISO.dayDate(t.lastTakenDate) ?: 0
                val days = ChronoUnit.DAYS.between(java.time.Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate(), LocalDate.now()).toInt()
                val frac = (days.toFloat() / t.resetDays.coerceAtLeast(1)).coerceIn(0f, 1f)
                TakoCard {
                    Text(t.substanceName, style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    KeyValue(tl("Dernière prise", "Last dose"), L10n.shortDate(last) + tl(" (il y a $days j)", " ($days d ago)"))
                    androidx.compose.material3.LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth(), color = if (frac >= 1f) p.good else p.warn)
                    Text(if (frac >= 1f) tl("Repère de retour à la normale atteint", "Baseline guide reached") else tl("Repère : ${t.resetDays} jours", "Guide: ${t.resetDays} days"),
                        style = MaterialTheme.typography.labelSmall, color = p.secondary)
                    NumberStepper(tl("Repère (jours)", "Guide (days)"), t.resetDays.toDouble(), 1.0, 1.0, 120.0) { app.journal.setResetDays(t.id, it.toInt()) }
                }
            }
        }
    }
}

// ---------------- Urgences et ressources ----------------

@Composable
fun ResourcesScreen(nav: NavHostController) {
    LaunchedEffect(Unit) { TakoApp.instance.trophies.event(TrophyEvent.RESOURCES_READ) }
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val list = remember {
        runCatching {
            val a = JSONArray(ctx.assets.open("resources.json").bufferedReader().use { it.readText() })
            (0 until a.length()).map { a.getJSONObject(it) }
        }.getOrDefault(emptyList())
    }
    TakoScreen(tl("Urgences et ressources", "Emergency & resources"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TakoCard(tint = p.danger) {
                    Text(tl("Urgence", "Emergency"), style = MaterialTheme.typography.titleLarge, color = p.danger)
                    Text(tl("Douleur thoracique, difficulté à respirer, perte de conscience, convulsions, température très élevée : appelle sans attendre et dis ce qui a été pris.",
                        "Chest pain, trouble breathing, loss of consciousness, seizures, very high temperature: call right away and say what was taken."), color = p.foreground)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:15"))) }, Modifier.weight(1f)) { Text("15 SAMU") }
                        Button(onClick = { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) }, Modifier.weight(1f)) { Text("112") }
                    }
                    Text(tl("Mettre la personne en position latérale de sécurité si elle respire mais ne répond pas. Ne pas la laisser seule.", "Put the person in the recovery position if breathing but unresponsive. Don’t leave them alone."),
                        style = MaterialTheme.typography.bodySmall, color = p.foreground)
                }
            }
            items(list) { o ->
                TakoCard(onClick = o.optString("url").takeIf { it.isNotBlank() }?.let { u -> { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } }) {
                    Text("${o.optString("logo")} ${o.optString("name")}", style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    Text(o.optString("tag"), style = MaterialTheme.typography.labelMedium, color = p.accent)
                    Text(o.optString("blurb"), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                    o.optString("phone").takeIf { it.isNotBlank() }?.let { ph ->
                        TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + ph.filter { it.isDigit() }))) }) { Text("📞 $ph") }
                    }
                }
            }
        }
    }
}
