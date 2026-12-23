package com.takohelp.takologs.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    /** Journal au format de l'app iOS / du site (nombres en chaîne, dates ISO avec fraction, champs inconnus). */
    private val iosJournal = """
        {"experiences":[{"id":"E1","title":"Soirée","experienceDate":"2026-12-13T20:00:00.000Z","notes":"",
          "feeling":"4","shulgin":"++","shulginLog":[{"time":"2026-12-13T21:00:00Z","level":"++"}],
          "media":[{"kind":"photo","x":1}],"tracks":[],"heartRate":[{"time":"2026-12-13T21:00:00Z","bpm":"92"}],
          "timedNotes":[{"id":"N1","time":"2026-12-13T21:30:00.000Z","text":"ça va","attachments":[{"id":"A","kind":"photo","fileName":"a.jpg"}]}],
          "ingestions":[{"id":"I1","substanceName":"MDMA","route":"Orale","dose":"120,5","doseUnit":"mg","ingestionTime":"2026-12-13T20:30:00.000Z","notes":""}],
          "favorite":true,"location":"Chez moi","stomach":"empty","modifiedAt":"2026-12-13T22:00:00.000Z","report":{"intro":"x"}}],
         "tolerance":[{"id":"T","substanceName":"MDMA","lastTakenDate":"2026-12-13","resetDays":"30"}],"deleted":["OLD"]}
    """.trimIndent()

    @Test fun parsesIOSJournalLeniently() {
        val db = JournalDB.from(JSONObject(iosJournal))
        val e = db.experiences.single()
        assertEquals(4, e.feeling)
        assertEquals(120.5, e.ingestions.single().dose!!, 1e-9)
        assertEquals("E1", e.ingestions.single().experienceId)
        assertTrue(e.favorite)
        assertEquals("empty", e.stomach)
        assertEquals(30, db.tolerance.single().resetDays)
        assertEquals(listOf("OLD"), db.deleted)
        assertEquals(ISO.parse("2026-12-13T20:30:00Z"), e.ingestions.single().ingestionTime)
    }

    @Test fun roundTripKeepsUnknownMediaAndAttachments() {
        val db = JournalDB.from(JSONObject(iosJournal))
        val again = JournalDB.from(JSONObject(db.toJson().toString()))
        assertEquals(db.experiences.single().copy(media = again.experiences.single().media, heartRate = again.experiences.single().heartRate,
            timedNotes = again.experiences.single().timedNotes, tracks = again.experiences.single().tracks), again.experiences.single())
        val out = db.toJson().getJSONArray("experiences").getJSONObject(0)
        assertEquals("photo", out.getJSONArray("media").getJSONObject(0).getString("kind"))
        assertEquals("a.jpg", out.getJSONArray("timedNotes").getJSONObject(0).getJSONArray("attachments").getJSONObject(0).getString("fileName"))
        assertEquals("2026-12-13T20:30:00.000Z", out.getJSONArray("ingestions").getJSONObject(0).getString("ingestionTime"))
    }

    @Test fun mergeKeepsNewestAndDeletions() {
        val base = Experience(id = "A", title = "local", modifiedAt = 2000)
        val remoteNewer = base.copy(title = "remote", modifiedAt = 3000)
        val merged = mergeJournals(JournalDB(listOf(base)), JournalDB(listOf(remoteNewer, Experience(id = "B"))), lastSync = 1000)
        assertEquals("remote", merged.experiences.first { it.id == "A" }.title)
        assertEquals(2, merged.experiences.size)

        // Modifiée ici après la dernière synchro et plus récente : on garde la version locale.
        val localNewer = base.copy(title = "edited offline", modifiedAt = 5000)
        val m2 = mergeJournals(JournalDB(listOf(localNewer)), JournalDB(listOf(base.copy(modifiedAt = 4000))), lastSync = 1000)
        assertEquals("edited offline", m2.experiences.single().title)

        // Une suppression faite d'un côté ne revient pas.
        val m3 = mergeJournals(JournalDB(emptyList(), deleted = listOf("A")), JournalDB(listOf(base)), lastSync = 1000)
        assertTrue(m3.experiences.isEmpty())
        assertEquals(listOf("A"), m3.deleted)
    }

    @Test fun curveMatchesIOSModel() {
        val p = CurveParams.from(listOf(20.0, 60.0), listOf(180.0, 300.0), listOf(480.0, 720.0))
        assertEquals(40.0, p.onset, 1e-9)
        assertEquals(240.0, p.peakStart, 1e-9)
        assertEquals(390.0, p.peakEnd, 1e-9)
        assertEquals(600.0, p.total, 1e-9)
        assertEquals(0.0, CurveMath.intensity(p, 0.0), 1e-9)
        assertEquals(0.03, CurveMath.intensity(p, 20.0), 1e-9)
        assertEquals(1.0, CurveMath.intensity(p, 300.0), 1e-9)
        assertEquals(0.0, CurveMath.intensity(p, 600.0), 1e-9)
        assertEquals("peak", CurveMath.phase(p, 300.0))
        val item = CurveMath.Item(0, p, 5.0)
        assertEquals(1.0, CurveMath.combined(listOf(item, item), 300 * 60_000L), 1e-9)
    }

    @Test fun isoParsesAllFormats() {
        assertNotNull(ISO.parse("2026-12-13T20:30:00Z"))
        assertNotNull(ISO.parse("2026-12-13T20:30:00.123+01:00"))
        assertNotNull(ISO.parse("2026-12-13T20:30"))
        assertNotNull(ISO.parse("2026-12-13"))
        assertEquals(1_700_000_000_000L, ISO.parse("1700000000"))
        assertEquals(1_700_000_000_000L, ISO.parse("1700000000000"))
        assertNull(ISO.parse(""))
    }

    @Test fun routeNormalization() {
        assertEquals("Insufflée", Route.normalize("snorted"))
        assertEquals("Intraveineuse", Route.normalize("IV"))
        assertEquals("Orale", Route.normalize("oral"))
        assertEquals("Sublinguale", Route.normalize("sublingual"))
    }
}
