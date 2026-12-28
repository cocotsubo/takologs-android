package com.takohelp.takologs.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.core.content.ContextCompat
import com.takohelp.takologs.R
import com.takohelp.takologs.core.Images

/** Avatars prêts à l'emploi : le logo TakoLogs sur un dégradé. */
object LogoAvatars {
    val colors = listOf(
        Color(0xFFE0B084) to Color(0xFF8A5A2B), Color(0xFFFF8A7A) to Color(0xFFB0305A), Color(0xFF6BC6FF) to Color(0xFF2446A8), Color(0xFF7BD8A0) to Color(0xFF17694A),
        Color(0xFFC59BFF) to Color(0xFF5A2BA8), Color(0xFFFFD166) to Color(0xFFC46A00), Color(0xFF8D99AE) to Color(0xFF2B2D42), Color(0xFF3A3A3A) to Color(0xFF000000),
    )

    @Composable
    fun Preview(a: Color, b: Color) = Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.logo_glyph), null, Modifier.fillMaxSize(0.55f), colorFilter = ColorFilter.tint(Color.White))
    }

    fun jpeg(ctx: Context, a: Color, b: Color): ByteArray {
        val s = 384
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, s.toFloat(), s.toFloat(), a.toArgb(), b.toArgb(), Shader.TileMode.CLAMP) })
        ContextCompat.getDrawable(ctx, R.drawable.logo_glyph)?.mutate()?.apply { setTint(android.graphics.Color.WHITE); val m = (s * 0.225f).toInt(); setBounds(m, m, s - m, s - m); draw(c) }
        return Images.avatar(bmp)
    }
}
