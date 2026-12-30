package com.takohelp.takologs.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Formats d'export du journal, les mêmes que sur iPhone (Core/Exporters.swift). */
enum class ExportFormat(private val fr: String, private val en: String, private val file: String, val mime: String) {
    TAKOLOGS("TakoLogs (.json)", "TakoLogs (.json)", "TakoLogs-%s.json", "application/json"),
    PSYCHONAUTWIKI("PsychonautWiki Journal (.json)", "PsychonautWiki Journal (.json)", "TakoLogs-PsychonautWiki-%s.json", "application/json"),
    PIRU("Piru (.json)", "Piru (.json)", "TakoLogs-Piru-%s.json", "application/json"),
    CSV("Tableur (.csv)", "Spreadsheet (.csv)", "TakoLogs-%s.csv", "text/csv");

    val label: String get() = tl(fr, en)
    val fileName: String get() = file.format(ISO.day(System.currentTimeMillis()))
}

object JournalExporter {
    fun text(f: ExportFormat, journal: JournalStore, custom: List<CustomSubstance>): String = when (f) {
        ExportFormat.TAKOLOGS -> journal.exportJSON()
        ExportFormat.CSV -> journal.exportCSV()
        ExportFormat.PSYCHONAUTWIKI -> psychonautWiki(journal.experiences, custom).toString(2)
        ExportFormat.PIRU -> piru(journal.experiences).toString(2)
    }

    private fun <T> List<T>.json(f: (T) -> Any): JSONArray = JSONArray().also { a -> forEach { a.put(f(it)) } }

    private val pwRoutes = mapOf(
        "Orale" to "ORAL", "Sublinguale" to "SUBLINGUAL", "Buccale" to "BUCCAL", "Insufflée" to "INSUFFLATED", "Rectale" to "RECTAL", "Transdermique" to "TRANSDERMAL", "Sous-cutanée" to "SUBCUTANEOUS",
        "Intramusculaire" to "INTRAMUSCULAR", "Intraveineuse" to "INTRAVENOUS", "Fumée" to "SMOKED", "Vaporisée" to "SMOKED", "Inhalée" to "INHALED",
    )
    private val pwRatings = mapOf("minus" to "MINUS", "plusminus" to "PLUS_MINUS", "plus" to "PLUS", "twoplus" to "TWO_PLUS", "threeplus" to "THREE_PLUS", "fourplus" to "FOUR_PLUS")

    fun psychonautWiki(exps: List<Experience>, custom: List<CustomSubstance>): JSONObject {
        val companions = linkedSetOf<String>()
        val list = exps.json { e ->
            JSONObject().put("title", e.title).put("text", e.notes).put("creationDate", e.experienceDate).put("sortDate", e.sortedIngestions.firstOrNull()?.ingestionTime ?: e.experienceDate).put("isFavorite", false)
                .put("ingestions", e.sortedIngestions.json { i ->
                    companions += i.substanceName
                    JSONObject().put("substanceName", i.substanceName).put("time", i.ingestionTime).put("creationDate", i.ingestionTime).put("administrationRoute", pwRoutes[Route.normalize(i.route)] ?: "ORAL")
                        .put("units", i.doseUnit).put("isDoseAnEstimate", false).put("notes", i.notes).apply { i.dose?.let { put("dose", it) } }
                })
                .put("ratings", e.shulginLog.mapNotNull { r -> pwRatings[r.level]?.let { it to r.time } }.json { (o, t) -> JSONObject().put("option", o).put("time", t).put("creationDate", t) })
                .put("timedNotes", e.timedNotes.json { n -> JSONObject().put("note", n.text).put("time", n.time).put("creationDate", n.time).put("color", "BLUE").put("isPartOfTimeline", true) })
        }
        return JSONObject().put("experiences", list).put("substanceCompanions", companions.toList().json { JSONObject().put("substanceName", it).put("color", "BLUE") })
            .put("customSubstances", custom.json { JSONObject().put("name", it.name).put("units", it.unit).put("description", it.description) }).put("customUnits", JSONArray())
    }

