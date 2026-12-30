package com.takohelp.takologs.ui.kit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.takohelp.takologs.ui.LocalPalette

/** Page affichée : son grand titre, et s'il est replié (0 → 1) dans la barre du haut. */
@Stable
class PageState(val title: String, val large: Boolean) {
    var folded by mutableFloatStateOf(0f)
    /** Élément suspendu (sélecteur) : sa hauteur, réservée sous le grand titre, et le bas de ce titre dans la page. */
    var header by mutableStateOf(0.dp)
    var titleBottom by mutableFloatStateOf(0f)
}

val LocalPage = compositionLocalOf<PageState?> { null }
/** Place prise par la barre du haut et la barre d'onglets : le contenu défile dessous. */
val LocalPageInsets = compositionLocalOf { PaddingValues() }

/** Même fonction que `LazyColumn` de Compose ; elle réserve en plus la place des barres flottantes et porte le grand titre. */
@Composable
fun LazyColumn(
    modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(), contentPadding: PaddingValues = PaddingValues(), reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical = if (!reverseLayout) Arrangement.Top else Arrangement.Bottom, horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(), userScrollEnabled: Boolean = true, content: LazyListScope.() -> Unit,
) {
    val page = LocalPage.current
    val insets = LocalPageInsets.current
    val dir = LocalLayoutDirection.current
    val fold = with(LocalDensity.current) { 44.dp.toPx() }
    if (page != null) LaunchedEffect(state, page) {
        snapshotFlow { if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / fold).coerceIn(0f, 1f) }.collect { page.folded = it }
    }
    // Un titre et un seul par page : les listes imbriquées ne le reprennent pas.
    CompositionLocalProvider(LocalPage provides null, LocalPageInsets provides PaddingValues()) {
        androidx.compose.foundation.lazy.LazyColumn(
            modifier, state,
            PaddingValues(
                contentPadding.calculateStartPadding(dir), contentPadding.calculateTopPadding() + insets.calculateTopPadding(),
                contentPadding.calculateEndPadding(dir), contentPadding.calculateBottomPadding() + insets.calculateBottomPadding(),
            ),
            reverseLayout, verticalArrangement, horizontalAlignment, flingBehavior, userScrollEnabled,
        ) {
            if (page?.large == true) item(key = "page-title") {
                DisposableEffect(page) { onDispose { page.titleBottom = 0f } }
                val gap = with(LocalDensity.current) { page.header.toPx() }
                Column(Modifier.onGloballyPositioned { page.titleBottom = it.positionInParent().y + it.size.height - gap }) { LargeTitle(page.title); Spacer(Modifier.height(page.header)) }
            }
            content()
        }
    }
}

@Composable
fun LargeTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.fillMaxWidth().semantics { heading() }, style = MaterialTheme.typography.headlineLarge, color = LocalPalette.current.foreground)

/** Page qui défile d'un bloc : même place réservée que `LazyColumn`. */
@Composable
fun Modifier.pageScroll(state: ScrollState = rememberScrollState()): Modifier {
    val page = LocalPage.current
    val fold = with(LocalDensity.current) { 44.dp.toPx() }
    if (page != null) LaunchedEffect(state, page) { snapshotFlow { (state.value / fold).coerceIn(0f, 1f) }.collect { page.folded = it } }
    return verticalScroll(state).padding(LocalPageInsets.current)
}

/**
 * À poser juste après un défilement (fenêtre, feuille) : le contenu y reçoit une hauteur très grande mais finie.
 * Compose refuse sinon qu'un second défilement ou une liste s'y trouve, et ferme l'app.
 */
fun Modifier.nestable() = layout { m, c ->
    val r = m.measure(if (c.hasBoundedHeight) c else c.copy(maxHeight = maxOf(c.minHeight, 30_000)))
    layout(r.width, r.height) { r.place(0, 0) }
}

/** Déborde du parent de `h` de chaque côté : une rangée qui défile va ainsi jusqu'au bord de l'écran. */
fun Modifier.bleed(h: Dp) = layout { m, c ->
    val px = h.roundToPx()
    val r = m.measure(c.offset(horizontal = px * 2))
    layout((r.width - px * 2).coerceAtLeast(0), r.height) { r.place(-px, 0) }
}

/** Rangée qui défile jusqu'aux bords de l'écran, marges comprises. */
@Composable
fun EdgeRow(margin: Dp = 16.dp, spacing: Dp = 10.dp, alignment: Alignment.Vertical = Alignment.CenterVertically, content: @Composable RowScope.() -> Unit) =
    Box(Modifier.bleed(margin)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = margin), Arrangement.spacedBy(spacing), alignment, content)
    }
