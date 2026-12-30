package com.takohelp.takologs.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.LocalReduceMotion
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.TakoGlyph
import com.takohelp.takologs.ui.TakoPage
import com.takohelp.takologs.ui.bold
import com.takohelp.takologs.ui.glassClickable
import com.takohelp.takologs.ui.kit.EdgeRow
import com.takohelp.takologs.ui.kit.sf
import com.takohelp.takologs.ui.parseHex
import com.takohelp.takologs.ui.semi
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as NameStyle
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// TakoDay : le journal raconté en stories. Tout est calculé sur l'appareil ; rien n'est envoyé.

enum class TakoDayPeriod(val emoji: String, private val from: Long, private val to: Long) {
    YESTERDAY("🌙", 0xFF3A2A6B, 0xFFC45A9A), WEEK("📆", 0xFF0353A4, 0xFF00B4D8), MONTH("🗓️", 0xFFA8693A, 0xFFF2B880),
    QUARTER("🍂", 0xFF8A3B12, 0xFFE9A03B), YEAR("🎆", 0xFF1F4D1C, 0xFF7EE8B5), ALL("🐙", 0xFF2A0A4A, 0xFFFF00C8);

    val colors: List<Color> get() = listOf(Color(from), Color(to))
    val key: String get() = name.lowercase()
    val title: String get() = when (this) {
        YESTERDAY -> tl("Hier", "Yesterday"); WEEK -> tl("7 jours", "7 days"); MONTH -> tl("Le mois", "Month")
        QUARTER -> tl("3 mois", "3 months"); YEAR -> tl("L'année", "Year"); ALL -> tl("Depuis le début", "All time")
    }
    val intro: String get() = when (this) {
        YESTERDAY -> tl("Ta journée d'hier", "Your yesterday"); WEEK -> tl("Ta semaine", "Your week"); MONTH -> tl("Ton mois", "Your month")
        QUARTER -> tl("Tes 3 derniers mois", "Your last 3 months"); YEAR -> tl("Ton année", "Your year"); ALL -> tl("Ton histoire TakoLogs", "Your TakoLogs story")
    }
    /** Premier et dernier jour couverts ; `null` = tout le journal. */
    fun days(today: LocalDate = LocalDate.now()): Pair<LocalDate, LocalDate>? = when (this) {
        YESTERDAY -> today.minusDays(1) to today.minusDays(1); WEEK -> today.minusDays(7) to today; MONTH -> today.minusMonths(1) to today
        QUARTER -> today.minusMonths(3) to today; YEAR -> today.minusYears(1) to today; ALL -> null
    }
}

class TakoDaySummary(val period: TakoDayPeriod) {
    class Top(val name: String, val emoji: String, val count: Int, val color: Color)
    var sessions = 0; var doses = 0; var substances = 0
    var top = listOf<Top>()
    val hours = IntArray(24); val weekdays = IntArray(7)
    var daysInPeriod = 1; var activeDays = 0; var longestBreak = 0; var nightDoses = 0; var redoses = 0
    var firstDate: LocalDate? = null
    val cleanDays: Int get() = maxOf(0, daysInPeriod - activeDays)
    val busiestHour: Int? get() = hours.max().let { m -> if (m > 0) hours.indexOfFirst { it == m } else null }
    val busiestWeekday: Int? get() = weekdays.max().let { m -> if (m > 0) weekdays.indexOfFirst { it == m } else null }

