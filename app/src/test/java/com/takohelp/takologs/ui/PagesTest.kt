package com.takohelp.takologs.ui

import androidx.compose.ui.graphics.asImageBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.takohelp.takologs.TakoApp
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Ouvre chaque page sur un écran très haut : une capture la montre presque entière. Une classe par bloc : elles tournent en parallèle. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-rFR-w411dp-h2600dp-xhdpi", application = TakoApp::class)
abstract class Pages : DemoTest() {
    /** Ferme les annonces de trophées, qui masqueraient la page. */
    protected fun quiet() = repeat(2) {
        while (app.trophies.celebrating.value.isNotEmpty()) app.trophies.celebrated()
        compose.mainClock.advanceTimeBy(700); compose.waitForIdle()
    }
    protected fun pages(vararg routes: String) = named(*routes.map { it.replace(Regex("[^a-z0-9-]+"), "-").trim('-') to it }.toTypedArray())
    protected fun named(vararg routes: Pair<String, String>) = launch { sc ->
        routes.forEach { (name, r) ->
            sc.onActivity { it.pendingPage.value = r }
            compose.mainClock.advanceTimeBy(1500); compose.waitForIdle()
            quiet()
            shot("page-$name")
        }
    }
    /** Un mois de journal, pour remplir les graphiques. */
    protected fun month() {
        val now = System.currentTimeMillis(); val h = 3_600_000L
        listOf(Triple("Caféine", "caffeine", 80.0), Triple("Cannabis", "cannabis", 15.0), Triple("MDMA", "mdma", 100.0), Triple("LSD", "lsd", 100.0)).forEachIndexed { k, (n, slug, d) ->
            for (i in 1..(9 - 2 * k)) app.journal.add(com.takohelp.takologs.core.Ingestion(substanceName = n, slug = slug, dose = d, doseUnit = if (slug == "lsd") "µg" else "mg", route = if (slug == "cannabis") "smoked" else "oral", ingestionTime = now - (i * (2 + k) * 24 + 3 * k) * h), null)
        }
    }
}

