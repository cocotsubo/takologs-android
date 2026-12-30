package com.takohelp.takologs.ui.screens

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoActivity
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.notify.Notifier
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

// Page « Confidentialité » et écran de verrouillage de l'app iPhone (Features/PrivacyViews.swift).

/** Écran de verrouillage. Il recouvre l'app sans la fermer : une saisie en cours est retrouvée après le code. */
@Composable
fun LockScreen(activity: TakoActivity) {
    val app = TakoApp.instance
    val lock = app.lock
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val touch = LocalHapticFeedback.current
    val still = LocalReduceMotion.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val shake = remember { Animatable(0f) }
    var code by remember { mutableStateOf("") }
    val until by lock.waitUntil.collectAsState()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(until) { while (SystemClock.elapsedRealtime() < until) { now = SystemClock.elapsedRealtime(); delay(500) }; now = SystemClock.elapsedRealtime() }
    val wait = ((until - now + 999) / 1000).coerceAtLeast(0)
    val bio = remember { lock.settings.biometrics && lock.canUseBiometrics(activity) }
    fun biometrics() { if (bio) lock.askBiometrics(activity) {} }
    LaunchedEffect(Unit) { focus.clearFocus(true); biometrics() }
    BackHandler { activity.moveTaskToBack(true) }

    fun press(k: String) {
        when {
            k == "bio" -> biometrics()
            k == "del" -> code = code.dropLast(1)
            wait > 0 || code.length >= 6 -> Unit
            else -> {
                code += k
                touch.performHapticFeedback(HapticFeedbackType.VirtualKey)
                if (code.length < 4) return
                val r = lock.tryUnlock(code, code.length == 6)
                if (r != AppLock.Result.WRONG) code = ""
                else if (code.length == 6) {
                    code = ""
                    touch.performHapticFeedback(HapticFeedbackType.Reject)
                    if (!still) scope.launch { shake.snapTo(0f); shake.animateTo(1f, tween(350)) }
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().appGround().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }, Alignment.Center) {
        Column(Modifier.verticalScroll(rememberScrollState()).systemBarsPadding().padding(24.dp), Arrangement.spacedBy(26.dp), Alignment.CenterHorizontally) {
            TakoLogo(64.dp, vertical = true)
            val name = app.prefs.settings.value.name
            Text(
                if (wait > 0) tl("Trop d’essais. Réessaie dans $wait s.", "Too many attempts. Try again in $wait s.") else if (name.isEmpty()) tl("Entre ton code", "Enter your passcode") else tl("Re-bonjour $name", "Welcome back $name"),
                style = t.titleLarge, color = p.foreground, textAlign = TextAlign.Center,
            )
            val typed = code.length
            Row(
                Modifier.graphicsLayer { translationX = 10.dp.toPx() * sin(shake.value * PI.toFloat() * 4) }.semantics { contentDescription = tl("$typed chiffres tapés", "$typed digits typed") },
                Arrangement.spacedBy(14.dp),
            ) { repeat(6) { i -> Box(Modifier.size(14.dp).background(if (i < typed) p.accent else Color.Transparent, CircleShape).border(1.5.dp, p.accent, CircleShape)) } }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("bio", "0", "del")).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                        row.forEach { k ->
                            if (k == "bio" && !bio) Spacer(Modifier.size(74.dp))
                            else Box(
                                Modifier.glassClickable(label = when (k) { "bio" -> tl("Empreinte ou visage", "Fingerprint or face"); "del" -> tl("Effacer un chiffre", "Delete a digit"); else -> null }, scale = 1.08f) { press(k) }
                                    .size(74.dp).controlSurface(p, 100.dp),
                                Alignment.Center,
                            ) {
                                when (k) {
                                    "bio" -> Icon(sf("touchid"), null, Modifier.size(32.dp), tint = p.foreground)
                                    "del" -> Icon(sf("delete.left"), null, Modifier.size(26.dp), tint = p.foreground)
                                    else -> Text(k, style = t.headlineMedium.copy(fontSize = 30.sp).semi, color = p.foreground)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Quatre à six chiffres, masqués. */
@Composable
private fun PinField(value: String, label: String, onChange: (String) -> Unit) = OutlinedTextField(
    value, { v -> onChange(v.filter(Char::isDigit).take(6)) }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
)

/** Choix d'un code, tapé deux fois. `onDone` renvoie un message si le code est refusé. */
@Composable
private fun PinSetupSheet(title: String, onDismiss: () -> Unit, onDone: (String) -> String?) = Sheet(onDismiss, title) {
    val p = LocalPalette.current
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    PinField(first, tl("Code (4 à 6 chiffres)", "Code (4–6 digits)")) { first = it }
    PinField(second, tl("Confirmer le code", "Confirm the code")) { second = it }
    error?.let { Note(it, p.danger) }
    WideButton(tk("common.save"), prominent = true) {
        error = when {
            first.length < 4 -> tl("4 à 6 chiffres.", "4–6 digits.")
            first != second -> tl("Les deux codes ne correspondent pas.", "The codes don’t match.")
            else -> onDone(first)
        }
        if (error == null) onDismiss()
    }
    WideButton(tk("common.cancel")) { onDismiss() }
}

/** Demande le code actuel avant un changement. */
@Composable
private fun PinAskSheet(title: String, onDismiss: () -> Unit, onPin: (String) -> Boolean) = Sheet(onDismiss, title) {
    var code by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    PinField(code, tl("Code actuel", "Current code")) { code = it; wrong = false }
    if (wrong) Note(tl("Ce n’est pas le bon code.", "That’s not the right code."), LocalPalette.current.danger)
    WideButton(tl("Continuer", "Continue"), prominent = true, enabled = code.length >= 4) { if (onPin(code)) onDismiss() else { wrong = true; code = "" } }
    WideButton(tk("common.cancel")) { onDismiss() }
}

private enum class PinStep { NEW, CHANGE, CHANGED, OFF, DECOY }

@Composable
fun PrivacyScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val lock = app.lock
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val s by app.prefs.settings.collectAsState()
    val disguise by app.journal.disguise.collectAsState()
    val decoy = disguise == Disguise.DECOY
    val l = s.lock
    val on = l.enabled && lock.hasPin
    var step by remember { mutableStateOf<PinStep?>(null) }
    var wipe by remember { mutableStateOf(false) }
    SettingsPage(nav, tl("Réglages", "Settings"), tl("Confidentialité", "Privacy"), "lock.shield.fill", tl("Ce que TakoLogs garde, où, et comment le protéger.", "What TakoLogs keeps, where, and how to protect it.")) {
        item {
            SCard(tl("En bref", "In short"), "info.circle.fill") {
                Point("iphone", tl("Tout reste sur ton téléphone", "Everything stays on your phone"),
                    tl("Journal, profil, pharmacie, photos et réglages sont stockés dans l’app, dans l’espace privé et chiffré d’Android. Ils ne partent pas dans la sauvegarde automatique de Google.",
                        "Journal, profile, pharmacy, photos and settings live in the app, in Android’s private, encrypted storage. They are left out of Google’s automatic backup."))
                Point("person.crop.circle.badge.checkmark", tl("Compte : seulement si tu le choisis", "Account: only if you choose"),
                    tl("Sans compte, rien n’est envoyé. Avec un compte, ton journal est copié sur le serveur TakoLogs pour la synchronisation.", "Without an account, nothing is sent. With one, your journal is copied to the TakoLogs server for syncing."))
                Point("sparkles", "TakoAI",
                    tl("Ta question est envoyée au serveur TakoLogs puis au modèle d’IA (xAI). Tu choisis ci-dessous si ton profil et ta session y sont joints.",
                        "Your question goes to the TakoLogs server and then to the AI model (xAI). Below, you choose whether your profile and session are attached."))
                Point("eye.slash.fill", tl("Aucun pisteur", "No trackers"), tl("Pas de publicité, pas de mesure d’audience.", "No ads, no analytics."))
                Point("music.note", tl("Musique, fiches et images", "Music, cards and images"),
                    tl("La recherche musicale interroge l’API publique d’Apple (iTunes) ; les fiches sont complétées par PsychonautWiki et les photos d’articles viennent de Wikipédia. Seuls les mots cherchés sont transmis.",
                        "Music search queries Apple’s public iTunes API; cards are completed by PsychonautWiki and article photos come from Wikipedia. Only search terms are sent."))
            }
        }
        item {
            SCard(tl("Verrouillage", "Lock"), "lock.fill") {
                ToggleRow(tl("Verrouiller TakoLogs", "Lock TakoLogs"), null, on) { step = if (it) PinStep.NEW else PinStep.OFF }
                if (on) {
                    if (remember { lock.canUseBiometrics(ctx) }) ToggleRow(tl("Déverrouiller avec l’empreinte ou le visage", "Unlock with fingerprint or face"), null, l.biometrics) { v -> app.prefs.updateLock { it.copy(biometrics = v) } }
                    PickRow(tl("Verrouiller", "Lock"), listOf(0 to tl("Immédiatement", "Immediately"), 60 to tl("Après 1 min", "After 1 min"), 300 to tl("Après 5 min", "After 5 min"), 900 to tl("Après 15 min", "After 15 min")), l.delay) { v ->
                        app.prefs.updateLock { it.copy(delay = v) }
                    }
                    LinkRow("key.fill", tl("Changer le code", "Change code"), chevron = false) { step = PinStep.CHANGE }
                    LinkRow("lock.fill", tl("Verrouiller maintenant", "Lock now"), chevron = false) { lock.lockNow() }
                }
                Note(tl("Le code est haché (SHA-256 salé) et rangé chiffré par le Keystore d’Android. En cas d’oubli : désinstaller l’app efface aussi les données.",
                    "The code is hashed (salted SHA-256) and stored encrypted by Android’s Keystore. If you forget it, uninstalling the app also erases the data."))
            }
        }
        // Dans le leurre, rien ne dit qu'un autre journal existe.
        if (!decoy) item {
            SCard(tl("Journal leurre", "Decoy journal"), "theatermasks.fill") {
                Text(tl("Un second code ouvre un faux journal (vitamines, café, compléments). Ton vrai journal n’est alors ni affiché, ni chargé, ni synchronisé, et la notification de session disparaît.",
                    "A second code opens a fake journal (vitamins, coffee, supplements). Your real journal is then not shown, loaded or synced, and the session notification disappears."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                ToggleRow(tl("Activer le journal leurre", "Enable decoy journal"), null, on && l.decoy, enabled = on) { if (it) step = PinStep.DECOY else lock.setDecoy(null) }
                if (on && l.decoy) ToggleRow(tl("Secouer le téléphone affiche le leurre", "Shake to show the decoy"), tl("Verrouille puis entre ton vrai code pour revenir.", "Lock, then enter your real code to go back."), l.shake) { v ->
                    app.prefs.updateLock { it.copy(shake = v) }
                }
                if (!on) Note(tl("Active d’abord le verrouillage : le leurre s’ouvre avec son propre code.", "Turn on the lock first: the decoy opens with its own code."), p.warn)
            }
        }
        item {
            SCard(tl("Discrétion", "Discretion"), "eye.slash.fill") {
                ToggleRow(tl("Masquer le contenu des notifications", "Hide notification content"), null, s.hideNotifications) { v -> app.prefs.update { it.copy(hideNotifications = v) }; Notifier.updateSession(app) }
                ToggleRow(tl("Masquer l’app dans la liste des apps récentes", "Hide the app in the recent apps list"), null, l.cover) { v -> app.prefs.updateLock { it.copy(cover = v) } }
                ToggleRow(tl("TakoAI peut voir mon profil", "TakoAI can see my profile"), null, l.aiProfile) { v -> app.prefs.updateLock { it.copy(aiProfile = v) } }
                ToggleRow(tl("TakoAI peut voir ma session et mon journal récent", "TakoAI can see my session and recent journal"), null, s.aiJournalConsent) { v -> app.prefs.update { it.copy(aiJournalConsent = v) } }
            }
        }
        item {
            SCard(tl("Tes données", "Your data"), "externaldrive.fill") {
                Text(tl("Tu peux exporter ton journal à tout moment (Réglages › Données). Pour supprimer ton compte serveur, écris à l’adresse indiquée dans les mentions légales.",
                    "You can export your journal anytime (Settings › Data). To delete your server account, use the contact in the legal notice."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
                LinkRow("doc.text", tk("legal.title")) { nav.navigate("legal") }
                WideButton(tl("Effacer toutes mes données de ce téléphone", "Erase all my data from this phone"), "trash", destructive = true) { wipe = true }
            }
        }
    }
    when (step) {
        PinStep.NEW, PinStep.CHANGED -> PinSetupSheet(tl("Code de verrouillage", "Lock code"), { step = null }) { lock.setPin(it); null }
        PinStep.CHANGE -> PinAskSheet(tl("Changer le code", "Change code"), { if (step == PinStep.CHANGE) step = null }) { pin -> (lock.check(pin) == if (decoy) AppLock.Result.DECOY else AppLock.Result.REAL).also { if (it) step = PinStep.CHANGED } }
        PinStep.OFF -> PinAskSheet(tl("Couper le verrouillage", "Turn off the lock"), { step = null }) { lock.disable(it) }
        PinStep.DECOY -> PinSetupSheet(tl("Code du journal leurre", "Decoy journal code"), { step = null }) { if (lock.setDecoy(it)) null else tl("Choisis un code différent de celui du verrouillage.", "Choose a code different from the lock code.") }
        null -> Unit
    }
    if (wipe) EraseDialog(everything = true) { wipe = false }
}

@Composable
private fun Point(icon: String, title: String, text: String) {
    val p = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(sf(icon), null, Modifier.width(24.dp).size(22.dp), tint = p.accent)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = p.foreground)
            Text(text, style = MaterialTheme.typography.bodySmall, color = p.secondary)
        }
    }
}

/** Confirmation avant d'effacer le journal seul, ou tout ce que l'app garde. */
@Composable
fun EraseDialog(everything: Boolean, onDismiss: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val synced = app.account.isSignedIn && app.journal.isReal
    AlertDialog(
        onDismiss,
        title = { Text(if (everything) tl("Effacer définitivement toutes les données de ce téléphone ?", "Permanently erase all data on this phone?") else tl("Effacer tout le journal de ce téléphone ?", "Erase the entire journal on this phone?")) },
        text = {
            Text(
                (if (everything) tl("Journal, pharmacie, discussion avec TakoAI et photo de profil seront supprimés. ", "Journal, pharmacy, TakoAI chat and profile picture will be deleted. ") else "") +
                    (if (synced) tl("Tu es connecté : les sessions seront aussi effacées de ton compte et de tes autres appareils à la prochaine synchro. ", "You are signed in: sessions will also be erased from your account and other devices at the next sync. ") else "") +
                    tl("C’est irréversible.", "This can’t be undone."),
            )
        },
        confirmButton = {
            TextButton({
                app.journal.eraseAll()
                if (everything) app.assistant.erase()
                // Dans le leurre, seul le faux journal est effacé.
                if (everything && app.journal.isReal) {
                    app.pharmacy.items.value.forEach { app.pharmacy.delete(it.id) }
                    app.appScope.launch { app.social.setAvatar(null) }
                }
                onDismiss()
            }) { Text(if (everything) tl("Tout effacer", "Erase everything") else tk("common.delete"), color = p.danger) }
        },
        dismissButton = { TextButton(onDismiss) { Text(tk("common.cancel")) } },
    )
}
