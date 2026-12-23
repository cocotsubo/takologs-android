package com.takohelp.takologs.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.norm
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.EmptyState
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.TakoChip

@Composable
fun LogsScreen(nav: NavHostController, outer: PaddingValues) {
    val app = TakoApp.instance
    val p = LocalPalette.current
    val db by app.journal.db.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var favOnly by rememberSaveable { mutableStateOf(false) }
    var period by rememberSaveable { mutableStateOf(0) } // 0 tout, 7, 30, 365 jours
    var duration by rememberSaveable { mutableStateOf(0) } // 0 tout, 1 courte (<4 h), 2 longue (≥4 h)
    var substance by rememberSaveable { mutableStateOf<String?>(null) }

    val all = remember(db) { app.journal.experiences }
    val topSubstances = remember(db) {
        all.flatMap { e -> e.ingestions.map { it.substanceName } }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8).map { it.key }
    }
    val list = remember(db, query, favOnly, period, duration, substance) {
        val q = norm(query)
        val now = System.currentTimeMillis()
        all.filter { e ->
            (!favOnly || e.favorite) &&
                (period == 0 || now - e.lastActivity <= period * 86_400_000L) &&
                (substance == null || e.ingestions.any { norm(it.substanceName) == norm(substance!!) }) &&
                (duration == 0 || run {
                    val (from, to) = sessionRange(e)
                    val long = to - from >= 4 * 3_600_000
                    if (duration == 2) long else !long
                }) &&
                (q.isEmpty() || norm(e.title).contains(q) || norm(e.notes).contains(q) || norm(e.location).contains(q) ||
                    e.timedNotes.any { norm(it.text).contains(q) } ||
                    e.ingestions.any { norm(it.substanceName).contains(q) || norm(nameOf(it)).contains(q) || norm(it.notes).contains(q) })
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = outer.calculateBottomPadding() + 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionHeader(tl("Journal", "Journal"), "Logs", tl("${all.size} session(s)", "${all.size} session(s)")) }
            item {
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    placeholder = { Text(tl("Substance, titre, note, lieu…", "Substance, title, note, place…")) },
                )
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TakoChip("⭐ " + tl("Favoris", "Favourites"), favOnly) { favOnly = !favOnly }
                    listOf(0 to tl("Toutes dates", "Any date"), 7 to tl("7 jours", "7 days"), 30 to tl("30 jours", "30 days"), 365 to tl("1 an", "1 year")).forEach { (d, l) ->
                        TakoChip(l, period == d) { period = d }
                    }
                    TakoChip(tl("< 4 h", "< 4 h"), duration == 1) { duration = if (duration == 1) 0 else 1 }
                    TakoChip(tl("≥ 4 h", "≥ 4 h"), duration == 2) { duration = if (duration == 2) 0 else 2 }
                }
            }
            if (topSubstances.isNotEmpty()) item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    topSubstances.forEach { s -> TakoChip(s, substance == s) { substance = if (substance == s) null else s } }
                }
            }
            if (list.isEmpty()) item {
                EmptyState("🗂️", tl("Rien à afficher", "Nothing to show"),
                    if (all.isEmpty()) tl("Crée une session ou ajoute une prise pour commencer ton journal.", "Create a session or add a dose to start your journal.")
                    else tl("Aucune session ne correspond aux filtres.", "No session matches the filters."))
            }
            items(list, key = { it.id }) { e -> SessionCard(e) { nav.navigate("session/${e.id}") } }
        }
        ExtendedFloatingActionButton(
            onClick = { nav.navigate("session/${app.journal.newSession().id}") },
            icon = { Icon(Icons.Default.Add, null) },
            text = { Text(tl("Nouvelle session", "New session")) },
            containerColor = p.accent,
            contentColor = p.background,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = outer.calculateBottomPadding() + 16.dp),
        )
    }
}
