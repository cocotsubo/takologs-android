package com.takohelp.takologs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyListScope
import com.takohelp.takologs.ui.kit.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.FilledTonalButton
import com.takohelp.takologs.ui.kit.GlassIconButton
import com.takohelp.takologs.ui.kit.LocalPage
import com.takohelp.takologs.ui.kit.LocalPageInsets
import com.takohelp.takologs.ui.kit.PageState
import kotlin.math.max

/** Animations réduites (réglage de l'app). */
val LocalReduceMotion = staticCompositionLocalOf { false }
/** Hauteur occupée en bas par la barre d'onglets et la pastille ; `null` quand elles sont absentes. */
val LocalBottomBar = compositionLocalOf<Dp?> { null }

private val BAR = 54.dp

/** Le contenu s'efface en douceur sous la barre du haut (« scroll edge effect » d'iOS 26). */
private fun Modifier.scrollEdge(top: Dp, foot: Dp?) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val h = top.toPx()
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black.copy(alpha = 0.18f), 0.80f to Color.Black.copy(alpha = 0.80f), 1f to Color.Black, startY = 0f, endY = h), size = Size(size.width, h), blendMode = BlendMode.DstIn)
    // Barres opaques (cuir, métal, papier…) : le contenu s'efface aussi derrière elles, au lieu d'être coupé net.
    if (foot != null) {
        val from = size.height - foot.toPx() - 6.dp.toPx(); val fade = 46.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), from, from + fade), Offset(0f, from), Size(size.width, size.height - from), blendMode = BlendMode.DstIn)
    }
}

/** Bouton texte de la barre du haut d'une feuille (« Annuler », « Enregistrer »). */
@Composable
fun BarButton(text: String, prominent: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    val pad = PaddingValues(horizontal = 16.dp)
    if (prominent) Button(onClick, Modifier.height(40.dp), enabled, contentPadding = pad) { Text(text, style = style, maxLines = 1) }
    else FilledTonalButton(onClick, Modifier.height(40.dp), enabled, contentPadding = pad) { Text(text, style = style, maxLines = 1) }
}

/**
 * Page de l'app : le contenu défile sous une barre transparente portant un bouton rond « retour »,
 * le titre (centré, ou grand titre qui se replie avec `large`) et les actions dans une capsule de verre.
 * Une feuille remplace le retour et les actions par ses propres boutons (`lead`, `trail`).
 * `middle` remplace le titre (avatar et état dans TakoAI).
 * `header` reste suspendu sous la barre ; le contenu commence dessous puis défile derrière.
 */
@Composable
fun TakoScreen(
    title: String,
    onBack: (() -> Unit)?,
    actions: (@Composable RowScope.() -> Unit)? = null,
    floating: @Composable () -> Unit = {},
    large: Boolean = false,
    bar: Boolean = true,
    lead: (@Composable () -> Unit)? = null,
    trail: (@Composable () -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
    middle: (@Composable () -> Unit)? = null,
    content: @Composable (Modifier) -> Unit,
) {
    val source = rememberGlassSource()
    val page = remember(title, large) { PageState(title, large) }
    val safe = WindowInsets.statusBars.union(WindowInsets.displayCutout).asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val top = safe + if (bar) BAR else 0.dp
    val bottom = LocalBottomBar.current ?: nav
    var pinned by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().scrollEdge(top, LocalBottomBar.current?.takeIf { LocalPalette.current.fabric != null }).glassSource(source)) {
            CompositionLocalProvider(LocalPage provides page, LocalPageInsets provides PaddingValues(top = top + if (header != null && !large) pinned else 0.dp, bottom = bottom)) { content(Modifier) }
        }
        CompositionLocalProvider(LocalGlassContent provides listOf(source)) {
            if (header != null) Box(
                Modifier.offset { IntOffset(0, if (large) max(top.roundToPx(), page.titleBottom.toInt()) else top.roundToPx()) }.fillMaxWidth()
                    .onSizeChanged { pinned = with(density) { it.height.toDp() }; page.header = pinned },
            ) { header() }
            if (bar) TopBar(page, safe, onBack, actions, lead, trail, middle)
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = bottom + 12.dp)) { floating() }
        }
    }
}

