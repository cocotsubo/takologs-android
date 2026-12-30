package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.BuildConfig
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import kotlinx.coroutines.launch
import org.json.JSONObject

// « À propos », contact et newsletter de l'app iPhone (Features/AboutTakoLogs.swift, Features/Contact.swift).

private class Topic(val icon: String, val title: String, val items: List<String>)

private fun topics() = listOf(
    Topic("book.closed.fill", tl("Journal et sessions", "Journal & sessions"), listOf(
        tl("Ajout d’une prise en quelques gestes : substance, dose, voie, heure, notes.", "Log a dose in a few taps: substance, dose, route, time, notes."),
        tl("Courbes d’effets calées sur les fiches (délai, montée, pic, descente), prises additionnées, appui long pour l’heure et l’intensité.", "Effect curves from the substance cards (onset, come-up, peak, offset), stacked doses, long press for time and intensity."),
        tl("Notes enrichies : titre, gras, souligné, tailles, couleurs, pièces jointes.", "Rich notes: title, bold, underline, sizes, colours, attachments."),
        tl("Interactions dangereuses signalées pendant la session, appui long sur une prise pour redoser ou dupliquer.", "Dangerous interactions flagged during the session, long press a dose to redose or duplicate."),
        tl("Sessions partagées avec tes proches, retrouvées directement dans le journal.", "Sessions shared with friends, right in the journal."),
    )),
    Topic("chart.xyaxis.line", tl("Statistiques", "Statistics"), listOf(
        tl("Stats, tendances, jours sans et plus longue pause.", "Stats, trends, days off and longest break."),
        tl("TakoDay : ton résumé en stories animées (hier, semaine, mois, année…).", "TakoDay: your summary as animated stories (yesterday, week, month, year…)."),
        tl("Tolérance estimée, avec un rappel quand elle est revenue.", "Estimated tolerance, with a reminder when it’s back."),
    )),
    Topic("atom", tl("Savoir et réduction des risques", "Knowledge & harm reduction"), listOf(
        tl("Encyclopédie des substances : dosages, durées, effets, mécanismes, histoire.", "Substance encyclopedia: dosages, durations, effects, mechanisms, history."),
        tl("Comparateur, index des effets, neurotransmetteurs, échelle des dommages.", "Comparison, effects index, neurotransmitters, harm scale."),
        tl("Alertes produits, conseils RdR, kit, tests de pureté, questionnaire DUDIT, aide au sevrage.", "Product alerts, harm reduction tips, kit, purity tests, DUDIT questionnaire, withdrawal help."),
        tl("Blog d’actualité RDR et addictologie, récits d’expériences.", "Harm reduction and addiction news blog, trip reports."),
        tl("TakoAI pour poser tes questions.", "TakoAI to ask your questions."),
    )),
    Topic("pills.fill", tl("Pharmacie", "Pharmacy"), listOf(
        tl("Traitements, stocks, rappels de prise et de rupture.", "Medication, stock, dose and running-out reminders."),
        tl("Notifications de montée, pic, descente et redose pendant une session.", "Come-up, peak, offset and redose notifications during a session."),
    )),
    Topic("apps.iphone", tl("Partout sur ton téléphone", "Across your phone"), listOf(
        tl("Session en cours sur l’écran verrouillé, avec les boutons Prise, Note et Point.", "Current session on the lock screen, with Dose, Note and Check-in buttons."),
        tl("Raccourcis de l’icône et widget de contacts.", "Icon shortcuts and a contacts widget."),
        tl("Synchronisation avec l’app iPhone et le site.", "Sync with the iPhone app and the website."),
    )),
    Topic("paintpalette.fill", tl("Personnalisation", "Personalisation"), listOf(
        tl("${FantasyTheme.entries.size} thèmes avec leur icône d’app (Cuir, Cuir noir, Bolide, Coucher de soleil, Bliss, Skéomorphisme, Aero Glass…).", "${FantasyTheme.entries.size} themes with their app icon (Leather, Black leather, Racer, Sunset, Bliss, Skeuomorphic, Aero Glass…)."),
        tl("Accueil réorganisable, avatars, taille du texte, mode allégé.", "Reorderable home, avatars, text size, lite mode."),
    )),
    Topic("lock.shield.fill", tl("Confidentialité", "Privacy"), listOf(
        tl("Mode Local : tout reste sur le téléphone. Ou TakoCloud pour synchroniser.", "Local mode: everything stays on the phone. Or TakoCloud to sync."),
        tl("Verrouillage par code ou empreinte, journal leurre, sauvegardes et export de tes données.", "Passcode or fingerprint lock, decoy journal, backups and data export."),
    )),
)

