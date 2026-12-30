package com.takohelp.takologs.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.takohelp.takologs.core.CrashLog
import com.takohelp.takologs.core.FakeSocial
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/** TakoAI et l'espace développeur à l'écran. */
@RunWith(AndroidJUnit4::class)
class AssistantScreenTest : DemoTest() {
    private lateinit var server: FakeSocial

    @Before fun connect() {
        server = FakeSocial()
        app.prefs.update { it.copy(serverUrl = server.url, aiJournalConsent = false) }
        app.prefs.setDeveloper(false); app.assistant.erase()
    }
    @After fun stop() = server.stop()

    private fun settle(ms: Long = 500) { repeat(4) { Thread.sleep(ms / 4); compose.mainClock.advanceTimeBy(300); compose.waitForIdle() } }
    private fun until(what: () -> Boolean) { val end = System.currentTimeMillis() + 8_000; while (!what() && System.currentTimeMillis() < end) settle(80); assertTrue(what()) }
    /** Le premier message débloque un trophée, affiché par-dessus la discussion. */
    private fun closeTrophies() { until { app.trophies.celebrating.value.isNotEmpty() }; while (app.trophies.celebrating.value.isNotEmpty()) app.trophies.celebrated(); settle(200) }
    private fun write(text: String) {
        compose.onAllNodes(hasSetTextAction()).onLast().performTextInput(text); compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithContentDescription("Envoyer").performClick(); settle(200)
    }

    @Test fun conversation() = launch { sc ->
        page(sc, "takoai"); settle(200); shot("90-takoai-accueil")
        tap("Ajoute 100 mg de caféine"); until { app.assistant.turns.value.size == 2 }; closeTrophies()
        assertEquals(100.0, app.journal.experiences.flatMap { it.ingestions }.last().dose!!, 0.0)
        write("Caféine et alcool, je fais attention à quoi ?"); until { app.assistant.turns.value.size == 4 && !app.assistant.busy.value }
        settle(200); shot("91-takoai-discussion")
        // Un code refusé ne laisse aucune trace de ce qui a été écrit.
        write("Faux\$Code2026"); until { app.assistant.turns.value.size == 5 }
        assertFalse(app.prefs.developer.value); assertTrue(compose.onAllNodesWithText("Faux", substring = true).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithContentDescription("Options").performClick(); settle(200)
        tap("Actions de TakoAI"); settle(200)
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/92-takoai-actions.png")
    }

    @Test fun aPhotoIsShownInTheConversation() {
        val bmp = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(Color.rgb(120, 150, 190)) }
        val jpg = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
        server.aiAnswer = "On voit une **poudre claire**. Une photo ne dit ni le produit ni sa pureté."
        runBlocking { app.assistant.send("Décris ce qu’on voit sur cette photo.", jpg) }
        launch { sc ->
            page(sc, "takoai"); until { app.assistant.turns.value.size == 2 }; closeTrophies(); settle(400); shot("93-takoai-photo")
            compose.onNodeWithContentDescription("Photo envoyée", useUnmergedTree = true).assertExists()
        }
    }

    @Test fun developerSpace() = launch { sc ->
        tap("Plus")
        assertTrue(compose.onAllNodesWithText("Espace développeur").fetchSemanticsNodes().isEmpty())
        app.prefs.setDeveloper(true); CrashLog.clear(); CrashLog.note(IllegalStateException("exemple"))
        compose.mainClock.advanceTimeBy(500); reach("Espace développeur", 0f); shot("94-plus-developpeur")
        tap("Espace développeur"); shot("95-developpeur")
        reach("Tester le serveur"); tap("Tester le serveur"); until { compose.onAllNodesWithText("HTTP", substring = true).fetchSemanticsNodes().isNotEmpty() }
        reach("IllegalStateException"); tap("IllegalStateException"); shot("96-developpeur-plantage")
        reach("Afficher les préférences"); tap("Afficher les préférences"); shot("97-developpeur-reglages")
        reach("Verrouiller l’espace"); tap("Verrouiller l’espace"); assertFalse(app.prefs.developer.value)
        CrashLog.clear()
    }
}
