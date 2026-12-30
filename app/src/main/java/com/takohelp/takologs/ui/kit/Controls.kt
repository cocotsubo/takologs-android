package com.takohelp.takologs.ui.kit

import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton as MaterialTonalButton
import androidx.compose.material3.IconButton as MaterialIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Slider as MaterialSlider
import androidx.compose.material3.Switch as MaterialSwitch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.GlassKind
import com.takohelp.takologs.ui.LocalOnGlass
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.Palette
import com.takohelp.takologs.ui.Surface
import com.takohelp.takologs.ui.cardSurface
import com.takohelp.takologs.ui.controlSurface
import com.takohelp.takologs.ui.fabricGround
import com.takohelp.takologs.ui.pressScale

// Commandes de l'app au style d'iOS 26. Elles portent les mêmes noms et paramètres que celles de Material :
// un écran change d'apparence en changeant seulement ses imports. Sous le thème Android, ce sont les vraies.

private val Palette.expressive: Boolean get() = surface == Surface.EXPRESSIVE

/** Dans une boîte d'alerte, les boutons texte deviennent des capsules côte à côte. */
private val LocalAlertButtons = staticCompositionLocalOf { false }

@Composable
private fun Capsule(
    onClick: () -> Unit, modifier: Modifier, enabled: Boolean, tint: Color?, prominent: Boolean, minHeight: Dp,
    padding: PaddingValues, color: Color, style: TextStyle, content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.dimmed(!enabled, 0.45f).pressScale(source)
            .controlSurface(LocalPalette.current, 100.dp, tint, if (prominent) GlassKind.PROMINENT else GlassKind.CONTROL)
            .clickable(source, null, enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minWidth = minHeight, minHeight = minHeight).padding(padding),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides color, LocalTextStyle provides style, LocalOnGlass provides true) { content() }
    }
}

/** Bouton plein (`.glassProminent`). */
@Composable
fun Button(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 8.dp), content: @Composable RowScope.() -> Unit,
) {
    val p = LocalPalette.current
    if (p.expressive) MaterialButton(onClick, ButtonDefaults.shapes(), modifier, enabled, if (tint != null) ButtonDefaults.buttonColors(tint, onAccent(tint)) else ButtonDefaults.buttonColors(), contentPadding = contentPadding, content = content)
    else Capsule(onClick, modifier, enabled, tint ?: p.accent, true, 40.dp, contentPadding, onAccent(tint ?: p.accent), buttonText(), content)
}

/** Bouton en verre (`.glass`). */
@Composable
fun FilledTonalButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp), content: @Composable RowScope.() -> Unit,
) = if (LocalPalette.current.expressive) MaterialTonalButton(onClick, ButtonDefaults.shapes(), modifier, enabled, contentPadding = contentPadding, content = content)
else Capsule(onClick, modifier, enabled, tint, false, 40.dp, contentPadding, LocalPalette.current.foreground, buttonText(), content)

@Composable
fun TextButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 8.dp), content: @Composable RowScope.() -> Unit,
) {
    val p = LocalPalette.current
    if (p.expressive) { MaterialTextButton(onClick, ButtonDefaults.shapes(), modifier, enabled, contentPadding = contentPadding, content = content); return }
    if (LocalAlertButtons.current) {
        Capsule(onClick, modifier.fillMaxWidth(), enabled, null, false, 46.dp, PaddingValues(horizontal = 12.dp), p.foreground, buttonText(), content)
        return
    }
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.dimmed(!enabled, 0.4f).pressScale(source).clickable(source, null, enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 40.dp).padding(contentPadding),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) { CompositionLocalProvider(LocalContentColor provides p.accent, LocalTextStyle provides buttonText()) { content() } }
}

@Composable
private fun buttonText(): TextStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)

