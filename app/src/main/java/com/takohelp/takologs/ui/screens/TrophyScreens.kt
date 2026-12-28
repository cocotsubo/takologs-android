package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import com.takohelp.takologs.R
import com.takohelp.takologs.core.Settings
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.notify.ContactShortcuts
import kotlinx.coroutines.launch
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.Trophies
import com.takohelp.takologs.core.Trophy
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.FantasyTheme
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.fadeIn

/** Page des trophées (Plus › Trophées). */
@Composable
fun TrophiesScreen(nav: NavHostController) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val unlocked by app.trophies.unlocked.collectAsState()
    LaunchedEffect(Unit) { app.trophies.evaluate(app.journal.db.value); app.trophies.event(TrophyEvent.TROPHIES_READ) }
    TakoScreen(tl("Trophées", "Trophies"), { nav.popBackStack() }) { m ->
        LazyColumn(m.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                val n = Trophies.all.count { it.id in unlocked }
                Text(tl("$n sur ${Trophies.all.size} · découvre l'app, tiens ton journal, fais des pauses.", "$n of ${Trophies.all.size} · explore the app, keep your journal, take breaks."),
                    style = MaterialTheme.typography.bodyMedium, color = p.secondary)
                LinearProgressIndicator({ n / Trophies.all.size.toFloat() }, Modifier.fillMaxWidth().padding(top = 8.dp), color = p.accent, trackColor = p.accent.copy(alpha = 0.18f))
            }
            Trophy.Family.entries.forEach { f ->
                val list = Trophies.all.filter { it.family == f }
                item { Text(f.label, style = MaterialTheme.typography.titleMedium, color = p.accent) }
                items(list.chunked(2)) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { t -> TrophyTile(t, unlocked[t.id], Modifier.weight(1f)) }
                        if (row.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun TrophyTile(t: Trophy, date: Long?, modifier: Modifier) {
    val p = LocalPalette.current
    TakoCard(modifier, padding = 12.dp) {
        Text(t.emoji, fontSize = 32.sp, modifier = Modifier.alpha(if (date != null) 1f else 0.4f))
        Text(t.title, style = MaterialTheme.typography.titleSmall, color = p.foreground, maxLines = 2)
        Text(t.detail, style = MaterialTheme.typography.bodySmall, color = p.secondary, minLines = 2)
        if (date != null) Text(L10n.shortDate(date), style = MaterialTheme.typography.bodySmall, color = p.accent)
        else LinearProgressIndicator({ TakoApp.instance.trophies.progress(t) }, Modifier.fillMaxWidth(), color = p.accent, trackColor = p.accent.copy(alpha = 0.18f))
    }
}

/** Félicitations, un trophée à la fois. */
@Composable
fun TrophyCelebration() {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val list by app.trophies.celebrating.collectAsState()
    val t = list.firstOrNull() ?: return
    val theme = FantasyTheme.entries.firstOrNull { it.trophy == t.id }
    AlertDialog(
        onDismissRequest = { app.trophies.celebrated() },
        title = { Text(tl("Trophée débloqué", "Trophy unlocked"), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = p.accent, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t.emoji, fontSize = 72.sp, modifier = Modifier.fadeIn(app.prefs.settings.value.reduceMotion))
                Text(t.title, style = MaterialTheme.typography.headlineMedium, color = p.foreground, textAlign = TextAlign.Center)
                Text(t.detail, style = MaterialTheme.typography.bodyMedium, color = p.secondary, textAlign = TextAlign.Center)
                if (theme != null) Text(tl("Nouveau thème : ${theme.emoji} ${theme.label}", "New theme: ${theme.emoji} ${theme.label}"), style = MaterialTheme.typography.titleSmall, color = p.accent, textAlign = TextAlign.Center)
            }
        },
        confirmButton = {
            TextButton(onClick = { app.trophies.celebrated() }) { Text(if (list.size > 1) tl("Suivant (${list.size - 1})", "Next (${list.size - 1})") else tl("Continuer", "Continue")) }
        },
    )
}

/** Icône de l'app assortie au thème : un seul alias de lanceur est actif à la fois. */
object AppIcons {
    /** Le logo en carte ou la courbe seule, en trois couleurs : sans fond de lanceur, comme les packs d'icônes. */
    val free = listOf("carte", "cartenoire", "cartebeige", "libre", "librenoire", "librebeige")
    private val all = listOf("") + free + FantasyTheme.entries.map { it.id }

    private fun component(ctx: Context, id: String) = ComponentName(ctx.packageName, "com.takohelp.takologs." + if (id.isEmpty()) "MainActivity" else "Icon" + id.replaceFirstChar { it.uppercase() })

    /** Entrée du lanceur active (l'icône choisie). */
    fun current(ctx: Context): ComponentName {
        val on = all.drop(1).map { component(ctx, it) }.firstOrNull { ctx.packageManager.getComponentEnabledSetting(it) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
        return on ?: component(ctx, "")
    }

    /** L'icône du thème complet si elle est demandée, sinon celle choisie dans les réglages. */
    fun wanted(s: Settings): String = if (s.themeIcon && s.fantasy.isNotEmpty()) s.fantasy else s.appIcon.takeIf { it in all } ?: ""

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
        if (all.any { isOn(ctx, it) != (it == id) }) apply(ctx, id)
    }

    fun apply(ctx: Context, id: String) {
        // L'icône voulue d'abord : l'app garde toujours au moins une entrée dans le lanceur.
        for (i in all.sortedByDescending { it == id }) set(ctx, i, i == id)
        refreshShortcuts()
    }

    private fun refreshShortcuts() {
        // Les raccourcis vers les contacts dépendent de l'entrée active.
        TakoApp.instance.run { appScope.launch { ContactShortcuts.refresh(this@run) } }
    }
}

/** Icône de l'app hors thème : classique, carte ou courbe. */
@Composable
fun AppIconPicker(selected: String, onPick: (String) -> Unit) {
    val p = LocalPalette.current
    Text(tl("Icône de l’app", "App icon"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
    Text(tl("Elle change quand tu quittes l’app.", "It changes when you leave the app."), style = MaterialTheme.typography.bodySmall, color = p.secondary)
    ScrollRow(10) {
        for ((id, label, res) in listOf(
            Triple("", tl("Classique", "Classic"), R.drawable.ic_launcher_fg),
            Triple("carte", tl("Carte", "Card"), R.drawable.icon_carte),
            Triple("cartenoire", tl("Carte noire", "Black card"), R.drawable.icon_cartenoire),
            Triple("cartebeige", tl("Carte beige", "Beige card"), R.drawable.icon_cartebeige),
            Triple("libre", tl("Courbe", "Curve"), R.drawable.icon_libre),
            Triple("librenoire", tl("Courbe noire", "Black curve"), R.drawable.icon_librenoire),
            Triple("librebeige", tl("Courbe beige", "Beige curve"), R.drawable.icon_librebeige),
        )) Column(
            Modifier.width(96.dp).clip(RoundedCornerShape(14.dp)).selectable(id == selected, role = Role.RadioButton) { onPick(id) },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF17120D)).border(if (id == selected) 3.dp else 1.dp, if (id == selected) p.accent else p.foreground.copy(alpha = 0.15f), RoundedCornerShape(18.dp))) {
                // Le dessin occupe les deux tiers du calque, comme dans le lanceur.
                Image(painterResource(res), null, Modifier.fillMaxSize().scale(1.5f))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = p.foreground, textAlign = TextAlign.Center)
        }
    }
}

/** Sélecteur des thèmes complets ; un thème verrouillé montre comment le débloquer. */
@Composable
fun FantasyThemePicker(selected: String, onPick: (FantasyTheme?) -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val unlocked by app.trophies.unlocked.collectAsState()
    var locked by remember { mutableStateOf<FantasyTheme?>(null) }
    ScrollRow(10) {
        FantasyTheme.entries.forEach { t ->
            val open = t.trophy in unlocked || t.id == selected
            val on = t.id == selected
            Column(
                Modifier.width(82.dp).clip(RoundedCornerShape(14.dp)).clickable { if (!open) locked = t else onPick(if (on) null else t) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box {
                    Box(
                        Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(t.blobs.map { Color(it) }))
                            .border(if (on) 3.dp else 1.dp, if (on) p.accent else p.foreground.copy(alpha = 0.15f), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Text(t.emoji, fontSize = 28.sp) }
                    if (!open) Icon(Icons.Default.Lock, tl("Verrouillé", "Locked"), tint = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(4.dp).size(12.dp))
                }
                Text(t.label, style = MaterialTheme.typography.labelMedium, color = p.foreground, maxLines = 1)
            }
        }
    }
    locked?.let { t ->
        val trophy = Trophies.find(t.trophy)
        AlertDialog(
            onDismissRequest = { locked = null },
            title = { Text("${t.emoji} ${t.label}") },
            text = { Text(tl("Ce thème se débloque avec le trophée ", "This theme unlocks with the trophy ") + "${trophy?.emoji} «\u00A0${trophy?.title}\u00A0» : ${trophy?.detail}") },
            confirmButton = { TextButton(onClick = { locked = null }) { Text("OK") } },
        )
    }
}
