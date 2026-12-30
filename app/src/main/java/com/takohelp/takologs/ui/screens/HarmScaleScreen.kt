package com.takohelp.takologs.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Substance
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.norm
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.EmptyState
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.ProgressBar
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoIcons
import com.takohelp.takologs.ui.TakoPage
import com.takohelp.takologs.ui.bold
import com.takohelp.takologs.ui.glassClickable
import com.takohelp.takologs.ui.kit.EdgeRow
import com.takohelp.takologs.ui.kit.FilledTonalButton
import com.takohelp.takologs.ui.kit.GlassField
import com.takohelp.takologs.ui.kit.Segmented
import com.takohelp.takologs.ui.kit.sf
import com.takohelp.takologs.ui.parseHex
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Échelle des dommages, comme dans l'app iPhone (d'après Nutt et al., The Lancet 2007 et 2010) :
// classement empilé, carte dépendance × toxicité, moyennes par famille, comparaison en radar.

private val COMMON = listOf(
    "heroin", "crack", "methamphetamine", "cocaine", "alcohol", "nicotine", "amphetamine", "cannabis", "ghb", "alprazolam", "diazepam", "ketamine", "methadone", "mephedrone", "butane", "khat", "mdma",
    "lsd", "buprenorphine", "psilocybin-mushrooms", "nitrous", "poppers", "caffeine", "tramadol", "3-mmc", "kratom", "pregabalin", "2c-b", "dmt", "gbl",
)
internal val HARM_COLORS = listOf(Color(0xFFE4572E), Color(0xFF7B2FF7), Color(0xFFF3A712))
private val harmLabels get() = listOf(tk("harm.physical"), tk("harm.dependence"), tk("harm.social"))
private val Substance.scores get() = listOf(harmPhysical, harmDependence, harmSocial)

