package com.takohelp.takologs.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Experience
import com.takohelp.takologs.core.ISO
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.JournalDB
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.Route
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.curveParams
import com.takohelp.takologs.core.norm
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.BarChart
import com.takohelp.takologs.ui.DonutChart
import com.takohelp.takologs.ui.EmptyState
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.MiniCurve
import com.takohelp.takologs.ui.NumberStepper
import com.takohelp.takologs.ui.ProgressBar
import com.takohelp.takologs.ui.RankChart
import com.takohelp.takologs.ui.StatTile
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.TimeBar
import com.takohelp.takologs.ui.TimelineChart
import com.takohelp.takologs.ui.bold
import com.takohelp.takologs.ui.glassClickable
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.DropdownMenu
import com.takohelp.takologs.ui.kit.DropdownMenuItem
import com.takohelp.takologs.ui.kit.EdgeRow
import com.takohelp.takologs.ui.kit.FilledTonalButton
import com.takohelp.takologs.ui.kit.GlassField
import com.takohelp.takologs.ui.kit.IconButton
import com.takohelp.takologs.ui.kit.LazyColumn
import com.takohelp.takologs.ui.kit.Segmented
import com.takohelp.takologs.ui.kit.sf
import com.takohelp.takologs.ui.semi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

/** Volet affiché dans Logs (journal, statistiques, tolérance, timeline) ; Plus peut en ouvrir un directement. */
internal var logsTab by mutableIntStateOf(0)

private val ZONE: ZoneId get() = ZoneId.systemDefault()
private fun dayOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZONE).toLocalDate()

@Composable
fun LogsScreen(nav: NavHostController, outer: PaddingValues) {
    val app = TakoApp.instance
    val db by app.journal.db.collectAsState()
    var search by rememberSaveable { mutableStateOf("") }
    var favorites by rememberSaveable { mutableStateOf(false) }
    var days by rememberSaveable { mutableIntStateOf(0) }
    var substance by rememberSaveable { mutableStateOf("") }
    var minHours by rememberSaveable { mutableDoubleStateOf(0.0) }
    var list by remember { mutableStateOf<List<Experience>?>(null) }
    LaunchedEffect(db, search, favorites, days, substance, minHours) {
        if (search.isNotEmpty() && list != null) delay(150)
        list = withContext(Dispatchers.Default) { filterSessions(app.journal.experiences, search, favorites, days, substance, minHours) }
    }
    TakoScreen(
        tk("logs.title"), null, large = true,
        actions = { IconButton({ nav.navigate("add?exp=${app.journal.recentExperience()?.id ?: ""}&slug=") }) { Icon(sf("plus"), tl("Ajouter une prise", "Add a dose")) } },
        header = {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Segmented(listOf(tk("logs.tabJournal"), tk("logs.tabStats"), tk("logs.tabTolerance"), tk("logs.tabTimeline")), logsTab) { logsTab = it }
            }
        },
    ) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (logsTab) {
                0 -> {
                    item(key = "takoday") { TakoDayRail(nav) }
                    item(key = "shared") { LogsSharedSessions(nav) }
                    item(key = "header") { JournalHeader(db) }
                    item(key = "search") { GlassField(search, { search = it }, tk("logs.searchPh"), icon = sf("line.3.horizontal.decrease"), radius = 20.dp, horizontal = 12.dp, vertical = 12.dp) }
                    item(key = "filters") {
                        Filters(db, favorites, days, substance, minHours, { favorites = it }, { days = it }, { substance = it }, { minHours = it }) {
                            val e = app.journal.newSession(tl("Session du ", "Session of ") + L10n.longDate(System.currentTimeMillis()))
                            nav.navigate("session/${e.id}")
                        }
                    }
                    sessions(list, nav)
                }
                1 -> item(key = "stats") { StatsPanel(nav) }
                2 -> item(key = "tolerance") { TolerancePanel() }
                else -> item(key = "timeline") { TimelinePanel() }
            }
        }
    }
}

