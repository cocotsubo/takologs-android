package com.takohelp.takologs.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

/** Journaux inventés : démonstration (sobre) et leurre (vitamines, café). Mêmes contenus que sur iPhone. */
object FakeJournals {
    private class Item(val name: String, val dose: Double, val unit: String, val route: String, val hour: Int, val note: String = "")

    private val morning = listOf(
        Item("Caféine", 80.0, "mg", "Orale", 8, "Expresso du matin"),
        Item("Caféine", 120.0, "mg", "Orale", 9, "Grand café filtre"),
        Item("L-Theanine", 200.0, "mg", "Orale", 9, "Avec le café, pour éviter la nervosité"),
    )
    private val afternoon = listOf(
        Item("Caféine", 45.0, "mg", "Orale", 15, "Thé vert"),
        Item("Paracétamol", 1000.0, "mg", "Orale", 14, "Mal de tête, beaucoup d’écran"),
        Item("Ibuprofen", 400.0, "mg", "Orale", 13, "Courbatures après le sport, en mangeant"),
        Item("Nicotine polacrilex", 2.0, "mg", "Orale", 16, "Gomme de sevrage tabagique"),
    )
    private val evening = listOf(
        Item("Alcool", 1.0, "verre", "Orale", 20, "Un verre de vin au dîner"),
        Item("CBD", 10.0, "mg", "Sublinguale", 21, "Huile CBD, pour décompresser"),
        Item("Melatonin", 1.0, "mg", "Orale", 23, "Décalage horaire"),
    )
    private val notes = listOf(
        "Bonne nuit, réveil en forme.", "Journée chargée, j’ai limité le café après 16 h.", "Pause écran, balade de 30 min.",
        "Hydratation : 2 L d’eau aujourd’hui.", "Dîner entre amis, un seul verre et de l’eau à côté.", "Séance de sport, étirements.",
        "Objectif : pas de café après 15 h cette semaine.", "Plus de cigarette depuis 12 jours 💪",
    )
    private val vitamins = listOf(
        Item("Caféine", 95.0, "mg", "Orale", 8), Item("Caféine", 150.0, "mg", "Orale", 14), Item("Vitamine D", 1000.0, "UI", "Orale", 9),
        Item("Magnésium", 300.0, "mg", "Orale", 21), Item("Oméga 3", 1000.0, "mg", "Orale", 12), Item("Vitamine C", 500.0, "mg", "Orale", 10),
        Item("Mélatonine", 1.0, "mg", "Sublinguale", 23), Item("L-Théanine", 200.0, "mg", "Orale", 15), Item("Zinc", 15.0, "mg", "Orale", 9),
    )
    private val routine = listOf("Bien dormi.", "Journée chargée, café en plus.", "Routine du matin.", "Sport en fin de journée.")

    fun demo(days: Int = 45, now: Long = System.currentTimeMillis()): JournalDB = build(days, now, 45, { day ->
        buildList {
            add(morning.random())
            if (Random.nextInt(3) == 0) add(afternoon.random())
            if (day.dayOfWeek == DayOfWeek.FRIDAY || day.dayOfWeek == DayOfWeek.SATURDAY || Random.nextInt(5) == 0) add(evening.random())
        }
    }) { e ->
        e.copy(
            feeling = Random.nextInt(3, 6), favorite = Random.nextInt(8) == 0, location = listOf("Maison", "Bureau", "Chez des amis", "Café du coin", "").random(),
            timedNotes = if (Random.nextInt(3) == 0) listOf(TimedNote(time = e.lastActivity + 3_600_000, text = notes.random())) else emptyList(),
        )
    }

    fun decoy(days: Int = 75, now: Long = System.currentTimeMillis()): JournalDB = build(days, now, 50, { List(Random.nextInt(1, 4)) { vitamins.random() } }) { e ->
        if (Random.nextInt(5) == 0) e.copy(notes = routine.random()) else e
    }

    private fun build(days: Int, now: Long, minutes: Int, pick: (LocalDate) -> List<Item>, finish: (Experience) -> Experience): JournalDB {
        val zone = ZoneId.systemDefault()
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return JournalDB((days downTo 0).mapNotNull { back ->
            val day = today.minusDays(back.toLong())
            val id = newId()
            val doses = pick(day).map { i ->
                val at = day.atTime(LocalTime.of(i.hour, Random.nextInt(minutes))).atZone(zone).toInstant().toEpochMilli()
                Ingestion(experienceId = id, substanceName = i.name, route = i.route, dose = i.dose, doseUnit = i.unit, ingestionTime = at, notes = i.note)
            }.filter { it.ingestionTime <= now }.sortedBy { it.ingestionTime }
            if (doses.isEmpty()) return@mapNotNull null
            val at = doses.first().ingestionTime
            finish(Experience(id, L10n.longDate(at), at, ingestions = doses, modifiedAt = at))
        })
    }
}
