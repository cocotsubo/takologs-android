package com.takohelp.takologs.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import kotlin.math.roundToInt

// Cartes d'aide à la saisie : elles calculent la dose et décrivent la prise dans la note.

private val tabular = "tnum"

/** Grand nombre et sa légende, sous une carte de boisson. */
@Composable
private fun RowScope.Figure(value: String, label: String) = Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(2.dp)) {
    val p = LocalPalette.current
    Text(value, style = MaterialTheme.typography.headlineMedium.bold.copy(fontSize = 26.sp, fontFeatureSettings = tabular), color = p.accent)
    Text(label, style = MaterialTheme.typography.labelMedium, color = p.secondary)
}

/** Réglage à curseur avec sa valeur à droite. */
@Composable
private fun Dial(label: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float, shown: String, width: Int, onChange: (Float) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    Text(label, style = t.bodyMedium, color = p.foreground)
    Slider(value, { onChange((it / step).roundToInt() * step) }, Modifier.weight(1f), valueRange = range)
    Text(shown, Modifier.width(width.dp), style = t.titleSmall.copy(fontFeatureSettings = tabular), color = p.foreground, textAlign = TextAlign.End, maxLines = 1)
}

/** Carte « Ta boisson » : type, format, quantité et degré → verres standard. */
@Composable
fun AlcoholDrinkCard(form: Intake) {
    val p = LocalPalette.current
    val all = remember { AlcoholDrink.all }
    var kind by remember { mutableStateOf(DrinkKind.BEER) }
    var drink by remember { mutableStateOf<AlcoholDrink?>(null) }
    var format by remember { mutableStateOf<DrinkFormat?>(null) }
    var count by remember { mutableIntStateOf(1) }
    var degree by remember { mutableFloatStateOf(5f) }
    fun grams() = drink?.let { d -> format?.let { d.grams(it, degree.toDouble()) * count } } ?: 0.0
    fun standard() = fmtNumber((grams() / AlcoholDrink.STANDARD * 10).roundToInt() / 10.0)
    fun apply() {
        val d = drink ?: return; val f = format ?: return
        form.unit = "verre"; form.dose = standard()
        val strength = if (d.recipe.isEmpty()) tl(" à ", " at ") + "${fmtNumber(degree.toDouble())} %" else ""
        form.notes = AlcoholDrink.retag(form.notes, "${d.emoji} $count × ${d.name} – ${f.name}$strength · ${grams().roundToInt()} g")
    }
    TakoCard(spacing = 12.dp) {
        CardTitle(tl("Ta boisson", "Your drink"), sf("wineglass.fill"))
        SegmentedRow(DrinkKind.entries.map { it to it.label }, kind) { kind = it }
        EdgeRow(spacing = 8.dp) {
            all.filter { it.kind == kind }.forEach { d -> TakoChip("${d.emoji} ${d.name}", drink?.id == d.id) { drink = d; format = d.formats.first(); degree = d.abv.toFloat(); count = 1; apply() } }
        }
        val d = drink ?: return@TakoCard
        EdgeRow(spacing = 8.dp) { d.formats.forEach { f -> TakoChip(f.name, format == f) { format = f; apply() } } }
        StepRow(tl("Quantité : $count", "Quantity: $count"), count, 1..30) { count = it; apply() }
        if (d.recipe.isEmpty()) Dial(tl("Degré", "ABV"), degree, d.kind.degrees, 0.5f, "${fmtNumber(degree.toDouble())} %", 58) { degree = it; apply() }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Figure(standard(), tl("verres standard", "standard drinks"))
            Figure("${grams().roundToInt()} g", tl("d’alcool pur", "pure alcohol"))
        }
        d.note?.let { RiskBanner(RiskKind.CAUTION, d.name, it) }
        Text(
            tl("1 verre standard = 10 g d’alcool pur (25 cl de bière à 5 %, 10 cl de vin à 12 %, 3 cl d’alcool fort à 40 %). Au-delà de 2 par jour, les risques augmentent.",
                "1 standard drink = 10 g pure alcohol (25 cl beer at 5%, 10 cl wine at 12%, 3 cl spirits at 40%). Above 2 a day, risks go up."),
            style = MaterialTheme.typography.labelMedium, color = p.secondary,
        )
    }
}

