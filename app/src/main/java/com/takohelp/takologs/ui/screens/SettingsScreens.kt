package com.takohelp.takologs.ui.screens

import android.content.Context
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoActivity
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.notify.Notifier
import com.takohelp.takologs.notify.Planner
import com.takohelp.takologs.notify.Reminders
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Page « Réglages » et réglages avancés de l'app iPhone (Features/Settings.swift, Features/AdvancedSettings.swift).

/** Ligne de verre dans une carte. */
@Composable
private fun GlassLink(icon: String, title: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    TakoCard(onClick = onClick, radius = 18.dp, padding = 0.dp) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.width(26.dp), Alignment.Center) { Icon(sf(icon), null, Modifier.size(22.dp), tint = p.accent) }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.semi, color = p.foreground)
            Icon(sf("chevron.right"), null, Modifier.size(18.dp), tint = p.secondary)
        }
    }
}

@Composable
fun SettingsScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val s by app.prefs.settings.collectAsState()
    SettingsPage(nav, tl("Réglages", "Settings"), tl("Réglages", "Settings"), "gearshape.fill",
        tl("Confidentialité, notifications, langue, données et fonctionnement de l’app.", "Privacy, notifications, language, data and how the app works.")) {
        item {
            LinkCard("lock.shield.fill", tl("Confidentialité et verrouillage", "Privacy & lock"), tl("Code, empreinte, journal leurre, ce qui est partagé", "Passcode, fingerprint, decoy journal, what is shared")) { nav.navigate("privacy") }
        }
        item {
            SCard(tl("Notifications urgentes", "Urgent notifications"), "exclamationmark.bubble.fill") {
                ToggleRow(tl("Alertes de sécurité prioritaires", "Priority safety alerts"), null, s.more.urgentNotifications) { v -> app.prefs.updateMore { it.copy(urgentNotifications = v) } }
                Note(tl("Mélange dangereux, alerte labo, redose, trip-sitter et conduite s’affichent par-dessus les autres apps, avec un son. Les autres rappels restent discrets.",
                    "Dangerous mixes, lab alerts, redosing, trip-sitter and driving pop up over other apps, with a sound. Other reminders stay quiet."))
            }
        }
        item {
            SCard(tl("Réglages avancés", "Advanced settings"), "gearshape.2.fill") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassLink("person.crop.circle.fill", tl("Compte et profil", "Account & profile")) { nav.navigate("accounthub") }
                    GlassLink("flask.fill", tl("Produits et dosages", "Substances & dosing")) { nav.navigate("advanced/products") }
                    GlassLink("square.and.arrow.up.fill", tl("Partage de session", "Session sharing")) { nav.navigate("advanced/share") }
                    GlassLink("bell.badge.fill", tl("Notifications de suivi", "Follow-up notifications")) { nav.navigate("advanced/care") }
                    GlassLink("sparkles", tl("Animations", "Animations")) { nav.navigate("advanced/animations") }
                    GlassLink("speedometer", tl("Mode compatibilité et performances", "Compatibility & performance")) { nav.navigate("advanced/performance") }
                }
            }
        }
        item {
            SCard(tk("common.language"), "globe") {
                SegmentedRow(listOf("" to tl("Automatique", "Automatic"), "fr" to tk("common.french"), "en" to tk("common.english")), s.language) { v -> app.prefs.update { it.copy(language = v) } }
                Note(tl("« Automatique » suit la langue du téléphone.", "“Automatic” follows the phone’s language."))
                var name by remember { mutableStateOf(s.name) }
                OutlinedTextField(name, { v -> name = v.take(40); app.prefs.update { it.copy(name = name.trim()) } }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Ton prénom ou pseudo", "Your name or nickname")) }, singleLine = true)
            }
        }
        item {
            SCard(tl("Notifications", "Notifications"), "capsule.portrait.fill") {
                ToggleRow(tl("Session en cours sur l’écran verrouillé", "Current session on the lock screen"), tl("Chrono et substances, avec les boutons Prise, Note et Point.", "Timer and substances, with Dose, Note and Check-in buttons."), s.ongoingNotification) { v ->
                    app.prefs.update { it.copy(ongoingNotification = v) }; Notifier.updateSession(app)
                }
                LinkRow("bell.badge.fill", tk("notify.customize")) { nav.navigate("notifications") }
            }
        }
        item { DataCard() }
        item { BackupCard() }
        item { ServerCard() }
        item { ReplayButtons(nav) }
    }
}

