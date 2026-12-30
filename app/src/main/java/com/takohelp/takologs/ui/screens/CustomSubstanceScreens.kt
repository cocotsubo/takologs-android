package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Catalog
import com.takohelp.takologs.core.CustomSubstance
import com.takohelp.takologs.core.Route
import com.takohelp.takologs.core.fmtDuration
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.BarButton
import com.takohelp.takologs.ui.EmptyState
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.TakoPage
import com.takohelp.takologs.ui.kit.AlertDialog
import com.takohelp.takologs.ui.kit.FormColor
import com.takohelp.takologs.ui.kit.FormDivider
import com.takohelp.takologs.ui.kit.FormField
import com.takohelp.takologs.ui.kit.FormNumber
import com.takohelp.takologs.ui.kit.FormPicker
import com.takohelp.takologs.ui.kit.FormRow
import com.takohelp.takologs.ui.kit.FormSection
import com.takohelp.takologs.ui.kit.FormStepper
import com.takohelp.takologs.ui.kit.TextButton
import com.takohelp.takologs.ui.kit.sf
import com.takohelp.takologs.ui.parseHex
import com.takohelp.takologs.ui.toHex

/** Emoji, nom et couleur d'une fiche, repris partout : Logs, sessions, courbes, statistiques, notification. */
@Composable
fun SubstanceStyleScreen(nav: NavHostController, slug: String) {
    val app = TakoApp.instance
    val s = app.catalog.substance(slug)
    val back: () -> Unit = { nav.popBackStack() }
    if (s == null) { TakoPage(back) { item { EmptyState(sf("questionmark.circle"), tk("substance.notFound")) } }; return }
    val p = LocalPalette.current
    var emoji by remember { mutableStateOf(app.prefs.emojis.value[slug] ?: "") }
    var nick by remember { mutableStateOf(app.prefs.nicknames.value[s.name] ?: "") }
    var color by remember { mutableStateOf(parseHex(app.prefs.colorHex(s, s.name) ?: app.catalog.categoryColor(s.category), p.accent)) }
    val before = remember { color }
    TakoPage(null, tk("substance.personnaliser"), spacing = 22.dp, lead = { BarButton(tk("common.cancel"), onClick = back) }, trail = {
        BarButton(tk("common.save"), true) {
            app.prefs.setEmoji(slug, emoji.trim()); app.prefs.setNickname(s.name, nick.trim())
            if (color != before) app.prefs.setColor(slug, color.toHex())
            back()
        }
    }) {
        item { FormSection(tk("substance.editEmoji")) { FormField(emoji, { emoji = firstEmoji(it) }, s.emoji ?: "💊") } }
        item { FormSection(tk("substance.nick")) { FormField(nick, { nick = it }, s.displayName) } }
        item {
            FormSection(tk("add.color")) {
                FormColor(tk("add.color"), color) { color = it }
                if (slug in app.prefs.colors.value) { FormDivider(); FormRow(tl("Couleur d’origine", "Original colour"), color = p.accent, onClick = { app.prefs.setColor(slug, null); back() }) }
            }
        }
    }
}

/** Garde le premier emoji (avec ses variantes) ou deux caractères. */
internal fun firstEmoji(s: String): String {
    val it = java.text.BreakIterator.getCharacterInstance().apply { setText(s.trim()) }
    val end = it.next()
    return if (end == java.text.BreakIterator.DONE) "" else s.trim().substring(0, end)
}

