package com.takohelp.takologs.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.service.quicksettings.TileService
import android.text.format.DateUtils
import android.util.Size
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.takohelp.takologs.R
import com.takohelp.takologs.TakoActivity
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.ISO
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.LiveSession
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.notify.Notifier
import com.takohelp.takologs.ui.Palette
import com.takohelp.takologs.ui.Surface
import com.takohelp.takologs.ui.inkOn
import com.takohelp.takologs.ui.palette
import com.takohelp.takologs.ui.screens.emojiOf
import com.takohelp.takologs.ui.screens.nameOf
import com.takohelp.takologs.ui.screens.seriesFor
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** Widgets de l'écran d'accueil, aux couleurs du thème de l'app : session en cours (ou résumé) et tolérance. */
abstract class TakoWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, manager: AppWidgetManager, ids: IntArray) = refresh(ctx)
    override fun onAppWidgetOptionsChanged(ctx: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refresh(ctx)
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Widgets.ACTION_TICK) refresh(ctx) else super.onReceive(ctx, intent)
    }

    /** Le système laisse vivre l'app le temps du dessin, fait hors du fil principal. */
    private fun refresh(ctx: Context) {
        val pending = runCatching { goAsync() }.getOrNull()
        Widgets.refresh(ctx.applicationContext) { pending?.finish() }
    }
}

class SessionWidget : TakoWidget()
class ToleranceWidget : TakoWidget()

object Widgets {
    const val ACTION_TICK = "com.takohelp.takologs.WIDGET_TICK"
    private val worker = Executors.newSingleThreadExecutor()

    fun installed(ctx: Context) = listOf(SessionWidget::class.java, ToleranceWidget::class.java).any { ids(ctx, it).isNotEmpty() }

    private fun ids(ctx: Context, type: Class<out TakoWidget>): IntArray =
        AppWidgetManager.getInstance(ctx)?.getAppWidgetIds(ComponentName(ctx, type)) ?: IntArray(0)

    /** Redessine les widgets posés ; ne fait rien (et ne charge pas le catalogue) s'il n'y en a aucun. */
    fun refresh(ctx: Context, done: () -> Unit = {}) = worker.execute {
        try {
            val sessions = ids(ctx, SessionWidget::class.java)
            val tolerance = ids(ctx, ToleranceWidget::class.java)
            if (sessions.isEmpty() && tolerance.isEmpty()) return@execute
            val app = ctx as TakoApp
            app.ensureCatalog()
            val manager = AppWidgetManager.getInstance(ctx)
            val live = app.journal.liveSession()?.takeIf { it.active.isNotEmpty() && it.end > System.currentTimeMillis() }
            sessions.forEach { id -> runCatching { manager.updateAppWidget(id, session(app, sizeOf(manager, id), live)) } }
            tolerance.forEach { id -> runCatching { manager.updateAppWidget(id, tolerance(app, sizeOf(manager, id))) } }
            tick(ctx, live != null && sessions.isNotEmpty())
        } finally { done() }
    }

    /** Pendant une session, la courbe avance toutes les 10 minutes, sans réveiller le téléphone. */
    private fun tick(ctx: Context, on: Boolean) {
        val alarms = ctx.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(ctx, 610, Intent(ctx, SessionWidget::class.java).setAction(ACTION_TICK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (on) alarms.set(AlarmManager.RTC, System.currentTimeMillis() + 10 * 60_000L, intent) else alarms.cancel(intent)
    }

    /** Taille en dp, téléphone à la verticale. */
    private fun sizeOf(manager: AppWidgetManager, id: Int): Size = manager.getAppWidgetOptions(id).let { o ->
        Size(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).let { if (it > 0) it else 250 }, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).let { if (it > 0) it else 130 })
    }

    private fun palette(app: TakoApp): Palette =
        app.prefs.settings.value.let { s -> palette(s, when (s.appearance) { "dark" -> true; "light" -> false; else -> app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES }) }

    /** Rien de lisible sur l'écran d'accueil quand l'app est verrouillée ou que les alertes cachent leur contenu. */
    private fun hidden(app: TakoApp) = app.prefs.settings.value.let { it.hideNotifications || it.lock.enabled }