    companion object {
        fun make(period: TakoDayPeriod, today: LocalDate = LocalDate.now()): TakoDaySummary {
            val app = TakoApp.instance
            val s = TakoDaySummary(period)
            val zone = ZoneId.systemDefault()
            val range = period.days(today)
            val all = app.journal.experiences.flatMap { e -> e.ingestions.map { Triple(e.id, it, Instant.ofEpochMilli(it.ingestionTime).atZone(zone)) } }
            val list = all.filter { (_, _, at) -> range == null || at.toLocalDate() in range.first..range.second }.sortedBy { it.second.ingestionTime }
            s.doses = list.size
            s.sessions = list.map { it.first }.distinct().size
            s.firstDate = all.minOfOrNull { it.third.toLocalDate() }
            val start = range?.first ?: s.firstDate ?: today; val end = range?.second ?: today
            s.daysInPeriod = maxOf(1, ChronoUnit.DAYS.between(start, end).toInt() + 1)
            val last = HashMap<String, Long>()
            list.forEach { (_, i, at) ->
                s.hours[at.hour]++; s.weekdays[at.dayOfWeek.value - 1]++
                if (at.hour < 6) s.nightDoses++
                last[i.substanceName]?.let { if (i.ingestionTime - it < 4 * 3_600_000L) s.redoses++ }
                last[i.substanceName] = i.ingestionTime
            }
            val days = list.map { it.third.toLocalDate() }.distinct().sorted()
            s.activeDays = days.size
            val by = list.groupBy { it.second.substanceName }
            s.substances = by.size
            s.top = by.entries.sortedByDescending { it.value.size }.take(5).map { (_, l) ->
                val i = l.first().second
                Top(nameOf(i), emojiOf(i), l.size, substanceOf(i)?.let { parseHex(app.catalog.categoryColor(it.category), Color.White) } ?: Color.White)
            }
            s.longestBreak = (listOf(start) + days + listOf(end)).sorted().zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() - 1 }.maxOrNull()?.coerceAtLeast(0) ?: 0
            return s
        }
        /** Une story est « vue » pour la journée en cours. */
        fun stamp(period: TakoDayPeriod) = period.key + "@" + LocalDate.now().toEpochDay()
    }
}

/** Bulles en haut du journal. */
@Composable
fun TakoDayRail(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val seen by TakoApp.instance.prefs.storiesSeen.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("TakoDay", Modifier.alignByBaseline(), style = t.titleLarge, color = p.foreground)
            Text(tl("ton résumé en stories", "your recap as stories"), Modifier.alignByBaseline(), style = t.labelMedium, color = p.secondary)
        }
        EdgeRow(spacing = 14.dp) {
            TakoDayPeriod.entries.forEach { d ->
                val done = TakoDaySummary.stamp(d) in seen
                Column(Modifier.width(74.dp).glassClickable(label = tl("Ouvrir", "Open")) { nav.navigate("takoday/${d.key}") }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    Box(Modifier.size(69.dp), Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val w = 3.dp.toPx()
                            if (done) drawCircle(p.secondary.copy(alpha = 0.4f), size.width / 2 - w / 2, style = Stroke(w))
                            else drawCircle(Brush.sweepGradient(d.colors + d.colors[0]), size.width / 2 - w / 2, style = Stroke(w))
                        }
                        Box(Modifier.size(56.dp).clip(CircleShape).background(Brush.linearGradient(d.colors)), Alignment.Center) { Text(d.emoji, fontSize = 26.sp) }
                    }
                    Text(d.title, style = t.labelSmall.semi, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Entrée depuis Plus : une tuile par période. */
@Composable
fun TakoDayScreen(nav: NavHostController) = TakoPage({ nav.popBackStack() }) {
    item {
        SectionHeader("Journal", "TakoDay", tl("Ton résumé en stories animées. Touche à droite pour avancer, à gauche pour revenir, appuie longuement pour mettre en pause, glisse vers le bas pour fermer.",
            "Your recap as animated stories. Tap right to advance, left to go back, hold to pause, swipe down to close."), sf("play.rectangle.on.rectangle.fill"))
    }
    TakoDayPeriod.entries.chunked(2).forEach { two ->
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                two.forEach { d ->
                    Column(
                        Modifier.weight(1f).glassClickable { nav.navigate("takoday/${d.key}") }.clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(d.colors)).heightIn(min = 130.dp).padding(18.dp),
                        Arrangement.spacedBy(10.dp, Alignment.Bottom),
                    ) { Text(d.emoji, fontSize = 40.sp); Text(d.title, style = MaterialTheme.typography.titleMedium, color = Color.White) }
                }
            }
        }
    }
}

private enum class Slide { INTRO, TOTALS, TOP, RHYTHM, BREAKS, CARE, EMPTY, OUTRO }

