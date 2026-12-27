package com.takohelp.takologs.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.takohelp.takologs.TakoActivity
import com.takohelp.takologs.R
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.screens.AccountScreen
import com.takohelp.takologs.ui.screens.AddIngestionScreen
import com.takohelp.takologs.ui.screens.BlogPostScreen
import com.takohelp.takologs.ui.screens.BlogScreen
import com.takohelp.takologs.ui.screens.CallOverlay
import com.takohelp.takologs.ui.screens.ChatInfoScreen
import com.takohelp.takologs.ui.screens.ChatScreen
import com.takohelp.takologs.ui.screens.CheckInScreen
import com.takohelp.takologs.ui.screens.ContactCardScreen
import com.takohelp.takologs.ui.screens.FirstTour
import com.takohelp.takologs.ui.screens.TOUR_VERSION
import com.takohelp.takologs.ui.screens.TourScreen
import com.takohelp.takologs.ui.screens.ContactsScreen
import com.takohelp.takologs.ui.screens.ConversationScreen
import com.takohelp.takologs.ui.screens.CustomSubstanceScreen
import com.takohelp.takologs.ui.screens.HomeScreen
import com.takohelp.takologs.ui.screens.InviteScreen
import com.takohelp.takologs.ui.screens.LogsScreen
import com.takohelp.takologs.ui.screens.MoreScreen
import com.takohelp.takologs.ui.screens.NoteScreen
import com.takohelp.takologs.ui.screens.OnboardingScreen
import com.takohelp.takologs.ui.screens.PharmacyEditScreen
import com.takohelp.takologs.ui.screens.PharmacyScreen
import com.takohelp.takologs.ui.screens.ProfileScreen
import com.takohelp.takologs.ui.screens.ResourcesScreen
import com.takohelp.takologs.ui.screens.SalonComposerScreen
import com.takohelp.takologs.ui.screens.SalonScreen
import com.takohelp.takologs.ui.screens.SendSessionScreen
import com.takohelp.takologs.ui.screens.SessionCardScreen
import com.takohelp.takologs.ui.screens.SessionPickerScreen
import com.takohelp.takologs.ui.screens.SessionScreen
import com.takohelp.takologs.ui.screens.SettingsScreen
import com.takohelp.takologs.ui.screens.SevrageScreen
import com.takohelp.takologs.ui.screens.ShareLiveScreen
import com.takohelp.takologs.ui.screens.SharedHubScreen
import com.takohelp.takologs.ui.screens.SharedSessionScreen
import com.takohelp.takologs.ui.screens.StatsScreen
import com.takohelp.takologs.ui.screens.SubstanceScreen
import com.takohelp.takologs.ui.screens.SubstancesScreen
import com.takohelp.takologs.ui.screens.TakoAppScreen
import com.takohelp.takologs.ui.screens.ToleranceScreen
import com.takohelp.takologs.ui.screens.TrophiesScreen
import com.takohelp.takologs.ui.screens.TrophyCelebration
import com.takohelp.takologs.ui.screens.WallpaperScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Tab(val route: String, val label: () -> String, val icon: @Composable () -> Unit)

@Composable
fun TakoRoot(activity: TakoActivity) {
    val app = TakoApp.instance
    val settings by app.prefs.settings.collectAsState()
    var catalogReady by remember { mutableStateOf(app.catalog.isLoaded) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) { app.ensureCatalog() }
        catalogReady = true
        app.account.validateSession()
    }

    val fantasy = FantasyTheme.find(settings.fantasy)
    TakoTheme(settings.hue, settings.appearance, fantasy) {
        AuroraBackground(settings.reduceMotion, fantasy) {
            when {
                !catalogReady -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.logo_glyph), "TakoLogs", Modifier.size(96.dp).fadeIn(settings.reduceMotion), colorFilter = ColorFilter.tint(LocalPalette.current.foreground))
                }
                !settings.onboarded -> OnboardingScreen(onDone = { activity.askNotificationPermission() })
                // Un lien ou une notification attend la fin de la présentation.
                settings.tour < TOUR_VERSION -> { FirstTour { activity.pendingPage.value = it }; CallOverlay() }
                else -> { MainNav(activity); TrophyCelebration(); CallOverlay() }
            }
        }
    }
}

