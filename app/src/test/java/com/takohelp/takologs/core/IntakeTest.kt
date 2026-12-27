package com.takohelp.takologs.core

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.ui.Molecule
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Saisie de la version 60 : courbes par voie, prise étalée, café, formes de cannabis, reprise rapide, molécules. */
@RunWith(AndroidJUnit4::class)
@Config(application = TakoApp::class)
class IntakeTest {
    private lateinit var app: TakoApp

    @Before fun setUp() {
        L10n.isFrench = true
        app = ApplicationProvider.getApplicationContext()
        app.ensureCatalog()
    }

    @Test fun curveFromCardDurations() {
        val p = CurveParams.from(listOf(20.0, 60.0), listOf(180.0, 300.0), listOf(480.0, 720.0))
        assertEquals(CurveParams(40.0, 120.0, 360.0, 600.0), p)
        assertEquals(0.0, CurveMath.intensity(p, 40.0), 1e-9)
        assertEquals(1.0, CurveMath.intensity(p, 300.0), 1e-9)
        assertEquals(0.0, CurveMath.intensity(p, 600.0), 1e-9)
        assertEquals("peak", CurveMath.phase(p, 300.0))
    }

    /** ios-curves.txt est produit par le code Swift de l'app iOS 60 : jalons, prise étalée de 45 min, courbe cumulée. */
    @Test fun everyRouteCurveMatchesTheIOSCode() {
        val lines = javaClass.getResourceAsStream("/ios-curves.txt")!!.bufferedReader().readLines().filter { it.isNotBlank() }
        assertEquals(PWCurves.table.values.sumOf { it.roas.size }, lines.size)
        for (l in lines) {
            val (slug, route, values) = l.split("|")
            val p = PWCurves.params(PWCurves.table[slug]!!.roas[route]!!)
            if (values == "nil") { assertNull(l, p); continue }
            val q = p!!.spread(45.0)
            val items = listOf(CurveMath.Item(0, p, 0.7), CurveMath.Item(1_800_000, q, 0.4))
            val got = listOf(p.onset, p.peakStart, p.peakEnd, p.total, q.peakStart, q.peakEnd, q.total) + CurveMath.samples(items, 0, (q.total * 60_000).toLong(), 9)
            values.split(",").map { it.toDouble() }.forEachIndexed { i, v -> assertEquals("$slug $route n°$i", v, got[i], 1e-4) }
        }
    }

    @Test fun routeChangesTheCurve() {
        val k = app.catalog.substance("cocaine")!!
        assertTrue(k.pwRoutes.size > 1)
        assertTrue(k.pwRoutes.map { k.curveFor(it) }.distinct().size > 1)
        // Une fiche sans données PsychonautWiki garde ses propres durées.
        val own = app.catalog.substances.first { it.slug !in PWCurves.table && it.totalMin.isNotEmpty() }
        assertEquals(CurveParams.from(own.onsetMin, own.peakMin, own.totalMin), own.curveFor("Orale"))
    }

    @Test fun spreadDosePeaksLaterAndSurvivesTheJournal() {
        val t0 = 1_766_000_000_000L
        val ing = Ingestion(substanceName = "Alcool", slug = "alcohol", dose = 2.0, doseUnit = "verre", ingestionTime = t0, endTime = t0 + 30 * 60_000)
        assertEquals(30.0, ing.spreadMinutes, 1e-9)
        val s = app.catalog.substance("alcohol")
        val once = ing.copy(endTime = null).curveParams(s)
        val spread = ing.curveParams(s)
        assertEquals(once.peakStart + 30, spread.peakStart, 1e-9)
        assertEquals(once.total + 30, spread.total, 1e-9)
        assertEquals(ing.endTime, Ingestion.from(JSONObject(ing.toJson().toString())).endTime)
    }

    @Test fun amplitudeConvertsUnits() {
        val c = app.catalog
        val s = c.substance("mdma")!!
        val r = c.doseRange(s, "Orale", "mg")!!
        assertEquals(c.amplitude(s, r.common, "mg", "Orale"), c.amplitude(s, r.common / 1000, "g", "Orale"), 1e-9)
        assertEquals(0.55, c.amplitude(s, r.common, "mg", "Orale"), 1e-9)
        assertEquals(DoseLevel.HEAVY, c.doseLevel(s, r.heavy / 1000, "g", "Orale"))
        assertNull(CurveMath.normalize(listOf(0.2, 0.4)).find { it > 0.4 })
        assertEquals(0.88, CurveMath.normalize(listOf(0.5, 1.2)).max(), 1e-9)
    }

