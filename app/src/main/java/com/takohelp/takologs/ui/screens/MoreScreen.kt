package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.*
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*

// Onglet « Plus » de l'app iPhone (Features/MoreHub.swift) : compte, Mon TakoLogs, réglages, puis toutes les fonctions en tuiles.

private class Feature(val route: String, val icon: String, val title: String, val info: String)

private fun features(decoy: Boolean): List<Pair<String, List<Feature>>> = listOf(
    tl("Comprendre", "Understand") to listOf(
        Feature("compare", "square.split.2x1.fill", tk("nav.compare"), tl("Mets deux substances côte à côte : durée, dosage, risques et interactions.", "Put two substances side by side: duration, dosage, risks and interactions.")),
        Feature("effects", "wand.and.stars", tk("nav.effects"), tl("Retrouve un effet ressenti et les substances qui le provoquent.", "Look up an effect and the substances that cause it.")),
        Feature("neuro", "brain.head.profile", tk("nav.neuro"), tl("Ce que chaque molécule fait aux neurotransmetteurs, expliqué simplement.", "What each molecule does to neurotransmitters, in plain words.")),
        Feature("harm", "chart.bar.xaxis", tk("nav.harm"), tl("Les dommages pour soi et pour les autres, critère par critère.", "Harm to self and others, criterion by criterion.")),
        Feature("histoire", "clock.arrow.circlepath", tk("nav.histoire"), tl("L’histoire des substances et de leurs usages.", "The history of substances and their uses.")),
        Feature("blog", "newspaper.fill", tk("nav.blog"), tl("Articles et actus de la réduction des risques.", "Harm-reduction articles and news.")),
    ),
    tl("Prendre soin de soi", "Look after yourself") to listOf(
        Feature("sevrage", "leaf.arrow.triangle.circlepath", tl("Sevrage et objectifs", "Quitting & goals"), tl("Fixe un objectif (pause, baisse, arrêt) et suis tes jours gagnés.", "Set a goal (break, cut down, quit) and track the days you win.")),
        Feature("pharmacy", "pills.fill", tl("Ma pharmacie", "My pharmacy"), tl("Tes traitements, rappels de prise et interactions à surveiller.", "Your medication, reminders and interactions to watch.")),
        Feature("tips", "lightbulb.fill", tl("Astuces craving & RdR", "Craving & HR tips"), tl("Des gestes concrets quand l’envie monte ou avant une prise.", "Practical steps when cravings hit or before a dose.")),
        Feature("reduction", "cross.case.fill", tk("nav.reduction"), tl("Les bons réflexes de réduction des risques, substance par substance.", "Harm-reduction basics, substance by substance.")),
        Feature("alerts", "exclamationmark.triangle.fill", tk("nav.alerts"), tl("Produits dangereux et alertes labo signalés récemment.", "Recently reported dangerous products and lab alerts.")),
        Feature("alcool", "wineglass.fill", tk("nav.alcool"), tl("Calcule ton alcoolémie estimée et le temps avant d’être à zéro.", "Estimate your blood alcohol and the time until you’re back to zero.")),
        Feature("purete", "scalemass.fill", tk("nav.purete"), tl("Ajuste une dose selon la pureté réelle de ton produit.", "Adjust a dose to the real purity of your product.")),
        Feature("dudit", "checklist", tk("dudit.kicker"), tl("Un questionnaire validé pour faire le point sur ta consommation.", "A validated questionnaire to check in on your use.")),
    ),
    tl("Ton journal", "Your journal") to (if (decoy) emptyList() else listOf(
        Feature("sharedhub?code=", "person.2.fill", tl("Communauté et partage", "Community & sharing"), tl("Partage une session anonymisée ou suis un·e ami·e en direct.", "Share an anonymised session or follow a friend live.")),
        Feature("contacts", "person.crop.circle.badge.plus", tl("Contacts", "Contacts"), tl("Crée ton pseudo et ajoute les personnes avec qui tu partages tes sessions.", "Create your username and add the people you share sessions with.")),
    )) + listOf(
        Feature("trophies", "trophy.fill", tl("Trophées", "Trophies"), tl("Débloque des trophées en découvrant l’app, en tenant ton journal et en faisant des pauses.", "Unlock trophies by exploring the app, keeping your journal and taking breaks.")),
        Feature("takoday", "play.rectangle.on.rectangle.fill", "TakoDay", tl("Ton résumé en stories : hier, 7 jours, mois, année…", "Your recap as stories: yesterday, 7 days, month, year…")),
        Feature("experiences", "text.book.closed.fill", tk("nav.experiences"), tl("Raconte une expérience et relis celles des autres.", "Write up an experience and read others’.")),
        Feature("notes", "note.text", tk("nav.notes"), tl("Des notes libres, privées, rangées dans ton journal.", "Free, private notes kept in your journal.")),
        Feature("cloud", "folder.fill", "TakoCloud", tl("Tes fichiers, exports et photos, sur le téléphone ou dans le cloud.", "Your files, exports and photos, on your phone or in the cloud.")),
        Feature("inbox", "tray.fill", tk("inbox.title"), tl("Messages de TakoLogs et réponses de la communauté.", "Messages from TakoLogs and community replies.")),
    ),
)

