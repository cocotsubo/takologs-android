package com.takohelp.takologs.ui.screens

import android.net.Uri
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import com.takohelp.takologs.ui.kit.AlertDialog
import com.takohelp.takologs.ui.kit.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.takohelp.takologs.ui.kit.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.CallCenter.Phase
import com.takohelp.takologs.core.VoicePlayer
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ContactAvatar
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.WebCallEngine
import kotlinx.coroutines.delay

/** Demande le micro (et la caméra) puis lance `go(accordé)`. */
@Composable
internal fun rememberCallPermission(go: (video: Boolean, granted: Boolean) -> Unit): (Boolean) -> Unit {
    val ctx = LocalContext.current
    val action by rememberUpdatedState(go)
    var video by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { action(video, missing(ctx, video).isEmpty()) }
    return { v -> video = v; missing(ctx, v).let { if (it.isEmpty()) action(v, true) else ask.launch(it) } }
}

private fun missing(ctx: Context, video: Boolean) = listOfNotNull(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA.takeIf { video })
    .filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }.toTypedArray()

/** Lance un appel vers un contact, après l'autorisation d'Android. */
@Composable
internal fun rememberCaller(onRefused: (String) -> Unit): (peer: String, video: Boolean) -> Unit {
    // Gardé si l'écran est recréé pendant la demande d'autorisation.
    var peer by rememberSaveable { mutableStateOf("") }
    val ask = rememberCallPermission { video, ok ->
        if (ok) TakoApp.instance.calls.start(peer, video)
        else onRefused(tl("Autorise le micro (et la caméra) pour TakoLogs dans les réglages d’Android.", "Allow the microphone (and camera) for TakoLogs in Android settings."))
    }
    return { p, video -> peer = p; ask(video) }
}

/** Menu d'un contact (appui long) : message, appels, raccourci. */
@Composable
internal fun ContactMenuItems(nav: NavHostController, id: String, close: () -> Unit, call: (String, Boolean) -> Unit) {
    val app = TakoApp.instance
    val pinned by app.social.pinned.collectAsState()
    @Composable fun entry(label: String, f: () -> Unit) = DropdownMenuItem({ Text(label) }, { close(); f() })
    entry(tl("Message", "Message")) { nav.navigate("messages/${Uri.encode(id)}") }
    entry(tl("Appel vocal", "Voice call")) { call(id, false) }
    entry(tl("Appel vidéo", "Video call")) { call(id, true) }
    entry(if (id in pinned) tl("Retirer des raccourcis", "Remove from shortcuts") else tl("Ajouter aux raccourcis", "Add to shortcuts")) { app.social.togglePin(id) }
    entry(tl("Fiche du contact", "Contact card")) { nav.navigate("contact/${Uri.encode(id)}") }
}

