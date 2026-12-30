package com.takohelp.takologs.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Content
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.CurveParams
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.Receptor
import com.takohelp.takologs.core.Route
import com.takohelp.takologs.core.Substance
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.fmtDuration
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.norm
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.CurveSeries
import com.takohelp.takologs.ui.EmptyState
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.LocalReduceMotion
import com.takohelp.takologs.ui.MiniCurve
import com.takohelp.takologs.ui.ProgressBar
import com.takohelp.takologs.ui.RiskBanner
import com.takohelp.takologs.ui.RiskKind
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoIcons
import com.takohelp.takologs.ui.TakoPage
import com.takohelp.takologs.ui.bold
import com.takohelp.takologs.ui.controlSurface
import com.takohelp.takologs.ui.glassClickable
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.FilledTonalButton
import com.takohelp.takologs.ui.kit.GlassField
import com.takohelp.takologs.ui.kit.sf
import com.takohelp.takologs.ui.parseHex
import kotlin.math.min
import kotlin.math.sin

// Pages « Savoir » de l'app iPhone : comparateur, effets, neurotransmetteurs, histoire, alertes, nouveautés, récits, notes.

/** Compte l'ouverture d'une page pour les trophées. */
@Composable
fun Visit(e: TrophyEvent) = LaunchedEffect(e) { TakoApp.instance.trophies.event(e) }

@Composable
internal fun Bullet(text: String, mark: String = "•", color: Color = LocalPalette.current.foreground) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(mark, style = MaterialTheme.typography.bodySmall, color = color); Text(text, style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.foreground)
}

/** « 30–60 min », « 1 h–3 h ». */
fun fmtRange(l: List<Double>): String = when {
    l.isEmpty() -> "—"
    l.size == 1 || l[0] == l[1] -> fmtDuration(l[0])
    else -> fmtDuration(l[0]) + " – " + fmtDuration(l[1])
}

@Composable
internal fun LinkText(text: String, icon: String, url: String) {
    val ctx = LocalContext.current
    val p = LocalPalette.current
    Row(Modifier.glassClickable { openLink(ctx, url) }.padding(vertical = 4.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
        Icon(sf(icon), null, Modifier.size(15.dp), tint = p.accent)
        Text(text, style = MaterialTheme.typography.labelMedium.bold, color = p.accent)
    }
}

// ---------------------------------------------------------------- Comparateur

@Composable
fun CompareScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var slugs by rememberSaveable { mutableStateOf(listOf<String>()) }
    val chosen = remember(slugs) { slugs.mapNotNull { app.catalog.substance(it) } }
    // La substance choisie revient par la page de sélection.
    val back = nav.currentBackStackEntry?.savedStateHandle
    val picked by (back?.getStateFlow("picked", "") ?: return).collectAsState()
    LaunchedEffect(picked) { if (picked.isNotEmpty()) { if (picked !in slugs) slugs = slugs + picked; back["picked"] = "" } }
    if (chosen.size >= 2) Visit(TrophyEvent.COMPARE)
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("compare.kicker"), tk("compare.title"), tk("compare.subtitle"), TakoIcons.Scales) }
        item {
            if (slugs.size < 4) Button({ nav.navigate("pick") }, Modifier.fillMaxWidth()) { Icon(sf("plus"), null, Modifier.size(19.dp)); Text(" " + tk("compare.add")) }
            else Text(tk("compare.max"), style = t.bodySmall, color = p.secondary)
        }
        if (chosen.isEmpty()) item { EmptyState(TakoIcons.Scales, tk("compare.need")) }
        items(chosen, key = { it.slug }) { s ->
            TakoCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SubstanceBadge(app.prefs.emoji(s, s.name), categoryTint(s.category), 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text(app.prefs.displayName(s.name, s), style = t.titleMedium, color = p.foreground)
                        Text(s.displayClass, style = t.labelMedium, color = p.secondary)
                    }
                    Icon(sf("xmark.circle.fill"), tl("Retirer", "Remove"), Modifier.glassClickable { slugs = slugs - s.slug }.size(24.dp), tint = p.secondary)
                }
                s.doses.firstOrNull()?.let { d ->
                    Text("${Route.label(Route.normalize(d.route))} · ${tk("dose.light")} ${fmtNumber(d.light)} · ${tk("dose.common")} ${fmtNumber(d.common)} · ${tk("dose.strong")} ${fmtNumber(d.strong)} ${d.unit}", style = t.labelMedium, color = p.foreground)
                }
                Text("${tk("substance.onset")} ${fmtRange(s.onsetMin)} · ${tk("substance.total")} ${fmtRange(s.totalMin)}", style = t.labelMedium, color = p.foreground)
                ProgressBar(s.harmAverage, if (s.harmAverage < 25) p.good else if (s.harmAverage < 50) p.warn else p.danger)
                Text("${tk("harm.total")} ${s.harmAverage.toInt()}", style = t.labelSmall, color = p.secondary)
                Text(tk("compare.fiche"), Modifier.glassClickable { nav.navigate("substance/${s.slug}") }.padding(vertical = 2.dp), style = t.labelMedium.bold, color = p.accent)
            }
        }
        if (chosen.isNotEmpty()) item(key = "curves") {
            TakoCard(padding = 14.dp, spacing = 8.dp) {
                Text(tk("compare.curves"), style = t.titleMedium, color = p.foreground)
                chosen.forEach { s ->
                    Text(app.prefs.displayName(s.name, s), style = t.labelMedium.bold, color = p.foreground)
                    DurationCurve(s, substanceColor(s), Modifier.fillMaxWidth().height(60.dp))
                }
            }
        }
    }
}

