package com.takohelp.takologs.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.BuildConfig
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.norm
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.StatTile
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoScreen
import java.io.File
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun MoreScreen(nav: NavHostController, outer: PaddingValues) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val entries = listOf(
        Triple("📊", tl("Statistiques", "Statistics"), "stats"),
        Triple("💊", tl("Ma pharmacie", "My pharmacy"), "pharmacy"),
        Triple("🌱", tl("Sevrage et objectifs", "Quitting & goals"), "sevrage"),
        Triple("⏳", tl("Tolérance", "Tolerance"), "tolerance"),
        Triple("👥", tl("Sessions à plusieurs", "Shared sessions"), "sharedhub?code="),
        Triple("🏆", tl("Trophées", "Trophies"), "trophies"),
        Triple("📰", tl("Blog : articles RDR", "Blog: harm-reduction articles"), "blog"),
        Triple("🆘", tl("Urgences et ressources", "Emergency & resources"), "resources"),
        Triple("👤", tl("Compte et synchronisation", "Account & sync"), "account"),
        Triple("⚙️", tl("Réglages", "Settings"), "settings"),
    )
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = outer.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionHeader("TakoLogs", tl("Plus", "More")) }
        items(entries) { (e, l, r) ->
            TakoCard(onClick = { nav.navigate(r) }, padding = 14.dp) {
                Row { Text(e, fontSize = 22.sp); Text("  $l", style = MaterialTheme.typography.titleMedium, color = p.foreground) }
            }
        }
        item {
            TakoCard {
                Text(tl("Suivre TakoLogs", "Follow TakoLogs"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("🌐 takologs.com" to "https://www.takologs.com", "📸 Instagram" to "https://www.instagram.com/takologs",
                        "✖️ X" to "https://x.com/TakoLogs", "🎵 TikTok" to "https://www.tiktok.com/@takologs").forEach { (l, u) ->
                        TakoChip(l, false) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                    }
                }
                Text("TakoLogs Android ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = p.secondary)
            }
        }
    }
}

