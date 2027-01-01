package com.takohelp.takologs.ui.screens

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.BuildConfig
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.CrashLog
import com.takohelp.takologs.core.Disguise
import com.takohelp.takologs.core.Http
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.LiveConfig
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.notify.Notifier
import com.takohelp.takologs.notify.Planner
import com.takohelp.takologs.ui.FantasyTheme
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.kit.LinkRow
import com.takohelp.takologs.ui.kit.Note
import com.takohelp.takologs.ui.kit.SCard
import com.takohelp.takologs.ui.kit.SettingsPage
import com.takohelp.takologs.ui.kit.ToggleRow
import com.takohelp.takologs.ui.kit.WideButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Texte technique : chasse fixe, sélectionnable, défile de côté plutôt que de se couper. */
@Composable
private fun Mono(text: String) {
    val p = LocalPalette.current
    SelectionContainer {
        Text(
            text, Modifier.fillMaxWidth().background(p.foreground.copy(alpha = 0.06f), RoundedCornerShape(12.dp)).padding(10.dp).horizontalScroll(rememberScrollState()),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp), color = p.foreground, softWrap = false,
        )
    }
}

@Composable
private fun Info(label: String, value: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = p.foreground, maxLines = 1, softWrap = false)
        Text(value, Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = p.secondary, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
    }
}

/**
 * Espace développeur (Features/Developer.swift de l'app iPhone), ouvert par le code écrit à TakoAI : diagnostic,
 * plantages, configuration reçue et outils de test. Rien ici ne donne accès aux données d'autres personnes.
 */