/** Écran d'appel, entrant ou sortant, par-dessus toute l'app. */
@Composable
fun CallOverlay() {
    val app = TakoApp.instance
    val calls = app.calls
    val s by calls.state.collectAsState()
    val c = s.call ?: return
    val p = LocalPalette.current
    val person = app.social.person(c.peer)
    var info by remember { mutableStateOf(false) }
    val answer = rememberCallPermission { _, ok -> if (ok) calls.accept() else calls.refused() }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(c.id) { VoicePlayer.stop() }
    BackHandler { }

    Box(Modifier.fillMaxSize().background(Color(0xFF0B0D14)).background(Brush.verticalGradient(listOf(p.accent.copy(alpha = 0.45f), Color.Transparent))).clickable(remember { MutableInteractionSource() }, null) {}) {
        val web = (calls.engine as? WebCallEngine)?.view
        if (web != null && s.phase != Phase.Incoming) AndroidView({ ctx ->
            FrameLayout(ctx).apply { (web.parent as? ViewGroup)?.removeView(web); addView(web, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)) }
        }, Modifier.fillMaxSize().alpha(if (c.video) 1f else 0.02f), onRelease = { it.removeAllViews() })
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if ((!c.video || s.phase != Phase.Active) && person != null) ContactAvatar(person, 118.dp)
            Text(person?.display ?: tl("Contact", "Contact"), style = MaterialTheme.typography.headlineMedium, color = Color.White, textAlign = TextAlign.Center)
            Text(status(s.phase, c.video, s.startedAt), style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.88f), textAlign = TextAlign.Center)
            Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable(onClickLabel = tl("En savoir plus", "Learn more")) { info = true }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, null, Modifier.size(14.dp), tint = Color.White)
                Text(tl("Chiffré de bout en bout", "End-to-end encrypted"), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
            Box(Modifier.weight(1f))
            s.safetyCode?.takeIf { s.phase == Phase.Active }?.let { code ->
                Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 14.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(code, fontSize = 24.sp)
                    Text(tl("Code de sécurité : le même chez vous deux", "Security code: the same on both phones"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(if (s.phase == Phase.Incoming) 70.dp else 18.dp)) {
                val red = Color(0xFFE0383E)
                when (s.phase) {
                    Phase.Incoming -> {
                        CallButton(Icons.Default.CallEnd, tl("Refuser", "Decline"), red) { calls.decline() }
                        CallButton(if (c.video) Icons.Default.Videocam else Icons.Default.Call, tl("Accepter", "Accept"), Color(0xFF2FA84F)) { answer(c.video) }
                    }
                    is Phase.Ended, Phase.Idle -> {}
                    else -> {
                        CallButton(if (s.muted) Icons.Default.MicOff else Icons.Default.Mic, if (s.muted) tl("Réactiver le micro", "Unmute") else tl("Couper le micro", "Mute"), on = s.muted) { calls.toggleMute() }
                        if (c.video) {
                            CallButton(if (s.cameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff, if (s.cameraOn) tl("Couper la caméra", "Turn camera off") else tl("Activer la caméra", "Turn camera on"), on = !s.cameraOn) { calls.toggleCamera() }
                            CallButton(Icons.Default.Cameraswitch, tl("Changer de caméra", "Switch camera")) { calls.flipCamera() }
                        } else CallButton(Icons.AutoMirrored.Filled.VolumeUp, tl("Haut-parleur", "Speaker"), on = s.speaker) { calls.toggleSpeaker() }
                        CallButton(Icons.Default.CallEnd, tl("Raccrocher", "Hang up"), red) { calls.hangUp() }
                    }
                }
            }
        }
    }
    if (info) AlertDialog({ info = false }, title = { Text(tl("Appels chiffrés", "Encrypted calls")) }, confirmButton = { TextButton({ info = false }) { Text("OK") } }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tl("L’appel passe directement d’un téléphone à l’autre et il est chiffré de bout en bout. Ses clés sont échangées dans votre discussion TakoApp, elle-même chiffrée : personne, pas même TakoLogs, ne peut l’écouter ni le voir.", "The call goes straight from one phone to the other and is end-to-end encrypted. Its keys are exchanged in your TakoApp chat, itself encrypted: nobody, not even TakoLogs, can listen or watch."))
            Text(tl("Si les 4 emojis du code de sécurité sont les mêmes sur vos deux écrans, personne ne s’est glissé entre vous.", "If the 4 emojis of the security code match on both screens, nobody is in between."))
            Text(tl("À savoir : en appel direct, ton correspondant peut voir l’adresse IP de ta connexion. Certains réseaux bloquent l’appel direct. Garde l’app ouverte pendant l’appel.", "Good to know: in a direct call, the other person can see your IP address. Some networks block direct calls. Keep the app open during the call."))
        }
    })
}

@Composable
private fun status(phase: Phase, video: Boolean, startedAt: Long?): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt) { while (startedAt != null) { now = System.currentTimeMillis(); delay(1_000) } }
    return when (phase) {
        Phase.Idle -> ""
        Phase.Outgoing -> tl("Préparation de l’appel…", "Setting up the call…")
        Phase.Ringing -> tl("Ça sonne…", "Ringing…")
        Phase.Incoming -> if (video) tl("Appel vidéo entrant", "Incoming video call") else tl("Appel vocal entrant", "Incoming voice call")
        Phase.Connecting -> tl("Connexion chiffrée…", "Encrypted connection…")
        Phase.Active -> ((now - (startedAt ?: now)) / 1000).coerceAtLeast(0).let { "%02d:%02d".format(it / 60, it % 60) }
        is Phase.Ended -> phase.reason
    }
}

@Composable
private fun CallButton(icon: ImageVector, label: String, fill: Color? = null, on: Boolean = false, onClick: () -> Unit) =
    Box(Modifier.size(64.dp).clip(CircleShape).background(fill ?: if (on) Color.White else Color.White.copy(alpha = 0.18f)).clickable(onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(28.dp), tint = if (on) Color.Black else Color.White)
    }
