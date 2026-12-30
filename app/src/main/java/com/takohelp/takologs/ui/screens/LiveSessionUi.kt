package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.LiveSession
import com.takohelp.takologs.core.fmtElapsed
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.GlassKind
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.MiniCurve
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoGlyph
import com.takohelp.takologs.ui.bold
import com.takohelp.takologs.ui.controlSurface
import com.takohelp.takologs.ui.glassClickable
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.DropdownMenu
import com.takohelp.takologs.ui.kit.DropdownMenuItem
import com.takohelp.takologs.ui.kit.FilledTonalButton
import com.takohelp.takologs.ui.kit.GlassIconButton
import com.takohelp.takologs.ui.kit.onAccent
import com.takohelp.takologs.ui.kit.sf
import kotlinx.coroutines.delay

/** L'heure, rafraîchie à intervalle régulier. */
@Composable
fun rememberNow(everyMs: Long): State<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(everyMs) { while (true) { delay(everyMs); now.longValue = System.currentTimeMillis() } }
    return now
}

/** Chronomètre : seul ce texte se redessine chaque seconde. */
@Composable
private fun Elapsed(from: Long, style: TextStyle, color: Color) {
    val now by rememberNow(1000)
    Text(fmtElapsed(now - from), style = style.copy(fontFeatureSettings = "tnum"), color = color, maxLines = 1)
}

/** Phase de la prise la plus récente encore active. */
fun phaseOf(live: LiveSession, now: Long): String =
    live.active.maxByOrNull { it.ingestion.ingestionTime }?.let { CurveMath.phaseLabel(CurveMath.phase(it.params, (now - it.ingestion.ingestionTime) / 60_000.0)) } ?: tl("Terminé", "Done")

/** Carte complète de la session en cours : courbe, doses, actions. */
@Composable
fun LiveSessionCard(live: LiveSession, now: Long, modifier: Modifier = Modifier, onAdd: () -> Unit, onNote: () -> Unit, onOpen: () -> Unit) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    TakoCard(modifier, tint = p.accent.copy(alpha = 0.18f), spacing = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(sf("waveform.path.ecg"), null, Modifier.size(19.dp), tint = p.accent)
            Text(tk("home.liveTitle"), Modifier.weight(1f), style = t.titleSmall, color = p.accent)
            Text(phaseOf(live, now), Modifier.controlSurface(p, 100.dp, p.accent.copy(alpha = 0.3f)).padding(horizontal = 10.dp, vertical = 4.dp), style = t.labelMedium.bold, color = p.foreground)
        }
        MiniCurve(remember(live, p) { seriesFor(live.shown, p) }, live.start, live.end, now, Modifier.fillMaxWidth().height(120.dp), samples = 90)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L10n.time(live.start), style = t.labelSmall, color = p.secondary)
            Spacer(Modifier.weight(1f))
            Text(tl("depuis ", "for ") + durationText(now - live.start), style = t.labelSmall.bold, color = p.accent)
            Spacer(Modifier.weight(1f))
            Text(tk("active.until", "time" to L10n.time(live.end)), style = t.labelSmall, color = p.secondary)
        }
        ChipFlow(6.dp) {
            live.experience.sortedIngestions.forEach { i -> TakoChip("${emojiOf(i)} ${nameOf(i)}${i.dose?.let { " ${fmtNumber(it)} ${i.doseUnit}" } ?: ""}", color = colorOf(i, p)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onOpen, Modifier.weight(1f)) { Text(tk("home.liveOpen"), style = t.titleSmall) }
            Button(onAdd, contentPadding = PaddingValues(horizontal = 16.dp)) { TakoGlyph(22.dp, color = if (p.fabric != null) onAccent(p.accent) else Color.White) }
            GlassIconButton(onNote, size = 40.dp, label = tl("Ajouter une note", "Add a note")) { Icon(sf("square.and.pencil"), null, Modifier.size(20.dp)) }
        }
    }
}

/** Session en cours suspendue en haut de l'accueil ; se déplie en carte complète. */
@Composable
fun PinnedLiveSession(live: LiveSession, now: Long, onAdd: () -> Unit, onNote: () -> Unit, onOpen: () -> Unit) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    var expanded by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    if (expanded) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LiveSessionCard(live, now, onAdd = onAdd, onNote = onNote, onOpen = onOpen)
            Row(
                Modifier.glassClickable { expanded = false }.controlSurface(p, 100.dp, kind = GlassKind.BAR).padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) { Icon(sf("chevron.up"), null, Modifier.size(16.dp)); Text(tl("Réduire", "Collapse"), style = t.labelMedium.bold) }
        }
        return
    }
    Box {
        Row(
            Modifier.fillMaxWidth().controlSurface(p, 24.dp, p.accent.copy(alpha = 0.18f), GlassKind.BAR).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.weight(1f).glassClickable(scale = 1f, onLongClick = { menu = true }, onClick = onOpen), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniCurve(remember(live, p) { seriesFor(live.shown, p) }, live.start, live.end, now, Modifier.size(72.dp, 34.dp), samples = 48)
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(p.accent))
                        Text(tk("home.liveTitle"), style = t.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row {
                        Elapsed(live.start, t.labelMedium, p.secondary)
                        Text(" · ${phaseOf(live, now)}", style = t.labelMedium, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            GlassIconButton(onAdd, size = 38.dp, prominent = true, label = tl("Ajouter une prise à la session", "Add a dose to the session")) { TakoGlyph(21.dp) }
            Icon(sf("chevron.down"), tl("Déplier la session", "Expand the session"), Modifier.glassClickable { expanded = true }.padding(vertical = 6.dp).size(24.dp), tint = p.foreground)
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text(tl("Ne plus suspendre cette barre", "Stop pinning this bar")) }, { menu = false; TakoApp.instance.prefs.update { it.copy(pinLive = false) } }, leadingIcon = { Icon(sf("pin.slash"), null) })
        }
    }
}

/** Aucune session : dernière session et bouton pour noter une prise. */
@Composable
fun NoLiveSession(last: String?, onAdd: () -> Unit) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    TakoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(com.takohelp.takologs.ui.TakoIcons.MoonStars, null, Modifier.size(25.dp), tint = p.accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tk("home.liveEmpty"), style = t.titleMedium, color = p.foreground)
                if (last != null) Text(tl("Dernière : ", "Last: ") + last, style = t.labelMedium, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(0.dp))
            Box(
                Modifier.glassClickable(label = tk("fab.add"), scale = 1.06f, onClick = onAdd).size(66.dp, 54.dp).controlSurface(p, 100.dp, p.accent, GlassKind.PROMINENT),
                contentAlignment = Alignment.Center,
            ) { TakoGlyph(24.dp, color = if (p.fabric != null) onAccent(p.accent) else Color.White) }
        }
    }
}
