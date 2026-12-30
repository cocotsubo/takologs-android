package com.takohelp.takologs.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.core.tl

class TabItem(val label: String, val icon: ImageVector, val badge: Int = 0)

/** La barre se replie quand on descend dans la page et revient quand on remonte. */
@Stable
class TabBarState : NestedScrollConnection {
    var minimized by mutableStateOf(false)
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (consumed.y < -3f) minimized = true else if (consumed.y > 3f) minimized = false
        return Offset.Zero
    }
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity.Zero
}

object TabBarSize {
    val SIDE = 21.dp
    val BAR = 62.dp
    val PILL = 48.dp
    val GAP = 8.dp
    /** Hauteur totale occupée au-dessus du bord bas. */
    fun total(bottom: Dp, pill: Boolean) = bottom + BAR + if (pill) GAP + PILL else 0.dp
}

/**
 * Barre d'onglets flottante d'iOS 26 en verre, et pastille TakoLogs au-dessus.
 * Repliée : un rond avec l'onglet courant à gauche, la pastille vient se ranger à côté.
 */
@Composable
fun TakoTabBar(items: List<TabItem>, selected: Int, state: TabBarState, bottom: Dp, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, pill: (@Composable () -> Unit)?) {
    val p = LocalPalette.current
    val k by animateFloatAsState(if (state.minimized) 1f else 0f, spring(0.84f, 320f), label = "tab bar")
    val z = TabBarSize
    BoxWithConstraints(modifier.fillMaxWidth().height(z.total(bottom, pill != null))) {
        val full = minOf(maxWidth - z.SIDE * 2, 480.dp)
        val side = (maxWidth - full) / 2
        if (pill != null) Box(
            Modifier.align(Alignment.BottomStart).offset(side + (z.PILL + z.GAP) * k, -(bottom + lerp(z.BAR + z.GAP, 0.dp, k)))
                .width(full - (z.PILL + z.GAP) * k).height(z.PILL).controlSurface(p, 100.dp, kind = GlassKind.BAR),
        ) { pill() }
        val barWidth = lerp(full, z.PILL, k)
        Box(Modifier.align(Alignment.BottomStart).offset(side, -bottom).width(barWidth).height(lerp(z.BAR, z.PILL, k)).controlSurface(p, 100.dp, kind = GlassKind.BAR)) {
            if (k < 0.98f) Tabs(items, selected, full, onSelect, Modifier.graphicsLayer { alpha = (1 - k * 1.8f).coerceIn(0f, 1f) })
            if (k > 0.02f) Box(
                Modifier.align(Alignment.Center).size(z.PILL).graphicsLayer { alpha = (k * 1.8f - 0.8f).coerceIn(0f, 1f) }
                    .clickable(remember { MutableInteractionSource() }, null, enabled = state.minimized, role = Role.Button, onClickLabel = tl("Afficher les onglets", "Show tabs")) { state.minimized = false },
                contentAlignment = Alignment.Center,
            ) { Icon(items[selected].icon, items[selected].label, Modifier.size(25.dp), tint = p.accent) }
        }
    }
}

