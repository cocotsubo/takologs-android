package com.takohelp.takologs.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavHostController
import com.takohelp.takologs.R
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.CurveParams
import com.takohelp.takologs.core.DoseLevel
import com.takohelp.takologs.core.DoseRange
import com.takohelp.takologs.core.Experience
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.Route
import com.takohelp.takologs.core.Substance
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.BarButton
import com.takohelp.takologs.ui.EmptyState
import com.takohelp.takologs.ui.FantasyTheme
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.Palette
import com.takohelp.takologs.ui.ShareDoc
import com.takohelp.takologs.ui.SharePage
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.FilledTonalButton
import com.takohelp.takologs.ui.kit.pageScroll
import com.takohelp.takologs.ui.kit.sf
import com.takohelp.takologs.ui.palette
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Repères d'une échelle de dose, du seuil à la dose lourde. */
internal val DoseRange.marks: List<Pair<DoseLevel, Double>>
    get() = listOf(DoseLevel.THRESHOLD to threshold, DoseLevel.LIGHT to light, DoseLevel.COMMON to common, DoseLevel.STRONG to strong, DoseLevel.HEAVY to heavy)
internal val DoseLevel.text: String get() = tk("dose." + name.lowercase())
internal val DoseLevel.tint get() = androidx.compose.ui.graphics.Color(color)

private fun samples(c: CurveParams) = List(64) { CurveMath.intensity(c, c.total * 1.02 * it / 63) }

// ---------------------------------------------------------------- Fiche substance

private fun SharePage.substance(s: Substance, emoji: String, color: androidx.compose.ui.graphics.Color, compact: Boolean) {
    val step = if (compact) 10f else 14f
    badge(emoji, color.copy(alpha = 0.25f), 60f, 34f)
    val at = y
    val h = fitted(s.displayName, if (pdf) 32f else 28f, 17f, FontWeight.Bold, x = 72f)
    y += h + 2
    y += put(s.displayClass, 13f, p.secondary, x = 72f)
    y = maxOf(y, at + 60f) + step
    text(s.displaySummary, 13f, lines = if (pdf) 8 else if (compact) 3 else 5); gap(step)
    s.doses.firstOrNull()?.let { d ->
        card {
            text(tl("Dosages", "Dosage") + " · " + Route.label(Route.normalize(d.route)), 12f, p.accent, FontWeight.Bold); gap(10f)
            val w = room / 5
            val a = d.marks.mapIndexed { i, (l, _) -> put(l.text, 10f, l.tint, FontWeight.Bold, 1, w * i, w, TextAlign.Center) }.max(); gap(a + 2)
            val b = d.marks.mapIndexed { i, (_, v) -> put(fmtNumber(v), 14f, weight = FontWeight.Bold, lines = 1, x = w * i, w = w, align = TextAlign.Center) }.max(); gap(b + 10)
            text(d.unit, 10f, p.secondary)
        }
        gap(step)
    }
    card {
        text(tl("Durée", "Duration"), 12f, p.accent, FontWeight.Bold); gap(10f)
        curve(samples(s.curve), color, if (pdf) 110f else if (compact) 56f else 80f); gap(10f)
        text("${tl("Montée", "Onset")} ${fmtRange(s.onsetMin)} · Total ${fmtRange(s.totalMin)}", 12f)
    }
    gap(step)
    if (s.interactionsDangerous.isNotEmpty()) {
        card {
            text(tl("Mélanges dangereux", "Dangerous mixes"), 12f, p.danger, FontWeight.Bold); gap(10f)
            text(s.interactionsDangerous.take(if (compact) 4 else 8).joinToString(" · "), 12f)
        }
        gap(step)
    }
    if (pdf && s.displayRisks.isNotEmpty()) card {
        text(tl("Risques", "Risks"), 12f, p.warn, FontWeight.Bold)
        s.displayRisks.take(6).forEach { gap(10f); text("• $it", 12f) }
    }
}