/** Carte « Boisson énergisante » : marque, canettes et teneur → mg de caféine. `preset` = boisson choisie avant d'ouvrir la fiche. */
@Composable
fun EnergyDrinkCard(form: Intake, preset: String = "") {
    val p = LocalPalette.current
    val all = remember { EnergyDrink.all }
    var drink by remember { mutableStateOf<EnergyDrink?>(null) }
    var format by remember { mutableStateOf<DrinkFormat?>(null) }
    var count by remember { mutableIntStateOf(1) }
    var strength by remember { mutableFloatStateOf(32f) }
    fun ml() = (format?.ml ?: 0.0) * count
    fun caffeine() = (ml() * strength / 100).roundToInt()
    fun taurine() = (ml() * (drink?.taurine ?: 0.0) / 100).roundToInt()
    fun apply() {
        val d = drink ?: return; val f = format ?: return
        form.unit = "mg"; form.dose = "${caffeine()}"
        form.notes = EnergyDrink.retag(form.notes, "${d.emoji} $count × ${d.name} – ${f.name} · ${caffeine()} mg " + tl("caféine", "caffeine") + if (taurine() > 0) " · ${taurine()} mg taurine" else "")
    }
    fun select(d: EnergyDrink) { drink = d; format = d.formats.first(); count = 1; strength = d.caffeine.toFloat(); apply() }
    LaunchedEffect(preset) { if (drink == null) all.firstOrNull { it.id == preset }?.let(::select) }
    TakoCard(spacing = 12.dp) {
        CardTitle(tl("Boisson énergisante", "Energy drink"), sf("bolt.fill"))
        EdgeRow(spacing = 8.dp) { all.forEach { d -> TakoChip("${d.emoji} ${d.name}", drink?.id == d.id) { select(d) } } }
        val d = drink ?: return@TakoCard
        EdgeRow(spacing = 8.dp) { d.formats.forEach { f -> TakoChip(f.name, format == f) { format = f; apply() } } }
        StepRow(tl("Canettes : $count", "Cans: $count"), count, 1..10) { count = it; apply() }
        Dial(tl("Caféine", "Caffeine"), strength, 10f..60f, 1f, "${strength.toInt()} mg/100 ml", 104) { strength = it; apply() }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Figure("${caffeine()} mg", tl("de caféine", "caffeine"))
            Figure(if (taurine() > 0) "${taurine()} mg" else "–", tl("de taurine", "taurine"))
        }
        if (caffeine() >= 200) RiskBanner(
            RiskKind.CAUTION, tl("Beaucoup de caféine", "A lot of caffeine"),
            tl("Au-delà de 200 mg d’un coup (400 mg par jour pour un adulte), palpitations, anxiété et insomnie deviennent fréquentes. Avec de l’alcool, la caféine masque l’ivresse sans baisser l’alcoolémie.",
                "Above 200 mg at once (400 mg a day for an adult), palpitations, anxiety and insomnia become common. With alcohol, caffeine hides drunkenness without lowering blood alcohol."),
        )
        Text(tl("Valeurs d’étiquette indicatives : vérifie la canette, les recettes changent selon les pays et les parfums.", "Indicative label values: check the can, recipes vary by country and flavour."),
            style = MaterialTheme.typography.labelMedium, color = p.secondary)
    }
}

