package com.takohelp.takologs.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.HomeLayout
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.QuickButton
import com.takohelp.takologs.core.Route
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.BarButton
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoPage
import com.takohelp.takologs.ui.bold
import com.takohelp.takologs.ui.cardSurface
import com.takohelp.takologs.ui.glassClickable
import com.takohelp.takologs.ui.kit.DropdownMenu
import com.takohelp.takologs.ui.kit.DropdownMenuItem
import com.takohelp.takologs.ui.kit.EdgeRow
import com.takohelp.takologs.ui.kit.FormDivider
import com.takohelp.takologs.ui.kit.FormPicker
import com.takohelp.takologs.ui.kit.FormRow
import com.takohelp.takologs.ui.kit.FormSection
import com.takohelp.takologs.ui.kit.FormToggle
import com.takohelp.takologs.ui.kit.OutlinedTextField
import com.takohelp.takologs.ui.kit.Switch
import com.takohelp.takologs.ui.kit.sf
import kotlinx.coroutines.delay

// Accueil : actions rapides créées par l'utilisateur, et ordre des blocs.

/** Boutons personnels : un appui note la prise, appui long pour modifier ou supprimer. */
@Composable
fun QuickButtonsRow(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val haptic = LocalHapticFeedback.current
    val buttons by app.prefs.quickButtons.collectAsState()
    var added by remember { mutableStateOf<Pair<String, String>?>(null) }
    var menu by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(added) { if (added != null) { delay(6_000); added = null } }

    fun log(b: QuickButton) {
        val s = app.catalog.find(b.substance)
        val ing = Ingestion(
            substanceName = s?.name ?: b.substance, slug = s?.slug, route = b.route, dose = b.dose, doseUnit = b.unit, color = app.prefs.colors.value[s?.slug ?: b.substance],
            notes = "${b.emoji} " + tl("Action rapide : ", "Quick action: ") + b.label,
        )
        app.journal.add(ing, app.journal.recentExperience()?.id)
        app.prefs.recordUse(ing)
        app.trophies.event(TrophyEvent.QUICK_BUTTON)
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        added = ing.id to b.label
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EdgeRow(spacing = 8.dp) {
            buttons.forEach { b ->
                Box {
                    Column(Modifier.glassClickable(onLongClick = { menu = b.id }) { log(b) }.cardSurface(p, 18.dp).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(2.dp)) {
                        Text("${b.emoji} ${b.label}", style = t.titleSmall, color = p.foreground, maxLines = 1)
                        Text(b.subtitle, style = t.labelSmall, color = p.secondary, maxLines = 1)
                    }
                    DropdownMenu(menu == b.id, { menu = null }) {
                        DropdownMenuItem({ Text(tl("Modifier", "Edit")) }, { menu = null; nav.navigate("quickbutton?id=${b.id}") }, leadingIcon = { Icon(sf("pencil"), null) })
                        DropdownMenuItem({ Text(tl("Supprimer", "Delete"), color = p.danger) }, { menu = null; app.prefs.removeQuickButton(b.id) }, leadingIcon = { Icon(sf("trash"), null, tint = p.danger) })
                    }
                }
            }
            Row(
                Modifier.glassClickable { nav.navigate("quickbutton?id=") }.cardSurface(p, 18.dp).padding(horizontal = 14.dp, vertical = 12.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                Icon(sf("plus"), null, Modifier.size(16.dp), tint = p.foreground)
                Text(if (buttons.isEmpty()) tl("Créer une action rapide", "Create a quick action") else tl("Créer", "New"), style = t.labelLarge.bold, color = p.foreground)
            }
        }
        AnimatedVisibility(added != null) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Icon(sf("checkmark.circle.fill"), null, Modifier.size(18.dp), tint = p.accent)
                Text(added?.second.orEmpty() + tl(" ajouté", " added"), Modifier.weight(1f), style = t.labelLarge, color = p.accent)
                Text(tl("Annuler", "Undo"), Modifier.glassClickable { added?.let { app.journal.deleteIngestion(it.first) }; added = null }.padding(vertical = 6.dp), style = t.labelLarge.bold, color = p.accent)
            }
        }
    }
}

