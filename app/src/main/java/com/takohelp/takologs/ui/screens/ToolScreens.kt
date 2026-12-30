package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Content
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.Tip
import com.takohelp.takologs.core.Tips
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.LocalReduceMotion
import com.takohelp.takologs.ui.ProgressBar
import com.takohelp.takologs.ui.RiskBanner
import com.takohelp.takologs.ui.RiskKind
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoIcons
import com.takohelp.takologs.ui.TakoPage
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.bold
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.FilledTonalButton
import com.takohelp.takologs.ui.kit.LinearProgressIndicator
import com.takohelp.takologs.ui.kit.OutlinedTextField
import com.takohelp.takologs.ui.kit.Segmented
import com.takohelp.takologs.ui.kit.Slider
import com.takohelp.takologs.ui.kit.ValueField
import com.takohelp.takologs.ui.kit.decimal
import com.takohelp.takologs.ui.kit.pageScroll
import com.takohelp.takologs.ui.kit.sf
import java.util.Locale

// Outils de l'app iPhone : réduction des risques, alcoolémie, pureté, DUDIT, astuces.

// ---------------------------------------------------------------- Réduction des risques

@Composable
fun ReductionScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    Visit(TrophyEvent.RESOURCES_READ)
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("reduction.kicker"), tk("reduction.title"), tk("reduction.subtitle"), sf("cross.case.fill")) }
        item { RiskBanner(RiskKind.DANGER, tk("reduction.emergency"), tl(tk("reduction.emergencyFr"), tk("reduction.emergencyEn"))) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("15 · SAMU" to "tel:15", "112" to "tel:112", "DIS" to "tel:0800231313").forEach { (name, url) ->
                    Button({ openLink(ctx, url) }, Modifier.weight(1f), tint = p.danger, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(sf("phone.fill"), null, Modifier.size(16.dp)); Text(" $name", style = t.labelLarge.bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        items(Content.rdrKit, key = { it.id }) { s ->
            TakoCard(padding = 14.dp, spacing = 8.dp) {
                Text(s.title, style = t.titleMedium, color = p.accent)
                s.items.forEach { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text("•", style = t.bodyMedium, color = p.foreground); Text(it, style = t.bodyMedium, color = p.foreground) } }
            }
        }
        items(Content.rdrTips.size) { i ->
            val (title, text) = Content.rdrTips[i]
            TakoCard(padding = 14.dp, radius = 20.dp, spacing = 4.dp) { Text(title, style = t.titleSmall, color = p.foreground); Text(text, style = t.bodySmall, color = p.secondary) }
        }
        Content.rdrGroups.forEach { g ->
            item { Text(g.title, Modifier.padding(top = 6.dp), style = t.titleMedium, color = p.foreground) }
            items(g.items.size) { i -> g.items[i].let { Contact(it.name, it.desc, it.phone, it.url, it.hours) } }
        }
        item { Text(tk("nav.alerts"), Modifier.padding(top = 6.dp), style = t.titleMedium, color = p.foreground) }
        items(Content.resources, key = { "r-" + it.id }) { Contact(it.name, it.blurb, it.phone, it.url, it.hours) }
        item { Text(tk("reduction.disclaimer"), style = t.labelMedium, color = p.secondary) }
    }
}

@Composable
private fun Contact(name: String, desc: String?, phone: String?, url: String?, hours: String?) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    TakoCard(padding = 14.dp, radius = 20.dp, spacing = 4.dp) {
        Text(name, style = t.titleSmall, color = p.foreground)
        desc?.let { Text(it, style = t.bodySmall, color = p.secondary) }
        hours?.let { Text(it, style = t.labelMedium, color = p.secondary) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            phone?.let { n -> LinkText(n, "phone.fill", "tel:" + n.filter { it.isDigit() || it == '+' }) }
            url?.takeIf { it.startsWith("http") }?.let { LinkText(tk("reduction.site"), "safari", it) }
        }
    }
}