@Composable
private fun Tabs(items: List<TabItem>, selected: Int, width: Dp, onSelect: (Int) -> Unit, modifier: Modifier) {
    val p = LocalPalette.current
    val density = LocalDensity.current
    val style = TextStyle(fontFamily = if (p.surface == Surface.GLASS) Josefin else FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
    val measurer = rememberTextMeasurer()
    // Comme sur iOS, un onglet est plus large quand son nom est plus long.
    val cells = remember(items.map { it.label }, width, style) {
        val w = items.map { i -> with(density) { maxOf(measurer.measure(i.label, style).size.width.toDp(), 26.dp) } }
        val extra = (width - 8.dp - w.fold(0.dp) { a, b -> a + b }) / items.size
        var x = 4.dp
        w.map { val cell = x to it + extra; x += cell.second; cell }
    }
    var finger by remember { mutableStateOf<Dp?>(null) }
    val pick by rememberUpdatedState(onSelect)
    fun cellAt(x: Dp) = cells.indexOfLast { x >= it.first }.coerceAtLeast(0)
    val hover = finger?.let(::cellAt) ?: selected
    val grow = 7.dp
    val lens = cells[hover]
    val lensWidth = minOf(lens.second + grow * 2, width - 8.dp)
    val target = finger?.let { it - lensWidth / 2 } ?: (lens.first - grow)
    val x by animateDpAsState(target.coerceIn(4.dp, width - 4.dp - lensWidth), if (finger != null) spring(1f, Spring.StiffnessHigh) else spring(0.75f, 420f), label = "x")
    val w by animateDpAsState(lensWidth, spring(0.8f, 420f), label = "w")
    val lift by animateFloatAsState(if (finger != null) 1f else 0f, spring(0.7f, 500f), label = "lift")
    Box(
        modifier.width(width).height(TabBarSize.BAR).pointerInput(cells) {
            // Toucher ou glisser le doigt d'un onglet à l'autre : la pastille suit.
            awaitEachGesture {
                val down = awaitFirstDown()
                finger = down.position.x.toDp()
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (c.positionChanged()) { finger = c.position.x.toDp(); c.consume() }
                    if (!c.pressed) { if (c.position.y > -size.height) pick(cellAt(c.position.x.toDp())); break }
                }
                finger = null
            }
        },
    ) {
        Box(
            Modifier.offset { androidx.compose.ui.unit.IntOffset(x.roundToPx(), 0) }.width(w).fillMaxHeight().padding(vertical = 4.dp)
                .graphicsLayer { scaleX = 1 + 0.06f * lift; scaleY = 1 + 0.12f * lift }
                // Dans une barre en cuir ou en métal, l'onglet choisi est creusé dans la matière ; sur le verre, c'est une pastille claire.
                .then(if (p.fabric?.texture != null) Modifier.controlSurface(p, 100.dp, kind = GlassKind.FIELD)
                else Modifier.background(if (p.isDark) Color.White.copy(alpha = 0.14f) else lerp(Color.Black, p.accent, 0.35f).copy(alpha = 0.115f), RoundedCornerShape(minOf(p.fabric?.corner ?: 100.dp, 100.dp)))),
        )
        items.forEachIndexed { i, t ->
            val on = i == hover
            val tint by animateColorAsState(if (on) p.accent else if (p.isDark) Color.White else Color.Black, label = "tab")
            Column(
                Modifier.offset(x = cells[i].first).width(cells[i].second).fillMaxHeight().clearAndSetSemantics {
                    text = AnnotatedString(t.label); role = Role.Tab; this.selected = i == selected
                    if (t.badge > 0) contentDescription = "${t.label}, ${t.badge}"
                    onClick { pick(i); true }
                },
                verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Icon(t.icon, null, Modifier.size(25.dp), tint = tint)
                    if (t.badge > 0) Text(
                        if (t.badge > 99) "99+" else "${t.badge}", Modifier.align(Alignment.TopEnd).offset(9.dp, (-3).dp).clip(CircleShape).background(Color(0xFFFF3B30)).padding(horizontal = 5.dp, vertical = 1.dp),
                        color = Color.White, style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
                    )
                }
                Text(t.label, color = tint, style = style, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Barre d'onglets d'iOS 6 du thème Skéomorphisme : noir brillant, icônes bleutées quand l'onglet est choisi. */
@Composable
fun SkeuoTabBar(items: List<TabItem>, selected: Int, bottom: Dp, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, pill: (@Composable () -> Unit)?) {
    Column(modifier.fillMaxWidth()) {
        if (pill != null) Box(
            Modifier.fillMaxWidth().height(TabBarSize.PILL).background(Brush.verticalGradient(listOf(Color(0xFFEDEDED), Color(0xFFCCCCCC))))
                .drawBehind { drawRect(Color(0xFF999999), size = Size(size.width, density)) },
        ) { pill() }
        Row(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color(0xFF4D4D4D), 0.46f to Color(0xFF2B2B2B), 0.56f to Color(0xFF1C1C1C), 1f to Color(0xFF0D0D0D)))
                .drawBehind { drawRect(Color.White.copy(alpha = 0.22f), size = Size(size.width, density)) }.padding(bottom = bottom).height(52.dp),
        ) {
            items.forEachIndexed { i, t ->
                val on = i == selected
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(horizontal = 3.dp, vertical = 2.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = if (on) 0.14f else 0f)).clickable(role = Role.Tab) { onSelect(i) },
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    val brush = Brush.verticalGradient(if (on) listOf(Color(0xFFD7ECFF), Color(0xFF3A9CF2)) else listOf(Color(0xFFB8B8B8), Color(0xFF7A7A7A)))
                    Icon(t.icon, null, Modifier.size(26.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(brush, blendMode = BlendMode.SrcIn) }, tint = Color.White)
                    Text(t.label, color = if (on) Color.White else Color(0xFF9E9E9E), maxLines = 1, softWrap = false, style = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 10.sp))
                }
            }
        }
    }
}