@Composable
private fun DataCard() {
    val app = TakoApp.instance
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf<Pair<File, ExportFormat>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var erase by remember { mutableStateOf(false) }
    val failed = tl("Export impossible : le journal n’a pas pu être converti.", "Export failed: the journal could not be converted.")

    fun export(f: ExportFormat) {
        busy = true
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching { File(File(ctx.cacheDir, "exports").apply { mkdirs() }, f.fileName).apply { writeText(JournalExporter.text(f, app.journal, app.catalog.custom)) } }.getOrNull()
            }
            busy = false
            if (file == null) { message = failed; return@launch }
            ready = file to f
            app.trophies.event(TrophyEvent.EXPORT)
            sendFile(ctx, file, f.mime)
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val f = ready?.first
        if (uri != null && f != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { app.contentResolver.openOutputStream(uri, "wt")!!.use { out -> f.inputStream().use { it.copyTo(out) } } }.isSuccess }
            message = if (ok) tl("Fichier enregistré.", "File saved.") else tl("Le fichier n’a pas pu être enregistré.", "The file could not be saved.")
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            message = withContext(Dispatchers.IO) {
                runCatching { app.journal.importText(app.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }) }
                    .fold({ n -> if (n > 0) tl("Journal importé : $n session(s).", "Journal imported: $n session(s).") else tl("Aucune nouvelle session dans ce fichier.", "No new session in this file.") }, { tk("profile.importBad") })
            }
        }
    }
    SCard(tk("profile.data"), "externaldrive.fill") {
        Note(tk("profile.dataHint"))
        Box {
            WideButton(if (busy) tl("Préparation…", "Preparing…") else tl("Exporter le journal…", "Export journal…"), "square.and.arrow.up", enabled = !busy) { menu = true }
            DropdownMenu(menu, { menu = false }) { ExportFormat.entries.forEach { f -> DropdownMenuItem({ Text(f.label) }, { menu = false; export(f) }) } }
        }
        ready?.let { (f, type) ->
            WideButton(tl("Partager à nouveau : ${f.name}", "Share again: ${f.name}"), "square.and.arrow.up.fill") { sendFile(ctx, f, type.mime) }
            WideButton(tl("Enregistrer sur le téléphone", "Save to this phone"), "folder.badge.plus") { save.launch(f.name) }
        }
        WideButton(tk("profile.import"), "square.and.arrow.down") { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        Note(tl("Import accepté : TakoLogs, PsychonautWiki Journal et Piru (.json non chiffré).", "Accepted imports: TakoLogs, PsychonautWiki Journal and Piru (unencrypted .json)."))
        WideButton(tl("Effacer tout le journal", "Erase the whole journal"), "trash", destructive = true) { erase = true }
    }
    message?.let { m -> AlertDialog({ message = null }, confirmButton = { TextButton({ message = null }) { Text("OK") } }, title = { Text(m) }) }
    if (erase) EraseDialog(everything = false) { erase = false }
}

