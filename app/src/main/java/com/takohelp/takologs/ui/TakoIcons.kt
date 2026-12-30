package com.takohelp.takologs.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.R

/** Icônes dessinées pour TakoLogs (celles d'Apple ne peuvent pas être reprises sur Android). */
object TakoIcons {
    private fun icon(name: String, vararg paths: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { addPath(addPathNodes(it), PathFillType.EvenOdd, fill = SolidColor(Color.Black)) }
    }.build()

    private fun line(name: String, width: Float, vararg paths: Pair<String, Float>) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { (d, w) -> addPath(addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = width * w, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }
    }.build()

    val House by lazy {
        icon("house", "M10.9 2.7C11.5 2.1 12.5 2.1 13.1 2.7L16.6 5.8V4.5C16.6 4 16.9 3.7 17.4 3.7H18.9C19.4 3.7 19.7 4 19.7 4.5V8.5L22.4 10.9C22.9 11.3 22.9 11.9 22.5 12.3C22.1 12.8 21.5 12.8 21 12.4L12.5 4.9C12.2 4.6 11.8 4.6 11.5 4.9L3 12.4C2.5 12.8 1.9 12.8 1.5 12.3C1.1 11.9 1.1 11.3 1.6 10.9Z",
            "M12 6.5L19.4 13V19.6C19.4 20.7 18.6 21.5 17.5 21.5H14.7V15.9C14.7 15.4 14.4 15.1 13.9 15.1H10.1C9.6 15.1 9.3 15.4 9.3 15.9V21.5H6.5C5.4 21.5 4.6 20.7 4.6 19.6V13Z")
    }
    val Flask by lazy {
        icon("flask", "M8.6 2.2H15.4C15.9 2.2 16.3 2.6 16.3 3.1C16.3 3.6 15.9 4 15.4 4H14.9V9.1L20.1 18.3C21.1 20.1 19.9 22 17.9 22H6.1C4.1 22 2.9 20.1 3.9 18.3L9.1 9.1V4H8.6C8.1 4 7.7 3.6 7.7 3.1C7.7 2.6 8.1 2.2 8.6 2.2Z" +
            "M10.4 5.4H12.4V6.3H10.4ZM10.4 7.3H12.4V8.2H10.4Z")
    }
    val Book by lazy {
        icon("book", "M7.2 2H17.9C19 2 19.8 2.8 19.8 3.9V16.2C19.8 16.9 19.4 17.5 18.9 17.8V20.4H19C19.5 20.4 19.8 20.7 19.8 21.2C19.8 21.7 19.5 22 19 22H7.2C5.5 22 4.2 20.7 4.2 19V5C4.2 3.3 5.5 2 7.2 2Z" +
            "M7.2 18H17.4V20.4H7.2C6.5 20.4 6 19.9 6 19.2C6 18.5 6.5 18 7.2 18ZM6.9 4H7.9V16.3H6.9Z")
    }
    val Curve by lazy { line("curve", 3.1f, "M1.7 19.6C5.6 19.4 7.7 7.6 10.4 7.6C13.4 7.6 16.6 18.7 22.3 19.6" to 1f) }
    val Bubble by lazy {
        line("bubble", 1.75f, "M3.35 14.9A9.8 9.8 0 1 1 8 20.35L1.95 22L3.1 16.3Z" to 1f, "M7.1 15.1C9.4 15 10.6 8.5 12.3 8.5C14.1 8.5 15.3 15 17.6 15.1" to 1.15f)
    }
    val Scales by lazy { icon("compare", "M4.6 4H9.6C10.5 4 11.1 4.6 11.1 5.5V18.5C11.1 19.4 10.5 20 9.6 20H4.6C3.7 20 3.1 19.4 3.1 18.5V5.5C3.1 4.6 3.7 4 4.6 4ZM14.4 4H19.4C20.3 4 20.9 4.6 20.9 5.5V18.5C20.9 19.4 20.3 20 19.4 20H14.4C13.5 20 12.9 19.4 12.9 18.5V5.5C12.9 4.6 13.5 4 14.4 4Z") }
    val Sparkles by lazy {
        icon("sparkles", "M14 7.2C14.7 11.9 16.6 13.8 21.3 14.5C16.6 15.2 14.7 17.1 14 21.8C13.3 17.1 11.4 15.2 6.7 14.5C11.4 13.8 13.3 11.9 14 7.2Z",
            "M6.6 5.9C7 8.4 7.9 9.3 10.4 9.7C7.9 10.1 7 11 6.6 13.5C6.2 11 5.3 10.1 2.8 9.7C5.3 9.3 6.2 8.4 6.6 5.9Z", "M11.6 1.8C11.8 3.3 12.4 3.9 13.9 4.1C12.4 4.3 11.8 4.9 11.6 6.4C11.4 4.9 10.8 4.3 9.3 4.1C10.8 3.9 11.4 3.3 11.6 1.8Z")
    }
    val MoonStars by lazy {
        icon("moon", "M9.6 4.6C8.6 9.9 12.2 15.4 18.9 15.9C16.9 19.6 12.6 21.3 8.6 20C4.4 18.6 2.1 14.2 3.2 9.9C4 7.1 6.4 5.1 9.6 4.6Z",
            "M16.6 6.6C16.9 8.9 17.8 9.8 20.1 10.1C17.8 10.4 16.9 11.3 16.6 13.6C16.3 11.3 15.4 10.4 13.1 10.1C15.4 9.8 16.3 8.9 16.6 6.6Z", "M20.2 2.6C20.4 4 20.9 4.5 22.3 4.7C20.9 4.9 20.4 5.4 20.2 6.8C20 5.4 19.5 4.9 18.1 4.7C19.5 4.5 20 4 20.2 2.6Z")
    }
}

