package com.takohelp.takologs.ui

import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.takohelp.takologs.core.Experience
import com.takohelp.takologs.core.Ingestion
import com.takohelp.takologs.core.JournalDB
import com.takohelp.takologs.core.Trophies
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.ui.screens.AppIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Thèmes complets de la version 60 : captures, lisibilité, déblocage par trophée, écrans de saisie. */
@RunWith(AndroidJUnit4::class)
class Theme60Test : DemoTest() {
    @Test fun captureEveryTheme() = FantasyTheme.entries.forEach { t ->
        app.prefs.update { it.copy(fantasy = t.id) }
        launch { shot("60-theme-${t.id}") }
    }

    @Test fun captureEntryScreens() = launch { sc ->
        open(sc, "add"); shot("60-reprise-rapide")
        tap("Caféine"); tap("Double expresso"); tap("Prise étalée", scroll = true)
        compose.onAllNodesWithText("la courbe monte plus doucement", substring = true).onFirst().assertExists()
        shot("60-cafe-intervalle")
        open(sc, "substance/cocaine"); shot("60-molecule")
        open(sc, "trophies"); shot("60-trophees")
    }

    @Test fun lockedThemeExplainsItsTrophy() = launch { sc ->
        open(sc, "settings"); tap("Archives", scroll = true)
        compose.onAllNodesWithText("Carnet", substring = true).onFirst().assertIsDisplayed()
        assertEquals("", app.prefs.settings.value.fantasy)
        shot("60-theme-verrouille")
    }

    /** Une seule entrée de lanceur à la fois, et celle par défaut garde le nom des versions 50. */
    @Test fun appIconFollowsThemeWithOneLauncherEntry() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(app.packageName)
        fun entries() = app.packageManager.queryIntentActivities(launcher, 0).map { it.activityInfo.name.substringAfterLast('.') }
        assertEquals(listOf("MainActivity"), entries())
        for (id in AppIcons.free + FantasyTheme.entries.map { it.id }) {
            AppIcons.apply(app, id)
            assertEquals(listOf("Icon" + id.replaceFirstChar { it.uppercase() }), entries())
        }
        AppIcons.apply(app, "")
        assertEquals(listOf("MainActivity"), entries())
    }

    /** Une icône se choisit dans les réglages ; celle d'un thème passe devant si on la demande. */
    @Test fun freeIconIsPickedInSettings() = launch { sc ->
        open(sc, "settings"); tap("Carte noire", scroll = true)
        assertEquals("cartenoire", app.prefs.settings.value.appIcon)
        shot("60-icone-libre")
        // Android ferme l'app quand son icône change : rien ne bouge tant qu'on est dedans, ni pendant un choix de photo.
        fun icon() = AppIcons.current(app).className.substringAfterLast('.')
        assertEquals("MainActivity", icon())
        sc.onActivity { it.startActivity(Intent(Intent.ACTION_SEND)) }
        sc.moveToState(androidx.lifecycle.Lifecycle.State.CREATED); assertEquals("MainActivity", icon())
        sc.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        sc.moveToState(androidx.lifecycle.Lifecycle.State.CREATED); assertEquals("IconCartenoire", icon())
        app.prefs.update { it.copy(fantasy = "leopard", themeIcon = true) }; AppIcons.sync(app)
        assertEquals("com.takohelp.takologs.IconLeopard", AppIcons.current(app).className)
        app.prefs.update { it.copy(fantasy = "") }; AppIcons.sync(app)
        assertEquals("com.takohelp.takologs.IconCartenoire", AppIcons.current(app).className)
        app.prefs.update { it.copy(appIcon = "", themeIcon = false) }; AppIcons.sync(app)
        assertEquals("com.takohelp.takologs.MainActivity", AppIcons.current(app).className)
    }

    @Test fun textStaysReadableInEveryTheme() {
        fun ratio(a: Color, b: Color): Float { val (x, y) = listOf(a.luminance(), b.luminance()).sortedDescending(); return (x + 0.05f) / (y + 0.05f) }
        for (t in FantasyTheme.entries) {
            val p = t.palette
            val card = p.card.compositeOver(p.background)
            for ((name, c, min) in listOf(Triple("texte", p.foreground, 7f), Triple("secondaire", p.secondary, 4.5f), Triple("accent", p.accent, 4.5f), Triple("danger", p.danger, 4f), Triple("attention", p.warn, 4f), Triple("ok", p.good, 4f))) {
                val r = ratio(c.compositeOver(card), card)
                assertTrue("${t.id} $name : $r", r >= min)
            }
        }
    }

    @Test fun trophiesUnlockOnceAndEveryThemeHasOne() {
        FantasyTheme.entries.forEach { assertNotNull(it.id, Trophies.find(it.trophy)) }
        val tr = app.trophies
        assertFalse(tr.isUnlocked("notes"))
        tr.event(TrophyEvent.NOTE)
        assertTrue(tr.isUnlocked("notes"))
        assertEquals(listOf("notes"), tr.celebrating.value.map { it.id })
        tr.event(TrophyEvent.NOTE); tr.celebrated()
        assertTrue(tr.celebrating.value.isEmpty())
        // Une deuxième instance relit ce qui a été gagné.
        assertTrue(Trophies(app).isUnlocked("notes"))
        val now = 1_766_000_000_000L
        val e = Experience(title = "x", experienceDate = now, ingestions = listOf(Ingestion(substanceName = "MDMA", ingestionTime = now - 8 * 86_400_000L)))
        tr.evaluate(JournalDB(experiences = listOf(e)), now)
        assertTrue(tr.isUnlocked("off-7"))
        assertFalse(tr.isUnlocked("off-14"))
    }
}