@Composable
private fun BackupCard() {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val b by app.backup.state.collectAsState()
    val disguise by app.journal.disguise.collectAsState()
    var ask by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { if (it != null) app.backup.setFolder(it) }
    // Le nom du dossier et le bouton « Restaurer » trahiraient le vrai journal.
    val folder = b.folder.takeIf { disguise != Disguise.DECOY }
    SCard(tl("Sauvegarde automatique", "Automatic backup"), "icloud.fill") {
        Note(tl("TakoLogs écrit une copie du journal dans le dossier choisi (Google Drive, Nextcloud, carte SD…) après chaque modification, et garde 14 jours d’historique.",
            "TakoLogs writes a copy of your journal to the chosen folder (Google Drive, Nextcloud, SD card…) after every change, keeping 14 days of history."))
        WideButton(folder?.let { tl("Dossier : $it", "Folder: $it") } ?: tl("Choisir un dossier", "Choose a folder"), if (folder != null) "checkmark.icloud.fill" else "folder.badge.plus") { pick.launch(null) }
        if (folder != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton({ app.backup.now() }, Modifier.weight(1f), !b.busy) { Label(tl("Sauvegarder", "Back up now"), "arrow.up.to.line") }
                FilledTonalButton({ ask = true }, Modifier.weight(1f), !b.busy) { Label(tl("Restaurer", "Restore"), "arrow.down.to.line") }
            }
            if (b.last > 0) Note(tl("Dernière sauvegarde : ", "Last backup: ") + L10n.dateTime(b.last))
            LinkRow("xmark.circle", tl("Arrêter la sauvegarde", "Stop backing up"), color = p.danger, chevron = false) { app.backup.clear() }
        }
        b.error?.let { Note(it, p.danger) }
        message?.let { Note(it, p.accent) }
    }
    if (ask) AlertDialog(
        { ask = false }, title = { Text(tl("Fusionner la sauvegarde avec le journal actuel ?", "Merge the backup into the current journal?")) },
        text = { Text(tl("Les sessions absentes de ce téléphone sont ajoutées. Rien n’est supprimé.", "Sessions missing from this phone are added. Nothing is deleted.")) },
        confirmButton = {
            TextButton({
                ask = false
                scope.launch {
                    val n = app.backup.latest()?.let { t -> withContext(Dispatchers.Default) { runCatching { app.journal.importText(t) }.getOrNull() } }
                    message = if (n == null) tl("Aucune sauvegarde lisible dans ce dossier.", "No readable backup in this folder.") else tl("Sauvegarde restaurée : $n session(s) ajoutée(s).", "Backup restored: $n session(s) added.")
                }
            }) { Text(tl("Fusionner", "Merge")) }
        },
        dismissButton = { TextButton({ ask = false }) { Text(tk("common.cancel")) } },
    )
}

@Composable
private fun ServerCard() {
    val app = TakoApp.instance
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(app.account.baseUrl()) }
    var status by remember { mutableStateOf<String?>(null) }
    SCard(tl("Serveur TakoLogs", "TakoLogs server"), "server.rack") {
        OutlinedTextField(url, { url = it.trim() }, Modifier.fillMaxWidth(), placeholder = { Text("https://www.takologs.com") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton({
                // L'adresse d'origine reste « automatique ».
                app.prefs.update { it.copy(serverUrl = if (url.trimEnd('/') == AccountStore.DEFAULT_URL) "" else url) }
                status = tl("Adresse enregistrée.", "Address saved.")
            }) { Text(tk("common.save")) }
            FilledTonalButton({
                status = tl("Recherche…", "Searching…")
                scope.launch {
                    val found = app.account.detect()
                    if (found != null) url = found
                    status = if (found != null) tl("✓ Serveur trouvé : $found", "✓ Server found: $found") else tl("Aucun serveur TakoLogs ne répond. Vérifie ta connexion.", "No TakoLogs server responds. Check your connection.")
                }
            }) { Label(tl("Détecter", "Detect"), "antenna.radiowaves.left.and.right") }
        }
        status?.let { Note(it, LocalPalette.current.accent) }
        Note(tl("Sert au compte, à la synchronisation, à TakoAI et à PsychonautWiki (proxy).", "Used for the account, sync, TakoAI and PsychonautWiki (proxy)."))
    }
}

// ---------------------------------------------------------------- Réglages avancés

@Composable
fun AdvancedScreen(nav: NavHostController, page: String) = when (page) {
    "performance" -> PerformancePage(nav)
    "animations" -> AnimationsPage(nav)
    "share" -> SharePrefsPage(nav)
    "care" -> CarePage(nav)
    else -> ProductsPage(nav)
}

