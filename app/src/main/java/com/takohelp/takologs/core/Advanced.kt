package com.takohelp.takologs.core

import org.json.JSONArray
import org.json.JSONObject

/** Réglages avancés : mêmes noms et mêmes valeurs par défaut que l'app iPhone. Un réglage ajouté plus tard prend sa valeur par défaut. */
data class Advanced(
    /** Cartes et pages qui apparaissent en douceur. */
    val uiAnimations: Boolean = true,
    val receptorAnimations: Boolean = true,
    val substanceAnimations: Boolean = true,
    val curveDrawAnimation: Boolean = true,
    /** Unité et voie proposées pour une nouvelle prise ; vide = celles de la fiche. */
    val preferredUnit: String = "",
    val defaultRoute: String = "",
    val heavyDoseConfirm: Boolean = true,
    val dangerousMixConfirm: Boolean = true,
    /** Prises de Ma pharmacie dans la courbe. */
    val medsInCurve: Boolean = false,
    val showUltraPotentWarning: Boolean = true,
    val shareIncludeNotes: Boolean = true,
    val shareIncludeDoses: Boolean = true,
    val shareIncludeName: Boolean = true,
    val shareIncludeAvatar: Boolean = true,
    val shareIncludeCurve: Boolean = true,
    val shareDarkStory: Boolean = false,
    val syncOnWifiOnly: Boolean = false,
    val urgentNotifications: Boolean = false,
    /** Écran bordé de rouge un instant sur une fiche très dangereuse. */
    val dangerFlash: Boolean = true,
    /** La fiche prend la couleur de la famille. */
    val substanceTint: Boolean = true,
    /** Taille du texte : -2 à +3, 0 = celle du téléphone. */
    val textSize: Int = 0,
    val boldText: Boolean = false,
    val highContrast: Boolean = false,
    val haptics: Boolean = true,
    val launchIntro: Boolean = true,
    /** Hauteur de la courbe d’une session. */
    val curveHeight: Int = 130,
    /** Décimales affichées pour les doses (0 à 3). */
    val maxDecimals: Int = 2,
    /** Doses cachées dans les listes. */
    val discreetDoses: Boolean = false,
    val homeGreeting: Boolean = true,
    val hiddenCategories: Set<String> = emptySet(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("uiAnimations", uiAnimations).put("receptorAnimations", receptorAnimations).put("substanceAnimations", substanceAnimations).put("curveDrawAnimation", curveDrawAnimation).put("preferredUnit", preferredUnit)
        .put("defaultRoute", defaultRoute).put("heavyDoseConfirm", heavyDoseConfirm).put("dangerousMixConfirm", dangerousMixConfirm).put("medsInCurve", medsInCurve).put("showUltraPotentWarning", showUltraPotentWarning)
        .put("shareIncludeNotes", shareIncludeNotes).put("shareIncludeDoses", shareIncludeDoses).put("shareIncludeName", shareIncludeName).put("shareIncludeAvatar", shareIncludeAvatar).put("shareIncludeCurve", shareIncludeCurve)
        .put("shareDarkStory", shareDarkStory).put("syncOnWifiOnly", syncOnWifiOnly).put("urgentNotifications", urgentNotifications).put("dangerFlash", dangerFlash).put("substanceTint", substanceTint)
        .put("textSize", textSize).put("boldText", boldText).put("highContrast", highContrast).put("haptics", haptics).put("launchIntro", launchIntro)
        .put("curveHeight", curveHeight).put("maxDecimals", maxDecimals).put("discreetDoses", discreetDoses).put("homeGreeting", homeGreeting)
        .put("hiddenCategories", JSONArray(hiddenCategories.toList()))

    companion object {
        fun from(o: JSONObject): Advanced = Advanced().let { d ->
            Advanced(
                uiAnimations = o.optBoolean("uiAnimations", d.uiAnimations),
                receptorAnimations = o.optBoolean("receptorAnimations", d.receptorAnimations),
                substanceAnimations = o.optBoolean("substanceAnimations", d.substanceAnimations),
                curveDrawAnimation = o.optBoolean("curveDrawAnimation", d.curveDrawAnimation),
                preferredUnit = o.optString("preferredUnit", d.preferredUnit),
                defaultRoute = o.optString("defaultRoute", d.defaultRoute),
                heavyDoseConfirm = o.optBoolean("heavyDoseConfirm", d.heavyDoseConfirm),
                dangerousMixConfirm = o.optBoolean("dangerousMixConfirm", d.dangerousMixConfirm),
                medsInCurve = o.optBoolean("medsInCurve", d.medsInCurve),
                showUltraPotentWarning = o.optBoolean("showUltraPotentWarning", d.showUltraPotentWarning),
                shareIncludeNotes = o.optBoolean("shareIncludeNotes", d.shareIncludeNotes),
                shareIncludeDoses = o.optBoolean("shareIncludeDoses", d.shareIncludeDoses),
                shareIncludeName = o.optBoolean("shareIncludeName", d.shareIncludeName),
                shareIncludeAvatar = o.optBoolean("shareIncludeAvatar", d.shareIncludeAvatar),
                shareIncludeCurve = o.optBoolean("shareIncludeCurve", d.shareIncludeCurve),
                shareDarkStory = o.optBoolean("shareDarkStory", d.shareDarkStory),
                syncOnWifiOnly = o.optBoolean("syncOnWifiOnly", d.syncOnWifiOnly),
                urgentNotifications = o.optBoolean("urgentNotifications", d.urgentNotifications),
                dangerFlash = o.optBoolean("dangerFlash", d.dangerFlash),
                substanceTint = o.optBoolean("substanceTint", d.substanceTint),
                textSize = o.optInt("textSize", d.textSize),
                boldText = o.optBoolean("boldText", d.boldText),
                highContrast = o.optBoolean("highContrast", d.highContrast),
                haptics = o.optBoolean("haptics", d.haptics),
                launchIntro = o.optBoolean("launchIntro", d.launchIntro),
                curveHeight = o.optInt("curveHeight", d.curveHeight),
                maxDecimals = o.optInt("maxDecimals", d.maxDecimals),
                discreetDoses = o.optBoolean("discreetDoses", d.discreetDoses),
                homeGreeting = o.optBoolean("homeGreeting", d.homeGreeting),
                hiddenCategories = o.optJSONArray("hiddenCategories").strings().toSet(),
            )
        }
    }
}
