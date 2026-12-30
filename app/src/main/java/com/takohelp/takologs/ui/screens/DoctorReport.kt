package com.takohelp.takologs.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.norm
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.BarButton
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.TakoPage
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.FormDivider
import com.takohelp.takologs.ui.kit.FormSection
import com.takohelp.takologs.ui.kit.FormToggle
import com.takohelp.takologs.ui.kit.Segmented
import com.takohelp.takologs.ui.kit.sf
import java.io.File
import java.time.Instant
import java.time.ZoneId

// Rapport lisible par un médecin : une page A4 en PDF, créée à la demande et montrée avant partage.
// Données saisies et totaux seulement ; aucune estimation de courbe.

private class ReportRow(val name: String, val count: Int, val days: Int, val total: String, val last: Long)

private fun reportRows(days: Int): List<ReportRow> {
    val app = TakoApp.instance
    val from = System.currentTimeMillis() - days * 86_400_000L
    return app.journal.allIngestions.filter { it.ingestionTime >= from }.groupBy { app.catalog.find(it.substanceName)?.slug ?: norm(it.substanceName) }.values.map { l ->
        val doses = l.mapNotNull { it.dose }
        val total = if (l.map { it.doseUnit.lowercase() }.distinct().size == 1 && doses.size == l.size) "${fmtNumber(doses.sum())} ${l[0].doseUnit}" else "—"
        ReportRow(app.catalog.find(l[0].substanceName)?.displayName ?: l[0].substanceName, l.size, l.map { Instant.ofEpochMilli(it.ingestionTime).atZone(ZoneId.systemDefault()).toLocalDate() }.distinct().size, total, l.maxOf { it.ingestionTime })
    }.sortedByDescending { it.count }
}

/** Dessine la page A4 (595 × 842 points). */
private fun drawReport(c: android.graphics.Canvas, days: Int, meds: Boolean, name: String?) {
    val app = TakoApp.instance
    val rows = reportRows(days)
    var y = 36f
    fun paint(size: Float, bold: Boolean = false, gray: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; color = if (gray) 0xFF6B6B6B.toInt() else 0xFF000000.toInt(); typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
    fun text(s: String, p: TextPaint, x: Float = 36f, width: Float = 523f, gap: Float = 12f, move: Boolean = true): Float {
        val l = StaticLayout.Builder.obtain(s, 0, s.length, p, width.toInt()).build()
        c.save(); c.translate(x, y); l.draw(c); c.restore()
        if (move) y += l.height + gap
        return l.height.toFloat()
    }
    fun rule() { c.drawLine(36f, y, 559f, y, Paint().apply { color = 0xFFCCCCCC.toInt(); strokeWidth = 0.6f }); y += 12f }
    c.drawColor(0xFFFFFFFF.toInt())
    val now = paint(11f); L10n.longDate(System.currentTimeMillis()).let { c.drawText(it, 559f - now.measureText(it), y + 16f, now) }
    text("TakoLogs", paint(20f, true))
    text(tl("Relevé de consommation — $days derniers jours", "Use summary — last $days days"), paint(16f, true))
    if (!name.isNullOrBlank()) text(tl("Patient·e : $name", "Patient: $name"), paint(11f))
    text(tl("Données saisies par la personne dans l’application. « Total » et « jours » sont des calculs à partir de ces saisies. Aucune valeur n’est mesurée.",
        "Data entered by the person in the app. “Total” and “days” are computed from these entries. No value is measured."), paint(9f, gray = true))
    rule()
    val xs = floatArrayOf(36f, 226f, 286f, 346f, 446f); val ws = floatArrayOf(182f, 54f, 54f, 94f, 113f)
    fun line(cells: List<String>, p: TextPaint) { val h = cells.mapIndexed { i, s -> text(s, p, xs[i], ws[i], move = false) }.max(); y += h + 5f }
    line(listOf("Substance", tl("Prises", "Doses"), tl("Jours", "Days"), tl("Total noté", "Logged total"), tl("Dernière", "Last")), paint(10f, true))
    rows.take(22).forEach { line(listOf(it.name, "${it.count}", "${it.days}", it.total, L10n.longDate(it.last)), paint(10f)) }
    y += 7f
    if (rows.isEmpty()) text(tl("Aucune prise notée sur la période.", "No dose logged in this period."), paint(11f))
    if (rows.size > 22) text(tl("+ ${rows.size - 22} autres substances", "+ ${rows.size - 22} more substances"), paint(9f))
    val list = app.pharmacy.items.value.filter { it.active }
    if (meds && list.isNotEmpty()) {
        rule()
        text(tl("Traitements déclarés (Ma pharmacie)", "Declared medication (My pharmacy)"), paint(13f, true))
        list.takeWhile { y < 770f }.forEach { m ->
            val dose = listOfNotNull(m.strength?.let { "${fmtNumber(it)} ${m.strengthUnit}" }, "${fmtNumber(m.perTake)} ${m.form}").joinToString(" · ")
            text("• ${m.name} — $dose" + if (m.times.isEmpty()) "" else " — " + m.times.joinToString(), paint(10f), gap = 5f)
        }
    }
    y = 796f
    text(tl("Document généré à la demande de la personne. Ne remplace pas un avis médical.", "Generated at the person’s request. Does not replace medical advice."), paint(8f, gray = true))
}

private fun sharePdf(ctx: Context, days: Int, meds: Boolean, name: String?) {
    val doc = PdfDocument()
    val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
    drawReport(page.canvas, days, meds, name)
    doc.finishPage(page)
    val f = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, tl("TakoLogs - Rapport médecin.pdf", "TakoLogs - Doctor report.pdf"))
    f.outputStream().use { doc.writeTo(it) }
    doc.close()
    sendFile(ctx, f, "application/pdf")
}

