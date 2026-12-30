package com.takohelp.takologs.core

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.notify.Planner
import com.takohelp.takologs.ui.FantasyTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Locale

/** TakoAI sans écran : code développeur, demandes comprises sur le téléphone, contexte joint à une question. */
@RunWith(AndroidJUnit4::class)
@Config(application = TakoApp::class)
class AssistantTest {
    private lateinit var app: TakoApp
    private lateinit var server: FakeSocial
    private lateinit var tako: TakoAssistant
    private val sample = "Essai$2026"

    @Before fun start() {
        Locale.setDefault(Locale.FRANCE); L10n.isFrench = true
        app = ApplicationProvider.getApplicationContext()
        app.ensureCatalog()
        server = FakeSocial()
        app.prefs.update { it.copy(serverUrl = server.url) }
        tako = TakoAssistant(app) { DevMode.matches(it, key = "yN+Lu1G7twOBvl0OotOI58+hb8hQwqeorJDPiU8Rqi0=") }.also { it.bind(Disguise.NONE); it.erase() }
    }
    @After fun stop() = server.stop()

    private fun send(text: String, photo: ByteArray? = null): String? = runBlocking {
        val open = tako.send(text, photo)
        val end = System.currentTimeMillis() + 8_000
        while (tako.busy.value && System.currentTimeMillis() < end) Thread.sleep(20)
        assertFalse(tako.busy.value)
        open
    }
    private val answer get() = tako.turns.value.last().content
    private val doses get() = app.journal.experiences.flatMap { it.ingestions }

    @Test fun onlyTheRightCodeOpensTheDeveloperSpace() {
        assertFalse(DevMode.matches(sample)); assertFalse(DevMode.matches("")); assertFalse(DevMode.matches("une phrase avec $ et 2026"))
        assertTrue(DevMode.matches(" $sample ", key = "yN+Lu1G7twOBvl0OotOI58+hb8hQwqeorJDPiU8Rqi0="))
        // Des noms de produits ne passent pas pour un code.
        listOf("5-MeO-DMT", "2C-B", "MDMA+alcool?", "1,4-butanediol", "https://takologs.com").forEach { assertFalse(it, DevMode.looksLikeCode(it)) }

        send("Essai$2027")
        assertTrue(answer, answer.startsWith("Ce code n’ouvre rien")); assertFalse(app.prefs.developer.value)
        val locked = FantasyTheme.entries.first { it.trophy != null }
        assertFalse(locked.unlocked())

        send(sample)
        assertTrue(app.prefs.developer.value); assertEquals("developer", tako.turns.value.last().link)
        assertTrue(FantasyTheme.entries.all { it.unlocked() })
        // Ni affiché, ni gardé, ni envoyé.
        assertTrue(tako.turns.value.none { it.mine || "Essai" in it.content }); assertTrue(server.asked.isEmpty())
        assertFalse("Essai" in app.prefs.dump())
        app.prefs.setDeveloper(false); assertFalse(locked.unlocked())
    }

    @Test fun dosesAreAddedThenUndone() {
        val before = doses.size
        send("Ajoute 100 mg de caféine et 1,5 g de Magnésium marin il y a 20 min")
        val (a, b) = doses.takeLast(2).sortedBy { it.dose }
        assertEquals(before + 2, doses.size)
        assertEquals("Magnésium marin", a.substanceName); assertEquals(1.5, a.dose!!, 0.0); assertEquals("g", a.doseUnit)
        assertEquals("Caféine", b.substanceName); assertEquals("caffeine", b.slug); assertEquals("Orale", b.route)
        assertTrue(kotlin.math.abs(System.currentTimeMillis() - 20 * 60_000 - b.ingestionTime) < 60_000)
        assertTrue(answer, answer.contains("100 mg Caféine")); assertEquals(1, tako.actions.value.size); assertTrue(server.asked.isEmpty())
        tako.undo(tako.turns.value.last())
        assertEquals(before, doses.size); assertTrue(answer.startsWith("C’est annulé"))
    }

