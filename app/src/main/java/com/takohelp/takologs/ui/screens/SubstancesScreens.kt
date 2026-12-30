package com.takohelp.takologs.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Catalog
import com.takohelp.takologs.core.Content
import com.takohelp.takologs.core.DoseRange
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.PWCurves
import com.takohelp.takologs.core.PsychonautWiki
import com.takohelp.takologs.core.Route
import com.takohelp.takologs.core.Substance
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.WikiCard
import com.takohelp.takologs.core.curveFor
import com.takohelp.takologs.core.dbl
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.mapObjects
import com.takohelp.takologs.core.norm
import com.takohelp.takologs.core.pwRoutes
import com.takohelp.takologs.core.str
import com.takohelp.takologs.core.strings
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.BarChart
import com.takohelp.takologs.ui.CardTitle
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.EmptyState
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.LocalReduceMotion
import com.takohelp.takologs.ui.ProgressBar
import com.takohelp.takologs.ui.RiskBanner
import com.takohelp.takologs.ui.RiskKind
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.StatTile
import com.takohelp.takologs.ui.SubstanceMolecule
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoPage
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.bold
import com.takohelp.takologs.ui.glassClickable
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.Disclosure
import com.takohelp.takologs.ui.kit.EdgeRow
import com.takohelp.takologs.ui.kit.FilledTonalButton
import com.takohelp.takologs.ui.kit.GlassField
import com.takohelp.takologs.ui.kit.IconButton
import com.takohelp.takologs.ui.kit.LazyColumn
import com.takohelp.takologs.ui.kit.OutlinedTextField
import com.takohelp.takologs.ui.kit.decimal
import com.takohelp.takologs.ui.kit.sf
import com.takohelp.takologs.ui.parseHex
import com.takohelp.takologs.ui.semi
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.json.JSONObject

// ---------------------------------------------------------------- Liste