    // MARK: session

    fun session(app: TakoApp, size: Size, live: LiveSession?): RemoteViews {
        val p = palette(app)
        val small = size.width < 200
        val v = RemoteViews(app.packageName, R.layout.widget_session)
        v.setImageViewBitmap(R.id.bg, background(app, p, size))
        listOf(R.id.title, R.id.timer, R.id.timer_small, R.id.stat1, R.id.stat2, R.id.stat3).forEach { v.setTextColor(it, p.foreground.toArgb()) }
        v.setTextColor(R.id.phase, p.accent.toArgb())
        v.setTextColor(R.id.line, p.secondary.toArgb())
        v.setInt(R.id.glyph, "setColorFilter", p.accent.toArgb())
        v.setInt(R.id.add_bg, "setColorFilter", p.accent.toArgb())
        v.setTextColor(R.id.add_text, inkOn(p.accent).toArgb())
        v.setTextViewText(R.id.add_text, if (small) "＋" else tl("＋ Prise", "＋ Dose"))
        v.setContentDescription(R.id.add, tl("Ajouter une prise", "Add a dose"))
        v.setOnClickPendingIntent(R.id.add, Notifier.deepLink(app, "takologs://add", 601))
        v.setOnClickPendingIntent(android.R.id.background, Notifier.deepLink(app, if (live != null) "takologs://current" else "takologs://home", if (live != null) 602 else 603))
        fun show(id: Int, on: Boolean) = v.setViewVisibility(id, if (on) View.VISIBLE else View.GONE)
        show(R.id.curve, live != null); show(R.id.idle, live == null && !small)
        show(R.id.phase, live != null); show(R.id.timer, live != null && !small); show(R.id.timer_small, live != null && small); show(R.id.line, live == null || !small)
        val now = System.currentTimeMillis()
        if (live != null) {
            val last = live.active.last()
            val hide = hidden(app)
            v.setTextViewText(R.id.phase, (if (hide) "" else nameOf(last.ingestion) + " · ") + CurveMath.phaseLabel(CurveMath.phase(last.params, (now - last.ingestion.ingestionTime) / 60_000.0)))
            v.setTextViewText(R.id.title, if (hide) tl("Session en cours", "Current session") else live.experience.title.ifBlank { tl("Session en cours", "Current session") })
            val base = SystemClock.elapsedRealtime() - (now - live.start)
            v.setChronometer(R.id.timer, base, null, true); v.setChronometer(R.id.timer_small, base, null, true)
            val names = live.active.map { it.ingestion }.distinctBy { nameOf(it) }.joinToString(" · ") { "${emojiOf(it)} ${nameOf(it)}" }
            val end = tl("fin estimée vers ", "estimated end around ") + L10n.time(live.end)
            v.setTextViewText(R.id.line, if (hide) end.replaceFirstChar { it.uppercase() } else "$names\n$end")
            v.setImageViewBitmap(R.id.curve, curve(app, p, live, now, size.width - 28, (size.height - 100).coerceAtLeast(30)))
            v.setContentDescription(R.id.curve, tl("Courbe estimée de la session, ", "Estimated session curve, ") + end)
        } else {
            val name = app.prefs.settings.value.name
            v.setTextViewText(R.id.title, if (name.isBlank()) "TakoLogs" else tl("Salut $name", "Hi $name"))
            val last = app.journal.experiences.firstOrNull { it.lastActivity <= now }
            v.setTextViewText(R.id.line, if (last == null) tl("Aucune session pour l’instant", "No session yet")
                else tl("Dernière session : ", "Last session: ") + DateUtils.getRelativeTimeSpanString(last.lastActivity, now, DateUtils.DAY_IN_MILLIS).toString().lowercase(L10n.locale))
            val doses = app.journal.experiences.flatMap { it.ingestions }.map { it.ingestionTime }.filter { it <= now }
            fun stat(n: Int, one: String, many: String) = "$n\n" + if (n < 2) one else many
            v.setTextViewText(R.id.stat1, stat(app.journal.experiences.size, tl("session", "session"), tl("sessions", "sessions")))
            v.setTextViewText(R.id.stat2, stat(doses.count { now - it < 7 * 86_400_000L }, tl("prise en 7 j", "dose in 7 d"), tl("prises en 7 j", "doses in 7 d")))
            v.setTextViewText(R.id.stat3, stat(doses.filter { now - it < 30 * 86_400_000L }.map { ISO.day(it) }.distinct().size, tl("jour actif sur 30", "active day of 30"), tl("jours actifs sur 30", "active days of 30")))
        }
        return v
    }

