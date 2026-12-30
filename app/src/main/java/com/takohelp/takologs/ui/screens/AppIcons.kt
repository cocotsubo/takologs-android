package com.takohelp.takologs.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.R
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Settings
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.notify.ContactShortcuts
import com.takohelp.takologs.ui.*
import com.takohelp.takologs.ui.kit.*
import kotlinx.coroutines.launch

/** Icône de l'app. `free` : dessin découpé, sans fond de lanceur, propre à Android. */
class AppIcon(val id: String, private val fr: String, private val en: String, val preview: Int, val fantasy: Boolean = false, val free: Boolean = false) {
    val label: String get() = tl(fr, en)
}

/** Une entrée de lanceur (alias du manifeste) par icône ; une seule est active à la fois. */
object AppIcons {
    /** Les icônes de l'app iPhone, dans le même ordre, puis les six découpées. L'identifiant vide est l'icône d'origine. */
    val all: List<AppIcon> = listOf(
        AppIcon("", "TakoLogs", "TakoLogs", R.drawable.app_icon_main),
        AppIcon("camel", "Camel", "Camel", R.drawable.app_icon_camel),
        AppIcon("sand", "Sable", "Sand", R.drawable.app_icon_sand),
        AppIcon("night", "Nuit", "Night", R.drawable.app_icon_night),
        AppIcon("mono", "Papier", "Paper", R.drawable.app_icon_mono),
        AppIcon("ink", "Encre", "Ink", R.drawable.app_icon_ink),
        AppIcon("aurora", "Aurore", "Aurora", R.drawable.app_icon_aurora),
        AppIcon("ocean", "Océan", "Ocean", R.drawable.app_icon_ocean),
        AppIcon("curve", "Courbe", "Curve", R.drawable.app_icon_curve),
        AppIcon("noel", "Noël", "Christmas", R.drawable.app_icon_noel, true),
        AppIcon("love", "Amour", "Love", R.drawable.app_icon_love, true),
        AppIcon("lab", "Labo", "Lab", R.drawable.app_icon_lab, true),
        AppIcon("oled", "OLED", "OLED", R.drawable.app_icon_oled, true),
        AppIcon("halloween", "Halloween", "Halloween", R.drawable.app_icon_halloween, true),
        AppIcon("neon", "Néon", "Neon", R.drawable.app_icon_neon, true),
        AppIcon("galaxy", "Galaxie", "Galaxy", R.drawable.app_icon_galaxy, true),
        AppIcon("eden", "Eden", "Eden", R.drawable.app_icon_eden, true),
        AppIcon("gta6", "GTA VI", "GTA VI", R.drawable.app_icon_gta6, true),
        AppIcon("gold", "Gold", "Gold", R.drawable.app_icon_gold, true),
        AppIcon("breakingbad", "Breaking Bad", "Breaking Bad", R.drawable.app_icon_breakingbad, true),
        AppIcon("matrix", "Matrix", "Matrix", R.drawable.app_icon_matrix, true),
        AppIcon("pride", "Fiertés", "Pride", R.drawable.app_icon_pride, true),
        AppIcon("minimal", "Minimal", "Minimal", R.drawable.app_icon_minimal, true),
        AppIcon("astronaut", "Astronaute", "Astronaut", R.drawable.app_icon_astronaut, true),
        AppIcon("lsd", "LSD", "LSD", R.drawable.app_icon_lsd, true),
        AppIcon("snow", "Neige", "Snow", R.drawable.app_icon_snow, true),
        AppIcon("weed", "Weed", "Weed", R.drawable.app_icon_weed, true),
        AppIcon("cyberpunk", "Cyberpunk", "Cyberpunk", R.drawable.app_icon_cyberpunk, true),
        AppIcon("leather", "Hermès", "Hermès", R.drawable.app_icon_leather, true),
        AppIcon("skeuo", "Skéomorphisme", "Skeuomorphism", R.drawable.app_icon_skeuo, true),
        AppIcon("drank", "Purple Drank", "Purple Drank", R.drawable.app_icon_drank, true),
        AppIcon("classic", "iOS classique", "Classic iOS", R.drawable.app_icon_classic, true),
        AppIcon("aero", "Aero Glass", "Aero Glass", R.drawable.app_icon_aero, true),
        AppIcon("dune", "Blanc / sable", "White / sand", R.drawable.app_icon_dune, true),
        AppIcon("fire", "Feu", "Fire", R.drawable.app_icon_fire, true),
        AppIcon("leatherblack", "Cuir noir", "Black leather", R.drawable.app_icon_leatherblack, true),
        AppIcon("racer", "Bolide", "Racer", R.drawable.app_icon_racer, true),
        AppIcon("dusk", "Coucher de soleil", "Sunset", R.drawable.app_icon_dusk, true),
        AppIcon("bliss", "Bliss", "Bliss", R.drawable.app_icon_bliss, true),
        AppIcon("developer", "Développeur", "Developer", R.drawable.app_icon_developer, true),
        AppIcon("retro", "Rétro 1 bit", "1-bit Retro", R.drawable.app_icon_retro, true),
        AppIcon("leopard", "Léopard", "Leopard", R.drawable.app_icon_leopard, true),
        AppIcon("encyclo", "Encyclopédie", "Encyclopedia", R.drawable.app_icon_encyclo, true),
        AppIcon("archives", "Archives", "Archives", R.drawable.app_icon_archives, true),
        AppIcon("futur", "Futuriste", "Futuristic", R.drawable.app_icon_futur, true),
        AppIcon("carte", "Carte", "Card", R.drawable.icon_carte, free = true),
        AppIcon("cartenoire", "Carte noire", "Black card", R.drawable.icon_cartenoire, free = true),
        AppIcon("cartebeige", "Carte beige", "Beige card", R.drawable.icon_cartebeige, free = true),
        AppIcon("libre", "Courbe seule", "Bare curve", R.drawable.icon_libre, free = true),
        AppIcon("librenoire", "Courbe noire", "Black curve", R.drawable.icon_librenoire, free = true),
        AppIcon("librebeige", "Courbe beige", "Beige curve", R.drawable.icon_librebeige, free = true),
    )

