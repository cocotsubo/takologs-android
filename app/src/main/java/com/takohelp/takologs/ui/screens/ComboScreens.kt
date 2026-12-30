package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*

// Associations (joint THC + tabac…) et vape de l'app iPhone (Features/Combos.swift).

@Composable
fun ComboStrip(nav: NavHostController, exp: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val custom by app.combos.custom.collectAsState()
    val x = exp.orEmpty()
    @Composable
    fun Tile(emoji: String, title: String, subtitle: String, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) = Column(
        Modifier.glassClickable(onLongClick = onLongClick, onClick = onClick).cardSurface(p, 20.dp).padding(12.dp).size(128.dp, 104.dp), Arrangement.spacedBy(4.dp),
    ) {
        Text(emoji, fontSize = 26.sp)
        Text(title, style = t.labelLarge.bold, color = p.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = t.labelSmall, color = p.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(tl("Associations & vape", "Combos & vape"))
        EdgeRow(spacing = 10.dp) {
            Tile("💨", "Vape", "Nicotine") { nav.navigate("vape?exp=$x") }
            custom.forEach { c ->
                var menu by remember { mutableStateOf(false) }
                Box {
                    Tile(c.emoji, c.name, c.summary, { menu = true }) { nav.navigate("combo/${c.id}?exp=$x") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(tl("Modifier", "Edit")) }, { menu = false; nav.navigate("comboedit?id=${c.id}") }, leadingIcon = { Icon(sf("pencil"), null, Modifier.size(20.dp)) })
                        DropdownMenuItem({ Text(tl("Supprimer", "Delete"), color = p.danger) }, { menu = false; app.combos.delete(c.id) }, leadingIcon = { Icon(sf("trash"), null, Modifier.size(20.dp), tint = p.danger) })
                    }
                }
            }
            ComboStore.presets.forEach { c -> Tile(c.emoji, c.name, c.summary) { nav.navigate("combo/${c.id}?exp=$x") } }
            Tile("➕", tl("Créer", "Create"), tl("Ton association", "Your combo")) { nav.navigate("comboedit?id=") }
        }
    }
}

/** Ferme la feuille et celle d'ajout dessous, puis montre la session si la prise ne venait pas d'elle. */
private fun NavHostController.finish(target: String?, from: String?) {
    popBackStack(AddRequest.ROUTE, inclusive = true)
    if (from.isNullOrEmpty() && target != null) navigate("session/$target")
}

@Composable
private fun Head(emoji: String, title: String, subtitle: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val p = LocalPalette.current
    Text(emoji, fontSize = 42.sp)
    Column {
        Text(title, style = MaterialTheme.typography.titleLarge.bold, color = p.foreground)
        Text(subtitle, style = MaterialTheme.typography.labelMedium, color = p.secondary)
    }
}