/** Courbe type d'une substance pour sa voie habituelle, sans heure. */
@Composable
fun DurationCurve(s: Substance, color: Color, modifier: Modifier = Modifier, params: CurveParams = s.curve) {
    val items = remember(params) { listOf(CurveMath.Item(0L, params, 1.0)) }
    MiniCurve(listOf(CurveSeries(s.name, color, items)), 0L, (params.total * 60_000).toLong().coerceAtLeast(60_000), null, modifier)
}

/** Choix d'une substance : recherche et fiches ; la page appelante reçoit la fiche choisie. */
@Composable
fun SubstancePickerScreen(nav: NavHostController) {
    val app = TakoApp.instance
    var q by rememberSaveable { mutableStateOf("") }
    val hits = remember(q) { app.catalog.search(q, limit = 40) }
    TakoPage({ nav.popBackStack() }, tk("compare.add"), spacing = 8.dp) {
        item { GlassField(q, { q = it }, tk("common.search")) }
        items(hits, key = { it.slug }) { s -> SubstanceRow(s) { nav.previousBackStackEntry?.savedStateHandle?.set("picked", s.slug); nav.popBackStack() } }
    }
}

// ---------------------------------------------------------------- Index des effets

private class EffectEntry(val name: String, val kind: Int, val slugs: List<Substance>)