@Composable
private fun PerformancePage(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val s by app.prefs.settings.collectAsState()
    val quality = remember(s.glass) { glassQuality(ctx, s.glass) }
    SettingsPage(nav, tl("Réglages", "Settings"), tl("Performances", "Performance"), "speedometer") {
        item {
            SCard(tl("Mode compatibilité", "Compatibility mode")) {
                SegmentedRow(listOf("auto" to tl("Auto", "Auto"), "on" to tl("Activé", "On"), "off" to tl("Désactivé", "Off")), s.glass) { v -> app.prefs.update { it.copy(glass = v) } }
                Note(tl("Auto : Liquid Glass complet à partir d’Android 13, verre dépoli sur Android 12, matière peinte sur les téléphones plus anciens ou modestes. Activé : remplace le verre par une matière légère et coupe les animations du fond.",
                    "Auto: full Liquid Glass from Android 13, frosted glass on Android 12, painted material on older or modest phones. On: replaces glass with a light material and stops background animations."))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(sf(if (quality == GlassQuality.LIQUID) "sparkles" else "leaf.fill"), null, Modifier.size(18.dp), tint = p.accent)
                    Text(
                        when (quality) {
                            GlassQuality.LIQUID -> tl("Actuellement : qualité maximale", "Currently: full quality")
                            GlassQuality.FROSTED -> tl("Actuellement : verre dépoli", "Currently: frosted glass")
                            GlassQuality.PAINTED -> tl("Actuellement : mode allégé", "Currently: lite mode")
                        }, style = MaterialTheme.typography.labelLarge.bold, color = p.accent,
                    )
                }
            }
        }
        item {
            SCard(tl("Images par seconde des animations", "Animation frame rate")) {
                SegmentedRow(listOf(15, 24, 30, 60).map { it to "$it" }, s.look.fps) { v -> app.prefs.updateLook { it.copy(fps = v) } }
                Note(tl("Fond animé, courbes qui dansent et récepteurs. Moins = plus fluide sur les anciens téléphones, et batterie économisée.", "Animated background, dancing curves and receptors. Lower = smoother on older phones, and saves battery."))
            }
        }
    }
}

@Composable
private fun AnimationsPage(nav: NavHostController) {
    val app = TakoApp.instance
    val s by app.prefs.settings.collectAsState()
    val a = s.more
    SettingsPage(nav, tl("Réglages", "Settings"), tl("Animations", "Animations"), "sparkles") {
        item {
            SCard {
                ToggleRow(tl("Apparition / disparition des éléments", "Elements appearing / disappearing"), null, a.uiAnimations) { v -> app.prefs.updateMore { it.copy(uiAnimations = v) } }
                ToggleRow(tl("Animations des récepteurs", "Receptor animations"), null, a.receptorAnimations) { v -> app.prefs.updateMore { it.copy(receptorAnimations = v) } }
                ToggleRow(tl("Animations des substances", "Substance animations"), null, a.substanceAnimations) { v -> app.prefs.updateMore { it.copy(substanceAnimations = v) } }
                ToggleRow(tl("Tracé animé des courbes", "Animated curve drawing"), null, a.curveDrawAnimation) { v -> app.prefs.updateMore { it.copy(curveDrawAnimation = v) } }
                ToggleRow(tl("Particules des thèmes (neige, cœurs…)", "Theme particles (snow, hearts…)"), null, s.particles) { v -> app.prefs.update { it.copy(particles = v) } }
                ToggleRow(tl("Molécules animées en fond", "Rotating molecules in the background"), null, s.molecules) { v -> app.prefs.update { it.copy(molecules = v) } }
                ToggleRow(tl("Fond aurore animé", "Animated aurora background"), null, s.look.aurora) { v -> app.prefs.updateLook { it.copy(aurora = v) } }
            }
        }
        item { SCard(tl("Aperçu", "Preview")) { ReceptorAnimation(LocalPalette.current.accent, ReceptorAction.RELEASE, Modifier.fillMaxWidth().height(120.dp)) } }
        item { Note(tl("Si « Supprimer les animations » est activé dans l’accessibilité d’Android, TakoLogs les coupe automatiquement.", "If “Remove animations” is on in Android accessibility, TakoLogs turns animations off automatically.")) }
    }
}