@Composable
fun DeveloperScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val scope = rememberMainScope()
    val s by app.prefs.settings.collectAsState()
    val disguise by app.journal.disguise.collectAsState()
    val db by app.journal.db.collectAsState()
    val live by LiveConfig.state.collectAsState()
    val messaging by app.chat.enabled.collectAsState()
    var ping by remember { mutableStateOf("–") }
    var opened by remember { mutableStateOf<Long?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var dump by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    val crashes = remember(version) { CrashLog.entries() }
    val exits = remember(version) { CrashLog.exits(ctx) }
    val waiting = remember(version) { Planner.pending(ctx).size }

    SettingsPage(nav, tl("Développeur", "Developer"), tl("Espace développeur", "Developer space"), "hammer.fill") {
        item {
            SCard(tl("Diagnostic", "Diagnostics")) {
                Info("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                Info("Android", "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
                Info(tl("Appareil", "Device"), "${Build.MANUFACTURER} ${Build.MODEL}")
                Info(tl("Thème", "Theme"), FantasyTheme.find(s.fantasy)?.label ?: tl("Couleur personnelle", "Personal colour"))
                Info(tl("Stockage", "Storage"), if (app.account.user.value != null && s.autoSync) "TakoCloud" else tl("local", "local"))
                Info("Sessions", "${db.experiences.size}")
                Info(tl("Prises", "Doses"), "${db.experiences.sumOf { it.ingestions.size }}")
                Info(tl("Substances au catalogue", "Catalog substances"), "${app.catalog.substances.size}")
                Info(tl("Notifications en attente", "Pending notifications"), "$waiting")
                Info(tl("Notifications autorisées", "Notifications allowed"), if (Notifier.canPost(ctx)) tl("oui", "yes") else tl("non", "no"))
                Info(tl("Messagerie de ce téléphone", "Messaging on this phone"), if (messaging) tl("activée", "on") else tl("à activer", "off"))
                Info(tl("Dernier envoi refusé", "Last refused message"), app.chat.lastFailure ?: tl("aucun", "none"))
                Info(tl("Serveur", "Server"), app.account.baseUrl())
                Info(tl("Réponse du serveur", "Server response"), ping)
                WideButton(tl("Tester le serveur", "Test the server"), "antenna.radiowaves.left.and.right") {
                    ping = "…"
                    scope.launch {
                        val start = System.nanoTime()
                        ping = try {
                            val r = Http.request(app.account.baseUrl(), "GET", timeoutMs = 8_000)
                            "${(System.nanoTime() - start) / 1_000_000} ms · HTTP ${r.status}"
                        } catch (e: CancellationException) { throw e } catch (_: Exception) { tl("injoignable", "unreachable") }
                    }
                }
            }
        }
        item {
            SCard(tl("Plantages", "Crashes")) {
                if (crashes.isEmpty() && exits.isEmpty()) Note(tl("Aucun plantage enregistré sur ce téléphone.", "No crash recorded on this phone."))
                crashes.forEach { c ->
                    LinkRow("ladybug.fill", c.what, L10n.dateTime(c.at) + " · " + c.version, p.danger, chevron = false) { opened = if (opened == c.at) null else c.at }
                    if (opened == c.at) Mono(c.trace)
                }
                exits.forEach { c -> LinkRow("bolt.trianglebadge.exclamationmark", c.what, L10n.dateTime(c.at) + if (c.trace.isEmpty()) "" else " · " + c.trace, chevron = false) { } }
                Note(tl("Le rapport reste ici tant que tu ne le partages pas. Il contient la version, le modèle du téléphone et les appels de code, sans compte ni journal.", "The report stays here until you share it. It holds the version, phone model and code calls, with no account or journal."))
                if (crashes.isNotEmpty() || exits.isNotEmpty()) WideButton(tl("Partager le rapport", "Share the report"), "square.and.arrow.up") {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, CrashLog.report(ctx)), null))
                }
                if (crashes.isNotEmpty()) WideButton(tl("Effacer la liste", "Clear the list"), "trash", destructive = true) { CrashLog.clear(); version++ }
            }
        }
        item {
            SCard(tl("Propriétaire de TakoLogs", "TakoLogs owner")) {
                LinkRow("server.rack", tl("Console du site", "Site console"), tl("Articles, annonces, newsletter, app en direct", "Articles, announcements, newsletter, live app")) { openLink(ctx, "https://www.takologs.com/cms-admin") }
                Note(tl("Chaque action est vérifiée par le serveur : seuls les comptes propriétaires peuvent modifier le site.", "Every action is checked by the server: only owner accounts can change the site."))
            }
        }
        item {
            SCard(tl("Configuration reçue", "Received configuration")) {
                Info(tl("Dernière lecture", "Last read"), if (LiveConfig.loadedAt > 0) L10n.dateTime(LiveConfig.loadedAt) else "–")
                live?.let { Mono(it.json) }
                WideButton(tl("Relire la configuration", "Reload the configuration"), "arrow.clockwise") { scope.launch { LiveConfig.refresh(force = true); version++ } }
            }
        }
        item {
            SCard(tl("Réglages de test", "Test settings")) {
                if (disguise != Disguise.DECOY) ToggleRow(tl("Mode démonstration", "Demo mode"), null, disguise == Disguise.DEMO) { v -> app.journal.disguise(if (v) Disguise.DEMO else Disguise.NONE) }
                ToggleRow(tl("Animation de lancement", "Launch animation"), null, s.more.launchIntro) { v -> app.prefs.updateMore { it.copy(launchIntro = v) } }
                LinkRow("megaphone", tl("Réafficher le bandeau d’annonce", "Show the announcement again"), chevron = false) { app.prefs.dismissBanner(""); done = tl("Le bandeau reviendra sur l’accueil.", "The banner will be back on Home.") }
                LinkRow("envelope.badge.fill", tl("Oublier l’abonnement newsletter sur ce téléphone", "Forget the newsletter subscription on this phone"), chevron = false) { app.prefs.newsletter = ""; done = tl("Abonnement oublié ici ; l’adresse reste inscrite sur le site.", "Forgotten here; the address stays subscribed on the site.") }
            }
        }
        item {
            SCard(tl("Outils", "Tools")) {
                LinkRow("arrow.uturn.backward", tl("Revoir l’accueil du premier lancement", "Replay the first launch"), chevron = false) { app.prefs.update { it.copy(onboarded = false) } }
                LinkRow("sparkles", tl("Revoir les nouveautés", "Replay what’s new")) { nav.navigate("tour") }
                LinkRow("bell.badge", tl("Envoyer une notification de test", "Send a test notification"), chevron = false) { Planner.test(app); done = if (Notifier.canPost(ctx)) tl("Notification envoyée.", "Notification sent.") else tl("Les notifications sont bloquées dans les réglages d’Android.", "Notifications are blocked in Android settings.") }
                LinkRow("trash", tl("Vider les caches", "Clear caches"), tl("Images et copies temporaires, jamais le journal", "Images and temporary copies, never the journal"), chevron = false) {
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) { ctx.cacheDir.listFiles().orEmpty().sumOf { f -> f.walkTopDown().filter { it.isFile }.sumOf { x -> x.length().takeIf { x.delete() } ?: 0L } } }
                        done = tl("${freed / 1024} Ko libérés.", "${freed / 1024} KB freed.")
                    }
                }
                done?.let { Note(it, p.accent) }
            }
        }
        item {
            SCard(tl("Réglages enregistrés", "Saved settings")) {
                WideButton(if (dump == null) tl("Afficher les préférences", "Show preferences") else tl("Masquer", "Hide"), "list.bullet.rectangle") { dump = if (dump == null) app.prefs.dump() else null }
                dump?.let { Mono(it) }
            }
        }
        item {
            WideButton(tl("Verrouiller l’espace développeur", "Lock the developer space"), "lock.fill", destructive = true) { app.prefs.setDeveloper(false); nav.popBackStack() }
        }
    }
}