@Composable
fun CustomSubstanceScreen(nav: NavHostController, idArg: String?, nameArg: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val existing = remember { app.catalog.custom.firstOrNull { !idArg.isNullOrBlank() && it.id.equals(idArg, ignoreCase = true) } }
    var c by remember { mutableStateOf(existing ?: CustomSubstance(name = nameArg ?: "")) }
    var confirm by remember { mutableStateOf(false) }
    val clash = remember(c.name) { app.catalog.find(c.name)?.takeIf { !it.isCustom && c.name.isNotBlank() } }
    TakoPage(null, if (existing != null) c.name else tl("Nouvelle substance", "New substance"), spacing = 22.dp, lead = { BarButton(tk("common.cancel")) { nav.popBackStack() } }, trail = {
        BarButton(tk("common.save"), true, c.name.isNotBlank()) {
            app.catalog.saveCustom(app.catalog.custom.filterNot { it.id == c.id } + c.copy(name = c.name.trim(), emoji = c.emoji.ifBlank { "🧪" }))
            nav.popBackStack()
        }
    }) {
        item {
            FormSection(tl("Identité", "Identity")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FormField(c.emoji, { c = c.copy(emoji = firstEmoji(it)) }, "🧪", Modifier.width(60.dp))
                    FormField(c.name, { c = c.copy(name = it) }, tl("Nom", "Name"), Modifier.weight(1f), keyboard = KeyboardOptions(KeyboardCapitalization.Sentences), horizontal = 0)
                }
                FormDivider()
                FormField(c.aliases, { c = c.copy(aliases = it) }, tl("Autres noms (séparés par des virgules)", "Other names (comma-separated)"))
                FormDivider()
                FormColor(tl("Couleur", "Colour"), parseHex(c.color)) { c = c.copy(color = it.toHex()) }
                FormDivider()
                FormPicker(tl("Famille", "Family"), Catalog.categoryOrder.map { it to "${app.catalog.categoryEmoji(it)} ${app.catalog.categoryLabel(it)}" }, c.category) { c = c.copy(category = it) }
                FormDivider()
                FormField(c.description, { c = c.copy(description = it) }, tl("Description (facultatif)", "Description (optional)"), lines = 2..6)
                if (clash != null) Text(
                    tl("Une fiche « ${clash.name} » existe déjà : ta substance personnalisée sera utilisée à sa place pour ce nom.", "A “${clash.name}” card already exists: your custom substance will be used instead for this name."),
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = t.labelMedium, color = p.warn,
                )
            }
        }
        item {
            FormSection(tl("Dosage (facultatif)", "Dosage (optional)")) {
                FormPicker(tl("Voie", "Route"), Route.all.map { it to Route.label(it) }, c.route) { c = c.copy(route = it) }
                FormDivider()
                FormPicker(tl("Unité", "Unit"), listOf("mg", "µg", "g", "ml", "gouttes", "UI").let { l -> if (c.unit in l) l else l + c.unit }.map { it to it }, c.unit) { c = c.copy(unit = it) }
                FormDivider(); FormNumber(tl("Seuil", "Threshold"), c.threshold, c.unit) { c = c.copy(threshold = it) }
                FormDivider(); FormNumber(tl("Léger", "Light"), c.light, c.unit) { c = c.copy(light = it) }
                FormDivider(); FormNumber(tl("Commun", "Common"), c.common, c.unit) { c = c.copy(common = it) }
                FormDivider(); FormNumber(tl("Fort", "Strong"), c.strong, c.unit) { c = c.copy(strong = it) }
                FormDivider(); FormNumber(tl("Lourd", "Heavy"), c.heavy, c.unit) { c = c.copy(heavy = it) }
            }
        }
        item {
            FormSection(tl("Durée (minutes)", "Duration (minutes)")) {
                FormStepper(tl("Montée : ${c.onsetMin.toInt()} min", "Onset: ${c.onsetMin.toInt()} min"), c.onsetMin, 5.0, 1.0..600.0) { c = c.copy(onsetMin = it) }
                FormDivider(); FormStepper(tl("Durée du pic : ${fmtDuration(c.peakMin)}", "Peak lasts: ${fmtDuration(c.peakMin)}"), c.peakMin, 5.0, 5.0..2880.0) { c = c.copy(peakMin = it) }
                FormDivider(); FormStepper(tl("Durée totale : ${fmtDuration(c.totalMin)}", "Total: ${fmtDuration(c.totalMin)}"), c.totalMin, 15.0, 10.0..4320.0) { c = c.copy(totalMin = it) }
                DurationCurve(c.toSubstance(), parseHex(c.color), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(70.dp))
            }
        }
        item { FormSection(tl("Précautions (facultatif)", "Precautions (optional)")) { FormField(c.notes, { c = c.copy(notes = it) }, tl("Interactions, risques, notes…", "Interactions, risks, notes…"), lines = 2..8) } }
        item {
            FormSection {
                Text(tl("Ces informations sont les tiennes : TakoLogs ne les vérifie pas. En cas de doute sur un produit, fais-le analyser et commence par une petite dose.",
                    "This information is yours: TakoLogs doesn’t verify it. If unsure about a product, get it tested and start low."), Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = t.labelMedium, color = p.secondary)
                if (existing != null) { FormDivider(); FormRow(tk("common.delete"), color = p.danger, onClick = { confirm = true }) }
            }
        }
    }
    if (confirm) AlertDialog(
        { confirm = false }, title = { Text(tl("Supprimer cette substance ?", "Delete this substance?")) },
        text = { Text(tl("Les prises déjà notées restent dans ton journal.", "Doses already logged stay in your journal.")) },
        confirmButton = { TextButton({ confirm = false; app.catalog.saveCustom(app.catalog.custom.filterNot { it.id == c.id }); if (!nav.popBackStack("substances", false)) nav.popBackStack() }) { Text(tk("common.delete"), color = p.danger) } },
        dismissButton = { TextButton({ confirm = false }) { Text(tk("common.cancel")) } },
    )
}
