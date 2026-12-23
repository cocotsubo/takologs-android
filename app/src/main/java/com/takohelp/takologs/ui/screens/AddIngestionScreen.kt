package com.takohelp.takologs.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Catalog
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.Route
import com.takohelp.takologs.core.Substance
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.RiskBanner
import com.takohelp.takologs.ui.RiskKind
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoScreen
import java.time.Instant
import java.time.ZoneId

private val units = listOf("mg", "µg", "g", "ml", "cl", "verre", "taffe", "comprimé", "goutte", "UI")

@Composable
fun AddIngestionScreen(nav: NavHostController, expArg: String?, slugArg: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Substance?>(app.catalog.substance(slugArg?.ifBlank { null })) }
    var freeName by remember { mutableStateOf("") }
    var route by remember { mutableStateOf("Orale") }
    var doseText by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("mg") }
    var time by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var notes by remember { mutableStateOf("") }
    val current = remember { app.journal.experience(expArg?.ifBlank { null }) ?: app.journal.recentExperience() }
    var target by remember { mutableStateOf(current?.id) }
    var confirmHeavy by remember { mutableStateOf(false) }
    var freeChosen by remember { mutableStateOf(false) }

    fun choose(s: Substance?) {
        picked = s
        val name = s?.name ?: freeName
        val last = app.prefs.lastDose(name)
        val r = s?.doses?.firstOrNull()
        route = last?.third ?: r?.route?.let { Route.normalize(it) } ?: "Orale"
        unit = last?.second ?: r?.unit ?: "mg"
        doseText = ""
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { picked?.let { choose(it) } }

    val name = picked?.name ?: freeName.trim()
    val dose = doseText.replace(',', '.').toDoubleOrNull()
    val level = app.catalog.doseLevel(picked, dose, unit, route)
    val range = app.catalog.doseRange(picked, route, unit)
    val sessionNames = remember(target) { app.journal.experience(target)?.ingestions?.map { it.substanceName } ?: emptyList() }
    val inter = remember(name, sessionNames) { if (name.isBlank()) emptyList() else sessionNames.mapNotNull { app.catalog.interaction(name, it) }.distinctBy { it.b } }

    fun save() {
        val ing = Ingestion(
            substanceName = name, slug = picked?.slug, route = route, dose = dose, doseUnit = unit,
            color = app.prefs.colorHex(picked, name),
            ingestionTime = time, notes = notes.trim(),
        )
        val id = app.journal.add(ing, target)
        nav.popBackStack()
        if (expArg.isNullOrBlank()) nav.navigate("session/$id")
    }

    TakoScreen(tl("Ajouter une prise", "Add a dose"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize().imePadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (picked == null) {
                item {
                    OutlinedTextField(query, { query = it; freeName = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(tl("Substance", "Substance")) }, placeholder = { Text(tl("Nom, alias, famille…", "Name, alias, family…")) })
                }
                val results = app.catalog.search(query, limit = 30)
                items(results, key = { it.slug }) { s ->
                    TakoCard(onClick = { choose(s) }, padding = 12.dp) {
                        Row {
                            Text("${app.prefs.emoji(s, s.name)}  ", style = MaterialTheme.typography.titleMedium)
                            Column {
                                Text(app.prefs.displayName(s.name, s), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                                Text(app.catalog.categoryLabel(s.category) + (if (s.isCustom) " · 🧪 " + tl("perso", "custom") else ""), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                            }
                        }
                    }
                }
                if (query.isNotBlank()) item {
                    TextButton(onClick = { freeName = query.trim(); picked = null; choose(null); query = ""; freeChosen = true }) {
                        Text(tl("Utiliser « ${query.trim()} » sans fiche", "Use “${query.trim()}” without a card"))
                    }
                }
            }
            if (picked != null || freeChosen) {
                item {
                    TakoCard {
                        Row {
                            Text("${app.prefs.emoji(picked, name)}  ${app.prefs.displayName(name, picked)}", style = MaterialTheme.typography.titleLarge, color = p.foreground, modifier = Modifier.weight(1f))
                            TextButton(onClick = { picked = null; freeChosen = false }) { Text(tl("Changer", "Change")) }
                        }
                        Text(tl("Voie", "Route"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                        val routes = (picked?.doses?.map { Route.normalize(it.route) } ?: emptyList()).distinct().ifEmpty { listOf("Orale", "Insufflée", "Fumée", "Sublinguale", "Inhalée") }
                        ChipFlow { (routes + listOf(route)).distinct().forEach { r -> TakoChip(Route.label(r), route == r) { route = r } } }
                        OutlinedTextField(doseText, { doseText = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text(tl("Dose (facultatif)", "Dose (optional)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        ChipFlow { (listOfNotNull(range?.unit) + units).distinct().forEach { u -> TakoChip(u, unit == u) { unit = u } } }
                        if (range != null) {
                            Text(
                                tl("Repères (${Route.label(range.route)}, ${range.unit}) : ", "Guide (${Route.label(range.route)}, ${range.unit}): ") +
                                    "${tl("seuil", "threshold")} ${fmtNumber(range.threshold)} · ${tl("léger", "light")} ${fmtNumber(range.light)} · ${tl("commun", "common")} ${fmtNumber(range.common)} · ${tl("fort", "strong")} ${fmtNumber(range.strong)} · ${tl("lourd", "heavy")} ${fmtNumber(range.heavy)}",
                                style = MaterialTheme.typography.bodySmall, color = p.secondary,
                            )
                        }
                        if (level != null) Text(tl("Niveau : ", "Level: ") + level.label, color = Color(level.color), style = MaterialTheme.typography.titleSmall)
                        Text(tl("Heure de prise", "Time taken"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { pickDate(ctx, time) { time = it } }) { Text(L10n.shortDate(time)) }
                            FilledTonalButton(onClick = { pickTime(ctx, time) { time = it } }) { Text(L10n.time(time)) }
                            TextButton(onClick = { time = System.currentTimeMillis() }) { Text(tl("Maintenant", "Now")) }
                        }
                        OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text(tl("Note (facultatif)", "Note (optional)")) })
                    }
                }
                item {
                    TakoCard {
                        Text(tl("Session", "Session"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                        ChipFlow {
                            current?.let { c -> TakoChip(c.title.ifBlank { tl("Session en cours", "Current session") }, target == c.id) { target = c.id } }
                            TakoChip(tl("Nouvelle session", "New session"), target == null) { target = null }
                        }
                    }
                }
                if (app.catalog.isUltraPotent(name)) item {
                    RiskBanner(RiskKind.DANGER, tl("Très haut risque", "Very high risk"),
                        tl("Fentanyl et nitazènes : risque d’overdose même à dose infime. Ne consomme pas seul·e, garde de la naloxone. Urgence : 15 / 112.",
                            "Fentanyl and nitazenes: overdose risk even at tiny doses. Don’t use alone, keep naloxone. Emergency: 112."))
                }
                items(inter) { i ->
                    RiskBanner(if (i.level == Catalog.Level.DANGEROUS) RiskKind.DANGER else RiskKind.CAUTION, "${i.a} + ${i.b}", i.note)
                }
                item {
                    Button(
                        onClick = { if (level == com.takohelp.takologs.core.DoseLevel.HEAVY) confirmHeavy = true else save() },
                        enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                    ) { Text(tl("Enregistrer la prise", "Save dose")) }
                }
            }
        }
    }
    if (confirmHeavy) AlertDialog(
        onDismissRequest = { confirmHeavy = false },
        title = { Text(tl("Dose lourde", "Heavy dose")) },
        text = { Text(tl("Cette dose dépasse le repère « lourd » de la fiche. Vérifie l’unité, ne sois pas seul·e et garde le 15 / 112 en tête. Enregistrer quand même ?",
            "This dose is above the card’s “heavy” guide. Check the unit, don’t be alone and keep emergency numbers in mind. Save anyway?")) },
        confirmButton = { TextButton(onClick = { confirmHeavy = false; save() }) { Text(tl("Enregistrer", "Save")) } },
        dismissButton = { TextButton(onClick = { confirmHeavy = false }) { Text(tl("Revoir", "Review")) } },
    )
}

fun pickDate(ctx: android.content.Context, current: Long, onPick: (Long) -> Unit) {
    val z = Instant.ofEpochMilli(current).atZone(ZoneId.systemDefault())
    DatePickerDialog(ctx, { _, y, m, d -> onPick(z.withYear(y).withMonth(m + 1).withDayOfMonth(d).toInstant().toEpochMilli()) }, z.year, z.monthValue - 1, z.dayOfMonth).show()
}

fun pickTime(ctx: android.content.Context, current: Long, onPick: (Long) -> Unit) {
    val z = Instant.ofEpochMilli(current).atZone(ZoneId.systemDefault())
    TimePickerDialog(ctx, { _, h, min -> onPick(z.withHour(h).withMinute(min).withSecond(0).toInstant().toEpochMilli()) }, z.hour, z.minute, true).show()
}

@Composable
fun EditIngestionDialog(ing: Ingestion, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (Ingestion) -> Unit) {
    val ctx = LocalContext.current
    var doseText by remember { mutableStateOf(ing.dose?.let { fmtNumber(it) } ?: "") }
    var unit by remember { mutableStateOf(ing.doseUnit) }
    var route by remember { mutableStateOf(ing.route) }
    var time by remember { mutableLongStateOf(ing.ingestionTime) }
    var notes by remember { mutableStateOf(ing.notes) }
    var confirm by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(nameOf(ing)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(doseText, { doseText = it }, label = { Text("Dose") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                ChipFlow { (listOf(unit) + units.take(5)).distinct().forEach { u -> TakoChip(u, unit == u) { unit = u } } }
                ChipFlow { listOf("Orale", "Insufflée", "Fumée", "Sublinguale", "Inhalée", route).distinct().forEach { r -> TakoChip(Route.label(r), route == r) { route = r } } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { pickDate(ctx, time) { time = it } }) { Text(L10n.shortDate(time)) }
                    FilledTonalButton(onClick = { pickTime(ctx, time) { time = it } }) { Text(L10n.time(time)) }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Note") })
                TextButton(onClick = { confirm = true }) { Text(if (confirm) tl("Toucher encore pour supprimer", "Tap again to delete") else tl("Supprimer la prise", "Delete dose"), color = Color(0xFFC94A40)) }
                if (confirm) TextButton(onClick = onDelete) { Text(tl("Confirmer la suppression", "Confirm delete"), color = Color(0xFFC94A40)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(ing.copy(dose = doseText.replace(',', '.').toDoubleOrNull(), doseUnit = unit, route = route, ingestionTime = time, notes = notes.trim()))
            }) { Text(tl("Enregistrer", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tl("Annuler", "Cancel")) } },
    )
}
