package com.takohelp.takologs.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import java.time.Instant
import java.time.ZoneId

// Feuille « Ajouter une substance » de l'app iPhone (Features/AddIngestion.swift) : recherche, puis formulaire ; elle sert aussi à modifier une prise.

/** Ce que la feuille préremplit ; `edit` = prise à modifier. */
data class AddRequest(val exp: String? = null, val slug: String? = null, val name: String? = null, val route: String? = null, val unit: String? = null, val dose: Double? = null, val edit: String? = null) {
    /** Adresse de la feuille dans la navigation. */
    val path: String get() {
        fun arg(k: String, v: Any?) = "$k=${Uri.encode(v?.toString().orEmpty())}"
        return "add?" + listOf(arg("exp", exp), arg("slug", slug), arg("name", name), arg("route", route), arg("unit", unit), arg("dose", dose), arg("edit", edit)).joinToString("&")
    }

    companion object {
        const val ROUTE = "add?exp={exp}&slug={slug}&name={name}&route={route}&unit={unit}&dose={dose}&edit={edit}"
        fun from(b: android.os.Bundle?): AddRequest {
            fun s(k: String) = b?.getString(k)?.ifBlank { null }
            return AddRequest(s("exp"), s("slug"), s("name"), s("route"), s("unit"), s("dose")?.toDoubleOrNull(), s("edit"))
        }
    }
}

/** Saisie en cours. Les cartes d'aide (café, alcool, forme…) y écrivent la dose, l'unité, la voie et la note. */
@Stable
class Intake(route: String = "Orale", dose: String = "", unit: String = "mg", notes: String = "") {
    var route by mutableStateOf(route)
    var dose by mutableStateOf(dose)
    var unit by mutableStateOf(unit)
    var notes by mutableStateOf(notes)

    companion object { val Saver = listSaver<Intake, String>({ listOf(it.route, it.dose, it.unit, it.notes) }, { Intake(it[0], it[1], it[2], it[3]) }) }
}

private val UNITS = listOf("mg", "µg", "g", "ml", "cl", "unité", "gélule", "comprimé", "verre", "taffe", "goutte", "UI")