// ---------------------------------------------------------------- Alcoolémie (Widmark)

/** Alcoolémie estimée, en g/L : formule de Widmark, moins 0,15 g/L par heure. */
fun widmark(volumeCl: Double, degree: Double, weightKg: Double, hours: Double, male: Boolean): Double =
    maxOf(0.0, degree / 100 * volumeCl * 10 * 0.789 / (maxOf(weightKg, 1.0) * (if (male) 0.68 else 0.55)) - 0.15 * hours)

@Composable
fun AlcoolScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val profile = remember { TakoApp.instance.prefs.profile.value }
    var volume by rememberSaveable { mutableStateOf("25") }
    var degree by rememberSaveable { mutableStateOf("5") }
    var weight by rememberSaveable { mutableStateOf(if (profile.weightKg > 0) fmtNumber(profile.weightKg) else "70") }
    var hours by rememberSaveable { mutableStateOf("0") }
    var male by rememberSaveable { mutableStateOf(profile.sex != "f") }
    val bac = widmark(decimal(volume), decimal(degree), decimal(weight), decimal(hours), male)
    Visit(TrophyEvent.ALCOHOL_CALC)
    TakoPage({ nav.popBackStack() }) {
        item {
            SectionHeader(tl("Calculateur", "Calculator"), tl("Alcoolémie", "Blood alcohol"),
                tl("Estimation Widmark, indicative — pas un éthylotest. France : 0,5 g/L.", "Widmark estimate, indicative — not a breathalyser. France limit: 0.5 g/L."), sf("wineglass.fill"))
        }
        item {
            TakoCard(spacing = 12.dp) {
                ValueField(tl("Volume", "Volume"), volume, { volume = it }, "cl", 5.0, 0.0..500.0)
                ValueField(tl("Degré", "ABV"), degree, { degree = it }, "%", 0.5, 0.0..96.0)
                ValueField(tl("Poids", "Weight"), weight, { weight = it }, "kg", 1.0, 20.0..300.0)
                ValueField(tl("Depuis le premier verre", "Since the first drink"), hours, { hours = it }, "h", 0.5, 0.0..48.0)
                Segmented(listOf(tl("Homme", "Male"), tl("Femme", "Female")), if (male) 0 else 1) { male = it == 0 }
            }
        }
        item {
            TakoCard(spacing = 8.dp) {
                Text(String.format(L10n.locale, "%.2f g/L", bac), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = t.displaySmall.copy(fontSize = 40.sp), color = p.foreground)
                Text(
                    if (bac < 0.5) tl("Sous le seuil légal 0,5 g/L — ça n’autorise pas de conduire.", "Under the 0.5 g/L legal limit — that does not mean it is safe to drive.") else tl("Au-dessus de 0,5 g/L. Ne conduis pas.", "Above 0.5 g/L. Do not drive."),
                    style = t.bodyMedium, color = if (bac < 0.5) p.good else p.danger,
                )
                Text(tl("Décroissance ≈ 0,15 g/L/h. Absorption, nourriture et métabolisme changent tout. Ce n’est pas un outil médico-légal.", "Decay ≈ 0.15 g/L/h. Absorption, food and metabolism change everything. Not a forensic tool."), style = t.labelMedium, color = p.secondary)
            }
        }
    }
}

// ---------------------------------------------------------------- Pureté