private fun SharePage.substancePage(s: Substance, emoji: String, color: androidx.compose.ui.graphics.Color) {
    val note: SharePage.() -> Unit = { text(SharePage.disclaimer, 10f, p.secondary) }
    val compact = !pdf && heightOf { substance(s, emoji, color, false) } > space(heightOf(note))
    substance(s, emoji, color, compact)
    footer(note)
}

fun substanceDoc(s: Substance, color: androidx.compose.ui.graphics.Color): ShareDoc {
    val emoji = TakoApp.instance.prefs.emoji(s, s.name)
    return ShareDoc(s.displayName, { substancePage(s, emoji, color) }, listOf { substancePage(s, emoji, color) })
}

// ---------------------------------------------------------------- Session

private class ShareLine(val emoji: String, val name: String, val dose: String, val time: String, val color: androidx.compose.ui.graphics.Color)
private class SessionPage(val lines: List<ShareLine>, val notes: String = "", val first: Boolean = true, val label: String? = null)

private class SessionShare(val e: Experience, val p: Palette) {
    private val app = TakoApp.instance
    private val st = app.prefs.settings.value.more
    val date = L10n.longDate(e.sortedIngestions.firstOrNull()?.ingestionTime ?: e.experienceDate)
    val lines = e.sortedIngestions.map { ShareLine(emojiOf(it), nameOf(it), if (st.shareIncludeDoses) "${doseText(it)} · ${Route.label(Route.normalize(it.route))}" else "", L10n.time(it.ingestionTime), colorOf(it, p)) }
    val notes = if (st.shareIncludeNotes) (listOf(e.notes) + e.timedNotes.map { "${L10n.time(it.time)}  ${it.text}" }).filter { it.isNotBlank() }.joinToString("\n") else ""
    val author = if (st.shareIncludeName) app.prefs.settings.value.name.trim() else ""
    val points: List<Double> = if (!st.shareIncludeCurve) emptyList() else curveRange(e)?.let { (a, b) -> CurveMath.samples(app.journal.ingestionItems(e), a, b, 96) }.orEmpty()

    /** Pages A4 : 8 prises sur la première, 15 ensuite, puis les notes. */
    fun pages(): List<SessionPage> {
        val out = mutableListOf(SessionPage(lines.take(8)))
        lines.drop(8).chunked(15).forEach { out += SessionPage(it, first = false) }
        val text = notes.trim()
        if (text.isNotEmpty()) {
            val cap = if (out.size == 1) 8 else 15
            val last = out.last()
            if (text.length <= (cap - last.lines.size) * 110) out[out.size - 1] = SessionPage(last.lines, text, last.first)
            else chunks(text, 2000).forEach { out += SessionPage(emptyList(), it, false) }
        }
        return if (out.size == 1) out else out.mapIndexed { i, x -> SessionPage(x.lines, x.notes, x.first, "${i + 1}/${out.size}") }
    }

    private fun chunks(text: String, size: Int): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        fun flush() { if (cur.isNotEmpty()) { out += cur.toString(); cur.clear() } }
        text.split('\n').forEach { para ->
            if (cur.length + para.length + 1 > size) flush()
            para.split(' ').forEachIndexed { i, w -> if (cur.length + w.length + 1 > size) flush(); if (cur.isNotEmpty()) cur.append(if (i == 0) '\n' else ' '); cur.append(w) }
        }
        flush()
        return out
    }
}