/** Ajoute toutes les substances d'une association à la même heure, doses modifiables. */
@Composable
fun ComboAddScreen(nav: NavHostController, id: String, exp: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val combo = remember { app.combos.find(id) } ?: run { LaunchedEffect(Unit) { nav.popBackStack() }; return }
    val doses = remember { mutableStateMapOf<String, String>().apply { combo.parts.forEach { put(it.id, it.dose?.let(::fmtNumber).orEmpty()) } } }
    var time by remember { mutableLongStateOf(System.currentTimeMillis()) }
    fun commit() {
        var target = exp?.ifEmpty { null } ?: app.journal.recentExperience(time)?.id
        combo.parts.forEach { part ->
            val s = app.catalog.find(part.substance)
            val ing = Ingestion(substanceName = s?.name ?: part.substance, slug = s?.slug, route = part.route, dose = doses[part.id]?.replace(',', '.')?.toDoubleOrNull(), doseUnit = part.unit,
                color = app.prefs.colorHex(s, part.substance), ingestionTime = time, notes = "${combo.emoji} " + tl("Association : ", "Combo: ") + combo.name)
            target = app.journal.add(ing, target)
            app.prefs.recordUse(ing)
        }
        app.trophies.event(TrophyEvent.COMBO)
        nav.finish(target, exp)
    }
    TakoPage(null, tl("Association", "Combo"), lead = { BarButton(tk("common.cancel")) { nav.popBackStack() } }) {
        item { Head(combo.emoji, combo.name, combo.summary) }
        items(app.catalog.interactions(combo.parts.map { it.substance })) { i -> RiskBanner(if (i.level == Catalog.Level.DANGEROUS) RiskKind.DANGER else RiskKind.CAUTION, "${i.a} + ${i.b}", i.note) }
        items(combo.parts, key = { it.id }) { part ->
            val text = doses[part.id].orEmpty()
            TakoCard(spacing = 8.dp) {
                Text(part.substance, style = t.titleMedium, color = p.foreground)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlainField(text, { v -> doses[part.id] = v.filter { it.isDigit() || it == ',' || it == '.' }.take(9) }, "0", t.headlineMedium.bold.copy(fontSize = 26.sp), KeyboardOptions(keyboardType = KeyboardType.Decimal), Modifier.width(96.dp))
                    Text(part.unit, Modifier.weight(1f), style = t.titleMedium, color = p.secondary)
                    Text(Route.label(part.route), style = t.labelMedium.semi, color = p.secondary)
                }
                app.catalog.doseLevel(app.catalog.find(part.substance), text.replace(',', '.').toDoubleOrNull(), part.unit, part.route)?.let { Text(it.text, style = t.labelMedium.bold, color = it.tint) }
            }
        }
        item { TakoCard { DateTimeRow(tk("add.time"), time) { time = it.coerceAtMost(System.currentTimeMillis() + 3_600_000) } } }
        item {
            Text(tl("Les doses proposées sont des estimations (un joint ≈ 0,25 g, la nicotine absorbée d’un demi-tabac ≈ 1 mg). Ajuste-les à ta réalité.", "Suggested doses are estimates (a joint ≈ 0.25 g, nicotine absorbed from half a cigarette ≈ 1 mg). Adjust them."),
                style = t.labelMedium, color = p.secondary)
        }
        item { Button(::commit, Modifier.fillMaxWidth().height(50.dp)) { Text(tl("Ajouter l’association", "Add combo"), style = t.titleMedium) } }
    }
}

/** Crée ou modifie une association personnelle. */
@Composable
fun ComboEditScreen(nav: NavHostController, id: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val old = remember { id?.let(app.combos::find) }
    var emoji by remember { mutableStateOf(old?.emoji ?: "🧪") }
    var name by remember { mutableStateOf(old?.name.orEmpty()) }
    var parts by remember { mutableStateOf(old?.parts.orEmpty()) }
    var query by remember { mutableStateOf("") }
    TakoPage(
        null, if (old == null) tl("Nouvelle association", "New combo") else tl("Association", "Combo"), spacing = 22.dp, lead = { BarButton(tk("common.cancel")) { nav.popBackStack() } },
        trail = {
            BarButton(tl("Enregistrer", "Save"), true, name.isNotBlank() && parts.isNotEmpty()) {
                app.combos.upsert(SubstanceCombo(name.trim(), firstEmoji(emoji) ?: "🧪", parts, old?.id ?: newId())); nav.popBackStack()
            }
        },
    ) {
        item {
            FormSection(tl("Nom", "Name")) {
                Row {
                    FormField(emoji, { emoji = it }, "🧪", Modifier.width(64.dp))
                    FormField(name, { name = it.take(60) }, tl("ex. Joint du soir", "e.g. Evening joint"), Modifier.weight(1f), horizontal = 8)
                }
            }
        }
        item {
            FormSection("Substances") {
                parts.forEachIndexed { i, part ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { FormNumber(part.substance, part.dose ?: 0.0, part.unit) { v -> parts = parts.toMutableList().also { l -> l[i] = part.copy(dose = v.takeIf { it > 0 }) } } }
                        Icon(sf("minus.circle.fill"), tl("Retirer ${part.substance}", "Remove ${part.substance}"), Modifier.glassClickable { parts = parts - part }.padding(end = 16.dp).size(22.dp), tint = p.danger)
                    }
                    FormDivider()
                }
                FormField(query, { query = it }, tl("Ajouter une substance…", "Add a substance…"), keyboard = KeyboardOptions(autoCorrectEnabled = false))
                if (query.isNotBlank()) app.catalog.search(query, limit = 6).forEach { s ->
                    FormDivider()
                    FormRow(s.displayName, emoji = app.prefs.emoji(s, s.name), onClick = {
                        val route = Route.normalize(s.doses.firstOrNull()?.route ?: "Orale")
                        val r = app.catalog.doseRange(s, route, null)
                        parts = parts + ComboPart(s.name, r?.common, r?.unit ?: "mg", route); query = ""
                    })
                }
            }
        }
    }
}

