package com.takohelp.takologs.core

import kotlin.math.roundToInt

// Café par marque / format et formes de cannabis : mêmes valeurs que l'app iOS 60 (IntakePresets.swift).

/** Une boisson caféinée avec sa teneur publiée, `lo`…`hi` en mg par tasse ou portion. */
data class CoffeeChoice(val group: String, val name: String, val lo: Double, val hi: Double, val emoji: String = "☕️") {
    val mid: Double get() = (lo + hi) / 2
    val label: String get() = if (lo == hi) "${fmtNumber(lo)} mg" else "${fmtNumber(lo)}–${fmtNumber(hi)} mg"

    fun dose(cups: Int): Double = (mid * cups).roundToInt().toDouble()

    /** Étiquette ajoutée à la note : « ☕️ 2 × Starbucks Americano Tall ». */
    fun tag(cups: Int): String = "$emoji $cups × " + (if (group == classic) "" else "$group ") + name

    companion object {
        private val classic get() = tl("Classique", "Classic")

        /**
         * Valeurs publiées : EFSA (expresso 60 ml = 80 mg, filtre 200 ml = 90 mg, thé noir 220 ml = 50 mg, cola 355 ml = 40 mg),
         * FAQ Nespresso, Starbucks (tailles américaines, 75 mg par shot d'expresso).
         */
        val all: List<CoffeeChoice>
            get() = listOf(
                CoffeeChoice(classic, tl("Expresso (60 ml)", "Espresso (60 ml)"), 80.0, 80.0),
                CoffeeChoice(classic, tl("Double expresso", "Double espresso"), 160.0, 160.0),
                CoffeeChoice(classic, tl("Filtre · tasse 200 ml", "Filter · 200 ml cup"), 90.0, 90.0),
                CoffeeChoice(classic, tl("Filtre · mug 300 ml", "Filter · 300 ml mug"), 135.0, 135.0),
                CoffeeChoice(classic, tl("Décaféiné", "Decaf"), 2.0, 7.0),
                CoffeeChoice(classic, tl("Thé noir (220 ml)", "Black tea (220 ml)"), 50.0, 50.0, "🫖"),
                CoffeeChoice(classic, tl("Cola (canette 355 ml)", "Cola (355 ml can)"), 40.0, 40.0, "🥤"),
                CoffeeChoice("Nespresso Original", tl("Capsule Original", "Original capsule"), 50.0, 100.0),
                CoffeeChoice("Nespresso Original", "Kazaar", 120.0, 120.0),
                CoffeeChoice("Nespresso Vertuo", "Espresso", 60.0, 150.0),
                CoffeeChoice("Nespresso Vertuo", "Gran Lungo", 120.0, 200.0),
                CoffeeChoice("Nespresso Vertuo", "Mug", 130.0, 200.0),
                CoffeeChoice("Nespresso Vertuo", tl("Carafe (capsule entière)", "Carafe (whole capsule)"), 230.0, 250.0),
                CoffeeChoice("Starbucks", tl("Shot d'expresso", "Espresso shot"), 75.0, 75.0),
                CoffeeChoice("Starbucks", "Americano Tall", 150.0, 150.0),
                CoffeeChoice("Starbucks", "Americano Grande", 225.0, 225.0),
                CoffeeChoice("Starbucks", "Americano Venti", 300.0, 300.0),
                CoffeeChoice("Starbucks", tl("Filtre Pike Place Tall", "Pike Place Tall"), 235.0, 235.0),
                CoffeeChoice("Starbucks", tl("Filtre Pike Place Grande", "Pike Place Grande"), 310.0, 310.0),
                CoffeeChoice("Starbucks", tl("Filtre Pike Place Venti", "Pike Place Venti"), 410.0, 410.0),
            )
        private val emojis = listOf("☕️", "🫖", "🥤")

        /** Remplace l'étiquette café précédente sans toucher au reste de la note. */
        fun retag(notes: String, tag: String): String = replaceTag(notes, tag, emojis)
    }
}

/** Forme de cannabis. Puissance qualitative seulement : la teneur en THC varie énormément d'un produit à l'autre. */
data class CannabisForm(val name: String, val detail: String, val potency: Int, val route: String, val tip: String) {
    val potencyLabel: String
        get() = when (potency) {
            1 -> tl("Puissance faible", "Low potency")
            2 -> tl("Puissance variable", "Variable potency")
            3 -> tl("Puissance élevée", "High potency")
            else -> tl("Puissance très élevée", "Very high potency")
        }