private fun filterSessions(all: List<Experience>, search: String, favorites: Boolean, days: Int, substance: String, minHours: Double): List<Experience> {
    val q = norm(search); val now = System.currentTimeMillis()
    return all.filter { e ->
        (!favorites || e.favorite) && (days == 0 || now - e.lastActivity <= days * 86_400_000L) &&
            (substance.isEmpty() || e.ingestions.any { norm(it.substanceName) == norm(substance) }) &&
            (minHours == 0.0 || (curveRange(e)?.let { (it.second - it.first) >= minHours * 3_600_000 } ?: false)) &&
            (q.isEmpty() || norm(e.title).contains(q) || norm(e.notes).contains(q) || norm(e.location).contains(q) || e.timedNotes.any { norm(it.text).contains(q) } ||
                e.ingestions.any { norm(it.substanceName).contains(q) || norm(nameOf(it)).contains(q) || norm(it.notes).contains(q) })
    }
}

private fun LazyListScope.sessions(list: List<Experience>?, nav: NavHostController) {
    if (list == null) return
    if (list.isEmpty()) item(key = "empty") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            EmptyState(sf("book.closed"), tk("logs.empty"))
            Button({ nav.navigate("add?exp=&slug=") }, Modifier.fillMaxWidth()) { Text(tk("logs.createFirst")) }
        }
    }
    items(list, key = { it.id }) { e -> SessionRow(e, Modifier.animateItem()) { nav.navigate("session/${e.id}") } }
}