@Composable
fun PureteScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var mass by rememberSaveable { mutableStateOf("250") }
    var pct by rememberSaveable { mutableStateOf("65") }
    val pc = decimal(pct).coerceIn(0.0, 100.0)
    Visit(TrophyEvent.PURITY_CALC)
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader("Labo", tl("Pureté", "Purity"), tl("Masse × pourcentage. Indicatif — un réactif n’est pas une chromatographie.", "Mass × percentage. Indicative — a reagent test is not chromatography."), sf("scalemass.fill")) }
        item {
            TakoCard(spacing = 12.dp) {
                val number = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                OutlinedTextField(mass, { mass = it }, label = { Text(tl("Masse (mg)", "Mass (mg)")) }, singleLine = true, keyboardOptions = number)
                Text(tl("Pureté ${pc.toInt()} %", "Purity ${pc.toInt()} %"), style = t.labelMedium, color = p.secondary)
                Slider(pc.toFloat(), { pct = it.toInt().toString() }, valueRange = 1f..100f)
                OutlinedTextField(pct, { pct = it }, singleLine = true, keyboardOptions = number)
            }
        }
        item {
            TakoCard(spacing = 8.dp) {
                Text(String.format(L10n.locale, tl("%.1f mg actifs", "%.1f mg active"), decimal(mass) * pc / 100), style = t.headlineLarge, color = p.foreground)
                ProgressBar(pc, p.accent)
                Text(tl("Si le labo dit 64 % et le cachet pèse 250 mg, tu n’as pas 250 mg de molécule.", "If the lab says 64% and the pill weighs 250 mg, you do not have 250 mg of the molecule."), style = t.labelMedium, color = p.secondary)
            }
        }
    }
}

// ---------------------------------------------------------------- DUDIT

private val duditQuestions get() = tl(
    "À quelle fréquence consommez-vous des substances psychoactives (hors alcool, hors tabac prescrit) ?|Consommez-vous plus d’un type de substance lors d’une même occasion ?|Combien de fois prenez-vous des substances un jour typique de consommation ?|À quelle fréquence êtes-vous fortement influencé·e par une substance ?|Au cours de l’année, avez-vous ressenti un craving si fort que vous ne pouviez pas y résister ?|Vous est-il arrivé de ne plus pouvoir arrêter une fois commencé ?|À quelle fréquence une prise vous a-t-elle fait négliger quelque chose que vous deviez faire ?|À quelle fréquence avez-vous eu besoin d’une prise le lendemain pour « remettre à niveau » ?|À quelle fréquence avez-vous eu de la culpabilité ou mauvaise conscience à cause de votre conso ?|Vous ou quelqu’un d’autre a-t-il été blessé (mentalement ou physiquement) à cause de votre conso ?|Un proche, un·e ami·e ou un soignant s’est-il inquiété de votre conso, ou vous a-t-il dit d’arrêter ?",
    "How often do you use psychoactive substances (other than alcohol, other than prescribed nicotine)?|Do you use more than one type of substance on the same occasion?|How many times do you take substances on a typical day when you use?|How often are you heavily influenced by a substance?|Over the past year, have you felt a craving so strong you could not resist it?|Have you been unable to stop once you started?|How often has a session made you neglect something you needed to do?|How often have you needed a dose the next day to ‘level out’?|How often have you felt guilt or a bad conscience because of your use?|Have you or anyone else been hurt (mentally or physically) because of your use?|Has a relative, friend or health worker been worried about your use, or told you to stop?",
).split("|")
private val duditFrequency get() = tl("Jamais|Moins d’une fois / mois|Chaque mois|Chaque semaine|Quotidien ou presque", "Never|Less than monthly|Monthly|Weekly|Daily or almost").split("|")
private val duditYesNo get() = tl("Non|Oui, mais pas l’année passée|Oui, l’année passée", "No|Yes, but not in the past year|Yes, in the past year").split("|")

