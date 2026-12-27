package com.takohelp.takologs.ui

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.takohelp.takologs.TakoActivity
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.L10n
import org.junit.Before
import org.junit.Rule
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** Base des captures : la vraie application, avec un journal de démonstration. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-rFR-w411dp-h891dp-xhdpi", application = TakoApp::class)
abstract class DemoTest {
    @get:Rule val compose = createEmptyComposeRule()
    protected lateinit var app: TakoApp

    @Before fun demoJournal() {
        Locale.setDefault(Locale.FRANCE)
        L10n.isFrench = true
        app = ApplicationProvider.getApplicationContext()
        app.prefs.update { it.copy(onboarded = true, tour = 60, name = "Alex", reduceMotion = true) }
        app.ensureCatalog()
        val now = System.currentTimeMillis()
        val id = app.journal.add(Ingestion(substanceName = "Alcool", slug = "alcohol", dose = 2.0, doseUnit = "verre", ingestionTime = now - 90 * 60_000L, endTime = now - 45 * 60_000L), null)
        app.journal.add(Ingestion(substanceName = "Caféine", slug = "caffeine", dose = 80.0, doseUnit = "mg", ingestionTime = now - 30 * 60_000L), id)
        app.journal.upsert(app.journal.experience(id)!!.copy(title = "Soirée chez Sam"))
    }

    protected fun launch(block: (ActivityScenario<TakoActivity>) -> Unit) {
        compose.mainClock.autoAdvance = false
        ActivityScenario.launch(TakoActivity::class.java).use { compose.mainClock.advanceTimeBy(1500); block(it) }
    }
    protected fun shot(name: String) {
        compose.mainClock.advanceTimeBy(1500)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }
    protected fun open(sc: ActivityScenario<TakoActivity>, link: String) {
        sc.onActivity { it.pendingLink.value = "takologs://$link" }
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
    }
    protected fun tap(text: String, scroll: Boolean = false) {
        val n = compose.onAllNodesWithText(text, substring = true).onFirst()
        if (scroll) {
            compose.mainClock.autoAdvance = true
            n.performScrollTo()
            // Sans cette attente, le défilement encore en cours avale l'appui.
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
        }
        n.performClick()
        // Deux temps : l'appui change l'état, puis l'écran (ou la fenêtre) se dessine.
        repeat(2) { compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }
    }
}