/** Texte posé sur un aplat d'accent : la couleur du texte, comme sur iOS, sauf quand elle ne se lirait pas. */
@Composable
fun onAccent(accent: Color): Color {
    LocalPalette.current.scheme?.let { if (accent == it.primary) return it.onPrimary }
    val fg = LocalPalette.current.foreground
    val l = accent.luminance() + 0.05f
    fun contrast(c: Color) = (c.luminance() + 0.05f).let { if (it > l) it / l else l / it }
    return if (contrast(fg) >= 3f) fg else if (contrast(Color.White) >= 2.4f) Color.White else Color(0xFF141414)
}

/** Bouton icône nu : la barre du haut l'enveloppe dans sa capsule de verre. */
@Composable
fun IconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    if (LocalPalette.current.expressive) { MaterialIconButton(onClick, IconButtonDefaults.shapes(), modifier, enabled, content = content); return }
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.dimmed(!enabled, 0.4f).pressScale(source, 1.12f).clickable(source, null, enabled, role = Role.Button, onClick = onClick).size(44.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Bouton rond en verre (retour, « + », actions isolées). */
@Composable
fun GlassIconButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp, tint: Color? = null, prominent: Boolean = false,
    kind: GlassKind = GlassKind.CONTROL, label: String? = null, content: @Composable () -> Unit,
) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.pressScale(source, 1.08f).size(size)
            .controlSurface(p, 100.dp, if (prominent) tint ?: p.accent else tint, if (prominent) GlassKind.PROMINENT else kind)
            .clickable(source, null, role = Role.Button, onClickLabel = label, onClick = onClick)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.Center,
    ) { CompositionLocalProvider(LocalContentColor provides if (!prominent) p.foreground else if (p.fabric != null) onAccent(tint ?: p.accent) else Color.White) { content() } }
}

@Composable
fun FilledTonalIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    GlassIconButton(onClick, modifier, 40.dp, content = content)

@Composable
fun ExtendedFloatingActionButton(onClick: () -> Unit, icon: @Composable () -> Unit, text: @Composable () -> Unit, modifier: Modifier = Modifier) =
    Button(onClick, modifier, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)) { icon(); Spacer(Modifier.width(8.dp)); text() }

/**
 * Contrôle estompé quand il est inactif. Le calque reste en place dans les deux états : `Modifier.alpha(1f)` l'enlève,
 * et un bouton de matière redevenu actif pouvait alors cesser de se dessiner.
 */
fun Modifier.dimmed(on: Boolean, to: Float = 0.45f): Modifier = graphicsLayer { alpha = if (on) to else 1f }

// ---------------------------------------------------------------- Saisie

/** Champ de saisie : fond clair, filet fin, filet d'accent pendant la frappe. Le libellé est au-dessus. */
@Composable
fun OutlinedTextField(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, readOnly: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
    label: @Composable (() -> Unit)? = null, placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null, trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null, prefix: @Composable (() -> Unit)? = null, isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false, maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE, minLines: Int = 1, radius: Dp = 14.dp,
) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val edge by animateColorAsState(if (isError) p.danger else if (focused) p.accent else p.foreground.copy(alpha = 0.12f), label = "edge")
    val shape = RoundedCornerShape(minOf(p.fabric?.corner ?: radius, if (p.surface == Surface.GLASS || p.surface == Surface.CLEAR || p.fabric?.texture != null) radius else 8.dp))
    // Creusé dans la matière : plus sombre que la carte, avec une ombre en haut.
    val hollow = p.isDark && p.fabric?.texture != null
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (label != null) CompositionLocalProvider(LocalContentColor provides p.secondary, LocalTextStyle provides t.labelMedium) { label() }
        BasicTextField(
            value, onValueChange, Modifier.fillMaxWidth(), enabled, readOnly, textStyle.copy(color = p.foreground), keyboardOptions, keyboardActions, singleLine,
            maxLines, minLines, visualTransformation, interactionSource = source, cursorBrush = SolidColor(p.accent),
        ) { inner ->
            Row(
                Modifier.clip(shape).background(if (hollow) Color.Black.copy(alpha = 0.34f) else Color.White.copy(alpha = if (p.isDark) 0.06f else 0.55f))
                    .then(if (hollow) Modifier.background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.3f to Color.Transparent)) else Modifier).border(if (focused) 1.6.dp else 0.8.dp, edge, shape)
                    .heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = if (minLines > 1) Alignment.Top else Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CompositionLocalProvider(LocalContentColor provides p.accent) { leadingIcon?.invoke() }
                if (prefix != null) CompositionLocalProvider(LocalContentColor provides p.secondary, LocalTextStyle provides textStyle) { prefix() }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty() && placeholder != null)
                        CompositionLocalProvider(LocalContentColor provides p.foreground.copy(alpha = 0.34f), LocalTextStyle provides textStyle.copy(fontWeight = FontWeight.Normal)) { placeholder() }
                    inner()
                }
                CompositionLocalProvider(LocalContentColor provides p.secondary) { trailingIcon?.invoke() }
            }
        }
        if (supportingText != null) CompositionLocalProvider(LocalContentColor provides if (isError) p.danger else p.secondary, LocalTextStyle provides t.labelMedium) { supportingText() }
    }
}