/** Création ou modification d'une action rapide. */
@Composable
fun QuickButtonScreen(nav: NavHostController, id: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var b by remember { mutableStateOf(app.prefs.quickButtons.value.firstOrNull { it.id == id } ?: QuickButton()) }
    var dose by remember { mutableStateOf(b.dose?.let { fmtNumber(it) } ?: "") }
    fun save() {
        val s = app.catalog.find(b.substance)
        app.prefs.saveQuickButton(b.copy(dose = dose.replace(',', '.').toDoubleOrNull(), label = b.label.trim().ifEmpty { b.substance.trim() }, substance = s?.name ?: b.substance.trim(), emoji = b.emoji.trim().ifEmpty { "⚡" }))
        app.trophies.event(TrophyEvent.QUICK_BUTTON_CREATED)
        nav.popBackStack()
    }
    TakoPage(
        null, tl("Action rapide", "Quick action"), lead = { BarButton(tk("common.cancel")) { nav.popBackStack() } },
        trail = { BarButton(tk("common.save"), prominent = true, enabled = b.substance.isNotBlank(), onClick = ::save) },
    ) {
        if (b.substance.isEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tl("Idées", "Ideas"), style = t.labelLarge.bold, color = p.secondary)
                EdgeRow(spacing = 8.dp) { QuickButton.ideas.forEach { i -> TakoChip("${i.emoji} ${i.label}") { b = i.copy(id = b.id); dose = i.dose?.let { fmtNumber(it) } ?: "" } } }
            }
        }
        item {
            TakoCard(spacing = 12.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(b.emoji, { b = b.copy(emoji = it) }, Modifier.width(64.dp), textStyle = t.titleLarge.copy(textAlign = TextAlign.Center), singleLine = true)
                    OutlinedTextField(b.label, { b = b.copy(label = it) }, Modifier.weight(1f), placeholder = { Text(tl("Nom du bouton (ex. Joint)", "Button name (e.g. Joint)"), maxLines = 1) }, singleLine = true)
                }
                OutlinedTextField(b.substance, { b = b.copy(substance = it) }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Substance (ex. Cannabis, Nicotine, 3-MMC)", "Substance (e.g. Cannabis, Nicotine)"), maxLines = 1) }, singleLine = true)
                val hits = remember(b.substance) { if (b.substance.length >= 2 && app.catalog.find(b.substance) == null) app.catalog.search(b.substance, limit = 5) else emptyList() }
                hits.forEach { s -> SubstanceRow(s) { b = b.copy(substance = s.name, label = b.label.ifEmpty { s.name }) } }
                OutlinedTextField(dose, { dose = it }, Modifier.fillMaxWidth(), placeholder = { Text("Dose") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        }
        item {
            FormSection {
                FormPicker(tl("Unité", "Unit"), QuickButton.units.map { it to it }, b.unit) { b = b.copy(unit = it) }
                FormDivider()
                FormPicker(tl("Voie", "Route"), Route.all.map { it to Route.label(it) }, b.route) { b = b.copy(route = it) }
            }
        }
        item {
            Text(tl("Un appui sur le bouton ajoute la prise à la session en cours (ou en crée une). Appui long pour modifier ou supprimer.", "Tapping the button adds the dose to the current session (or starts one). Long press to edit or delete."), style = t.labelMedium, color = p.secondary)
        }
    }
}

/** Ordre et visibilité des blocs de l'accueil : la poignée se fait glisser. */
@Composable
fun HomeLayoutScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val s by app.prefs.settings.collectAsState()
    var order by remember { mutableStateOf(HomeLayout.order(s.homeOrder)) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var shift by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableFloatStateOf(1f) }
    val current by rememberUpdatedState(order)
    LaunchedEffect(order) { app.prefs.update { it.copy(homeOrder = if (order == HomeLayout.defaultOrder) emptyList() else order) } }
    Visit(TrophyEvent.CUSTOMIZE_HOME)
    fun move(k: String, by: Int): Boolean {
        val i = order.indexOf(k); val j = i + by
        if (j !in order.indices) return false
        order = order.toMutableList().apply { add(j, removeAt(i)) }
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        return true
    }
    TakoPage(null, tl("Personnaliser l’accueil", "Customize home"), trail = { BarButton(tk("common.close"), prominent = true) { nav.popBackStack() } }, spacing = 22.dp) {
        item {
            FormSection(footer = tl("Désactivée, la session en cours s’affiche comme une carte dans l’accueil au lieu de rester suspendue en haut.", "When off, the current session shows as a card in the home page instead of staying pinned on top.")) {
                FormToggle(tl("Barre de session suspendue en haut", "Pinned session bar on top"), s.pinLive) { v -> app.prefs.update { it.copy(pinLive = v) } }
            }
        }
        item {
            FormSection(tl("Blocs de l’accueil", "Home blocks"), tl("Fais glisser ≡ pour déplacer un bloc ; décoche-le pour le masquer.", "Drag ≡ to move a block; untick it to hide it.")) {
                order.forEachIndexed { i, k ->
                    key(k) {
                        val on = dragged == k
                        Column(
                            Modifier.zIndex(if (on) 1f else 0f).offset { IntOffset(0, if (on) shift.toInt() else 0) }.graphicsLayer { if (on) { scaleX = 1.02f; scaleY = 1.02f } }
                                .onSizeChanged { if (it.height > 0) rowHeight = it.height.toFloat() }
                                .semantics {
                                    customActions = listOf(CustomAccessibilityAction(tl("Monter", "Move up")) { move(k, -1) }, CustomAccessibilityAction(tl("Descendre", "Move down")) { move(k, 1) })
                                },
                        ) {
                            FormRow(HomeLayout.label(k)) {
                                Switch(k !in s.homeHidden, { v -> app.prefs.update { it.copy(homeHidden = if (v) it.homeHidden - k else it.homeHidden + k) } })
                                Icon(
                                    sf("line.3.horizontal"), tl("Déplacer", "Move"),
                                    Modifier.pointerInput(k) {
                                        detectDragGestures(
                                            onDragStart = { dragged = k; shift = 0f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                                            onDragEnd = { dragged = null }, onDragCancel = { dragged = null },
                                        ) { e, d ->
                                            e.consume(); shift += d.y
                                            while (shift > rowHeight / 2 && current.indexOf(k) < current.lastIndex && move(k, 1)) shift -= rowHeight
                                            while (shift < -rowHeight / 2 && current.indexOf(k) > 0 && move(k, -1)) shift += rowHeight
                                        }
                                    }.padding(6.dp).size(22.dp), tint = p.foreground.copy(alpha = 0.35f),
                                )
                            }
                            if (i < order.lastIndex) FormDivider()
                        }
                    }
                }
            }
        }
        if (order != HomeLayout.defaultOrder) item {
            FormSection { FormRow(tl("Rétablir l’ordre d’origine", "Restore default order"), icon = sf("arrow.uturn.backward"), color = p.accent, onClick = { order = HomeLayout.defaultOrder }) }
        }
    }
}
