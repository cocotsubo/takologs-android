package com.takohelp.takologs.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Size
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.takohelp.takologs.R
import com.takohelp.takologs.core.TrophyEvent
import com.takohelp.takologs.widget.Widgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Widgets de l'écran d'accueil et mode fête. */
@RunWith(AndroidJUnit4::class)
class WidgetTest : DemoTest() {
    private fun show(v: RemoteViews, size: Size, name: String): View {
        val host = FrameLayout(app)
        val d = app.resources.displayMetrics.density
        host.addView(v.apply(app, host))
        host.measure(View.MeasureSpec.makeMeasureSpec((size.width * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((size.height * d).toInt(), View.MeasureSpec.EXACTLY))
        host.layout(0, 0, host.measuredWidth, host.measuredHeight)
        val b = Bitmap.createBitmap(host.measuredWidth, host.measuredHeight, Bitmap.Config.ARGB_8888)
        host.draw(Canvas(b))
        File("build/outputs/roborazzi").mkdirs()
        File("build/outputs/roborazzi/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return host
    }

    private val wide = Size(320, 170)

    @Test fun sessionWidgetFollowsTheThemeAndHidesItsContent() {
        app.ensureCatalog()
        val live = app.journal.liveSession()
        for (theme in listOf("cuirnoir", "android", "neon", "camel", "retro")) {
            app.prefs.update { it.copy(fantasy = theme) }
            val v = show(Widgets.session(app, wide, live), wide, "62-widget-session-$theme")
            assertTrue(v.findViewById<TextView>(R.id.line).text.contains("Caféine"))
        }
        app.prefs.update { it.copy(fantasy = "cuirnoir") }
        show(Widgets.session(app, Size(150, 160), live), Size(150, 160), "62-widget-session-petit")
        val idle = show(Widgets.session(app, wide, null), wide, "62-widget-session-repos")
        assertEquals("Salut Alex", idle.findViewById<TextView>(R.id.title).text.toString())
        // App verrouillée : ni nom de session, ni substance.
        app.prefs.updateLock { it.copy(enabled = true) }
        val hidden = show(Widgets.session(app, wide, live), wide, "62-widget-session-cache")
        assertEquals("Session en cours", hidden.findViewById<TextView>(R.id.title).text.toString())
        assertFalse(hidden.findViewById<TextView>(R.id.line).text.contains("Caféine"))
        assertFalse(hidden.findViewById<TextView>(R.id.phase).text.contains("Caféine"))
        app.prefs.updateLock { it.copy(enabled = false) }
    }

    @Test fun toleranceWidget() {
        app.ensureCatalog(); app.prefs.update { it.copy(fantasy = "cuirnoir") }
        val v = show(Widgets.tolerance(app, wide), wide, "62-widget-tolerance")
        assertTrue(v.findViewById<TextView>(R.id.days).text.isNotEmpty())
    }

    @Test fun longPressOnTheLogoStartsTheParty() = launch {
        compose.onNodeWithText("Bonne", substring = true).assertExists()
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("TakoLogs")).let { n -> n[0].performTouchInput { down(center); advanceEventTime(3200); } }
        repeat(40) { compose.mainClock.advanceTimeBy(100) }
        assertTrue(PartyMode.active); shot("63-mode-fete")
        assertTrue(app.trophies.isUnlocked("partygoer"))
        compose.runOnUiThread { PartyMode.stop() }
        repeat(3) { compose.mainClock.advanceTimeBy(100) }
        assertFalse(PartyMode.active)
    }
}