/** Lecteur : barres de progression, appui à droite ou à gauche, pause en maintenant, fermeture en glissant vers le bas. */
@Composable
fun TakoDayPlayer(nav: NavHostController, start: String?) {
    val app = TakoApp.instance
    val t = MaterialTheme.typography
    val still = LocalReduceMotion.current
    var period by rememberSaveable { mutableStateOf(TakoDayPeriod.entries.firstOrNull { it.key == start } ?: TakoDayPeriod.YESTERDAY) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var paused by remember { mutableStateOf(false) }
    var forward by remember { mutableStateOf(true) }
    var drag by remember { mutableFloatStateOf(0f) }
    val s = remember(period) { TakoDaySummary.make(period) }
    val slides = remember(s) {
        if (s.doses == 0) listOf(Slide.INTRO, Slide.EMPTY, Slide.OUTRO) else buildList {
            add(Slide.INTRO); add(Slide.TOTALS); add(Slide.TOP)
            if (s.busiestHour != null) add(Slide.RHYTHM)
            add(Slide.BREAKS)
            if (s.nightDoses > 0 || s.redoses > 0) add(Slide.CARE)
            add(Slide.OUTRO)
        }
    }
    fun open(d: TakoDayPeriod) { period = d; index = 0; progress = 0f }
    fun next() {
        forward = true
        if (index + 1 < slides.size) { index++; progress = 0f }
        else TakoDayPeriod.entries.getOrNull(period.ordinal + 1)?.let { open(it) } ?: nav.popBackStack()
    }
    fun previous() { forward = false; if (index > 0) index--; progress = 0f }
    LaunchedEffect(period) { app.prefs.markStorySeen(TakoDaySummary.stamp(period)); app.trophies.event(TrophyEvent.TAKO_DAY) }
    LaunchedEffect(period, index, paused) {
        if (paused) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (progress < 1f) withFrameNanos { progress += (it - last) / 1e9f / 5.5f; last = it }
        next()
    }

    Box(
        Modifier.fillMaxSize().graphicsLayer { translationY = maxOf(0f, drag); val k = 1 - minOf(maxOf(drag, 0f), 900f) / 4500f; scaleX = k; scaleY = k }.pointerInput(Unit) {
            detectVerticalDragGestures(onDragEnd = { if (drag > 120.dp.toPx()) nav.popBackStack() else drag = 0f }, onDragCancel = { drag = 0f }) { e, d -> e.consume(); drag += d }
        },
    ) {
        StoryGround(period.colors, index, !still)
        CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
            AnimatedContent(period to index, Modifier.fillMaxSize(), transitionSpec = {
                val way = if (forward) 1 else -1
                (slideInHorizontally(spring(0.86f, 130f)) { it * way } + fadeIn() + scaleIn(initialScale = 0.94f)) togetherWith (slideOutHorizontally(spring(0.86f, 130f)) { -it * way } + fadeOut())
            }, label = "slide") { (d, i) ->
                Box(Modifier.fillMaxSize().padding(horizontal = 28.dp), Alignment.Center) { if (d == period) slides.getOrNull(i)?.let { StorySlide(it, s) } }
            }
            Row(Modifier.fillMaxSize()) {
                @Composable fun zone(weight: Float, label: String, go: () -> Unit) = Box(
                    Modifier.weight(weight).fillMaxHeight().semantics { onClick(label) { go(); true } }
                        .pointerInput(slides) { detectTapGestures(onPress = { paused = true; tryAwaitRelease(); paused = false }, onLongPress = {}) { go() } },
                )
                zone(0.33f, tl("Précédent", "Previous"), ::previous); zone(0.67f, tl("Suivant", "Next"), ::next)
            }
            Column(Modifier.statusBarsPadding().padding(start = 14.dp, end = 14.dp, top = 8.dp), Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    slides.indices.forEach { i ->
                        Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
                            Box(Modifier.fillMaxSize().graphicsLayer { scaleX = if (i < index) 1f else if (i == index) progress.coerceIn(0f, 1f) else 0f; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }.background(Color.White))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${period.emoji} TakoDay · ${period.title}", Modifier.weight(1f), style = t.titleSmall, color = Color.White)
                    Icon(sf("xmark"), tl("Fermer", "Close"), Modifier.glassClickable { nav.popBackStack() }.padding(8.dp).size(20.dp), tint = Color.White)
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                    TakoDayPeriod.entries.forEach { d ->
                        Text(d.title, Modifier.glassClickable { forward = true; open(d) }.clip(CircleShape).background(Color.White.copy(alpha = if (d == period) 0.35f else 0.12f)).padding(horizontal = 10.dp, vertical = 5.dp), style = t.labelMedium.semi, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryGround(colors: List<Color>, seed: Int, animated: Boolean) {
    var time by remember { mutableFloatStateOf(0f) }
    if (animated) LaunchedEffect(Unit) { while (true) withFrameNanos { time = (it / 1e9 % 100_000).toFloat() } }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.linearGradient(colors, Offset.Zero, Offset(size.width, size.height)))
        for (i in 0..3) {
            val k = (i + seed).toFloat()
            val c = Offset(size.width * (0.5f + 0.4f * sin(time * 0.25f + k * 1.7f)), size.height * (0.5f + 0.4f * cos(time * 0.2f + k * 2.3f)))
            val r = size.width * 0.48f
            val color = if (i % 2 == 0) colors.last() else colors.first()
            drawCircle(Brush.radialGradient(0f to color.copy(alpha = 0.55f), 0.45f to color.copy(alpha = 0.32f), 1f to color.copy(alpha = 0f), center = c, radius = r), r, c)
        }
    }
}

@Composable
private fun StorySlide(slide: Slide, s: TakoDaySummary) {
    val t = MaterialTheme.typography
    val center = Alignment.CenterHorizontally
    @Composable fun text(v: String, style: TextStyle, alpha: Float = 1f, align: TextAlign = TextAlign.Center) = Text(v, Modifier.alpha(alpha), style = style, color = Color.White, textAlign = align)
    when (slide) {
        Slide.INTRO -> Column(Modifier, Arrangement.spacedBy(18.dp), center) {
            Text(s.period.emoji, fontSize = 90.sp); text(s.period.intro, t.displaySmall); text(rangeText(s), t.titleMedium, 0.8f)
        }
        Slide.TOTALS -> Column(Modifier, Arrangement.spacedBy(22.dp), center) {
            text(tl("En chiffres", "By the numbers"), t.titleMedium, 0.8f)
            BigStat(s.sessions, "sessions")
            Row(horizontalArrangement = Arrangement.spacedBy(30.dp)) { BigStat(s.doses, tl("prises", "doses"), true); BigStat(s.substances, "substances", true) }
            if (s.daysInPeriod > 1) text(tl("Actif ${s.activeDays} jour(s) sur ${s.daysInPeriod}", "Active ${s.activeDays} of ${s.daysInPeriod} days"), t.bodyMedium, 0.85f)
        }
        Slide.TOP -> Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            text(tl("Ton podium", "Your top"), t.headlineLarge)
            val max = (s.top.firstOrNull()?.count ?: 1).toFloat()
            s.top.forEachIndexed { i, x -> GrowingBar(i + 1, x, x.count / max, i * 150) }
        }
        Slide.RHYTHM -> Column(Modifier, Arrangement.spacedBy(18.dp), center) {
            text(tl("Ton rythme", "Your rhythm"), t.headlineLarge)
            HourDial(s.hours)
            s.busiestHour?.let { text(tl("Le plus souvent vers $it h", "Most often around $it:00"), t.titleMedium) }
            s.busiestWeekday?.takeIf { s.daysInPeriod >= 7 }?.let { d ->
                text(tl("Jour le plus chargé : ", "Busiest day: ") + DayOfWeek.of(d + 1).getDisplayName(NameStyle.FULL, L10n.locale).replaceFirstChar { it.uppercase() }, t.bodyMedium, 0.85f)
            }
        }
        Slide.BREAKS -> Column(Modifier, Arrangement.spacedBy(18.dp), center) {
            Text("🌿", fontSize = 70.sp)
            if (s.daysInPeriod > 1) { BigStat(s.cleanDays, tl("jours sans prise", "days without use")); text(tl("Plus longue pause : ${s.longestBreak} jour(s)", "Longest break: ${s.longestBreak} day(s)"), t.titleMedium) }
            else text(tl("Une journée à la fois.", "One day at a time."), t.headlineMedium)
            text(tl("Les pauses font baisser la tolérance et les risques.", "Breaks lower tolerance and risk."), t.bodyMedium, 0.85f)
        }
        Slide.CARE -> Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            text(tl("Prends soin de toi", "Look after yourself"), t.headlineLarge, align = TextAlign.Start)
            if (s.redoses > 0) CareLine(sf("arrow.triangle.2.circlepath"), tl("${s.redoses} redose(s) en moins de 4 h. Attendre le pic avant de reprendre évite les surdoses.", "${s.redoses} redose(s) within 4 h. Waiting for the peak before redosing prevents overdoses."))
            if (s.nightDoses > 0) CareLine(sf("moon.zzz.fill"), tl("${s.nightDoses} prise(s) entre minuit et 6 h. Le manque de sommeil amplifie la descente.", "${s.nightDoses} dose(s) between midnight and 6 am. Lack of sleep makes the comedown worse."))
            CareLine(sf("drop.fill"), tl("Pense à boire de l'eau, manger et ne pas consommer seul·e.", "Remember water, food and not using alone."))
        }
        Slide.EMPTY -> Column(Modifier, Arrangement.spacedBy(18.dp), center) {
            Text("🕊️", fontSize = 90.sp); text(tl("Aucune prise", "No doses"), t.displaySmall)
            text(tl("Rien dans ton journal pour cette période. Une belle pause !", "Nothing in your journal for this period. A nice break!"), t.titleMedium, 0.85f)
        }
        Slide.OUTRO -> Column(Modifier, Arrangement.spacedBy(18.dp), center) {
            TakoGlyph(90.dp, color = Color.White); text(tl("À bientôt", "See you soon"), t.displaySmall)
            text(tl("Ton journal reste privé, sur ton appareil.", "Your journal stays private, on your device."), t.bodyMedium, 0.85f)
            TakoDayPeriod.entries.getOrNull(s.period.ordinal + 1)?.let { text(tl("Suivant : ", "Next: ") + it.title + " →", t.labelLarge.bold, 0.7f) }
        }
    }
}

private fun rangeText(s: TakoDaySummary): String {
    val f = DateTimeFormatter.ofPattern(tl("d MMM yyyy", "MMM d, yyyy"), L10n.locale)
    val r = s.period.days() ?: return s.firstDate?.let { tl("Depuis le ", "Since ") + it.format(f) } ?: ""
    return if (s.period == TakoDayPeriod.YESTERDAY) r.first.format(f) else r.first.format(f) + " – " + r.second.format(f)
}

@Composable
private fun CareLine(icon: ImageVector, text: String) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.14f)).padding(14.dp), Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.width(30.dp).size(24.dp), tint = Color.White); Text(text, style = MaterialTheme.typography.bodyLarge, color = Color.White)
    }