@Composable
fun SubstancesScreen(nav: NavHostController, outer: PaddingValues) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val settings by app.prefs.settings.collectAsState()
    val favorites by app.prefs.favorites.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    var favOnly by rememberSaveable { mutableStateOf(false) }
    var customOnly by rememberSaveable { mutableStateOf(false) }
    var shown by rememberSaveable { mutableIntStateOf(60) }
    val hidden = settings.more.hiddenCategories
    val results = remember(query, cat, favOnly, customOnly, hidden, favorites, app.catalog.custom) {
        app.catalog.search(query, cat, Int.MAX_VALUE).filter { (cat != null || it.category !in hidden) && (!favOnly || it.slug in favorites) && (!customOnly || it.isCustom) }
    }
    TakoPage(null, spacing = 10.dp) {
        item { SectionHeader(tk("substances.kicker"), tk("substances.title"), tk("substances.subtitle"), sf("flask.fill")) }
        item { GlassField(query, { query = it; shown = 60 }, tk("substances.searchPh"), radius = 22.dp, horizontal = 14.dp, vertical = 13.dp) }
        item {
            FilledTonalButton({ nav.navigate("custom?id=&name=${Uri.encode(query.trim())}") }, Modifier.fillMaxWidth()) {
                Icon(sf("plus.circle.fill"), null, Modifier.size(19.dp)); Text("  " + tl("Créer une substance personnalisée", "Create a custom substance"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        item {
            EdgeRow(spacing = 8.dp) {
                TakoChip(tk("common.all"), cat == null && !favOnly) { cat = null; favOnly = false; shown = 60 }
                TakoChip("★", favOnly, onClick = { favOnly = !favOnly })
                TakoChip(tl("🧪 Perso", "🧪 Custom"), customOnly, onClick = { customOnly = !customOnly })
                Catalog.categoryOrder.forEach { k ->
                    TakoChip("${app.catalog.categoryEmoji(k)} ${app.catalog.categoryLabel(k)}", cat == k, parseHex(app.catalog.categoryColor(k))) { cat = if (cat == k) null else k; shown = 60 }
                }
            }
        }
        item { Text(tk("common.results", "n" to results.size, n = results.size), style = t.bodySmall, color = p.secondary) }
        if (!app.catalog.isLoaded) item { Box(Modifier.fillMaxWidth().padding(30.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), p.accent, 3.dp) } }
        items(results.take(shown), key = { it.slug }) { s -> SubstanceRow(s) { nav.navigate("substance/${s.slug}") } }
        if (results.size > shown) item { FilledTonalButton({ shown += 80 }, Modifier.fillMaxWidth()) { Text(tk("substances.more", "n" to results.size - shown)) } }
    }
}

// ---------------------------------------------------------------- Fiche

@Composable
fun SubstanceScreen(nav: NavHostController, slug: String) {
    val app = TakoApp.instance
    val s = app.catalog.substance(slug)
    if (s == null) {
        TakoPage({ nav.popBackStack() }) { item { EmptyState(sf("questionmark.circle"), tk("substance.notFound")) } }
        return
    }
    val settings by app.prefs.settings.collectAsState()
    val still = LocalReduceMotion.current
    val family = categoryTint(s.category)
    val base = LocalPalette.current
    Visit(TrophyEvent.CARD_READ)
    // Toute la fiche prend la couleur de la famille : icônes, boutons et courbe.
    CompositionLocalProvider(LocalPalette provides if (settings.more.substanceTint) base.copy(accent = family) else base) {
        Page(nav, s, family, settings.more.substanceTint, !still, settings.more.receptorAnimations, settings.more.substanceAnimations && !still)
    }
    if ((s.harmPhysical >= 80 || app.catalog.isUltraPotent(s.name)) && settings.more.dangerFlash && !still) DangerPulse()
}

@Composable
private fun Page(nav: NavHostController, s: Substance, family: Color, tinted: Boolean, animated: Boolean, receptors: Boolean, floats: Boolean) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val favorites by app.prefs.favorites.collectAsState()
    val nicknames by app.prefs.nicknames.collectAsState()
    val emojis by app.prefs.emojis.collectAsState()
    val profile by app.prefs.profile.collectAsState()
    val color = substanceColor(s)
    val name = remember(nicknames, s) { app.prefs.displayName(s.name, s) }
    val emoji = remember(emojis, s) { app.prefs.emoji(s, s.name) }
    val lang = if (L10n.isFrench) "fr" else "en"
    val texts = remember(s.slug) { Content.subjective.optJSONObject(s.slug)?.let { it.optJSONObject(lang) ?: it.optJSONObject("fr") } }
    val mech = remember(s.slug) { Content.mechanism.optJSONObject(s.slug) }
    fun paragraphs(o: JSONObject?): List<String> = o?.let { (it.optJSONArray(lang) ?: it.optJSONArray("fr")).strings().ifEmpty { listOfNotNull(it.str(lang) ?: it.str("fr")) } }.orEmpty().filter { it.isNotBlank() }
    val star = s.slug in favorites
    TakoScreen("", { nav.popBackStack() }, actions = {
        IconButton({ app.prefs.toggleFavorite(s.slug) }) { Icon(sf(if (star) "star.fill" else "star"), tl("Favori", "Favourite"), tint = if (star) p.warn else p.foreground) }
        IconButton({ nav.navigate(if (s.isCustom) "custom?id=${s.slug.removePrefix("custom-")}&name=" else "substylesheet/${s.slug}") }) {
            Icon(sf(if (s.isCustom) "slider.horizontal.3" else "paintbrush.pointed.fill"), if (s.isCustom) tl("Modifier la substance", "Edit substance") else tk("substance.personnaliser"))
        }
        IconButton({ nav.navigate("share/substance/${s.slug}") }) { Icon(sf("square.and.arrow.up"), tl("Partager", "Share")) }
    }) { m ->
        if (tinted) MoleculeSkeleton(s, family, animated, Modifier.fillMaxWidth().height(420.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding()))
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        FloatingBadge(emoji, color, s.category, floats)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(name, style = t.headlineLarge, color = p.foreground, maxLines = 2, autoSize = TextAutoSize.StepBased(18.sp, t.headlineLarge.fontSize, 1.sp))
                            Text(s.displayClass, style = t.bodyMedium, color = p.secondary)
                        }
                        SubstanceMolecule(s.slug, !animated)
                    }
                    if (s.displayAliases.isNotEmpty()) Text(tk("substance.aka", "names" to s.displayAliases.take(6).joinToString(", ")), style = t.bodySmall, color = p.secondary)
                    ChipFlow {
                        TakoChip("${app.catalog.categoryEmoji(s.category)} ${app.catalog.categoryLabel(s.category)}", color = family)
                        if (s.displayChem.isNotBlank()) TakoChip(s.displayChem)
                    }
                    Button({ nav.navigate("add?exp=${app.journal.recentExperience()?.id ?: ""}&slug=${s.slug}") }, Modifier.fillMaxWidth().height(50.dp)) {
                        Icon(sf("plus.circle.fill"), null, Modifier.size(21.dp)); Text("  " + tk("substance.addToLog"), style = t.titleMedium)
                    }
                }
            }
            Content.recentAlert(s.name)?.let { a -> item { RiskBanner(RiskKind.CAUTION, tk("substance.labWarn"), "${a.expected} → ${a.found}. ${a.summary}") } }
            if (app.catalog.isUltraPotent(s.name)) item { RiskBanner(RiskKind.DANGER, tk("risk.lethalTitle"), tk("risk.lethalBody", "name" to s.name)) }
            items(profile.medicationWarnings(s)) { RiskBanner(RiskKind.DANGER, tl("Selon ton profil", "Based on your profile"), it) }
            profile.toleranceHint(s.category)?.let { item { RiskBanner(RiskKind.INFO, tl("Ta tolérance", "Your tolerance"), it) } }
            (texts?.str("summary") ?: s.displaySummary).takeIf { it.isNotBlank() }?.let { item { TakoCard { Text(it, style = t.bodyLarge, color = p.foreground) } } }
            item { MyStats(nav, s, color) }
            item { Reports(s) }
            if (s.doses.isNotEmpty()) item {
                Section(tk("substance.dosages"), "scalemass.fill") {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        s.doses.forEach { d -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(Route.label(Route.normalize(d.route)), style = t.titleSmall, color = p.foreground); DoseScale(d) } }
                        Text(tk("substance.doseDisclaimer"), style = t.labelMedium, color = p.secondary)
                    }
                }
            }
            item { Section(tk("substance.duration"), "timer") { Durations(s, color) } }
            if (s.displayPositive.size + s.displayNeutral.size + s.displayNegative.size > 0) item {
                Section(tk("substance.effects"), "wand.and.stars") {
                    Chips(tk("effects.good"), s.displayPositive, p.good); Chips(tk("effects.neutral"), s.displayNeutral, p.warn); Chips(tk("effects.bad"), s.displayNegative, p.danger)
                }
            }
            val parts = mech?.optJSONObject("buckets")?.let { b -> listOf("physical" to "phys", "cognitive" to "cog", "visual" to "vis").map { (k, l) -> tk("substance.$l") to paragraphs(b.optJSONObject(k)) } }.orEmpty()
            if (parts.any { it.second.isNotEmpty() }) item {
                Section(tk("substance.effectsSplit"), "square.grid.3x1.below.line.grid.1x2") {
                    parts.forEach { (title, l) -> if (l.isNotEmpty()) Chips(title, l, null) else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(title, style = t.labelLarge.bold, color = p.foreground); Text(tk("substance.bucketEmpty"), style = t.labelMedium, color = p.secondary) } }
                }
            }
            if (s.interactionsDangerous.size + s.interactionsCaution.size > 0) item {
                Section(tk("substance.interactions"), "exclamationmark.triangle.fill") { Chips(tk("substance.dangerous"), s.interactionsDangerous, p.danger); Chips(tk("substance.caution"), s.interactionsCaution, p.warn) }
            }
            item {
                Section(tk("substance.harmRel"), "chart.bar.fill") {
                    HarmRadar(listOf(Triple(s.name, family, listOf(s.harmPhysical, s.harmDependence, s.harmSocial))), Modifier.fillMaxWidth().height(190.dp))
                    Harm(tk("harm.physical"), s.harmPhysical); Harm(tk("harm.dependence"), s.harmDependence); Harm(tk("harm.social"), s.harmSocial); Harm(tk("substance.global"), s.harmAverage, true)
                }
            }
            if (s.neurotransmitters.isNotEmpty()) item {
                Section(tk("substance.neuro"), "brain.head.profile") {
                    val known = Content.neurotransmitters.associateBy { it.id }
                    if (receptors) known[s.neurotransmitters[0]].let { n ->
                        val c = parseHex(n?.color, p.accent); val action = ReceptorAction.of(s.category)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReceptorAnimation(c, action, Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(18.dp)))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(8.dp).background(c, CircleShape)); Text((n?.label ?: s.neurotransmitters[0]) + " · " + action.label, style = t.labelMedium.semi, color = p.foreground)
                            }
                            Text(tl("Schéma simplifié, à but pédagogique.", "Simplified, educational diagram."), style = t.labelSmall, color = p.secondary)
                        }
                    }
                    ChipFlow(6.dp) { s.neurotransmitters.forEach { k -> TakoChip(known[k]?.label ?: k, color = parseHex(known[k]?.color, p.accent), onClick = { nav.navigate("neuro") }) } }
                }
            }
            paragraphs(mech?.optJSONObject("mechanism")).let { l -> if (l.isNotEmpty()) item { Section(tk("substance.mechanism"), "atom", 8) { l.forEach { Text(it, style = t.bodyMedium, color = p.foreground) } } } }
            paragraphs(mech?.optJSONObject("addiction")).let { l -> if (l.isNotEmpty()) item { Section(tk("substance.addiction"), "arrow.triangle.2.circlepath", 8) { l.forEach { Text(it, style = t.bodyMedium, color = p.foreground) } } } }
            paragraphs(mech?.optJSONObject("appearance")).firstOrNull()?.let { item { Section(tk("substance.appearance"), "eye.fill") { Text(it, style = t.bodyMedium, color = p.foreground) } } }
            if (s.displayRisks.isNotEmpty()) item {
                Section(tk("substance.risks"), "shield.lefthalf.filled", 6) { s.displayRisks.forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text("•", style = t.bodyMedium, color = p.foreground); Text(r, style = t.bodyMedium, color = p.foreground) } } }
            }
            listOf("subjective", "pharmacology", "chemistry", "toxicity", "history", "legal").forEach { k -> texts?.str(k)?.takeIf { it.isNotBlank() }?.let { body -> item { Disclosure(tk("substance.$k")) { Text(body, style = t.bodyMedium, color = p.foreground) } } } }
            item { Purity() }
            if (!s.isCustom) item { Wiki(s) }
            item { Text(tk("reduction.disclaimer"), Modifier.padding(horizontal = 6.dp), style = t.labelMedium, color = p.secondary) }
        }
    }
}