@Composable
fun EffectsScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var q by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Visit(TrophyEvent.EFFECTS_READ)
    val all = remember(L10n.isFrench) {
        val map = LinkedHashMap<String, Pair<Int, MutableList<Substance>>>()
        app.catalog.substances.forEach { s ->
            listOf(s.displayPositive, s.displayNeutral, s.displayNegative).forEachIndexed { k, l -> l.forEach { map.getOrPut(it) { k to mutableListOf() }.second.add(s) } }
        }
        map.map { (k, v) -> EffectEntry(k, v.first, v.second) }.sortedByDescending { it.slugs.size }
    }
    val list = remember(q, all) { norm(q).let { n -> all.filter { n.isEmpty() || norm(it.name).contains(n) }.take(80) } }
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("effects.kicker"), tk("effects.title"), tk("effects.subtitle"), sf("wand.and.stars")) }
        item { GlassField(q, { q = it }, tk("common.search"), radius = 20.dp, horizontal = 12.dp, vertical = 12.dp) }
        items(list, key = { it.name }) { e ->
            val c = when (e.kind) { 0 -> p.good; 1 -> p.warn; else -> p.danger }
            TakoCard(padding = 14.dp, radius = 20.dp, spacing = 8.dp) {
                Row(Modifier.fillMaxWidth().glassClickable(scale = 1f) { open = if (open == e.name) null else e.name }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                    Text(e.name, Modifier.weight(1f), style = t.titleSmall, color = p.foreground)
                    Text("${e.slugs.size}", style = t.labelMedium.bold, color = p.secondary)
                }
                AnimatedVisibility(open == e.name) {
                    ChipFlow(6.dp) { e.slugs.sortedBy { it.name }.take(150).forEach { s -> TakoChip(s.displayName, color = c) { nav.navigate("substance/${s.slug}") } } }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Neurotransmetteurs

@Composable
fun NeuroScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Visit(TrophyEvent.NEURO_READ)
    val list = remember { Content.neurotransmitters.sortedBy { it.id }.map { n -> n to app.catalog.substances.filter { n.id in it.neurotransmitters } } }
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("neuro.kicker"), tk("neuro.title"), tk("neuro.subtitle"), sf("brain.head.profile")) }
        items(list, key = { it.first.id }) { (n, related) ->
            val c = parseHex(n.color, p.accent)
            TakoCard(padding = 14.dp, radius = 22.dp, tint = c.copy(alpha = 0.12f), spacing = 8.dp) {
                Row(Modifier.fillMaxWidth().glassClickable(scale = 1f) { open = if (open == n.id) null else n.id }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(c))
                    Text(n.label, Modifier.weight(1f), style = t.titleMedium, color = p.foreground)
                    Text("${related.size}", style = t.labelMedium.bold, color = p.secondary)
                    Icon(sf(if (open == n.id) "chevron.up" else "chevron.down"), null, Modifier.size(18.dp), tint = p.foreground)
                }
                Text(n.role, style = t.bodySmall, color = p.secondary)
                AnimatedVisibility(open == n.id) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReceptorAnimation(c, ReceptorAction.AGONIST, Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(16.dp)))
                        Text(tk("neuro.related"), style = t.labelMedium.bold, color = c)
                        if (related.isEmpty()) Text(tk("neuro.empty"), style = t.labelMedium, color = p.foreground)
                        ChipFlow(6.dp) { related.take(60).forEach { s -> TakoChip(s.displayName, color = c) { nav.navigate("substance/${s.slug}") } } }
                    }
                }
            }
        }
    }
}

enum class ReceptorAction(private val fr: String, private val en: String) {
    AGONIST("Active directement les récepteurs", "Directly activates the receptors"), ANTAGONIST("Bloque les récepteurs", "Blocks the receptors"),
    REUPTAKE("Recapture bloquée : le signal s’accumule", "Reuptake blocked: the signal builds up"), RELEASE("Libération massive du neurotransmetteur", "Massive neurotransmitter release");
    val label: String get() = tl(fr, en)

    companion object {
        fun of(category: String) = when (category) { "stimulant" -> REUPTAKE; "empathogen" -> RELEASE; "dissociative" -> ANTAGONIST; else -> AGONIST }
    }
}

private fun rnd(i: Int, s: Int): Float { var x = i * 73856093L + s * 19349663L; x = x xor (x ushr 12); x *= 0x2545F4914F6CDD1DL; x = x xor (x ushr 17); return (Math.floorMod(x, 10_000L)) / 10_000f }

