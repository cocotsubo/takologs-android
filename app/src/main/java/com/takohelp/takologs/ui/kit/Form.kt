package com.takohelp.takologs.ui.kit

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tl
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.cardSurface

// Pages de réglages au style des formulaires d'iOS : groupes arrondis, titre au-dessus, explication dessous.

@Composable
fun FormSection(header: String? = null, footer: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (header != null) Text(header, Modifier.padding(horizontal = 16.dp).semantics { heading() }, style = t.titleSmall, color = p.secondary)
        Column(Modifier.fillMaxWidth().cardSurface(p, p.radius).padding(vertical = 4.dp), content = content)
        if (footer != null) Text(footer, Modifier.padding(horizontal = 16.dp), style = t.bodySmall, color = p.secondary)
    }
}

/** Filet entre deux lignes d'un groupe. */
@Composable
fun FormDivider(start: Int = 16) = Box(Modifier.padding(start = start.dp, end = 16.dp).fillMaxWidth().height(0.6.dp).background(LocalPalette.current.foreground.copy(alpha = 0.12f)))

/** Ligne d'un groupe : icône, texte, puis valeur, chevron ou commande. */
@Composable
fun FormRow(
    text: String, subtitle: String? = null, icon: ImageVector? = null, emoji: String? = null, value: String? = null, color: Color? = null, chevron: Boolean = false,
    onClick: (() -> Unit)? = null, trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(21.dp), tint = color ?: p.accent)
        if (emoji != null) Text(emoji, style = t.titleLarge)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text, style = t.bodyLarge, color = color ?: p.foreground)
            if (subtitle != null) Text(subtitle, style = t.bodySmall, color = p.secondary)
        }
        if (value != null) Text(value, style = t.bodyLarge, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing?.invoke(this)
        if (chevron) Icon(sf("chevron.right"), null, Modifier.size(18.dp), tint = p.foreground.copy(alpha = 0.3f))
    }
}

@Composable
fun FormToggle(text: String, checked: Boolean, subtitle: String? = null, icon: ImageVector? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    FormRow(text, subtitle, icon, onClick = if (enabled) ({ onChange(!checked) }) else null) { Switch(checked, if (enabled) onChange else null, enabled = enabled) }

/** Choix dans un menu : la valeur courante est à droite, comme un sélecteur d'iOS. */
@Composable
fun <T> FormPicker(text: String, options: List<Pair<T, String>>, selected: T, subtitle: String? = null, icon: ImageVector? = null, onSelect: (T) -> Unit) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        FormRow(text, subtitle, icon, onClick = { open = true }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(options.firstOrNull { it.first == selected }?.second ?: "", style = MaterialTheme.typography.bodyLarge, color = p.accent, maxLines = 1)
                Icon(sf("chevron.up.chevron.down"), null, Modifier.size(16.dp), tint = p.accent)
            }
        }
        Box(Modifier.align(Alignment.BottomEnd)) {
            DropdownMenu(open, { open = false }) {
                options.forEach { (v, label) ->
                    DropdownMenuItem({ Text(label) }, { open = false; onSelect(v) }, leadingIcon = { if (v == selected) Icon(sf("checkmark"), null, Modifier.size(18.dp)) })
                }
            }
        }
    }
}

/** Champ de saisie nu dans une ligne de formulaire. */
@Composable
fun FormField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier.fillMaxWidth(), lines: IntRange = 1..1,
    keyboard: KeyboardOptions = KeyboardOptions.Default, align: TextAlign = TextAlign.Start, horizontal: Int = 16,
) {
    val p = LocalPalette.current
    val style = MaterialTheme.typography.bodyLarge.copy(color = p.foreground, textAlign = align)
    BasicTextField(
        value, onValueChange, modifier.heightIn(min = 50.dp).padding(horizontal = horizontal.dp, vertical = 14.dp).semantics { contentDescription = placeholder },
        textStyle = style, singleLine = lines.last == 1, minLines = lines.first, maxLines = lines.last, keyboardOptions = keyboard, cursorBrush = SolidColor(p.accent),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(placeholder, Modifier.fillMaxWidth(), style = style, color = p.secondary.copy(alpha = 0.6f)); inner() } },
    )
}

/** Nombre aligné à droite, avec son unité. Le texte tapé reste tel quel ; une saisie vide vaut 0. */
@Composable
fun FormNumber(text: String, value: Double, unit: String = "", icon: ImageVector? = null, onChange: (Double) -> Unit) {
    var typed by remember { mutableStateOf(if (value == 0.0) "" else fmtNumber(value)) }
    LaunchedEffect(value) { if (decimal(typed) != value) typed = if (value == 0.0) "" else fmtNumber(value) }
    FormRow(text, icon = icon) {
        FormField(typed, { typed = it; onChange(decimal(it)) }, "0", Modifier.width(90.dp), keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal), align = TextAlign.End, horizontal = 0)
        if (unit.isNotEmpty()) Text(unit, style = MaterialTheme.typography.bodyLarge, color = LocalPalette.current.secondary)
    }
}

/** Compteur « − | + » à droite du texte. */
@Composable
fun FormStepper(text: String, value: Double, step: Double, range: ClosedFloatingPointRange<Double>, subtitle: String? = null, icon: ImageVector? = null, onChange: (Double) -> Unit) = FormRow(text, subtitle, icon) { StepperButtons(value, step, range, onChange) }

@Composable
fun StepperButtons(value: Double, step: Double, range: ClosedFloatingPointRange<Double>, onChange: (Double) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.clip(CircleShape).background(p.foreground.copy(alpha = 0.09f)), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun half(icon: String, label: String, to: Double) {
            val on = to in range
            Box(Modifier.clickable(enabled = on, onClickLabel = label) { onChange(to) }.size(46.dp, 34.dp), Alignment.Center) { Icon(sf(icon), label, Modifier.size(18.dp), tint = p.foreground.copy(alpha = if (on) 1f else 0.3f)) }
        }
        half("minus", tl("Moins", "Less"), value - step)
        Box(Modifier.width(1.dp).height(18.dp).background(p.foreground.copy(alpha = 0.2f)))
        half("plus", tl("Plus", "More"), value + step)
    }
}

/** Carte repliable : titre et chevron, contenu au toucher. */
@Composable
fun Disclosure(title: String, open: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    var shown by rememberSaveable(title) { mutableStateOf(open) }
    val turn by animateFloatAsState(if (shown) 90f else 0f, label = "chevron")
    val state = if (shown) tl("Ouvert", "Expanded") else tl("Fermé", "Collapsed")
    Column(Modifier.fillMaxWidth().cardSurface(p, p.radius).clickable(remember { MutableInteractionSource() }, null) { shown = !shown }.semantics { stateDescription = state }.padding(16.dp).animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = p.foreground)
            Icon(sf("chevron.right"), null, Modifier.size(20.dp).rotate(turn), tint = p.accent)
        }
        if (shown) Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}
