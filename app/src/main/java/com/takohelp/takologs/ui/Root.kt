package com.takohelp.takologs.ui

import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import com.takohelp.takologs.core.Disguise
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.ui.kit.LocalCovered
import com.takohelp.takologs.ui.screens.*
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.takohelp.takologs.TakoActivity
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.tk
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.kit.onAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Onglets, dans l'ordre de l'app iPhone. */
private val TABS = listOf("home", "substances", "logs", "chat", "more")
/** Pages en plein écran, sans barre d'onglets (comme sur iPhone : discussions, Salon). */
private val BARE = listOf("messages/", "takoai", "salon", "tour")
/** Pages présentées comme une feuille : elles montent du bas et cachent la barre d'onglets. */
private val SHEETS = listOf("add?", "vape", "combo", "custom?", "pharmacy/edit", "sendsession/", "picksession/", "sessioncard/", "wallpaper", "invite/", "sharelive/", "checkin/", "note/", "sessionreport/", "salonpost", "chatinfo/", "profile", "contact/", "homelayout", "quickbutton", "pick", "surf", "report", "takoday/", "substylesheet/", "share/")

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

    val locked by app.lock.locked.collectAsState()
    val disguise by app.journal.disguise.collectAsState()
    // La discussion avec TakoAI parle du vrai journal : elle ne survit pas au passage au leurre.
    LaunchedEffect(disguise) { if (disguise == Disguise.DECOY) aiHistory.clear() }

    val quality = remember(settings.glass) { glassQuality(activity, settings.glass) }
    TakoTheme(settings) {
        // « Supprimer les animations » du téléphone compte autant que le réglage de l'app.
        val still = settings.reduceMotion || remember { Settings.Global.getFloat(activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
        CompositionLocalProvider(LocalReduceMotion provides still, LocalHapticFeedback provides if (settings.more.haptics) LocalHapticFeedback.current else Quiet) {
            // Cartes et barres opaques (cuir, carbone) : rien ne regarde le fond, inutile de le flouter à chaque image.
            GlassHost(if (LocalPalette.current.fabric?.cards == true) GlassQuality.PAINTED else quality, { GlassBackground(settings, still, lite = settings.glass == "on") }) {
                when {
                    !catalogReady -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { TakoLogo(76.dp, Modifier.fadeIn(still), vertical = true) }
                    !settings.onboarded -> OnboardingScreen(onDone = { activity.askNotificationPermission() })
                    // Un lien ou une notification attend la fin de la présentation.
                    settings.tour < TOUR_VERSION -> { FirstTour { activity.pendingPage.value = it }; CallOverlay() }
                    else -> { Covered(locked) { MainNav(activity, locked); TrophyCelebration() }; if (locked) LockScreen(activity); CallOverlay() }
                }
            }
        }
    }
}

/** Contenu caché derrière l'écran de verrouillage : il reste en mémoire, mais ni les lecteurs d'écran ni les fenêtres ne le montrent. */
@Composable
private fun Covered(locked: Boolean, content: @Composable () -> Unit) = CompositionLocalProvider(LocalCovered provides locked) {
    Box(Modifier.fillMaxSize().then(if (locked) Modifier.clearAndSetSemantics {} else Modifier)) { content() }
}

/** Vibrations coupées dans les réglages. */
private object Quiet : HapticFeedback { override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {} }

private fun NavBackStackEntry.isSheet() = destination.route.orEmpty().let { r -> SHEETS.any { r.startsWith(it) } }
private fun NavBackStackEntry.isTab() = destination.route in TABS

/** Une page qui glisse emporte le fond de l'app avec elle : elle recouvre la précédente, comme sur iPhone. */
@Composable
private fun AnimatedVisibilityScope.PageGround(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().appGround(transition.isRunning)) { content() }

@Composable
private fun MainNav(activity: TakoActivity, locked: Boolean) {
    val nav = rememberNavController()
    val p = LocalPalette.current
    val still = LocalReduceMotion.current
    val link by activity.pendingLink
    val unread by TakoApp.instance.chat.unread.collectAsState()
    // Un lien ou une notification attend le code.
    LaunchedEffect(link, locked) {
        val l = link ?: return@LaunchedEffect
        if (locked) return@LaunchedEffect
        activity.pendingLink.value = null
        handleLink(nav, l)
    }
    val page by activity.pendingPage
    LaunchedEffect(page, locked) {
        val r = page ?: return@LaunchedEffect
        if (locked) return@LaunchedEffect
        activity.pendingPage.value = null
        nav.navigate(r)
    }
    val tabs = listOf(
        TabItem(tl("Accueil", "Home"), TakoIcons.House), TabItem("Substances", TakoIcons.Flask), TabItem("Logs", TakoIcons.Book),
        TabItem("TakoApp", TakoIcons.Bubble, unread.values.sum()), TabItem(tl("Plus", "More"), TakoIcons.Curve),
    )
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route ?: "home"
    // L'onglet reste choisi sur les pages ouvertes depuis lui.
    var tab by rememberSaveable { mutableStateOf("home") }
    LaunchedEffect(current) { if (current in TABS) tab = current }
    val shown = (BARE + SHEETS).none { current.startsWith(it) }
    val bar = remember { TabBarState() }
    LaunchedEffect(current) { bar.minimized = false }

    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val skeuo = p.surface == Surface.SKEUO
    val lift = if (skeuo) inset else maxOf(inset, 20.dp)
    val height = if (skeuo) inset + 52.dp + TabBarSize.PILL else TabBarSize.total(lift, true)
    val source = rememberGlassSource()
    fun open(route: String) {
        bar.minimized = false
        // Toucher l'onglet déjà ouvert ramène à sa première page.
        if (route == tab && current != route && nav.popBackStack(route, false)) return
        nav.navigate(route) { popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true }
    }

    Box(Modifier.fillMaxSize().nestedScroll(bar)) {
        CompositionLocalProvider(LocalBottomBar provides if (shown) height else null) {
            Pages(nav, Modifier.glassSource(source), PaddingValues(bottom = if (shown) height else inset), still)
        }
        CompositionLocalProvider(LocalGlassContent provides listOf(source)) {
            val hide by animateFloatAsState(if (shown) 0f else 1f, spring(0.9f, 500f), label = "tab bar visible")
            if (hide < 0.99f) {
                val m = Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = hide * height.toPx() }
                val pill: @Composable () -> Unit = { QuickAccessory(nav) { open("logs") } }
                val at = TABS.indexOf(tab).coerceAtLeast(0)
                if (skeuo) SkeuoTabBar(tabs, at, inset, { open(TABS[it]) }, m, pill) else TakoTabBar(tabs, at, bar, lift, { open(TABS[it]) }, m, pill)
            }
        }
    }
}

