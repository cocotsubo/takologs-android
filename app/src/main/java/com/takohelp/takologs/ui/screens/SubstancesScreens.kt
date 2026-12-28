package com.takohelp.takologs.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.CustomSubstance
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.PWCurves
import com.takohelp.takologs.core.Route
import com.takohelp.takologs.core.Substance
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.curveFor
import com.takohelp.takologs.core.fmtDuration
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.norm
import com.takohelp.takologs.core.pwRoutes
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.CurveSeries
import com.takohelp.takologs.ui.KeyValue
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.RiskBanner
import com.takohelp.takologs.ui.RiskKind
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.SessionCurve
import com.takohelp.takologs.ui.StatTile
import com.takohelp.takologs.ui.SubstanceMolecule
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.parseHex
import com.takohelp.takologs.core.Catalog as Cat

@Composable
fun SubstancesScreen(nav: NavHostController, outer: PaddingValues) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    var customOnly by rememberSaveable { mutableStateOf(false) }
    val favs by app.prefs.favorites.collectAsState()
    val results = remember(query, cat, customOnly, app.catalog.custom) {
        app.catalog.search(query, cat).let { l -> if (customOnly) l.filter { it.isCustom } else l }.take(200)
    }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = outer.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionHeader(tl("Fiches", "Cards"), "Substances", tl("${app.catalog.substances.size} fiches · réduction des risques", "${app.catalog.substances.size} cards · harm reduction")) }
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text(tl("Nom, alias, famille…", "Name, alias, family…")) })
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TakoChip(tl("Toutes", "All"), cat == null && !customOnly) { cat = null; customOnly = false }
                TakoChip("🧪 " + tl("Perso", "Custom"), customOnly) { customOnly = !customOnly }
                Cat.categoryOrder.forEach { k ->
                    TakoChip("${app.catalog.categoryEmoji(k)} ${app.catalog.categoryLabel(k)}", cat == k, parseHex(app.catalog.categoryColor(k))) { cat = if (cat == k) null else k }
                }
            }
        }
        item {
            FilledTonalButton(onClick = { nav.navigate("custom?id=&name=${Uri.encode(query)}") }, modifier = Modifier.fillMaxWidth()) {
                Text(tl("Créer une substance personnalisée", "Create a custom substance"))
            }
        }
        val favList = if (query.isBlank() && cat == null && !customOnly) results.filter { it.slug in favs } else emptyList()
        if (favList.isNotEmpty()) item { Text(tl("Favoris", "Favourites"), style = MaterialTheme.typography.titleSmall, color = p.accent) }
        items(favList + results.filterNot { it in favList }, key = { it.slug }) { s -> SubstanceRow(s) { nav.navigate("substance/${s.slug}") } }
    }
}

@Composable
private fun SubstanceRow(s: Substance, onClick: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    TakoCard(onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(app.prefs.emoji(s, s.name), fontSize = 24.sp)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(app.prefs.displayName(s.name, s), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                Text(
                    (if (s.isCustom) "🧪 " + tl("Personnalisée", "Custom") else app.catalog.categoryLabel(s.category)) +
                        (s.displayAliases.take(3).takeIf { it.isNotEmpty() }?.joinToString(", ", " · ") ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = p.secondary, maxLines = 1,
                )
            }
        }
    }
}

/** Petite animation thématique selon la famille (éclairs pour les stimulants, Zzz pour les dépresseurs…). */
@Composable
private fun ThemeAnimation(s: Substance, reduceMotion: Boolean) {
    val glyph = when (s.category) {
        "stimulant" -> "⚡"; "depressant", "opioid" -> "Zzz"; "psychedelic" -> "🌀"; "empathogen" -> "💗"
        "dissociative" -> "🧊"; "cannabinoid" -> "🌿"; else -> s.emoji ?: "•"
    }
    val t = if (reduceMotion) 0.5f else {
        val inf = rememberInfiniteTransition(label = "sub")
        val v by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "v")
        v
    }
    Text(glyph, fontSize = 30.sp, modifier = Modifier.graphicsLayer { translationY = -8f * t; alpha = 0.55f + 0.45f * t })
}

