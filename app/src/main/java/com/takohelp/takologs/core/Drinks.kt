package com.takohelp.takologs.core

/** Contenant : un nom et un volume. */
data class DrinkFormat(val name: String, val ml: Double)

/** Alcool versé dans un mélange. */
data class DrinkPart(val ml: Double, val abv: Double)

enum class DrinkKind(private val fr: String, private val en: String) {
    BEER("Bières & cidres", "Beers & ciders"), WINE("Vins", "Wines"), SPIRIT("Spiritueux", "Spirits"), COCKTAIL("Cocktails & mélanges", "Cocktails & mixes");

    val label get() = tl(fr, en)
    /** Degrés proposés au réglage. */
    val degrees: ClosedFloatingPointRange<Float> get() = when (this) { SPIRIT -> 15f..75f; WINE -> 5f..22f; else -> 0.5f..14f }
}

/** Boisson alcoolisée : `recipe` donne l'alcool d'un cocktail, sinon le degré `abv` s'applique au volume entier. Mêmes valeurs que l'app iPhone. */
data class AlcoholDrink(
    val id: String, val emoji: String, val name: String, val kind: DrinkKind, val abv: Double, val formats: List<DrinkFormat>,
    val recipe: List<DrinkPart> = emptyList(), val note: String? = null,
) {
    /** Grammes d'alcool pur (densité 0,789). Le premier format est celui de la recette. */
    fun grams(format: DrinkFormat, degree: Double = abv): Double =
        if (recipe.isEmpty()) format.ml * degree / 100 * 0.789 else recipe.sumOf { it.ml * it.abv / 100 * 0.789 } * format.ml / formats.first().ml

    companion object {
        /** Un verre standard français. */
        const val STANDARD = 10.0

        /** Remplace la ligne « boisson » de la note, sans toucher au reste. */
        fun retag(notes: String, line: String): String = replaceDrink(notes, line, all.map { it.emoji })

        val all: List<AlcoholDrink> get() {
            val shot = DrinkFormat("Shot (4 cl)", 40.0)
            val tumbler = DrinkFormat(tl("Verre (2,5 cl, bar)", "Bar measure (2.5 cl)"), 25.0)
            val doubleShot = DrinkFormat("Double (8 cl)", 80.0)
            return listOf(
                AlcoholDrink("beer", "🍺", tl("Bière blonde", "Lager"), DrinkKind.BEER, 5.0, listOf(DrinkFormat(tl("Demi (25 cl)", "Half (25 cl)"), 250.0), DrinkFormat(tl("Canette (33 cl)", "Can (33 cl)"), 330.0), DrinkFormat(tl("Pinte (50 cl)", "Pint (50 cl)"), 500.0), DrinkFormat(tl("Grande canette (50 cl)", "Tall can (50 cl)"), 500.0))),
                AlcoholDrink("strongbeer", "🍺", tl("Bière forte / IPA", "Strong beer / IPA"), DrinkKind.BEER, 8.0, listOf(DrinkFormat(tl("Bouteille (33 cl)", "Bottle (33 cl)"), 330.0), DrinkFormat(tl("Pinte (50 cl)", "Pint (50 cl)"), 500.0))),
                AlcoholDrink("cider", "🍏", tl("Cidre", "Cider"), DrinkKind.BEER, 4.5, listOf(DrinkFormat(tl("Bolée (25 cl)", "Bowl (25 cl)"), 250.0), DrinkFormat(tl("Bouteille (33 cl)", "Bottle (33 cl)"), 330.0))),
                AlcoholDrink("wine", "🍷", tl("Vin rouge / blanc / rosé", "Wine"), DrinkKind.WINE, 12.5, listOf(DrinkFormat(tl("Verre (12,5 cl)", "Glass (12.5 cl)"), 125.0), DrinkFormat(tl("Grand verre (17 cl)", "Large glass (17 cl)"), 170.0), DrinkFormat(tl("Bouteille (75 cl)", "Bottle (75 cl)"), 750.0))),
                AlcoholDrink("champagne", "🥂", tl("Champagne / Prosecco", "Champagne / Prosecco"), DrinkKind.WINE, 12.0, listOf(DrinkFormat(tl("Flûte (10 cl)", "Flute (10 cl)"), 100.0), DrinkFormat(tl("Bouteille (75 cl)", "Bottle (75 cl)"), 750.0))),
                AlcoholDrink("porto", "🍷", tl("Porto / Martini / Apéritif", "Port / vermouth"), DrinkKind.WINE, 18.0, listOf(DrinkFormat(tl("Verre (7 cl)", "Glass (7 cl)"), 70.0))),
                AlcoholDrink("vodka", "🍸", "Vodka", DrinkKind.SPIRIT, 40.0, listOf(shot, tumbler, doubleShot)),
                AlcoholDrink("whisky", "🥃", "Whisky", DrinkKind.SPIRIT, 40.0, listOf(DrinkFormat(tl("Dose (4 cl)", "Measure (4 cl)"), 40.0), tumbler, doubleShot)),
                AlcoholDrink("tequila", "🌵", "Tequila", DrinkKind.SPIRIT, 38.0, listOf(shot, tumbler, doubleShot)),
                AlcoholDrink("rum", "🏴‍☠️", tl("Rhum", "Rum"), DrinkKind.SPIRIT, 40.0, listOf(shot, tumbler, doubleShot)),
                AlcoholDrink("rhumagricole", "🌴", tl("Rhum agricole", "Rhum agricole"), DrinkKind.SPIRIT, 50.0, listOf(shot, tumbler)),
                AlcoholDrink("gin", "🫒", "Gin", DrinkKind.SPIRIT, 40.0, listOf(shot, tumbler, doubleShot)),
                AlcoholDrink("pastis", "🌿", "Pastis", DrinkKind.SPIRIT, 45.0, listOf(DrinkFormat(tl("Dose (2 cl) + eau", "2 cl + water"), 20.0), DrinkFormat(tl("Mauresque / Perroquet (2 cl)", "With syrup (2 cl)"), 20.0))),
                AlcoholDrink("liqueur", "🍯", tl("Liqueur (Jäger, Get 27…)", "Liqueur (Jäger…)"), DrinkKind.SPIRIT, 30.0, listOf(shot, tumbler)),
                AlcoholDrink("absinthe", "🧚", "Absinthe", DrinkKind.SPIRIT, 68.0, listOf(DrinkFormat(tl("Dose (3 cl)", "Measure (3 cl)"), 30.0))),
                AlcoholDrink("mojito", "🍃", "Mojito", DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Verre (30 cl)", "Glass (30 cl)"), 300.0)), recipe = listOf(DrinkPart(50.0, 40.0))),
                AlcoholDrink("gintonic", "🫧", "Gin tonic", DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Verre (25 cl)", "Glass (25 cl)"), 250.0), DrinkFormat(tl("Double", "Double"), 500.0)), recipe = listOf(DrinkPart(40.0, 40.0))),
                AlcoholDrink("vodkaredbull", "⚡", "Vodka Red Bull", DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Verre (25 cl)", "Glass (25 cl)"), 250.0)), recipe = listOf(DrinkPart(40.0, 40.0)), note = tl("Alcool + caféine : on sent moins l'ivresse et on boit plus. Risque cardiaque accru.", "Alcohol + caffeine: you feel less drunk and drink more. Higher heart risk.")),
                AlcoholDrink("cubalibre", "🥤", "Cuba libre / Rhum-coca", DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Verre (25 cl)", "Glass (25 cl)"), 250.0)), recipe = listOf(DrinkPart(40.0, 40.0))),
                AlcoholDrink("margarita", "🍹", "Margarita", DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Verre (15 cl)", "Glass (15 cl)"), 150.0)), recipe = listOf(DrinkPart(50.0, 38.0), DrinkPart(20.0, 40.0))),
                AlcoholDrink("spritz", "🍊", "Spritz", DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Verre (25 cl)", "Glass (25 cl)"), 250.0)), recipe = listOf(DrinkPart(90.0, 11.0), DrinkPart(60.0, 11.0))),
                AlcoholDrink("tipunch", "🍋", "Ti-punch", DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Verre (5 cl)", "Glass (5 cl)"), 50.0)), recipe = listOf(DrinkPart(50.0, 50.0))),
                AlcoholDrink("longisland", "🧊", "Long Island iced tea", DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Verre (30 cl)", "Glass (30 cl)"), 300.0)), recipe = listOf(DrinkPart(15.0, 40.0), DrinkPart(15.0, 40.0), DrinkPart(15.0, 40.0), DrinkPart(15.0, 38.0), DrinkPart(15.0, 30.0)), note = tl("5 alcools dans un verre : environ 2,5 verres standard.", "5 spirits in one glass: about 2.5 standard drinks.")),
                AlcoholDrink("pinacolada", "🥥", tl("Piña colada", "Piña colada"), DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Verre (25 cl)", "Glass (25 cl)"), 250.0)), recipe = listOf(DrinkPart(50.0, 40.0))),
                AlcoholDrink("kir", "🍇", "Kir", DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Verre (12 cl)", "Glass (12 cl)"), 120.0)), recipe = listOf(DrinkPart(100.0, 12.0), DrinkPart(20.0, 16.0))),
                AlcoholDrink("sangria", "🍓", "Sangria", DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Verre (20 cl)", "Glass (20 cl)"), 200.0)), recipe = listOf(DrinkPart(120.0, 12.0), DrinkPart(10.0, 40.0))),
                AlcoholDrink("punch", "🍹", tl("Punch maison", "Homemade punch"), DrinkKind.COCKTAIL, 0.0, listOf(DrinkFormat(tl("Gobelet (20 cl)", "Cup (20 cl)"), 200.0)), recipe = listOf(DrinkPart(50.0, 40.0)), note = tl("Dosage très variable : compte large.", "Strength varies a lot: count generously.")),
            )
        }
    }
}

/** Boisson énergisante : caféine et taurine pour 100 ml, valeurs d'étiquette. */
data class EnergyDrink(val id: String, val emoji: String, val name: String, val caffeine: Double, val taurine: Double, val formats: List<DrinkFormat>) {
    companion object {
        const val WORDS = "energy energie énergie énergisante energisante monster redbull red bull ciao canette boisson"

        fun retag(notes: String, line: String): String = replaceDrink(notes, line, all.map { it.emoji })

        val all: List<EnergyDrink> get() = listOf(
            EnergyDrink("monster", "🟢", "Monster Energy", 32.0, 400.0, listOf(DrinkFormat(tl("Canette (50 cl)", "Can (50 cl)"), 500.0), DrinkFormat(tl("Petite canette (35,5 cl)", "Small can (35.5 cl)"), 355.0))),
            EnergyDrink("redbull", "🐂", "Red Bull", 32.0, 400.0, listOf(DrinkFormat(tl("Canette (25 cl)", "Can (25 cl)"), 250.0), DrinkFormat(tl("Canette (35,5 cl)", "Can (35.5 cl)"), 355.0), DrinkFormat(tl("Grande canette (47,3 cl)", "Large can (47.3 cl)"), 473.0))),
            EnergyDrink("ciao", "🍑", "Ciao Energy", 32.0, 0.0, listOf(DrinkFormat(tl("Canette (25 cl)", "Can (25 cl)"), 250.0))),
            EnergyDrink("other", "⚡", tl("Autre boisson énergisante", "Other energy drink"), 32.0, 0.0, listOf(DrinkFormat(tl("Canette (25 cl)", "Can (25 cl)"), 250.0), DrinkFormat(tl("Canette (50 cl)", "Can (50 cl)"), 500.0))),
        )
    }
}

private fun replaceDrink(notes: String, line: String, emojis: List<String>) =
    (listOf(line) + notes.split("\n").filter { l -> l.isNotEmpty() && !(" × " in l && emojis.any { l.startsWith("$it ") }) }).joinToString("\n")
