package com.takohelp.takologs.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import kotlin.random.Random

private val Trophy.Family.icon: String get() = when (this) {
    Trophy.Family.DISCOVERY -> "sparkles"
    Trophy.Family.JOURNAL -> "book.closed.fill"
    Trophy.Family.SOBRIETY -> "leaf.fill"
    Trophy.Family.MUSIC -> "music.note"
    Trophy.Family.SOCIAL -> "person.2.fill"
}

@Composable
fun TrophiesScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val won by app.trophies.unlocked.collectAsState()
    LaunchedEffect(Unit) { app.trophies.event(TrophyEvent.TROPHIES_READ); app.trophies.evaluate(app.journal.db.value) }
    val count = Trophies.all.count { it.id in won }
    TakoPage({ nav.popBackStack() }) {
        item {
            SectionHeader(tl("$count sur ${Trophies.all.size}", "$count of ${Trophies.all.size}"), tl("Trophées", "Trophies"),
                tl("Découvre l’app, tiens ton journal, fais des pauses : chaque étape compte.", "Explore the app, keep your journal, take breaks: every step counts."), sf("trophy.fill"))
        }
        item { LinearProgressIndicator({ count / Trophies.all.size.toFloat() }) }
        Trophy.Family.entries.forEach { family ->
            val list = Trophies.all.filter { it.family == family }
            item { CardTitle(family.label, sf(family.icon)) }
            item { AdaptiveGrid(list, 150.dp, 10.dp) { TrophyTile(it, won[it.id]) } }
        }
    }
}

@Composable
private fun TrophyTile(t: Trophy, at: Long?) {
    val p = LocalPalette.current
    val type = MaterialTheme.typography
    TakoCard(Modifier.fillMaxHeight(), radius = 18.dp, padding = 12.dp, spacing = 6.dp) {
        Text(t.emoji, if (at != null) Modifier else Modifier.alpha(0.45f).grey(), fontSize = 34.sp, lineHeight = 42.sp)
        Text(t.title, style = type.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(t.detail, style = type.labelMedium, color = p.secondary, minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (at != null) Text(L10n.dateTime(at), style = type.labelSmall, color = p.accent)
        else LinearProgressIndicator({ TakoApp.instance.trophies.progress(t) }, Modifier.padding(vertical = 5.dp))
    }
}

private val greyPaint = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }

/** Emoji en gris : le trophée n'est pas encore gagné. */
private fun Modifier.grey() = drawWithContent { drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), greyPaint); drawContent(); it.restore() } }

/** Félicitations en plein écran, un trophée à la fois. */
@Composable
fun TrophyCelebration() {
    val app = TakoApp.instance
    val list by app.trophies.celebrating.collectAsState()
    val t = list.firstOrNull() ?: return
    key(t.id) { Celebration(t, list.size - 1) { app.trophies.celebrated() } }
}

@Composable
private fun Celebration(t: Trophy, remaining: Int, onClose: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val type = MaterialTheme.typography
    val still = LocalReduceMotion.current
    val won by app.trophies.unlocked.collectAsState()
    val theme = remember(t.id) { FantasyTheme.entries.filter { it.trophy == t.id } }
    // Sur ce fond sombre, l'accent des thèmes clairs manque de lumière : on prend celui du thème sombre.
    val accent = if (hueOf(p.accent) < 0) Color.White else androidx.compose.ui.graphics.lerp(p.accent, Color.White, if (p.isDark) 0f else 0.35f)
    val pop = remember { Animatable(if (still) 1f else 0.2f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(0.5f, 110f)) }
    val shine = if (still) 0.5f else rememberInfiniteTransition("trophy").animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearOutSlowInEasing)), "shine").value
    BackHandler(onBack = onClose)
    Box(
        Modifier.fillMaxSize().background(Color(0xFF0B0A09)).background(Brush.verticalGradient(listOf(p.accent.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.92f))))
            .clickable(remember { MutableInteractionSource() }, null, onClick = {}),
        Alignment.Center,
    ) {
        if (!still) Confetti(p.accent)
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            Text(tl("Trophée débloqué", "Trophy unlocked"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = type.titleSmall.copy(letterSpacing = 2.sp), color = accent)
            Box(
                Modifier.size(190.dp).drawBehind {
                    drawCircle(p.accent.copy(alpha = 0.28f), size.minDimension / 2 * (0.92f + 0.2f * shine))
                    drawCircle(accent.copy(alpha = 0.5f * (1 - shine)), size.minDimension / 2 * (1 + 0.25f * shine), style = Stroke(2.dp.toPx()))
                },
                Alignment.Center,
            ) { Text(t.emoji, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = -25f * (1 - (pop.value - 0.2f) / 0.8f) }, fontSize = 92.sp, lineHeight = 112.sp) }
            Text(t.title, style = type.headlineLarge, color = Color.White, textAlign = TextAlign.Center)
            Text(t.detail, Modifier.padding(horizontal = 12.dp), style = type.bodyMedium, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
            theme.forEach { f -> Text(tl("Nouveau thème : ${f.emoji} ${f.label}", "New theme: ${f.emoji} ${f.label}"), style = type.titleSmall, color = accent, textAlign = TextAlign.Center) }
            val n = Trophies.all.count { it.id in won }
            Text(tl("$n trophée${if (n > 1) "s" else ""} sur ${Trophies.all.size}", "$n of ${Trophies.all.size} trophies"),
                Modifier.background(Color.White.copy(alpha = 0.1f), CircleShape).padding(horizontal = 14.dp, vertical = 7.dp), style = type.labelLarge.bold, color = accent)
            Spacer(Modifier.weight(1f))
            Button(onClose, Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 28.dp), contentPadding = PaddingValues(vertical = 13.dp)) {
                Text(if (remaining > 0) tl("Suivant ($remaining)", "Next ($remaining)") else tl("Continuer", "Continue"))
            }
        }
    }
}

private class Bit(val x: Float, val delay: Float, val size: Float, val color: Color?, val spin: Float)

/** Pluie de confettis : un sur trois à la couleur du thème. */
@Composable
fun Confetti(color: Color, modifier: Modifier = Modifier) {
    val bits = remember { List(60) { i -> Bit(Random.nextFloat(), Random.nextFloat() * 2.2f, 6 + Random.nextFloat() * 7, if (i % 3 == 0) null else Color.hsv(Random.nextFloat() * 360, 0.7f, 0.95f), Random.nextFloat() * 720 - 360) } }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { t = (it - t0) / 1e9f } }
    Canvas(modifier.fillMaxSize()) {
        for (b in bits) {
            val f = (t - b.delay) / 3.2f
            if (f < 0) continue
            val k = f % 1f
            val at = Offset(b.x * size.width, -40.dp.toPx() + k * (size.height + 80.dp.toPx()))
            val s = Size(b.size.dp.toPx(), b.size.dp.toPx() / 2)
            rotate(b.spin * k, at) { drawRoundRect(b.color ?: color, at - Offset(s.width / 2, s.height / 2), s, CornerRadius(2.dp.toPx())) }
        }
    }
}
