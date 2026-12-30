package com.takohelp.takologs.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takohelp.takologs.R
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.SocialPerson
import com.takohelp.takologs.core.tl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object ChatDates {
    private fun local(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    private fun fmt(p: String, ms: Long) = DateTimeFormatter.ofPattern(p, L10n.locale).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())).replaceFirstChar { it.uppercase() }
    fun sameDay(a: Long, b: Long) = local(a) == local(b)

    /** Heure si aujourd'hui, « Hier », jour de la semaine (7 jours), sinon date courte. */
    fun short(ms: Long, now: Long = System.currentTimeMillis()): String = when (val d = ChronoUnit.DAYS.between(local(ms), local(now))) {
        0L -> L10n.time(ms); 1L -> tl("Hier", "Yesterday")
        else -> if (d in 2..6) fmt("EEEE", ms) else fmt(if (L10n.isFrench) "dd/MM/yy" else "MM/dd/yy", ms)
    }
    /** Séparateur de jour dans une discussion. */
    fun day(ms: Long, now: Long = System.currentTimeMillis()): String = when (ChronoUnit.DAYS.between(local(ms), local(now))) {
        0L -> tl("Aujourd’hui", "Today"); 1L -> tl("Hier", "Yesterday"); else -> fmt(if (L10n.isFrench) "EEEE d MMMM" else "EEEE, MMMM d", ms)
    }
}

/** Encre lisible sur une surface teintée à l'accent : la plus contrastée des deux. */
fun inkOn(c: Color): Color { val l = c.luminance(); return if ((l + 0.05f) / 0.05f >= 1.05f / (l + 0.05f)) Color(0xFF141414) else Color.White }

/** Bulle avec petite pointe du côté de l'expéditeur. */
class BubbleShape(private val mine: Boolean, private val tail: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val w = TAIL.toPx(); val r = 18.dp.toPx()
        val left = if (mine) 0f else w; val right = if (mine) size.width - w else size.width
        val body = Path().apply { addRoundRect(RoundRect(left, 0f, right, size.height, CornerRadius(minOf(r, size.height / 2)))) }
        if (!tail) return Outline.Generic(body)
        val a = 12.dp.toPx(); val b = 14.dp.toPx(); val x = if (mine) right else left; val s = if (mine) 1f else -1f
        val t = Path().apply {
            moveTo(x - s * a, size.height)
            quadraticTo(x - s * 1f, size.height, x + s * w, size.height)
            quadraticTo(x, size.height - 3.dp.toPx(), x, size.height - b)
            lineTo(x - s * a, size.height - b); close()
        }
        Outline.Generic(Path().apply { op(body, t, PathOperation.Union) })
    }
    companion object { val TAIL = 6.dp }
}

/** Matière des bulles de discussion, assortie au thème. `tint` = accent pour mes messages et les boutons d'envoi. */
@Composable
fun Modifier.chatSurface(shape: Shape, tint: Color? = null): Modifier {
    val p = LocalPalette.current
    // Bulles et boutons taillés dans la matière du thème.
    p.fabric?.takeIf { it.texture != null }?.let { return fabric(it, p, 100.dp, tint, if (tint != null) GlassKind.PROMINENT else GlassKind.CONTROL, shape) }
    val fill = tint ?: when (p.surface) {
        Surface.PIXEL, Surface.WIKI -> Color.White
        Surface.ARCHIVE -> Color(0xFF1F1910)
        Surface.CLEAR -> p.background.copy(alpha = 0.82f)
        Surface.SYSTEM -> if (p.isDark) Color(0xFF26252A) else Color(0xFFE9E9EB)
        Surface.FLAT, Surface.SKEUO -> p.card
        Surface.LEATHER -> Color(0xFF5B2E13)
        Surface.BLACK_LEATHER -> Color(0xFF232120)
        Surface.EXPRESSIVE -> p.card
        Surface.GLASS, Surface.AERO -> if (p.isDark) (p.menu ?: hslLift(p.background)).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.92f)
    }
    val line = when (p.surface) {
        Surface.PIXEL -> Color.Black; Surface.ARCHIVE -> Color(0xB38A7046)
        Surface.CLEAR -> p.foreground.copy(alpha = 0.22f); Surface.WIKI -> Color(0xFFD3D6E4)
        Surface.FLAT -> p.foreground
        Surface.SKEUO -> Color(0xFFA7B0BB)
        Surface.LEATHER -> Color(0x80F3D9A8)
        Surface.BLACK_LEATHER -> Color(0x66E6DFD3)
        Surface.SYSTEM, Surface.EXPRESSIVE -> Color.Transparent
        Surface.GLASS, Surface.AERO -> Color.White.copy(alpha = if (p.isDark) 0.10f else 0.5f)
    }
    val base = if (p.surface == Surface.GLASS) shadow(1.5.dp, shape, ambientColor = Color(0x22000000), spotColor = Color(0x33000000)) else this
    return base.clip(shape).background(fill).border(if (p.surface == Surface.PIXEL) 1.6.dp else 0.7.dp, line, shape)
}
private fun hslLift(c: Color) = Color(c.red + (1 - c.red) * 0.10f, c.green + (1 - c.green) * 0.10f, c.blue + (1 - c.blue) * 0.10f)