/** Une session dans la liste ; appui long pour la mettre en favori ou la supprimer. */
@Composable
fun SessionRow(e: Experience, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var menu by remember { mutableStateOf(false) }
    val range = remember(e) { curveRange(e) }
    val totals = remember(e) { totalsOf(e) }
    Box(modifier) {
        TakoCard(onClick = onClick, onLongClick = { menu = true }, padding = 14.dp, radius = 22.dp, spacing = 8.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (e.favorite) Icon(sf("star.fill"), tl("Favori", "Favourite"), Modifier.size(14.dp), tint = p.warn)
                Text(e.title.ifBlank { tl("Session sans titre", "Untitled session") }, Modifier.weight(1f), style = t.titleMedium, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                e.feeling?.let { Text("★".repeat(it.coerceIn(0, 5)), style = t.labelMedium, color = p.warn) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(L10n.longDate(e.experienceDate) + (range?.let { " · " + durationText(it.second - it.first) } ?: ""), style = t.labelMedium, color = p.secondary, maxLines = 1)
                if (e.location.isNotBlank()) {
                    Icon(sf("mappin"), null, Modifier.size(12.dp), tint = p.secondary)
                    Text(e.location, style = t.labelMedium, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            range?.let { (from, to) -> MiniCurve(remember(e, p) { seriesFor(e, p) }, from, to, System.currentTimeMillis().takeIf { it in from..to }, Modifier.fillMaxWidth().height(44.dp), samples = 40) }
            if (totals.isNotEmpty()) Text(
                totals.take(6).joinToString("  ·  ") { "${emojiOf(it.first)} ${nameOf(it.first)} ${it.text}" } + if (totals.size > 6) "  +${totals.size - 6}" else "",
                style = t.labelLarge, color = p.foreground.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text(if (e.favorite) tl("Retirer des favoris", "Remove from favorites") else tl("Ajouter aux favoris", "Add to favorites")) },
                { menu = false; app.journal.experience(e.id)?.let { app.journal.upsert(it.copy(favorite = !it.favorite)) } }, leadingIcon = { Icon(sf(if (e.favorite) "star.slash" else "star"), null) })
            DropdownMenuItem({ Text(tk("common.delete"), color = p.danger) }, { menu = false; app.journal.deleteExperience(e.id) }, leadingIcon = { Icon(sf("trash"), null, tint = p.danger) })
        }
    }
}

/** Chiffres et activité des quatorze derniers jours. */
@Composable
private fun JournalHeader(db: JournalDB) {
    val p = LocalPalette.current
    val today = LocalDate.now()
    val ings = remember(db) { db.experiences.flatMap { it.ingestions } }
    val activity = remember(ings, today) {
        val n = FloatArray(14); ings.forEach { i -> val d = 13 - ChronoUnit.DAYS.between(dayOf(i.ingestionTime), today).toInt(); if (d in 0..13) n[d]++ }; n.toList()
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${ings.size}", tk("logs.entries"), Modifier.weight(1f), icon = sf("pills.fill"))
            StatTile("${ings.distinctBy { norm(it.substanceName) }.size}", tk("logs.unique"), Modifier.weight(1f), icon = sf("flask.fill"))
            StatTile("${db.experiences.size}", tk("logs.experiences"), Modifier.weight(1f), icon = sf("book.closed.fill"))
        }
        if (activity.any { it > 0 }) TakoCard(padding = 14.dp, spacing = 6.dp) {
            Text(tk("logs.activity14"), style = MaterialTheme.typography.labelLarge.bold, color = p.secondary)
            val f = DateTimeFormatter.ofPattern(tl("d MMM", "MMM d"), L10n.locale)
            BarChart(activity, listOf(0, 4, 8, 12).associateWith { today.minusDays(13L - it).format(f) }, tk("logs.activity14") + " : " + activity.joinToString { "${it.toInt()}" }, height = 90.dp, axis = false)
        }
    }
}

@Composable
private fun Filters(
    db: JournalDB, favorites: Boolean, days: Int, substance: String, minHours: Double,
    onFavorites: (Boolean) -> Unit, onDays: (Int) -> Unit, onSubstance: (String) -> Unit, onHours: (Double) -> Unit, onNew: () -> Unit,
) {
    val p = LocalPalette.current
    val names = remember(db) { db.experiences.flatMap { it.ingestions }.distinctBy { it.substanceName }.sortedBy { norm(it.substanceName) } }
    EdgeRow(spacing = 8.dp) {
        TakoChip(tl("Nouvelle session", "New session"), true, icon = sf("plus"), onClick = onNew)
        TakoChip(tl("Favoris", "Favorites"), favorites, icon = sf("star.fill")) { onFavorites(!favorites) }
        MenuChip(if (days == 0) "Date" else tl("$days j", "$days d"), sf("calendar"), days > 0,
            listOf(0 to tl("Toutes les dates", "All dates"), 7 to tl("7 derniers jours", "Last 7 days"), 30 to tl("30 derniers jours", "Last 30 days"), 90 to tl("3 derniers mois", "Last 3 months"), 365 to tl("12 derniers mois", "Last 12 months")), days, onDays)
        MenuChip(names.firstOrNull { it.substanceName == substance }?.let(::nameOf) ?: "Substance", sf("flask"), substance.isNotEmpty(),
            listOf("" to tl("Toutes les substances", "All substances")) + names.map { it.substanceName to "${emojiOf(it)} ${nameOf(it)}" }, substance, onSubstance)
        MenuChip(if (minHours == 0.0) tl("Durée", "Duration") else "> ${minHours.toInt()} h", sf("timer"), minHours > 0,
            listOf(0.0 to tl("Toutes les durées", "Any duration"), 2.0 to tl("Plus de 2 h", "Over 2 h"), 6.0 to tl("Plus de 6 h", "Over 6 h"), 12.0 to tl("Plus de 12 h", "Over 12 h")), minHours, onHours)
        if (favorites || days > 0 || substance.isNotEmpty() || minHours > 0)
            Icon(sf("xmark.circle.fill"), tl("Effacer les filtres", "Clear filters"), Modifier.glassClickable { onFavorites(false); onDays(0); onSubstance(""); onHours(0.0) }.size(24.dp), tint = p.secondary)
    }
}

/** Puce qui ouvre un menu de choix. */
@Composable
fun <T> MenuChip(text: String, icon: ImageVector?, on: Boolean, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TakoChip(text, on, icon = icon) { open = true }
        DropdownMenu(open, { open = false }) {
            options.forEach { (v, label) -> DropdownMenuItem({ Text(label) }, { open = false; onSelect(v) }, trailingIcon = { if (v == selected) Icon(sf("checkmark"), tl("Choisi", "Selected"), Modifier.size(18.dp)) }) }
        }
    }
}

// ---------------------------------------------------------------- Sessions partagées

@Composable
private fun LogsSharedSessions(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val list by app.shared.sessions.collectAsState()
    val signedIn = app.socialApi.isSignedIn
    var open by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(signedIn) { if (signedIn) runCatching { app.shared.refresh() } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.weight(1f).glassClickable(scale = 1f) { open = !open }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Icon(sf("person.2.fill"), null, Modifier.size(20.dp), tint = p.foreground)
                Text(tl("Sessions partagées", "Shared sessions"), style = t.titleMedium, color = p.foreground, maxLines = 1)
                if (list.isNotEmpty()) Text("${list.size}", Modifier.clip(CircleShape).background(p.accent.copy(alpha = 0.2f)).padding(horizontal = 7.dp, vertical = 2.dp), style = t.labelMedium.bold, color = p.foreground)
                Icon(sf(if (open) "chevron.up" else "chevron.down"), null, Modifier.size(16.dp), tint = p.secondary)
            }
            FilledTonalButton({ nav.navigate("sharedhub?code=") }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                Icon(sf("plus"), null, Modifier.size(14.dp)); Text(" " + if (signedIn) tl("Rejoindre / créer", "Join / create") else tl("Se connecter", "Sign in"), style = t.labelMedium.bold)
            }
        }
        AnimatedVisibility(open) {
            if (!signedIn) Text(tl("Connecte-toi pour suivre une session à plusieurs avec tes proches.", "Sign in to follow a session together with friends."), style = t.bodySmall, color = p.secondary)
            else if (list.isEmpty()) Text(tl("Aucune session partagée. Ouvre une session puis touche l’icône à deux personnes, ou rejoins celle d’un proche avec son code.", "No shared session. Open a session and tap the two-people icon, or join a friend’s with their code."), style = t.bodySmall, color = p.secondary)
            else EdgeRow {
                list.forEach { s ->
                    TakoCard(Modifier.width(194.dp), radius = 20.dp, padding = 12.dp, spacing = 4.dp, onClick = { nav.navigate("shared/${Uri.encode(s.code)}") }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(sf(if (s.owner) "star.circle.fill" else "person.2.circle.fill"), null, Modifier.size(20.dp), tint = p.accent)
                            if (s.active) Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF34C759)))
                        }
                        Text(s.title.ifEmpty { s.code }, style = t.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.members.joinToString().ifEmpty { s.code }, style = t.labelMedium, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Statistiques

@Composable
fun StatsPanel(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val db by app.journal.db.collectAsState()
    var span by rememberSaveable { mutableIntStateOf(30) }
    var substance by rememberSaveable { mutableStateOf("") }
    var route by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { app.trophies.event(TrophyEvent.STATS) }
    val all = remember(db) { app.journal.allIngestions }
    val data = remember(all, span, substance, route) {
        val from = if (span == 0) 0L else System.currentTimeMillis() - span * 86_400_000L
        all.filter { it.ingestionTime >= from && (substance.isEmpty() || it.substanceName == substance) && (route.isEmpty() || it.route == route) }
    }
    val byDay = remember(data) { data.groupingBy { dayOf(it.ingestionTime) }.eachCount() }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FilledTonalButton({ nav.navigate("report") }, Modifier.fillMaxWidth()) { Icon(sf("stethoscope"), null, Modifier.size(18.dp)); Text(" " + tl("Rapport pour un médecin (PDF)", "Report for a doctor (PDF)")) }
        EdgeRow(spacing = 8.dp) {
            listOf(7 to "stats.span7", 30 to "stats.span30", 90 to "stats.span90", 180 to "stats.span6m", 365 to "stats.span1y", 0 to "stats.spanAll").forEach { (d, k) -> TakoChip(tk(k), span == d) { span = d } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val names = remember(all) { all.map { it.substanceName }.distinct().sorted() }
            MenuChip(substance.ifEmpty { tk("stats.allSubstances") }, sf("chevron.up.chevron.down"), substance.isNotEmpty(), listOf("" to tk("stats.allSubstances")) + names.map { it to it }, substance) { substance = it }
            MenuChip(if (route.isEmpty()) tk("stats.allRoutes") else Route.label(route), sf("chevron.up.chevron.down"), route.isNotEmpty(), listOf("" to tk("stats.allRoutes")) + Route.all.map { it to Route.label(it) }, route) { route = it }
        }
        if (data.isEmpty()) { EmptyState(sf("chart.bar"), tk("stats.empty")); return@Column }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${data.size}", tk("stats.ingestions"), Modifier.weight(1f))
            StatTile("${byDay.size}", tk("stats.daysActive"), Modifier.weight(1f))
            StatTile(String.format(L10n.locale, "%.1f", data.size.toDouble() / byDay.size), tk("stats.avgPerDay"), Modifier.weight(1f))
        }
        TrendsCard(all, span)
        ChartCard(tk("stats.overTime")) {
            val first = byDay.keys.min(); val n = (ChronoUnit.DAYS.between(first, LocalDate.now()).toInt() + 1).coerceAtLeast(1)
            // Au-delà d'une centaine de jours, une barre par semaine ou par mois reste lisible.
            val per = if (n > 400) 30 else if (n > 100) 7 else 1
            val bins = FloatArray((n + per - 1) / per); byDay.forEach { (d, c) -> bins[ChronoUnit.DAYS.between(first, d).toInt() / per] += c.toFloat() }
            val f = DateTimeFormatter.ofPattern(tl("d MMM", "MMM d"), L10n.locale); val every = (bins.size / 4).coerceAtLeast(1)
            BarChart(bins.toList(), bins.indices.filter { it % every == 0 }.take(4).associateWith { first.plusDays(it.toLong() * per).format(f) }, tk("stats.overTime"), height = 140.dp, radius = 3.dp)
        }
        ChartCard(tk("stats.ranking")) { RankChart(data.groupingBy { it.substanceName }.eachCount().entries.sortedByDescending { it.value }.take(8).map { it.key to it.value }) }
        ChartCard(tk("stats.weekday")) {
            val n = FloatArray(7); data.forEach { n[dayOf(it.ingestionTime).dayOfWeek.value - 1]++ }
            BarChart(n.toList(), (0..6).associateWith { DayOfWeek.of(it + 1).getDisplayName(TextStyle.SHORT, L10n.locale) }, tk("stats.weekday"))
        }
        ChartCard(tk("stats.hour")) {
            val n = FloatArray(24); data.forEach { n[Instant.ofEpochMilli(it.ingestionTime).atZone(ZONE).hour]++ }
            BarChart(n.toList(), listOf(0, 5, 10, 15, 20).associateWith { "$it" }, tk("stats.hour"), radius = 1.dp)
        }
        ChartCard(tk("stats.routes")) { DonutChart(data.groupingBy { Route.label(it.route) }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }) }
        ChartCard(tk("stats.heatmap")) { Heatmap(byDay) }
    }
}

