package com.takohelp.takologs.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.TimedNote
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoScreen

/** Note horodatée d'une session (heure exacte choisie, modifiable et supprimable). */
@Composable
fun NoteScreen(nav: NavHostController, expId: String, noteId: String?) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val exp = app.journal.experience(expId)
    val existing = exp?.timedNotes?.firstOrNull { it.id == noteId }
    var text by remember { mutableStateOf(existing?.text ?: "") }
    var time by remember { mutableLongStateOf(existing?.time ?: System.currentTimeMillis()) }
    TakoScreen(if (existing != null) tl("Modifier la note", "Edit note") else tl("Nouvelle note", "New note"), { nav.popBackStack() }) { m ->
        Column(m.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (exp == null) { Text(tl("Session introuvable.", "Session not found.")); return@Column }
            Text(exp.title, style = MaterialTheme.typography.titleMedium, color = p.secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { pickDate(ctx, time) { time = it } }) { Text(L10n.shortDate(time)) }
                FilledTonalButton(onClick = { pickTime(ctx, time) { time = it } }) { Text(L10n.time(time)) }
                TextButton(onClick = { time = System.currentTimeMillis() }) { Text(tl("Maintenant", "Now")) }
            }
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 6, label = { Text(tl("Ce que tu ressens, ce qui se passe…", "How you feel, what’s happening…")) })
            existing?.attachments?.takeIf { it.length() > 0 }?.let {
                Text(tl("${it.length()} pièce(s) jointe(s) ajoutée(s) sur l’iPhone (conservées).", "${it.length()} attachment(s) added on iPhone (kept)."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
            }
            Button(onClick = {
                val n = (existing ?: TimedNote(text = "")).copy(text = text.trim(), time = time)
                app.journal.upsert(exp.copy(timedNotes = (exp.timedNotes.filterNot { it.id == n.id } + n).sortedBy { it.time }))
                app.trophies.event(TrophyEvent.NOTE)
                nav.popBackStack()
            }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(tl("Enregistrer", "Save")) }
            if (existing != null) TextButton(onClick = {
                app.journal.upsert(exp.copy(timedNotes = exp.timedNotes.filterNot { it.id == existing.id }))
                nav.popBackStack()
            }) { Text(tl("Supprimer la note", "Delete note"), color = p.danger) }
        }
    }
}

/** « Faire un point » : questionnaire rapide, enregistré comme note horodatée de la session. */
@Composable
fun CheckInScreen(nav: NavHostController, expId: String) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var body by remember { mutableFloatStateOf(3f) }
    var mind by remember { mutableFloatStateOf(3f) }
    var comfort by remember { mutableFloatStateOf(3f) }
    var symptoms by remember { mutableStateOf(setOf<String>()) }
    var comment by remember { mutableStateOf("") }
    val severe = setOf("chest", "breath", "conscious", "seizure", "heat")
    val list = listOf(
        "nausea" to tl("Nausées", "Nausea"), "anxiety" to tl("Anxiété", "Anxiety"), "heart" to tl("Cœur rapide", "Racing heart"),
        "headache" to tl("Mal de tête", "Headache"), "cold" to tl("Frissons", "Chills"), "confused" to tl("Confusion", "Confusion"),
        "chest" to tl("Douleur à la poitrine", "Chest pain"), "breath" to tl("Difficulté à respirer", "Trouble breathing"),
        "heat" to tl("Très chaud, ne transpire plus", "Very hot, no sweating"), "seizure" to tl("Convulsions", "Seizure"),
        "conscious" to tl("Difficile à réveiller", "Hard to wake up"),
    )
    val faces = listOf("😣", "😕", "😐", "🙂", "😄")
    val hasSevere = symptoms.any { it in severe }

    @Composable
    fun scale(label: String, v: Float, set: (Float) -> Unit) {
        TakoCard {
            Row { Text(label, style = MaterialTheme.typography.titleMedium, color = p.foreground, modifier = Modifier.weight(1f)); Text(faces[v.toInt() - 1], style = MaterialTheme.typography.headlineSmall) }
            Slider(v, set, valueRange = 1f..5f, steps = 3)
        }
    }

    TakoScreen(tl("Faire un point", "Check in"), { nav.popBackStack() }) { m ->
        Column(m.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            scale(tl("Corps", "Body"), body) { body = it }
            scale(tl("Moral", "Mind"), mind) { mind = it }
            scale(tl("Confort", "Comfort"), comfort) { comfort = it }
            TakoCard {
                Text(tl("Effets indésirables", "Unwanted effects"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                ChipFlow {
                    list.forEach { (k, l) ->
                        TakoChip(l, k in symptoms, if (k in severe) p.danger else null) { symptoms = if (k in symptoms) symptoms - k else symptoms + k }
                    }
                }
            }
            AnimatedVisibility(hasSevere, enter = fadeIn() + scaleIn()) {
                TakoCard(tint = p.danger) {
                    Text(tl("Appelle les secours maintenant", "Call emergency services now"), style = MaterialTheme.typography.titleMedium, color = p.danger)
                    Text(tl("Ces signes peuvent être graves. Ne reste pas seul·e, dis ce qui a été pris et quand.", "These signs can be serious. Don’t stay alone, say what was taken and when."), color = p.foreground)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:15"))) }, modifier = Modifier.weight(1f)) { Text("15 (SAMU)") }
                        Button(onClick = { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) }, modifier = Modifier.weight(1f)) { Text("112") }
                    }
                }
            }
            OutlinedTextField(comment, { comment = it }, Modifier.fillMaxWidth(), minLines = 2, label = { Text(tl("Un mot sur ton état (facultatif)", "A word on how you feel (optional)")) })
            Button(onClick = {
                val text = buildString {
                    append(tl("Point : ", "Check-in: "))
                    append("${tl("corps", "body")} ${faces[body.toInt() - 1]} · ${tl("moral", "mind")} ${faces[mind.toInt() - 1]} · ${tl("confort", "comfort")} ${faces[comfort.toInt() - 1]}")
                    if (symptoms.isNotEmpty()) append("\n⚠️ " + list.filter { it.first in symptoms }.joinToString(", ") { it.second })
                    if (comment.isNotBlank()) append("\n" + comment.trim())
                }
                app.journal.addNote(expId, TimedNote(text = text)); app.trophies.event(TrophyEvent.NOTE)
                nav.popBackStack()
            }, modifier = Modifier.fillMaxWidth()) { Text(tl("Enregistrer dans la session", "Save to the session")) }
        }
    }
}
