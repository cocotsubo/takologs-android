package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// « Mon compte », connexion et profil de santé de l'app iPhone (Features/MoreHub.swift, Features/Account.swift, Features/ProfileSettings.swift).

@Composable
fun AccountHubScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val scope = rememberCoroutineScope()
    val s by app.prefs.settings.collectAsState()
    val user by app.account.user.collectAsState()
    val syncing by app.account.syncing.collectAsState()
    val status by app.account.status.collectAsState()
    val avatar by app.social.avatarVersion.collectAsState()
    var note by remember { mutableStateOf<String?>(null) }
    val photo = rememberPhotoPicker { b -> Images.avatar(b)?.let { app.social.setAvatar(it) } }
    LaunchedEffect(avatar) { if (avatar > 0) app.trophies.event(TrophyEvent.AVATAR) }
    SettingsPage(nav, tl("Compte", "Account"), tl("Mon compte", "My account"), "person.crop.circle.fill") {
        item {
            SCard(tl("Photo de profil", "Profile picture")) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    MyAvatar(92.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilledTonalButton(photo) { Label(tl("Choisir une photo", "Choose a photo"), "photo") }
                        if (avatar > 0) TextButton({ scope.launch { app.social.setAvatar(null) } }) { Text(tl("Retirer", "Remove"), style = t.bodySmall, color = p.danger) }
                    }
                }
                Text(tl("Ou choisis un avatar TakoLogs :", "Or pick a TakoLogs avatar:"), style = t.bodyMedium.semi, color = p.foreground)
                AdaptiveGrid(LogoAvatar.all, 64.dp, 12.dp) { a ->
                    Column(
                        Modifier.fillMaxWidth().glassClickable(label = tl("Avatar ${a.name}", "${a.name} avatar")) { scope.launch { app.social.setAvatar(withContext(Dispatchers.Default) { a.jpeg() }) } },
                        Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
                    ) {
                        LogoAvatarImage(a, 58.dp)
                        Text(a.name, style = t.labelSmall, color = p.foreground, maxLines = 1)
                    }
                }
            }
        }
        item {
            SCard(tl("Identité", "Identity")) {
                var name by remember { mutableStateOf(s.name) }
                OutlinedTextField(name, { v -> name = v.take(40); app.prefs.update { it.copy(name = name.trim()) } }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Ton prénom ou pseudo", "Your first name or nickname")) }, singleLine = true)
                LinkRow("slider.horizontal.3", tl("Corps, tolérances et traitements", "Body, tolerance and medication")) { nav.navigate("body") }
                Note(tl("Ces infos restent sur ton téléphone. Elles servent seulement à ajuster les dosages et les conseils.", "This stays on your phone. It’s only used to tune dosages and advice."))
            }
        }
        item {
            SCard(tl("Où vivent tes données", "Where your data lives")) {
                val cloud = s.autoSync
                Storage("iphone", tl("Local uniquement", "Local only"), tl("Tout reste sur ce téléphone, rien ne part sur internet. Le plus confidentiel. Pense aux sauvegardes.", "Everything stays on this phone, nothing goes online. Most private. Remember backups."), !cloud) {
                    app.prefs.update { it.copy(autoSync = false) }
                }
                Storage("icloud.fill", "TakoCloud", tl("Journal synchronisé avec l’app iPhone et le site, sur nos serveurs en Europe. Il faut un compte.", "Journal synced with the iPhone app and the website, on our servers in Europe. Requires an account."), cloud,
                    if (cloud && user == null) tl("Connecte-toi ci-dessous pour activer la synchro.", "Sign in below to turn on sync.") else null) {
                    app.prefs.update { it.copy(autoSync = true) }
                    app.scheduleAutoSync()
                }
                Note(tl("Tu peux changer quand tu veux. Repasser en Local arrête la synchro mais ne supprime rien du cloud.", "You can switch any time. Going back to Local stops syncing but deletes nothing from the cloud."))
            }
        }
        item {
            SCard(tl("Compte TakoLogs", "TakoLogs account")) {
                val u = user
                if (u == null) {
                    Note(tl("Un compte n’est utile que pour TakoCloud (synchro entre appareils) et TakoApp. Sans compte, l’app marche entièrement.", "An account is only needed for TakoCloud (sync between devices) and TakoApp. Without one, the app works fully."))
                    WideButton(tl("Se connecter ou créer un compte", "Sign in or create an account"), "person.badge.plus", prominent = true) { nav.navigate("account") }
                    return@SCard
                }
                Text(u.email, style = t.bodyMedium.semi, color = p.foreground)
                if (s.lastSync > 0) Note(tl("Dernière synchro : ", "Last sync: ") + L10n.dateTime(s.lastSync))
                status?.takeIf { it.isNotBlank() }?.let { Note(it, p.accent) }
                FilledTonalButton({ scope.launch { if (app.account.sync(app.journal)) app.trophies.event(TrophyEvent.SYNC) } }, enabled = !syncing) { Label(if (syncing) tl("Synchronisation…", "Syncing…") else tl("Synchroniser", "Sync now"), "arrow.triangle.2.circlepath") }
                LinkRow("key.fill", tl("Changer mon mot de passe (lien par e-mail)", "Change password (email link)"), chevron = false) {
                    scope.launch { note = runCatching { app.account.forgot(u.email) }.fold({ tk("login.resetSent") }, { it.message }) }
                }
                note?.let { Note(it, p.good) }
                LinkRow("rectangle.portrait.and.arrow.right", tk("common.signOut"), color = p.danger, chevron = false) { scope.launch { app.account.logout() } }
            }
        }
    }
}