@Composable
fun AddIngestionScreen(nav: NavHostController, req: AddRequest) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val haptic = LocalHapticFeedback.current
    val settings by app.prefs.settings.collectAsState()
    val profile by app.prefs.profile.collectAsState()
    val more = settings.more
    val editing = remember { req.edit?.let { id -> app.journal.allIngestions.firstOrNull { it.id == id } } }
    val opened = remember { System.currentTimeMillis() }

    var query by rememberSaveable { mutableStateOf("") }
    var slug by rememberSaveable { mutableStateOf("") }
    var free by rememberSaveable { mutableStateOf("") }
    val form = rememberSaveable(saver = Intake.Saver) { Intake() }
    var time by rememberSaveable { mutableLongStateOf(opened) }
    var end by rememberSaveable { mutableStateOf<Long?>(null) }
    // Session d'arrivée : vide = automatique, NEW = nouvelle.
    var target by rememberSaveable { mutableStateOf(req.exp.orEmpty()) }
    var drink by rememberSaveable { mutableStateOf("") }
    var started by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var delete by remember { mutableStateOf(false) }

    val picked = remember(slug, app.catalog.custom) { app.catalog.substance(slug.ifEmpty { null }) }
    val name = picked?.name ?: free.trim()

    fun choose(s: Substance) {
        slug = s.slug; free = ""
        val last = app.prefs.lastDose(s.name)
        val first = s.doses.firstOrNull()
        form.route = Route.normalize(last?.third ?: more.defaultRoute.ifEmpty { null } ?: first?.route ?: "Orale")
        form.unit = last?.second ?: app.catalog.doseRange(s, form.route, null)?.unit ?: "mg"
        if (last == null && more.preferredUnit.isNotEmpty() && s.doses.any { it.unit == more.preferredUnit }) form.unit = more.preferredUnit
        if (last != null) form.dose = fmtNumber(last.first)
        // Médicaments en association (Izalgi, Lamaline…) : on compte en gélules ou en comprimés.
        if (last == null && first == null && s.category == "medication") form.unit = if ("gélule" in s.summary.lowercase()) "gélule" else "comprimé"
        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
    }
    fun restart() { slug = ""; free = ""; drink = ""; form.dose = "" }

    LaunchedEffect(Unit) {
        if (started) return@LaunchedEffect
        started = true
        if (editing != null) {
            val s = substanceOf(editing)
            if (s != null) slug = s.slug else free = editing.substanceName
            form.route = Route.normalize(editing.route); form.unit = editing.doseUnit; form.notes = editing.notes
            form.dose = editing.dose?.let(::fmtNumber).orEmpty()
            time = editing.ingestionTime; end = editing.endTime?.takeIf { it > time }
            return@LaunchedEffect
        }
        val s = app.catalog.substance(req.slug) ?: req.name?.let(app.catalog::find)
        if (s != null) choose(s) else if (req.name != null) free = req.name
        req.route?.let { form.route = Route.normalize(it) }
        req.unit?.let { form.unit = it }
        req.dose?.let { form.dose = fmtNumber(it) }
    }

    val dose = form.dose.replace(',', '.').toDoubleOrNull()
    val level = app.catalog.doseLevel(picked, dose, form.unit, form.route)
    val mixes = remember(name, target, time) {
        if (name.isEmpty()) emptyList()
        else {
            val names = app.journal.activeIngestions(time).filter { it.ingestion.id != editing?.id }.map { it.ingestion.substanceName } + app.journal.experience(target)?.ingestions.orEmpty().map { it.substanceName }
            app.catalog.interactions((names + name).distinct()).filter { it.a == name || it.b == name }
        }
    }
    val auto = app.journal.recentExperience(time)

    fun commit() {
        if (name.isEmpty()) return
        val until = end?.takeIf { it > time }
        if (editing != null) {
            app.journal.updateIngestion(editing.copy(substanceName = name, slug = picked?.slug, route = form.route, dose = dose, doseUnit = form.unit, ingestionTime = time, notes = form.notes.trim(), endTime = until))
        } else {
            val ing = Ingestion(substanceName = name, slug = picked?.slug, route = form.route, dose = dose, doseUnit = form.unit, color = app.prefs.colorHex(picked, name), ingestionTime = time, notes = form.notes.trim(), endTime = until)
            app.journal.add(ing, if (target == NEW) null else target.ifEmpty { auto?.id })
            app.prefs.recordUse(ing)
            app.trophies.event(TrophyEvent.ADD_DOSE)
            if (picked?.slug == "alcohol") app.trophies.event(TrophyEvent.ALCOHOL)
            if (picked?.slug == "caffeine" && " × " in form.notes) app.trophies.event(TrophyEvent.ENERGY_DRINK)
        }
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        nav.popBackStack()
    }
    fun attempt() {
        confirm = when {
            more.dangerousMixConfirm && mixes.any { it.level == Catalog.Level.DANGEROUS } -> "mix"
            more.heavyDoseConfirm && level == DoseLevel.HEAVY -> "heavy"
            else -> null
        }
        if (confirm == null) commit() else haptic.performHapticFeedback(HapticFeedbackType.Reject)
    }

    TakoPage(null, tk(if (editing != null) "add.edit" else "add.title"), lead = { BarButton(tk("common.cancel")) { nav.popBackStack() } }) {
        if (picked == null && free.isEmpty() && editing == null) picker(nav, req, query, { query = it }, ::choose, { free = it; form.route = "Orale" }, { d -> app.catalog.substance("caffeine")?.let { drink = d.id; choose(it); form.route = "Orale" } }) { e ->
            if (e.substance != null) choose(e.substance) else free = e.name
            form.route = e.route; form.unit = e.unit; form.dose = e.dose?.let(::fmtNumber).orEmpty()
        }
        else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SubstanceBadge(app.prefs.emoji(picked, name), picked?.let { substanceColor(it) } ?: p.accent, 52.dp)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        if (picked == null) PlainField(free, { free = it }, tk("add.name"), t.titleLarge.bold, KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                        else {
                            Text(app.prefs.displayName(picked.name, picked), style = t.titleLarge.bold, color = p.foreground)
                            Text(picked.displayClass, style = t.labelMedium, color = p.secondary)
                        }
                    }
                    if (editing == null) GlassIconButton(::restart, size = 40.dp, label = tl("Choisir une autre substance", "Pick another substance")) { Icon(sf("arrow.uturn.backward"), null, Modifier.size(20.dp)) }
                }
            }
            items(profile.medicationWarnings(picked)) { RiskBanner(RiskKind.DANGER, tl("Selon ton profil", "Based on your profile"), it) }
            picked?.let { profile.toleranceHint(it.category) }?.let { item { RiskBanner(RiskKind.INFO, tl("Ta tolérance", "Your tolerance"), it) } }
            if (more.showUltraPotentWarning && app.catalog.isUltraPotent(name)) item { RiskBanner(RiskKind.DANGER, tk("risk.lethalTitle"), tk("risk.lethalBody", "name" to name)) }
            items(mixes) { i ->
                val other = if (i.a == name) i.b else i.a
                val danger = i.level == Catalog.Level.DANGEROUS
                RiskBanner(if (danger) RiskKind.DANGER else RiskKind.CAUTION, tk(if (danger) "add.dangerWith" else "add.cautionWith", "other" to other), i.note)
            }
            when (picked?.slug) {
                "alcohol" -> item { AlcoholDrinkCard(form) }
                "caffeine" -> {
                    if (drink.isEmpty()) item { CoffeeCard(form) }
                    item { EnergyDrinkCard(form, drink) }
                }
                in CannabisForm.slugs -> item { CannabisFormCard(form) }
            }
            item { DoseCard(form, picked, name, dose, level) }
            item { TimeCard(time, { time = it.coerceAtMost(System.currentTimeMillis() + 3_600_000) }, end, { end = it }, form) }
            if (editing == null) item {
                TakoCard(spacing = 8.dp) {
                    Text(tk("picker.title"), style = t.labelLarge.bold, color = p.secondary)
                    MenuPick(
                        listOf(NEW to tk("picker.new")) + app.journal.experiences.take(15).map { it.id to "${it.title} · ${L10n.shortDate(it.experienceDate)}" },
                        target.ifEmpty { auto?.id ?: NEW },
                    ) { target = it }
                }
            }
            item { Button(::attempt, Modifier.fillMaxWidth().height(50.dp), enabled = name.isNotEmpty()) { Text(tk(if (editing != null) "add.save" else "add.add"), style = t.titleMedium) } }
            if (editing != null) item {
                FilledTonalButton({ delete = true }, Modifier.fillMaxWidth().height(50.dp)) {
                    Icon(sf("trash"), null, Modifier.padding(end = 7.dp).size(19.dp), tint = p.danger); Text(tl("Supprimer cette prise", "Delete this dose"), color = p.danger)
                }
            }
        }
    }

    confirm?.let { why ->
        AlertDialog(
            { confirm = null }, title = { Text(tk(if (why == "mix") "add.dangerTitle" else "risk.heavyTitle")) }, text = { Text(if (why == "mix") tk("add.dangerBody") else tk("risk.heavyBody", "name" to name)) },
            confirmButton = { TextButton({ confirm = null; commit() }) { Text(tk("add.addAnyway"), color = p.danger) } }, dismissButton = { TextButton({ confirm = null }) { Text(tk("common.cancel")) } },
        )
    }
    if (delete && editing != null) AlertDialog(
        { delete = false }, title = { Text(tl("Supprimer cette prise ?", "Delete this dose?")) },
        confirmButton = { TextButton({ delete = false; app.journal.deleteIngestion(editing.id); nav.popBackStack() }) { Text(tk("common.delete"), color = p.danger) } },
        dismissButton = { TextButton({ delete = false }) { Text(tk("common.cancel")) } },
    )
}