class PagesTest : Pages() {
    private fun logs(tab: Int, name: String) { month(); com.takohelp.takologs.ui.screens.logsTab = tab; launch { sc -> sc.onActivity { it.pendingPage.value = "logs" }; compose.mainClock.advanceTimeBy(1500); compose.waitForIdle(); quiet(); shot("page-logs-$name") } }
    @Test fun logs0() = logs(0, "0")
    @Test fun logs1() = logs(1, "1")
    @Test fun logs2() = logs(2, "2")
    @Test fun logs3() = logs(3, "3")
    @Test fun stories() { month(); pages("takoday", "takoday/month", "report") }
    @Test fun substances() { month(); pages("substances", "substance/mdma", "substance/caffeine", "substylesheet/mdma", "custom?id=&name=Tisane", "share/substance/mdma") }
    /** Image et PDF de partage, à la taille réelle. */
    @Test fun shareFiles() {
        month()
        launch { sc ->
            sc.onActivity { a ->
                val p = FantasyTheme.find("camel")!!.palette(false)
                val logo = android.graphics.BitmapFactory.decodeResource(a.resources, com.takohelp.takologs.R.drawable.app_icon_main).asImageBitmap()
                val fonts = androidx.compose.ui.text.font.createFontFamilyResolver(a)
                fun m(k: Float) = androidx.compose.ui.text.TextMeasurer(fonts, androidx.compose.ui.unit.Density(k), androidx.compose.ui.unit.LayoutDirection.Ltr)
                val out = java.io.File("build/outputs/roborazzi").apply { mkdirs() }
                val e = app.journal.db.value.experiences.maxBy { it.ingestions.size }
                val docs = listOf("mdma" to com.takohelp.takologs.ui.screens.substanceDoc(app.catalog.substance("mdma")!!, p.accent), "session" to com.takohelp.takologs.ui.screens.sessionDoc(e, p))
                docs.forEach { (n, d) ->
                    java.io.File(out, "share-$n.jpg").outputStream().use { com.takohelp.takologs.ui.screens.storyImage(d, m(3f), p, logo).compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
                    runCatching { com.takohelp.takologs.ui.screens.writePdf(d, m(4f), p, logo, java.io.File(out, "share-$n.pdf")) }.onFailure { println("PDF: $it") }
                }
            }
        }
    }
    /** Session remplie : plusieurs prises, notes mises en forme, pouls, ressenti, musique. */
    @Test fun session() {
        val now = System.currentTimeMillis(); val h = 3_600_000L
        fun ing(n: String, slug: String, d: Double, u: String, route: String, ago: Double) = com.takohelp.takologs.core.Ingestion(substanceName = n, slug = slug, dose = d, doseUnit = u, route = route, ingestionTime = now - (ago * h).toLong())
        val rich = com.takohelp.takologs.core.RichDoc.of("La musique est incroyable, tout le monde danse.").change(11, 25) { it.copy(bold = true, color = "#7D3C98") }.change(27, 46) { it.copy(italic = true, underline = true) }
        val notes = listOf(
            com.takohelp.takologs.core.TimedNote(id = "n1", time = now - 2 * h, text = rich.text, title = "Montée", rich = com.takohelp.takologs.core.Rtf.encode(rich, "#291F14"), background = "#F6E7B0"),
            com.takohelp.takologs.core.TimedNote(time = now - h, text = "Un peu soif, je bois de l’eau."),
            com.takohelp.takologs.core.TimedNote(time = now - h / 2, text = "Dans la galaxie", theme = "galaxie"),
        )
        val e = com.takohelp.takologs.core.Experience(
            id = "demo", title = "Soirée chez Sam", experienceDate = now - 3 * h, location = "Chez Sam", stomach = "full", feeling = 4, shulgin = "twoplus", favorite = true,
            shulginLog = listOf("plusminus" to 3, "plus" to 2, "twoplus" to 1).map { (l, a) -> com.takohelp.takologs.core.ShulginPoint(now - a * h, l) },
            ingestions = listOf(ing("MDMA", "mdma", 100.0, "mg", "oral", 2.5), ing("Alcool", "alcohol", 2.0, "verre", "oral", 1.5), ing("Caféine", "caffeine", 80.0, "mg", "oral", 0.5)),
            timedNotes = notes, notes = "Prévoir de l’eau et des oranges.",
            heartRate = org.json.JSONArray((0..8).map { org.json.JSONObject().put("time", com.takohelp.takologs.core.ISO.string(now - 3 * h + it * h / 3)).put("bpm", 80 + (it * 37) % 45) }),
            tracks = org.json.JSONArray().put(com.takohelp.takologs.core.SessionTrack("t1", "youtube", "https://youtu.be/x", "YouTube", "", null, null).toJson()),
        )
        app.journal.upsert(e)
        named("session" to "session/demo", "note-new" to "note/demo", "note-edit" to "note/demo?note=n1", "checkin" to "checkin/demo", "sessionreport" to "sessionreport/demo", "share-session" to "share/session/demo")
    }
    @Test fun home() = pages("home")
    @Test fun knowledge() = pages("compare", "pick", "effects", "neuro", "histoire", "histoire/lsd", "alerts", "changelog", "legal", "labs", "experiences", "notes")
    @Test fun tools() = pages("reduction", "alcool", "purete", "dudit", "tips", "surf", "harm", "homelayout", "quickbutton?id=")
}

class MorePagesTest : Pages() {
    @Test fun more() = pages("more", "customize", "display", "trophies", "substancecolors")
}

class SettingsPagesTest : Pages() {
    @Test fun settings() = pages("settings", "privacy", "notifications", "inbox", "advanced/products", "advanced/animations", "advanced/performance", "advanced/care", "advanced/share")
}

class AccountPagesTest : Pages() {
    @Test fun account() = pages("accounthub", "account", "body", "about", "feedback", "newsletter")
}

class AddPagesTest : Pages() {
    /** Recherche, puis les fiches d'aide remplies : boisson, café, association, vape. */
    @Test fun add() {
        month()
        named("add" to "add?exp=&slug=", "add-mdma" to "add?exp=&slug=mdma", "vape" to "vape?exp=", "combo" to "combo/preset-joint-thc?exp=", "comboedit" to "comboedit?id=")
    }
    @Test fun drinks() = launch { sc ->
        sc.onActivity { it.pendingPage.value = "add?exp=&slug=alcohol" }
        compose.mainClock.advanceTimeBy(1500); compose.waitForIdle()
        tap("Bière blonde"); tap("Pinte (50 cl)"); tap("Prise étalée"); quiet(); shot("page-add-alcohol")
        sc.onActivity { it.pendingPage.value = "add?exp=&slug=caffeine" }
        compose.mainClock.advanceTimeBy(1500); compose.waitForIdle()
        quiet(); shot("page-add-caffeine")
        tap("Double expresso"); tap("Monster Energy"); quiet(); shot("page-add-caffeine")
    }
}