@Composable
private fun BigStat(value: Int, label: String, small: Boolean = false) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(value.toFloat(), tween(1100, easing = EaseOut)) }
    val t = MaterialTheme.typography
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${Math.round(shown.value)}", style = if (small) t.displayLarge else t.displayLarge.copy(fontSize = 92.sp, lineHeight = 96.sp), color = Color.White)
        Text(label, Modifier.alpha(0.85f), style = if (small) t.bodyMedium.semi else t.titleLarge, color = Color.White)
    }
}

@Composable
private fun GrowingBar(rank: Int, x: TakoDaySummary.Top, fraction: Float, delay: Int) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(delay.toLong()); grow.animateTo(1f, spring(0.8f, 80f)) }
    val t = MaterialTheme.typography
    Column(Modifier.graphicsLayer { alpha = grow.value.coerceIn(0f, 1f); translationY = (1 - grow.value) * 20.dp.toPx() }, Arrangement.spacedBy(6.dp)) {
        Row { Text("$rank. ${x.emoji} ${x.name}", Modifier.weight(1f), style = t.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${x.count}×", style = t.titleMedium, color = Color.White) }
        Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f))) {
            Box(Modifier.fillMaxWidth((fraction.coerceAtLeast(0.06f) * grow.value).coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(Color.White, x.color))))
        }
    }
}