@Composable
private fun ProductsPage(nav: NavHostController) {
    val app = TakoApp.instance
    val s by app.prefs.settings.collectAsState()
    val a = s.more
    val card = "" to tl("Celle de la fiche", "From the entry")
    SettingsPage(nav, tl("Réglages", "Settings"), tl("Produits", "Substances"), "flask.fill") {
        item {
            SCard(tl("Saisie des prises", "Logging doses")) {
                PickRow(tl("Unité par défaut", "Default unit"), listOf(card) + listOf("mg", "µg", "g", "ml").map { it to it }, a.preferredUnit) { v -> app.prefs.updateMore { it.copy(preferredUnit = v) } }
                PickRow(tl("Voie par défaut", "Default route"), listOf(card) + Route.all.map { it to Route.label(it) }, a.defaultRoute) { v -> app.prefs.updateMore { it.copy(defaultRoute = v) } }
                val h = s.sessionGapHours.toInt()
                SliderRow(tl("Regrouper dans la même session si moins de $h h d’écart", "Group into the same session within $h h"), s.sessionGapHours.toFloat(), 2f..24f, steps = 21) { v -> app.prefs.update { it.copy(sessionGapHours = Math.round(v).toDouble()) } }
            }
        }
        item {
            SCard(tl("Alertes", "Warnings")) {
                ToggleRow(tl("Confirmer les doses lourdes", "Confirm heavy doses"), null, a.heavyDoseConfirm) { v -> app.prefs.updateMore { it.copy(heavyDoseConfirm = v) } }
                ToggleRow(tl("Confirmer les mélanges dangereux", "Confirm dangerous mixes"), null, a.dangerousMixConfirm) { v -> app.prefs.updateMore { it.copy(dangerousMixConfirm = v) } }
                ToggleRow(tl("Alerte substances ultra-puissantes", "Ultra-potent substance warning"), null, a.showUltraPotentWarning) { v -> app.prefs.updateMore { it.copy(showUltraPotentWarning = v) } }
            }
        }
        item {
            SCard(tl("Courbe de session", "Session curve")) {
                ToggleRow(tl("Inclure les traitements de fond (médicaments, effets > 16 h)", "Include background medication (effects > 16 h)"), null, a.medsInCurve) { v -> app.prefs.updateMore { it.copy(medsInCurve = v) } }
                ToggleRow(tl("Unifier les courbes avec la couleur du thème", "Use the theme colour for all curves"), null, !s.curveSubstanceColors) { v -> app.prefs.update { it.copy(curveSubstanceColors = !v) } }
                Note(tl("Désactivé par défaut : un antidépresseur quotidien étirerait la courbe et la notification de session sur des jours.", "Off by default: a daily antidepressant would stretch the curve and the session notification over days."))
            }
        }
        item {
            SCard(tl("Catégories masquées dans la recherche", "Categories hidden from search")) {
                ChipFlow(6.dp) {
                    Catalog.categoryOrder.forEach { c ->
                        val hidden = c in a.hiddenCategories
                        TakoChip("${app.catalog.categoryEmoji(c)} ${app.catalog.categoryLabel(c)}", !hidden, icon = if (hidden) sf("eye.slash") else null) {
                            app.prefs.updateMore { it.copy(hiddenCategories = if (hidden) it.hiddenCategories - c else it.hiddenCategories + c) }
                        }
                    }
                }
            }
        }
        item { WideButton(tl("Couleurs et emojis des substances", "Substance colours and emojis"), "paintpalette") { nav.navigate("substancecolors") } }
    }
}