/** Interrupteur d'iOS 26 : rail coloré, pastille large. Sous le thème Skéomorphisme, « OUI / NON » d'iOS 6. */
@Composable
fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val act = if (onCheckedChange != null) Modifier.toggleable(checked, source, null, enabled, Role.Switch, onCheckedChange) else Modifier
    if (p.surface == Surface.SKEUO) { SkeuoSwitch(checked, modifier.then(act)); return }
    if (p.expressive) { MaterialSwitch(checked, onCheckedChange, modifier, { Icon(if (checked) Icons.Rounded.Check else Icons.Rounded.Close, null, Modifier.size(SwitchDefaults.IconSize)) }, enabled); return }
    val x by animateDpAsState(if (checked) 21.dp else 2.dp, spring(0.8f, Spring.StiffnessMedium), label = "thumb")
    val track by animateColorAsState(if (checked) p.accent else p.foreground.copy(alpha = if (p.isDark) 0.22f else 0.14f), label = "track")
    Box(modifier.dimmed(!enabled, 0.45f).then(act).size(61.dp, 28.dp).clip(CircleShape).background(track)) {
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.align(Alignment.CenterStart).size(38.dp, 24.dp).shadow(2.dp, CircleShape).background(Color.White, CircleShape))
    }
}

@Composable
private fun SkeuoSwitch(on: Boolean, modifier: Modifier) {
    val x by animateDpAsState(if (on) 0.dp else (-52).dp, tween(180), label = "skeuo")
    val font = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center)
    Box(modifier.size(79.dp, 27.dp).clip(CircleShape).border(1.dp, Color(0xFF737373), CircleShape)) {
        Row(Modifier.offset { IntOffset(x.roundToPx(), 0) }.wider(131.dp)) {
            Box(Modifier.width(65.dp).fillMaxHeight().background(Brush.verticalGradient(listOf(Color(0xFF0A5BD0), Color(0xFF3D8FF2), Color(0xFF68AEF8)))), Alignment.Center) { Text(tl("OUI", "ON"), style = font, color = Color.White) }
            Box(Modifier.width(66.dp).fillMaxHeight().background(Brush.verticalGradient(listOf(Color(0xFFD6D6D6), Color(0xFFFAFAFA)))), Alignment.Center) { Text(tl("NON", "OFF"), style = font, color = Color(0xFF808080)) }
        }
        Box(
            Modifier.offset { IntOffset((x + 52.dp).roundToPx(), 0) }.size(27.dp).shadow(1.5.dp, CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFFD6D6D6), Color.White)), CircleShape).border(1.dp, Color(0xFF8C8C8C), CircleShape),
        )
    }
}
/** Rail plus large que l'interrupteur : il glisse sous la pastille. */
private fun Modifier.wider(w: Dp) = layout { m, c ->
    val r = m.measure(c.copy(minWidth = w.roundToPx(), maxWidth = w.roundToPx()))
    layout(c.maxWidth, r.height) { r.place(0, 0) }
}