    private fun component(ctx: Context, id: String) = ComponentName(ctx.packageName, "com.takohelp.takologs." + if (id.isEmpty()) "MainActivity" else "Icon" + id.replaceFirstChar { it.uppercase() })

    /** Entrée du lanceur active (l'icône choisie). */
    fun current(ctx: Context): ComponentName {
        val on = all.drop(1).map { component(ctx, it.id) }.firstOrNull { ctx.packageManager.getComponentEnabledSetting(it) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
        return on ?: component(ctx, "")
    }

    /** Icône assortie à un thème (« IconGalaxy » sur iPhone, « galaxy » ici). */
    fun of(theme: FantasyTheme?): String = theme?.icon?.removePrefix("Icon")?.lowercase()?.takeIf { id -> all.any { it.id == id } }.orEmpty()

    /** L'icône du thème complet si elle est demandée, sinon celle choisie dans les réglages. */
    fun wanted(s: Settings): String = (if (s.themeIcon && s.fantasy.isNotEmpty()) of(FantasyTheme.find(s.fantasy)) else s.appIcon).takeIf { id -> all.any { it.id == id } }.orEmpty()

    private fun set(ctx: Context, id: String, on: Boolean) = ctx.packageManager.setComponentEnabledSetting(
        component(ctx, id), if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
    )
    private fun isOn(ctx: Context, id: String) = when (ctx.packageManager.getComponentEnabledSetting(component(ctx, id))) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> id.isEmpty()
        else -> false
    }

    /**
     * Met l'icône du lanceur en accord avec les réglages. Android ferme l'app quand une de ses entrées change, malgré
     * `DONT_KILL_APP` : on ne le fait donc que lorsque l'app passe en arrière-plan (`TakoActivity.onStop`).
     */
    fun sync(ctx: Context) {
        val id = wanted(TakoApp.instance.prefs.settings.value)
        if (all.any { isOn(ctx, it.id) != (it.id == id) }) apply(ctx, id)
    }

    fun apply(ctx: Context, id: String) {
        // L'icône voulue d'abord : l'app garde toujours au moins une entrée dans le lanceur. Une entrée déjà dans le bon état n'est pas touchée.
        for (i in all.map { it.id }.sortedByDescending { it == id }) if (isOn(ctx, i) != (i == id)) set(ctx, i, i == id)
        // Les raccourcis vers les contacts dépendent de l'entrée active.
        TakoApp.instance.run { appScope.launch { ContactShortcuts.refresh(this@run) } }
    }
}

/** Choix de l'icône ; celle d'un thème verrouillé se débloque avec lui. */
@Composable
fun AppIconPicker(onTrophies: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val s by app.prefs.settings.collectAsState()
    val won by app.trophies.unlocked.collectAsState()
    var locked by remember { mutableStateOf<FantasyTheme?>(null) }
    val chosen = AppIcons.wanted(s)
    fun lock(i: AppIcon) = if (!i.fantasy) null else FantasyTheme.entries.firstOrNull { AppIcons.of(it) == i.id && !it.unlocked() }
    @Composable fun grid(list: List<AppIcon>) = AdaptiveGrid(list, 72.dp, 12.dp) { i ->
        val on = i.id == chosen
        val lock = remember(won) { lock(i) }
        Column(
            Modifier.fillMaxWidth().glassClickable(role = Role.RadioButton, label = i.label) {
                if (lock != null && !on) locked = lock else { app.prefs.update { it.copy(appIcon = i.id, themeIcon = false) }; if (!on) app.trophies.event(TrophyEvent.APP_ICON) }
            },
            Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
        ) {
            val shape = RoundedCornerShape(14.dp)
            Box {
                Image(painterResource(i.preview), null, Modifier.size(62.dp).then(if (i.free) Modifier else Modifier.clip(shape)).then(if (on) Modifier.border(3.dp, p.accent, shape) else Modifier).then(if (i.free) Modifier.scale(1.35f) else Modifier))
                if (lock != null) LockBadge(Modifier.align(Alignment.TopEnd).offset(5.dp, (-5).dp))
            }
            Text(i.label, style = MaterialTheme.typography.labelSmall, color = if (on) p.accent else p.foreground, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Note(tl("L’icône change quand tu quittes l’app. Selon le lanceur, tu devras peut-être la reposer sur l’écran d’accueil.", "The icon changes when you leave the app. Depending on your launcher, you may have to put it back on the home screen."))
    grid(AppIcons.all.filter { !it.fantasy && !it.free })
    Text(tl("Fantaisie", "Fun"), style = MaterialTheme.typography.labelLarge.bold, color = p.secondary)
    grid(AppIcons.all.filter { it.fantasy })
    Text(tl("Sans fond", "No background"), style = MaterialTheme.typography.labelLarge.bold, color = p.secondary)
    grid(AppIcons.all.filter { it.free })
    locked?.let { f -> ThemeUnlockSheet(f, { locked = null }) { locked = null; onTrophies() } }
}