    @Test fun coffeeAndCannabisTagsReplaceThePreviousOne() {
        assertEquals(20, CoffeeChoice.all.size)
        val tall = CoffeeChoice.all.first { it.name == "Americano Tall" }
        assertEquals(300.0, tall.dose(2), 1e-9)
        val capsule = CoffeeChoice.all.first { it.name == "Capsule Original" }
        assertEquals(75.0, capsule.dose(1), 1e-9)
        val once = CoffeeChoice.retag("ma note", tall.tag(2))
        assertEquals("☕️ 2 × Starbucks Americano Tall\nma note", once)
        val tea = CoffeeChoice.all.first { it.emoji == "🫖" }
        assertEquals("🫖 1 × Thé noir (220 ml)\nma note", CoffeeChoice.retag(once, tea.tag(1)))
        assertEquals(10, CannabisForm.all.size)
        val hash = CannabisForm.all.first { it.name == "Résine" }
        assertEquals("🌿 Résine\nma note", CannabisForm.retag("🌿 Herbe\nma note", hash))
        CannabisForm.all.forEach { assertTrue(it.route in Route.all) }
    }

    @Test fun quickEntriesShowTheLastDoseThenFrequentOnes() {
        val now = 1_766_000_000_000L
        fun ing(name: String, dose: Double, hoursAgo: Int) = Ingestion(substanceName = name, dose = dose, ingestionTime = now - hoursAgo * 3_600_000L)
        val exp = Experience(title = "x", experienceDate = now, ingestions = listOf(ing("Caféine", 80.0, 2), ing("MDMA", 90.0, 60), ing("MDMA", 100.0, 50), ing("LSD", 0.1, 90)))
        val q = quickEntries(listOf(exp), app.catalog, now)
        assertEquals(listOf(80.0, 100.0, 0.1), q.map { it.dose })
        assertEquals(listOf(true, false, false), q.map { it.isLast })
        // Au-delà de 90 jours il n'y a plus de « dernière prise », seulement les fréquentes.
        assertTrue(quickEntries(listOf(exp), app.catalog, now + 120L * 86_400_000).none { it.isLast })
        assertTrue(quickEntries(emptyList(), app.catalog, now).isEmpty())
    }

    @Test fun moleculesAreCentredAndMatchCards() {
        val table = JSONObject(app.assets.open("molecules3d.json").bufferedReader().use { it.readText() })
        val slugs = table.keys().asSequence().toList()
        assertTrue(slugs.size > 500)
        var drawn = 0
        for (slug in slugs) {
            val m = table.optJSONObject(slug)?.let(Molecule::from) ?: continue
            drawn++
            assertEquals(slug, 0.0, m.atoms.sumOf { it.x }, 1e-6)
            assertTrue(slug, m.atoms.all { it.x * it.x + it.y * it.y + it.depth * it.depth <= 1.0 + 1e-9 })
            assertTrue(slug, m.bonds.all { it.a < m.atoms.size && it.b < m.atoms.size && it.order in 1..3 })
        }
        assertTrue(drawn > 400)
        assertNotNull(table.optJSONObject("mdma"))
    }

    /** Les antalgiques qui associent un opioïde doivent alerter comme lui. */
    @Test fun combinedPainkillersWarnLikeOpioids() {
        for (slug in listOf("codoliprane", "dafalgan-codeine", "ixprim", "izalgi", "klipal-codeine", "lamaline", "neo-codion", "prontalgine")) {
            val s = app.catalog.substance(slug)!!
            assertTrue(slug, s.category == "medication" && s.riskNotes.isNotEmpty())
            for (other in listOf("Alcool", "Alprazolam", "GHB", "Morphine")) {
                val i = app.catalog.interactions(listOf(s.name, other)).firstOrNull()
                assertEquals("$slug + $other", Catalog.Level.DANGEROUS, i?.level)
            }
        }
        fun level(a: String, b: String) = app.catalog.interactions(listOf(a, b)).firstOrNull()?.level
        // Benzodiazépine et opioïde : dans les deux sens, quelle que soit la fiche qui le dit.
        for (b in listOf("Alprazolam", "Bromazépam", "Oxazépam")) for (o in listOf("Morphine", "Tramadol", "Codeine phosphate")) assertEquals("$b + $o", Catalog.Level.DANGEROUS, level(b, o))
        // L'antidote ne doit jamais être déconseillé.
        for (x in listOf("Alcool", "Alprazolam", "GHB", "Morphine", "Izalgi")) assertNull("Naloxone + $x", level("Naloxone", x))
        // Paracétamol en double, mais pas tous les médicaments.
        assertEquals(Catalog.Level.CAUTION, level("Codoliprane", "Paracétamol"))
        assertNull(level("Codoliprane", "Ibuprofène"))
    }
}
