package com.takohelp.takologs.core

import java.time.LocalDate

/** Astuces courtes (envie de consommer, réduction des risques), les mêmes que dans l'app iPhone. */
class Tip(val id: String, val kind: Kind, val emoji: String, private val fr: String, private val frBody: String, private val en: String, private val enBody: String) {
    enum class Kind { CRAVING, RDR }
    val title: String get() = tl(fr, en)
    val body: String get() = tl(frBody, enBody)
}

object Tips {
    val all = listOf(
        Tip("c-wave", Tip.Kind.CRAVING, "🌊", "Surfer sur la vague", "Une envie monte, culmine puis redescend, souvent en 15 à 30 minutes. Observe-la sans agir : note son intensité de 1 à 10 toutes les 5 minutes.",
            "Urge surfing", "A craving rises, peaks and fades, often within 15–30 minutes. Watch it without acting: rate it 1–10 every 5 minutes."),
        Tip("c-delay", Tip.Kind.CRAVING, "⏳", "La règle des 15 minutes", "Décide de reporter de 15 minutes. Mets un minuteur, fais autre chose, puis réévalue. Souvent l’envie a baissé.",
            "The 15-minute rule", "Decide to wait 15 minutes. Set a timer, do something else, then reassess. Often the urge has dropped."),
        Tip("c-halt", Tip.Kind.CRAVING, "🛑", "HALT : faim, colère, solitude, fatigue", "Beaucoup d’envies viennent d’un besoin de base. As-tu faim, es-tu en colère, seul·e ou fatigué·e ? Réponds d’abord à ce besoin.",
            "HALT: hungry, angry, lonely, tired", "Many urges come from a basic need. Are you hungry, angry, lonely or tired? Meet that need first."),
        Tip("c-breath", Tip.Kind.CRAVING, "🫁", "Respiration 4-4-6", "Inspire 4 s, bloque 4 s, expire 6 s, pendant 3 minutes. L’expiration longue calme le système nerveux.",
            "4-4-6 breathing", "Breathe in 4 s, hold 4 s, out 6 s, for 3 minutes. The long exhale calms your nervous system."),
        Tip("c-call", Tip.Kind.CRAVING, "📞", "Parler à quelqu’un", "Un message ou un appel à une personne de confiance suffit souvent à casser la boucle. Drogues Info Service : 0 800 23 13 13 (gratuit, anonyme).",
            "Talk to someone", "A text or call to someone you trust often breaks the loop. Find a local helpline if you need one."),
        Tip("c-move", Tip.Kind.CRAVING, "🚶", "Bouger 10 minutes", "Marche, escaliers, douche froide : changer d’état physique fait baisser l’intensité de l’envie.",
            "Move for 10 minutes", "Walk, stairs, a cold shower: changing your physical state lowers the urge."),
        Tip("c-trigger", Tip.Kind.CRAVING, "🧭", "Repérer le déclencheur", "Lieu, personne, heure, émotion ? Note-le dans TakoLogs : repérer tes déclencheurs aide à les éviter ou à s’y préparer.",
            "Spot the trigger", "Place, person, time, emotion? Note it in TakoLogs: knowing your triggers helps you avoid or prepare for them."),
        Tip("c-why", Tip.Kind.CRAVING, "💬", "Relire tes raisons", "Écris (ou relis) pourquoi tu veux réduire ou faire une pause. Les avoir sous les yeux aide au moment critique.",
            "Reread your reasons", "Write (or reread) why you want to cut down or take a break. Having them in front of you helps at the critical moment."),
        Tip("c-access", Tip.Kind.CRAVING, "🔒", "Mettre de la distance", "Rendre le produit moins accessible (le confier, ne pas en racheter) diminue fortement les prises impulsives.",
            "Add distance", "Making the substance harder to reach (give it to someone, don’t restock) strongly reduces impulsive use."),
        Tip("c-kind", Tip.Kind.CRAVING, "🤍", "Pas de culpabilité", "Un écart n’efface pas tes progrès. Note ce qui s’est passé, sans te juger, et repars.",
            "No guilt", "A slip doesn’t erase your progress. Note what happened, without judgement, and carry on."),
        Tip("r-test", Tip.Kind.RDR, "🧪", "Teste ton produit", "Les analyses trouvent régulièrement autre chose que prévu (cathinones, nitazènes…). Utilise un service d’analyse ou des réactifs.",
            "Test your substance", "Lab tests regularly find something else (cathinones, nitazenes…). Use a drug-checking service or reagents."),
        Tip("r-low", Tip.Kind.RDR, "🪶", "Commence bas, attends", "Nouvelle substance, nouveau lot ou pause longue : commence par une dose légère et attends le pic avant de redoser.",
            "Start low, go slow", "New substance, new batch or long break: start light and wait for the peak before redosing."),
        Tip("r-scale", Tip.Kind.RDR, "⚖️", "Utilise une balance", "Une balance au milligramme évite les erreurs de dosage à l’œil, surtout pour les substances puissantes.",
            "Use a scale", "A milligram scale avoids eyeballing errors, especially with potent substances."),
        Tip("r-mix", Tip.Kind.RDR, "⚠️", "Attention aux mélanges", "Dépresseurs ensemble (alcool, GHB, benzos, opioïdes) = risque d’arrêt respiratoire. Vérifie les interactions dans TakoLogs.",
            "Mind the mixes", "Depressants together (alcohol, GHB, benzos, opioids) = risk of stopped breathing. Check interactions in TakoLogs."),
        Tip("r-water", Tip.Kind.RDR, "💧", "Hydratation mesurée", "En soirée stimulante : environ 250 mL d’eau par heure en dansant, moins au repos. Plus n’est pas plus sûr.",
            "Measured hydration", "On stimulants: about 250 mL of water per hour while dancing, less at rest. More is not safer."),
        Tip("r-heat", Tip.Kind.RDR, "🌡️", "Fais des pauses au frais", "Chaleur + stimulants = surchauffe. Sors prendre l’air régulièrement.",
            "Take cool breaks", "Heat + stimulants = overheating. Step out for fresh air regularly."),
        Tip("r-sitter", Tip.Kind.RDR, "🧑‍🤝‍🧑", "Jamais seul·e", "Une personne sobre à proximité change tout en cas de problème, surtout avec les dépresseurs et les psychédéliques.",
            "Never alone", "A sober person nearby changes everything if something goes wrong, especially with depressants and psychedelics."),
        Tip("r-naloxone", Tip.Kind.RDR, "💉", "Naloxone à portée", "Avec des opioïdes (ou un risque de contamination), garde de la naloxone et apprends à l’utiliser.",
            "Keep naloxone nearby", "With opioids (or contamination risk), keep naloxone and learn how to use it."),
        Tip("r-gear", Tip.Kind.RDR, "🧻", "Matériel personnel", "Ne partage pas pailles, pipes ou seringues : hépatites et VIH se transmettent ainsi. Les CAARUD en donnent gratuitement.",
            "Your own gear", "Don’t share straws, pipes or needles: hepatitis and HIV spread that way. Harm-reduction services give them for free."),
        Tip("r-space", Tip.Kind.RDR, "📅", "Espace les prises", "La tolérance et la neurotoxicité augmentent avec la fréquence. TakoLogs suit ta tolérance dans l’onglet Journal.",
            "Space it out", "Tolerance and neurotoxicity rise with frequency. TakoLogs tracks your tolerance in the Journal tab."),
        Tip("r-drive", Tip.Kind.RDR, "🚗", "Pas de volant", "Attends d’être complètement redescendu·e, et le lendemain pour beaucoup de substances.",
            "Don’t drive", "Wait until you’re fully sober, often the next day for many substances."),
        Tip("r-sleep", Tip.Kind.RDR, "😴", "Récupérer", "Après une session : manger, boire, dormir. Évite de redoser pour « remonter ».",
            "Recover", "After a session: eat, drink, sleep. Avoid redosing to “come back up”."),
        Tip("r-emergency", Tip.Kind.RDR, "🚑", "Signes d’urgence", "Douleur thoracique, respiration lente, confusion, perte de conscience, température très élevée : appelle le 15 ou le 112.",
            "Emergency signs", "Chest pain, slow breathing, confusion, unconsciousness, very high temperature: call emergency services."),
    )

    /** Astuce du jour, stable pour une date donnée. */
    fun ofTheDay(day: LocalDate = LocalDate.now(), kind: Tip.Kind? = null): Tip =
        all.filter { kind == null || it.kind == kind }.let { it[Math.floorMod(day.toEpochDay() + 719_163, it.size.toLong()).toInt()] }
}
