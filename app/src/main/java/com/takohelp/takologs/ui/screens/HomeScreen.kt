package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.takohelp.takologs.core.SocialPerson
import com.takohelp.takologs.notify.ContactShortcuts
import com.takohelp.takologs.ui.ContactAvatar
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.R
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Catalog
import com.takohelp.takologs.core.CurveMath
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.fmtElapsed
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.Legend
import com.takohelp.takologs.ui.RiskBanner
import com.takohelp.takologs.ui.RiskKind
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.SessionCurve
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.fadeIn
import kotlinx.coroutines.delay
import org.json.JSONArray

private data class LabAlert(val date: String, val lab: String, val city: String, val expected: String, val found: String, val level: String, val url: String)

@Composable
fun HomeScreen(nav: NavHostController, outer: PaddingValues) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val settings by app.prefs.settings.collectAsState()
    val db by app.journal.db.collectAsState()
    val meds by app.pharmacy.items.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val live = remember(db, now / 30_000) { app.journal.liveSession(now) }
    val recent = remember(db) { app.journal.experiences.take(3) }
    val alerts = remember {
        runCatching {
            val a = JSONArray(ctx.assets.open("alerts.json").bufferedReader().use { it.readText() })
            (0 until a.length()).map { a.getJSONObject(it) }.map {
                LabAlert(it.optString("date"), it.optString("lab"), it.optString("city"), it.optString("expected"), it.optString("found"), it.optString("level"), it.optString("url"))
            }.sortedByDescending { it.date }.take(3)
        }.getOrDefault(emptyList())
    }
    val tips = remember {
        runCatching {
            val a = JSONArray(org.json.JSONObject(ctx.assets.open("rdrTips.json").bufferedReader().use { it.readText() }).getJSONArray("tips").toString())
            (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optString("title") to o.optString("text") } }
        }.getOrDefault(emptyList())
    }
    val hidden = settings.homeHidden
    val friends by app.social.contacts.collectAsState()
    val threads by app.chat.threads.collectAsState()
    val pinned by app.social.pinned.collectAsState()
    val saveFailed by app.journal.saveFailed.collectAsState()
    val chatOn by app.chat.enabled.collectAsState()
    val people = remember(friends, threads, pinned, chatOn) { ContactShortcuts.top(app, 6) }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = outer.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fadeIn(settings.reduceMotion)) {
                Image(painterResource(R.drawable.logo_glyph), null, Modifier.size(44.dp), colorFilter = ColorFilter.tint(p.foreground))
                Column(Modifier.padding(start = 10.dp)) {
                    Text("TakoLogs", style = MaterialTheme.typography.headlineMedium, color = p.foreground)
                    Text(
                        if (settings.name.isNotBlank()) tl("Bonjour ${settings.name}", "Hello ${settings.name}") else L10n.longDate(now).replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodyMedium, color = p.secondary,
                    )
                }
            }
        }

        if (saveFailed) item {
            RiskBanner(RiskKind.DANGER, tl("Journal non enregistré", "Journal not saved"),
                tl("Le téléphone n’a pas pu l’écrire, sans doute faute de place. Libère de l’espace et garde l’app ouverte : elle réessaie toute seule.",
                    "Your phone couldn’t write it, probably because storage is full. Free some space and keep the app open: it retries by itself."))
        }

        // Session en cours, épinglée en haut, mise à jour en temps réel.
        if (live != null) item {
            TakoCard(tint = p.accent, onClick = { nav.navigate("session/${live.experience.id}") }, modifier = Modifier.fadeIn(settings.reduceMotion)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tl("SESSION EN COURS", "CURRENT SESSION"), style = MaterialTheme.typography.labelMedium, color = p.accent)
                        Text(live.experience.title.ifBlank { tl("Session", "Session") }, style = MaterialTheme.typography.titleLarge, color = p.foreground)
                    }
                    Text(fmtElapsed(now - live.start), style = MaterialTheme.typography.headlineSmall, color = p.accent)
                }
                if (live.active.isNotEmpty()) {
                    val series = seriesFor(live.experience, p)
                    SessionCurve(series, live.start - 10 * 60_000, live.end, now, height = 120.dp)
                    Legend(series)
                    live.active.takeLast(4).forEach { a ->
                        val phase = CurveMath.phaseLabel(CurveMath.phase(a.params, (now - a.ingestion.ingestionTime) / 60_000.0))
                        Text("${emojiOf(a.ingestion)} ${nameOf(a.ingestion)} · ${doseText(a.ingestion)} · ${L10n.time(a.ingestion.ingestionTime)} · $phase",
                            style = MaterialTheme.typography.bodySmall, color = p.foreground)
                    }
                    Text(tl("Courbe estimée à partir de durées moyennes : ce n’est pas une mesure de ce qui se passe dans ton corps.",
                        "Curve estimated from average durations: it’s not a measurement of what happens in your body."),
                        style = MaterialTheme.typography.labelSmall, color = p.secondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { nav.navigate("add?exp=${live.experience.id}&slug=") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Default.Add, null); Text(tl(" Prise", " Dose"), maxLines = 1, softWrap = false)
                    }
                    FilledTonalButton(onClick = { nav.navigate("note/${live.experience.id}") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Default.EditNote, null); Text(" Note", maxLines = 1, softWrap = false)
                    }
                    FilledTonalButton(onClick = { nav.navigate("checkin/${live.experience.id}") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Default.Favorite, null); Text(tl(" Point", " Check"), maxLines = 1, softWrap = false)
                    }
                }
            }
            val inter = remember(live.experience) { app.catalog.interactions(live.experience.ingestions.map { it.substanceName }) }
            inter.firstOrNull()?.let { i ->
                Column(Modifier.padding(top = 14.dp)) {
                    RiskBanner(
                        if (i.level == Catalog.Level.DANGEROUS) RiskKind.DANGER else RiskKind.CAUTION,
                        "${i.a} + ${i.b}",
                        i.note + tl(" — Information indicative : l’absence d’alerte ne veut pas dire que le mélange est sûr.", " — Indicative only: no warning doesn’t mean a mix is safe."),
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("➕", tl("Prise", "Dose"), Modifier.weight(1f)) { nav.navigate("add?exp=${live?.experience?.id ?: ""}&slug=") }
                QuickAction("🗂️", tl("Session", "Session"), Modifier.weight(1f)) { nav.navigate("session/${app.journal.newSession().id}") }
                QuickAction("📊", "Stats", Modifier.weight(1f)) { nav.navigate("stats") }
                QuickAction("🆘", tl("Urgence", "Help"), Modifier.weight(1f)) { nav.navigate("resources") }
            }
        }

        if (people.isNotEmpty() && "contacts" !in hidden) item { HomeContacts(nav, people) }

        val nextMed = meds.filter { it.active }.mapNotNull { m -> app.pharmacy.nextDose(m)?.let { m to it } }.minByOrNull { it.second }
        if (nextMed != null && "meds" !in hidden) item {
            TakoCard(onClick = { nav.navigate("pharmacy") }) {
                Text(tl("PROCHAIN MÉDICAMENT", "NEXT MEDICATION"), style = MaterialTheme.typography.labelMedium, color = p.accent)
                Text("${nextMed.first.emoji} ${nextMed.first.name} · ${L10n.time(nextMed.second)}", style = MaterialTheme.typography.titleMedium, color = p.foreground)
                Text(nextMed.first.doseText, style = MaterialTheme.typography.bodySmall, color = p.secondary)
            }
        }

        if (recent.isNotEmpty() && "recent" !in hidden) {
            item { SectionHeader(tl("Journal", "Journal"), tl("Sessions récentes", "Recent sessions")) }
            items(recent, key = { it.id }) { e -> SessionCard(e) { nav.navigate("session/${e.id}") } }
        } else if (recent.isEmpty()) item {
            TakoCard {
                Text(tl("Bienvenue 🐙", "Welcome 🐙"), style = MaterialTheme.typography.titleLarge, color = p.foreground)
                Text(tl("Note ta première prise : TakoLogs trace la courbe estimée, repère les mélanges à risque et garde tout sur ton téléphone.",
                    "Log your first dose: TakoLogs draws the estimated curve, flags risky mixes and keeps everything on your phone."),
                    style = MaterialTheme.typography.bodyMedium, color = p.secondary)
                Button(onClick = { nav.navigate("add?exp=&slug=") }) { Text(tl("Ajouter une prise", "Add a dose")) }
            }
        }

        if (alerts.isNotEmpty() && "alerts" !in hidden) {
            item { SectionHeader(tl("Analyses", "Lab results"), tl("Alertes de laboratoires", "Lab alerts"), tl("Résultats publiés par des services d’analyse. Un résultat concerne un échantillon précis : il ne dit pas ce que contient le tien.", "Results published by drug-checking services. A result is about one sample: it doesn’t tell what yours contains.")) }
            items(alerts) { a ->
                val c = when (a.level) { "high" -> p.danger; "warn" -> p.warn; else -> p.accent }
                TakoCard(tint = c) {
                    Text("${tl("Vendu comme", "Sold as")} ${a.expected} → ${a.found}", style = MaterialTheme.typography.titleSmall, color = p.foreground)
                    Text("${a.lab} · ${a.city} · ${a.date}", style = MaterialTheme.typography.bodySmall, color = p.secondary)
                }
            }
        }

        if (tips.isNotEmpty() && "tips" !in hidden) item {
            val t = tips[((now / 86_400_000) % tips.size).toInt()]
            TakoCard {
                Text(tl("CONSEIL RDR DU JOUR", "HARM REDUCTION TIP"), style = MaterialTheme.typography.labelMedium, color = p.accent)
                Text(t.first, style = MaterialTheme.typography.titleMedium, color = p.foreground)
                Text(t.second, style = MaterialTheme.typography.bodyMedium, color = p.secondary)
            }
        }
    }
}