@Composable
private fun ChartCard(title: String, content: @Composable () -> Unit) =
    TakoCard(padding = 14.dp, spacing = 8.dp) { Text(title, style = MaterialTheme.typography.titleSmall, color = LocalPalette.current.foreground); content() }

/** Calendrier des seize dernières semaines. */
@Composable
private fun Heatmap(byDay: Map<LocalDate, Int>) {
    val p = LocalPalette.current
    val start = LocalDate.now().minusDays(16 * 7 - 1L)
    val max = byDay.values.maxOrNull() ?: 1
    val label = tk("stats.heatmap")
    Row(Modifier.semantics { contentDescription = label }, Arrangement.spacedBy(3.dp)) {
        for (w in 0 until 16) Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            for (d in 0 until 7) {
                val n = byDay[start.plusDays(w * 7L + d)] ?: 0
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(3.dp)).background(if (n == 0) p.secondary.copy(alpha = 0.14f) else p.accent.copy(alpha = 0.25f + 0.75f * n / max)))
            }
        }
    }
}

private class Trend(val name: String, val count: Int, val previous: Int, val without: Int, val longest: Int) { val change: Double? get() = if (previous == 0) null else (count - previous).toDouble() / previous }

/** Tendances : jours sans prise, plus et moins utilisées, évolution. `span` 0 = 90 jours. */
@Composable
private fun TrendsCard(all: List<Ingestion>, span: Int) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val days = if (span == 0) 90 else span
    val today = LocalDate.now()
    val from = today.minusDays(days - 1L)
    val rows = remember(all, days, today) {
        all.groupBy { it.substanceName }.mapNotNull { (name, l) ->
            val dates = l.map { dayOf(it.ingestionTime) }
            val used = dates.filter { it in from..today }
            val last = dates.max(); val without = ChronoUnit.DAYS.between(last, today).toInt().coerceAtLeast(0)
            if (used.isEmpty() && without > 365) return@mapNotNull null
            var cursor = from; var longest = 0
            (used.distinct().sorted() + today.plusDays(1)).forEach { d -> longest = maxOf(longest, ChronoUnit.DAYS.between(cursor, d).toInt()); cursor = d.plusDays(1) }
            Trend(name, used.size, dates.count { it >= from.minusDays(days.toLong()) && it < from }, without, if (used.isEmpty()) days else longest)
        }
    }
    val active = remember(all, days, today) { all.map { dayOf(it.ingestionTime) }.filter { it in from..today }.toSet() }
    val streak = generateSequence(today) { it.minusDays(1) }.takeWhile { it !in active && it >= from }.count()
    val used = rows.filter { it.count > 0 }.sortedByDescending { it.count }
    val green = Color(0xFF34C759)
    fun emoji(n: String) = app.prefs.emoji(app.catalog.find(n), n)
    TakoCard(padding = 14.dp, spacing = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(sf("chart.line.uptrend.xyaxis"), null, Modifier.size(20.dp), tint = p.foreground)
            Text(tl("Tendances", "Trends"), Modifier.weight(1f), style = t.titleMedium, color = p.foreground)
            Text(tl("$days derniers jours", "last $days days"), style = t.labelMedium, color = p.secondary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable fun tile(v: Int, label: String, icon: ImageVector, c: Color) = Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(c.copy(alpha = 0.1f)).padding(12.dp), Arrangement.spacedBy(4.dp)) {
                Icon(icon, null, Modifier.size(18.dp), tint = c); Text("$v", style = t.headlineMedium, color = p.foreground); Text(label, style = t.labelMedium, color = p.secondary)
            }
            tile(days - active.size, tl("jours sans aucune prise", "days with no dose"), sf("leaf.fill"), green)
            tile(streak, tl("jours sans prise d’affilée", "dose-free days in a row"), sf("flame.fill"), Color(0xFFFF9500))
        }
        @Composable fun head(s: String) = Text(s, style = t.labelLarge.bold, color = p.secondary)
        @Composable fun top(title: String, l: List<Trend>) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            head(title)
            val max = l.maxOf { it.count }
            l.forEach { x ->
                Row(Modifier.height(22.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text(emoji(x.name), style = t.bodyMedium)
                    Text(x.name, Modifier.widthIn(max = 150.dp), style = t.bodyMedium.semi, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth((x.count / max.toFloat()).coerceAtLeast(0.05f)).height(8.dp).clip(CircleShape).background(app.catalog.find(x.name)?.let { categoryTint(it.category) } ?: p.accent)) }
                    Text("${x.count}×", style = t.labelMedium.bold, color = p.foreground)
                }
            }
        }
        if (used.isNotEmpty()) top(tl("Les plus utilisées", "Most used"), used.take(3))
        if (used.size > 3) top(tl("Les moins utilisées", "Least used"), used.takeLast(3).reversed())
        val rising = used.filter { (it.change ?: 0.0) >= 0.25 && it.count >= 3 }.take(3); val falling = rows.filter { it.previous >= 2 && it.count <= it.previous * 0.75 }.take(3)
        if (rising.isNotEmpty() || falling.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            head(tl("Évolution vs période précédente", "Change vs previous period"))
            (rising.map { it to true } + falling.map { it to false }).forEach { (x, up) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(sf(if (up) "arrow.up.right" else "arrow.down.right"), if (up) tl("En hausse", "Rising") else tl("En baisse", "Falling"), Modifier.size(18.dp), tint = if (up) p.danger else green)
                    Text(x.name, Modifier.weight(1f), style = t.bodyMedium.semi, color = p.foreground); Text("${x.previous} → ${x.count}", style = t.labelMedium.bold, color = p.secondary)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            head(tl("Jours sans…", "Days without…"))
            rows.sortedByDescending { it.without }.take(6).forEach { x ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${emoji(x.name)} ${x.name}", Modifier.weight(1f), style = t.bodyMedium.semi, color = p.foreground)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(if (x.without == 0) tl("aujourd’hui", "today") else tl("${x.without} j sans", "${x.without} d without"), style = t.titleSmall, color = if (x.without >= 7) p.good else p.foreground)
                        Text(tl("plus longue pause : ${x.longest} j", "longest break: ${x.longest} d"), style = t.labelSmall, color = p.secondary)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Tolérance

@Composable
fun TolerancePanel() {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val db by app.journal.db.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tk("logs.toleranceHint"), style = t.bodySmall, color = p.secondary)
        Text(tl("Ces délais sont des repères généraux par substance, pas une mesure de ta tolérance réelle. Ils ne disent jamais qu’une dose plus forte est sûre : après une pause, reprends plus bas, pas plus haut.",
            "These delays are general per-substance guides, not a measure of your actual tolerance. They never mean a higher dose is safe: after a break, restart lower, not higher."), style = t.labelMedium, color = p.secondary)
        if (db.tolerance.isEmpty()) EmptyState(sf("hourglass"), tk("logs.noTolerance"))
        db.tolerance.sortedByDescending { it.lastTakenDate }.forEach { e ->
            val last = ISO.dayDate(e.lastTakenDate) ?: System.currentTimeMillis()
            val elapsed = ChronoUnit.DAYS.between(dayOf(last), LocalDate.now()).toInt().coerceAtLeast(0)
            val left = (e.resetDays - elapsed).coerceAtLeast(0)
            val c = if (left == 0) p.good else p.warn
            TakoCard(padding = 14.dp, spacing = 8.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(e.substanceName, Modifier.weight(1f), style = t.titleMedium, color = p.foreground)
                    Text(if (left == 0) tk("logs.tolReset") else tk("logs.tolActive", "n" to left), style = t.labelMedium.bold, color = c, textAlign = TextAlign.End)
                }
                Text(tk("logs.lastTaken", "date" to L10n.longDate(last)), style = t.labelMedium, color = p.secondary)
                ProgressBar(elapsed * 100.0 / e.resetDays.coerceAtLeast(1), c)
                NumberStepper(tk("logs.resetDays"), e.resetDays.toDouble(), 1.0, 1.0, 120.0) { app.journal.setResetDays(e.id, it.toInt()) }
            }
        }
    }
}

