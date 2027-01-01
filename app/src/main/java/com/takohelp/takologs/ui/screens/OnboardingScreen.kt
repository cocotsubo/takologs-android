package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.takohelp.takologs.ui.kit.Button
import androidx.compose.material3.MaterialTheme
import com.takohelp.takologs.ui.kit.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.ChipFlow
import com.takohelp.takologs.ui.FantasyTheme
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.RiskBanner
import com.takohelp.takologs.ui.RiskKind
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoLogo
import com.takohelp.takologs.ui.fadeIn

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    var name by remember { mutableStateOf(app.prefs.settings.value.name) }
    val s by app.prefs.settings.collectAsState()
    // Les thèmes libres, celui de l'app en premier ; les autres se gagnent avec les trophées.
    val free = remember { FantasyTheme.entries.filter { it.trophy == null }.sortedBy { it.id != FantasyTheme.DEFAULT } }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TakoLogo(92.dp, Modifier.padding(top = 12.dp).fadeIn(), vertical = true)
        Text(
            tl("Ton journal de réduction des risques : sessions, courbes estimées, mélanges à risque, rappels. Sans compte, tout reste sur ton téléphone.",
                "Your harm-reduction journal: sessions, estimated curves, risky mixes, reminders. Without an account, everything stays on your phone."),
            style = MaterialTheme.typography.bodyLarge, color = p.secondary,
        )
        TakoCard {
            Text(tl("Comment veux-tu qu’on t’appelle ?", "What should we call you?"), style = MaterialTheme.typography.titleMedium, color = p.foreground)
            OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), placeholder = { Text(tl("Prénom ou pseudo (facultatif)", "Name or nickname (optional)")) }, singleLine = true)
            Text(tl("Thème", "Theme"), style = MaterialTheme.typography.titleSmall, color = p.foreground)
            ChipFlow {
                free.forEach { t -> TakoChip("${t.emoji} ${t.label}", s.fantasy == t.id) { app.prefs.update { it.copy(fantasy = t.id) } } }
            }
        }
        RiskBanner(
            RiskKind.INFO, tl("À savoir", "Good to know"),
            tl("TakoLogs n’encourage aucune consommation et ne remplace pas un avis médical. Les courbes et niveaux de dose sont des repères généraux, pas une mesure. En cas d’urgence : 15 ou 112.",
                "TakoLogs doesn’t encourage any use and doesn’t replace medical advice. Curves and dose levels are general guides, not measurements. In an emergency call your local emergency number (112 in Europe)."),
        )
        Button(onClick = {
            app.prefs.update { it.copy(name = name.trim(), onboarded = true) }
            onDone()
        }, modifier = Modifier.fillMaxWidth()) { Text(tl("Commencer", "Get started")) }
    }
}