    // MARK: tolérance

    fun tolerance(app: TakoApp, size: Size): RemoteViews {
        val p = palette(app)
        val v = RemoteViews(app.packageName, R.layout.widget_tolerance)
        v.setImageViewBitmap(R.id.bg, background(app, p, size))
        v.setTextColor(R.id.title, p.accent.toArgb()); v.setTextColor(R.id.line, p.secondary.toArgb())
        v.setTextViewText(R.id.title, tl("Tolérance", "Tolerance"))
        v.setOnClickPendingIntent(android.R.id.background, Notifier.deepLink(app, "takologs://tolerance", 604))
        val today = LocalDate.now()
        val hide = hidden(app)
        val rows = if (hide) emptyList() else app.journal.db.value.tolerance.mapNotNull { t ->
            val day = runCatching { LocalDate.parse(t.lastTakenDate.take(10)) }.getOrNull() ?: return@mapNotNull null
            val passed = ChronoUnit.DAYS.between(day, today).toInt().coerceAtLeast(0)
            Triple(t.substanceName, (t.resetDays - passed).coerceAtLeast(0), t.resetDays.coerceAtLeast(1))
        }.sortedByDescending { it.second }.take(((size.height - 46) / 35).coerceIn(1, 8))
        v.setViewVisibility(R.id.line, if (rows.isEmpty()) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.line, if (hide) tl("Contenu masqué. Touche pour ouvrir l’app.", "Content hidden. Tap to open the app.") else tl("Rien à suivre pour l’instant.", "Nothing to track yet."))
        rows.forEach { (raw, left, total) ->
            val row = RemoteViews(app.packageName, R.layout.widget_tolerance_row)
            val color = if (left == 0) p.good else p.accent
            row.setTextViewText(R.id.name, app.catalog.find(raw).let { "${app.prefs.emoji(it, raw)} ${app.prefs.displayName(raw, it)}" })
            row.setTextColor(R.id.name, p.foreground.toArgb())
            row.setTextViewText(R.id.days, if (left == 0) tl("repère atteint", "guide reached") else tl("$left j", "$left d"))
            row.setTextColor(R.id.days, color.toArgb())
            row.setImageViewBitmap(R.id.bar, bar((total - left) / total.toFloat(), color.toArgb(), p.foreground.copy(alpha = 0.14f).toArgb()))
            v.addView(R.id.rows, row)
        }
        return v
    }

    // MARK: dessin

    /** Pixels par dp : net, sans dépasser la taille d'image admise pour un widget. */
    private fun scale(ctx: Context, w: Int, h: Int): Float = minOf(ctx.resources.displayMetrics.density, 900f / maxOf(w, h, 1))

    private fun bar(value: Float, color: Int, track: Int): Bitmap = Bitmap.createBitmap(300, 8, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = track; c.drawRoundRect(0f, 0f, 300f, 8f, 4f, 4f, paint)
        paint.color = color; c.drawRoundRect(0f, 0f, 300f * value.coerceIn(0.03f, 1f), 8f, 4f, 4f, paint)
    }

