package com.takohelp.takologs.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.NetError
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.notify.Notifier
import com.takohelp.takologs.notify.Reminders
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.FantasyTheme
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.NumberStepper
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.themePresets
import kotlinx.coroutines.launch

@Composable
internal fun ToggleRow(title: String, subtitle: String? = null, value: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().toggleable(value, role = Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = p.foreground)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = p.secondary)
        }
        Switch(value, null)
    }
}

@Composable
fun SettingsScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val s by app.prefs.settings.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var confirmErase by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(s.name) }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(app.journal.exportJSON().toByteArray()) } }
            .onSuccess { message = tl("Journal exporté.", "Journal exported."); app.trophies.event(TrophyEvent.EXPORT) }.onFailure { message = tl("Export impossible.", "Export failed.") }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(app.journal.exportCSV().toByteArray()) } }
            .onSuccess { message = tl("CSV exporté.", "CSV exported.") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        message = runCatching {
            val text = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            val n = app.journal.importText(text)
            tl("$n session(s) importée(s).", "$n session(s) imported.")
        }.getOrElse { tl("Fichier non reconnu (export TakoLogs ou PsychonautWiki Journal attendu).", "Unrecognised file (TakoLogs or PsychonautWiki Journal export expected).") }
    }

    fun applyTheme(t: FantasyTheme?, hue: Float?) {
        app.prefs.update { it.copy(fantasy = t?.id ?: "", hue = hue ?: it.hue) }
        if (s.themeIcon) AppIcons.sync(ctx)
        app.trophies.event(TrophyEvent.THEME)
    }

    TakoScreen(tl("Réglages", "Settings"), { nav.popBackStack() }) { m ->
        Column(m.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            message?.let { TakoCard(tint = p.accent) { Text(it, color = p.foreground) } }
            TakoCard {
                Text(tl("Profil", "Profile"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                OutlinedTextField(name, { name = it.take(40); app.prefs.update { st -> st.copy(name = name.trim()) } }, Modifier.fillMaxWidth(), label = { Text(tl("Prénom ou pseudo", "Name or nickname")) }, singleLine = true)
            }
            TakoCard {
                Text(tl("Apparence", "Appearance"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                ChipFlow { themePresets.forEach { t -> TakoChip("${t.emoji} ${t.name}", s.fantasy.isEmpty() && s.hue == t.hue) { applyTheme(null, t.hue) } } }
                Text(tl("Thèmes complets", "Full themes"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                FantasyThemePicker(s.fantasy) { applyTheme(it, null) }
                ToggleRow(tl("Changer aussi l’icône de l’app", "Also change the app icon"), tl("Selon le lanceur, l’icône peut disparaître de l’écran d’accueil : elle reste dans la liste des apps.", "Depending on your launcher, the icon may leave the home screen: it stays in the app list."), s.themeIcon) { v ->
                    app.prefs.update { it.copy(themeIcon = v) }; AppIcons.sync(ctx)
                }
                AppIconPicker(AppIcons.wanted(s)) { id -> app.prefs.update { it.copy(appIcon = id, themeIcon = false) }; AppIcons.sync(ctx) }
                if (s.fantasy.isEmpty()) ChipFlow {
                    listOf("system" to tl("Système", "System"), "light" to tl("Clair", "Light"), "dark" to tl("Sombre", "Dark")).forEach { (k, l) ->
                        TakoChip(l, s.appearance == k) { app.prefs.update { it.copy(appearance = k) } }
                    }
                }
                ToggleRow(tl("Réduire les animations", "Reduce motion"), null, s.reduceMotion) { v -> app.prefs.update { it.copy(reduceMotion = v) } }
                ToggleRow(tl("Courbes à la couleur de chaque substance", "Curves in each substance’s colour"), tl("Sinon, couleur du thème.", "Otherwise theme colour."), s.curveSubstanceColors) { v -> app.prefs.update { it.copy(curveSubstanceColors = v) } }
            }
            TakoCard {
                Text(tl("Sessions", "Sessions"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                NumberStepper(tl("Nouvelle session après (h)", "New session after (h)"), s.sessionGapHours, 1.0, 1.0, 48.0) { v -> app.prefs.update { it.copy(sessionGapHours = v) } }
                ToggleRow(tl("Notification « Session en cours »", "“Current session” notification"), tl("Chrono et substances, avec boutons Prise / Note / Point.", "Timer and substances, with Dose / Note / Check-in buttons."), s.ongoingNotification) { v ->
                    app.prefs.update { it.copy(ongoingNotification = v) }; Notifier.updateSession(ctx)
                }
                NumberStepper(tl("Rappel de note (min, 0 = non)", "Note reminder (min, 0 = off)"), s.noteReminderMinutes.toDouble(), 15.0, 0.0, 240.0) { v ->
                    app.prefs.update { it.copy(noteReminderMinutes = v.toInt()) }; Reminders.scheduleSessionReminders(ctx)
                }
                NumberStepper(tl("Rappel « Faire un point » (min)", "“Check in” reminder (min)"), s.checkInReminderMinutes.toDouble(), 15.0, 0.0, 240.0) { v ->
                    app.prefs.update { it.copy(checkInReminderMinutes = v.toInt()) }; Reminders.scheduleSessionReminders(ctx)
                }
                if (!Notifier.canPost(ctx)) FilledTonalButton(onClick = { (ctx as? com.takohelp.takologs.TakoActivity)?.askNotificationPermission() }) { Text(tl("Autoriser les notifications", "Allow notifications")) }
            }
            TakoCard {
                Text(tl("Accueil", "Home"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                listOf("contacts" to tl("Contacts TakoApp", "TakoApp contacts"), "recent" to tl("Sessions récentes", "Recent sessions"), "meds" to tl("Prochain médicament", "Next medication"), "alerts" to tl("Alertes de laboratoires", "Lab alerts"), "tips" to tl("Conseil du jour", "Tip of the day")).forEach { (k, l) ->
                    ToggleRow(l, null, k !in s.homeHidden) { v -> app.prefs.update { it.copy(homeHidden = if (v) it.homeHidden - k else it.homeHidden + k) } }
                }
            }
            TakoCard {
                Text(tl("Découvrir", "Discover"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                FilledTonalButton(onClick = { nav.navigate("tour") }, modifier = Modifier.fillMaxWidth()) { Text(tl("Revoir la présentation de la 60.0", "Replay the 60.0 tour")) }
                FilledTonalButton(onClick = { app.prefs.update { it.copy(onboarded = false) } }, modifier = Modifier.fillMaxWidth()) { Text(tl("Revoir l’écran de bienvenue", "Replay the welcome screen")) }
            }
            TakoCard {
                Text(tl("Données", "Data"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                Text(tl("Sans compte, ton journal est stocké uniquement sur ce téléphone (exclu des sauvegardes automatiques). Avec un compte, il est aussi synchronisé avec le serveur TakoLogs. Exporte-le pour le garder ou le transférer sur iPhone.",
                    "Without an account, your journal is stored only on this phone (excluded from automatic backups). With an account, it is also synced with the TakoLogs server. Export it to keep it or move it to an iPhone."),
                    style = MaterialTheme.typography.bodySmall, color = p.secondary)
                FilledTonalButton(onClick = { exportJson.launch("TakoLogs-${java.time.LocalDate.now()}.json") }, modifier = Modifier.fillMaxWidth()) { Text(tl("Exporter (JSON TakoLogs)", "Export (TakoLogs JSON)")) }
                FilledTonalButton(onClick = { exportCsv.launch("TakoLogs-${java.time.LocalDate.now()}.csv") }, modifier = Modifier.fillMaxWidth()) { Text(tl("Exporter en CSV", "Export as CSV")) }
                FilledTonalButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.fillMaxWidth()) { Text(tl("Importer (TakoLogs, PsychonautWiki Journal)", "Import (TakoLogs, PsychonautWiki Journal)")) }
                TextButton(onClick = { confirmErase = true }) { Text(tl("Effacer tout le journal", "Erase the whole journal"), color = p.danger) }
            }
            TakoCard {
                Text(tl("Serveur", "Server"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                var url by remember { mutableStateOf(s.serverUrl) }
                OutlinedTextField(url, { url = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tl("Adresse (vide = automatique)", "Address (empty = automatic)")) },
                    placeholder = { Text("https://www.takologs.com") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                FilledTonalButton(onClick = { app.prefs.update { it.copy(serverUrl = url) }; message = tl("Adresse enregistrée.", "Address saved.") }) { Text(tl("Enregistrer", "Save")) }
                Text(tl("Utilisé : ", "In use: ") + app.account.baseUrl(), style = MaterialTheme.typography.labelSmall, color = p.secondary)
            }
        }
    }
    if (confirmErase) AlertDialog(
        onDismissRequest = { confirmErase = false },
        title = { Text(tl("Tout effacer ?", "Erase everything?")) },
        text = { Text(tl("Toutes les sessions de ce téléphone seront supprimées. Si tu es connecté, elles le seront aussi sur ton compte et tes autres appareils dès la prochaine synchro, qui peut être automatique. Exporte d’abord si tu veux les garder.", "All sessions on this phone will be deleted. If you are signed in, they will also be deleted from your account and your other devices at the next sync, which can be automatic. Export first if you want to keep them.")) },
        confirmButton = { TextButton(onClick = { app.journal.eraseAll(); confirmErase = false; message = tl("Journal effacé.", "Journal erased.") }) { Text(tl("Effacer", "Erase"), color = p.danger) } },
        dismissButton = { TextButton(onClick = { confirmErase = false }) { Text(tl("Annuler", "Cancel")) } },
    )
}

@Composable
fun AccountScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val user by app.account.user.collectAsState()
    val status by app.account.status.collectAsState()
    val summary by app.account.summary.collectAsState()
    val s by app.prefs.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var signupName by remember { mutableStateOf(s.name) }
    var mode by remember { mutableStateOf("login") }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }

    fun run(block: suspend () -> Unit) {
        busy = true; info = null
        scope.launch {
            try { block() } catch (e: NetError) { info = e.message } catch (e: Exception) { info = tl("Erreur inattendue.", "Unexpected error.") }
            busy = false
        }
    }

    TakoScreen(tl("Compte et synchronisation", "Account & sync"), { nav.popBackStack() }) { m ->
        Column(m.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tl("Le compte est facultatif. Il sert à synchroniser ton journal avec l’app iPhone et le site (même compte TakoLogs).",
                "An account is optional. It syncs your journal with the iPhone app and the website (same TakoLogs account)."),
                style = MaterialTheme.typography.bodyMedium, color = p.secondary)
            info?.let { TakoCard(tint = p.warn) { Text(it, color = p.foreground) } }
            val u = user
            if (u != null) {
                TakoCard {
                    Text(u.name, style = MaterialTheme.typography.titleLarge, color = p.foreground)
                    Text(u.email, color = p.secondary)
                    Text(
                        (status ?: "") + (if (s.lastSync > 0) "\n" + tl("Dernière synchro : ", "Last sync: ") + L10n.dateTime(s.lastSync) else ""),
                        style = MaterialTheme.typography.bodySmall, color = p.secondary,
                    )
                    summary?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = p.secondary) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tl("Synchronisation automatique", "Automatic sync"), Modifier.weight(1f), color = p.foreground)
                        Switch(s.autoSync, { v -> app.prefs.update { it.copy(autoSync = v) } })
                    }
                    Text(tl("À l’ouverture de l’app et peu après chaque modification.", "When the app opens and shortly after each change."),
                        style = MaterialTheme.typography.labelSmall, color = p.secondary)
                    Button(onClick = { run { if (app.account.sync(app.journal)) app.trophies.event(TrophyEvent.SYNC) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(tl("Synchroniser maintenant", "Sync now")) }
                    TextButton(onClick = { run { app.account.logout() } }) { Text(tl("Se déconnecter", "Sign out"), color = p.danger) }
                }
            } else {
                TakoCard {
                    ChipFlow {
                        TakoChip(tl("Connexion", "Sign in"), mode == "login") { mode = "login" }
                        TakoChip(tl("Créer un compte", "Create account"), mode == "signup") { mode = "signup" }
                        TakoChip(tl("Mot de passe oublié", "Forgot password"), mode == "forgot") { mode = "forgot" }
                    }
                    OutlinedTextField(email, { email = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("E-mail") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                    if (mode == "signup") OutlinedTextField(signupName, { signupName = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tl("Prénom ou pseudo", "Name")) })
                    if (mode != "forgot") OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tl("Mot de passe", "Password")) },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    Button(onClick = {
                        when (mode) {
                            "login" -> run { app.account.login(email, password); password = ""; app.account.sync(app.journal) }
                            "signup" -> run {
                                val sent = app.account.signup(email, signupName, password)
                                info = if (sent) tl("Compte créé. Confirme ton adresse avec le lien reçu par e-mail, puis connecte-toi.", "Account created. Confirm your address with the emailed link, then sign in.")
                                else tl("Compte créé. Tu peux te connecter.", "Account created. You can sign in.")
                                mode = "login"
                            }
                            else -> run { app.account.forgot(email); info = tl("Si un compte existe, un e-mail de réinitialisation a été envoyé.", "If an account exists, a reset email was sent.") }
                        }
                    }, enabled = !busy && email.contains('@') && (mode == "forgot" || password.length >= 6), modifier = Modifier.fillMaxWidth()) {
                        Text(when (mode) { "login" -> tl("Se connecter", "Sign in"); "signup" -> tl("Créer le compte", "Create account"); else -> tl("Envoyer le lien", "Send link") })
                    }
                }
            }
            Text(tl("Synchro : les sessions des deux côtés sont fusionnées ; la version modifiée en dernier l’emporte ; les suppressions sont conservées. Hors ligne, tout reste sur le téléphone.",
                "Sync: sessions from both sides are merged; the most recently edited version wins; deletions are kept. Offline, everything stays on the phone."),
                style = MaterialTheme.typography.labelSmall, color = p.secondary)
        }
    }
}

@Suppress("unused")
private fun shareIntent(text: String) = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