@Composable
fun SubstanceScreen(nav: NavHostController, slug: String) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val s = app.catalog.substance(slug)
    val favs by app.prefs.favorites.collectAsState()
    val db by app.journal.db.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    var styling by remember { mutableStateOf(false) }
    LaunchedEffect(slug) { app.trophies.event(TrophyEvent.CARD_READ) }
    if (s == null) {
        TakoScreen("Substance", { nav.popBackStack() }) { m -> Text(tl("Fiche introuvable.", "Card not found."), m.padding(16.dp)) }
        return
    }
    val color = parseHex(app.prefs.colorHex(s, s.name) ?: app.catalog.categoryColor(s.category), p.accent)
    TakoScreen(
        app.prefs.displayName(s.name, s), { nav.popBackStack() },
        actions = {
            IconButton(onClick = { app.prefs.toggleFavorite(s.slug) }) {
                Icon(if (s.slug in favs) Icons.Default.Star else Icons.Default.StarBorder, tl("Favori", "Favourite"), tint = if (s.slug in favs) p.warn else p.foreground)
            }
            IconButton(onClick = { if (s.isCustom) nav.navigate("custom?id=${s.slug.removePrefix("custom-")}&name=") else styling = true }) {
                Icon(Icons.Default.Edit, tl("Personnaliser", "Customise"))
            }
        },
    ) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TakoCard(tint = color) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(app.prefs.emoji(s, s.name), fontSize = 40.sp)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(s.displayClass, style = MaterialTheme.typography.titleSmall, color = p.foreground)
                            if (s.displayChem.isNotBlank()) Text(s.displayChem, style = MaterialTheme.typography.bodySmall, color = p.secondary)
                            if (s.displayAliases.isNotEmpty()) Text(s.displayAliases.take(6).joinToString(", "), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                        }
                        SubstanceMolecule(s.slug, settings.reduceMotion) { ThemeAnimation(s, settings.reduceMotion) }
                    }
                    Text(s.displaySummary, style = MaterialTheme.typography.bodyMedium, color = p.foreground)
                    Button(onClick = { nav.navigate("add?exp=&slug=${s.slug}") }) { Text(tl("Noter une prise", "Log a dose")) }
                }
            }

            // Statistiques personnelles
            val mine = db.experiences.flatMap { it.ingestions }.filter { it.slug == s.slug || norm(it.substanceName) == norm(s.name) || s.aliases.any { a -> norm(a) == norm(it.substanceName) } }
            item {
                TakoCard {
                    Text(tl("Mes statistiques", "My stats"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    if (mine.isEmpty()) Text(tl("Aucune prise notée pour cette substance.", "No dose logged for this substance."), color = p.secondary)
                    else {
                        val sessions = db.experiences.count { e -> e.ingestions.any { it in mine } }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile(mine.size.toString(), tl("prises", "doses"), Modifier.weight(1f))
                            StatTile(sessions.toString(), tl("expériences", "experiences"), Modifier.weight(1f))
                            StatTile(L10n.shortDate(mine.maxOf { it.ingestionTime }), tl("dernière", "last"), Modifier.weight(1f))
                        }
                        val byUnit = mine.filter { it.dose != null }.groupBy { it.doseUnit }
                        byUnit.forEach { (u, l) ->
                            KeyValue(tl("Dose moyenne ($u)", "Average dose ($u)"), fmtNumber(l.mapNotNull { it.dose }.average()))
                        }
                        val now = System.currentTimeMillis()
                        val last30 = mine.count { now - it.ingestionTime < 30L * 86_400_000 }
                        val prev30 = mine.count { now - it.ingestionTime in (30L * 86_400_000)..(60L * 86_400_000) }
                        KeyValue(tl("30 derniers jours", "Last 30 days"), "$last30 " + tl("prise(s)", "dose(s)") + "  (${tl("avant", "before")} : $prev30)")
                    }
                }
            }

            if (s.doses.isNotEmpty()) item {
                TakoCard {
                    Text(tl("Repères de dose", "Dose guide"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    s.doses.forEach { d ->
                        Text("${Route.label(Route.normalize(d.route))} (${d.unit})", style = MaterialTheme.typography.titleSmall, color = p.accent)
                        Text("${tl("Seuil", "Threshold")} ${fmtNumber(d.threshold)} · ${tl("Léger", "Light")} ${fmtNumber(d.light)} · ${tl("Commun", "Common")} ${fmtNumber(d.common)} · ${tl("Fort", "Strong")} ${fmtNumber(d.strong)} · ${tl("Lourd", "Heavy")} ${fmtNumber(d.heavy)}",
                            style = MaterialTheme.typography.bodyMedium, color = p.foreground)
                    }
                    Text(tl("Repères généraux issus de sources publiques, jamais une recommandation. La pureté réelle d’un produit est inconnue sans analyse.",
                        "General guides from public sources, never a recommendation. A product’s real purity is unknown without testing."),
                        style = MaterialTheme.typography.labelSmall, color = p.secondary)
                }
            }

            if (s.totalMin.isNotEmpty() || s.pwRoutes.isNotEmpty()) item { DurationCard(s, color) }

            if (s.displayPositive.isNotEmpty() || s.displayNegative.isNotEmpty()) item {
                TakoCard {
                    Text(tl("Effets", "Effects"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    if (s.displayPositive.isNotEmpty()) Text("➕ " + s.displayPositive.joinToString(", "), color = p.foreground)
                    if (s.displayNeutral.isNotEmpty()) Text("◽ " + s.displayNeutral.joinToString(", "), color = p.foreground)
                    if (s.displayNegative.isNotEmpty()) Text("➖ " + s.displayNegative.joinToString(", "), color = p.foreground)
                }
            }
            if (s.interactionsDangerous.isNotEmpty()) item {
                RiskBanner(RiskKind.DANGER, tl("Mélanges dangereux", "Dangerous mixes"), s.interactionsDangerous.joinToString("\n• ", "• "))
            }
            if (s.interactionsCaution.isNotEmpty()) item {
                RiskBanner(RiskKind.CAUTION, tl("Prudence", "Caution"), s.interactionsCaution.joinToString("\n• ", "• "))
            }
            if (s.displayRisks.isNotEmpty()) item {
                TakoCard {
                    Text(tl("Réduction des risques", "Harm reduction"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    s.displayRisks.forEach { Text("• $it", color = p.foreground) }
                }
            }
            if (!s.isCustom) item {
                TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://psychonautwiki.org/wiki/" + Uri.encode(s.en?.optString("name")?.ifBlank { null } ?: s.name)))) }) {
                    Text(tl("En savoir plus sur PsychonautWiki", "Learn more on PsychonautWiki"))
                }
            }
        }
    }
    if (styling) StyleDialog(s) { styling = false }
}

/** Durées propres à la substance, voie par voie (PsychonautWiki), sinon celles de la fiche. */
@Composable
private fun DurationCard(s: Substance, color: Color) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val routes = s.pwRoutes
    var route by remember(s.slug) { mutableStateOf(PWCurves.phases(s.slug, null, s.doses.firstOrNull()?.let { Route.normalize(it.route) })?.first) }
    val phases = route?.let { PWCurves.phases(s.slug, it)?.second }
    val params = s.curveFor(route)
    TakoCard {
        Text(tl("Durées (estimation)", "Durations (estimate)"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
        if (routes.size > 1) ScrollRow { routes.forEach { r -> TakoChip(Route.label(r), r == route) { route = r } } }
        SessionCurve(listOf(CurveSeries(s.displayName, color, listOf(CurveMath.Item(0L, params, 0.88)))), 0L, (params.total * 60_000 * 1.05).toLong(), null, height = 110.dp, showAxis = false)
        if (phases != null) {
            phases.onset?.let { KeyValue(tl("Délai", "Onset"), range(it)) }
            phases.comeup?.let { KeyValue(tl("Montée", "Come-up"), range(it)) }
            phases.peak?.let { KeyValue(tl("Pic", "Peak"), range(it)) }
            phases.offset?.let { KeyValue(tl("Descente", "Offset"), range(it)) }
            phases.total?.let { KeyValue(tl("Durée totale", "Total"), range(it)) }
            phases.after?.let { KeyValue(tl("Effets résiduels", "After-effects"), range(it)) }
            val url = PWCurves.table[s.slug]?.url
            Text(
                tl("Durées ${Route.label(route!!).lowercase()} : ", "${Route.label(route!!)} durations: ") + PWCurves.ATTRIBUTION,
                style = MaterialTheme.typography.bodySmall, color = if (url != null) p.accent else p.secondary,
                modifier = if (url != null) Modifier.clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } else Modifier,
            )
        } else {
            KeyValue(tl("Délai", "Onset"), range(s.onsetMin))
            KeyValue(tl("Pic", "Peak"), range(s.peakMin))
            KeyValue(tl("Durée totale", "Total"), range(s.totalMin))
            if (s.afterMin.isNotEmpty()) KeyValue(tl("Effets résiduels", "After-effects"), range(s.afterMin))
            if (!s.isCustom) Text(tl("Durées types de la famille : pas encore de données propres à cette substance.", "Typical durations for this family: no substance-specific data yet."),
                style = MaterialTheme.typography.bodySmall, color = p.secondary)
        }
        Text(tl("Estimation théorique, pas une mesure dans ton corps.", "Theoretical estimate, not a measurement in your body."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
    }
}

private fun range(a: List<Double>) = when {
    a.isEmpty() -> "—"
    a.size == 1 || a[0] == a[1] -> fmtDuration(a[0])
    else -> "${fmtDuration(a[0])} – ${fmtDuration(a[1])}"
}

/** Nom, emoji et couleur personnalisés (appliqués partout : Logs, sessions, courbes, statistiques, notification). */
@Composable
private fun StyleDialog(s: Substance, onDismiss: () -> Unit) {
    val app = TakoApp.instance
    var nick by remember { mutableStateOf(app.prefs.nicknames.value[s.name] ?: "") }
    var emoji by remember { mutableStateOf(app.prefs.emojis.value[s.slug] ?: "") }
    var color by remember { mutableStateOf(app.prefs.colors.value[s.slug] ?: "") }
    val swatches = listOf("#c9704f", "#e0568c", "#c45a9a", "#8a5ad4", "#5b74d4", "#3d8ec9", "#4a8f7a", "#5d9a3a", "#d4a017", "#c45c3a", "#8a5a2a", "#5b8a9a")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tl("Personnaliser", "Customise")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nick, { nick = it }, label = { Text(tl("Surnom affiché", "Display name")) }, singleLine = true)
                OutlinedTextField(emoji, { emoji = it.take(4) }, label = { Text("Emoji") }, singleLine = true)
                ChipFlow {
                    TakoChip(tl("Par défaut", "Default"), color.isBlank()) { color = "" }
                    swatches.forEach { h -> TakoChip("●", color == h, parseHex(h)) { color = h } }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                app.prefs.setNickname(s.name, nick.trim()); app.prefs.setEmoji(s.slug, emoji.trim()); app.prefs.setColor(s.slug, color)
                onDismiss()
            }) { Text(tl("Enregistrer", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tl("Annuler", "Cancel")) } },
    )
}

@Composable
fun CustomSubstanceScreen(nav: NavHostController, idArg: String?, nameArg: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val existing = app.catalog.custom.firstOrNull { it.id.equals(idArg, ignoreCase = true) && !idArg.isNullOrBlank() }
    var c by remember { mutableStateOf(existing ?: CustomSubstance(name = nameArg ?: "")) }
    var confirmDelete by remember { mutableStateOf(false) }
    fun num(v: Double) = if (v == 0.0) "" else fmtNumber(v)
    fun parse(s: String) = s.replace(',', '.').toDoubleOrNull() ?: 0.0

    TakoScreen(if (existing != null) c.name else tl("Substance personnalisée", "Custom substance"), { nav.popBackStack() }) { m ->
        Column(m.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RiskBanner(RiskKind.INFO, tl("Tes valeurs", "Your values"), tl("TakoLogs ne vérifie pas les doses et durées saisies ici.", "TakoLogs doesn’t check the doses and durations entered here."))
            OutlinedTextField(c.name, { c = c.copy(name = it) }, Modifier.fillMaxWidth(), label = { Text(tl("Nom", "Name")) }, singleLine = true)
            OutlinedTextField(c.aliases, { c = c.copy(aliases = it) }, Modifier.fillMaxWidth(), label = { Text(tl("Autres noms (virgules)", "Other names (commas)")) }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(c.emoji, { c = c.copy(emoji = it.take(4)) }, Modifier.weight(1f), label = { Text("Emoji") }, singleLine = true)
                OutlinedTextField(c.unit, { c = c.copy(unit = it) }, Modifier.weight(1f), label = { Text(tl("Unité", "Unit")) }, singleLine = true)
            }
            Text(tl("Famille", "Family"), color = p.foreground)
            ChipFlow { Cat.categoryOrder.forEach { k -> TakoChip(app.catalog.categoryLabel(k), c.category == k) { c = c.copy(category = k, color = app.catalog.categoryColor(k)) } } }
            Text(tl("Voie", "Route"), color = p.foreground)
            ChipFlow { Route.all.take(7).forEach { r -> TakoChip(Route.label(r), c.route == r) { c = c.copy(route = r) } } }
            Text(tl("Doses (facultatif)", "Doses (optional)"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    tl("Seuil", "Thr.") to c.threshold, tl("Léger", "Light") to c.light, tl("Commun", "Common") to c.common,
                    tl("Fort", "Strong") to c.strong, tl("Lourd", "Heavy") to c.heavy,
                ).forEachIndexed { i, (l, v) ->
                    OutlinedTextField(num(v), { t ->
                        val x = parse(t)
                        c = when (i) { 0 -> c.copy(threshold = x); 1 -> c.copy(light = x); 2 -> c.copy(common = x); 3 -> c.copy(strong = x); else -> c.copy(heavy = x) }
                    }, Modifier.weight(1f), label = { Text(l, fontSize = 10.sp) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            }
            Text(tl("Durées en minutes", "Durations in minutes"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(num(c.onsetMin), { c = c.copy(onsetMin = parse(it)) }, Modifier.weight(1f), label = { Text(tl("Montée", "Onset")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(num(c.peakMin), { c = c.copy(peakMin = parse(it)) }, Modifier.weight(1f), label = { Text(tl("Pic", "Peak")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(num(c.totalMin), { c = c.copy(totalMin = parse(it)) }, Modifier.weight(1f), label = { Text("Total") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            val prev = c.toSubstance()
            SessionCurve(listOf(CurveSeries(c.name, parseHex(c.color), listOf(CurveMath.Item(0, prev.curve, 0.88)))), 0, (prev.curve.total * 60_000 * 1.05).toLong(), null, height = 90.dp, showAxis = false)
            OutlinedTextField(c.description, { c = c.copy(description = it) }, Modifier.fillMaxWidth(), label = { Text("Description") }, minLines = 2)
            OutlinedTextField(c.notes, { c = c.copy(notes = it) }, Modifier.fillMaxWidth(), label = { Text(tl("Précautions", "Precautions")) }, minLines = 2)
            val clash = app.catalog.substances.firstOrNull { !it.isCustom && norm(it.name) == norm(c.name) }
            if (clash != null) Text(tl("Une fiche « ${clash.name} » existe : ta version passera avant elle.", "A “${clash.name}” card exists: your version will take priority."), color = p.warn)
            Button(onClick = {
                app.catalog.saveCustom(app.catalog.custom.filterNot { it.id == c.id } + c.copy(name = c.name.trim()))
                nav.popBackStack()
            }, enabled = c.name.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(tl("Enregistrer", "Save")) }
            if (existing != null) TextButton(onClick = { confirmDelete = true }) { Text(tl("Supprimer", "Delete"), color = p.danger) }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(tl("Supprimer cette substance ?", "Delete this substance?")) },
        text = { Text(tl("Les prises déjà notées restent dans ton journal.", "Doses already logged stay in your journal.")) },
        confirmButton = { TextButton(onClick = { app.catalog.saveCustom(app.catalog.custom.filterNot { it.id == c.id }); nav.popBackStack("substances", false) }) { Text(tl("Supprimer", "Delete"), color = p.danger) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tl("Annuler", "Cancel")) } },
    )
}