@Composable
private fun SharePrefsPage(nav: NavHostController) {
    val app = TakoApp.instance
    val s by app.prefs.settings.collectAsState()
    val a = s.more
    SettingsPage(nav, tl("Réglages", "Settings"), tl("Partage de session", "Session sharing"), "square.and.arrow.up.fill") {
        item {
            SCard(tl("Contenu des stories et PDF", "Story and PDF content")) {
                ToggleRow(tl("Doses et voies", "Doses and routes"), null, a.shareIncludeDoses) { v -> app.prefs.updateMore { it.copy(shareIncludeDoses = v) } }
                ToggleRow(tl("Notes de session", "Session notes"), null, a.shareIncludeNotes) { v -> app.prefs.updateMore { it.copy(shareIncludeNotes = v) } }
                ToggleRow(tl("Courbe", "Curve"), null, a.shareIncludeCurve) { v -> app.prefs.updateMore { it.copy(shareIncludeCurve = v) } }
                ToggleRow(tl("Mon prénom", "My first name"), null, a.shareIncludeName) { v -> app.prefs.updateMore { it.copy(shareIncludeName = v) } }
            }
        }
        item { SCard(tl("Apparence", "Look")) { ToggleRow(tl("Story toujours en sombre", "Always dark story"), null, a.shareDarkStory) { v -> app.prefs.updateMore { it.copy(shareDarkStory = v) } } } }
    }
}

// ---------------------------------------------------------------- Notifications