/** Synapse animée : molécules, récepteurs et transporteur de recapture. */
@Composable
fun ReceptorAnimation(color: Color, action: ReceptorAction, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val still = LocalReduceMotion.current
    val time = remember { mutableStateOf(0f) }
    if (!still) LaunchedEffect(Unit) { val start = withFrameNanos { it }; while (true) withFrameNanos { time.value = (it - start) / 1e9f } }
    Canvas(modifier.clipToBounds()) {
        val tt = time.value
        val w = size.width; val h = size.height; val dp = density
        val fg = p.foreground
        drawRoundRect(fg.copy(alpha = 0.08f), Offset(w * 0.18f, -h * 0.35f), Size(w * 0.64f, h * 0.62f), CornerRadius(h * 0.3f))
        drawRoundRect(fg.copy(alpha = 0.25f), Offset(w * 0.18f, -h * 0.35f), Size(w * 0.64f, h * 0.62f), CornerRadius(h * 0.3f), style = Stroke(1.5f * dp))
        val tx = w * 0.72f; val ty = h * 0.22f
        drawRoundRect(if (action == ReceptorAction.REUPTAKE) p.danger.copy(alpha = 0.8f) else fg.copy(alpha = 0.3f), Offset(tx - 8 * dp, ty - 6 * dp), Size(16 * dp, 12 * dp), CornerRadius(4 * dp))
        val m = h * 0.82f
        drawRect(fg.copy(alpha = 0.06f), Offset(0f, m), Size(w, h - m))
        repeat(5) { r ->
            val x = w * (0.16f + 0.68f * r / 4)
            val pulse = if (action == ReceptorAction.ANTAGONIST) 0f else 0.5f + 0.5f * sin(tt * 3 + r)
            val cup = Path().apply { moveTo(x - 10 * dp, m - 14 * dp); lineTo(x - 10 * dp, m); lineTo(x + 10 * dp, m); lineTo(x + 10 * dp, m - 14 * dp) }
            drawPath(cup, color.copy(alpha = 0.5f + 0.5f * pulse), style = Stroke(3 * dp))
            if (action != ReceptorAction.ANTAGONIST) drawOval(color.copy(alpha = 0.15f + 0.35f * pulse), Offset(x - 14 * dp, m - 4 * dp), Size(28 * dp, 10 * dp))
            else drawRoundRect(p.danger.copy(alpha = 0.8f), Offset(x - 7 * dp, m - 12 * dp), Size(14 * dp, 9 * dp), CornerRadius(3 * dp))
        }
        repeat(if (action == ReceptorAction.RELEASE) 34 else 22) { i ->
            var ph = (rnd(i, 2) + tt * (0.25f + rnd(i, 1) * 0.35f)) % 1f
            var x = w * (0.2f + 0.6f * rnd(i, 3)) + sin(tt * 2 + i) * 4 * dp
            var y = h * 0.22f + ph * (m - h * 0.22f - 8 * dp)
            if (action == ReceptorAction.REUPTAKE) { ph = min(ph, 0.75f + 0.2f * sin(tt + i)); y = h * 0.22f + ph * (m - h * 0.22f - 8 * dp) }
            else if (action == ReceptorAction.RELEASE && i % 3 == 0) x += sin(tt * 6 + i) * 8 * dp
            else if (action != ReceptorAction.ANTAGONIST && i % 4 == 0 && ph > 0.6f) { x += (tx - x) * (ph - 0.6f) * 2.5f; y += (ty - y) * (ph - 0.6f) * 2.5f }
            drawCircle(color.copy(alpha = 0.85f), 2.5f * dp, Offset(x, y))
        }
    }
}

// ---------------------------------------------------------------- Histoire

@Composable
fun HistoireScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("nav.more"), tk("nav.histoire"), icon = sf("clock.arrow.circlepath")) }
        items(Content.histoire, key = { it.slug }) { h ->
            TakoCard(onClick = { nav.navigate("histoire/${h.slug}") }, padding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(h.emoji ?: "📜", fontSize = 28.sp)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                        Text(h.name, style = t.titleMedium, color = p.foreground)
                        Text(h.years.joinToString(" · "), style = t.labelMedium, color = p.accent)
                        Text(h.lead, style = t.bodySmall, color = p.secondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun HistoireDetailScreen(nav: NavHostController, slug: String) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    val h = Content.histoire.firstOrNull { it.slug == slug }
    Visit(TrophyEvent.HISTOIRE_READ)
    TakoPage({ nav.popBackStack() }) {
        if (h == null) { item { EmptyState("📜", tl("Page introuvable", "Page not found"), "") }; return@TakoPage }
        item { Text("${h.emoji ?: ""} ${h.name}".trim(), style = t.headlineLarge, color = p.foreground) }
        item { Text(h.years.joinToString(" · "), style = t.bodyMedium, color = p.accent) }
        h.photo?.let { ph -> item { Box(Modifier.clip(RoundedCornerShape(22.dp))) { Picture(if (ph.startsWith("http")) ph else "https://www.takologs.com/" + ph.trimStart('/'), null) } } }
        item { Lead { Text(h.lead, style = t.titleMedium.copy(lineHeight = 26.sp), color = p.foreground) } }
        item {
            TakoCard(padding = 18.dp, radius = 22.dp, spacing = 12.dp) {
                h.body.split("\n\n").filter { it.isNotBlank() }.forEach { Text(it.trim(), style = t.bodyLarge.copy(lineHeight = 26.sp), color = p.foreground) }
            }
        }
        if (h.facts.isNotEmpty()) item { TakoCard(padding = 14.dp, spacing = 6.dp) { h.facts.forEach { Bullet(it) } } }
        h.anecdote?.let { a -> item { RiskBanner(RiskKind.INFO, "Anecdote", a) } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Wikipedia" to h.wiki, "PsychonautWiki" to h.pw).forEach { (n, u) -> if (u != null) FilledTonalButton({ openLink(ctx, u) }) { Icon(sf("safari"), null, Modifier.size(18.dp)); Text(" $n", style = t.labelLarge.bold) } }
            }
        }
    }
}

// ---------------------------------------------------------------- Alertes labo

@Composable
fun AlertsScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    Visit(TrophyEvent.ALERTS_READ)
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("nav.alerts"), tk("alerts.title"), tk("alerts.subtitle"), sf("exclamationmark.triangle.fill")) }
        items(Content.alerts, key = { it.id }) { a ->
            val c = when (a.level) { "critical", "high" -> p.danger; "warn" -> p.warn; else -> p.accent }
            TakoCard(padding = 14.dp, radius = 22.dp, tint = c.copy(alpha = 0.12f), spacing = 6.dp) {
                Row {
                    Text(a.level.uppercase(), Modifier.weight(1f), style = t.labelSmall.bold, color = c)
                    Text(L10n.shortDate(a.time), style = t.labelMedium, color = p.secondary)
                }
                Text("${a.expected} → ${a.found}", style = t.titleMedium, color = p.foreground)
                Text(a.summary, style = t.bodySmall, color = p.foreground)
                Text(listOfNotNull(a.lab, a.city).joinToString(" · "), style = t.labelMedium, color = p.secondary)
                a.url?.let { LinkText("Source", "link", it) }
            }
        }
    }
}