@Composable
fun StatsScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val db by app.journal.db.collectAsState()
    LaunchedEffect(Unit) { app.trophies.event(TrophyEvent.STATS) }
    var periodDays by remember { mutableIntStateOf(90) }
    val now = System.currentTimeMillis()
    val ings: List<Ingestion> = remember(db, periodDays) {
        db.experiences.flatMap { it.ingestions }.filter { periodDays == 0 || now - it.ingestionTime <= periodDays * 86_400_000L }
    }
    val sessions = remember(db, periodDays) { db.experiences.filter { periodDays == 0 || now - it.lastActivity <= periodDays * 86_400_000L } }
    val top = ings.groupBy { norm(it.substanceName) }.values.sortedByDescending { it.size }.take(8)
    val zone = ZoneId.systemDefault()
    val months = (5 downTo 0).map { YearMonth.now().minusMonths(it.toLong()) }
    val perMonth = months.map { ym -> ym to db.experiences.flatMap { it.ingestions }.count { YearMonth.from(Instant.ofEpochMilli(it.ingestionTime).atZone(zone)) == ym } }

    TakoScreen(tl("Statistiques", "Statistics"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30 to tl("30 jours", "30 days"), 90 to tl("3 mois", "3 months"), 365 to tl("1 an", "1 year"), 0 to tl("Tout", "All")).forEach { (d, l) ->
                        TakoChip(l, periodDays == d) { periodDays = d }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(sessions.size.toString(), tl("sessions", "sessions"), Modifier.weight(1f))
                    StatTile(ings.size.toString(), tl("prises", "doses"), Modifier.weight(1f))
                    StatTile(ings.map { it.substanceName.lowercase() }.distinct().size.toString(), tl("substances", "substances"), Modifier.weight(1f))
                }
            }
            item {
                val days = ings.map { Instant.ofEpochMilli(it.ingestionTime).atZone(zone).toLocalDate() }.distinct().size
                val span = if (periodDays == 0) maxOf(1, ((now - (ings.minOfOrNull { it.ingestionTime } ?: now)) / 86_400_000).toInt()) else periodDays
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("$days", tl("jours avec prise", "days with use"), Modifier.weight(1f))
                    StatTile("${maxOf(0, span - days)}", tl("jours sans", "days without"), Modifier.weight(1f), p.good)
                }
            }
            item {
                TakoCard {
                    Text(tl("Prises par mois", "Doses per month"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    val max = (perMonth.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
                    val desc = perMonth.joinToString { "${it.first}: ${it.second}" }
                    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = desc }) {
                        val bw = size.width / (perMonth.size * 1.6f)
                        perMonth.forEachIndexed { i, (_, v) ->
                            val h = size.height * v / max
                            val x = i * size.width / perMonth.size + (size.width / perMonth.size - bw) / 2
                            drawRoundRect(p.accent, Offset(x, size.height - h), Size(bw, h), CornerRadius(8f, 8f))
                        }
                    }
                    Row(Modifier.fillMaxWidth()) {
                        perMonth.forEach { (ym, v) ->
                            Column(Modifier.weight(1f)) {
                                Text(ym.month.getDisplayName(java.time.format.TextStyle.SHORT, L10n.locale), style = MaterialTheme.typography.labelSmall, color = p.secondary)
                                Text("$v", style = MaterialTheme.typography.labelSmall, color = p.foreground)
                            }
                        }
                    }
                }
            }
            item {
                TakoCard {
                    Text(tl("Substances les plus notées", "Most logged substances"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    if (top.isEmpty()) Text(tl("Pas encore de données sur cette période.", "No data for this period yet."), color = p.secondary)
                    val maxN = top.firstOrNull()?.size ?: 1
                    top.forEach { l ->
                        val f = l.first()
                        val total = l.filter { it.doseUnit == f.doseUnit }.mapNotNull { it.dose }.sum()
                        Text("${emojiOf(f)} ${nameOf(f)} · ${l.size} " + tl("prise(s)", "dose(s)") + (if (total > 0) " · ${fmtNumber(total)} ${f.doseUnit} " + tl("au total", "total") else ""),
                            style = MaterialTheme.typography.bodyMedium, color = p.foreground)
                        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                            drawRoundRect(p.secondary.copy(alpha = 0.15f), cornerRadius = CornerRadius(8f, 8f))
                            drawRoundRect(colorOf(f, p), size = Size(size.width * l.size / maxN, size.height), cornerRadius = CornerRadius(8f, 8f))
                        }
                    }
                }
            }
            item {
                TakoCard {
                    Text(tl("Rapport pour un médecin", "Report for a doctor"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
                    Text(tl("Un texte lisible avec tes prises sur la période choisie. Les données saisies sont séparées des estimations. Rien n’est envoyé sans ton action.",
                        "A readable text of your doses over the chosen period. Entered data is kept apart from estimates. Nothing is sent without your action."),
                        style = MaterialTheme.typography.bodySmall, color = p.secondary)
                    TextButton(onClick = {
                        val text = doctorReport(periodDays)
                        val f = File(ctx.cacheDir, "exports").apply { mkdirs() }.let { File(it, "TakoLogs-rapport.txt") }
                        f.writeText(text)
                        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                    }) { Text(tl("Prévisualiser et partager", "Preview and share")) }
                }
            }
        }
    }
}

private fun doctorReport(periodDays: Int): String {
    val app = TakoApp.instance
    val now = System.currentTimeMillis()
    val list = app.journal.experiences.filter { periodDays == 0 || now - it.lastActivity <= periodDays * 86_400_000L }
    return buildString {
        append(tl("RAPPORT TAKOLOGS — usage personnel\n", "TAKOLOGS REPORT — personal use\n"))
        append(tl("Généré le ", "Generated on ") + L10n.dateTime(now) + "\n")
        append(tl("Période : ", "Period: ") + (if (periodDays == 0) tl("tout l’historique", "full history") else tl("$periodDays derniers jours", "last $periodDays days")) + "\n\n")
        append(tl("1. DONNÉES SAISIES PAR LA PERSONNE\n", "1. DATA ENTERED BY THE PERSON\n"))
        list.sortedBy { it.lastActivity }.forEach { e ->
            append("\n• ${L10n.dateTime(e.sortedIngestions.firstOrNull()?.ingestionTime ?: e.experienceDate)} — ${e.title}\n")
            e.sortedIngestions.forEach { append("   ${L10n.time(it.ingestionTime)}  ${it.substanceName}  ${it.dose?.let { d -> fmtNumber(d) } ?: "?"} ${it.doseUnit}  (${it.route})\n") }
            e.timedNotes.forEach { append("   📝 ${L10n.time(it.time)} ${it.text.replace("\n", " ")}\n") }
        }
        append(tl("\n2. CALCULS (à partir des données saisies)\n", "\n2. CALCULATIONS (from entered data)\n"))
        list.flatMap { it.ingestions }.groupBy { it.substanceName.lowercase() to it.doseUnit }.forEach { (k, l) ->
            append("   ${l.first().substanceName}: ${l.size} " + tl("prise(s)", "dose(s)") + ", total ${fmtNumber(l.mapNotNull { it.dose }.sum())} ${k.second}\n")
        }
        append(tl("\n3. ESTIMATIONS\nLes courbes affichées dans l’app sont des estimations théoriques (durées moyennes) et ne figurent pas dans ce rapport comme des mesures.\n",
            "\n3. ESTIMATES\nCurves shown in the app are theoretical estimates (average durations) and are not reported here as measurements.\n"))
    }
}
