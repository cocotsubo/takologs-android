package com.takohelp.takologs.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.core.Images
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.takoCurvePath

/** Avatars prêts à l'emploi : la courbe TakoLogs sur un dégradé, les quatorze styles de l'app iPhone. */
class LogoAvatar(private val fr: String, private val en: String, private val colors: List<Long>, private val stroke: Long, private val deco: String? = null) {
    val name: String get() = tl(fr, en)

    fun bitmap(side: Int): Bitmap {
        val s = side.toFloat()
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, s, s, colors.map { it.toInt() }.toIntArray(), null, Shader.TileMode.CLAMP) })
        if (deco != null) {
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color(stroke).copy(alpha = 0.8f).toArgb(); textSize = s * 0.2f; textAlign = Paint.Align.CENTER }
            c.drawText(deco, s * 0.76f, s * 0.23f - (text.ascent() + text.descent()) / 2, text)
        }
        c.translate(0f, s * 0.05f)
        c.drawPath(takoCurvePath(s, 0.88f, 0.5f).asAndroidPath(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stroke.toInt(); style = Paint.Style.STROKE; strokeWidth = s * 0.075f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        })
        return bmp
    }

    fun jpeg(): ByteArray = Images.avatar(bitmap(512))

    companion object {
        val all = listOf(
            LogoAvatar("Camel", "Camel", listOf(0xFFD9A066, 0xFFA8693A), 0xFFFFF6EA), LogoAvatar("Nuit", "Night", listOf(0xFF1B2140, 0xFF3A2A6B), 0xFF9FD3FF, "✦"),
            LogoAvatar("Océan", "Ocean", listOf(0xFF00B4D8, 0xFF0353A4), 0xFFFFFFFF), LogoAvatar("Menthe", "Mint", listOf(0xFF7EE8B5, 0xFF21A179), 0xFF063B2A),
            LogoAvatar("Rose", "Pink", listOf(0xFFFF9EC7, 0xFFE0457B), 0xFFFFFFFF, "♥"), LogoAvatar("Fiertés", "Pride", listOf(0xFFE40303, 0xFFFF8C00, 0xFFFFED00, 0xFF008026, 0xFF24408E, 0xFF732982), 0xFFFFFFFF),
            LogoAvatar("Minimal", "Minimal", listOf(0xFFFFFFFF, 0xFFFFFFFF), 0xFF000000), LogoAvatar("Astronaute", "Astronaut", listOf(0xFF05060F, 0xFF1D2B64), 0xFFFFD166, "🪐"),
            LogoAvatar("LSD", "LSD", listOf(0xFFFF00C8, 0xFF7B2FF7, 0xFF00E5FF), 0xFFFFF200), LogoAvatar("Neige", "Snow", listOf(0xFFE8F4FF, 0xFFA9CDF0), 0xFF2B5D8C, "❄\uFE0E"),
            LogoAvatar("Weed", "Weed", listOf(0xFF3F8F3A, 0xFF1F4D1C), 0xFFD8F5A2, "🌿"), LogoAvatar("Cyberpunk", "Cyberpunk", listOf(0xFF0D0221, 0xFF2A0A4A), 0xFF00FFF0, "⚡\uFE0E"),
            LogoAvatar("Cuir", "Leather", listOf(0xFF8A4B22, 0xFF4A240E), 0xFFF3D9A8), LogoAvatar("Or", "Gold", listOf(0xFFFFE29A, 0xFFC8902A), 0xFF5A3B00, "★"),
        )
    }
}

@Composable
fun LogoAvatarImage(a: LogoAvatar, size: Dp) {
    val side = with(LocalDensity.current) { size.roundToPx() }
    Image(remember(a, side) { a.bitmap(side).asImageBitmap() }, null, Modifier.size(size).clip(CircleShape).border(1.dp, LocalPalette.current.secondary.copy(alpha = 0.3f), CircleShape))
}