/** Pages ouvertes par les tuiles de l'onglet Plus (un test vérifie qu'elles existent toutes). */
internal fun featureRoutes(): List<String> = features(false).flatMap { (_, l) -> l.map { it.route } } + listOf("feedback", "newsletter", "about", "changelog", "labs", "legal", "settings", "accounthub")

@Composable
fun MoreScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val unread by app.inbox.unread.collectAsState()
    val decoy by app.journal.disguise.collectAsState()
    val developer by app.prefs.developer.collectAsState()
    val groups = features(decoy == Disguise.DECOY)
    // Deux colonnes sur un téléphone, davantage si l'écran est plus large (tuiles de 158 au moins).
    val columns = ((androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 32 + 10) / 168).coerceAtLeast(1)
    TakoPage(null, spacing = 22.dp) {
        item { AccountBlock(nav, unread) }
        item { MyTakoBlock(nav) }
        item { LinkCard("gearshape.fill", tl("Réglages", "Settings"), tl("Confidentialité, notifications, langue, données, sauvegardes", "Privacy, notifications, language, data, backups"), 24) { nav.navigate("settings") } }
        item {
            Group("TakoLogs") {
                SiteCard()
                PageRow("envelope.open.fill", tl("Contact : idée, bug, question", "Contact: idea, bug, question")) { nav.navigate("feedback") }
                PageRow("envelope.badge.fill", "Newsletter") { nav.navigate("newsletter") }
            }
        }
        groups.forEach { (title, list) ->
            item { GroupTitle(title) }
            items(list.chunked(columns)) { row ->
                Row(Modifier.offset(y = (-12).dp).padding(bottom = 0.dp).fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                    row.forEach { f -> Tile(f, if (f.route == "inbox") unread else 0, Modifier.weight(1f).fillMaxHeight()) { nav.navigate(f.route) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        item {
            Group(tk("nav.pages")) {
                PageRow("info.circle.fill", tl("À propos de TakoLogs", "About TakoLogs")) { nav.navigate("about") }
                PageRow("sparkles.rectangle.stack.fill", tk("nav.changelog")) { nav.navigate("changelog") }
                PageRow("testtube.2", tk("nav.labs")) { nav.navigate("labs") }
                PageRow("doc.text.fill", tk("legal.title")) { nav.navigate("legal") }
            }
        }
        if (developer) item { Group(tl("Développeur", "Developer")) { PageRow("hammer.fill", tl("Espace développeur", "Developer space")) { nav.navigate("developer") } } }
        item { CreditsCard() }
    }
}

@Composable
private fun GroupTitle(text: String) = Text(text, Modifier.padding(start = 6.dp).semantics { heading() }, style = MaterialTheme.typography.labelLarge.bold, color = LocalPalette.current.secondary)

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { GroupTitle(title); content() }

@Composable
private fun AccountBlock(nav: NavHostController, unread: Int) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val s by app.prefs.settings.collectAsState()
    val user by app.account.user.collectAsState()
    TakoCard(onClick = { nav.navigate("accounthub") }, radius = 28.dp, padding = 20.dp, spacing = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MyAvatar(84.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tl("Compte", "Account").uppercase(L10n.locale), style = t.labelMedium.bold, color = p.accent)
                Text(s.name.ifEmpty { tl("Bienvenue", "Welcome") }, style = t.headlineMedium.copy(fontSize = 26.sp * (t.headlineMedium.fontSize.value / 30.24f)), color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(user?.email ?: tl("Pas de compte : tout reste sur le téléphone", "No account: everything stays on this phone"), style = t.bodySmall, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(sf("chevron.right"), null, Modifier.size(24.dp), tint = p.secondary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val cloud = user != null && s.autoSync
            Pill(if (cloud) "icloud.fill" else "iphone", if (cloud) "TakoCloud" else tl("Local", "Local"))
            Pill("lock.fill", tl("Chiffré", "Encrypted"))
            if (unread > 0) Pill("tray.fill", "$unread")
        }
    }
}

@Composable
private fun Pill(icon: String, text: String) {
    val p = LocalPalette.current
    Row(Modifier.clip(CircleShape).background(p.accent.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 5.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
        Icon(sf(icon), null, Modifier.size(15.dp), tint = p.accent)
        Text(text, style = MaterialTheme.typography.labelMedium.semi, color = p.accent)
    }
}

@Composable
private fun MyTakoBlock(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val s by app.prefs.settings.collectAsState()
    val won by app.trophies.unlocked.collectAsState()
    var locked by remember { mutableStateOf<FantasyTheme?>(null) }
    TakoCard(radius = 24.dp, spacing = 12.dp) {
        Row(Modifier.glassClickable(scale = 1.01f) { nav.navigate("customize") }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(TakoIcons.Curve, null, Modifier.size(28.dp), tint = p.accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tl("Mon TakoLogs", "My TakoLogs"), style = t.titleMedium, color = p.foreground)
                Text(tl("Thème, icône, couleurs, fond, fiches animées", "Theme, icon, colours, wallpaper, animated cards"), style = t.labelMedium, color = p.secondary)
            }
            Icon(sf("chevron.right"), null, Modifier.size(20.dp), tint = p.secondary)
        }
        LazyRow(Modifier.bleed(16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(FantasyTheme.entries, key = { it.id }) { f ->
                val on = s.fantasy == f.id
                val open = remember(won) { f.unlocked() } || on
                val label = f.label + if (open) "" else tl(", verrouillé", ", locked")
                Row(
                    Modifier.glassClickable { if (open) app.pickTheme(f.id) else locked = f }.clip(CircleShape).background(f.tint.copy(alpha = if (on) 0.35f else 0.12f))
                        .then(if (on) Modifier.border(2.dp, f.tint, CircleShape) else Modifier).padding(horizontal = 12.dp, vertical = 8.dp).semantics { contentDescription = label },
                    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                ) {
                    Text(f.emoji, style = t.bodyLarge)
                    if (!open) Icon(sf("lock.fill"), null, Modifier.size(12.dp), tint = p.foreground)
                    Text(f.label, style = t.labelMedium.semi, color = p.foreground, maxLines = 1)
                }
            }
        }
    }
    locked?.let { f -> ThemeUnlockSheet(f, { locked = null }) { locked = null; nav.navigate("trophies") } }
}

/** Ligne d'une page (À propos, nouveautés, laboratoires…). */
@Composable
private fun PageRow(icon: String, title: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    TakoCard(onClick = onClick, radius = 20.dp, padding = 0.dp) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.width(28.dp), Alignment.Center) { Icon(sf(icon), null, Modifier.size(22.dp), tint = p.accent) }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.semi, color = p.foreground)
            Icon(sf("chevron.right"), null, Modifier.size(18.dp), tint = p.secondary)
        }
    }
}

@Composable
private fun Tile(f: Feature, badge: Int, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    TakoCard(modifier, onClick = onClick, radius = 20.dp, padding = 14.dp, spacing = 8.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).background(p.accent.copy(alpha = 0.14f), CircleShape), Alignment.Center) { Icon(sf(f.icon), null, Modifier.size(22.dp), tint = p.accent) }
            Spacer(Modifier.weight(1f))
            if (badge > 0) Text("$badge", Modifier.padding(end = 6.dp).background(p.accent, CircleShape).padding(horizontal = 8.dp, vertical = 3.dp), style = t.labelMedium.bold, color = Color.White)
            Icon(sf("arrow.up.right"), null, Modifier.size(14.dp), tint = p.secondary)
        }
        Text(f.title, style = t.titleSmall, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(f.info, style = t.labelMedium, color = p.secondary, minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SiteCard() {
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val ctx = LocalContext.current
    TakoCard(radius = 24.dp, spacing = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(sf("globe"), null, Modifier.size(26.dp), tint = p.accent)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("takologs.com", style = t.titleMedium, color = p.foreground)
                Text(tl("Le site complet : blog, alertes, encyclopédie, communauté.", "The full site: blog, alerts, encyclopedia, community."), style = t.labelMedium, color = p.secondary)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple(tl("Ouvrir le site", "Open the site"), "safari.fill", ""), Triple("Blog", "newspaper.fill", "#/blog"), Triple(tl("Alertes", "Alerts"), "exclamationmark.triangle.fill", "#/alerts")).forEach { (l, i, path) ->
                Row(
                    Modifier.weight(if (path.isEmpty()) 1.35f else 1f).glassClickable { openLink(ctx, "https://www.takologs.com/$path") }.clip(CircleShape).background(p.accent.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 8.dp),
                    Arrangement.Center, Alignment.CenterVertically,
                ) {
                    Icon(sf(i), null, Modifier.padding(end = 5.dp).size(15.dp), tint = p.accent)
                    Text(l, style = t.labelMedium.bold, color = p.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