private const val NEW = "__new"

/** Choix de la substance : reprise rapide, associations, boissons, favoris, habituelles ; ou résultats de la recherche. */
private fun LazyListScope.picker(
    nav: NavHostController, req: AddRequest, query: String, onQuery: (String) -> Unit, choose: (Substance) -> Unit, custom: (String) -> Unit, onEnergy: (EnergyDrink) -> Unit, again: (QuickEntry) -> Unit,
) {
    val app = TakoApp.instance
    val q = query.trim()
    val word = norm(q)
    item(key = "search") { GlassField(query, onQuery, tk("add.searchPh"), icon = sf("magnifyingglass")) }
    if (q.isEmpty()) item(key = "again") { QuickHistoryStrip(remember { quickEntries(app.journal.experiences, app.catalog) }, again) }
    if (q.isEmpty() || word in norm("vape vapoteuse puff cigarette electronique joint association")) item(key = "combos") { ComboStrip(nav, req.exp) }
    if (q.isEmpty() || word in norm(EnergyDrink.WORDS)) item(key = "energy") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Heading(tl("Boissons énergisantes", "Energy drinks"))
            EdgeRow(spacing = 8.dp) { EnergyDrink.all.forEach { d -> TakoChip("${d.emoji} ${d.name}") { onEnergy(d) } } }
        }
    }
    if (q.isNotEmpty()) {
        val found = app.catalog.search(query, limit = 30)
        item(key = "custom") {
            val p = LocalPalette.current
            FilledTonalButton({ custom(q) }, Modifier.fillMaxWidth()) {
                Icon(sf("plus.circle.fill"), null, Modifier.size(20.dp), tint = p.accent)
                Text(tk("add.custom", "q" to q), Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleSmall)
            }
        }
        if (found.isEmpty()) item(key = "none") { Text(tk("add.none"), style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.secondary) }
        items(found, key = { it.slug }) { s -> SubstanceRow(s) { choose(s) } }
        return
    }
    val favorites = app.prefs.favorites.value.mapNotNull { app.catalog.substance(it) }.take(8)
    if (favorites.isNotEmpty()) {
        item(key = "fav") { Heading(tk("add.favorites")) }
        items(favorites, key = { "fav-" + it.slug }) { s -> SubstanceRow(s) { choose(s) } }
    }
    val frequent = app.journal.allIngestions.mapNotNull { substanceOf(it) }.groupingBy { it.slug }.eachCount().entries.sortedByDescending { it.value }.take(8).mapNotNull { app.catalog.substance(it.key) }
    if (frequent.isNotEmpty()) {
        item(key = "freq") { Heading(tk("add.frequent")) }
        items(frequent, key = { "freq-" + it.slug }) { s -> SubstanceRow(s) { choose(s) } }
    }
    item(key = "hint") { Text(tk("add.customHint"), style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.secondary) }
}