/** Carte de la fiche : icône et titre d'accent, puis le contenu. */
@Composable
private fun Section(title: String, icon: String, spacing: Int = 10, content: @Composable ColumnScope.() -> Unit) = TakoCard(spacing = spacing.dp) { CardTitle(title, sf(icon)); content() }

@Composable
private fun Chips(title: String, list: List<String>, color: Color?) {
    if (list.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge.bold, color = color ?: LocalPalette.current.foreground)
        ChipFlow(6.dp) { list.forEach { TakoChip(it, color = color) } }
    }
}

@Composable
private fun Harm(label: String, value: Double, strong: Boolean = false) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row { Text(label, Modifier.weight(1f), style = if (strong) t.titleSmall else t.bodyMedium, color = p.foreground); Text("${value.toInt()}", style = t.titleSmall, color = p.foreground) }
        ProgressBar(value, if (value < 25) p.good else if (value < 50) p.warn else p.danger)
    }
}

/** Échelle de dose d'une voie : segments à l'échelle, du seuil à la dose lourde, puis les valeurs. */
@Composable
fun DoseScale(d: DoseRange) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val top = maxOf(d.heavy * 1.3, d.heavy + 1, 1.0)
    val marks = d.marks
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(p.secondary.copy(alpha = 0.15f))) {
            fun part(v: Double) = (v / top).toFloat()
            if (part(marks[0].second) > 0) Box(Modifier.weight(part(marks[0].second)))
            marks.forEachIndexed { i, (l, from) -> val w = part((marks.getOrNull(i + 1)?.second ?: top) - from); if (w > 0) Box(Modifier.weight(w).fillMaxHeight().background(l.tint)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            marks.forEach { (l, v) ->
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
                    Text(l.text, style = t.labelSmall.bold.copy(fontSize = 10.6.sp), color = l.tint, maxLines = 1)
                    Text(fmtNumber(v), style = t.labelMedium.semi, color = p.foreground, maxLines = 1)
                }
            }
        }
        Text(tk("dose.unit") + " : " + d.unit, style = t.labelSmall, color = p.secondary)
    }
}