// ---------------------------------------------------------------- Timeline

@Composable
fun TimelinePanel() {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val db by app.journal.db.collectAsState()
    var day by remember { mutableStateOf<LocalDate?>(null) }
    val all = remember(db) { app.journal.allIngestions.sortedByDescending { it.ingestionTime } }
    val days = remember(all) { all.map { dayOf(it.ingestionTime) }.distinct().take(30) }
    val bars = remember(all, day, p) {
        val since = System.currentTimeMillis() - 3 * 86_400_000L
        all.filter { if (day == null) it.ingestionTime >= since else dayOf(it.ingestionTime) == day }.reversed()
            .map { i -> TimeBar(nameOf(i), i.ingestionTime, i.ingestionTime + (i.curveParams(substanceOf(i)).total * 60_000).toLong(), colorOf(i, p)) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tk("timeline.subtitle"), style = t.bodySmall, color = p.secondary)
        EdgeRow(spacing = 8.dp) {
            TakoChip(tk("timeline.allDays"), day == null) { day = null }
            val f = DateTimeFormatter.ofPattern(tl("d MMM", "MMM d"), L10n.locale)
            days.forEach { d -> TakoChip(d.format(f), day == d) { day = d } }
        }
        if (bars.isEmpty()) EmptyState(sf("chart.bar.xaxis"), tk("timeline.empty"))
        else {
            val wide = bars.maxOf { it.end } - bars.minOf { it.start } > 36 * 3_600_000L
            TakoCard(padding = 14.dp) { TimelineChart(bars, { if (wide) L10n.shortDate(it) else L10n.time(it) }) }
            Text(tk("timeline.barsHint"), style = t.labelMedium, color = p.secondary)
        }
    }
}
