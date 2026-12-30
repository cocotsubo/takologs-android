package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Substance
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.bold
import com.takohelp.takologs.ui.cardSurface
import com.takohelp.takologs.ui.controlSurface
import com.takohelp.takologs.ui.glassClickable
import com.takohelp.takologs.ui.kit.sf
import com.takohelp.takologs.ui.parseHex

/** Couleur d'une substance : choisie par l'utilisateur, sinon celle de la fiche, sinon celle de sa catégorie. */
@Composable
fun substanceColor(s: Substance): Color {
    val app = TakoApp.instance
    val chosen by app.prefs.colors.collectAsState()
    return remember(chosen, s) { parseHex(app.prefs.colorHex(s, s.name) ?: app.catalog.categoryColor(s.category), Color(0xFFA87C45)) }
}

@Composable
fun categoryTint(category: String): Color = parseHex(TakoApp.instance.catalog.categoryColor(category), LocalPalette.current.accent)

/** Emoji dans une pastille de verre teintée. */
@Composable
fun SubstanceBadge(emoji: String, color: Color, size: Dp = 44.dp, modifier: Modifier = Modifier) =
    Box(modifier.size(size).controlSurface(LocalPalette.current, 100.dp, color.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) { Text(emoji, fontSize = (size.value * 0.5f).sp) }

/** Ligne d'une fiche : pastille, nom, classe et catégorie. */
@Composable
fun SubstanceRow(s: Substance, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val favorites by app.prefs.favorites.collectAsState()
    val cat = categoryTint(s.category)
    Row(
        modifier.fillMaxWidth().glassClickable(onClick = onClick).cardSurface(p, 22.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SubstanceBadge(app.prefs.emoji(s, s.name), substanceColor(s))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(app.prefs.displayName(s.name, s), Modifier.weight(1f, false), style = t.titleMedium, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (s.slug in favorites) Icon(sf("star.fill"), null, Modifier.size(14.dp), tint = p.warn)
            }
            Text(s.displayClass, style = t.labelMedium, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(app.catalog.categoryLabel(s.category), Modifier.clip(CircleShape).background(cat.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 4.dp), style = t.labelSmall.bold, color = cat)
    }
}