@Composable
private fun Durations(s: Substance, color: Color) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val routes = s.pwRoutes
    var route by rememberSaveable(s.slug) { mutableStateOf(PWCurves.phases(s.slug, null, s.doses.firstOrNull()?.let { Route.normalize(it.route) })?.first) }
    if (routes.size > 1) EdgeRow(spacing = 8.dp) {
        routes.forEach { r ->
            val on = r == route
            Text(Route.label(r), Modifier.clip(CircleShape).background(if (on) color else p.foreground.copy(alpha = 0.08f)).clickable { route = r }.padding(horizontal = 12.dp, vertical = 7.dp), style = t.labelMedium.bold, color = if (on) Color.White else p.foreground)
        }
    }
    val phases = route?.let { PWCurves.phases(s.slug, it)?.second }
    DurationCurve(s, color, Modifier.fillMaxWidth().height(90.dp), s.curveFor(route))
    val rows: List<Pair<String, List<Double>>> = if (phases != null) listOfNotNull(
        phases.onset?.let { tl("Délai", "Onset") to it }, phases.comeup?.let { tl("Montée", "Come-up") to it }, phases.peak?.let { tk("substance.peak") to it },
        phases.offset?.let { tl("Descente", "Offset") to it }, phases.total?.let { tk("substance.total") to it }, phases.after?.let { tk("substance.after") to it },
    ) else listOf(tk("substance.onset") to s.onsetMin, tk("substance.peak") to s.peakMin, tk("substance.total") to s.totalMin) + (if (s.afterMin.isNotEmpty()) listOf(tk("substance.after") to s.afterMin) else emptyList())
    rows.chunked(3).forEach { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            line.forEach { (label, v) ->
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(label, style = t.labelMedium, color = p.secondary); Text(fmtRange(v), style = t.titleSmall, color = p.foreground) }
            }
            repeat(3 - line.size) { Box(Modifier.weight(1f)) }
        }
    }
    val source = PWCurves.table[s.slug]?.url
    if (phases != null && source != null) LinkText(tl("Durées ${Route.label(route!!).lowercase()} : ", "${Route.label(route!!)} durations: ") + PWCurves.ATTRIBUTION, "link", source)
    else if (phases == null && !s.isCustom) Text(tl("Durées types de la famille : pas encore de données propres à cette substance.", "Typical durations for this family: no substance-specific data yet."), style = t.labelSmall, color = p.secondary)
    Text(tl("Estimation théorique, pas une mesure dans ton corps.", "Theoretical estimate, not a measurement in your body."), style = t.labelSmall, color = p.secondary)
}