private fun SharePage.session(d: SessionShare, page: SessionPage, maxLines: Int?, noteLines: Int, curve: Float, compact: Boolean) {
    val step = if (pdf) 16f else if (compact) 10f else 14f
    text(d.date.uppercase(L10n.locale) + (page.label?.let { "  ·  $it" } ?: ""), 11f, p.accent, FontWeight.Bold, tracking = 1.2f); gap(step)
    y += fitted(d.e.title.ifBlank { "Session" }, if (!page.first) 20f else if (pdf) 30f else if (compact) 22f else 26f, 15f, FontWeight.Bold, lines = 2); gap(step)
    val stars = d.e.feeling
    if (page.first && stars != null) { text("★".repeat(stars.coerceIn(0, 5)) + "☆".repeat(5 - stars.coerceIn(0, 5)), 17f, p.warn); gap(step) }
    if (page.first && curve > 0 && d.points.isNotEmpty()) { card { curve(d.points, p.accent, curve) }; gap(step) }
    val shown = if (maxLines != null && page.lines.size > maxLines) page.lines.take(maxLines - 1) else page.lines
    if (shown.isNotEmpty()) {
        card {
            shown.forEachIndexed { i, l ->
                if (i > 0) gap(10f)
                val at = y
                badge(l.emoji, l.color.copy(alpha = 0.22f), 34f, 20f)
                val w = room - 44 - 54
                val name = 14f * 1.22f; val dose = if (l.dose.isEmpty()) 0f else 12f * 1.22f + 1
                y = at + (34f - name - dose) / 2
                y += put(l.name, 14f, weight = FontWeight.Bold, lines = 1, x = 44f, w = w) + 1
                if (l.dose.isNotEmpty()) put(l.dose, 12f, p.secondary, lines = 1, x = 44f, w = w)
                y = at + 9f
                put(l.time, 12f, p.secondary, FontWeight.SemiBold, 1, room - 54, 54f, TextAlign.End)
                y = at + 34f
            }
            val hidden = page.lines.size - shown.size
            if (hidden > 0) { gap(10f); text(tl("+ $hidden autre${if (hidden > 1) "s" else ""} prise${if (hidden > 1) "s" else ""} dans TakoLogs", "+ $hidden more in TakoLogs"), 12f, p.accent, FontWeight.Bold) }
        }
        gap(step)
    }
    if (page.notes.isNotEmpty() && noteLines != 0) card { text(page.notes, 13f, lines = noteLines) }
}

private fun SharePage.sessionPage(d: SessionShare, page: SessionPage) {
    val by: (SharePage.() -> Unit)? = if (d.author.isEmpty()) null else ({ text(tl("Journal de ${d.author}", "${d.author}’s journal"), 11f, p.secondary) })
    if (pdf) session(d, page, null, Int.MAX_VALUE, 180f, false)
    else {
        val free = space(by?.let { heightOf(it) } ?: 0f)
        // Du plus complet au plus court : la première version qui tient est gardée.
        val tries = listOf<SharePage.() -> Unit>(
            { session(d, page, 9, 6, 150f, false) }, { session(d, page, 6, 3, 130f, false) }, { session(d, page, 5, 0, 110f, false) },
            { session(d, page, 4, 0, 90f, true) }, { session(d, page, 3, 0, 0f, true) },
        )
        (tries.firstOrNull { heightOf(it) <= free } ?: tries.last())()
    }
    footer(by)
}

fun sessionDoc(e: Experience, p: Palette): ShareDoc {
    val d = SessionShare(e, p)
    return ShareDoc(e.title.ifBlank { "Session" }, { sessionPage(d, SessionPage(d.lines, d.notes)) }, d.pages().map { page -> { sessionPage(d, page) } })
}

// ---------------------------------------------------------------- Fichiers

private fun export(ctx: Context, name: String): File {
    val clean = name.filter { it.isLetterOrDigit() || it in " -_" }.trim().take(40).ifEmpty { tl("partage", "share") }
    return File(File(ctx.cacheDir, "exports").apply { mkdirs() }, "TakoLogs - $clean")
}

/** Ouvre la feuille de partage du téléphone avec un fichier préparé par l'app. */
internal fun sendFile(ctx: Context, f: File, type: String) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("", uri) }, null))
}

internal fun storyImage(doc: ShareDoc, m: TextMeasurer, p: Palette, logo: ImageBitmap): Bitmap =
    Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888).also { SharePage.draw(ComposeCanvas(it.asImageBitmap()), 3f, m, p, logo, false, doc.story) }