@Composable
private fun QuickAction(emoji: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    TakoCard(modifier = modifier, onClick = onClick, padding = 10.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, fontSize = 22.sp)
            Text(label, style = MaterialTheme.typography.labelMedium, color = p.foreground, maxLines = 1, softWrap = false)
        }
    }
}

/** Contacts en un geste ; appui long : message, appels, raccourci. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeContacts(nav: NavHostController, people: List<SocialPerson>) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val unread by app.chat.unread.collectAsState()
    var menu by remember { mutableStateOf<String?>(null) }
    var refused by remember { mutableStateOf<String?>(null) }
    val call = rememberCaller { refused = it }
    Notice(refused) { refused = null }
    TakoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Contacts", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = p.accent)
            Text("TakoApp", Modifier.clickable { nav.navigate("chat") }, style = MaterialTheme.typography.labelLarge, color = p.secondary)
        }
        ScrollRow(14) {
            people.forEach { c ->
                Column(Modifier.width(64.dp).combinedClickable(onLongClick = { menu = c.id }, onLongClickLabel = tl("Plus d’options", "More options"), onClick = { nav.navigate("messages/${c.id}") }), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box {
                        ContactAvatar(c, 54.dp)
                        (unread[c.id] ?: 0).let { n ->
                            if (n > 0) Box(Modifier.align(Alignment.TopEnd).clip(CircleShape).background(p.danger).padding(horizontal = 6.dp, vertical = 1.dp)) { Text("${minOf(n, 99)}", style = MaterialTheme.typography.labelSmall, color = Color.White) }
                        }
                        DropdownMenu(menu == c.id, { menu = null }) { ContactMenuItems(nav, c.id, { menu = null }, call) }
                    }
                    Text(c.display, style = MaterialTheme.typography.labelSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