/** Ce que j'ai noté pour cette substance ; rien tant qu'aucune prise n'existe. */
@Composable
private fun MyStats(nav: NavHostController, s: Substance, color: Color) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val db by app.journal.db.collectAsState()
    val mine = remember(db, s) {
        fun same(i: Ingestion) = i.slug == s.slug || app.catalog.find(i.substanceName)?.slug == s.slug
        db.experiences.mapNotNull { e -> e.ingestions.filter(::same).takeIf { it.isNotEmpty() }?.let { e to it } }
    }
    val list = remember(mine) { mine.flatMap { it.second }.sortedBy { it.ingestionTime } }
    if (list.isEmpty()) return
    val zone = ZoneId.systemDefault()
    TakoCard(spacing = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { Icon(sf("chart.bar.xaxis"), null, Modifier.size(19.dp), tint = p.foreground); Text(tl("Mes statistiques", "My stats"), style = t.titleMedium, color = p.foreground) }
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val m = Modifier.weight(1f).fillMaxHeight()
            StatTile("${mine.size}", tl("sessions", "sessions"), m, icon = sf("book.closed.fill"))
            StatTile("${list.size}", tl("prises", "doses"), m, icon = sf("pills.fill"))
            val dosed = list.filter { it.dose != null }
            if (dosed.map { it.doseUnit.lowercase() }.distinct().size == 1) StatTile("${fmtNumber(dosed.sumOf { it.dose!! } / dosed.size)} ${dosed[0].doseUnit}", tl("dose moyenne", "average dose"), m, icon = sf("scalemass.fill"))
        }
        Text(tl("Première fois : ${L10n.longDate(list.first().ingestionTime)} · dernière : ${L10n.longDate(list.last().ingestionTime)}", "First time: ${L10n.longDate(list.first().ingestionTime)} · last: ${L10n.longDate(list.last().ingestionTime)}"), style = t.labelMedium, color = p.secondary)
        val months = List(6) { YearMonth.now().minusMonths(5L - it) }
        val counts = months.map { m -> list.count { YearMonth.from(Instant.ofEpochMilli(it.ingestionTime).atZone(zone)) == m }.toFloat() }
        val short = DateTimeFormatter.ofPattern("MMM", L10n.locale)
        BarChart(counts, months.mapIndexed { i, m -> i to m.format(short) }.toMap(), tl("Prises par mois : ", "Doses per month: ") + months.mapIndexed { i, m -> "${m.format(short)} ${counts[i].toInt()}" }.joinToString(), height = 90.dp, axis = false, color = color)
        mine.sortedByDescending { it.first.experienceDate }.take(4).forEach { (e, _) ->
            Row(Modifier.fillMaxWidth().glassClickable { nav.navigate("session/${e.id}") }.padding(vertical = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(e.title.ifBlank { "Session" }, Modifier.weight(1f), style = t.labelLarge, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(L10n.longDate(e.experienceDate), style = t.labelSmall, color = p.secondary)
                Icon(sf("chevron.right"), null, Modifier.size(15.dp), tint = p.secondary)
            }
        }
        Text(tl("Ces chiffres viennent seulement de ce que tu as noté. Ils ne disent rien d’une dose « sûre ».", "These numbers only come from what you logged. They say nothing about a “safe” dose."), style = t.labelSmall, color = p.secondary)
    }
}