@Composable
private fun Storage(icon: String, title: String, text: String, on: Boolean, hint: String? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().glassClickable(role = Role.RadioButton, scale = 1.01f, onClick = onClick).clip(shape).background(p.accent.copy(alpha = if (on) 0.12f else 0.04f)).padding(12.dp).semantics { selected = on },
        Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(32.dp), Alignment.Center) { Icon(sf(icon), null, Modifier.size(27.dp), tint = p.accent) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text(title, style = t.titleMedium, color = p.foreground)
            Text(text, style = t.labelMedium, color = p.secondary)
            if (hint != null) Text(hint, style = t.labelMedium.semi, color = p.accent)
        }
        Icon(sf(if (on) "checkmark.circle.fill" else "circle"), null, Modifier.size(24.dp), tint = if (on) p.accent else p.secondary)
    }
}

// ---------------------------------------------------------------- Connexion

/** Mot de passe, avec « afficher » et, pour un nouveau, la longueur qui manque. */
@Composable
fun PasswordField(value: String, isNew: Boolean, onChange: (String) -> Unit, onDone: () -> Unit = {}) {
    val p = LocalPalette.current
    var visible by remember { mutableStateOf(false) }
    val n = value.codePointCount(0, value.length)
    val ok = n >= 8 && value.length <= 128
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value, onChange, Modifier.fillMaxWidth(), placeholder = { Text(tk(if (isNew) "login.passwordPh" else "login.password")) }, singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Go), keyboardActions = KeyboardActions { onDone() },
            trailingIcon = {
                Icon(sf(if (visible) "eye.slash" else "eye"), if (visible) tl("Masquer le mot de passe", "Hide password") else tl("Afficher le mot de passe", "Show password"), Modifier.glassClickable { visible = !visible }.size(24.dp), tint = p.secondary)
            },
        )
        if (isNew) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(sf(if (ok) "checkmark.circle.fill" else "circle"), null, Modifier.size(16.dp), tint = if (ok) p.good else p.secondary)
            Text(
                when {
                    n == 0 -> tl("8 caractères minimum", "At least 8 characters")
                    n == 7 -> tl("Encore 1 caractère", "1 more character")
                    n < 8 -> tl("Encore ${8 - n} caractères", "${8 - n} more characters")
                    ok -> tl("Longueur suffisante", "Long enough")
                    else -> tl("128 caractères maximum", "128 characters maximum")
                }, style = MaterialTheme.typography.labelMedium.semi, color = if (ok) p.good else p.secondary,
            )
        }
    }
}

private enum class Sign { LOGIN, SIGNUP, FORGOT, RESET }

