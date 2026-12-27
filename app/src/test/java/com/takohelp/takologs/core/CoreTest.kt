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
        assertEquals(db.toJson().toString(), again.toJson().toString())
        val out = db.toJson().getJSONArray("experiences").getJSONObject(0)
        assertEquals("photo", out.getJSONArray("media").getJSONObject(0).getString("kind"))
        assertEquals("a.jpg", out.getJSONArray("timedNotes").getJSONObject(0).getJSONArray("attachments").getJSONObject(0).getString("fileName"))
        assertEquals("2026-12-13T20:30:00.000Z", out.getJSONArray("ingestions").getJSONObject(0).getString("ingestionTime"))
    }

    /** Champs écrits par une version plus récente de l'app iPhone : ils doivent traverser l'app Android sans être effacés. */
    private val newerJournal = """
        {"experiences":[{"id":"E2","title":"Intervalle","experienceDate":"2026-12-20T20:00:00.000Z","notes":"","shulginLog":[],"media":[],"tracks":[],"heartRate":[],
          "timedNotes":[{"id":"N2","time":"2026-12-20T21:00:00.000Z","text":"note","title":"Mon titre","rich":"UlRGRA==","background":"#112233","theme":"leopard","attachments":[]}],
          "ingestions":[{"id":"I2","substanceName":"Café","route":"Orale","dose":80,"doseUnit":"mg","ingestionTime":"2026-12-20T21:00:00.000Z","endTime":"2026-12-20T21:30:00.000Z","notes":"","future":{"a":[1,2]}}],
          "newExperienceField":"garde-moi"}],
         "tolerance":[{"id":"T2","substanceName":"Café","lastTakenDate":"2026-12-20","resetDays":3,"extraTol":true}],
         "deleted":[],"blocInconnu":{"x":1}}
    """.trimIndent()

    @Test fun roundTripKeepsFieldsFromNewerVersions() {
        val out = JournalDB.from(JSONObject(newerJournal)).toJson()
        val e = out.getJSONArray("experiences").getJSONObject(0)
        assertEquals("garde-moi", e.getString("newExperienceField"))
        val ing = e.getJSONArray("ingestions").getJSONObject(0)
        assertEquals("2026-12-20T21:30:00.000Z", ing.getString("endTime"))
        assertEquals(2, ing.getJSONObject("future").getJSONArray("a").length())
        val note = e.getJSONArray("timedNotes").getJSONObject(0)
        assertEquals("Mon titre", note.getString("title"))
        assertEquals("UlRGRA==", note.getString("rich"))
        assertEquals("#112233", note.getString("background"))
        assertEquals("leopard", note.getString("theme"))
        assertTrue(out.getJSONArray("tolerance").getJSONObject(0).getBoolean("extraTol"))
        assertEquals(1, out.getJSONObject("blocInconnu").getInt("x"))
    }

    @Test fun mergeKeepsRemoteSessionsAndUnknownBlocks() {
        val remote = JournalDB.from(JSONObject(newerJournal))
        val local = JournalDB(listOf(Experience(id = "L1", title = "locale", modifiedAt = 1000)))
        val merged = mergeJournals(local, remote, lastSync = null).db
        assertEquals(setOf("L1", "E2"), merged.experiences.map { it.id }.toSet())
        // Le bloc inconnu du serveur survit à la fusion et repart au serveur.
        assertEquals(1, merged.toJson().getJSONObject("blocInconnu").getInt("x"))
        // La session récupérée du serveur garde sa prise sur intervalle.
        val ing = merged.toJson().getJSONArray("experiences").let { a -> (0 until a.length()).map { a.getJSONObject(it) }.first { it.getString("id") == "E2" } }
            .getJSONArray("ingestions").getJSONObject(0)
        assertEquals("2026-12-20T21:30:00.000Z", ing.getString("endTime"))
    }

    /** Un vrai journal complet dépasse 1,5 Mo (≈ 700 sessions, 6 000 prises) : rien ne doit se perdre ni devenir lent. */
    @Test fun bigJournalSurvivesRoundTrip() {
        val exps = (0 until 700).joinToString(",") { i ->
            val ings = (0 until 9).joinToString(",") { j ->
                """{"id":"I${i}_$j","substanceName":"Substance $j","route":"Orale","dose":${10 + j},"doseUnit":"mg","ingestionTime":"2026-0${1 + i % 9}-1${j % 9}T12:00:00.000Z","notes":"note de prise numéro $j de la session $i avec du texte pour faire du volume","endTime":"2026-0${1 + i % 9}-1${j % 9}T13:00:00.000Z"}"""
            }
            """{"id":"E$i","title":"Session $i","experienceDate":"2026-0${1 + i % 9}-10T10:00:00.000Z","notes":"","shulginLog":[],"media":[],"tracks":[],"heartRate":[],"timedNotes":[],"ingestions":[$ings],"flag$i":true}"""
        }
        val raw = """{"experiences":[$exps],"tolerance":[],"deleted":[]}"""
        assertTrue("le jeu d'essai doit dépasser 1,5 Mo", raw.length > 1_500_000)
        val t0 = System.nanoTime()
        val db = JournalDB.from(JSONObject(raw))
        val out = JSONObject(db.toJson().toString())
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(700, out.getJSONArray("experiences").length())
        assertEquals(6300, db.experiences.sumOf { it.ingestions.size })
        assertEquals(6300, db.experiences.count { e -> e.ingestions.all { it.endTime != null } } * 9)
        assertTrue("trop lent : $ms ms", ms < 15_000)
    }

    /** Le serveur additionne les prises des deux versions : une prise supprimée ici ne doit pas revenir. */
    @Test fun deletedIntakeDoesNotComeBack() {
        val a = Ingestion(id = "I1", substanceName = "Café"); val b = Ingestion(id = "I2", substanceName = "Thé")
        val local = JournalDB(listOf(Experience(id = "E", ingestions = listOf(a), modifiedAt = 5000)), deleted = listOf("I2"))
        val server = JournalDB(listOf(Experience(id = "E", ingestions = listOf(a, b), modifiedAt = 5000)))
        val m = mergeJournals(local, server, lastSync = 6000)
        assertEquals(listOf("I1"), m.db.experiences.single().ingestions.map { it.id })
    }

    /** Une prise ajoutée ici et une autre ajoutée sur l'iPhone dans la même session : on garde les deux. */
    @Test fun intakesFromBothSidesAreKept() {
        val local = JournalDB(listOf(Experience(id = "E", ingestions = listOf(Ingestion(id = "A", substanceName = "Café")), modifiedAt = 9000)))
        val server = JournalDB(listOf(Experience(id = "E", ingestions = listOf(Ingestion(id = "B", substanceName = "Thé")), modifiedAt = 8000)))
        assertEquals(setOf("A", "B"), mergeJournals(local, server, lastSync = 1000).db.experiences.single().ingestions.map { it.id }.toSet())
    }

    @Test fun nothingToSendWhenServerIsUpToDate() {
        val db = JournalDB.from(JSONObject(newerJournal))
        assertTrue(!mergeJournals(db, JournalDB.from(JSONObject(newerJournal)), lastSync = null).localContributed)
    }

    @Test fun toleranceKeepsOneLinePerSubstanceAndCustomDelay() {
        val local = JournalDB(tolerance = listOf(ToleranceEntry("local-id", "Café", "2026-12-20", 14)))
        val server = JournalDB(tolerance = listOf(ToleranceEntry("srv-id", "café", "2026-12-19", 30), ToleranceEntry("dup", "Café", "2026-12-01", 14)))
        val t = mergeJournals(local, server, null).db.tolerance.single()
        assertEquals("srv-id", t.id)
        assertEquals(30, t.resetDays)
    }

    /** L'iPhone écrit « twoplus », les premières versions Android « ++ » : même niveau des deux côtés. */
    @Test fun shulginLevelsAreSharedWithIPhone() {
        val e = Experience.from(JSONObject("""{"id":"E","shulgin":"++","shulginLog":[{"time":"2026-12-20T21:00:00.000Z","level":"twoplus"},{"time":"2026-12-20T22:00:00.000Z","level":"-"}]}"""))
        assertEquals("twoplus", e.shulgin)
        assertEquals(listOf("++", "–"), e.shulginLog.map { it.symbol })
        assertEquals("twoplus", e.toJson().getString("shulgin"))
    }

    @Test fun readsIntervalMusicAndHeartRate() {
        val e = Experience.from(JSONObject("""{"id":"E","ingestions":[{"id":"I","substanceName":"Bière","ingestionTime":"2026-12-20T21:00:00.000Z","endTime":"2026-12-20T21:30:00.000Z"}],
            "tracks":[{"id":"T","provider":"apple","title":"Titre","artist":"Artiste","url":"https://exemple.test"}],
            "heartRate":[{"time":"2026-12-20T21:10:00.000Z","bpm":92},{"time":"2026-12-20T21:00:00.000Z","bpm":80},{"time":"","bpm":0}]}"""))
        assertEquals(30 * 60_000L, e.ingestions.single().let { it.endTime!! - it.ingestionTime })
        assertEquals("Artiste", e.sessionTracks.single().subtitle)
        assertEquals(listOf(80, 92), e.heartPoints.map { it.bpm })
        assertEquals("2026-12-20T21:30:00.000Z", e.toJson().getJSONArray("ingestions").getJSONObject(0).getString("endTime"))
    }

    @Test fun mergeKeepsNewestAndDeletions() {
        val base = Experience(id = "A", title = "local", modifiedAt = 2000)
        val remoteNewer = base.copy(title = "remote", modifiedAt = 3000)
        val merged = mergeJournals(JournalDB(listOf(base)), JournalDB(listOf(remoteNewer, Experience(id = "B"))), lastSync = 1000).db
        assertEquals("remote", merged.experiences.first { it.id == "A" }.title)
        assertEquals(2, merged.experiences.size)

        // Modifiée ici après la dernière synchro et plus récente : on garde la version locale.
        val localNewer = base.copy(title = "edited offline", modifiedAt = 5000)
        val m2 = mergeJournals(JournalDB(listOf(localNewer)), JournalDB(listOf(base.copy(modifiedAt = 4000))), lastSync = 1000)
        assertEquals("edited offline", m2.db.experiences.single().title)
        assertTrue(m2.localContributed)

        // Une suppression faite d'un côté ne revient pas.
        val m3 = mergeJournals(JournalDB(emptyList(), deleted = listOf("A")), JournalDB(listOf(base)), lastSync = 1000).db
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