@Composable
private fun Reports(s: Substance) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val list = remember(s) { val names = listOfNotNull(s.name, s.en?.str("name")).map { norm(it) }; Content.reports.filter { it.slug == s.slug || norm(it.substance) in names }.sortedByDescending { it.year ?: 0 } }
    if (list.isEmpty()) return
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    TakoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(sf("text.book.closed.fill"), null, Modifier.size(19.dp), tint = p.foreground); Text(tl("Récits d’expériences (${list.size})", "Experience reports (${list.size})"), style = t.titleMedium, color = p.foreground)
        }
        list.take(5).forEach { r ->
            Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(r.title, style = t.titleSmall, color = p.foreground)
                Text(listOfNotNull(r.source, r.year?.toString(), r.author).joinToString(" · "), style = t.labelMedium, color = p.secondary)
                (r.body ?: r.excerpt)?.takeIf { it.isNotBlank() }?.let { Text(it, Modifier.clickable { open = if (open == r.id) null else r.id }, style = t.bodySmall, color = p.foreground, maxLines = if (open == r.id) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis) }
                r.url?.let { LinkText("Source", "arrow.up.right.square", it) }
            }
        }
        Text(tl("Le vécu d’une autre personne ne prédit pas le tien (dose, produit, contexte et corps différents).", "Someone else’s experience doesn’t predict yours (different dose, product, setting and body)."), style = t.labelSmall, color = p.secondary)
    }
}

@Composable
private fun Purity() {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var mass by rememberSaveable { mutableStateOf("250") }
    var pct by rememberSaveable { mutableStateOf("65") }
    Section(tk("substance.purityTitle"), "percent") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable fun field(label: String, v: String, set: (String) -> Unit) = Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, style = t.labelMedium, color = p.secondary)
                OutlinedTextField(v, set, Modifier.fillMaxWidth().semantics { contentDescription = label }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            field(tk("substance.purityMass"), mass) { mass = it }
            field(tk("substance.purityPct"), pct) { pct = it }
        }
        Text(tk("substance.purityOut", "n" to fmtNumber(Math.round(decimal(mass) * decimal(pct).coerceIn(0.0, 100.0) / 10) / 10.0)), style = t.titleLarge, color = p.foreground)
    }
}

// ---------------------------------------------------------------- PsychonautWiki en direct