@Composable
fun HarmScaleScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var criterion by rememberSaveable { mutableIntStateOf(0) }
    var common by rememberSaveable { mutableStateOf(true) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var q by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var compare by rememberSaveable { mutableStateOf(listOf<String>()) }
    fun value(s: Substance) = if (criterion == 0) s.scores.sum() else s.scores[criterion - 1]
    val pool = remember(common, category, q) {
        val n = norm(q)
        (if (common && n.isEmpty() && category == null) COMMON.mapNotNull { app.catalog.substance(it) } else app.catalog.substances)
            .filter { s -> (category == null || s.category == category) && (n.isEmpty() || norm(s.name).contains(n) || s.aliases.any { norm(it).contains(n) }) }
    }
    val chosen = selected?.let { app.catalog.substance(it) }
    Visit(TrophyEvent.HARM_READ)
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("harm.kicker"), tk("harm.title"), tk("harm.subtitle"), sf("chart.bar.xaxis")) }
        item { Segmented(listOf(tl("Classement", "Ranking"), tl("Carte", "Map"), tl("Familles", "Families"), tl("Comparer", "Compare")), mode) { mode = it } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                harmLabels.forEachIndexed { i, l ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(HARM_COLORS[i])); Text(l, style = t.labelMedium.bold, color = p.foreground)
                    }
                }
            }
        }
        if (mode != 2) item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassField(q, { q = it }, tk("common.search"), radius = 20.dp, horizontal = 12.dp, vertical = 12.dp)
                EdgeRow(spacing = 8.dp) {
                    TakoChip(tl("Courantes", "Common"), common && category == null) { common = true; category = null }
                    TakoChip(tl("Toutes", "All"), !common && category == null) { common = false; category = null }
                    app.catalog.categories.keys.sorted().forEach { k -> TakoChip("${app.catalog.categoryEmoji(k)} ${app.catalog.categoryLabel(k)}", category == k) { category = if (category == k) null else k } }
                }
            }
        }
        when (mode) {
            0 -> item(key = "ranking") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Segmented(listOf(tk("harm.total")) + harmLabels, criterion) { criterion = it }
                    val list = pool.sortedByDescending { value(it) }.take(if (common && category == null && q.isEmpty()) 30 else 40)
                    if (list.isEmpty()) EmptyState(sf("magnifyingglass"), tl("Aucune substance", "No substance"))
                    else TakoCard(padding = 14.dp, spacing = 6.dp) {
                        list.forEach { s ->
                            val on = selected == s.slug
                            Row(
                                Modifier.fillMaxWidth().glassClickable(scale = 1f) { selected = if (on) null else s.slug }.alpha(if (selected == null || on) 1f else 0.4f).height(20.dp),
                                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                            ) {
                                Text(s.displayName, Modifier.width(104.dp), style = if (on) t.labelMedium.bold else t.labelMedium, color = p.foreground, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(4.dp))) {
                                    val max = if (criterion == 0) 300f else 100f
                                    val parts = if (criterion == 0) s.scores.mapIndexed { i, v -> i to v } else listOf(criterion - 1 to s.scores[criterion - 1])
                                    parts.forEach { (i, v) -> if (v > 0) Box(Modifier.weight(v.toFloat()).fillMaxHeight().background(HARM_COLORS[i])) }
                                    (max - parts.sumOf { it.second }.toFloat()).let { if (it > 0.5f) Box(Modifier.weight(it)) }
                                }
                                Text("${value(s).toInt()}", Modifier.width(28.dp), style = t.labelSmall.bold, color = p.foreground, textAlign = TextAlign.End)
                            }
                        }
                    }
                }
            }
            1 -> item(key = "map") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TakoCard(padding = 14.dp) { HarmMap(pool.take(250), chosen) { selected = it.slug } }
                    Text(tl("Plus un point est à droite, plus la substance rend dépendant ; plus il est haut, plus elle est toxique pour le corps. La taille du point montre les dommages pour l'entourage et la société. Touche un point pour le détail.",
                        "Further right = more addictive; higher = more toxic to the body. Point size shows harm to others and society. Tap a point for details."), style = t.labelMedium, color = p.secondary)
                }
            }
            2 -> item(key = "families") {
                val rows = remember {
                    app.catalog.substances.filter { !it.isCustom }.groupBy { it.category }.map { (k, l) -> "${app.catalog.categoryEmoji(k)} ${app.catalog.categoryLabel(k)}" to (0..2).map { i -> l.sumOf { it.scores[i] } / l.size } }.sortedByDescending { it.second.sum() }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TakoCard(padding = 14.dp) {
                        rows.forEach { (label, v) ->
                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                                Text(label, Modifier.width(122.dp), style = t.labelMedium, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(Modifier.weight(1f).height(20.dp).clip(RoundedCornerShape(4.dp))) {
                                    v.forEachIndexed { i, x -> if (x > 0.1) Box(Modifier.weight(x.toFloat()).fillMaxHeight().background(HARM_COLORS[i])) }
                                    (240 - v.sum()).toFloat().let { if (it > 1) Box(Modifier.weight(it)) }
                                }
                                Text("${v.sum().toInt()}", Modifier.width(28.dp), style = t.labelSmall.bold, color = p.foreground, textAlign = TextAlign.End)
                            }
                        }
                    }
                    Text(tl("Moyenne des trois critères pour toutes les substances de chaque famille. Une moyenne cache de grands écarts : regarde chaque substance.", "Average of the three criteria across each family. Averages hide big differences: check each substance."), style = t.labelMedium, color = p.secondary)
                }
            }
            else -> item(key = "compare") {
                val list = compare.mapNotNull { app.catalog.substance(it) }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (list.isEmpty()) Text(tl("Choisis jusqu'à 3 substances dans la liste.", "Pick up to 3 substances from the list."), style = t.bodyMedium, color = p.secondary)
                    TakoCard(padding = 14.dp) { HarmRadar(list.map { Triple(it.displayName, categoryTint(it.category), it.scores) }, Modifier.fillMaxWidth().height(280.dp)) }
                    list.forEach { s ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(categoryTint(s.category)))
                            Text(s.displayName, Modifier.weight(1f), style = t.titleSmall, color = p.foreground)
                            Text(s.scores.joinToString(" · ") { "${it.toInt()}" }, style = t.labelMedium, color = p.foreground)
                            Icon(sf("xmark.circle.fill"), tl("Retirer", "Remove"), Modifier.glassClickable { compare = compare - s.slug }.size(22.dp), tint = p.secondary)
                        }
                    }
                    ChipFlow {
                        pool.take(60).forEach { s ->
                            val on = s.slug in compare
                            TakoChip("${app.catalog.categoryEmoji(s.category)} ${s.displayName}", on) { compare = if (on) compare - s.slug else (compare + s.slug).takeLast(3) }
                        }
                    }
                }
            }
        }
        if (chosen != null && mode != 3) item(key = "detail") {
            TakoCard(Modifier.animateItem(), spacing = 12.dp) {
                Row {
                    Text("${app.catalog.categoryEmoji(chosen.category)} ${chosen.displayName}", Modifier.weight(1f), style = t.titleMedium, color = p.foreground)
                    Icon(sf("xmark.circle.fill"), tk("common.close"), Modifier.glassClickable { selected = null }.size(24.dp), tint = p.secondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    HarmRadar(listOf(Triple(chosen.displayName, categoryTint(chosen.category), chosen.scores)), Modifier.size(120.dp), labels = false)
                    HarmGauges(chosen, Modifier.weight(1f))
                }
                val rank = remember(chosen) { app.catalog.substances.count { it.scores.sum() > chosen.scores.sum() } + 1 }
                Text(tl("${rank}ᵉ sur ${app.catalog.substances.size} au score total.", "#$rank of ${app.catalog.substances.size} by total score."), style = t.labelMedium, color = p.secondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton({ nav.navigate("substance/${chosen.slug}") }) { Icon(sf("doc.text"), null, Modifier.size(18.dp)); Text(" " + tl("Voir la fiche", "Open card"), style = t.labelLarge.bold) }
                    FilledTonalButton({ compare = (compare - chosen.slug + chosen.slug).takeLast(3); mode = 3 }) { Icon(TakoIcons.Scales, null, Modifier.size(18.dp)); Text(" " + tl("Comparer", "Compare"), style = t.labelLarge.bold) }
                }
            }
        }
        item(key = "method") {
            TakoCard(spacing = 6.dp) {
                Text(tl("Comment lire ces scores", "How to read these scores"), style = t.titleMedium, color = p.foreground)
                Text(tl("• Toxicité physique : dommages aigus et chroniques pour le corps, risque de surdose.\n• Dépendance : intensité du plaisir, dépendance psychique et physique, sevrage.\n• Dommages sociaux : entourage, violences, coûts pour la santé et la société.\n\nScores de 0 à 100, inspirés des travaux de David Nutt (Lancet 2007, 2010) et adaptés par TakoLogs. Ils décrivent des tendances moyennes : le contexte, la dose, le mélange et la pureté changent tout.",
                    "• Physical harm: acute and chronic body damage, overdose risk.\n• Dependence: pleasure, psychological and physical dependence, withdrawal.\n• Social harm: people around you, violence, health and social costs.\n\nScores 0–100, inspired by David Nutt's work (Lancet 2007, 2010) and adapted by TakoLogs. They describe average trends: context, dose, mixing and purity change everything."),
                    style = t.labelMedium, color = p.secondary)
            }
        }
    }
}