/** La courbe TakoLogs, à la couleur du texte. */
@Composable
fun TakoGlyph(size: Dp, modifier: Modifier = Modifier, color: Color = LocalContentColor.current) = Canvas(modifier.size(size)) { takoCurve(color) }

private fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Courbe du logo dans un carré de côté `s`, même tracé que l'app iPhone : montée rapide, descente plus longue. `k` l'agrandit autour de la hauteur `mid`. */
fun takoCurvePath(s: Float, k: Float = 1.36f, mid: Float = 0.465f): Path {
    val path = Path()
    for (i in 0..63) {
        val u = i / 63f
        val h = if (u < 0.42f) smooth(u / 0.42f) else smooth((1 - u) / 0.58f)
        val x = ((0.17f + 0.66f * u - 0.5f) * k + 0.5f) * s
        val y = ((0.64f - 0.35f * h - mid) * k + 0.5f) * s
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return path
}

private fun DrawScope.takoCurve(color: Color) {
    val s = this.size.minDimension
    drawPath(takoCurvePath(s), color, style = Stroke(s * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Icône de l'app et nom « TakoLogs » : à côté, ou en dessous (accueil). */
@Composable
fun TakoLogo(size: Dp, modifier: Modifier = Modifier, vertical: Boolean = false, icon: Int = R.drawable.app_icon_main) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(size * 0.225f)
    val image: @Composable () -> Unit = {
        Image(painterResource(icon), null, Modifier.shadow(size * 0.12f, shape, ambientColor = p.accent, spotColor = p.accent).size(size).clip(shape))
    }
    val name: @Composable () -> Unit = {
        Text(buildAnnotatedString { append("Tako"); withStyle(SpanStyle(color = p.accent)) { append("Logs") } }, color = p.foreground, maxLines = 1, softWrap = false,
            style = TextStyle(fontFamily = Josefin, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.74f).sp, lineHeight = (size.value * 0.8f).sp))
    }
    val m = modifier.clearAndSetSemantics { contentDescription = "TakoLogs" }
    if (vertical) Column(m, Arrangement.spacedBy(size * 0.16f), Alignment.CenterHorizontally) { image(); name() }
    else Row(m, Arrangement.spacedBy(size * 0.22f), Alignment.CenterVertically) { image(); name() }
}
