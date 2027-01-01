package com.takohelp.takologs.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Content
import com.takohelp.takologs.core.HomeLayout
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.LiveConfig
import com.takohelp.takologs.core.SocialPerson
import com.takohelp.takologs.core.Tips
import com.takohelp.takologs.core.fmtNumber
import com.takohelp.takologs.core.norm
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.notify.ContactShortcuts
import com.takohelp.takologs.ui.ContactAvatar
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.LocalReduceMotion
import com.takohelp.takologs.ui.MyAvatar
import com.takohelp.takologs.ui.RiskBanner
import com.takohelp.takologs.ui.RiskKind
import com.takohelp.takologs.ui.StatTile
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoGlyph
import com.takohelp.takologs.ui.TakoIcons
import com.takohelp.takologs.ui.TakoLogo
import com.takohelp.takologs.ui.partyTrigger
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.bold
import com.takohelp.takologs.ui.cardSurface
import com.takohelp.takologs.ui.fadeIn
import com.takohelp.takologs.ui.glassClickable
import com.takohelp.takologs.ui.kit.Button
import com.takohelp.takologs.ui.kit.DropdownMenu
import com.takohelp.takologs.ui.kit.EdgeRow
import com.takohelp.takologs.ui.kit.FilledTonalButton
import com.takohelp.takologs.ui.kit.GlassField
import com.takohelp.takologs.ui.kit.LazyColumn
import com.takohelp.takologs.ui.kit.sf
import com.takohelp.takologs.ui.semi
import java.time.LocalDate
import java.time.LocalTime