internal fun writePdf(doc: ShareDoc, m: TextMeasurer, p: Palette, logo: ImageBitmap, f: File) {
    val pdf = PdfDocument()
    doc.pages.forEachIndexed { i, page ->
        val sheet = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
        // Mesures au quart de point : les lettres gardent leur espacement exact.
        sheet.canvas.scale(0.25f, 0.25f)
        SharePage.draw(ComposeCanvas(sheet.canvas), 4f, m, p, logo, true, page)
        pdf.finishPage(sheet)
    }
    f.outputStream().use { pdf.writeTo(it) }
    pdf.close()
}

/** Feuille « Partager » : aperçu de la story, image 1080 × 1920 et PDF. `kind` vaut « substance » ou « session ». */
@Composable
fun ShareScreen(nav: NavHostController, kind: String, id: String) {
    val app = TakoApp.instance
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val settings by app.prefs.settings.collectAsState()
    val fonts = LocalFontFamilyResolver.current
    val scope = rememberCoroutineScope()
    val logo = ImageBitmap.imageResource(R.drawable.app_icon_main)
    val sheet = if (kind == "session" && settings.more.shareDarkStory) palette(settings, true) else p
    val fiche = if (kind == "substance") app.catalog.substance(id) else null
    val color = fiche?.let { substanceColor(it) }
    val doc = remember(kind, id, sheet, color, settings.more) { if (fiche != null) substanceDoc(fiche, color!!) else app.journal.experience(id)?.let { sessionDoc(it, sheet) } }
    var busy by remember { mutableStateOf(false) }
    fun make(work: suspend () -> Pair<File, String>) {
        if (busy) return
        busy = true
        app.trophies.event(TrophyEvent.EXPORT)
        scope.launch { runCatching { withContext(Dispatchers.Default) { work() } }.onSuccess { (f, type) -> sendFile(ctx, f, type) }; busy = false }
    }
    fun measurer(scale: Float) = TextMeasurer(fonts, Density(scale), LayoutDirection.Ltr)
    TakoScreen(tl("Partager", "Share"), null, lead = { BarButton(tk("common.close")) { nav.popBackStack() } }) { m ->
        Column(m.fillMaxSize().pageScroll().padding(20.dp), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
            if (doc == null) { EmptyState(sf("questionmark.circle"), tl("Rien à partager ici.", "Nothing to share here.")); return@Column }
            val label = tl("Aperçu : ", "Preview: ") + doc.title
            val measure = remember { measurer(3f) }
            Canvas(Modifier.size(202.dp, 359.dp).shadow(14.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).semantics { contentDescription = label }) {
                val c = drawContext.canvas
                c.save(); c.scale(size.width / 1080f, size.width / 1080f)
                SharePage.draw(c, 3f, measure, sheet, logo, false, doc.story)
                c.restore()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button({
                    make { File(export(ctx, doc.title).path + ".jpg").also { f -> storyImage(doc, measurer(3f), sheet, logo).run { f.outputStream().use { compress(Bitmap.CompressFormat.JPEG, 90, it) }; recycle() } } to "image/jpeg" }
                }, Modifier.weight(1f), enabled = !busy) { Icon(sf("rectangle.portrait.on.rectangle.portrait.angled"), null, Modifier.size(18.dp)); Text("  Story (image)", maxLines = 1) }
                FilledTonalButton({ make { File(export(ctx, doc.title).path + ".pdf").also { writePdf(doc, measurer(4f), sheet, logo, it) } to "application/pdf" } }, Modifier.weight(1f), enabled = !busy) {
                    Icon(sf("doc.richtext"), null, Modifier.size(18.dp)); Text("  PDF")
                }
            }
            Text(tl("La story est au format 1080 × 1920, prête pour Instagram ou Messages.", "The story is 1080 × 1920, ready for Instagram or Messages."), style = t.labelMedium, color = p.secondary, textAlign = TextAlign.Center)
        }
    }
}