@Composable
fun DuditScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var started by rememberSaveable { mutableStateOf(false) }
    var answers by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val questions = duditQuestions
    val i = answers.size
    TakoPage({ nav.popBackStack() }) {
        item { SectionHeader(tk("dudit.kicker"), tk("dudit.title"), tk("dudit.privacy"), sf("checklist")) }
        when {
            !started -> item {
                TakoCard(spacing = 12.dp) {
                    Text(tk("dudit.lead"), style = t.bodyMedium, color = p.foreground)
                    Button({ answers = emptyList(); started = true }, Modifier.fillMaxWidth()) { Text(tk("dudit.start")) }
                }
            }
            i < questions.size -> {
                item { LinearProgressIndicator({ i / questions.size.toFloat() }) }
                item {
                    TakoCard(spacing = 12.dp) {
                        Text("${i + 1}/${questions.size}", style = t.labelMedium.bold, color = p.accent)
                        Text(questions[i], style = t.titleMedium, color = p.foreground)
                        // Les deux dernières questions valent 0, 2 ou 4 points.
                        (if (i >= 9) duditYesNo else duditFrequency).forEachIndexed { k, label ->
                            FilledTonalButton({ answers = answers + if (i >= 9) k * 2 else k }, Modifier.fillMaxWidth()) { Text(label) }
                        }
                    }
                }
            }
            else -> item {
                val score = answers.sum()
                Visit(TrophyEvent.DUDIT_DONE)
                val (title, text, c) = when {
                    score <= 5 -> Triple(tl("Faible", "Low"), tl("Tes réponses ne suggèrent pas de trouble de l’usage. Reste honnête avec toi-même si ça change.", "Your answers do not suggest a use disorder. Stay honest with yourself if things change."), p.good)
                    score <= 24 -> Triple(tl("Usage nocif / à risque", "Harmful / risky"), tl("Usage potentiellement nocif. En parler à un professionnel ou un CAARUD / CSAPA peut aider — sans jugement.", "Possible harmful use. Talking with a professional or a harm-reduction service can help — no judgement."), p.warn)
                    else -> Triple(tl("Dépendance probable", "Probable dependence"), tl("Le score est dans la zone souvent associée à une dépendance. Tu n’es pas seul·e : Drogues Info Service 0 800 23 13 13, ou un CSAPA.", "The score is in the range often associated with dependence. You are not alone: Drogues Info Service 0 800 23 13 13, or a local CSAPA."), p.danger)
                }
                TakoCard(tint = c.copy(alpha = 0.2f), spacing = 8.dp) {
                    Text("$score / 44", style = t.displaySmall.copy(fontSize = 36.sp), color = p.foreground)
                    Text(title, style = t.titleLarge, color = c)
                    Text(text, style = t.bodyMedium, color = p.foreground)
                    FilledTonalButton({ answers = emptyList(); started = false }, Modifier.fillMaxWidth()) { Text(tk("dudit.again")) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Astuces

@Composable
fun TipsScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    val today = remember { Tips.ofTheDay() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val list = remember(tab) { Tips.all.filter { it.kind == if (tab == 0) Tip.Kind.CRAVING else Tip.Kind.RDR } }
    Visit(TrophyEvent.TIPS_READ)
    TakoPage({ nav.popBackStack() }, spacing = 12.dp) {
        item {
            SectionHeader(tl("Prendre soin de soi", "Self-care"), tl("Astuces", "Tips"), tl("Pour traverser une envie, et pour consommer avec moins de risques.", "To ride out a craving, and to use with fewer risks."), sf("lightbulb.fill"))
        }
        item {
            TakoCard(tint = p.accent.copy(alpha = 0.18f), spacing = 6.dp) {
                Text(tl("ASTUCE DU JOUR", "TIP OF THE DAY"), style = t.labelSmall.bold, color = p.accent)
                Text("${today.emoji} ${today.title}", style = t.titleLarge, color = p.foreground)
                Text(today.body, style = t.bodyMedium, color = p.foreground)
            }
        }
        item {
            Button({ nav.navigate("surf") }, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
                Icon(sf("water.waves"), null, Modifier.size(21.dp)); Text(" " + tl("J’ai une envie, là, maintenant", "I have a craving right now"), style = t.titleMedium)
            }
        }
        item { Segmented(listOf("Craving", tl("Réduction des risques", "Harm reduction")), tab) { tab = it } }
        items(list, key = { it.id }) { tip ->
            TakoCard(Modifier.animateItem(), padding = 14.dp, radius = 22.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tip.emoji, Modifier.width(40.dp), style = t.headlineSmall, textAlign = TextAlign.Center)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(tip.title, style = t.titleMedium, color = p.foreground); Text(tip.body, style = t.bodySmall, color = p.secondary) }
                }
            }
        }
        item {
            @Composable fun call(text: String, icon: ImageVector, url: String, m: Modifier) = FilledTonalButton({ openLink(ctx, url) }, m, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(icon, null, Modifier.size(16.dp)); Text(" $text", style = t.labelLarge.bold, maxLines = 1)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                call("Drogues Info Service", sf("phone.fill"), "tel:0800231313", Modifier.weight(1.25f))
                call(tl("Urgence 15", "Emergency"), sf("cross.case.fill"), "tel:15", Modifier.weight(1f))
            }
        }
    }
}

/** Exercice guidé : respiration 4-4-6 pendant dix minutes, avec relevé de l'intensité de l'envie. */
@Composable
fun UrgeSurfScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val still = LocalReduceMotion.current
    var time by remember { mutableFloatStateOf(0f) }
    var intensity by rememberSaveable { mutableFloatStateOf(7f) }
    var readings by rememberSaveable { mutableStateOf(listOf<Int>()) }
    LaunchedEffect(Unit) { val start = withFrameNanos { it }; while (true) withFrameNanos { time = (it - start) / 1e9f } }
    val c = time % 14f
    val label = if (c < 4) tl("Inspire…", "Breathe in…") else if (c < 8) tl("Bloque", "Hold") else tl("Expire lentement…", "Breathe out slowly…")
    TakoScreen("", { nav.popBackStack() }) { m ->
        Column(m.fillMaxSize().pageScroll().padding(20.dp), Arrangement.spacedBy(22.dp), Alignment.CenterHorizontally) {
            Text(tl("Surfe sur la vague", "Ride the wave"), style = t.headlineMedium, color = p.foreground)
            Text(tl("L’envie va monter puis redescendre. Tu n’as rien à faire d’autre que respirer.", "The urge will rise then fall. All you need to do is breathe."), Modifier.padding(horizontal = 24.dp), style = t.bodyMedium, color = p.secondary, textAlign = TextAlign.Center)
            Box(Modifier.size(260.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.12f)), Alignment.Center) {
                Canvas(Modifier.size(240.dp)) {
                    val at = time % 14f
                    val k = if (still) 0.8f else if (at < 4) 0.6f + 0.4f * at / 4 else if (at < 8) 1f else 1f - 0.4f * (at - 8) / 6
                    drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = 0.85f), p.accent.copy(alpha = 0.25f)), radius = 130.dp.toPx()), size.minDimension / 2 * k)
                }
                Text(label, style = t.titleLarge, color = Color.White)
            }
            val left = maxOf(0, 600 - time.toInt())
            Text(String.format(Locale.US, "%d:%02d", left / 60, left % 60), style = t.headlineLarge.copy(fontFeatureSettings = "tnum"), color = p.foreground)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tl("Intensité de l’envie : ${intensity.toInt()}/10", "Urge intensity: ${intensity.toInt()}/10"), style = t.titleMedium, color = p.foreground)
                Slider(intensity, { intensity = Math.round(it).toFloat() }, Modifier.padding(horizontal = 24.dp), valueRange = 0f..10f, steps = 9)
                FilledTonalButton({ readings = readings + intensity.toInt() }) { Text(tl("Noter", "Log")) }
                if (readings.size >= 2) Text(
                    if (readings.last() < readings.first()) tl("Elle baisse : ${readings.first()} → ${readings.last()}. Bien joué.", "It’s dropping: ${readings.first()} → ${readings.last()}. Well done.") else tl("Continue, elle va redescendre.", "Keep going, it will come down."),
                    style = t.bodySmall.bold, color = p.accent,
                )
            }
            Spacer(Modifier.size(12.dp))
        }
    }
}