    @Test fun unitsRoutesAndHalfUnderstoodRequests() {
        fun last(text: String) = doses.map { it.id }.toSet().let { old -> send(text); doses.single { it.id !in old } }
        last("ajoute 50 mg de kétamine par le nez").run { assertEquals("Insufflée", route); assertEquals("ketamine", slug) }
        last("Ajoute 200 µg de LSD en sublingual").run { assertEquals("µg", doseUnit); assertEquals("Sublinguale", route) }
        last("J’ai bu deux verres de vin").run { assertEquals("Alcool", substanceName); assertEquals(2.0, dose!!, 0.0); assertEquals("verre", doseUnit) }
        last("ajoute une bouffée de cannabis").run { assertEquals("bouffée", doseUnit); assertEquals(1.0, dose!!, 0.0) }
        last("Tu peux ajouter 80 mg de café ?").run { assertEquals("caffeine", slug) }
        val n = doses.size
        // Quantité absente : la saisie s'ouvre, rien n'est inventé.
        assertTrue(send("Ajoute de la kétamine")!!.startsWith("add?")); assertEquals(n, doses.size); assertTrue(server.asked.isEmpty())
        // Une question reste une question, même si elle commence par une prise.
        send("J’ai pris 100 mg de MDMA et je me sens vraiment mal ce soir"); send("J’ai bu 2 verres de vin, je peux prendre du GHB ?")
        assertEquals(n, doses.size); assertEquals(2, server.asked.size)
        assertTrue(tako.turns.value.any { "GHB" in it.content && it.content.startsWith("⚠️") })
        // Un ordre suivi d'une question : la prise est notée et la question part.
        send("Ajoute 100 mg de MDMA, c’est risqué avec l’alcool ?"); assertEquals(n + 1, doses.size); assertEquals(3, server.asked.size)
    }

    @Test fun questionsNeverTriggerACommand() = listOf(
        "De quelle couleur est la MDMA rose ?", "Quel est le rapport entre dopamine et cocaïne ?", "Les statistiques de décès au GHB sont fiables ?", "Le thème de la soirée est noël, je prends quoi ?",
        "Comment noter une nouvelle session ?", "C’est quoi la note d’alcoolémie limite ?", "Je peux mélanger la kétamine et l’alcool ?", "Est-ce que le LSD se cherche dans le sang ?", "Où trouver de l’aide ?",
    ).forEach { assertNull(it, tako.local(it)) }

    @Test fun themesColoursAndPages() {
        send("Mets l’app en violet"); app.prefs.settings.value.run { assertEquals("", fantasy); assertEquals(275f, hue) }
        send("mets le thème cuir noir"); assertEquals("cuirnoir", app.prefs.settings.value.fantasy)
        val locked = FantasyTheme.entries.first { it.trophy != null && norm(it.label).all { c -> c.isLetterOrDigit() || c == ' ' } }
        send("Mets le thème ${locked.label}"); assertEquals("cuirnoir", app.prefs.settings.value.fantasy); assertTrue(answer, answer.startsWith("🔒")); assertEquals("trophies", tako.turns.value.last().link)
        assertEquals("pharmacy", send("Ouvre ma pharmacie")); assertEquals("sevrage", send("ouvre mes objectifs")); assertEquals("cloud", send("ouvre TakoCloud"))
        assertEquals("substance/ketamine", send("fiche kétamine")); assertEquals("report", send("prépare un rapport pour mon médecin"))
        assertNull(send("Supprime ma dernière session")); assertTrue(answer.startsWith("🛡️"))
        val n = app.journal.experiences.size
        assertTrue(send("Crée une nouvelle session")!!.startsWith("session/")); assertEquals(n + 1, app.journal.experiences.size)
        send("Note : j’ai chaud"); assertEquals("j’ai chaud", app.journal.recentExperience()!!.timedNotes.last().text)
        assertTrue(server.asked.isEmpty())
    }

