package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import com.takohelp.takologs.ui.kit.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.FilledTonalButton
import androidx.compose.material3.Icon
import com.takohelp.takologs.ui.kit.IconButton
import androidx.compose.material3.MaterialTheme
import com.takohelp.takologs.ui.kit.OutlinedTextField
import com.takohelp.takologs.ui.kit.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.AIService
import com.takohelp.takologs.core.ChatTurn
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.norm
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.TakoCard
import kotlinx.coroutines.launch

/** Action proposée par TakoAI : jamais exécutée sans confirmation. */
private data class PendingAction(val label: String, val run: () -> String)

internal val aiHistory = mutableStateListOf<ChatTurn>()
/** Question écrite ailleurs (accueil) : envoyée à l'ouverture de la discussion. */
internal var aiDraft: String? = null
private val actionLog = mutableStateListOf<String>()

@Composable
fun ChatScreen(nav: NavHostController, outer: PaddingValues) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val settings by app.prefs.settings.collectAsState()
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<PendingAction?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    LaunchedEffect(aiHistory.size, pending) { if (aiHistory.isNotEmpty()) listState.animateScrollToItem(aiHistory.size + 1) }

    fun digest(): String {
        if (!settings.aiJournalConsent) return tl("L’utilisateur n’a pas autorisé l’accès à son journal : ne fais aucune supposition sur ses données.", "The user did not allow access to their journal: make no assumption about their data.")
        val sb = StringBuilder(tl("DONNÉES PERSONNELLES (journal, autorisé par l’utilisateur) :\n", "PERSONAL DATA (journal, allowed by the user):\n"))
        if (settings.name.isNotBlank()) sb.append("Prénom : ${settings.name}\n")
        app.journal.liveSession()?.let { l ->
            sb.append(tl("Session en cours : ", "Current session: ") + l.experience.sortedIngestions.joinToString("; ") { "${it.substanceName} ${it.dose?.let { d -> fmtNumber(d) } ?: "?"} ${it.doseUnit} ${it.route} à ${L10n.time(it.ingestionTime)}" } + "\n")
        }
        app.journal.experiences.take(8).forEach { e ->
            sb.append("- ${L10n.shortDate(e.lastActivity)} « ${e.title} » : " + e.ingestions.joinToString(", ") { "${it.substanceName} ${it.dose?.let { d -> fmtNumber(d) } ?: "?"} ${it.doseUnit}" } + "\n")
        }
        return sb.toString()
    }

    /** Commandes reconnues localement (ajouter une prise, créer une session, ouvrir une page). */
    fun localCommand(text: String): Boolean {
        val t = norm(text)
        Regex("^(ajoute|add|note)\\s+([0-9]+(?:[.,][0-9]+)?)\\s*(mg|µg|ug|g|ml)\\s+(?:de |d'|d’|of )?(.+)$").find(t)?.let { m ->
            val dose = m.groupValues[2].replace(',', '.').toDouble()
            val unit = m.groupValues[3].replace("ug", "µg")
            val raw = m.groupValues[4].trim()
            val s = app.catalog.find(raw)
            val name = s?.name ?: raw.replaceFirstChar { it.uppercase() }
            val cur = app.journal.recentExperience()
            pending = PendingAction(tl("Ajouter ${fmtNumber(dose)} $unit de $name ", "Add ${fmtNumber(dose)} $unit of $name ") + (if (cur != null) tl("à la session en cours", "to the current session") else tl("dans une nouvelle session", "in a new session")) + " ?") {
                app.journal.add(Ingestion(substanceName = name, slug = s?.slug, dose = dose, doseUnit = unit, route = s?.doses?.firstOrNull()?.route ?: "Orale"), cur?.id)
                tl("Prise ajoutée : $name ${fmtNumber(dose)} $unit.", "Dose added: $name ${fmtNumber(dose)} $unit.")
            }
            return true
        }
        if (t.startsWith("nouvelle session") || t.startsWith("new session") || t.startsWith("cree une session") || t.startsWith("create a session")) {
            pending = PendingAction(tl("Créer une nouvelle session ?", "Create a new session?")) {
                val e = app.journal.newSession(); nav.navigate("session/${e.id}"); tl("Session créée.", "Session created.")
            }
            return true
        }
        if (t.startsWith("supprime") || t.startsWith("delete") || t.startsWith("efface")) {
            aiHistory.add(ChatTurn(role = "assistant", content = tl("Je ne supprime rien moi-même : ouvre la session concernée et utilise « Supprimer », avec confirmation.", "I don’t delete anything myself: open the session and use “Delete”, with confirmation.")))
            return true
        }
        Regex("^(ouvre|open|va sur|go to|montre|show)\\s+(?:la |le |les |l'|the )?(.+)$").find(t)?.let { m ->
            val target = m.groupValues[2].trim()
            val route = when {
                target.startsWith("stat") -> "stats"
                target.startsWith("pharma") || target.startsWith("medic") -> "pharmacy"
                target.startsWith("sevrage") || target.startsWith("objectif") || target.startsWith("goal") -> "sevrage"
                target.startsWith("tolerance") -> "tolerance"
                target.startsWith("log") || target.startsWith("journal") -> "logs"
                target.startsWith("regl") || target.startsWith("setting") -> "settings"
                target.startsWith("urgence") || target.startsWith("aide") || target.startsWith("help") -> "resources"
                target.startsWith("session") -> app.journal.recentExperience()?.let { "session/${it.id}" } ?: "logs"
                else -> target.removePrefix("fiche ").removePrefix("card ").let { n -> app.catalog.find(n)?.let { "substance/${it.slug}" } }
            }
            if (route != null) {
                actionLog.add("${L10n.time(System.currentTimeMillis())} · ${tl("navigation", "navigation")} → $route")
                nav.navigate(route); return true
            }
        }
        return false
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || busy) return
        input = ""
        aiHistory.add(ChatTurn(role = "user", content = text))
        app.trophies.event(TrophyEvent.ASK_AI)
        if (localCommand(text)) return
        busy = true
        scope.launch {
            val answer = runCatching { AIService.reply(app.account.baseUrl(), aiHistory.toList(), digest()) }
                .getOrElse { tl("TakoAI ne répond pas pour l’instant (connexion ou serveur). Réessaie plus tard. En cas d’urgence : 15 / 112.", "TakoAI isn’t answering right now (connection or server). Try again later. In an emergency call 112.") }
            aiHistory.add(ChatTurn(role = "assistant", content = answer))
            busy = false
        }
    }

    LaunchedEffect(Unit) { aiDraft?.let { aiDraft = null; input = it; send() } }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = outer.calculateBottomPadding()).imePadding()) {
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SectionHeader("TakoAI", tl("Demande à Tako", "Ask Tako"), tl("« ajoute 100 mg de caféine », « ouvre les stats », ou une question.", "“add 100 mg of caffeine”, “open stats”, or any question."))
            }
            item {
                TakoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tl("Accès à mon journal", "Access to my journal"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                            Text(tl("Si activé, un résumé de tes dernières sessions est envoyé au serveur TakoLogs avec ta question, pour des réponses contextualisées. Rien n’est envoyé sinon.",
                                "If on, a summary of your recent sessions is sent to the TakoLogs server with your question, for contextual answers. Nothing is sent otherwise."),
                                style = MaterialTheme.typography.bodySmall, color = p.secondary)
                        }
                        Switch(settings.aiJournalConsent, { v -> app.prefs.update { it.copy(aiJournalConsent = v) } })
                    }
                }
            }
            items(aiHistory, key = { it.id }) { t ->
                val mine = t.role == "user"
                Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Text(
                        t.content, color = if (mine) p.background else p.foreground, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(18.dp)).background(if (mine) p.accent else p.card).padding(12.dp),
                    )
                }
            }
            pending?.let { a ->
                item {
                    TakoCard(tint = p.accent) {
                        Text(a.label, style = MaterialTheme.typography.titleSmall, color = p.foreground)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val msg = a.run(); pending = null
                                actionLog.add("${L10n.time(System.currentTimeMillis())} · $msg")
                                aiHistory.add(ChatTurn(role = "assistant", content = msg))
                            }) { Text(tl("Confirmer", "Confirm")) }
                            FilledTonalButton(onClick = { pending = null; aiHistory.add(ChatTurn(role = "assistant", content = tl("D’accord, je ne fais rien.", "OK, I won’t do anything."))) }) { Text(tl("Annuler", "Cancel")) }
                        }
                    }
                }
            }
            if (busy) item { Text("Tako réfléchit…", color = p.secondary) }
            if (actionLog.isNotEmpty()) item {
                TakoCard {
                    Text(tl("Journal des actions de TakoAI", "TakoAI action log"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                    actionLog.takeLast(10).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = p.secondary) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text(tl("Écris à Tako…", "Message Tako…")) }, maxLines = 4)
            IconButton(onClick = { send() }, enabled = input.isNotBlank() && !busy) { Icon(Icons.AutoMirrored.Filled.Send, tl("Envoyer", "Send"), tint = p.accent) }
        }
    }
}