/** Trois barres : toxicité physique, dépendance, dommages sociaux. */
@Composable
fun HarmGauges(s: Substance, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        s.scores.forEachIndexed { i, v ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row { Text(harmLabels[i], Modifier.weight(1f), style = t.labelMedium, color = p.foreground); Text("${v.toInt()}", style = t.labelMedium.bold, color = p.foreground) }
                ProgressBar(v, HARM_COLORS[i])
            }
        }
    }
}

/** Dépendance en abscisse, toxicité en ordonnée ; la taille du point suit les dommages sociaux. */
@Composable
private fun HarmMap(list: List<Substance>, selected: Substance?, onSelect: (Substance) -> Unit) {
    val p = LocalPalette.current
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = p.foreground.copy(alpha = 0.8f))
    val axis = TextStyle(fontSize = 10.sp, color = p.secondary)
    val tints = list.map { categoryTint(it.category) }
    val xTitle = tk("harm.dependence") + " →"; val yTitle = tk("harm.physical") + " →"
    val desc = tl("Carte dépendance et toxicité", "Dependence and toxicity map")
    Canvas(Modifier.fillMaxWidth().height(360.dp).semantics { contentDescription = desc }.pointerInput(list) {
        detectTapGestures { at ->
            val l = 26.dp.toPx(); val b = 30.dp.toPx(); val w = size.width - l; val h = size.height - b
            list.minByOrNull { hypot(l + it.harmDependence / 100 * w - at.x, h - it.harmPhysical / 100 * h - at.y) }?.let(onSelect)
        }
    }) {
        val l = 26.dp.toPx(); val b = 30.dp.toPx(); val w = size.width - l; val h = size.height - b
        drawRect(Color.Red.copy(alpha = 0.08f), Offset(l + w / 2, 0f), Size(w / 2, h / 2))
        for (i in 0..4) {
            val x = l + w * i / 4; val y = h - h * i / 4
            drawLine(p.foreground.copy(alpha = 0.12f), Offset(x, 0f), Offset(x, h)); drawLine(p.foreground.copy(alpha = 0.12f), Offset(l, y), Offset(l + w, y))
            measurer.measure("${i * 25}", axis).let { drawText(it, topLeft = Offset((x - it.size.width / 2).coerceAtMost(size.width - it.size.width), h + 2.dp.toPx())); drawText(it, topLeft = Offset(l - it.size.width - 4.dp.toPx(), (y - it.size.height / 2).coerceIn(0f, h - it.size.height))) }
        }
        measurer.measure(xTitle, axis).let { drawText(it, topLeft = Offset(size.width - it.size.width, size.height - it.size.height)) }
        measurer.measure(yTitle, axis).let { drawText(it, topLeft = Offset(l + 4.dp.toPx(), 0f)) }
        list.forEachIndexed { i, s ->
            val c = Offset(l + (s.harmDependence / 100 * w).toFloat(), h - (s.harmPhysical / 100 * h).toFloat())
            val r = (sqrt(40 + s.harmSocial * 6) / 2).toFloat().dp.toPx()
            drawCircle(tints[i].copy(alpha = if (selected == null || selected == s) 0.85f else 0.3f), r, c)
            if (list.size <= 40 || selected == s) measurer.measure(s.displayName, label).let { drawText(it, topLeft = Offset((c.x - it.size.width / 2).coerceIn(0f, size.width - it.size.width), (c.y - r - it.size.height).coerceAtLeast(0f))) }
        }
    }
}