/** Vrai si Android laisse l'app afficher ses notifications ; relu au retour dans l'app. */
@Composable
private fun canNotify(): Boolean {
    val ctx = LocalContext.current
    var ok by remember { mutableStateOf(Notifier.canPost(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { ok = Notifier.canPost(ctx) }
    return ok
}

/** Demande l'autorisation, ou ouvre les réglages d'Android si elle a déjà été refusée. */
private fun askNotifications(activity: android.app.Activity?, ctx: Context) {
    if (android.os.Build.VERSION.SDK_INT >= 33 && activity is TakoActivity && !Notifier.canPost(ctx) && (!TakoApp.instance.prefs.askedNotifications || activity.shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)))
        activity.askNotificationPermission()
    else runCatching {
        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun CarePage(nav: NavHostController) {
    val app = TakoApp.instance
    val ctx = LocalContext.current
    val activity = LocalActivity.current
    val s by app.prefs.settings.collectAsState()
    val a = s.alerts
    val allowed = canNotify()
    fun set(f: (Alerts) -> Alerts) { app.prefs.updateAlerts(f); Reminders.schedulePharmacy(app); Planner.refresh(app, 400) }
    SettingsPage(nav, tl("Réglages", "Settings"), tl("Suivi", "Follow-up"), "bell.badge.fill") {
        if (!allowed) item { WideButton(tl("Autoriser les notifications", "Allow notifications"), "bell", prominent = true) { askNotifications(activity, ctx) } }
        item {
            SCard {
                ToggleRow(tl("« Comment ça va ? » après une session", "“How are you?” after a session"), null, a.followUp) { v -> set { it.copy(followUp = v) } }
                ToggleRow(tl("Tolérance revenue", "Tolerance back"), null, a.toleranceBack) { v -> set { it.copy(toleranceBack = v) } }
                ToggleRow(tl("Bilan du dimanche soir", "Sunday evening recap"), null, a.weeklyRecap) { v -> set { it.copy(weeklyRecap = v) } }
                ToggleRow(tl("Rappels de Ma pharmacie", "My pharmacy reminders"), null, a.pharmacyReminders) { v -> set { it.copy(pharmacyReminders = v) } }
            }
        }
        item {
            SCard(tl("Astuces", "Tips")) {
                ToggleRow(tl("Astuce du jour", "Tip of the day"), null, a.dailyTip) { v -> set { it.copy(dailyTip = v) } }
                if (a.dailyTip) StepRow(tl("À ${a.tipHour} h", "At ${a.tipHour}:00"), a.tipHour, 7..22) { v -> set { it.copy(tipHour = v) } }
                ToggleRow(tl("Accompagnement craving le soir", "Evening craving support"), null, a.cravingSupport) { v -> set { it.copy(cravingSupport = v) } }
                if (a.cravingSupport) StepRow(tl("Vers ${a.cravingHour} h 30", "Around ${a.cravingHour}:30"), a.cravingHour, 16..23) { v -> set { it.copy(cravingHour = v) } }
            }
        }
        item { WideButton(tl("Notifications de phase (montée, pic…)", "Phase notifications (onset, peak…)"), "waveform.path.ecg") { nav.navigate("notifications") } }
    }
}

@Composable
fun NotificationsScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val activity = LocalActivity.current
    val s by app.prefs.settings.collectAsState()
    val a = s.alerts
    val allowed = canNotify()
    fun set(f: (Alerts) -> Alerts) { app.prefs.updateAlerts(f); Planner.refresh(app, 400) }
    SettingsPage(nav, tk("nav.more"), tk("notify.enable"), "bell.badge.fill") {
        item {
            SCard {
                ToggleRow(tk("notify.enable"), null, a.phases) { v -> set { it.copy(phases = v) }; if (v && !allowed) askNotifications(activity, ctx) }
                if (a.phases && !allowed) {
                    Note(tl("Les notifications sont bloquées par Android.", "Notifications are blocked by Android."), p.warn)
                    WideButton(tl("Autoriser les notifications", "Allow notifications"), "bell") { askNotifications(activity, ctx) }
                }
                WideButton(tk("notify.testBtn"), enabled = allowed) { Planner.test(app) }
            }
        }
        item {
            SCard(tk("notify.customize")) {
                NotifyKind.entries.forEach { k -> ToggleRow(k.label, null, a.isOn(k), enabled = a.phases) { v -> set { it.copy(chosen = it.chosen + (k.id to v)) } } }
                if (a.phases && a.isOn(NotifyKind.NOTES)) {
                    Text(tl("Rappel de note", "Note reminder"), style = MaterialTheme.typography.labelLarge.bold, color = p.secondary)
                    SegmentedRow(listOf(30 to "30 min", 60 to "1 h", 90 to "1 h 30", 120 to "2 h"), a.notesEvery) { v -> set { it.copy(notesEvery = v) } }
                }
            }
        }
        item { Note(tl("Android peut retarder un rappel de quelques minutes quand le téléphone est en veille.", "Android may delay a reminder by a few minutes when the phone is asleep.")) }
    }
}

/** Notifications reçues, gardées dans l'app. */
@Composable
fun InboxScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val list by app.inbox.items.collectAsState()
    val disguise by app.journal.disguise.collectAsState()
    // Le leurre ne montre pas les notifications du vrai journal.
    val items = if (disguise == Disguise.DECOY) emptyList() else list
    val fresh = remember { list.filter { !it.read }.map { it.id }.toSet() }
    LaunchedEffect(Unit) { app.inbox.markAllRead(); app.trophies.event(TrophyEvent.INBOX_READ) }
    SettingsPage(nav, tk("nav.more"), tk("inbox.title"), "tray.fill") {
        if (items.isEmpty()) item { EmptyState(sf("tray"), tk("inbox.empty")) }
        else item { WideButton(tk("inbox.clear"), destructive = true) { app.inbox.clear() } }
        items(items, key = { it.id + it.date }) { i ->
            var menu by remember { mutableStateOf(false) }
            TakoCard(onClick = { (nav.context as? TakoActivity)?.pendingLink?.value = Planner.link(i.kind) }, radius = 20.dp, padding = 14.dp, spacing = 4.dp, onLongClick = { menu = true }) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (i.id in fresh) Box(Modifier.size(8.dp).background(p.accent, CircleShape).semantics { contentDescription = tl("Nouveau", "New") })
                    Text(i.title, Modifier.weight(1f), style = t.titleSmall, color = p.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(L10n.dateTime(i.date), style = t.labelSmall, color = p.secondary)
                    DropdownMenu(menu, { menu = false }) { DropdownMenuItem({ Text(tk("common.delete"), color = p.danger) }, { menu = false; app.inbox.remove(i.id) }, leadingIcon = { Icon(sf("trash"), null, tint = p.danger) }) }
                }
                Text(i.body, style = t.bodySmall, color = p.secondary)
            }
        }
    }
}
