package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.CannabisForm
import com.takohelp.takologs.core.CoffeeChoice
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.QuickEntry
import com.takohelp.takologs.core.Route
import com.takohelp.takologs.core.fmtDuration
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.NumberStepper
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.cardSurface

@Composable
fun ScrollRow(spacing: Int = 8, content: @Composable () -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(spacing.dp), verticalAlignment = Alignment.CenterVertically) { content() }

/** Heure de prise, ou intervalle : `end` null = prise ponctuelle. Sert à l'ajout et à la modification. */
@Composable
fun IntakeTimeFields(time: Long, onTime: (Long) -> Unit, end: Long?, onEnd: (Long?) -> Unit, showNow: Boolean = true) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    // La fin suit le début : la durée choisie ne change pas quand on corrige l'heure de départ.
    fun moveStart(t: Long) { onTime(t); if (end != null) onEnd(t + (end - time)) }
    Text(if (end == null) tl("Heure de prise", "Time taken") else tl("Début", "Start"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
    ScrollRow {
        FilledTonalButton(onClick = { pickDate(ctx, time, ::moveStart) }) { Text(L10n.shortDate(time)) }
        FilledTonalButton(onClick = { pickTime(ctx, time, ::moveStart) }) { Text(L10n.time(time)) }
        if (showNow) TextButton(onClick = { moveStart(System.currentTimeMillis()) }) { Text(tl("Maintenant", "Now")) }
    }
    Row(
        Modifier.fillMaxWidth().toggleable(end != null, role = Role.Switch) { onEnd(if (it) time + 30 * 60_000 else null) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(tl("Prise étalée dans le temps", "Spread over time"), style = MaterialTheme.typography.bodyLarge, color = p.foreground, modifier = Modifier.weight(1f))
        Switch(end != null, null)
    }
    if (end != null) {
        val minutes = ((end - time) / 60_000).toInt()
        Text(tl("Fin", "End"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
        // Une fin avant le début est refusée : elle passe au lendemain (un verre fini à 0 h 20).
        fun setEnd(t: Long) { var e = t; while (e <= time) e += 86_400_000; onEnd(e) }
        ScrollRow {
            FilledTonalButton(onClick = { pickDate(ctx, end, ::setEnd) }) { Text(L10n.shortDate(end)) }
            FilledTonalButton(onClick = { pickTime(ctx, end, ::setEnd) }) { Text(L10n.time(end)) }
        }
        ScrollRow(6) {
            listOf(15, 30, 45, 60, 90, 120).forEach { m -> TakoChip(fmtDuration(m.toDouble()), minutes == m) { onEnd(time + m * 60_000L) } }
        }
        Text(
            tl("Ex. un verre bu de ${L10n.time(time)} à ${L10n.time(end)} : la courbe monte plus doucement et dure plus longtemps.",
                "E.g. a drink from ${L10n.time(time)} to ${L10n.time(end)}: the curve rises more slowly and lasts longer."),
            style = MaterialTheme.typography.bodySmall, color = p.secondary,
        )
    }
}

/** Carte « Café et thé » : marque, format, nombre de tasses → mg. */
@Composable
fun CoffeeCard(onDose: (Double) -> Unit, notes: String, onNotes: (String) -> Unit) {
    val p = LocalPalette.current
    val all = remember { CoffeeChoice.all }
    val groups = remember { all.map { it.group }.distinct() }
    var group by remember { mutableStateOf(groups.first()) }
    var choice by remember { mutableStateOf<CoffeeChoice?>(null) }
    var cups by remember { mutableIntStateOf(1) }
    fun apply(c: CoffeeChoice, n: Int) { choice = c; cups = n; onDose(c.dose(n)); onNotes(CoffeeChoice.retag(notes, c.tag(n))) }
    TakoCard {
        Text("☕️ " + tl("Café et thé", "Coffee and tea"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
        ScrollRow { groups.forEach { g -> TakoChip(g, group == g) { group = g } } }
        ScrollRow {
            all.filter { it.group == group }.forEach { c ->
                val on = choice == c
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier.clip(shape).background(if (on) p.accent.copy(alpha = 0.28f) else p.foreground.copy(alpha = 0.07f))
                        .border(1.5.dp, if (on) p.accent else Color.Transparent, shape)
                        .clickable { apply(c, cups) }.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text("${c.emoji} ${c.name}", style = MaterialTheme.typography.titleSmall, color = p.foreground)
                    Text(c.label, style = MaterialTheme.typography.bodySmall, color = p.secondary)
                }
            }
        }
        choice?.let { c ->
            NumberStepper(c.name, cups.toDouble(), 1.0, 1.0, 10.0) { apply(c, it.toInt()) }
            val mg = fmtNumber(c.dose(cups))
            Text(
                if (c.lo == c.hi) tl("≈ $mg mg de caféine", "≈ $mg mg of caffeine")
                else tl("≈ $mg mg (entre ${fmtNumber(c.lo * cups)} et ${fmtNumber(c.hi * cups)} mg selon la variété)", "≈ $mg mg (${fmtNumber(c.lo * cups)}–${fmtNumber(c.hi * cups)} mg depending on the blend)"),
                style = MaterialTheme.typography.titleSmall, color = p.accent,
            )
        }
        Text(tl("Sources : EFSA, Nespresso, Starbucks (tailles US). La teneur varie selon le café et la préparation.",
            "Sources: EFSA, Nespresso, Starbucks (US sizes). Content varies with the coffee and how it's made."),
            style = MaterialTheme.typography.bodySmall, color = p.secondary)
    }
}

/** Carte « Forme » dans l'ajout de cannabis ou de THC : règle la voie et ajoute la forme à la note. */
@Composable
fun CannabisFormCard(onRoute: (String) -> Unit, notes: String, onNotes: (String) -> Unit) {
    val p = LocalPalette.current
    val all = remember { CannabisForm.all }
    var form by remember { mutableStateOf<CannabisForm?>(null) }
    TakoCard {
        Text("🌿 " + tl("Forme", "Form"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
        ScrollRow { all.forEach { f -> TakoChip(f.name, form == f) { form = f; onRoute(f.route); onNotes(CannabisForm.retag(notes, f)) } } }
        form?.let { f ->
            val c = when { f.potency >= 4 -> p.danger; f.potency == 3 -> p.warn; else -> p.good }
            Text(f.detail, style = MaterialTheme.typography.titleSmall, color = p.foreground)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                for (i in 1..4) Box(Modifier.width(22.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (i <= f.potency) c else p.foreground.copy(alpha = 0.12f)))
                Text(f.potencyLabel, style = MaterialTheme.typography.labelLarge, color = c, modifier = Modifier.padding(start = 4.dp))
            }
            Text(f.tip, style = MaterialTheme.typography.bodySmall, color = p.secondary)
        }
    }
}

/** Reprise rapide : dernière prise, puis substances fréquentes avec leur dernière dose. */
@Composable
fun QuickHistoryStrip(entries: List<QuickEntry>, onPick: (QuickEntry) -> Unit) {
    if (entries.isEmpty()) return
    val p = LocalPalette.current
    val prefs = TakoApp.instance.prefs
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tl("Reprendre une saisie", "Log again"), style = MaterialTheme.typography.titleSmall, color = p.secondary)
        ScrollRow(10) {
            entries.forEach { e ->
                Row(
                    Modifier.cardSurface(p, 18.dp).clickable { onPick(e) }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(prefs.emoji(e.substance, e.name), fontSize = 26.sp)
                    Column {
                        Text(prefs.displayName(e.name, e.substance), style = MaterialTheme.typography.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((if (e.isLast) tl("Dernière · ", "Last · ") else "") + (e.dose?.let { "${fmtNumber(it)} ${e.unit}" } ?: "–") + " · " + Route.label(e.route),
                            style = MaterialTheme.typography.bodySmall, color = p.secondary, maxLines = 1)
                    }
                }
            }
        }
        Text(tl("Préremplit le formulaire avec ta dernière saisie : tu vérifies l'heure et la dose avant d'ajouter.",
            "Prefills the form with your last entry: check the time and dose before adding."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
    }
}
