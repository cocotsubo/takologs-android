package com.takohelp.takologs.ui

import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Music
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.tl
import kotlin.math.floor
import kotlin.math.pow

/**
 * Mode fête caché : trois secondes d'appui sur le logo de l'accueil. L'interface passe en rose et noir et rebondit
 * sur le tempo, avec l'extrait public d'un morceau trouvé sur iTunes. Sans réseau, le rebond continue sans son.
 */
object PartyMode {
    private const val QUERY = "BOOMBAYAH"
    const val BPM = 125
    val pink = Color(0xFFFF2D8E)
    val black = Color(0xFF0A0A0C)

    var active by mutableStateOf(false)
        private set
    var label by mutableStateOf<String?>(null)
        private set
    var silent by mutableStateOf(false)
        private set
    private var player: MediaPlayer? = null

    fun start() {
        if (active) return
        active = true; silent = false; label = null
        TakoApp.instance.trophies.event(TrophyEvent.PARTY_MODE)
    }

    fun stop() { active = false; label = null; player?.release(); player = null }

    suspend fun loadSound() {
        val t = Music.search(QUERY).firstOrNull { it.previewUrl?.startsWith("https://") == true }
        if (!active) return
        if (t == null) { silent = true; return }
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(t.previewUrl); isLooping = true
                setOnPreparedListener { if (active) it.start() }
                setOnErrorListener { _, _, _ -> silent = true; label = null; true }
                prepareAsync()
            }
            label = listOf(t.title, t.artist).filter { it.isNotBlank() }.joinToString(" · ")
        }.onFailure { silent = true }
    }

    /** 1 sur le temps, puis retombée douce. */
    fun pulse(seconds: Float): Float { val b = seconds * BPM / 60; return (1 - (b - floor(b))).pow(2.2f) }
}

/** Trois secondes d'appui sur le logo. */
fun Modifier.partyTrigger(): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown()
            var up = false
            val done = withTimeoutOrNull(3000) { waitForUpOrCancellation(); up = true }
            if (done == null && !up) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (PartyMode.active) PartyMode.stop() else PartyMode.start() }
        }
    }
}

/** Rebond et couleurs, posés sur toute la navigation. Animations réduites : couleurs seules. */
@Composable
fun Modifier.party(): Modifier {
    if (!PartyMode.active) return this
    val still = LocalReduceMotion.current
    var pulse by remember { mutableFloatStateOf(0f) }
    if (!still) LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { pulse = PartyMode.pulse((it - start) / 1e9f) }
    }
    return graphicsLayer { val k = 1 - pulse * 0.018f; scaleX = k; scaleY = k; rotationZ = if (still) 0f else (pulse - 0.5f) * 0.8f }.drawWithContent {
        drawContent()
        drawRect(Brush.linearGradient(listOf(PartyMode.pink.copy(alpha = 0.28f), PartyMode.black.copy(alpha = 0.42f))), blendMode = BlendMode.Hardlight)
        val w = (5 + pulse * 10).dp.toPx()
        drawRoundRect(PartyMode.pink.copy(alpha = 0.35f + pulse * 0.5f), cornerRadius = CornerRadius(46.dp.toPx()), style = Stroke(w))
    }
}

@Composable
fun BoxScope.PartyBanner(bottom: androidx.compose.ui.unit.Dp) {
    if (!PartyMode.active) return
    LaunchedEffect(Unit) { PartyMode.loadSound() }
    BackHandler { PartyMode.stop() }
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.align(Alignment.BottomCenter).padding(24.dp, 0.dp, 24.dp, bottom + 16.dp).background(PartyMode.black.copy(alpha = 0.88f), shape).border(2.dp, PartyMode.pink, shape).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tl("Mode fête", "Party mode"), style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(PartyMode.label ?: if (PartyMode.silent) tl("Extrait introuvable : ça rebondit quand même.", "Preview not found: it still bounces.") else tl("Chargement de l’extrait…", "Loading the preview…"),
                style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton({ PartyMode.stop() }) { Text(tl("Arrêter", "Stop"), color = Color.White) }
        }
    }
}
