package com.takohelp.takologs.ui.kit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.ui.CardTitle
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoPage
import com.takohelp.takologs.ui.bold
import com.takohelp.takologs.ui.glassClickable
import com.takohelp.takologs.ui.semi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// Pages de réglages de l'app iPhone : pastille et grand titre, puis des cartes de verre.

@Composable
fun SettingsPage(nav: NavHostController, kicker: String, title: String, icon: String, subtitle: String? = null, content: LazyListScope.() -> Unit) =
    TakoPage({ nav.popBackStack() }) { item { SectionHeader(kicker, title, subtitle, sf(icon)) }; content() }

@Composable
fun SCard(title: String? = null, icon: String? = null, trailing: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    TakoCard(spacing = 12.dp) { if (title != null) CardTitle(title, icon?.let(::sf), trailing); content() }

/** Explication en petit sous un réglage. */
@Composable
fun Note(text: String, color: Color = LocalPalette.current.secondary) = Text(text, style = MaterialTheme.typography.labelMedium, color = color)

/** Réglage oui/non : toute la ligne est touchable. */
@Composable
fun ToggleRow(title: String, subtitle: String? = null, value: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().toggleable(value, remember { MutableInteractionSource() }, null, enabled, Role.Switch, onChange).heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = p.foreground)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = p.secondary)
        }
        Switch(value, null, enabled = enabled)
    }
}

/** Curseur avec son nom et sa valeur. */
@Composable
fun SliderRow(text: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String? = null, steps: Int = 0, onChange: (Float) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.semi, color = p.foreground)
            if (shown != null) Text(shown, style = MaterialTheme.typography.labelMedium, color = p.secondary)
        }
        Slider(value.coerceIn(range), onChange, Modifier.fillMaxWidth(), valueRange = range, steps = steps)
    }
}

/** Choix par segments avec un titre facultatif. */
@Composable
fun <T> SegmentedRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) =
    Segmented(options.map { it.second }, options.indexOfFirst { it.first == selected }.coerceAtLeast(0), Modifier.fillMaxWidth()) { onSelect(options[it].first) }

/** Ligne d'une carte qui ouvre une autre page. */
@Composable
fun LinkRow(icon: String, text: String, subtitle: String? = null, color: Color? = null, chevron: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().glassClickable(scale = 1.01f, onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(sf(icon), null, Modifier.width(26.dp).size(21.dp), tint = color ?: p.accent)
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyMedium.semi, color = color ?: p.foreground)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = p.secondary)
        }
        if (chevron) Icon(sf("chevron.right"), null, Modifier.size(18.dp), tint = p.secondary)
    }
}

/** Carte entière qui ouvre une page : icône d'accent, titre, explication, chevron. */
@Composable
fun LinkCard(icon: String, title: String, subtitle: String? = null, radius: Int? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    TakoCard(onClick = onClick, radius = radius?.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(sf(icon), null, Modifier.size(26.dp), tint = p.accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = p.foreground)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = p.secondary)
            }
            Icon(sf("chevron.right"), null, Modifier.size(20.dp), tint = p.secondary)
        }
    }
}

/** Valeur choisie dans un menu, seule : texte d'accent et double chevron, comme un sélecteur d'iOS. */
@Composable
fun <T> MenuPick(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.heightIn(min = 34.dp).glassClickable(role = Role.DropdownList, scale = 1.03f) { open = true }, Alignment.CenterStart) { MenuValue(options, selected, open, { open = false }, onSelect) }
}

@Composable
private fun <T> MenuValue(options: List<Pair<T, String>>, selected: T, open: Boolean, close: () -> Unit, onSelect: (T) -> Unit) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(options.firstOrNull { it.first == selected }?.second.orEmpty(), Modifier.weight(1f, false), style = MaterialTheme.typography.bodyLarge, color = p.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(sf("chevron.up.chevron.down"), null, Modifier.size(17.dp), tint = p.accent)
    }
    DropdownMenu(open, close) {
        options.forEach { (v, label) -> DropdownMenuItem({ Text(label) }, { close(); onSelect(v) }, trailingIcon = if (v == selected) ({ Icon(sf("checkmark"), null, Modifier.size(18.dp), tint = p.accent) }) else null) }
    }
}

/** Choix dans un menu, sur une ligne de carte. */
@Composable
fun <T> PickRow(text: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 34.dp).glassClickable(role = Role.DropdownList, scale = 1.01f) { open = true }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = LocalPalette.current.foreground)
        Box { MenuValue(options, selected, open, { open = false }, onSelect) }
    }
}

/** Nombre réglé par − et +. */
@Composable
fun StepRow(text: String, value: Int, range: IntRange, step: Int = 1, onChange: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = LocalPalette.current.foreground)
    StepperButtons(value.toDouble(), step.toDouble(), range.first.toDouble()..range.last.toDouble()) { onChange(it.toInt()) }
}

/** Grille à colonnes égales, aussi nombreuses que la largeur le permet ; les cases d'une ligne ont la même hauteur. */
@Composable
fun <T> AdaptiveGrid(items: List<T>, min: Dp, spacing: Dp, cell: @Composable (T) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val n = ((maxWidth + spacing) / (min + spacing)).toInt().coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        items.chunked(n).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(spacing)) {
                row.forEach { i -> Box(Modifier.weight(1f).fillMaxHeight()) { cell(i) } }
                repeat(n - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Ouvre le choix d'une photo du téléphone ; `onPick` reçoit ses octets, hors du fil principal. */
@Composable
fun rememberPhotoPicker(onPick: suspend (ByteArray) -> Unit): () -> Unit {
    val app = TakoApp.instance
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) app.appScope.launch(Dispatchers.IO) { runCatching { app.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()?.let { onPick(it) } }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** Icône et texte d'un bouton. */
@Composable
fun RowScope.Label(text: String, icon: String?) {
    if (icon != null) Icon(sf(icon), null, Modifier.padding(end = 7.dp).size(19.dp))
    Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
}

/** Bouton de verre sur toute la largeur. */
@Composable
fun WideButton(text: String, icon: String? = null, prominent: Boolean = false, destructive: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    if (prominent) Button(onClick, Modifier.fillMaxWidth(), enabled) { Label(text, icon) }
    else FilledTonalButton(onClick, Modifier.fillMaxWidth(), enabled) {
        if (destructive) { if (icon != null) Icon(sf(icon), null, Modifier.padding(end = 7.dp).size(19.dp), tint = p.danger); Text(text, color = p.danger) } else Label(text, icon)
    }
}