/** Carte « Café et thé » : marque, format, nombre de tasses → mg. */
@Composable
fun CoffeeCard(form: Intake) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val all = remember { CoffeeChoice.all }
    val groups = remember { all.map { it.group }.distinct() }
    var group by remember { mutableStateOf(groups.first()) }
    var choice by remember { mutableStateOf<CoffeeChoice?>(null) }
    var cups by remember { mutableIntStateOf(1) }
    fun apply(c: CoffeeChoice, n: Int) { choice = c; cups = n; form.dose = fmtNumber(c.dose(n)); form.unit = "mg"; form.notes = CoffeeChoice.retag(form.notes, c.tag(n)) }
    TakoCard(spacing = 12.dp) {
        CardTitle(tl("Café et thé", "Coffee and tea"), sf("cup.and.saucer.fill"))
        EdgeRow(spacing = 8.dp) { groups.forEach { g -> TakoChip(g, group == g) { group = g } } }
        AnimatedContent(group, label = "format") { g ->
            EdgeRow(spacing = 8.dp) {
                all.filter { it.group == g }.forEach { c ->
                    val on = choice == c
                    val shape = RoundedCornerShape(14.dp)
                    Column(
                        Modifier.glassClickable(role = Role.RadioButton) { apply(c, cups) }.clip(shape).background(if (on) p.accent.copy(alpha = 0.28f) else p.foreground.copy(alpha = 0.07f))
                            .border(1.5.dp, if (on) p.accent else Color.Transparent, shape).padding(horizontal = 12.dp, vertical = 8.dp).semantics { selected = on },
                        Arrangement.spacedBy(2.dp),
                    ) {
                        Text("${c.emoji} ${c.name}", style = t.labelMedium.bold, color = p.foreground)
                        Text(c.label, style = t.labelSmall, color = p.secondary)
                    }
                }
            }
        }
        choice?.let { c ->
            StepRow("$cups × ${c.name}", cups, 1..10) { apply(c, it) }
            val mg = fmtNumber(c.dose(cups))
            Text(
                if (c.lo == c.hi) tl("≈ $mg mg de caféine", "≈ $mg mg of caffeine")
                else tl("≈ $mg mg (entre ${fmtNumber(c.lo * cups)} et ${fmtNumber(c.hi * cups)} mg selon la variété)", "≈ $mg mg (${fmtNumber(c.lo * cups)}–${fmtNumber(c.hi * cups)} mg depending on the blend)"),
                style = t.labelLarge.bold, color = p.accent,
            )
        }
        Text(tl("Sources : EFSA, Nespresso, Starbucks (tailles US). La teneur varie selon le café et la préparation.", "Sources: EFSA, Nespresso, Starbucks (US sizes). Content varies with the coffee and how it’s made."),
            style = t.labelSmall, color = p.secondary)
    }
}

/** Carte « Forme » dans l'ajout de cannabis ou de THC : règle la voie et ajoute la forme à la note. */
@Composable
fun CannabisFormCard(form: Intake) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val all = remember { CannabisForm.all }
    var kind by remember { mutableStateOf<CannabisForm?>(null) }
    TakoCard(spacing = 12.dp) {
        CardTitle(tl("Forme", "Form"), sf("leaf.fill"))
        EdgeRow(spacing = 8.dp) { all.forEach { f -> TakoChip(f.name, kind == f) { kind = f; form.route = f.route; form.notes = CannabisForm.retag(form.notes, f) } } }
        kind?.let { f ->
            val c = when { f.potency >= 4 -> p.danger; f.potency == 3 -> p.warn; else -> p.good }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(f.detail, style = t.titleSmall, color = p.foreground)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (i in 1..4) Box(Modifier.size(22.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(if (i <= f.potency) c else p.foreground.copy(alpha = 0.12f)))
                    Text(f.potencyLabel, Modifier.padding(start = 4.dp), style = t.labelMedium.bold, color = c)
                }
                Text(f.tip, style = t.labelMedium, color = p.secondary)
            }
        }
    }
}

/** Reprise rapide : dernière prise, puis substances fréquentes avec leur dernière dose. */
@Composable
fun QuickHistoryStrip(entries: List<QuickEntry>, onPick: (QuickEntry) -> Unit) {
    if (entries.isEmpty()) return
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val prefs = TakoApp.instance.prefs
    val settings by prefs.settings.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(tl("Reprendre une saisie", "Log again"))
        EdgeRow(spacing = 10.dp) {
            entries.forEach { e ->
                Row(
                    Modifier.glassClickable { onPick(e) }.cardSurface(p, 18.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(prefs.emoji(e.substance, e.name), fontSize = 26.sp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(prefs.displayName(e.name, e.substance), style = t.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val dose = if (settings.more.discreetDoses) "•••" else e.dose?.let { "${fmtNumber(it)} ${e.unit}" } ?: "–"
                        Text((if (e.isLast) tl("Dernière · ", "Last · ") else "") + dose + " · " + Route.label(e.route), style = t.labelSmall, color = p.secondary, maxLines = 1)
                    }
                }
            }
        }
        Text(tl("Préremplit le formulaire avec ta dernière saisie : tu vérifies l’heure et la dose avant d’ajouter.", "Prefills the form with your last entry: check the time and dose before adding."), style = t.labelSmall, color = p.secondary)
    }
}
