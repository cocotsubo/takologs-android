package com.takohelp.takologs.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*

/** « Faire un point » : questionnaire rapide, enregistré comme note horodatée de la session. */
@Composable
fun CheckInScreen(nav: NavHostController, expId: String) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    var body by remember { mutableIntStateOf(3) }
    var mind by remember { mutableIntStateOf(3) }
    var comfort by remember { mutableIntStateOf(3) }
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
    fun save() {
        val text = buildString {
            append("📍 " + tl("Point", "Check-in") + " — " + tl("corps", "body") + " $body/5 · " + tl("moral", "mind") + " $mind/5 · " + tl("confort", "comfort") + " $comfort/5")
            if (symptoms.isNotEmpty()) append("\n⚠️ " + list.filter { it.first in symptoms }.joinToString(", ") { it.second })
            if (comment.isNotBlank()) append("\n" + comment.trim())
        }
        app.journal.addNote(expId, TimedNote(text = text)); app.trophies.event(TrophyEvent.NOTE)
        nav.popBackStack()
    }
    TakoPage(null, tl("Faire un point", "Check in"), spacing = 16.dp, lead = { BarButton(tk("common.cancel")) { nav.popBackStack() } }, trail = { BarButton(tk("common.save"), true) { save() } }) {
        item { Faces(tl("Corps", "Body"), "figure.stand", body) { body = it } }
        item { Faces(tl("Moral", "Mind"), "brain.head.profile", mind) { mind = it } }
        item { Faces(tl("Confort", "Comfort"), "sofa.fill", comfort) { comfort = it } }
        item {
            TakoCard(padding = 14.dp, spacing = 10.dp) {
                Text(tl("Effets indésirables", "Unwanted effects"), style = t.titleMedium, color = p.foreground)
                ChipFlow(6.dp) { list.forEach { (k, l) -> TakoChip(l, k in symptoms, if (k in severe) p.danger else null) { symptoms = if (k in symptoms) symptoms - k else symptoms + k } } }
            }
        }
        item {
            AnimatedVisibility(symptoms.any { it in severe }, enter = fadeIn() + scaleIn(initialScale = 0.9f) + expandVertically()) {
                TakoCard(tint = p.danger.copy(alpha = 0.25f), padding = 14.dp, spacing = 10.dp) {
                    CardTitle(tl("Appelle les secours maintenant", "Call emergency services now"), sf("cross.case.fill"))
                    Text(tl("Ces signes peuvent être graves. Ne reste pas seul·e, dis ce qui a été pris et quand.", "These signs can be serious. Don’t stay alone, say what was taken and when."), style = t.bodySmall, color = p.foreground)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("15" to "15 (SAMU)", "112" to "112").forEach { (n, l) ->
                            Button({ ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$n"))) }, Modifier.weight(1f)) { Icon(sf("phone.fill"), null, Modifier.size(18.dp)); Text("  $l", maxLines = 1) }
                        }
                    }
                }
            }
        }
        item {
            Box(Modifier.fillMaxWidth().cardSurface(p, 18.dp)) {
                FormField(comment, { comment = it }, tl("Un mot sur ton état (facultatif)", "A word on how you feel (optional)"), lines = 2..6, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences))
            }
        }
    }
}

@Composable
private fun Faces(title: String, icon: String, value: Int, onChange: (Int) -> Unit) = TakoCard(padding = 14.dp, spacing = 10.dp) {
    val p = LocalPalette.current
    CardTitle(title, sf(icon))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("😣", "😕", "😐", "🙂", "😄").forEachIndexed { i, face ->
            val on = value == i + 1
            val k by animateFloatAsState(if (on) 1f else 0f, spring(0.6f, 420f), label = "face")
            Box(
                Modifier.weight(1f).graphicsLayer { scaleX = 1 + 0.06f * k; scaleY = 1 + 0.06f * k }.glassClickable { onChange(i + 1) }.controlSurface(p, 100.dp, if (on) p.accent.copy(alpha = 0.55f) else null).heightIn(min = 48.dp)
                    .semantics { contentDescription = "$title ${i + 1}/5"; selected = on },
                Alignment.Center,
            ) { Text(face, Modifier.graphicsLayer { val s = 0.72f + 0.28f * k; scaleX = s; scaleY = s }, fontSize = 32.sp, lineHeight = 40.sp) }
        }
    }
}

/** Compte rendu d'une session, section par section (mêmes clés que sur l'iPhone). */
private val SECTIONS get() = listOf(
    "intent" to tl("Intention et état d’esprit", "Intention and mindset"), "setting" to tl("Lieu et entourage", "Setting and company"),
    "onset" to tl("Montée", "Come-up"), "peak" to tl("Pic", "Peak"), "comedown" to tl("Descente", "Come-down"), "after" to tl("Lendemain", "The day after"),
    "difficult" to tl("Moments difficiles", "Difficult moments"), "lessons" to tl("Ce que je referais / ne referais pas", "What I’d do again / not again"),
)

@Composable
fun SessionReportScreen(nav: NavHostController, expId: String) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    val exp = app.journal.experience(expId)
    if (exp == null) { TakoPage({ nav.popBackStack() }) { item { EmptyState(sf("questionmark.circle"), tl("Session introuvable.", "Session not found.")) } }; return }
    var report by remember { mutableStateOf(exp.report) }
    TakoPage(null, tl("Compte rendu", "Report"), spacing = 20.dp, lead = { BarButton(tk("common.cancel")) { nav.popBackStack() } }, trail = {
        BarButton(tk("common.save"), true) {
            app.journal.experience(expId)?.let { e -> app.journal.upsert(e.copy(report = report.filterValues { it.isNotBlank() })) }
            nav.popBackStack()
        }
    }) {
        item { Text(tl("Remplis seulement ce que tu veux. Ce compte rendu reste dans ta session.", "Fill in only what you want. This report stays in your session."), Modifier.padding(horizontal = 16.dp), style = t.bodySmall, color = p.secondary) }
        SECTIONS.forEach { (k, name) ->
            item { FormSection(name) { FormField(report[k] ?: "", { report = report + (k to it) }, "…", lines = 2..10, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences)) } }
        }
        if (report.values.any { it.isNotBlank() }) item {
            FormSection(footer = tl("Pense à retirer les détails qui permettraient de t’identifier avant de publier.", "Remove details that could identify you before posting.")) {
                FormRow(tl("Partager le compte rendu (texte)", "Share the report (text)"), icon = sf("square.and.arrow.up"), color = p.accent, onClick = {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, reportText(exp, report)), null))
                })
            }
        }
    }
}

private fun reportText(e: Experience, report: Map<String, String>) = buildString {
    append(sessionText(e))
    SECTIONS.forEach { (k, name) -> report[k]?.trim()?.takeIf { it.isNotEmpty() }?.let { append("\n$name\n$it\n") } }
    append("\n— " + tl("Compte rendu écrit avec TakoLogs", "Report written with TakoLogs"))
}

/** Titre, date et prises d'une session, en texte. */
internal fun sessionText(e: Experience): String = buildString {
    append("${e.title.ifBlank { "Session" }} — ${L10n.longDate(e.sortedIngestions.firstOrNull()?.ingestionTime ?: e.experienceDate)}\n")
    e.sortedIngestions.forEach { append("• ${nameOf(it)} ${doseText(it)} (${Route.label(Route.normalize(it.route))}) ${L10n.time(it.ingestionTime)}\n") }
}