@Composable
private fun MainNav(activity: TakoActivity) {
    val nav = rememberNavController()
    val p = LocalPalette.current
    val link by activity.pendingLink
    val unread by TakoApp.instance.chat.unread.collectAsState()
    LaunchedEffect(link) {
        val l = link ?: return@LaunchedEffect
        activity.pendingLink.value = null
        handleLink(nav, l)
    }
    val page by activity.pendingPage
    LaunchedEffect(page) {
        val r = page ?: return@LaunchedEffect
        activity.pendingPage.value = null
        nav.navigate(r)
    }
    val tabs = listOf(
        Tab("home", { tl("Accueil", "Home") }) { Icon(Icons.Default.Home, null) },
        Tab("logs", { "Logs" }) { Icon(Icons.Default.ShowChart, null) },
        Tab("substances", { "Substances" }) { Icon(Icons.Default.Science, null) },
        Tab("chat", { "TakoApp" }) {
            BadgedBox({ unread.values.sum().let { if (it > 0) Badge { Text(if (it > 99) "99+" else "$it") } } }) { Icon(Icons.AutoMirrored.Filled.Chat, null) }
        },
        Tab("more", { tl("Plus", "More") }) {
            Icon(painterResource(R.drawable.logo_glyph), null, Modifier.size(26.dp))
        },
    )
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            if (tabs.any { it.route == current }) NavigationBar(containerColor = p.menu ?: p.card.copy(alpha = 0.94f)) {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = current == t.route,
                        onClick = {
                            nav.navigate(t.route) {
                                popUpTo("home") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = t.icon,
                        label = { Text(t.label()) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = p.accent.copy(alpha = 0.2f), selectedIconColor = p.accent),
                    )
                }
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.fillMaxSize()) {
            composable("home") { HomeScreen(nav, pad) }
            composable("logs") { LogsScreen(nav, pad) }
            composable("substances") { SubstancesScreen(nav, pad) }
            composable("chat") { TakoAppScreen(nav, pad) }
            composable("takoai") { TakoScreen("Tako AI", { nav.popBackStack() }) { m -> Box(m) { ChatScreen(nav, PaddingValues()) } } }
            composable("contacts") { ContactsScreen(nav) }
            composable("contact/{id}") { ContactCardScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("profile") { ProfileScreen(nav) }
            composable("messages/{id}") { ConversationScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("chatinfo/{id}") { ChatInfoScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("picksession/{id}") { SessionPickerScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("sessioncard/{id}/{msg}") { SessionCardScreen(nav, it.arguments?.getString("id") ?: "", it.arguments?.getString("msg")?.toLongOrNull() ?: 0) }
            composable("wallpaper?user={user}") { WallpaperScreen(nav, it.arguments?.getString("user")?.ifEmpty { null }) }
            composable("sendsession/{exp}") { SendSessionScreen(nav, it.arguments?.getString("exp") ?: "") }
            composable("sharedhub?code={code}") { SharedHubScreen(nav, it.arguments?.getString("code")) }
            composable("shared/{code}") { SharedSessionScreen(nav, it.arguments?.getString("code") ?: "") }
            composable("salon") { SalonScreen(nav) }
            composable("salonpost") { SalonComposerScreen(nav) }
            composable("invite/{code}") { InviteScreen(nav, it.arguments?.getString("code") ?: "") }
            composable("sharelive/{exp}?code={code}") { ShareLiveScreen(nav, it.arguments?.getString("exp") ?: "", it.arguments?.getString("code")?.ifEmpty { null }) }
            composable("more") { MoreScreen(nav, pad) }
            composable("session/{id}") { SessionScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("add?exp={exp}&slug={slug}") {
                AddIngestionScreen(nav, it.arguments?.getString("exp"), it.arguments?.getString("slug"))
            }
            composable("substance/{slug}") { SubstanceScreen(nav, it.arguments?.getString("slug") ?: "") }
            composable("custom?id={id}&name={name}") { CustomSubstanceScreen(nav, it.arguments?.getString("id"), it.arguments?.getString("name")) }
            composable("note/{exp}?note={note}") { NoteScreen(nav, it.arguments?.getString("exp") ?: "", it.arguments?.getString("note")) }
            composable("checkin/{exp}") { CheckInScreen(nav, it.arguments?.getString("exp") ?: "") }
            composable("trophies") { TrophiesScreen(nav) }
            composable("stats") { StatsScreen(nav) }
            composable("pharmacy") { PharmacyScreen(nav) }
            composable("pharmacy/edit?id={id}") { PharmacyEditScreen(nav, it.arguments?.getString("id")) }
            composable("sevrage") { SevrageScreen(nav) }
            composable("tolerance") { ToleranceScreen(nav) }
            composable("settings") { SettingsScreen(nav) }
            composable("account") { AccountScreen(nav) }
            composable("resources") { ResourcesScreen(nav) }
            composable("tour") { TourScreen({ nav.popBackStack() }) { r -> nav.navigate(r) } }
            composable("blog") { BlogScreen(nav) }
            composable("blog/{slug}") { BlogPostScreen(nav, it.arguments?.getString("slug") ?: "") }
        }
    }
}

/**
 * takologs://add | current | note | checkin | new | stats | pharmacy | session/<id>
 * et, comme sur iPhone : messages?user=<id> | contacts | shared?code=<code> | join?code=<code>
 */
fun handleLink(nav: NavHostController, link: String) {
    val app = TakoApp.instance
    val path = link.removePrefix("takologs://").trim('/')
    val cur = app.journal.recentExperience()
    val query = android.net.Uri.parse(link)
    fun arg(k: String) = runCatching { query.getQueryParameter(k) }.getOrNull()?.takeIf { v -> v.isNotEmpty() && v.all { it.isLetterOrDigit() || it in "-_" } }
    when {
        path.startsWith("messages") -> arg("user")?.let { u -> nav.navigate("chat") { popUpTo("home"); launchSingleTop = true }; if (app.social.person(u) != null) nav.navigate("messages/$u") { launchSingleTop = true } } ?: nav.navigate("chat")
        path == "contacts" || path == "salon" || path == "profile" || path == "takoai" -> nav.navigate(path)
        path.startsWith("shared") -> nav.navigate(arg("code")?.let { "shared/$it" } ?: "sharedhub?code=")
        // Code reçu par lien : proposé, jamais rejoint tout seul.
        path.startsWith("join") -> nav.navigate("sharedhub?code=${arg("code") ?: ""}")
        path == "add" -> nav.navigate("add?exp=${cur?.id ?: ""}&slug=")
        path == "current" -> nav.navigate(cur?.let { "session/${it.id}" } ?: "logs")
        path == "note" -> nav.navigate(cur?.let { "note/${it.id}" } ?: "logs")
        path == "checkin" -> nav.navigate(cur?.let { "checkin/${it.id}" } ?: "logs")
        path == "new" -> nav.navigate("session/${app.journal.newSession().id}")
        path == "stats" -> nav.navigate("stats")
        path == "pharmacy" -> nav.navigate("pharmacy")
        path == "trophies" || path == "settings" || path == "blog" -> nav.navigate(path)
        path.startsWith("blog/") -> nav.navigate("blog/" + path.removePrefix("blog/").filter { it.isLetterOrDigit() || it in "-_" })
        path.startsWith("substance/") -> nav.navigate(path)
        path.startsWith("session/") -> app.journal.experience(path.removePrefix("session/"))?.let { nav.navigate("session/${it.id}") }
    }
}