@Composable
internal fun Heading(text: String) = Text(text, style = MaterialTheme.typography.labelLarge.bold, color = LocalPalette.current.secondary)

/** Texte modifiable sans cadre. */
@Composable
internal fun PlainField(value: String, onChange: (String) -> Unit, placeholder: String, style: TextStyle, keyboard: KeyboardOptions = KeyboardOptions.Default, modifier: Modifier = Modifier.fillMaxWidth()) {
    val p = LocalPalette.current
    BasicTextField(
        value, onChange, modifier.semantics { contentDescription = placeholder }, textStyle = style.copy(color = p.foreground), singleLine = true, keyboardOptions = keyboard, cursorBrush = SolidColor(p.accent),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(placeholder, style = style, color = p.secondary.copy(alpha = 0.45f), maxLines = 1); inner() } },
    )
}

@Composable
private fun DoseCard(form: Intake, s: Substance?, name: String, dose: Double?, level: DoseLevel?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val range = app.catalog.doseRange(s, form.route, form.unit)
    val routes = remember(s) { (s?.doses.orEmpty().map { Route.normalize(it.route) } + Route.all).distinct() }
    val units = remember(s, form.unit) { (s?.doses.orEmpty().map { it.unit } + UNITS + form.unit).distinct() }
    TakoCard(spacing = 12.dp) {
        Heading(tk("add.route"))
        EdgeRow(spacing = 8.dp) {
            routes.forEach { r -> TakoChip(Route.label(r), form.route == r) { form.route = r; app.catalog.doseRange(s, r, null)?.let { form.unit = it.unit } } }
        }
        Heading(tk("add.dose"))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlainField(form.dose, { v -> form.dose = v.filter { it.isDigit() || it == ',' || it == '.' }.take(9) }, "0", t.headlineLarge.bold.copy(fontFeatureSettings = "tnum"), KeyboardOptions(keyboardType = KeyboardType.Decimal), Modifier.weight(1f))
            MenuPick(units.map { it to it }, form.unit) { form.unit = it }
        }
        if (range != null) {
            DoseScale(range)
            if (level != null) Text(level.text, style = t.labelLarge.bold, color = level.tint)
            EdgeRow(spacing = 6.dp) {
                listOf(DoseLevel.LIGHT to range.light, DoseLevel.COMMON to range.common, DoseLevel.STRONG to range.strong).forEach { (l, v) -> if (v > 0) TakoChip("${l.text} ${fmtNumber(v)}", color = l.tint) { form.dose = fmtNumber(v); form.unit = range.unit } }
                app.prefs.lastDose(name)?.let { (n, u) -> TakoChip(tk("add.lastUsedChip", "n" to fmtNumber(n), "unit" to u)) { form.dose = fmtNumber(n); form.unit = u } }
            }
            if (level == DoseLevel.HEAVY) RiskBanner(RiskKind.DANGER, tk("risk.heavyTitle"), tk("add.exceedsHeavy", "n" to fmtNumber(range.heavy), "unit" to range.unit))
        }
    }
}