// ---------------------------------------------------------------- Nouveautés et mentions

@Composable
fun ChangelogScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    Visit(TrophyEvent.CHANGELOG_READ)
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("changelog.now"), tk("changelog.title"), icon = sf("sparkles.rectangle.stack.fill")) }
        items(Content.changelog.size) { i ->
            val c = Content.changelog[i]
            TakoCard(padding = 14.dp, radius = 22.dp, spacing = 6.dp) {
                Row {
                    Text("v${c.v}", Modifier.weight(1f), style = t.titleMedium, color = p.accent)
                    Text(c.date, style = t.labelMedium, color = p.secondary)
                }
                Text(c.title, style = t.titleSmall, color = p.foreground)
                c.items.forEach { Bullet(it) }
                if (c.news.isNotEmpty()) { Text(tl("Nouveautés", "What’s new"), Modifier.padding(top = 4.dp), style = t.labelMedium.bold, color = p.accent); c.news.forEach { Bullet(it, "✦") } }
                if (c.fixes.isNotEmpty()) { Text(tl("Correctifs", "Fixes"), Modifier.padding(top = 4.dp), style = t.labelMedium.bold, color = p.accent); c.fixes.forEach { Bullet(it, "✓") } }
            }
        }
    }
}

@Composable
fun LegalScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("nav.more"), tk("legal.title"), tk("legal.subtitle"), sf("doc.text.fill")) }
        item { Text(tk("legal.mentionsTitle"), style = t.titleLarge, color = p.foreground) }
        items(5) { Text(tk("legal.mentions${it + 1}"), style = t.bodyMedium, color = p.foreground) }
        item { Text(tk("legal.privacyTitle"), Modifier.padding(top = 8.dp), style = t.titleLarge, color = p.foreground) }
        items(6) { Text(tk("legal.privacy${it + 1}"), style = t.bodyMedium, color = p.foreground) }
        item {
            Text(tl("Dans l’app Android, le journal est stocké localement sur l’appareil ; il n’est envoyé au serveur que si vous vous connectez à un compte.",
                "In the Android app the journal is stored locally on your device; it is only sent to the server if you sign in to an account."), style = t.bodyMedium, color = p.accent)
        }
    }
}

// ---------------------------------------------------------------- Labs : carte des récepteurs