@Composable
fun DoctorReportScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    val spans = listOf(30, 90, 180, 365)
    var span by rememberSaveable { mutableIntStateOf(1) }
    var meds by rememberSaveable { mutableStateOf(true) }
    var showName by rememberSaveable { mutableStateOf(false) }
    val name = remember { app.prefs.settings.value.name }
    LaunchedEffect(Unit) { app.trophies.event(TrophyEvent.REPORT) }
    TakoPage(null, tl("Rapport pour un médecin", "Report for a doctor"), lead = { BarButton(tk("common.close")) { nav.popBackStack() } }) {
        item { Segmented(listOf(tl("30 j", "30 d"), tl("90 j", "90 d"), tl("6 mois", "6 mo"), tl("1 an", "1 yr")), span) { span = it } }
        item {
            FormSection {
                FormToggle(tl("Inclure Ma pharmacie (traitements)", "Include My pharmacy (medication)"), meds) { meds = it }
                FormDivider()
                FormToggle(tl("Afficher mon prénom", "Show my first name"), showName) { showName = it }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(tl("Aperçu", "Preview"), style = t.titleMedium, color = p.foreground)
                val label = tl("Aperçu du rapport", "Report preview")
                Canvas(Modifier.fillMaxWidth().aspectRatio(595f / 842f).shadow(8.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).background(Color.White).semantics { contentDescription = label }) {
                    drawIntoCanvas { c -> val n = c.nativeCanvas; n.save(); n.scale(size.width / 595f, size.width / 595f); drawReport(n, spans[span], meds, name.takeIf { showName }); n.restore() }
                }
                Button({ sharePdf(ctx, spans[span], meds, name.takeIf { showName }) }, Modifier.fillMaxWidth()) { Icon(sf("doc.richtext"), null, Modifier.size(18.dp)); Text(" " + tl("Partager le PDF", "Share the PDF")) }
                Text(tl("Rien n’est envoyé automatiquement : tu choisis à qui tu partages le fichier.", "Nothing is sent automatically: you choose who gets the file."), style = t.labelMedium, color = p.secondary)
            }
        }
    }
}
