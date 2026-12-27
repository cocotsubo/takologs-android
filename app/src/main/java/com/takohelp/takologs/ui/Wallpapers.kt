package com.takohelp.takologs.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Images
import com.takohelp.takologs.core.tl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Fonds d'écran des discussions : motif, dégradé, couleur unie ou photo ; pour toutes, ou pour un contact. */
class Wallpapers(private val context: Context) {
    data class State(val choices: Map<String, String> = emptyMap(), val dim: Float = 0.25f, val version: Int = 0)
    class Gradient(val id: String, private val fr: String, private val en: String, vararg hex: String) { val colors = hex.map { parseHex(it) }; val label: String get() = tl(fr, en) }

    private val sp = context.getSharedPreferences("takologs-wallpapers", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(State(sp.all.filterKeys { it.startsWith("c/") }.map { it.key.drop(2) to it.value.toString() }.toMap(), sp.getFloat("dim", 0.25f)))
    val state: StateFlow<State> = _state

    /** "" = toutes les discussions. */
    fun choice(peer: String?): String = _state.value.let { s -> peer?.let { s.choices[it] } ?: s.choices[""] ?: "motifs" }
    fun hasOwn(peer: String) = peer in _state.value.choices
    fun set(id: String, peer: String?) {
        sp.edit().putString("c/" + (peer ?: ""), id).apply()
        _state.value = _state.value.run { copy(choices = choices + ((peer ?: "") to id), version = version + 1) }
    }
    fun reset(peer: String) {
        sp.edit().remove("c/$peer").apply(); own(peer).delete()
        _state.value = _state.value.run { copy(choices = choices - peer, version = version + 1) }
    }
    fun setDim(v: Float) { sp.edit().putFloat("dim", v).apply(); _state.value = _state.value.copy(dim = v) }

    private fun own(peer: String?) = File(context.filesDir, "wallpaper-" + (peer ?: "all").filter { it.isLetterOrDigit() } + ".jpg")
    fun photo(peer: String?): File? = own(if (peer != null && hasOwn(peer)) peer else null).takeIf { it.exists() }
    fun setPhoto(data: ByteArray, peer: String?) { Images.jpeg(data, 1800, 0.8, 3_000_000)?.let { own(peer).writeBytes(it); set("photo", peer) } }

    companion object {
        val patterns: List<Pair<String, () -> String>> = listOf(
            "motifs" to { tl("Motifs", "Doodles") }, "tako" to { "Tako" }, "pois" to { tl("Pois", "Dots") }, "grille" to { tl("Grille", "Grid") }, "aucun" to { tl("Aucun", "None") },
        )
        val gradients = listOf(
            Gradient("aube", "Aube", "Dawn", "#ff9a8b", "#ff6a88", "#ff99ac"), Gradient("ocean", "Océan", "Ocean", "#2E3192", "#1BFFFF"),
            Gradient("nuit", "Nuit", "Night", "#0f2027", "#203a43", "#2c5364"), Gradient("menthe", "Menthe", "Mint", "#d4fc79", "#96e6a1"),
            Gradient("peche", "Pêche", "Peach", "#ffecd2", "#fcb69f"), Gradient("lavande", "Lavande", "Lavender", "#e0c3fc", "#8ec5fc"),
            Gradient("aurore", "Aurore", "Aurora", "#43cea2", "#185a9d"), Gradient("braise", "Braise", "Ember", "#3a0f0f", "#f12711", "#f5af19"),
            Gradient("encre", "Encre", "Ink", "#141E30", "#243B55"),
        )
        val solids = listOf("#F4EFE6", "#DCF8C6", "#CFE8FF", "#FFE3EC", "#1E1E1E", "#0B141A", "#2B2F77", "#3D2C1E")
    }
}

private fun DrawScope.symbols(m: TextMeasurer, list: List<String>, size: Float, stepX: Float, stepY: Float, color: Color, alpha: Float, turn: Boolean) {
    val drawn = list.map { m.measure(it, TextStyle(fontSize = size.sp, color = color)) }
    var y = 12.dp.toPx(); var row = 0; var i = 0
    while (y < this.size.height) {
        var x = (if (row % 2 == 0) 14 else 14 + stepX / 2).let { it.toFloat() }.dp.toPx()
        while (x < this.size.width) {
            val t = drawn[i++ % drawn.size]
            rotate(if (turn) ((x + y).toInt() % 40 - 20).toFloat() else 0f, Offset(x, y)) { drawText(t, topLeft = Offset(x - t.size.width / 2, y - t.size.height / 2), alpha = alpha) }
            x += stepX.dp.toPx()
        }
        y += stepY.dp.toPx(); row++
    }
}

private val doodles = listOf("♡", "✦", "☾", "♪", "✿", "☆", "☁", "❋")

/** Dessin d'un fond (hors photo). */
@Composable
fun WallpaperArt(id: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val m = rememberTextMeasurer()
    val g = Wallpapers.gradients.firstOrNull { it.id == id }
    val k = if (p.isDark) 0.8f else 1f
    Canvas(modifier.fillMaxSize()) {
        when {
            g != null -> { drawRect(Brush.linearGradient(g.colors, Offset.Zero, Offset(size.width, size.height))); symbols(m, doodles, 16f, 54f, 54f, Color.White, 0.10f, false) }
            id.startsWith("uni:") -> drawRect(parseHex(id.drop(4)))
            id == "tako" -> { drawRect(p.accent.copy(alpha = 0.05f)); symbols(m, listOf("🐙"), 20f, 68f, 62f, p.accent, 0.13f * k, true) }
            id == "pois" -> {
                var y = 10.dp.toPx(); var row = 0
                while (y < size.height + 20) {
                    var x = (if (row % 2 == 0) 10 else 24).dp.toPx()
                    while (x < size.width + 20) { drawCircle(p.accent.copy(alpha = 0.18f * k), 3.dp.toPx(), Offset(x, y)); x += 28.dp.toPx() }
                    y += 24.dp.toPx(); row++
                }
            }
            id == "grille" -> {
                val c = p.accent.copy(alpha = 0.16f * k); val s = 26.dp.toPx()
                var x = 0f; while (x < size.width) { drawLine(c, Offset(x, 0f), Offset(x, size.height), 0.6.dp.toPx()); x += s }
                var y = 0f; while (y < size.height) { drawLine(c, Offset(0f, y), Offset(size.width, y), 0.6.dp.toPx()); y += s }
            }
            id == "aucun" || id == "photo" -> {}
            else -> symbols(m, doodles, 16f, 54f, 54f, p.accent, 0.2f * k, false)
        }
    }
}

@Composable
fun ChatBackdrop(peer: String?, modifier: Modifier = Modifier) {
    val walls = TakoApp.instance.wallpapers
    val s by walls.state.collectAsState()
    val id = walls.choice(peer)
    Box(modifier.fillMaxSize()) {
        val photo = if (id == "photo") rememberFileImage(walls.photo(peer), 1800, s.version) else null
        if (photo != null) {
            Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = s.dim)))
        } else WallpaperArt(if (id == "photo") "motifs" else id)
    }
}

/** Les textes posés directement sur le fond (date, avis) ont leur propre bulle : ils restent lisibles partout. */
fun wallpaperIsPlain(id: String) = id in setOf("motifs", "tako", "pois", "grille", "aucun")
