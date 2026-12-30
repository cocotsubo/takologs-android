package com.takohelp.takologs.core

import org.json.JSONObject

/** Apparence fine, mêmes réglages et mêmes valeurs par défaut que sur iPhone (Mon TakoLogs, Affichage personnalisé). */
data class Look(
    /** Couleur d'accent choisie (« #c8964f ») ; vide = celle du thème. */
    val accent: String = "",
    /** Couleurs du fond, thème « Classique » ; vides = celles de la teinte. */
    val ground1: String = "",
    val ground2: String = "",
    val ground3: String = "",
    /** Intensité des couleurs, 0,4 à 1,4. */
    val vibrance: Float = 1f,
    /** Teinte du verre, 0 à 1. */
    val glassTint: Float = 0.35f,
    val clearGlass: Boolean = false,
    /** Arrondi des cartes, 10 à 40. */
    val radius: Int = 26,
    val aurora: Boolean = true,
    /** Date du fond d'écran choisi ; 0 = aucun. */
    val wallpaper: Long = 0,
    val wallpaperBlur: Float = 14f,
    val wallpaperOpacity: Float = 0.45f,
    /** Images par seconde des courbes et des récepteurs. */
    val fps: Int = 60,
) {
    fun toJson(): JSONObject = JSONObject().put("accent", accent).put("ground1", ground1).put("ground2", ground2).put("ground3", ground3)
        .put("vibrance", vibrance.toDouble()).put("glassTint", glassTint.toDouble()).put("clearGlass", clearGlass).put("radius", radius).put("aurora", aurora)
        .put("wallpaper", wallpaper).put("wallpaperBlur", wallpaperBlur.toDouble()).put("wallpaperOpacity", wallpaperOpacity.toDouble()).put("fps", fps)

    companion object {
        fun from(o: JSONObject): Look = Look().let { d ->
            Look(
                o.optString("accent"), o.optString("ground1"), o.optString("ground2"), o.optString("ground3"),
                o.optDouble("vibrance", d.vibrance.toDouble()).toFloat(), o.optDouble("glassTint", d.glassTint.toDouble()).toFloat(), o.optBoolean("clearGlass"),
                o.optInt("radius", d.radius).coerceIn(10, 40), o.optBoolean("aurora", true), o.optLong("wallpaper"),
                o.optDouble("wallpaperBlur", d.wallpaperBlur.toDouble()).toFloat(), o.optDouble("wallpaperOpacity", d.wallpaperOpacity.toDouble()).toFloat(), o.optInt("fps", d.fps),
            )
        }
    }
}
