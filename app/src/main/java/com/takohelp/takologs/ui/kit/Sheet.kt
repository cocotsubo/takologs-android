package com.takohelp.takologs.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.ui.LocalOnGlass
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.fabricGround

/** Petite feuille qui monte du bas, à hauteur de son contenu, avec sa poignée. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, title: String? = null, spacing: Dp = 14.dp, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    if (LocalCovered.current) return
    val p = LocalPalette.current
    ModalBottomSheet(
        onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp),
        containerColor = p.panel, contentColor = p.foreground, scrimColor = Color.Black.copy(alpha = 0.28f),
        dragHandle = null,
    ) {
        CompositionLocalProvider(LocalOnGlass provides true, LocalPage provides null, LocalPageInsets provides PaddingValues(), LocalContentColor provides p.foreground) {
            // La poignée est dans le contenu : la matière du thème couvre ainsi toute la feuille.
            Column(Modifier.fillMaxWidth().fabricGround(p, 34.dp, open = true)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 13.dp, bottom = 12.dp).size(38.dp, 5.dp).background(p.foreground.copy(alpha = 0.22f), CircleShape))
            Column(
                Modifier.fillMaxWidth().imePadding().then(if (scroll) Modifier.verticalScroll(rememberScrollState()).nestable() else Modifier).padding(start = 18.dp, end = 18.dp, bottom = 24.dp),
                Arrangement.spacedBy(spacing),
            ) {
                if (title != null) Text(title, Modifier.align(Alignment.CenterHorizontally).semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = p.foreground)
                content()
            }
            }
        }
    }
}