    private fun background(ctx: Context, p: Palette, size: Size): Bitmap {
        val s = scale(ctx, size.width, size.height)
        val w = (size.width * s).roundToInt().coerceAtLeast(2); val h = (size.height * s).roundToInt().coerceAtLeast(2)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // Avant Android 12, le système n'arrondit pas les widgets.
        if (Build.VERSION.SDK_INT < 31) c.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 22 * s, 22 * s, Path.Direction.CW) })
        // Même matière que les cartes de l'app : cuir cousu, carbone, lin… sinon le fond du thème et ses lueurs.
        val f = p.fabric
        val flat = f != null || p.surface != Surface.GLASS
        c.drawColor((if (flat) p.card.copy(alpha = 1f) else p.background).toArgb())
        if (f != null) {
            paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), f.top.toArgb(), f.bottom.toArgb(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            f.texture?.let { t ->
                paint.shader = t.shader(s); paint.alpha = (255 * f.grain).roundToInt().coerceIn(0, 255)
                f.ink?.let { paint.colorFilter = PorterDuffColorFilter(it.toArgb(), PorterDuff.Mode.SRC_IN) }
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                paint.colorFilter = null; paint.alpha = 255
            }
        }
        if (!flat) listOf(Triple(0.1f, 0f, p.blob1), Triple(1f, 0.15f, p.blob2), Triple(0.6f, 1.1f, p.blob3)).forEach { (x, y, color) ->
            val r = maxOf(w, h) * 0.75f
            paint.shader = RadialGradient(x * w, y * h, r, color.copy(alpha = color.alpha * 0.6f).toArgb(), color.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        }
        paint.shader = null
        f?.stitch?.let { thread ->
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.2f * s; paint.color = thread.toArgb()
            paint.pathEffect = DashPathEffect(floatArrayOf(6 * s, 4 * s), 0f)
            c.drawRoundRect(5 * s, 5 * s, w - 5 * s, h - 5 * s, 18 * s, 18 * s, paint)
        }
        return b
    }

    private fun curve(ctx: Context, p: Palette, live: LiveSession, now: Long, wdp: Int, hdp: Int): Bitmap {
        val s = scale(ctx, wdp, hdp)
        val w = (wdp * s).coerceAtLeast(2f); val h = (hdp * s).coerceAtLeast(2f)
        val b = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val from = live.start - 10 * 60_000L
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.6f * s; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val n = 80
        fun x(t: Long) = w * (t - from) / (live.end - from).toFloat()
        val curves = seriesFor(live.shown, p).map { it to CurveMath.samples(it.items, from, live.end, n) }
        // Peu de place : la plus haute courbe occupe la hauteur, sans gonfler une dose vraiment légère.
        val top = curves.maxOfOrNull { (_, v) -> v.max() }?.coerceAtLeast(0.35) ?: 1.0
        curves.forEach { (serie, values) ->
            val color = serie.color
            val path = Path()
            values.forEachIndexed { i, v -> val px = w * i / (n - 1); val py = h - 2 * s - (v / top).toFloat() * (h - 6 * s); if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
            fill.shader = LinearGradient(0f, 0f, 0f, h, color.copy(alpha = 0.35f).toArgb(), color.copy(alpha = 0.03f).toArgb(), Shader.TileMode.CLAMP)
            c.drawPath(Path(path).apply { lineTo(w, h); lineTo(0f, h); close() }, fill)
            line.color = color.toArgb(); c.drawPath(path, line)
        }
        val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.foreground.copy(alpha = 0.75f).toArgb(); strokeWidth = 1.4f * s; pathEffect = DashPathEffect(floatArrayOf(4 * s, 4 * s), 0f) }
        c.drawLine(x(now), 0f, x(now), h, mark)
        return b
    }

    /** Propose au lanceur de poser le widget ; faux si ce lanceur ne sait pas le faire. */
    fun pin(ctx: Context, type: Class<*>): Boolean {
        val manager = AppWidgetManager.getInstance(ctx) ?: return false
        return manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(ComponentName(ctx, type), null, null)
    }
}

/** Tuile « Ajouter une prise » des réglages rapides. */
class AddTile : TileService() {
    override fun onClick() {
        val open = { launch() }
        if (isLocked) unlockAndRun { open() } else open()
    }

    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launch() {
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(Notifier.deepLink(this, "takologs://add", 605))
        else startActivityAndCollapse(Intent(Intent.ACTION_VIEW, Uri.parse("takologs://add"), this, TakoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }
}
