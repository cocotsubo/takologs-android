package com.takohelp.takologs.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.GlassKind
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.controlSurface
import com.takohelp.takologs.ui.glassClickable

/** Champ posé dans une capsule de verre : recherche, question à TakoAI, filtre. */
@Composable
fun GlassField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, icon: ImageVector = sf("magnifyingglass"),
    radius: Dp = 100.dp, tint: Color? = null, horizontal: Dp = 16.dp, vertical: Dp = 14.dp, imeAction: ImeAction = ImeAction.Search, onSubmit: () -> Unit = {},
) {
    val p = LocalPalette.current
    val style = MaterialTheme.typography.bodyLarge
    Row(
        modifier.fillMaxWidth().controlSurface(p, radius, tint, GlassKind.FIELD).padding(horizontal = horizontal, vertical = vertical),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = p.accent)
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = style, color = p.foreground.copy(alpha = if (p.fabric?.texture != null) 0.56f else 0.42f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value, onValueChange, Modifier.fillMaxWidth().semantics { contentDescription = placeholder }, textStyle = style.copy(color = p.foreground), singleLine = true, cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = imeAction), keyboardActions = KeyboardActions { onSubmit() },
            )
        }
        if (value.isNotEmpty()) Icon(sf("xmark.circle.fill"), tl("Effacer", "Clear"), Modifier.glassClickable { onValueChange("") }.size(20.dp), tint = p.secondary)
    }
}

/** Valeur réglée par − / + ou tapée au clavier. */
@Composable
fun ValueField(label: String, text: String, onText: (String) -> Unit, unit: String = "", step: Double = 1.0, range: ClosedFloatingPointRange<Double> = 0.0..10_000.0) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    fun set(d: Double) = onText(fmtNumber(Math.round(((text.replace(',', '.').toDoubleOrNull() ?: 0.0) + d).coerceIn(range) * 100) / 100.0))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = t.labelMedium, color = p.secondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassIconButton({ set(-step) }, label = tl("Diminuer $label", "Decrease $label")) { Icon(sf("minus"), null, Modifier.size(20.dp)) }
            OutlinedTextField(
                text, onText, Modifier.weight(1f).semantics { contentDescription = label }, textStyle = t.bodyLarge.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center), singleLine = true,
                trailingIcon = if (unit.isEmpty()) null else ({ Text(unit, style = t.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = p.secondary) }),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            GlassIconButton({ set(step) }, label = tl("Augmenter $label", "Increase $label")) { Icon(sf("plus"), null, Modifier.size(20.dp)) }
        }
    }
}

/** Nombre tapé, virgule ou point ; 0 si le champ est vide. */
fun decimal(s: String): Double = s.replace(',', '.').trim().toDoubleOrNull() ?: 0.0