/** Curseur : rail fin, pastille blanche large. */
@Composable
fun Slider(
    value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0, onValueChangeFinished: (() -> Unit)? = null,
) {
    val p = LocalPalette.current
    if (p.expressive) { MaterialSlider(value, onValueChange, modifier, enabled, valueRange, steps, onValueChangeFinished); return }
    val change by rememberUpdatedState(onValueChange)
    val done by rememberUpdatedState(onValueChangeFinished)
    val from = valueRange.start
    val span = (valueRange.endInclusive - from).coerceAtLeast(1e-6f)
    fun snap(f: Float) = from + f.coerceIn(0f, 1f).let { if (steps > 0) Math.round(it * (steps + 1)) / (steps + 1f) else it } * span
    val f = ((value - from) / span).coerceIn(0f, 1f)
    BoxWithConstraints(modifier.fillMaxWidth().height(40.dp).dimmed(!enabled, 0.45f), contentAlignment = Alignment.CenterStart) {
        val thumb = 38.dp
        val rail = maxWidth - thumb
        val run = with(LocalDensity.current) { rail.toPx() }
        val half = with(LocalDensity.current) { thumb.toPx() / 2 }
        var at by remember { mutableFloatStateOf(0f) }
        val drag = rememberDraggableState { dx -> at += dx; change(snap(at / run)) }
        Box(
            Modifier.matchParentSize().semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange, steps)
                setProgress { v -> change(snap((v - from) / span)); done?.invoke(); true }
            }.then(if (!enabled) Modifier else Modifier.draggable(drag, Orientation.Horizontal, onDragStarted = { at = it.x - half; change(snap(at / run)) }, onDragStopped = { done?.invoke() })
                .pointerInput(run, valueRange, steps) { detectTapGestures { change(snap((it.x - half) / run)); done?.invoke() } }),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(p.foreground.copy(alpha = 0.14f)))
            Box(Modifier.width(rail * f + thumb / 2).height(6.dp).clip(CircleShape).background(p.accent))
            Box(Modifier.offset { IntOffset((run * f).toInt(), 0) }.size(thumb, 24.dp).shadow(4.dp, CircleShape).background(Color.White, CircleShape))
        }
    }
}

@Composable
fun Checkbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) = Check(checked, modifier.then(if (onCheckedChange != null) Modifier.toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange) else Modifier))

@Composable
fun RadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) = Check(selected, modifier.then(if (onClick != null) Modifier.clickable(role = Role.RadioButton, onClick = onClick) else Modifier))

@Composable
private fun Check(on: Boolean, modifier: Modifier) {
    val p = LocalPalette.current
    Box(modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, Modifier.size(24.dp), tint = if (on) p.accent else p.secondary)
    }
}