@Composable
fun LabsScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var selected by remember { mutableStateOf<Receptor?>(null) }
    Visit(TrophyEvent.LABS_READ)
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader("Labs", tl("Carte des récepteurs", "Receptor map"), tl("Touchez un point pour voir son rôle.", "Tap a point to see its role."), sf("testtube.2")) }
        item {
            BoxWithConstraints(Modifier.fillMaxWidth().height(360.dp).clip(RoundedCornerShape(24.dp)).background(p.accent.copy(alpha = 0.06f))) {
                val w = maxWidth; val h = maxHeight
                Content.receptors.forEach { r ->
                    Text(
                        r.label,
                        Modifier.offset(w * (r.x / 100).coerceIn(0.08f, 0.92f), h * (r.y / 100).coerceIn(0.08f, 0.92f)).centered()
                            .glassClickable(scale = 1.1f) { selected = r }.controlSurface(p, 100.dp, p.accent.copy(alpha = if (selected == r) 0.6f else 0.2f)).padding(horizontal = 10.dp, vertical = 8.dp),
                        style = t.labelSmall.bold, color = p.foreground,
                    )
                }
            }
        }
        selected?.let { s -> item { TakoCard(padding = 14.dp, spacing = 4.dp) { Text(s.label, style = t.titleMedium, color = p.foreground); Text(s.note, style = t.bodyMedium, color = p.foreground) } } }
    }
}

/** Place le centre de l'élément (et non son coin) à la position donnée. */
private fun Modifier.centered() = layout { m, c -> val r = m.measure(c.copy(minWidth = 0, minHeight = 0)); layout(0, 0) { r.place(-r.width / 2, -r.height / 2) } }

// ---------------------------------------------------------------- Récits et notes

@Composable
fun ExperiencesScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var q by rememberSaveable { mutableStateOf("") }
    val list = remember(q) { norm(q).let { n -> Content.reports.filter { n.isEmpty() || norm(it.substance).contains(n) || norm(it.title).contains(n) } } }
    Visit(TrophyEvent.COMMUNITY_READ)
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("nav.experiences"), tk("reports.title"), tk("reports.subtitle"), sf("text.book.closed.fill")) }
        item { GlassField(q, { q = it }, tk("common.search"), radius = 20.dp, horizontal = 12.dp, vertical = 12.dp) }
        items(list, key = { it.id }) { r ->
            var full by remember { mutableStateOf(false) }
            TakoCard(padding = 14.dp, radius = 22.dp, spacing = 6.dp, onClick = if (r.body != null) ({ full = !full }) else null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.weight(1f, false)) { TakoChip(r.substance) }
                    TakoChip(r.source)
                    Box(Modifier.weight(0.01f))
                    r.year?.let { Text("$it", style = t.labelMedium, color = p.secondary) }
                }
                Text(r.title, style = t.titleMedium, color = p.foreground)
                (if (full) r.body else r.excerpt ?: r.effects)?.let { Text(it, style = t.bodySmall, color = p.secondary, maxLines = if (full) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis) }
                r.author?.let { Text("${tk("reports.author")} : $it", style = t.labelMedium, color = p.secondary) }
                r.url?.let { LinkText(tk("reports.source"), "arrow.up.right.square", it) }
            }
        }
    }
}

private class NoteItem(val id: String, val expId: String, val title: String, val text: String, val date: Long?)

/** Toutes les notes du journal : sessions, notes horodatées et prises. */
@Composable
fun NotesScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val db by app.journal.db.collectAsState()
    val list = remember(db) {
        app.journal.experiences.flatMap { e ->
            buildList {
                if (e.notes.isNotBlank()) add(NoteItem(e.id, e.id, e.title, e.notes, null))
                e.timedNotes.forEach { n -> add(NoteItem(n.id, e.id, if (n.title.isEmpty()) e.title else "${e.title} · ${n.title}", n.text, n.time)) }
                e.ingestions.forEach { i -> if (i.notes.isNotBlank()) add(NoteItem(i.id, e.id, "${e.title} · ${nameOf(i)}", i.notes, i.ingestionTime)) }
            }
        }
    }
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("nav.notes"), tk("nav.notes"), icon = sf("note.text")) }
        if (list.isEmpty()) item { EmptyState(sf("note.text"), tk("logs.empty")) }
        items(list.size) { i ->
            val n = list[i]
            TakoCard(onClick = { nav.navigate("session/${n.expId}") }, padding = 14.dp, radius = 20.dp, spacing = 4.dp) {
                Text(n.title, style = t.labelMedium.bold, color = p.accent)
                Text(n.text, style = t.bodyMedium, color = p.foreground)
                n.date?.let { Text(L10n.dateTime(it), style = t.labelSmall, color = p.secondary) }
            }
        }
    }
}
