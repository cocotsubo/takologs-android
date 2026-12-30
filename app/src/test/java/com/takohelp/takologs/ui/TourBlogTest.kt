package com.takohelp.takologs.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.takohelp.takologs.core.Http
import com.takohelp.takologs.ui.screens.TOUR_VERSION
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
class TourBlogTest : DemoTest() {
    private fun settle(ms: Long = 600) { repeat(4) { Thread.sleep(80); compose.mainClock.advanceTimeBy(ms / 4); compose.waitForIdle() } }

    @Test fun tourShowsOnceAndOpensPages() {
        app.prefs.update { it.copy(tour = 0) }
        launch { sc ->
            settle(); shot("96-tour-1")
            compose.onNodeWithText("Bienvenue dans la 60.2").assertExists()
            compose.onNodeWithText("Suivant").performClick(); settle()
            compose.onNodeWithText("Une matière par thème").assertExists(); shot("96-tour-2")
            repeat(2) { compose.onNodeWithText("Suivant").performClick(); settle() }
            compose.onNodeWithText("Messages vocaux").assertExists()
            // On peut aussi glisser, et revenir.
            compose.onNodeWithText("Messages vocaux").performTouchInput { swipeLeft() }; settle(1200)
            compose.onNodeWithText("Envoyer une session").assertExists()
            compose.onNodeWithContentDescription("Étape précédente").performClick(); settle()
            compose.onNodeWithText("Messages vocaux").assertExists()
            repeat(6) { compose.onNodeWithText("Suivant").performClick(); settle() }
            compose.onNodeWithText("Nouveaux thèmes").assertExists(); shot("97-tour-themes")
            repeat(4) { compose.onNodeWithText("Suivant").performClick(); settle() }
            compose.onNodeWithContentDescription("Étape 14 sur 14").assertExists(); shot("98-tour-fin")
            compose.onNodeWithText("C’est parti").performClick(); settle()
            assertEquals(TOUR_VERSION, app.prefs.settings.value.tour)
            compose.onNodeWithText(com.takohelp.takologs.ui.screens.greeting("Alex")).assertExists()
            // Revue depuis « Mon TakoLogs » : on en ressort au même endroit.
            page(sc, "customize"); reach("Revoir la présentation", 0f); tap("Revoir la présentation", scroll = true); settle()
            compose.onNodeWithText("Bienvenue dans la 60.2").assertExists()
            compose.onNodeWithText("Passer").performClick(); settle()
            compose.onNodeWithText("Revoir la présentation de la mise à jour").assertExists()
        }
        app.prefs.update { it.copy(tour = 0) }
        launch {
            settle()
            repeat(11) { compose.onNodeWithText("Suivant").performClick(); settle() }
            compose.onNodeWithText("Lire le blog").performClick(); settle(1000)
            compose.onNodeWithText("Articles").assertExists()
        }
    }

    @Test fun articlesReadInBlocks() {
        val html = """<p>Un point <b>simple</b> sur l’alcool en soirée, sans morale.</p>
            <h2>🍷 Avant de boire</h2><ul><li>Mange avant, et <b>garde de l’eau</b> à portée de main.</li><li>Fixe-toi un nombre de verres.</li><li>Lis aussi <a href="https://www.takologs.com/#/blog/kratom-7oh-interdit-usa">notre article sur le kratom</a>.</li></ul>
            <div style="border-left:4px solid #C4541E">⚠️ <b>Jamais</b> avec du GHB ou des benzodiazépines.</div>
            <h2>📊 Repères</h2><table><tr><td>Verre</td><td>Alcool pur</td></tr><tr><td>Vin, 10 cl</td><td>10 g</td></tr><tr><td>Bière, 25 cl</td><td>10 g</td></tr></table>
            <blockquote><p>On compte mieux quand on note.</p></blockquote>"""
        val feed = JSONArray(listOf(JSONObject().put("slug", "alcool-en-soiree").put("status", "published").put("date", "2027-01-02").put("title", JSONObject().put("rendered", "Alcool en soirée : les repères"))
            .put("content", JSONObject().put("rendered", html)).put("tags", JSONArray(listOf("alcool"))).put("x_cover", "https://www.takologs.com/cms-api/media/1"))).toString()
        val cover = Bitmap.createBitmap(800, 500, Bitmap.Config.ARGB_8888).let { b ->
            Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 800f, 500f, 0xFF3A6EA5.toInt(), 0xFFF2B880.toInt(), Shader.TileMode.CLAMP) })
            ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
        }
        app.blog.fetch = { if ("/posts" in it) Http.Raw(200, feed.toByteArray()) else if (it.endsWith("/1")) Http.Raw(200, cover) else throw java.io.IOException("hors ligne") }
        launch { sc ->
            open(sc, "blog"); settle(1200); shot("99-blog")
            compose.onNodeWithText("Un point simple sur l’alcool en soirée, sans morale.").assertExists()
            compose.onNodeWithText("Alcool en soirée : les repères").performClick(); settle(1200); shot("a0-article")
            val list = compose.onNode(hasScrollToNodeAction())
            // Le défilement a besoin d'une horloge qui avance.
            compose.mainClock.autoAdvance = true
            list.performScrollToNode(hasText("Partager…")); compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            settle(); shot("a1-article-fin")
            compose.onAllNodesWithText("Alcool pur").onFirst().assertExists()
            open(sc, "blog/geneve-cocaine-prescrite-crack"); settle(1000); shot("a2-article-embarque")
            compose.onNodeWithText("Genève va prescrire de la cocaïne aux personnes accros au crack").assertExists()
        }
    }
}