/** Radar à trois axes : toxicité, dépendance, dommages sociaux. */
@Composable
fun HarmRadar(items: List<Triple<String, Color, List<Double>>>, modifier: Modifier = Modifier, labels: Boolean = true) {
    val p = LocalPalette.current
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, spring(0.75f, 50f)) }
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = p.secondary)
    val names = harmLabels
    val desc = items.joinToString(" ; ") { (n, _, v) -> "$n : " + v.joinToString(", ") { "${it.toInt()}" } }
    Canvas(modifier.semantics { contentDescription = desc }) {
        val c = Offset(size.width / 2, size.height / 2 + if (labels) 6.dp.toPx() else 0f)
        val r = min(size.width, size.height) / 2 - (if (labels) 34 else 6).dp.toPx()
        fun at(i: Int, v: Float): Offset { val a = i / 3f * 2 * PI.toFloat() - PI.toFloat() / 2; return Offset(c.x + r * v / 100 * cos(a), c.y + r * v / 100 * sin(a)) }
        fun shape(v: (Int) -> Float) = Path().apply { for (i in 0..2) at(i, v(i)).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }; close() }
        val grid = p.secondary.copy(alpha = 0.25f)
        listOf(25f, 50f, 75f, 100f).forEach { ring -> drawPath(shape { ring }, grid, style = Stroke(1.dp.toPx())) }
        for (i in 0..2) drawLine(grid, c, at(i, 100f), 1.dp.toPx())
        if (labels) for (i in 0..2) measurer.measure(names[i], style).let { l -> at(i, 118f).let { o -> drawText(l, topLeft = Offset((o.x - l.size.width / 2).coerceIn(0f, size.width - l.size.width), (o.y - l.size.height / 2).coerceIn(0f, size.height - l.size.height))) } }
        items.forEach { (_, color, v) ->
            val path = shape { v[it].toFloat() * grow.value }
            drawPath(path, color.copy(alpha = 0.25f)); drawPath(path, color, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round))
        }
    }
}