@Composable
fun AboutScreen(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    Visit(TrophyEvent.ABOUT_READ)
    TakoPage({ nav.popBackStack() }) {
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                TakoGlyph(64.dp, color = p.accent)
                Text("TakoLogs", style = t.headlineMedium.copy(fontSize = 30.sp).bold, color = p.foreground)
                Text(tl("Le journal de réduction des risques qui t’accompagne, sans jugement.", "The harm reduction journal that has your back, no judgement."), style = t.bodyMedium, color = p.secondary, textAlign = TextAlign.Center)
                Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = t.labelMedium.semi, color = p.secondary)
            }
        }
        items(topics()) { g ->
            TakoCard(radius = 22.dp, padding = 14.dp, spacing = 8.dp) {
                CardTitle(g.title, sf(g.icon))
                g.items.forEach { i ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("•", style = t.bodySmall, color = p.accent)
                        Text(i, style = t.bodySmall, color = p.foreground)
                    }
                }
            }
        }
        item { WideButton(tl("Voir toutes les nouveautés", "See what’s new"), "sparkles.rectangle.stack.fill") { nav.navigate("changelog") } }
        item { WideButton("takologs.com", "globe") { openLink(ctx, TakoWeb.SITE) } }
    }
}

private class Kind(val id: String, val label: String, val icon: String)