/** Séance de vape : appareil, concentration, durée et bouffées → nicotine estimée, répartie sur la courbe. */
@Composable
fun VapeScreen(nav: NavHostController, exp: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var device by remember { mutableStateOf(app.combos.device) }
    var strength by remember { mutableDoubleStateOf(app.combos.strength) }
    var minutes by remember { mutableIntStateOf(10) }
    var puffs by remember { mutableIntStateOf(20) }
    var edited by remember { mutableStateOf(false) }
    var end by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val vape = Vape(device, strength, minutes, puffs)
    fun one(v: Double) = fmtNumber(Math.round(v * 10) / 10.0)
    fun set(v: Double) { strength = v; app.combos.strength = v }
    fun commit() {
        val s = app.catalog.find("Nicotine")
        val list = vape.ingestions(end, s)
        var target = exp?.ifEmpty { null } ?: app.journal.recentExperience(end - minutes * 60_000L)?.id
        list.forEach { target = app.journal.add(it.copy(color = app.prefs.colorHex(s, it.substanceName)), target) }
        app.prefs.recordUse(list.first())
        app.trophies.event(TrophyEvent.VAPE)
        nav.finish(target, exp)
    }
    TakoPage(null, "Vape", lead = { BarButton(tk("common.cancel")) { nav.popBackStack() } }) {
        item { Head("💨", "Vape", tl("Nicotine inhalée, estimée", "Inhaled nicotine, estimated")) }
        item {
            TakoCard(spacing = 12.dp) {
                Heading(tl("Appareil", "Device"))
                MenuPick(VapeDevice.entries.map { it to it.label }, device) { device = it; app.combos.device = it; set(it.strength) }
                Heading(tl("Concentration du e-liquide", "E-liquid strength"))
                EdgeRow(spacing = 6.dp) { listOf(0.0, 3.0, 6.0, 10.0, 12.0, 16.0, 20.0).forEach { v -> TakoChip("${fmtNumber(v)} mg/ml", strength == v) { set(v) } } }
                StepRow("${fmtNumber(strength)} mg/ml", strength.toInt(), 0..50) { set(it.toDouble()) }
            }
        }
        item {
            TakoCard(spacing = 10.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Heading(tl("Durée", "Duration")) }
                    Text("$minutes min", style = t.titleMedium, color = p.foreground)
                }
                Slider(minutes.toFloat(), { minutes = it.toInt().coerceIn(1, 120); if (!edited) puffs = minutes * Vape.PUFFS_PER_MINUTE }, Modifier.fillMaxWidth(), valueRange = 1f..120f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(tl("≈ $puffs bouffées", "≈ $puffs puffs"), style = t.titleMedium, color = p.foreground)
                        Text(tl("Estimé à 2 bouffées / min, modifiable", "Estimated at 2 puffs/min, editable"), style = t.labelSmall, color = p.secondary)
                    }
                    StepperButtons(puffs.toDouble(), 1.0, 1.0..600.0) { puffs = it.toInt(); edited = true }
                }
                DateTimeRow(tl("Fin de la vape", "Vaping ended"), end) { end = it.coerceAtMost(System.currentTimeMillis() + 600_000) }
            }
        }
        item {
            TakoCard(spacing = 6.dp) {
                Heading(tl("Estimation", "Estimate"))
                Text("≈ ${one(vape.mg)} mg " + tl("de nicotine", "nicotine"), style = t.headlineMedium.bold.copy(fontSize = 30.sp), color = p.foreground)
                val ml = fmtNumber(Math.round(vape.ml * 100) / 100.0)
                Text(tl("Environ ${one(vape.cigarettes)} cigarette(s) · $ml ml vaporisés", "About ${one(vape.cigarettes)} cigarette(s) · $ml ml vaporised"), style = t.bodySmall, color = p.secondary)
                Text(tl("Ajouté sur la courbe en ${vape.chunks} prise(s) réparties sur $minutes min.", "Added to the curve as ${vape.chunks} dose(s) spread over $minutes min."), style = t.labelMedium, color = p.secondary)
            }
        }
        item { Button(::commit, Modifier.fillMaxWidth().height(50.dp), enabled = strength > 0) { Text(tl("Ajouter la vape", "Add vape"), style = t.titleMedium) } }
    }
}