    companion object {
        val slugs = setOf("cannabis", "thc", "cannabis-oil")

        fun retag(notes: String, form: CannabisForm): String = replaceTag(notes, "🌿 " + form.name, listOf("🌿"))

        val all: List<CannabisForm>
            get() = listOf(
                CannabisForm(tl("Herbe", "Flower"), tl("Fleurs séchées", "Dried flowers"), 2, "Fumée",
                    tl("La teneur change beaucoup d'une variété à l'autre.", "Strength varies a lot between strains.")),
                CannabisForm(tl("Résine", "Hash"), tl("Résine classique (shit)", "Regular hash"), 3, "Fumée",
                    tl("Souvent coupée ou plus forte qu'annoncé.", "Often cut, or stronger than claimed.")),
                CannabisForm(tl("3x filtré", "3x filtered"), tl("Tamisage à sec, filtré trois fois", "Dry sift, filtered three times"), 4, "Fumée",
                    tl("Très concentré : une petite quantité suffit, attends avant de reprendre.", "Very concentrated: a little goes a long way, wait before more.")),
                CannabisForm(tl("Mousse", "Mousse"), tl("Résine très pure, texture mousseuse", "Very pure hash, foamy texture"), 4, "Fumée",
                    tl("Très concentré : une petite quantité suffit, attends avant de reprendre.", "Very concentrated: a little goes a long way, wait before more.")),
                CannabisForm(tl("Ice / au micron", "Ice / micron"), tl("Tamisage à l'eau glacée : 25u, 45u, 73u, 90u, 120u…", "Ice-water hash: 25u, 45u, 73u, 90u, 120u…"), 4, "Fumée",
                    tl("Les tamis fins (45u–90u) donnent la résine la plus forte.", "Mid-size sieves (45u–90u) give the strongest hash.")),
                CannabisForm(tl("Pollen / kif", "Kief"), tl("Trichomes en poudre", "Powdered trichomes"), 3, "Fumée",
                    tl("Plus fort que l'herbe dont il vient.", "Stronger than the flower it comes from.")),
                CannabisForm(tl("Extraits", "Extracts"), "Wax, shatter, rosin, BHO", 4, "Vaporisée",
                    tl("Concentration extrême : risque d'angoisse et de malaise même pour les habitués.", "Extreme strength: anxiety and fainting risk even for regular users.")),
                CannabisForm(tl("Vape THC", "THC vape"), tl("Cartouche ou huile", "Cartridge or oil"), 4, "Vaporisée",
                    tl("Méfie-toi des cartouches d'origine inconnue (cannabinoïdes de synthèse).", "Beware of cartridges of unknown origin (synthetic cannabinoids).")),
                CannabisForm(tl("Comestible", "Edible"), tl("Space cake, bonbons, beurre", "Space cake, gummies, butter"), 3, "Orale",
                    tl("Effets après 30 min à 2 h et bien plus longs : n'en reprends pas trop tôt.", "Kicks in after 30 min to 2 h and lasts much longer: don't take more too soon.")),
                CannabisForm(tl("CBD / faible THC", "CBD / low THC"), tl("Fleurs ou résine CBD", "CBD flower or hash"), 1, "Fumée",
                    tl("Peut contenir un peu de THC (dépistage possible).", "May contain some THC (can show up on tests).")),
            )
    }
}

private fun replaceTag(notes: String, tag: String, prefixes: List<String>): String =
    (listOf(tag) + notes.split("\n").filter { l -> l.isNotBlank() && prefixes.none(l::startsWith) }).joinToString("\n")

/** Une saisie à reprendre : préremplit le formulaire, n'enregistre jamais rien toute seule. */
data class QuickEntry(val substance: Substance?, val name: String, val dose: Double?, val unit: String, val route: String, val isLast: Boolean)

/** Dernière prise des 90 derniers jours, puis les substances les plus notées avec leur dernière dose (8 au plus). */
fun quickEntries(experiences: List<Experience>, catalog: Catalog, now: Long = System.currentTimeMillis()): List<QuickEntry> {
    val all = experiences.flatMap { it.ingestions }.filter { it.substanceName.isNotBlank() && it.ingestionTime <= now }.sortedBy { it.ingestionTime }
    val last = all.lastOrNull()?.takeIf { now - it.ingestionTime < 90L * 86_400_000 }
    fun sub(i: Ingestion) = catalog.substance(i.slug) ?: catalog.find(i.substanceName)
    fun entry(i: Ingestion, isLast: Boolean) = sub(i).let { QuickEntry(it, it?.name ?: i.substanceName, i.dose, i.doseUnit, Route.normalize(i.route), isLast) }
    val frequent = all.groupBy { i -> sub(i)?.slug ?: norm(i.substanceName) }.entries
        .sortedWith(compareByDescending<Map.Entry<String, List<Ingestion>>> { it.value.size }.thenByDescending { it.value.last().ingestionTime })
    val lastKey = last?.let { sub(it)?.slug ?: norm(it.substanceName) }
    return listOfNotNull(last?.let { entry(it, true) }) +
        frequent.filter { it.key != lastKey }.take(if (last == null) 8 else 7).map { entry(it.value.last(), false) }
}
