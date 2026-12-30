package com.takohelp.takologs.ui

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.takohelp.takologs.TakoActivity
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.L10n
import com.takohelp.takologs.core.PharmacyItem
import com.takohelp.takologs.core.SevrageEntry
import com.takohelp.takologs.core.SevrageGoal
import com.takohelp.takologs.core.TimedNote
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Lance la vraie application (Robolectric) avec un journal de démonstration et capture les écrans principaux.
 * Images : dossier app/build/outputs/roborazzi (./gradlew :app:recordRoborazziDebug).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi", application = TakoApp::class)
class ScreenshotTest {
    @get:Rule val compose = createEmptyComposeRule()
    private lateinit var app: TakoApp

    @Before fun seed() {
        Locale.setDefault(Locale.FRANCE)
        L10n.isFrench = true
        app = ApplicationProvider.getApplicationContext()
        app.prefs.update { it.copy(onboarded = true, tour = com.takohelp.takologs.ui.screens.TOUR_VERSION, name = "Alex", reduceMotion = true) }
        app.ensureCatalog()
        val now = System.currentTimeMillis()
        val h = 3_600_000L
        val id = app.journal.add(Ingestion(substanceName = "MDMA", dose = 100.0, doseUnit = "mg", ingestionTime = now - 2 * h), null)
        app.journal.add(Ingestion(substanceName = "MDMA", dose = 50.0, doseUnit = "mg", ingestionTime = now - h), id)
        app.journal.add(Ingestion(substanceName = "Alcool", dose = 2.0, doseUnit = "verre", ingestionTime = now - 30 * 60_000L), id)
        app.journal.addNote(id, TimedNote(time = now - 50 * 60_000L, text = "Bien, un peu chaud. Pause eau."))
        app.journal.upsert(app.journal.experience(id)!!.copy(title = "Soirée chez Sam", stomach = "full"))
        // L'ancienne session en dernier : seule dans le journal, elle fêterait neuf jours de pause.
        val past = app.journal.add(Ingestion(substanceName = "LSD", slug = "lsd", dose = 100.0, doseUnit = "µg", ingestionTime = now - 9 * 86_400_000L), null)
        app.journal.upsert(app.journal.experience(past)!!.copy(title = "Festival", location = "Nantes", favorite = true))
        app.pharmacy.upsert(PharmacyItem(name = "Sertraline", strength = 50.0, stock = 24.0, times = listOf("08:30", "20:30")))
        val g = SevrageGoal(substance = "Alcool", start = now - 20 * 86_400_000L, why = "Mieux dormir")
        app.sevrage.upsertGoal(g)
        listOf(18, 12, 7, 3, 1).forEach { d -> app.sevrage.addEntry(SevrageEntry(date = now - d * 86_400_000L, goalId = g.id, craving = d % 7, mood = 3 + d % 3)) }
    }

    private fun shot(name: String) {
        compose.mainClock.advanceTimeBy(1500)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun tap(text: String) {
        compose.onAllNodesWithText(text, substring = true).onFirst().performClick()
        repeat(2) { compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }
    }

    private fun back(sc: ActivityScenario<TakoActivity>) {
        sc.onActivity { a -> a.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
    }

    @Test fun captureMainScreens() {
        compose.mainClock.autoAdvance = false
        ActivityScenario.launch(TakoActivity::class.java).use {
            shot("01-accueil")
            // Le dernier « Logs » est l'onglet : le titre de l'accueil contient le même mot.
            compose.onAllNodesWithText("Logs").onLast().performClick(); compose.mainClock.advanceTimeBy(800); shot("02-logs")
            tap("Soirée chez Sam"); shot("03-session")
            back(it)
            tap("Substances"); shot("04-substances")
            tap("MDMA"); shot("05-fiche")
            back(it)
            tap("TakoApp"); shot("06-takoapp")
            tap("Pose-moi tes questions"); shot("06-takoai")
            back(it)
            tap("Plus"); shot("07-plus")
            for ((route, name) in listOf("sevrage" to "08-sevrage", "pharmacy" to "09-pharmacie", "stats" to "10-stats")) {
                it.onActivity { a -> a.pendingPage.value = route }
                repeat(2) { compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }
                shot(name); back(it)
            }
        }
    }

    @Test fun captureAddIngestion() {
        compose.mainClock.autoAdvance = false
        ActivityScenario.launch(TakoActivity::class.java).use {
            tap("Ajouter"); shot("11-ajout-prise")
        }
    }
}