    @Test fun remindersSurviveThePlanBeingRebuilt() {
        fun planned(text: String) = Planner.pending(app).map { it.id }.toSet().let { old -> send(text); Planner.pending(app).firstOrNull { it.id !in old } }
        fun minutes(at: Long) = Math.round((at - System.currentTimeMillis()) / 60_000.0)
        val a = planned("Rappelle-moi dans 30 min de boire de l’eau")!!
        assertEquals("⏰ Boire de l’eau", a.title); assertEquals(30, minutes(a.at))
        assertEquals("⏰ Appeler Sam", planned("rappelle-moi d’appeler Sam dans 2 h")!!.title)
        assertEquals(90, minutes(planned("rappelle-moi dans 1h30 de manger")!!.at)); assertEquals(30, minutes(planned("Rappelle-moi dans une demi-heure")!!.at)); assertEquals(60, minutes(planned("rappelle-moi dans une heure")!!.at))
        val late = planned("Rappelle-moi à 22h15 de dormir")!!; assertEquals("22:15", java.time.Instant.ofEpochMilli(late.at + 30_000).atZone(java.time.ZoneId.systemDefault()).toLocalTime().toString().take(5)); assertEquals("⏰ Dormir", late.title)
        assertNull(planned("Rappelle-moi de boire")); assertNull(planned("Rappelle-moi dans 90 heures"))
        Planner.refresh(app, 0); Thread.sleep(400)
        assertTrue(Planner.pending(app).any { it.id == a.id })
    }

    @Test fun theJournalOnlyLeavesWithConsent() {
        app.prefs.update { it.copy(name = "Alex", aiJournalConsent = false) }
        app.journal.add(Ingestion(substanceName = "Caféine", slug = "caffeine", dose = 73.0, doseUnit = "mg"), null)
        fun sent() = server.asked.last().getJSONArray("messages").getJSONObject(0).getString("content")
        send("Kétamine et alcool, je fais attention à quoi ?")
        assertFalse(sent(), "73" in sent()); assertTrue("n’a pas autorisé" in sent()); assertTrue("Fiche Kétamine" in sent()); assertTrue("Interactions calculées" in sent())
        assertTrue(answer, answer.startsWith("⚠️ **") && answer.endsWith("**reste accompagné**."))
        app.prefs.update { it.copy(aiJournalConsent = true) }
        send("Je peux ajouter quoi ?"); assertTrue(sent(), "73 mg" in sent())
        // Le leurre a sa propre discussion.
        tako.bind(Disguise.DECOY); assertTrue(tako.turns.value.isEmpty()); tako.bind(Disguise.NONE); assertEquals(4, tako.turns.value.size)
    }

    @Test fun photosAndFailures() {
        send("Décris cette photo", ByteArray(600) { 7 })
        val part = server.asked.last().getJSONArray("messages").let { it.getJSONObject(it.length() - 1) }.getJSONArray("content")
        assertEquals("text", part.getJSONObject(0).getString("type")); assertTrue(part.getJSONObject(1).getJSONObject("image_url").getString("url").startsWith("data:image/jpeg;base64,"))
        server.aiStatus = 500
        send("Combien de temps dure le LSD ?"); assertTrue(answer, "112" in answer)
        // Les numéros d'urgence n'attendent pas le réseau.
        send("Mon pote ne se réveille pas"); assertNotNull(tako.turns.value.first { it.content.startsWith("🚨") }.link)
        send("J’ai envie de mourir"); assertTrue(tako.turns.value.any { "3114" in it.content })
    }

    @Test fun crashesStayOnThePhone() {
        CrashLog.install(app); CrashLog.clear()
        CrashLog.note(IllegalStateException("panne", RuntimeException("cause\nsur deux lignes")))
        val c = CrashLog.entries().single()
        assertEquals("IllegalStateException : panne", c.what); assertTrue(c.trace, "Caused by RuntimeException : cause sur deux lignes" in c.trace && "AssistantTest" in c.trace)
        assertTrue("panne" in CrashLog.report(app))
        repeat(12) { CrashLog.note(RuntimeException("n$it")) }; assertEquals(8, CrashLog.entries().size)
    }
}