/** Contrôle segmenté d'iOS 26 : rail gris translucide, pastille blanche qui glisse. */
@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val p = LocalPalette.current
    if (p.expressive) { ConnectedButtons(options, selected, modifier, onSelect); return }
    val skeuo = p.surface == Surface.SKEUO
    // Rail creusé et pastille en relief dans la matière du thème.
    val cut = p.fabric?.texture != null
    val shape = if (skeuo) RoundedCornerShape(5.dp) else RoundedCornerShape(minOf(p.fabric?.corner ?: 100.dp, 100.dp))
    BoxWithConstraints(
        modifier.fillMaxWidth().height(if (cut) 36.dp else 32.dp).then(if (cut) Modifier.controlSurface(p, 100.dp, kind = GlassKind.FIELD) else Modifier.clip(shape))
            .background(if (cut) Color.Transparent else if (skeuo) Color(0xFFEDEDED) else (if (p.isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.09f)))
            .then(if (skeuo) Modifier.border(1.dp, Color(0xFF9E9E9E), shape) else Modifier),
    ) {
        val w = maxWidth / options.size.coerceAtLeast(1)
        val x by animateDpAsState(w * selected, spring(0.82f, Spring.StiffnessMediumLow), label = "segment")
        Box(
            Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(w).fillMaxHeight().padding(if (skeuo) 0.dp else 2.dp)
                .then(if (cut) Modifier.controlSurface(p, 100.dp) else if (skeuo) Modifier.background(Brush.verticalGradient(listOf(Color(0xFF5EA3F5), Color(0xFF1A61D6)))) else Modifier.shadow(2.dp, shape).background(if (p.isDark) Color(0xFF6B6B70) else Color.White, shape)),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { i, o ->
                val s = remember { MutableInteractionSource() }
                Box(Modifier.weight(1f).fillMaxHeight().clickable(s, null, role = Role.Tab) { onSelect(i) }, contentAlignment = Alignment.Center) {
                    Text(o, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (cut) (if (i == selected) p.accent else p.foreground) else if (skeuo && i == selected) Color.White else if (p.isDark) Color.White else Color.Black,
                        style = if (skeuo) TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 13.sp) else MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp))
                }
            }
        }
    }
}

/** Groupe de boutons reliés de Material 3 Expressive : le choix s'arrondit, ses voisins gardent leurs coins. */
@Composable
private fun ConnectedButtons(options: List<String>, selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) =
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, o ->
            ToggleButton(
                i == selected, { onSelect(i) }, Modifier.weight(1f).semantics { role = Role.RadioButton }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                shapes = when (i) { 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes(); options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes(); else -> ButtonGroupDefaults.connectedMiddleButtonShapes() },
            ) { Text(o, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge) }
        }
    }

@Composable
fun LinearProgressIndicator(progress: () -> Float, modifier: Modifier = Modifier, color: Color = LocalPalette.current.accent) {
    if (LocalPalette.current.expressive) { LinearWavyProgressIndicator(progress, modifier.fillMaxWidth(), color = color); return }
    val v by animateFloatAsState(progress().coerceIn(0f, 1f), spring(0.9f, Spring.StiffnessLow), label = "progress")
    Box(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)).semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress(), 0f..1f) }) {
        Box(Modifier.fillMaxWidth(v).fillMaxHeight().clip(CircleShape).background(color))
    }
}

// ---------------------------------------------------------------- Panneaux

/** Panneau d'alerte ou de menu : verre dépoli presque opaque, lisible sur n'importe quel fond. */
@Composable
internal fun Modifier.panel(radius: Dp): Modifier {
    val p = LocalPalette.current
    if (p.surface != Surface.GLASS && p.surface != Surface.CLEAR) return cardSurface(p, radius).background(Color.Transparent)
    val shape = RoundedCornerShape(radius)
    return shadow(24.dp, shape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
        .background(p.panel, shape)
        .clip(shape).fabricGround(p, radius)
        .border(0.8.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = if (p.isDark) 0.34f else 0.95f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = if (p.isDark) 0.2f else 0.6f))), shape)
        .clip(shape)
}

/** Voile et flou derrière une boîte de dialogue. */
@Composable
internal fun DimWindow(dim: Float = 0.28f, blur: Int = 28) {
    val w = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    SideEffect {
        w.setDimAmount(dim)
        if (Build.VERSION.SDK_INT >= 31) { w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND); w.attributes = w.attributes.apply { blurBehindRadius = blur } }
    }
}

/** Vrai quand l'écran de verrouillage est affiché : les fenêtres ouvertes (dialogues, menus, feuilles) disparaissent, car elles passeraient au-dessus. */
val LocalCovered = staticCompositionLocalOf { false }