/** Heure de prise ou intervalle, puis la note. `end` null = prise ponctuelle. */
@Composable
private fun TimeCard(time: Long, onTime: (Long) -> Unit, end: Long?, onEnd: (Long?) -> Unit, form: Intake) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    TakoCard(spacing = 10.dp) {
        // La fin suit le début : la durée choisie ne change pas quand on corrige l'heure de départ.
        DateTimeRow(if (end != null) tl("Début", "Start") else tk("add.time"), time) { v -> onTime(v); if (end != null) onEnd(v + (end - time)) }
        Row(Modifier.fillMaxWidth().toggleable(end != null, remember { MutableInteractionSource() }, null, role = Role.Switch) { onEnd(if (it) time + 30 * 60_000 else null) }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(sf("arrow.left.and.right"), null, Modifier.size(20.dp), tint = p.foreground)
            Text(tl("Prise étalée dans le temps", "Spread over time"), Modifier.weight(1f), style = t.bodyMedium, color = p.foreground)
            Switch(end != null, null)
        }
        AnimatedVisibility(end != null) {
            val until = end ?: (time + 30 * 60_000)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Une fin avant le début est refusée : elle passe au lendemain (un verre fini à 0 h 20).
                DateTimeRow(tl("Fin", "End"), until) { v -> var e = v; while (e <= time) e += 86_400_000; onEnd(e) }
                EdgeRow(spacing = 6.dp) { listOf(15, 30, 45, 60, 90, 120).forEach { m -> TakoChip(fmtDuration(m.toDouble()), (until - time) / 60_000 == m.toLong()) { onEnd(time + m * 60_000L) } } }
                Text(
                    tl("Ex. un verre bu de ${L10n.time(time)} à ${L10n.time(until)} : la courbe monte plus doucement et dure plus longtemps.", "E.g. a drink from ${L10n.time(time)} to ${L10n.time(until)}: the curve rises more slowly and lasts longer."),
                    style = t.labelSmall, color = p.secondary,
                )
            }
        }
        OutlinedTextField(form.notes, { form.notes = it }, Modifier.fillMaxWidth(), placeholder = { Text(tk("add.notesPh")) }, minLines = 2, maxLines = 5, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
    }
}

fun pickDate(ctx: Context, current: Long, onPick: (Long) -> Unit) {
    val z = Instant.ofEpochMilli(current).atZone(ZoneId.systemDefault())
    DatePickerDialog(ctx, { _, y, m, d -> onPick(z.withYear(y).withMonth(m + 1).withDayOfMonth(d).toInstant().toEpochMilli()) }, z.year, z.monthValue - 1, z.dayOfMonth).show()
}

fun pickTime(ctx: Context, current: Long, onPick: (Long) -> Unit) {
    val z = Instant.ofEpochMilli(current).atZone(ZoneId.systemDefault())
    TimePickerDialog(ctx, { _, h, min -> onPick(z.withHour(h).withMinute(min).withSecond(0).toInstant().toEpochMilli()) }, z.hour, z.minute, true).show()
}
