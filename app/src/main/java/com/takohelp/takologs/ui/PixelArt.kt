package com.takohelp.takologs.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope

/** Pixel art 1 bit du thème Rétro (dessins originaux, les mêmes que sur iOS) : « # » encre, « o » papier, « . » transparent. */
object PixelArt {
    val cursor = listOf(
        "#..........", "##.........", "#o#........", "#oo#.......", "#ooo#......", "#oooo#.....", "#ooooo#....",
        "#oooooo#...", "#ooooooo#..", "#oooooooo#.", "#ooooo#####", "#oo#oo#....", "#o#.#oo#...", "##..#oo#...",
        "#....#oo#..", ".....####..",
    )
    val hourglass = listOf(
        "############", "#oooooooooo#", ".#oooooooo#.", ".#o######o#.", "..#o####o#..", "...#o##o#...", "....#oo#....",
        ".....##.....", ".....##.....", "....#oo#....", "...#oo#o#...", "..#oo##oo#..", ".#oo####oo#.", ".#o######o#.",
        "#oooooooooo#", "############",
    )
    val pill = listOf(
        "..############..", ".#oooooo#######.", "#ooooooo########", "#ooooooo########", "#ooooooo########", "#ooooooo########", ".#oooooo#######.",
        "..############..",
    )
    val tako = listOf(
        "....######....", "..##oooooo##..", ".#oooooooooo#.", "#oooooooooooo#", "#oo##oooo##oo#", "#oo##oooo##oo#", "#oooooooooooo#",
        "#oooo#oo#oooo#", "#ooooo##ooooo#", ".#oooooooooo#.", "#o#oo#oo#oo#o#", "#o#oo#oo#oo#o#", "##.##.##.##.##",
    )
    val floppy = listOf(
        "###########.", "#o#######o##", "#o###o###o##", "#o#######o##", "#oooooooooo#", "#oooooooooo#", "#o########o#",
        "#o#oooooo#o#", "#o#oooooo#o#", "#o#oooooo#o#", "#o#oooooo#o#", "############",
    )
    val heart = listOf(
        ".###...###.", "#ooo#.#ooo#", "#oooo#oooo#", "#ooooooooo#", "#ooooooooo#", ".#ooooooo#.", "..#ooooo#..",
        "...#ooo#...", "....#o#....", ".....#.....",
    )
    val note = listOf(
        "....#######", "....#ooooo#", "....#######", "....#.....#", "....#.....#", "....#.....#", "....#.....#",
        ".####..####", "#ooo#.#ooo#", "#ooo#.#ooo#", ".###...###.",
    )
    val bubble = listOf(
        ".############.", "#oooooooooooo#", "#oo########oo#", "#oooooooooooo#", "#oo######oooo#", "#oooooooooooo#", ".####o#######.",
        "....#o#.......", "....##........",
    )
    val clock = listOf(
        "....#####....", "..##ooooo##..", ".#ooooooooo#.", ".#oooo#oooo#.", "#ooooo#ooooo#", "#ooooo#ooooo#", "#ooooo####oo#",
        "#ooooooooooo#", "#ooooooooooo#", ".#ooooooooo#.", ".#ooooooooo#.", "..##ooooo##..", "....#####....",
    )
    val mug = listOf(
        "...#..#......", "..#..#.......", "#########....", "#ooooooo#....", "#ooooooo####.", "#ooooooo#..#.", "#ooooooo#..#.",
        "#ooooooo####.", "#ooooooo#....", ".#######.....", "###########..",
    )
    val sparkle = listOf(
        "...#...", "...#...", "..#o#..", "##ooo##", "..#o#..", "...#...", "...#...",
    )

    val icons = listOf(cursor, hourglass, pill, tako, floppy, heart, note, bubble, clock, mug)

    fun DrawScope.pixels(rows: List<String>, at: Offset, px: Float, alpha: Float = 1f) {
        for ((y, row) in rows.withIndex()) {
            var x = 0
            while (x < row.length) {
                val ch = row[x]
                var end = x
                while (end < row.length && row[end] == ch) end++
                if (ch != '.') drawRect(if (ch == '#') Color.Black else Color.White, Offset(at.x + x * px, at.y + y * px), Size((end - x) * px, px), alpha)
                x = end
            }
        }
    }

    private val bayer = arrayOf(intArrayOf(0, 8, 2, 10), intArrayOf(12, 4, 14, 6), intArrayOf(3, 11, 1, 9), intArrayOf(15, 7, 13, 5))

    /** Tramage ordonné (Bayer 4 × 4) : `level` pixels allumés sur 16, chacun de `px` pixels d'écran. */
    fun dither(level: Int, px: Int, ink: Color): ShaderBrush {
        val argb = android.graphics.Color.argb((ink.alpha * 255).toInt(), (ink.red * 255).toInt(), (ink.green * 255).toInt(), (ink.blue * 255).toInt())
        val side = 4 * px
        val data = IntArray(side * side) { i -> if (bayer[(i / side) / px][(i % side) / px] < level) argb else 0 }
        val tile: ImageBitmap = android.graphics.Bitmap.createBitmap(data, side, side, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
        return ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    }
}