@Composable
fun AccountScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val scope = rememberCoroutineScope()
    val user by app.account.user.collectAsState()
    val status by app.account.status.collectAsState()
    val syncing by app.account.syncing.collectAsState()
    val s by app.prefs.settings.collectAsState()
    var mode by rememberSaveable { mutableStateOf(Sign.LOGIN) }
    var email by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(s.name) }
    var token by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }

    fun submit() {
        if (busy) return
        busy = true; message = null; error = false
        scope.launch {
            try {
                if (mode in listOf(Sign.SIGNUP, Sign.RESET) && password.length < 8) throw NetError("weak_password", tk("login.errPassword"))
                when (mode) {
                    Sign.LOGIN -> { app.account.login(email, password); password = ""; app.account.sync(app.journal) }
                    Sign.SIGNUP -> {
                        val sent = app.account.signup(email, name, password)
                        message = if (sent) tl("Compte créé. Vérifie ta boîte mail, puis connecte-toi.", "Account created. Check your inbox, then sign in.") else tl("Compte créé. Tu peux te connecter.", "Account created. You can sign in.")
                        mode = Sign.LOGIN
                    }
                    Sign.FORGOT -> { app.account.forgot(email); message = tk("login.resetSent") }
                    Sign.RESET -> { app.account.reset(token, password); password = ""; message = tl("Mot de passe mis à jour.", "Password updated."); mode = Sign.LOGIN }
                }
            } catch (e: NetError) { error = true; message = e.message } catch (_: Exception) { error = true; message = tk("login.errGeneric") }
            busy = false
        }
    }

    SettingsPage(nav, tk("nav.compte"), tk("profile.account"), "person.crop.circle.fill", tk("login.private")) {
        val u = user
        if (u != null) {
            item {
                TakoCard(spacing = 6.dp) {
                    Text(tk("profile.signedInAs", "name" to u.name.ifEmpty { u.email }), style = t.titleMedium, color = p.foreground)
                    Text(u.email, style = t.bodySmall, color = p.secondary)
                    if (s.lastSync > 0) Note(tl("Dernière synchro : ", "Last sync: ") + L10n.dateTime(s.lastSync))
                    status?.takeIf { it.isNotBlank() }?.let { Text(it, style = t.labelMedium.bold, color = p.accent) }
                }
            }
            item { WideButton(if (syncing) tl("Synchronisation…", "Syncing…") else tl("Synchroniser maintenant", "Sync now"), "arrow.triangle.2.circlepath", prominent = true, enabled = !syncing) { scope.launch { if (app.account.sync(app.journal)) app.trophies.event(TrophyEvent.SYNC) } } }
            item { WideButton(tk("common.signOut"), "rectangle.portrait.and.arrow.right", destructive = true) { scope.launch { app.account.logout() } } }
            return@SettingsPage
        }
        item {
            SCard {
                Text(tk(when (mode) { Sign.LOGIN -> "login.login"; Sign.SIGNUP -> "login.signup"; else -> "login.reset" }), style = t.titleLarge, color = p.foreground)
                Text(tk(when (mode) { Sign.LOGIN -> "login.loginBody"; Sign.SIGNUP -> "login.signupBody"; Sign.FORGOT -> "login.resetBody"; Sign.RESET -> "login.resetConfirm" }), style = t.bodySmall, color = p.secondary)
                if (mode != Sign.RESET) OutlinedTextField(email, { email = it.trim() }, Modifier.fillMaxWidth(), placeholder = { Text(tk("login.emailPh")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false))
                if (mode == Sign.SIGNUP) OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Ton prénom ou pseudo", "Your name or nickname")) }, singleLine = true)
                if (mode == Sign.RESET) OutlinedTextField(token, { token = it.trim() }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Code du lien reçu par e-mail", "Token from the email link")) }, singleLine = true, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
                if (mode != Sign.FORGOT) PasswordField(password, mode != Sign.LOGIN, { password = it; if (error) { message = null; error = false } }, ::submit)
                message?.let { Text(it, style = t.bodySmall.semi, color = if (error) p.danger else p.good) }
                val ready = when (mode) { Sign.RESET -> token.isNotEmpty() && password.isNotEmpty(); Sign.FORGOT -> '@' in email; else -> '@' in email && password.isNotEmpty() }
                WideButton(when (mode) { Sign.LOGIN -> tk("login.submitLogin"); Sign.SIGNUP -> tk("login.submitSignup"); Sign.FORGOT -> tl("Envoyer le lien", "Send the link"); Sign.RESET -> tk("common.save") }, prominent = true, enabled = !busy && ready) { submit() }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                @Composable
                fun Go(text: String, to: Sign) = TextButton({ message = null; error = false; mode = to }) { Text(text, style = t.labelLarge.bold, color = p.accent) }
                when (mode) {
                    Sign.LOGIN -> { Go(tk("login.switchSignup"), Sign.SIGNUP); Go(tk("login.forgot"), Sign.FORGOT) }
                    Sign.SIGNUP -> Go(tk("login.switchLogin"), Sign.LOGIN)
                    Sign.FORGOT -> { Go(tk("common.back"), Sign.LOGIN); Go(tl("J’ai déjà un code", "I already have a code"), Sign.RESET) }
                    Sign.RESET -> Go(tk("common.back"), Sign.LOGIN)
                }
            }
        }
        item { Note(tl("Le compte est facultatif. Il synchronise ton journal avec l’app iPhone et le site, et sert à TakoApp.", "An account is optional. It syncs your journal with the iPhone app and the website, and is used by TakoApp.")) }
    }
}

// ---------------------------------------------------------------- Corps, tolérances et traitements

@Composable
fun BodyScreen(nav: NavHostController) = SettingsPage(nav, tl("Profil", "Profile"), tl("Toi", "You"), "person.fill",
    tl("Sert aux conseils de dose, à l’alcoolémie et à Tako. Reste sur l’appareil.", "Used for dose advice, blood alcohol and Tako. Stays on device.")) {
    item { BodyForm() }
    item { Text(tl("Tolérance actuelle", "Current tolerance"), style = MaterialTheme.typography.titleLarge, color = LocalPalette.current.foreground) }
    item { ToleranceForm() }
    item { Text(tl("Traitements", "Medication"), style = MaterialTheme.typography.titleLarge, color = LocalPalette.current.foreground) }
    item { MedicationForm() }
}

@Composable
fun BodyForm() {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val u by app.prefs.profile.collectAsState()
    @Composable
    fun Number(label: String, unit: String, value: Double, range: ClosedFloatingPointRange<Float>, set: (Double) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = t.titleMedium, color = p.foreground)
            Text(if (value > 0) "${value.toInt()} $unit" else "—", style = t.titleLarge, color = p.foreground)
        }
        Slider(if (value > 0) value.toFloat() else (range.start + range.endInclusive) / 2.6f, { set(Math.round(it).toDouble()) }, Modifier.fillMaxWidth(), valueRange = range)
    }
    SCard {
        Number(tl("Poids", "Weight"), "kg", u.weightKg, 30f..200f) { v -> app.prefs.updateProfile { it.copy(weightKg = v) } }
        Number(tl("Taille", "Height"), "cm", u.heightCm, 120f..220f) { v -> app.prefs.updateProfile { it.copy(heightCm = v) } }
        Text(tl("Sexe (pour l’alcoolémie)", "Sex (for blood alcohol)"), style = t.labelLarge.bold, color = p.secondary)
        SegmentedRow(listOf("" to "—", "m" to tl("Homme", "Male"), "f" to tl("Femme", "Female"), "x" to tl("Autre", "Other")), u.sex) { v -> app.prefs.updateProfile { it.copy(sex = v) } }
        Text(tl("Âge", "Age"), style = t.labelLarge.bold, color = p.secondary)
        SegmentedRow(UserProfile.ages.map { it to it.replace('-', '–').ifEmpty { "—" } }, u.ageRange) { v -> app.prefs.updateProfile { it.copy(ageRange = v) } }
        u.bmi?.let { Note(tl("IMC ≈ ", "BMI ≈ ") + String.format(L10n.locale, "%.1f", it)) }
    }
}

@Composable
fun ToleranceForm() {
    val app = TakoApp.instance
    val u by app.prefs.profile.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ToleranceFamily.all.forEach { f ->
            TakoCard(radius = 20.dp, padding = 14.dp, spacing = 8.dp) {
                Text("${f.emoji}  ${f.label}", style = MaterialTheme.typography.titleMedium, color = LocalPalette.current.foreground)
                SegmentedRow(ToleranceLevel.entries.map { it to it.label }, u.level(f.id)) { v -> app.prefs.updateProfile { it.copy(tolerance = it.tolerance + (f.id to v.ordinal)) } }
            }
        }
    }
}

@Composable
fun MedicationForm() {
    val app = TakoApp.instance
    val u by app.prefs.profile.collectAsState()
    SCard {
        MedicationFlag.all.forEach { m -> ToggleRow(m.label, null, m.id in u.medications) { on -> app.prefs.updateProfile { it.copy(medications = if (on) it.medications + m.id else it.medications - m.id) } } }
        Note(tl("Ces informations restent sur ton téléphone et servent uniquement aux alertes d’interaction et à Tako.", "This stays on your phone and is only used for interaction alerts and Tako."))
    }
}