/** Cadran 24 h : un rayon par heure, longueur = nombre de prises. */
@Composable
private fun HourDial(hours: IntArray) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, spring(0.75f, 33f)) }
    val m = rememberTextMeasurer()
    val style = TextStyle(fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f))
    Canvas(Modifier.size(230.dp)) {
        val inner = size.width * 0.18f; val outer = size.width * 0.48f; val max = hours.max().coerceAtLeast(1)
        drawCircle(Color.White.copy(alpha = 0.4f), inner, style = Stroke(1.dp.toPx()))
        for (h in 0..23) {
            val a = h / 24f * 2 * PI.toFloat() - PI.toFloat() / 2
            val len = maxOf(2.dp.toPx(), (outer - inner) * hours[h] / max * grow.value)
            drawLine(Color.White.copy(alpha = if (hours[h] > 0) 0.95f else 0.25f), center + Offset(inner * cos(a), inner * sin(a)), center + Offset((inner + len) * cos(a), (inner + len) * sin(a)), 7.dp.toPx(), StrokeCap.Round)
        }
        listOf(0, 6, 12, 18).forEach { h ->
            val a = h / 24f * 2 * PI.toFloat() - PI.toFloat() / 2
            m.measure("${h}h", style).let { drawText(it, topLeft = center + Offset(inner * 0.62f * cos(a) - it.size.width / 2, inner * 0.62f * sin(a) - it.size.height / 2)) }
        }
    }
}