@Composable
private fun TopBar(page: PageState, safe: Dp, onBack: (() -> Unit)?, actions: (@Composable RowScope.() -> Unit)?, lead: (@Composable () -> Unit)?, trail: (@Composable () -> Unit)?, middle: (@Composable () -> Unit)?) {
    val p = LocalPalette.current
    val skeuo = p.surface == Surface.SKEUO
    val style = if (skeuo) TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.White, shadow = Shadow(Color(0x99000000), Offset(0f, -2f), 0.5f))
    else MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, color = p.foreground)
    val ground = if (skeuo) Modifier.drawBehind {
        drawRect(Brush.verticalGradient(listOf(Color(0xFFB5C0CE), Color(0xFF6D84A2))))
        drawRect(Color(0xFF2D3642), Offset(0f, size.height - density), Size(size.width, density))
    } else Modifier
    Layout(
        {
            Box { if (lead != null) lead() else if (onBack != null) { if (skeuo) SkeuoBack(onBack) else GlassIconButton(onBack, kind = GlassKind.BAR, label = tl("Retour", "Back")) { Icon(Icons.Rounded.ChevronLeft, null, Modifier.size(30.dp)) } } }
            if (middle != null) Box { middle() } else Text(page.title, Modifier.graphicsLayer { alpha = if (page.large) page.folded else 1f }.semantics { if (!page.large) heading() }, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Box { if (trail != null) trail() else if (actions != null) Row(Modifier.height(44.dp).then(if (skeuo) Modifier else Modifier.controlSurface(p, 100.dp, kind = GlassKind.BAR)), Arrangement.Start, Alignment.CenterVertically, actions) }
        },
        Modifier.fillMaxWidth().then(ground).padding(top = safe).height(BAR).padding(horizontal = 16.dp),
    ) { m, c ->
        val loose = c.copy(minWidth = 0, minHeight = 0)
        val lead = m[0].measure(loose)
        val trail = m[2].measure(loose)
        val gap = 10.dp.roundToPx()
        // Titre au centre de l'écran s'il tient, sinon centré dans la place qui reste.
        val room = (c.maxWidth - lead.width - trail.width - 2 * gap).coerceAtLeast(0)
        val t = m[1].measure(loose.copy(maxWidth = room))
        val h = c.maxHeight
        layout(c.maxWidth, h) {
            lead.place(0, (h - lead.height) / 2)
            trail.place(c.maxWidth - trail.width, (h - trail.height) / 2)
            val x = ((c.maxWidth - t.width) / 2).coerceIn(lead.width + if (lead.width > 0) gap else 0, max(lead.width, c.maxWidth - trail.width - gap - t.width))
            t.place(x, (h - t.height) / 2)
        }
    }
}

/** Bouton retour d'iOS 6. */
@Composable
private fun SkeuoBack(onBack: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(5.dp)
    Text(
        tl("‹ Retour", "‹ Back"), Modifier.background(Brush.verticalGradient(listOf(Color(0xFF7D93AF), Color(0xFF4A6386))), shape).clickable(onClick = onBack).padding(horizontal = 10.dp, vertical = 6.dp),
        style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, shadow = Shadow(Color(0x99000000), Offset(0f, -2f), 0.5f)),
    )
}

/** Page simple : une liste de cartes espacées, sous un titre discret ou sans titre. */
@Composable
fun TakoPage(
    onBack: (() -> Unit)?, title: String = "", actions: (@Composable RowScope.() -> Unit)? = null, spacing: Dp = 14.dp,
    lead: (@Composable () -> Unit)? = null, trail: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit,
) = TakoScreen(title, onBack, actions, lead = lead, trail = trail) { m ->
    LazyColumn(m.fillMaxSize().imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
}