@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit, modifier: Modifier = Modifier, dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null, title: @Composable (() -> Unit)? = null, text: @Composable (() -> Unit)? = null, properties: DialogProperties = DialogProperties(),
) = if (LocalCovered.current) Unit else Dialog(onDismissRequest, properties) {
    DimWindow()
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val s = remember { Animatable(0.92f) }
    LaunchedEffect(Unit) { s.animateTo(1f, spring(0.78f, Spring.StiffnessMediumLow)) }
    Column(
        modifier.graphicsLayer { scaleX = s.value; scaleY = s.value }.widthIn(max = 380.dp).fillMaxWidth().panel(32.dp).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides p.foreground, LocalOnGlass provides true) {
            if (icon != null) Box(Modifier.fillMaxWidth(), Alignment.Center) { icon() }
            if (title != null) CompositionLocalProvider(LocalTextStyle provides t.titleMedium) { title() }
            if (text != null) Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).nestable()) { CompositionLocalProvider(LocalTextStyle provides t.bodyMedium) { text() } }
            CompositionLocalProvider(LocalAlertButtons provides true) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (dismissButton != null) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { dismissButton() }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { confirmButton() }
                }
            }
        }
    }
}

private class MenuPosition(val dx: Int, val dy: Int, val margin: Int) : PopupPositionProvider {
    var fromTop = true
    var fromRight = false
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        fromRight = anchorBounds.center.x > windowSize.width / 2
        val x = (if (fromRight) anchorBounds.right - popupContentSize.width - dx else anchorBounds.left + dx).coerceIn(margin, maxOf(margin, windowSize.width - popupContentSize.width - margin))
        val below = anchorBounds.bottom + dy
        fromTop = below + popupContentSize.height <= windowSize.height - margin
        return IntOffset(x, if (fromTop) below else (anchorBounds.top - popupContentSize.height - dy).coerceAtLeast(margin))
    }
}

@Composable
fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, offset: DpOffset = DpOffset(0.dp, 6.dp), content: @Composable ColumnScope.() -> Unit) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = expanded
    if (!state.currentState && !state.targetState || LocalCovered.current) return
    val density = LocalDensity.current
    val position = remember(offset, density) { with(density) { MenuPosition(offset.x.roundToPx(), offset.y.roundToPx(), 10.dp.roundToPx()) } }
    Popup(position, onDismissRequest, PopupProperties(focusable = true)) {
        val t = updateTransition(state, label = "menu")
        val k by t.animateFloat({ spring(0.8f, Spring.StiffnessMedium) }, label = "scale") { if (it) 1f else 0f }
        Box(
            Modifier.graphicsLayer {
                alpha = k.coerceIn(0f, 1f); scaleX = 0.6f + 0.4f * k; scaleY = 0.6f + 0.4f * k
                transformOrigin = TransformOrigin(if (position.fromRight) 0.9f else 0.1f, if (position.fromTop) 0f else 1f)
            }.padding(12.dp),
        ) {
            Column(modifier.sizeIn(minWidth = 210.dp, maxWidth = 300.dp).panel(24.dp).verticalScroll(rememberScrollState()).nestable().padding(vertical = 8.dp)) {
                CompositionLocalProvider(LocalContentColor provides LocalPalette.current.foreground, LocalOnGlass provides true) { content() }
            }
        }
    }
}

@Composable
fun DropdownMenuItem(
    text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier, leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null, enabled: Boolean = true,
) = Row(
    modifier.fillMaxWidth().dimmed(!enabled, 0.4f).clickable(enabled = enabled, onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 18.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    if (leadingIcon != null) Box(Modifier.size(22.dp), Alignment.Center) { leadingIcon() }
    Box(Modifier.weight(1f)) { CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.bodyLarge.copy(fontSize = 16.5.sp)) { text() } }
    trailingIcon?.invoke()
}