    private val piruRoutes = mapOf(
        "Orale" to "oral", "Sublinguale" to "sublingual", "Buccale" to "buccal", "Insufflée" to "insufflation", "Inhalée" to "inhalation", "Fumée" to "inhalation", "Vaporisée" to "inhalation",
        "Intraveineuse" to "intravenous", "Intramusculaire" to "intramuscular", "Sous-cutanée" to "subcutaneous", "Transdermique" to "transdermal", "Rectale" to "rectal",
    )

    private fun uuid(id: String): String = runCatching { UUID.fromString(id).toString() }.getOrElse { UUID.randomUUID().toString() }.uppercase()

    fun piru(exps: List<Experience>): JSONObject {
        val colors = linkedMapOf<String, String>()
        val sessions = exps.json { e ->
            JSONObject().put("id", uuid(e.id)).put("startDate", e.sortedIngestions.firstOrNull()?.ingestionTime ?: e.experienceDate).put("title", e.title).put("note", e.notes)
                .put("doses", e.sortedIngestions.json { i ->
                    i.color?.let { colors[i.substanceName] = it }
                    JSONObject().put("id", uuid(i.id)).put("substance", i.substanceName).put("amount", i.dose ?: 0.0).put("unit", i.doseUnit).put("route", piruRoutes[Route.normalize(i.route)] ?: "oral").put("timestamp", i.ingestionTime)
                })
                .put("notes", e.timedNotes.json { n -> JSONObject().put("id", uuid("")).put("timestamp", n.time).put("text", n.text).put("descriptors", JSONArray()).put("kind", "note") })
        }
        return JSONObject().put("piruExportVersion", 2).put("appVersion", "TakoLogs Android").put("exportedAt", System.currentTimeMillis()).put("sessions", sessions).put("orphanDoses", JSONArray())
            .put("dailyDoseItems", JSONArray()).put("substanceColors", colors.toList().json { (s, c) -> JSONObject().put("substance", s).put("hexColor", c) }).put("favorites", JSONArray()).put("customSubstances", JSONArray())
    }

    /** Lit un export Piru : ses séances, et ses prises isolées regroupées par jour. */
    fun fromPiru(o: JSONObject): List<Experience> {
        fun dose(d: JSONObject, exp: String): Ingestion? = d.str("substance")?.takeIf { it.isNotBlank() }?.let { s ->
            Ingestion(
                id = d.str("id") ?: newId(), substanceName = s, route = Route.normalize(piruRoutes.entries.firstOrNull { it.value == d.str("route") }?.key ?: "Orale"), dose = d.dbl("amount")?.takeIf { it > 0 }, doseUnit = d.str("unit") ?: "mg",
                ingestionTime = d.date("timestamp") ?: System.currentTimeMillis(), notes = d.str("note") ?: "", experienceId = exp,
            )
        }
        val sessions = o.optJSONArray("sessions").mapObjects { s ->
            val id = s.str("id") ?: newId()
            val doses = s.optJSONArray("doses").mapObjects { dose(it, id) }
            val start = s.date("startDate") ?: doses.minOfOrNull { it.ingestionTime } ?: System.currentTimeMillis()
            Experience(id = id, title = s.str("title") ?: "", experienceDate = start, notes = s.str("note") ?: "", ingestions = doses,
                timedNotes = s.optJSONArray("notes").mapObjects { n -> n.str("text")?.takeIf { it.isNotBlank() }?.let { TimedNote(time = n.date("timestamp") ?: start, text = it) } })
        }
        val alone = o.optJSONArray("orphanDoses").mapObjects { dose(it, "") }.groupBy { ISO.day(it.ingestionTime) }.map { (_, l) ->
            val id = newId()
            Experience(id = id, title = "", experienceDate = l.minOf { it.ingestionTime }, ingestions = l.map { it.copy(experienceId = id) })
        }
        return sessions + alone
    }
}