// --- Images locales ---

private val images = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
    override fun sizeOf(key: String, v: ImageBitmap) = v.width * v.height * 4
}
fun decodeFile(f: File, maxSide: Int): ImageBitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, o)
    o.inSampleSize = 1
    while (maxOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= maxSide) o.inSampleSize *= 2
    o.inJustDecodeBounds = false
    BitmapFactory.decodeFile(f.path, o)?.asImageBitmap()
}.getOrNull()

/** Image d'un fichier, décodée hors du fil principal et gardée en mémoire ; `version` change quand le fichier change. */
@Composable
fun rememberFileImage(f: File?, maxSide: Int, version: Any = 0): ImageBitmap? {
    val key = f?.let { "${it.path}@$maxSide#$version" }
    var img by remember(key) { mutableStateOf(key?.let { images.get(it) }) }
    LaunchedEffect(key) {
        if (img == null && f != null) img = withContext(Dispatchers.IO) { decodeFile(f, maxSide) }?.also { images.put(key!!, it) }
    }
    return img
}

/** Pastille ronde : photo si elle existe, sinon initiale (ou emoji) sur un dégradé tiré de l'identifiant. */
@Composable
fun ContactAvatar(person: SocialPerson, size: Dp = 36.dp, salon: Boolean = false) {
    val app = TakoApp.instance
    var file by remember(person.id, person.photoAt) { mutableStateOf(app.social.cachedPhoto(person)) }
    LaunchedEffect(person.id, person.photoAt) {
        if (file == null && person.photoAt > 0) file = withContext(Dispatchers.IO) { app.social.photo(person, if (salon) "/cms-api/social/salon/avatar?user_id=" else "/cms-api/social/photo?user_id=") }
    }
    val img = rememberFileImage(file, 384)
    val hue = ((person.id.hashCode() % 360) + 360) % 360f
    Box(Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(hsl(hue, 0.52f, 0.60f), hsl(hue, 0.55f, 0.34f)))), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(person.avatar.takeIf { it.isNotEmpty() && it.codePointCount(0, it.length) <= 3 && !it[0].isLetterOrDigit() } ?: person.initial, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** Ma photo, sinon mon initiale (ou 🐙) sur un dégradé d'accent, avec un filet blanc comme sur iPhone. */
@Composable
fun MyAvatar(size: Dp) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val v by app.social.avatarVersion.collectAsState()
    val s by app.prefs.settings.collectAsState()
    val img = rememberFileImage(if (v > 0) app.social.avatar() else null, 384, v)
    Box(
        Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(p.accent, p.accent.copy(alpha = 0.6f)))).border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(s.name.trim().take(1).uppercase().ifEmpty { "🐙" }, fontSize = (size.value * 0.45f).sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** Une coche = envoyé, deux coches bleues = lu. */
@Composable
fun ReadTicks(read: Boolean, color: Color, readColor: Color = Color(0xFF2F9BD6)) = Text(
    if (read) "✓✓" else "✓", fontSize = 11.sp, letterSpacing = (-3).sp, fontWeight = FontWeight.Bold, color = if (read) readColor else color,
    modifier = Modifier.semantics { contentDescription = if (read) tl("Lu", "Read") else tl("Envoyé", "Sent") },
)
