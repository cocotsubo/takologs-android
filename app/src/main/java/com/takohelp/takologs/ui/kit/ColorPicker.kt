package com.takohelp.takologs.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.toHex

private val rainbow = (0..6).map { Color.hsv((it * 60f) % 360f, 0.85f, 1f) }

/** Nuances toutes prêtes, dans l'esprit des couleurs des fiches. */
val SWATCHES = listOf("#c9704f", "#e0568c", "#c45a9a", "#8a5ad4", "#5b74d4", "#3d8ec9", "#4a8f7a", "#5d9a3a", "#d4a017", "#c45c3a", "#8a5a2a", "#5b8a9a", "#c94a40", "#6b7280")

/** Ligne « Couleur » d'un formulaire : la pastille ouvre le choix. */
@Composable
fun FormColor(text: String, color: Color, onChange: (Color) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FormRow(text, onClick = { open = true }) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Brush.sweepGradient(rainbow)).padding(4.dp).clip(CircleShape).background(Color.White).padding(2.dp).clip(CircleShape).background(color))
    }
    if (open) ColorDialog(color, { open = false }, onChange)
}

/** Teinte sur la barre, intensité et clarté sur le carré ; la couleur s'applique à la fermeture. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorDialog(start: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start.toArgb(), it) } }
    var h by remember { mutableStateOf(hsv[0]) }
    var s by remember { mutableStateOf(hsv[1]) }
    var v by remember { mutableStateOf(hsv[2]) }
    val color = Color.hsv(h.coerceIn(0f, 359.9f), s, v)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tl("Couleur", "Colour")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val area = tl("Intensité et clarté", "Saturation and brightness")
                Box(
                    Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(18.dp)).semantics { contentDescription = area; stateDescription = color.toHex() }
                        .background(Brush.horizontalGradient(listOf(Color.White, Color.hsv(h.coerceIn(0f, 359.9f), 1f, 1f)))).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                        .follow { x, y -> s = x; v = 1 - y }.drawWithContent { drawContent(); knob(Offset(s * size.width, (1 - v) * size.height), color) },
                )
                val bar = tl("Teinte", "Hue")
                Box(
                    Modifier.fillMaxWidth().height(30.dp).clip(CircleShape).semantics { contentDescription = bar; stateDescription = "${h.toInt()}°" }.background(Brush.horizontalGradient(rainbow))
                        .follow { x, _ -> h = x * 359.9f; if (s < 0.05f) { s = 0.7f; v = 0.8f } }.drawWithContent { drawContent(); knob(Offset(h / 360f * size.width, size.height / 2), Color.hsv(h.coerceIn(0f, 359.9f), 1f, 1f)) },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SWATCHES.forEach { hex ->
                        val c = Color(android.graphics.Color.parseColor(hex))
                        val on = c.toHex() == color.toHex()
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(c).then(if (on) Modifier.border(3.dp, Color.White, CircleShape) else Modifier).semantics { contentDescription = hex }
                                .clickable(role = Role.Button) { FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }.let { h = it[0]; s = it[1]; v = it[2] } },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton({ onPick(color); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onDismiss) { Text(tl("Annuler", "Cancel")) } },
    )
}

/** Suit le doigt dès qu'il se pose ; positions de 0 à 1. */
private fun Modifier.follow(set: (Float, Float) -> Unit) = pointerInput(Unit) {
    fun at(o: Offset) = set((o.x / size.width).coerceIn(0f, 1f), (o.y / size.height).coerceIn(0f, 1f))
    awaitEachGesture { val d = awaitFirstDown(); d.consume(); at(d.position); drag(d.id) { it.consume(); at(it.position) } }
}

private fun DrawScope.knob(o: Offset, c: Color) {
    val r = 11.dp.toPx()
    val at = Offset(o.x.coerceIn(r, size.width - r), o.y.coerceIn(r, size.height - r))
    drawCircle(Color.Black.copy(alpha = 0.25f), r + 1.dp.toPx(), at)
    drawCircle(c, r, at)
    drawCircle(Color.White, r - 1.dp.toPx(), at, style = Stroke(3.dp.toPx()))
}