@Composable
private fun Wiki(s: Substance) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var card by remember(s.slug) { mutableStateOf<WikiCard?>(null) }
    var failed by remember(s.slug) { mutableStateOf(false) }
    LaunchedEffect(s.slug) { card = PsychonautWiki.fetch(s); failed = card == null }
    Section(tk("pw.live"), "dot.radiowaves.left.and.right", 12) {
        val c = card
        if (c != null) WikiBody(c)
        else if (failed) Text(tk("pw.fail"), style = t.bodySmall, color = p.secondary)
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { CircularProgressIndicator(Modifier.size(18.dp), p.accent, 2.dp); Text(tk("pw.loading"), style = t.bodySmall, color = p.secondary) }
    }
}

private fun span(o: JSONObject?): String { val a = o?.dbl("min") ?: return "–"; val b = o.dbl("max"); return if (b != null && b != a) "${fmtNumber(a)}–${fmtNumber(b)}" else fmtNumber(a) }

@Composable
private fun WikiBody(c: WikiCard) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val o = c.data
    @Composable fun row(k: String, v: String?) { if (!v.isNullOrBlank()) Column { Text(k, style = t.labelMedium.bold, color = p.secondary); Text(v, style = t.bodySmall, color = p.foreground) } }
    if (c.extract.isNotEmpty()) Text(c.extract, style = t.bodyMedium, color = p.foreground, maxLines = 10, overflow = TextOverflow.Ellipsis)
    row(tk("pw.chem"), o.str("systematicName"))
    o.optJSONObject("class")?.let { row(tk("pw.chem"), it.optJSONArray("chemical").strings().joinToString()); row(tk("pw.psycho"), it.optJSONArray("psychoactive").strings().joinToString()) }
    o.optJSONObject("tolerance")?.let { row(tk("pw.full"), it.str("full")); row(tk("pw.half"), it.str("half")); row(tk("pw.zero"), it.str("zero")) }
    row(tk("pw.addiction"), o.str("addictionPotential"))
    row(tk("pw.cross"), o.optJSONArray("crossTolerances").strings().joinToString())
    val ways = o.optJSONArray("roas").mapObjects { it }
    if (ways.isNotEmpty()) {
        Text(tk("pw.roa"), style = t.titleSmall, color = p.accent)
        ways.forEach { r ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(r.optString("name").replaceFirstChar { it.uppercase() }, style = t.titleSmall, color = p.foreground)
                r.optJSONObject("dose")?.let { d ->
                    fun one(k: String) = d.dbl(k)?.let(::fmtNumber) ?: "–"
                    Text("${tk("pw.threshold")} ${one("threshold")} · ${tk("pw.light")} ${span(d.optJSONObject("light"))} · ${tk("pw.common")} ${span(d.optJSONObject("common"))} · ${tk("pw.strong")} ${span(d.optJSONObject("strong"))} · ${tk("pw.heavy")} ${one("heavy")} ${d.str("units") ?: ""}", style = t.labelMedium, color = p.secondary)
                }
                r.optJSONObject("duration")?.let { d ->
                    Text(listOf("onset", "comeup", "peak", "offset", "total").joinToString(" · ") { k -> val x = d.optJSONObject(k); tk("pw.$k") + " " + span(x) + (x?.str("units")?.let { " $it" } ?: "") }, style = t.labelMedium, color = p.secondary)
                }
                r.optJSONObject("bioavailability")?.takeIf { it.dbl("min") != null }?.let { Text("${tk("pw.bio")} ${span(it)} %", style = t.labelMedium, color = p.secondary) }
            }
        }
    }
    fun names(k: String) = o.optJSONArray(k).mapObjects { it.str("name") }
    Chips(tk("pw.dangerous"), names("dangerousInteractions"), p.danger); Chips(tk("pw.unsafe"), names("unsafeInteractions"), p.warn); Chips(tk("pw.uncertain"), names("uncertainInteractions"), p.secondary)
    val images = o.optJSONArray("images").mapObjects { it.str("thumb") ?: it.str("image") }.take(8)
    if (images.isNotEmpty()) EdgeRow(spacing = 8.dp) { images.forEach { Box(Modifier.size(120.dp, 90.dp).clip(RoundedCornerShape(14.dp))) { Picture(it, 90.dp, "🖼️") } } }
    LinkText(tk("pw.wiki"), "safari.fill", o.str("url") ?: ("https://psychonautwiki.org/wiki/" + Uri.encode(o.optString("name").replace(' ', '_'))))
}