@Composable
fun FeedbackScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val scope = rememberCoroutineScope()
    val kinds = listOf(
        Kind("suggestion", "Suggestion", "lightbulb.fill"), Kind("bug", "Bug", "ladybug.fill"), Kind("question", "Question", "questionmark.bubble.fill"),
        Kind("content", tl("Fiche / contenu", "Card / content"), "doc.text.fill"), Kind("other", tl("Autre", "Other"), "envelope.fill"),
    )
    var kind by rememberSaveable { mutableStateOf("suggestion") }
    var subject by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(app.prefs.settings.value.name) }
    var email by rememberSaveable { mutableStateOf(app.account.user.value?.email ?: "") }
    var diagnostics by rememberSaveable { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var sent by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun send() {
        busy = true; error = null
        scope.launch {
            val body = JSONObject().put("kind", kind).put("subject", subject).put("message", message).put("name", name).put("email", email).put("lang", if (L10n.isFrench) "fr" else "en")
            if (diagnostics) body.put("app", TakoWeb.appVersion).put("device", TakoWeb.device)
            runCatching { TakoWeb.call("contact", body) }.onSuccess { sent = true }.onFailure { error = it.message }
            busy = false
        }
    }

    SettingsPage(nav, "TakoLogs", "Contact", "envelope.open.fill") {
        if (sent) {
            item {
                SCard {
                    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                        Icon(sf("checkmark.seal.fill"), null, Modifier.size(54.dp), tint = p.good)
                        Text(tl("Message envoyé, merci !", "Message sent, thank you!"), style = t.titleLarge, color = p.foreground)
                        Text(if (email.isBlank()) tl("Tu n’as pas laissé d’e-mail : on lira ton message sans pouvoir te répondre.", "You left no email: we’ll read your message but can’t reply.") else tl("On te répond à $email dès que possible.", "We’ll reply to $email as soon as we can."),
                            style = t.bodyMedium, color = p.secondary, textAlign = TextAlign.Center)
                        FilledTonalButton({ sent = false; message = ""; subject = "" }) { Text(tl("Écrire un autre message", "Write another message")) }
                    }
                }
            }
            return@SettingsPage
        }
        item {
            SCard(tl("C’est à propos de…", "It’s about…")) {
                AdaptiveGrid(kinds, 100.dp, 8.dp) { k ->
                    val on = kind == k.id
                    val ink = if (on) onAccent(p.accent) else p.foreground
                    Column(
                        Modifier.fillMaxSize().glassClickable(role = Role.RadioButton) { kind = k.id }.clip(RoundedCornerShape(16.dp)).background(p.accent.copy(alpha = if (on) 1f else 0.12f)).padding(vertical = 12.dp, horizontal = 4.dp).semantics { selected = on },
                        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                    ) {
                        Icon(sf(k.icon), null, Modifier.size(23.dp), tint = ink)
                        Text(k.label, style = t.labelMedium.bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Note(when (kind) {
                    "bug" -> tl("Dis ce que tu faisais, ce qui s’est passé et ce que tu attendais.", "Say what you were doing, what happened and what you expected.")
                    "content" -> tl("Une dose, une durée ou une interaction à corriger ? Indique la fiche et ta source.", "A dose, duration or interaction to fix? Name the card and your source.")
                    "question" -> tl("Pour une urgence, appelle le 15 ou le 112 : ce formulaire n’est pas lu en temps réel.", "For an emergency, call 112: this form isn’t read in real time.")
                    else -> tl("Une idée, une envie, un manque ? Tout est lu.", "An idea, a wish, something missing? Everything is read.")
                })
            }
        }
        item {
            SCard(tl("Ton message", "Your message")) {
                OutlinedTextField(subject, { subject = it.take(120) }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Sujet (facultatif)", "Subject (optional)")) }, singleLine = true)
                OutlinedTextField(message, { message = it.take(5000) }, Modifier.fillMaxWidth(), placeholder = { Text(if (kind == "bug") tl("Ex. : en thème Skéomorphisme, la barre du bas…", "E.g. in the Skeuomorphism theme, the bottom bar…") else tl("Écris ici…", "Write here…")) },
                    textStyle = t.bodyLarge, minLines = 7, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                Text("${message.length} / 5000", Modifier.fillMaxWidth(), style = t.labelSmall, color = p.secondary, textAlign = TextAlign.End)
            }
        }
        item {
            SCard(tl("Pour te répondre", "So we can reply")) {
                OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Prénom ou pseudo (facultatif)", "Name (optional)")) }, singleLine = true)
                OutlinedTextField(email, { email = it.trim() }, Modifier.fillMaxWidth(), placeholder = { Text(tl("E-mail (facultatif)", "Email (optional)")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false))
                ToggleRow(tl("Joindre la version de l’app et le modèle du téléphone", "Attach app version and phone model"), null, diagnostics) { diagnostics = it }
                Note(tl("Rien de ton journal n’est envoyé : seulement ce que tu écris ici.", "Nothing from your journal is sent: only what you write here."))
            }
        }
        error?.let { e ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(sf("exclamationmark.triangle.fill"), null, Modifier.size(18.dp), tint = p.danger)
                    Text(e, style = t.bodySmall.semi, color = p.danger)
                }
            }
        }
        item { WideButton(if (busy) tl("Envoi…", "Sending…") else tl("Envoyer", "Send"), "paperplane.fill", prominent = true, enabled = !busy && message.trim().length >= 5) { send() } }
    }
}

@Composable
fun NewsletterScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var subscribed by remember { mutableStateOf(app.prefs.newsletter) }
    var email by rememberSaveable { mutableStateOf(app.account.user.value?.email ?: "") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    SettingsPage(nav, "TakoLogs", "Newsletter", "envelope.badge.fill") {
        item {
            SCard(tl("Newsletter TakoLogs", "TakoLogs newsletter"), "envelope.badge.fill") {
                if (subscribed.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(sf("checkmark.circle.fill"), null, Modifier.size(20.dp), tint = p.good)
                        Text(tl("Abonné·e avec $subscribed", "Subscribed as $subscribed"), style = t.bodyMedium.semi, color = p.good)
                    }
                    Note(tl("Pour te désabonner, utilise le lien en bas de chaque e-mail.", "To unsubscribe, use the link at the bottom of any email."))
                } else {
                    Note(tl("Un article choisi, les alertes labo, tes rendez-vous TakoDay et les nouveautés de l’app. De temps en temps, jamais de pub.", "A hand-picked article, lab alerts, TakoDay reminders and app news. Now and then, never ads."))
                    OutlinedTextField(email, { email = it.trim() }, Modifier.fillMaxWidth(), placeholder = { Text(tl("ton@email.fr", "you@email.com")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false))
                    WideButton(if (busy) tl("Envoi…", "Sending…") else tl("S’abonner", "Subscribe"), prominent = true, enabled = !busy && '@' in email) {
                        busy = true
                        scope.launch {
                            val mail = email.lowercase()
                            runCatching { TakoWeb.call("newsletter/subscribe", JSONObject().put("email", mail).put("lang", if (L10n.isFrench) "fr" else "en").put("source", "app")) }
                                .onSuccess { r -> app.prefs.newsletter = mail; subscribed = mail; message = if (r.optBoolean("already")) tl("Tu étais déjà abonné·e.", "You were already subscribed.") else tl("C’est noté ! Un e-mail de bienvenue arrive.", "Done! A welcome email is on its way.") }
                                .onFailure { message = it.message }
                            busy = false
                        }
                    }
                }
                message?.let { Text(it, style = t.labelMedium.semi, color = p.secondary) }
            }
        }
        item {
            SCard(tl("Dans chaque édition", "In every issue")) {
                listOf(
                    "newspaper.fill" to tl("Un article à lire, choisi dans le blog RdR", "One article to read, from the harm-reduction blog"),
                    "chart.bar.fill" to tl("TakoLogs en chiffres et un rappel de ton TakoDay", "TakoLogs in numbers and a TakoDay reminder"),
                    "bell.badge.fill" to tl("Les alertes et notifications importantes", "Important alerts and notifications"),
                    "person.2.fill" to tl("Une story de la communauté", "A community story"),
                    "sparkles" to tl("Les mises à jour de l’app, fonction par fonction", "App updates, feature by feature"),
                    "testtube.2" to tl("Une invitation au programme bêta", "An invitation to the beta programme"),
                ).forEach { (i, text) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(24.dp), Alignment.Center) { Icon(sf(i), null, Modifier.size(20.dp), tint = p.accent) }
                        Text(text, style = t.bodyMedium, color = p.foreground)
                    }
                }
            }
        }
        item { WideButton(tl("Lire la dernière édition", "Read the latest issue"), "safari.fill") { openLink(ctx, TakoWeb.NEWSLETTER) } }
    }
}
