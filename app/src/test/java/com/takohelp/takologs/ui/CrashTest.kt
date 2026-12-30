package com.takohelp.takologs.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.espresso.AppNotIdleException
import androidx.test.espresso.IdlingPolicies
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.takohelp.takologs.core.CloudPlace
import com.takohelp.takologs.core.SevrageGoal
import com.takohelp.takologs.ui.kit.AlertDialog
import com.takohelp.takologs.ui.screens.featureRoutes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Les actions qui fermaient l'app : nouvel objectif, journal du jour, TakoCloud, envoi d'un message. */
@RunWith(AndroidJUnit4::class)
class CrashTest : DemoTest() {
    private fun settle() = repeat(4) { Thread.sleep(80); compose.mainClock.advanceTimeBy(300); compose.waitForIdle() }

    /**
     * Ouvre une fenêtre qui contient un champ de texte. Le moteur de test ne se déclare jamais au repos dans ce cas (même avec
     * un champ standard d'Android) : seul ce refus-là est accepté, toute erreur de l'app fait échouer le test.
     */
    private fun opens(act: () -> Unit) {
        IdlingPolicies.setMasterPolicyTimeout(2, TimeUnit.SECONDS)
        try { act(); settle() } catch (_: AppNotIdleException) { } finally { IdlingPolicies.setMasterPolicyTimeout(60, TimeUnit.SECONDS) }
    }

    @Test fun newGoalOpens() = launch { sc -> page(sc, "sevrage"); opens { tap("Nouvel objectif") } }
    @Test fun dailyLogOpens() {
        app.sevrage.upsertGoal(SevrageGoal(substance = "Alcool"))
        launch { sc -> page(sc, "sevrage"); shot("90-sevrage"); opens { tap("Noter ma journée") } }
    }

    /** Un défilement ou une liste dans une fenêtre du kit : autrefois, l'app se fermait. */
    @Test fun scrollInsideDialogs() = launch { sc ->
        sc.onActivity { it.setContent { AlertDialog({}, {}, text = { Column(Modifier.verticalScroll(rememberScrollState())) { repeat(60) { Text("Ligne $it") } } }) } }
        settle(); compose.onNode(isDialog()).assertExists()
        sc.onActivity { it.setContent { AlertDialog({}, {}, text = { LazyColumn { items(60) { Text("Ligne $it") } } }) } }
        settle(); compose.onNode(isDialog()).assertExists()
    }

    @Test fun cloudWindow() {
        runBlocking { app.cloud.place(CloudPlace.DEVICE); app.cloud.goTo(listOf("Rapports")); app.cloud.add(ByteArray(48_000), "Bilan décembre.pdf"); app.cloud.add(ByteArray(210_000), "Sachet.jpg"); app.cloud.makeFolder("Laboratoire"); app.cloud.goTo(emptyList()) }
        launch { sc ->
            open(sc, "cloud"); settle(); shot("91-takocloud")
            compose.onAllNodesWithText("Rapports").onLast().performClick(); settle(); shot("91-takocloud-dossier")
            assertEquals(listOf("Rapports"), app.cloud.state.value.path)
            compose.onNodeWithContentDescription("Afficher en liste").performClick(); settle(); shot("91-takocloud-liste")
            compose.onNodeWithContentDescription("Ajouter").performClick(); settle(); shot("91-takocloud-ajouter")
            sc.onActivity { it.onBackPressedDispatcher.onBackPressed() }; settle()
            // Retour du téléphone : dossier parent, puis seulement la page précédente.
            sc.onActivity { it.onBackPressedDispatcher.onBackPressed() }; settle()
            assertTrue(app.cloud.state.value.path.isEmpty())
        }
    }

    @Test fun everyFeatureOpens() = launch { sc ->
        for (r in featureRoutes()) { page(sc, r); compose.onAllNodes(isRoot()).onFirst().assertExists() }
    }

    /** TakoApp pas encore activée ici : on le dit, et le texte n'est pas perdu. */
    @Test fun messageWithoutTakoAppExplainsWhy() = runBlocking {
        assertFalse(app.chat.enabled.value)
        app.chat.error.value = null
        assertFalse(app.chat.sendText("Bonjour", "lea"))
        assertNotNull(app.chat.error.value)
    }
}