/** Pastille au-dessus des onglets : session en cours (courbe et durée) ou logo, et bouton « ajouter une prise ». */
@Composable
private fun QuickAccessory(nav: NavHostController, openLogs: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val t = MaterialTheme.typography
    val db by app.journal.db.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val live = remember(db, now) { app.journal.liveSession(now)?.takeIf { it.active.isNotEmpty() } }
    Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (live != null) Row(
            Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null, onClickLabel = tl("Ouvrir la session en cours", "Open the current session")) {
                openLogs(); nav.navigate("session/${live.experience.id}") { launchSingleTop = true }
            },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MiniCurve(remember(live, p) { seriesFor(live.shown, p) }, live.start, live.end, now, Modifier.size(54.dp, 22.dp), samples = 48)
            Column {
                Text(tl("session en cours", "current session"), style = t.labelMedium.bold, color = p.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${durationText(now - live.start)} · " + tl("jusqu’à ", "until ") + L10n.time(live.end), style = t.labelSmall, color = p.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else { TakoLogo(22.dp); Spacer(Modifier.weight(1f)) }
        Box(
            Modifier.glassClickable(label = tl("Ajouter une prise", "Add a dose"), scale = 1.1f) { nav.navigate("add?exp=${live?.experience?.id ?: ""}&slug=") { launchSingleTop = true } }
                .size(36.dp).then(if (p.fabric != null) Modifier.controlSurface(p, 100.dp, p.accent, GlassKind.PROMINENT) else Modifier.clip(CircleShape).background(p.accent.copy(alpha = 0.9f))).semantics { contentDescription = tl("Ajouter une prise", "Add a dose") },
            contentAlignment = Alignment.Center,
        ) { TakoGlyph(20.dp, color = if (p.fabric != null) onAccent(p.accent) else Color.White) }
    }
}

@Composable
private fun Pages(nav: NavHostController, modifier: Modifier, pad: PaddingValues, still: Boolean) {
    val slide = tween<androidx.compose.ui.unit.IntOffset>(360, easing = CubicBezierEasing(0.22f, 0.8f, 0.24f, 1f))
    val quick = tween<Float>(170)
    fun NavGraphBuilder.page(route: String, content: @Composable (NavBackStackEntry) -> Unit) = composable(route) { e -> PageGround { content(e) } }
    NavHost(
        nav, startDestination = "home", modifier = modifier.fillMaxSize(),
        enterTransition = { if (still || targetState.isTab()) fadeIn(quick) else if (targetState.isSheet()) slideInVertically(slide) { it } else slideInHorizontally(slide) { it } },
        exitTransition = { if (still || targetState.isTab()) fadeOut(quick) else if (targetState.isSheet()) fadeOut(tween(360, 200), 0.99f) else slideOutHorizontally(slide) { -it / 4 } },
        popEnterTransition = { if (still || (targetState.isTab() && initialState.isTab())) fadeIn(quick) else if (initialState.isSheet()) EnterTransition.None else slideInHorizontally(slide) { -it / 4 } },
        popExitTransition = { if (still || (targetState.isTab() && initialState.isTab())) fadeOut(quick) else if (initialState.isSheet()) slideOutVertically(slide) { it } else slideOutHorizontally(slide) { it } },
    ) {
        page("home") { HomeScreen(nav, pad) }
        page("logs") { LogsScreen(nav, pad) }
        page("substances") { SubstancesScreen(nav, pad) }
        page("chat") { TakoAppScreen(nav, pad) }
        page("takoai") { TakoScreen("Tako AI", { nav.popBackStack() }) { m -> Box(m) { ChatScreen(nav, PaddingValues()) } } }
        page("contacts") { ContactsScreen(nav) }
        page("contact/{id}") { ContactCardScreen(nav, it.arguments?.getString("id") ?: "") }
        page("profile") { ProfileScreen(nav) }
        page("messages/{id}") { ConversationScreen(nav, it.arguments?.getString("id") ?: "") }
        page("chatinfo/{id}") { ChatInfoScreen(nav, it.arguments?.getString("id") ?: "") }
        page("picksession/{id}") { SessionPickerScreen(nav, it.arguments?.getString("id") ?: "") }
        page("sessioncard/{id}/{msg}") { SessionCardScreen(nav, it.arguments?.getString("id") ?: "", it.arguments?.getString("msg")?.toLongOrNull() ?: 0) }
        page("wallpaper?user={user}") { WallpaperScreen(nav, it.arguments?.getString("user")?.ifEmpty { null }) }
        page("sendsession/{exp}") { SendSessionScreen(nav, it.arguments?.getString("exp") ?: "") }
        page("sharedhub?code={code}") { SharedHubScreen(nav, it.arguments?.getString("code")) }
        page("shared/{code}") { SharedSessionScreen(nav, it.arguments?.getString("code") ?: "") }
        page("salon") { SalonScreen(nav) }
        page("salonpost") { SalonComposerScreen(nav) }
        page("invite/{code}") { InviteScreen(nav, it.arguments?.getString("code") ?: "") }
        page("sharelive/{exp}?code={code}") { ShareLiveScreen(nav, it.arguments?.getString("exp") ?: "", it.arguments?.getString("code")?.ifEmpty { null }) }
        page("more") { MoreScreen(nav) }
        page("session/{id}") { SessionScreen(nav, it.arguments?.getString("id") ?: "") }
        // Rouverte avec une autre demande (notification, raccourci), la feuille repart de zéro.
        page(AddRequest.ROUTE) { e -> val req = remember(e.arguments) { AddRequest.from(e.arguments) }; key(req) { AddIngestionScreen(nav, req) } }
        page("vape?exp={exp}") { VapeScreen(nav, it.arguments?.getString("exp")) }
        page("combo/{id}?exp={exp}") { ComboAddScreen(nav, it.arguments?.getString("id") ?: "", it.arguments?.getString("exp")) }
        page("comboedit?id={id}") { ComboEditScreen(nav, it.arguments?.getString("id")) }
        page("substance/{slug}") { SubstanceScreen(nav, it.arguments?.getString("slug") ?: "") }
        page("substylesheet/{slug}") { SubstanceStyleScreen(nav, it.arguments?.getString("slug") ?: "") }
        page("share/{kind}/{id}") { ShareScreen(nav, it.arguments?.getString("kind") ?: "", it.arguments?.getString("id") ?: "") }
        page("custom?id={id}&name={name}") { CustomSubstanceScreen(nav, it.arguments?.getString("id"), it.arguments?.getString("name")) }
        page("note/{exp}?note={note}") { NoteScreen(nav, it.arguments?.getString("exp") ?: "", it.arguments?.getString("note")) }
        page("checkin/{exp}") { CheckInScreen(nav, it.arguments?.getString("exp") ?: "") }
        page("sessionreport/{id}") { SessionReportScreen(nav, it.arguments?.getString("id") ?: "") }
        page("trophies") { TrophiesScreen(nav) }
        page("stats") { TakoPage({ nav.popBackStack() }, tk("logs.tabStats")) { item { StatsPanel(nav) } } }
        page("report") { DoctorReportScreen(nav) }
        page("takoday") { TakoDayScreen(nav) }
        page("takoday/{period}") { TakoDayPlayer(nav, it.arguments?.getString("period")) }
        page("pharmacy") { PharmacyScreen(nav) }
        page("pharmacy/edit?id={id}") { PharmacyEditScreen(nav, it.arguments?.getString("id")) }
        page("sevrage") { SevrageScreen(nav) }
        page("tolerance") { TakoPage({ nav.popBackStack() }, tk("logs.tabTolerance")) { item { TolerancePanel() } } }
        page("settings") { SettingsScreen(nav) }
        page("advanced/{page}") { AdvancedScreen(nav, it.arguments?.getString("page") ?: "") }
        page("privacy") { PrivacyScreen(nav) }
        page("notifications") { NotificationsScreen(nav) }
        page("cloud") { CloudScreen(nav) }
        page("inbox") { InboxScreen(nav) }
        page("customize") { CustomizeScreen(nav) }
        page("display") { DisplayScreen(nav) }
        page("substancecolors") { SubstanceColorsScreen(nav) }
        page("accounthub") { AccountHubScreen(nav) }
        page("account") { AccountScreen(nav) }
        page("body") { BodyScreen(nav) }
        page("feedback") { FeedbackScreen(nav) }
        page("newsletter") { NewsletterScreen(nav) }
        page("about") { AboutScreen(nav) }
        page("resources") { ReductionScreen(nav) }
        page("tour") { TourScreen({ nav.popBackStack() }) { r -> nav.navigate(r) } }
        page("homelayout") { HomeLayoutScreen(nav) }
        page("quickbutton?id={id}") { QuickButtonScreen(nav, it.arguments?.getString("id")) }
        page("compare") { CompareScreen(nav) }
        page("pick") { SubstancePickerScreen(nav) }
        page("effects") { EffectsScreen(nav) }
        page("neuro") { NeuroScreen(nav) }
        page("harm") { HarmScaleScreen(nav) }
        page("histoire") { HistoireScreen(nav) }
        page("histoire/{slug}") { HistoireDetailScreen(nav, it.arguments?.getString("slug") ?: "") }
        page("alerts") { AlertsScreen(nav) }
        page("changelog") { ChangelogScreen(nav) }
        page("legal") { LegalScreen(nav) }
        page("labs") { LabsScreen(nav) }
        page("experiences") { ExperiencesScreen(nav) }
        page("notes") { NotesScreen(nav) }
        page("reduction") { ReductionScreen(nav) }
        page("alcool") { AlcoolScreen(nav) }
        page("purete") { PureteScreen(nav) }
        page("dudit") { DuditScreen(nav) }
        page("tips") { TipsScreen(nav) }
        page("surf") { UrgeSurfScreen(nav) }
        page("blog") { BlogScreen(nav) }
        page("blog/{slug}") { BlogPostScreen(nav, it.arguments?.getString("slug") ?: "") }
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
        path.startsWith("messages") -> runCatching { query.getQueryParameter("user") }.getOrNull()?.ifEmpty { null }?.let { u -> nav.navigate("chat") { popUpTo("home"); launchSingleTop = true }; if (app.social.person(u) != null) nav.navigate("messages/${Uri.encode(u)}") { launchSingleTop = true } } ?: nav.navigate("chat")
        path == "contacts" || path == "salon" || path == "profile" || path == "takoai" -> nav.navigate(path)
        path.startsWith("shared") -> nav.navigate(arg("code")?.let { "shared/${Uri.encode(it)}" } ?: "sharedhub?code=")
        // Code reçu par lien : proposé, jamais rejoint tout seul.
        path.startsWith("join") -> nav.navigate("sharedhub?code=${arg("code") ?: ""}")
        path == "add" -> nav.navigate("add?exp=${cur?.id ?: ""}&slug=")
        path == "current" -> nav.navigate(cur?.let { "session/${it.id}" } ?: "logs")
        path == "note" -> nav.navigate(cur?.let { "note/${it.id}" } ?: "logs")
        path == "checkin" -> nav.navigate(cur?.let { "checkin/${it.id}" } ?: "logs")
        path == "new" -> nav.navigate("session/${app.journal.newSession().id}")
        path == "stats" -> nav.navigate("stats")
        path == "pharmacy" -> nav.navigate("pharmacy")
        path in listOf("trophies", "settings", "cloud", "blog", "tips", "tolerance", "takoday", "labs", "alerts", "changelog", "inbox", "logs") -> nav.navigate(path)
        path.startsWith("blog/") -> nav.navigate("blog/" + path.removePrefix("blog/").filter { it.isLetterOrDigit() || it in "-_" })
        path.startsWith("substance/") -> nav.navigate(path)
        path.startsWith("session/") -> app.journal.experience(path.removePrefix("session/"))?.let { nav.navigate("session/${it.id}") }
    }
}