/** Ouvre une page web, une carte ou un appel dans l'app du téléphone. */
fun openLink(ctx: Context, url: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

/** « Bonjour Sam », selon l'heure. */
fun greeting(name: String, hour: Int = LocalTime.now().hour): String {
    val base = when (hour) {
        in 5..11 -> tl("Bonjour", "Good morning")
        in 12..17 -> tl("Salut", "Hello")
        in 18..22 -> tl("Bonsoir", "Good evening")
        else -> tl("Bonne nuit", "Hey")
    }
    return if (name.isBlank()) base else "$base $name"
}

/** Accueil : même ordre et mêmes blocs que l'app iPhone. */
@Composable
fun HomeScreen(nav: NavHostController, outer: PaddingValues) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val s by app.prefs.settings.collectAsState()
    val db by app.journal.db.collectAsState()
    val now by rememberNow(15_000)
    val live = remember(db, now) { app.journal.liveSession(now)?.takeIf { it.active.isNotEmpty() } }
    val saveFailed by app.journal.saveFailed.collectAsState()
    val blocks = remember(s.homeOrder, s.homeHidden) { HomeLayout.order(s.homeOrder).filter { it !in s.homeHidden } }
    var query by rememberSaveable { mutableStateOf("") }
    val hits = remember(query) { if (query.isBlank()) emptyList() else app.catalog.search(query, limit = 6) }
    fun ask() { val q = query.trim(); if (q.isNotEmpty()) { app.assistant.draft.value = q; query = ""; nav.navigate("takoai") } }
    fun add(slug: String = "") = nav.navigate("add?exp=${live?.experience?.id ?: ""}&slug=$slug")
    fun open() { live?.let { nav.navigate("session/${it.experience.id}") } }
    fun note() { live?.let { nav.navigate("note/${it.experience.id}") } }

    TakoScreen("TakoLogs", null, bar = false, header = if (live != null && s.pinLive) ({
        Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 6.dp)) { PinnedLiveSession(live, now, { add() }, ::note, ::open) }
    }) else null) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item(key = "top") {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                    TakoLogo(64.dp, Modifier.padding(top = 6.dp).partyTrigger(), vertical = true)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MyAvatar(34.dp)
                        Text(greeting(s.name), style = t.titleLarge, color = p.secondary)
                    }
                    GlassField(query, { query = it }, tk("home.searchPh"), icon = TakoIcons.Sparkles, tint = p.accent.copy(alpha = 0.12f), onSubmit = ::ask)
                    LiveBanner()
                }
            }
            if (saveFailed) item(key = "disk") {
                RiskBanner(RiskKind.DANGER, tl("Journal non enregistré", "Journal not saved"),
                    tl("Le téléphone n’a pas pu l’écrire, sans doute faute de place. Libère de l’espace et garde l’app ouverte : elle réessaie toute seule.",
                        "Your phone couldn’t write it, probably because storage is full. Free some space and keep the app open: it retries by itself."))
            }
            if (query.isNotBlank()) {
                item(key = "ask") {
                    Button(::ask, Modifier.fillMaxWidth()) {
                        Icon(TakoIcons.Sparkles, null, Modifier.size(19.dp))
                        Text(tl("Demander à TakoAI : « $query »", "Ask TakoAI: “$query”"), Modifier.weight(1f).padding(start = 8.dp), style = t.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                items(hits, key = { it.slug }) { h -> SubstanceRow(h) { nav.navigate("substance/${h.slug}") } }
            } else {
                if (live == null) item(key = "live") { Box(Modifier.appear(0)) { NoLiveSession(app.journal.experiences.firstOrNull()?.title) { add() } } }
                else if (!s.pinLive) item(key = "live") { LiveSessionCard(live, now, Modifier.appear(0), { add() }, ::note, ::open) }
                blocks.forEachIndexed { i, key ->
                    item(key = key) { Box(Modifier.appear(i + 1)) { HomeBlock(key, nav, ::add) } }
                }
                item(key = "customize") {
                    FilledTonalButton({ nav.navigate("homelayout") }, Modifier.fillMaxWidth()) {
                        Icon(sf("arrow.up.arrow.down.square"), null, Modifier.size(20.dp)); Text(" " + tl("Déplacer et masquer les blocs", "Move and hide blocks"))
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.appear(i: Int) = fadeIn(LocalReduceMotion.current, minOf(i, 3) * 45)

@Composable
private fun HomeBlock(key: String, nav: NavHostController, add: (String) -> Unit) = when (key) {
    "quick" -> QuickActions(nav, add)
    "contacts" -> HomeContacts(nav)
    "care" -> CareBlock(nav)
    "stats" -> StatsBlock()
    "alerts" -> AlertsBlock(nav)
    "blog" -> BlogBlock(nav)
    "tools" -> ToolsBlock(nav)
    "news" -> NewsBlock(nav)
    "reports" -> ReportsBlock(nav)
    "nearby" -> NearbyBlock()
    else -> CreditsCard()
}

@Composable
private fun BlockTitle(text: String, more: String? = null, onMore: () -> Unit = {}) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = p.foreground)
        if (more != null) Text(more, Modifier.glassClickable(onClick = onMore).padding(vertical = 4.dp), style = MaterialTheme.typography.labelMedium.bold, color = p.accent)
    }
}

/** Annonce de l'équipe (même fichier que l'app iPhone), refermable. */
@Composable
private fun LiveBanner() {
    val app = TakoApp.instance
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val c by LiveConfig.state.collectAsState()
    val dismissed by app.prefs.dismissedBanner.collectAsState()
    LaunchedEffect(Unit) { LiveConfig.refresh() }
    val cfg = c ?: return
    @Composable fun row(icon: ImageVector, text: String, color: Color, link: String?, close: (() -> Unit)?) = Row(
        Modifier.fillMaxWidth().then(if (link != null) Modifier.glassClickable { openLink(ctx, link) } else Modifier)
            .then(if (p.fabric != null) Modifier.cardSurface(p, 18.dp, color.copy(alpha = 0.10f)) else Modifier.clip(RoundedCornerShape(18.dp)).background(color.copy(alpha = 0.14f))).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = color)
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.semi, color = p.foreground)
        if (link != null) Icon(sf("arrow.up.right"), null, Modifier.size(15.dp), tint = p.secondary)
        if (close != null) Icon(sf("xmark"), tl("Masquer", "Hide"), Modifier.glassClickable(onClick = close).size(17.dp), tint = p.secondary)
    }
    cfg.maintenance?.let { row(sf("wrench.and.screwdriver.fill"), it, p.warn, null, null) }
    if (cfg.needsUpdate) row(sf("arrow.down.app.fill"), tl("Une nouvelle version de TakoLogs est disponible.", "A new version of TakoLogs is available."), p.accent, "https://www.takologs.com/app/", null)
    cfg.banner?.takeIf { it != dismissed }?.let { row(sf(if (cfg.alert) "exclamationmark.triangle.fill" else "megaphone.fill"), it, if (cfg.alert) p.danger else p.accent, cfg.link) { app.prefs.dismissBanner(it) } }
}

// ---------------------------------------------------------------- Actions rapides

@Composable
private fun QuickActions(nav: NavHostController, add: (String) -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val favorites by app.prefs.favorites.collectAsState()
    val db by app.journal.db.collectAsState()
    // Favoris, sinon les substances les plus notées.
    val frequent = remember(favorites, db) {
        favorites.mapNotNull { app.catalog.substance(it) }.ifEmpty {
            db.experiences.flatMap { it.ingestions }.groupingBy { norm(it.substanceName) }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { app.catalog.find(it.key) }.distinct()
        }.take(6)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BlockTitle(tl("Actions rapides", "Quick actions"))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable fun tile(label: String, icon: ImageVector?, onClick: () -> Unit) = Column(
                Modifier.weight(1f).glassClickable(scale = 1.05f, onClick = onClick).cardSurface(p, 20.dp).padding(vertical = 14.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
            ) {
                Box(Modifier.height(26.dp), Alignment.Center) { if (icon == null) TakoGlyph(26.dp, color = p.accent) else Icon(icon, null, Modifier.size(23.dp), tint = p.accent) }
                Text(label, style = t.labelMedium.bold, color = p.foreground, maxLines = 1, softWrap = false)
            }
            tile(tl("Ajouter", "Add"), null) { add("") }
            tile("TakoAI", TakoIcons.Sparkles) { nav.navigate("takoai") }
            tile("Journal", TakoIcons.Book) { nav.navigate("logs") { popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true } }
            tile(tl("Comparer", "Compare"), TakoIcons.Scales) { nav.navigate("compare") }
        }
        QuickButtonsRow(nav)
        if (frequent.isNotEmpty()) EdgeRow(spacing = 8.dp) {
            frequent.forEach { f -> TakoChip("${app.prefs.emoji(f, f.name)} ${app.prefs.displayName(f.name, f)}", color = substanceColor(f), icon = sf("plus")) { add(f.slug) } }
        }
    }
}

// ---------------------------------------------------------------- Contacts, soins, chiffres

/** Contacts en un geste ; appui long : message, appels, épingle. */
@Composable
private fun HomeContacts(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val friends by app.social.contacts.collectAsState()
    val threads by app.chat.threads.collectAsState()
    val pinned by app.social.pinned.collectAsState()
    val chatOn by app.chat.enabled.collectAsState()
    val unread by app.chat.unread.collectAsState()
    val people: List<SocialPerson> = remember(friends, threads, pinned, chatOn) { ContactShortcuts.top(app, 6) }
    var menu by remember { mutableStateOf<String?>(null) }
    var refused by remember { mutableStateOf<String?>(null) }
    val call = rememberCaller { refused = it }
    Notice(refused) { refused = null }
    if (people.isEmpty()) return
    TakoCard(radius = 22.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(sf("bubble.left.and.text.bubble.right.fill"), null, Modifier.size(20.dp), tint = p.accent)
            Text("Contacts", Modifier.weight(1f), style = t.titleMedium, color = p.accent)
            Text("TakoApp", Modifier.glassClickable { nav.navigate("chat") }.padding(vertical = 4.dp), style = t.labelMedium.bold, color = p.secondary)
        }
        EdgeRow(spacing = 14.dp) {
            people.forEach { c ->
                Column(Modifier.width(64.dp).glassClickable(scale = 1.05f, onLongClick = { menu = c.id }) { nav.navigate("messages/${Uri.encode(c.id)}") }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    Box {
                        ContactAvatar(c, 54.dp)
                        val n = unread[c.id] ?: 0
                        if (n > 0) Text("${minOf(n, 99)}", Modifier.align(Alignment.TopEnd).offset(4.dp, (-2).dp).clip(CircleShape).background(Color(0xFFE5352B)).padding(horizontal = 6.dp, vertical = 1.dp), style = t.labelSmall.bold, color = Color.White)
                        else if (c.id in pinned) Box(Modifier.align(Alignment.TopEnd).offset(3.dp, (-2).dp).clip(CircleShape).background(p.accent).padding(4.dp)) { Icon(sf("pin.fill"), null, Modifier.size(10.dp), tint = Color.White) }
                        DropdownMenu(menu == c.id, { menu = null }) { ContactMenuItems(nav, c.id, { menu = null }, call) }
                    }
                    Text(c.display, style = t.labelSmall.semi, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Astuce du jour, et prochaine prise de Ma pharmacie. */
@Composable
private fun CareBlock(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val meds by app.pharmacy.items.collectAsState()
    val next = remember(meds) { meds.filter { it.active }.mapNotNull { m -> app.pharmacy.nextDose(m)?.let { m to it } }.minByOrNull { it.second } }
    val tip = remember { Tips.ofTheDay() }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        @Composable fun tile(title: String, route: String, content: @Composable () -> Unit) = Column(
            Modifier.weight(1f).glassClickable { nav.navigate(route) }.cardSurface(p, 22.dp).heightIn(min = 130.dp).padding(14.dp), Arrangement.spacedBy(6.dp),
        ) { Text(title, style = t.labelSmall.copy(fontWeight = FontWeight.ExtraBold), color = p.accent); content() }
        tile(tl("ASTUCE", "TIP"), "tips") {
            Text("${tip.emoji} ${tip.title}", style = t.titleSmall, color = p.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(tip.body, style = t.labelMedium, color = p.secondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        tile(tl("MA PHARMACIE", "MY PHARMACY"), "pharmacy") {
            if (next != null) {
                Text("${next.first.emoji} ${next.first.name}", style = t.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tl("Prochaine prise ", "Next dose ") + L10n.time(next.second), style = t.labelMedium, color = p.secondary)
                Text(tl("Stock : ", "Stock: ") + fmtNumber(next.first.stock), style = t.labelMedium.semi, color = if (next.first.isLow) p.danger else p.secondary)
            } else {
                Text(tl("Ajoute tes traitements et suis tes prises.", "Add your medication and track your doses."), style = t.labelMedium, color = p.secondary)
                Icon(sf("pills.fill"), null, Modifier.size(26.dp), tint = p.accent)
            }
        }
    }
}

@Composable
private fun StatsBlock() {
    val app = TakoApp.instance
    val db by app.journal.db.collectAsState()
    val from = System.currentTimeMillis() - 30 * 86_400_000L
    val days = remember(db) { db.experiences.flatMap { it.ingestions }.filter { it.ingestionTime >= from }.map { L10n.shortDate(it.ingestionTime) }.distinct().size }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile("${db.experiences.size}", "sessions", Modifier.weight(1f), icon = TakoIcons.Book)
        StatTile("$days", tl("jours actifs / 30 j", "active days / 30 d"), Modifier.weight(1f), icon = sf("calendar"))
        StatTile("${app.catalog.substances.size}", tl("fiches", "entries"), Modifier.weight(1f), icon = TakoIcons.Flask)
    }
}

// ---------------------------------------------------------------- Contenus

@Composable
private fun AlertsBlock(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BlockTitle(tk("home.cardsAlerts"), tk("home.cardsAlertsMore")) { nav.navigate("alerts") }
        EdgeRow {
            Content.alerts.take(5).forEach { a ->
                val c = when (a.level) { "critical", "high" -> p.danger; "warn" -> p.warn; else -> p.accent }
                Column(Modifier.glassClickable { nav.navigate("alerts") }.cardSurface(p, 22.dp, c.copy(alpha = 0.14f)).padding(14.dp).size(220.dp, 120.dp), Arrangement.spacedBy(6.dp)) {
                    Text(L10n.shortDate(a.time), style = t.labelSmall.bold, color = c)
                    Text("${a.expected} → ${a.found}", style = t.titleSmall, color = p.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(a.summary, style = t.labelMedium, color = p.secondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun BlogBlock(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val posts by app.blog.posts.collectAsState()
    LaunchedEffect(Unit) { app.blog.refresh() }
    if (posts.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BlockTitle(tk("home.blogHome"), tk("home.blogAll")) { nav.navigate("blog") }
        EdgeRow(spacing = 12.dp, alignment = Alignment.Top) {
            posts.take(6).forEach { post ->
                Column(Modifier.width(250.dp).glassClickable { nav.navigate("blog/${post.slug}") }.cardSurface(p, 24.dp)) {
                    BlogCover(post, 130.dp)
                    Column(Modifier.padding(12.dp), Arrangement.spacedBy(4.dp)) {
                        post.tag?.let { Text(it.uppercase(L10n.locale), style = t.labelSmall.copy(fontWeight = FontWeight.ExtraBold), color = p.accent) }
                        Text(post.title, style = t.titleMedium, color = p.foreground, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${post.minutes} min", style = t.labelMedium, color = p.secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolsBlock(nav: NavHostController) {
    val p = LocalPalette.current
    val items = listOf(
        Triple("reduction", "nav.reduction", "cross.case.fill"), Triple("alcool", "nav.alcool", "wineglass.fill"), Triple("purete", "nav.purete", "scalemass.fill"),
        Triple("dudit", "dudit.kicker", "checklist"), Triple("effects", "nav.effects", "wand.and.stars"), Triple("harm", "nav.harm", "chart.bar.xaxis"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BlockTitle(tl("Outils", "Tools"))
        items.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (route, key, icon) ->
                    Row(
                        Modifier.weight(1f).glassClickable { nav.navigate(route) }.cardSurface(p, 20.dp).heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                    ) {
                        Icon(sf(icon), null, Modifier.size(22.dp), tint = p.accent)
                        Text(tk(key), style = MaterialTheme.typography.labelLarge.bold, color = p.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsBlock(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val hist = remember { Content.histoire.takeIf { it.isNotEmpty() }?.let { it[LocalDate.now().dayOfYear % it.size] } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BlockTitle(tl("Actus", "News"))
        Content.changelog.firstOrNull()?.let { c ->
            TakoCard(onClick = { nav.navigate("changelog") }, padding = 14.dp, spacing = 6.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("v${c.v}", Modifier.weight(1f), style = t.labelMedium.copy(fontWeight = FontWeight.ExtraBold), color = p.accent)
                    Text(c.date, style = t.labelSmall, color = p.secondary)
                }
                Text(c.title, style = t.titleMedium, color = p.foreground)
                c.news.ifEmpty { c.items }.take(4).forEach { Text("• $it", style = t.labelMedium, color = p.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        }
        if (hist != null) TakoCard(onClick = { nav.navigate("histoire/${hist.slug}") }, padding = 14.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(hist.emoji ?: "📜", fontSize = 32.sp)
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    Text(tl("Histoire du jour", "Today in history"), style = t.labelSmall.copy(fontWeight = FontWeight.ExtraBold), color = p.accent)
                    Text(hist.name, style = t.titleMedium, color = p.foreground)
                    Text(hist.lead, style = t.labelMedium, color = p.secondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ReportsBlock(nav: NavHostController) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    if (Content.latestReports.isEmpty()) return
    TakoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(sf("text.book.closed.fill"), null, Modifier.size(20.dp), tint = p.foreground)
            Text(tl("Récits d’expériences", "Experience reports"), Modifier.weight(1f), style = t.titleMedium, color = p.foreground)
            Text(tl("Tout voir", "See all"), Modifier.glassClickable { nav.navigate("experiences") }, style = t.labelLarge.bold, color = p.accent)
        }
        Content.latestReports.forEach { r ->
            Column(Modifier.fillMaxWidth().glassClickable(scale = 1f) { nav.navigate("experiences") }, Arrangement.spacedBy(3.dp)) {
                Text(r.title, style = t.bodyMedium.semi, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${r.substance} · ${r.source}${r.year?.let { " · $it" } ?: ""}", style = t.labelMedium, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(tl("Récits publics : chaque source et son année sont indiquées. Une expérience ne prédit pas la tienne.", "Public reports: each source and year is shown. Someone else’s experience doesn’t predict yours."), style = t.labelSmall, color = p.secondary)
    }
}

@Composable
private fun NearbyBlock() {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    TakoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(sf("mappin.and.ellipse"), null, Modifier.size(20.dp), tint = p.foreground)
            Text(tl("Analyser un produit, parler à quelqu’un", "Get a product tested, talk to someone"), style = t.titleMedium, color = p.foreground)
        }
        Text(tl("Les CAARUD et CSAPA proposent écoute, matériel et parfois l’analyse de produits. Vérifie leurs services avant de te déplacer.", "CAARUD and CSAPA services offer support, supplies and sometimes drug checking. Check their services before going."), style = t.bodySmall, color = p.secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("CAARUD", "CSAPA").forEach { q ->
                FilledTonalButton({ openLink(ctx, "geo:0,0?q=$q") }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Icon(sf("map"), null, Modifier.size(17.dp)); Text(" " + tl("$q proches", "Nearby $q"), style = t.labelLarge.bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
fun CreditsCard() {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    TakoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.takohelp.takologs.R.drawable.app_icon_main), null, Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)))
            Text(tl("Fait en Europe avec amour de la RDR par Takotsubo", "Made in Europe with love for harm reduction by Takotsubo"), style = t.titleMedium, color = p.foreground)
        }
        Text(tl("TakoLogs est un outil libre de réduction des risques, pensé par et pour la communauté psychonaute.", "TakoLogs is a free harm reduction tool, made by and for the psychonaut community."), style = t.bodySmall, color = p.secondary)
        FilledTonalButton({ openLink(ctx, "https://github.com/cocotsubo/takohelp") }, Modifier.fillMaxWidth()) {
            Icon(sf("chevron.left.forwardslash.chevron.right"), null, Modifier.size(18.dp)); Text(" " + tl("Voir le projet sur GitHub", "View the project on GitHub"), style = t.labelLarge.bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Instagram" to "https://www.instagram.com/takologs", "X" to "https://x.com/TakoLogs", "TikTok" to "https://www.tiktok.com/@takologs").forEach { (name, url) ->
                FilledTonalButton({ openLink(ctx, url) }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) { Text(name, style = t.labelMedium.bold, textAlign = TextAlign.Center, maxLines = 1) }
            }
        }
    }
}
