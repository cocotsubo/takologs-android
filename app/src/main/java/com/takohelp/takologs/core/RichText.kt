package com.takohelp.takologs.core

import android.util.Base64
import java.nio.charset.Charset
import kotlin.math.roundToInt

/** Mise en forme d'un caractère ; `color` est un « #RRGGBB », ou null pour l'encre de la note. */
data class Ink(val bold: Boolean = false, val italic: Boolean = false, val underline: Boolean = false, val size: Float = 17f, val color: String? = null)

/** Texte mis en forme : un style par caractère. */
class RichDoc(val text: String, val styles: List<Ink>) {
    val plain: Boolean get() = styles.all { it == Ink() }

    /** Applique une saisie : garde le style de ce qui n'a pas bougé, donne `typing` à ce qui est nouveau. */
    fun edit(new: String, caret: Int, typing: Ink): RichDoc {
        if (new == text) return this
        // La fin commune s'arrête au curseur : « aa » suivi d'un « a » tapé au milieu garde les bons styles.
        val tail = new.length - caret.coerceIn(0, new.length)
        var end = 0
        while (end < tail && end < text.length && text[text.length - 1 - end] == new[new.length - 1 - end]) end++
        val most = minOf(text.length, new.length) - end
        var start = 0
        while (start < most && text[start] == new[start]) start++
        return RichDoc(new, styles.subList(0, start) + List(new.length - start - end) { typing } + styles.subList(text.length - end, text.length))
    }

    fun change(from: Int, to: Int, f: (Ink) -> Ink) = RichDoc(text, styles.mapIndexed { i, s -> if (i in from until to) f(s) else s })

    /** Morceaux de même style : (début, fin, style). */
    fun runs(): List<Triple<Int, Int, Ink>> {
        val out = mutableListOf<Triple<Int, Int, Ink>>()
        var from = 0
        for (i in 1..styles.size) if (i == styles.size || styles[i] != styles[from]) { if (i > from) out += Triple(from, i, styles[from]); from = i }
        return out
    }

    companion object { fun of(text: String, ink: Ink = Ink()) = RichDoc(text, List(text.length) { ink }) }
}

/** Le format RTF des notes de l'iPhone, encodé en base64 : gras, italique, souligné, tailles et couleurs. */
object Rtf {
    private val cp1252: Charset = runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1)

    fun decode(base64: String?): RichDoc? = base64?.let { b -> runCatching { parse(String(Base64.decode(b, Base64.DEFAULT), Charsets.ISO_8859_1)) }.getOrNull() }

    /** `ink` : couleur écrite pour le texte sans couleur propre, comme le fait l'iPhone. */
    fun encode(doc: RichDoc, ink: String): String = Base64.encodeToString(write(doc, ink).toByteArray(Charsets.US_ASCII), Base64.NO_WRAP)

    fun write(doc: RichDoc, ink: String): String {
        val colors = (listOf(ink) + doc.styles.mapNotNull { it.color }).map { it.uppercase() }.distinct()
        fun rgb(h: String) = h.removePrefix("#").toInt(16).let { "\\red${it shr 16 and 255}\\green${it shr 8 and 255}\\blue${it and 255};" }
        return buildString {
            append("{\\rtf1\\ansi\\ansicpg1252\\deff0{\\fonttbl\\f0\\fnil\\fcharset0 HelveticaNeue;}\n{\\colortbl;").append(colors.joinToString("") { rgb(it) }).append("}\n\\uc0\\pard\\f0\n")
            doc.runs().forEach { (a, b, s) ->
                append("\\b").append(if (s.bold) 1 else 0).append("\\i").append(if (s.italic) 1 else 0).append(if (s.underline) "\\ul" else "\\ulnone")
                append("\\fs").append((s.size * 2).roundToInt()).append("\\cf").append(colors.indexOf((s.color ?: ink).uppercase()) + 1).append(' ')
                for (c in doc.text.substring(a, b)) when {
                    c == '\n' -> append("\\par\n")
                    c == '\t' -> append("\\tab ")
                    c == '\\' || c == '{' || c == '}' -> append('\\').append(c)
                    c.code in 32..126 -> append(c)
                    else -> append("\\u").append(c.code.toShort().toInt()).append(' ')
                }
            }
            append('}')
        }
    }

    private data class State(val ink: Ink = Ink(size = 12f), val dest: String = "", val skip: Int = 1, val font: Int = 0)

    fun parse(src: String): RichDoc? {
        if (!src.startsWith("{\\rtf")) return null
        val text = StringBuilder()
        val inks = mutableListOf<Ink>()
        val colors = mutableListOf<String?>()
        val fonts = HashMap<Int, StringBuilder>()
        var rgb = IntArray(3); var seen = false
        var st = State()
        val stack = ArrayDeque<State>()
        var drop = 0 // caractères de repli à ignorer après un \u
        var star = false
        fun out(c: Char) {
            when (st.dest) {
                "" -> {
                    // Une police « Semibold » ou « Italic » porte le style dans son nom.
                    val f = fonts[st.font]?.toString().orEmpty().lowercase()
                    text.append(c); inks += st.ink.copy(bold = st.ink.bold || "bold" in f, italic = st.ink.italic || "italic" in f || "oblique" in f)
                }
                "fonttbl" -> if (c != ';') fonts.getOrPut(st.font) { StringBuilder() }.append(c)
                "colortbl" -> if (c == ';') { colors += if (seen) "#%02X%02X%02X".format(rgb[0], rgb[1], rgb[2]) else null; rgb = IntArray(3); seen = false }
            }
        }
        var i = 0
        while (i < src.length) {
            val c = src[i]
            when (c) {
                '{' -> { stack.addLast(st); i++ }
                '}' -> { if (stack.isEmpty()) break; st = stack.removeLast(); drop = 0; i++ }
                '\r', '\n' -> i++
                '\\' -> {
                    val n = src.getOrNull(i + 1) ?: break
                    if (n.isLetter()) {
                        var j = i + 1
                        while (j < src.length && src[j].isLetter()) j++
                        val word = src.substring(i + 1, j)
                        val from = j
                        if (j < src.length && src[j] == '-') j++
                        while (j < src.length && src[j].isDigit()) j++
                        val v = src.substring(from, j).toIntOrNull()
                        if (j < src.length && src[j] == ' ') j++
                        i = j
                        val on = v != 0
                        when (word) {
                            "par", "line" -> out('\n')
                            "tab" -> out('\t')
                            "u" -> { out((v ?: 63).toChar()); drop = st.skip }
                            "uc" -> st = st.copy(skip = v ?: 1)
                            "b" -> st = st.copy(ink = st.ink.copy(bold = on))
                            "i" -> st = st.copy(ink = st.ink.copy(italic = on))
                            "ul" -> st = st.copy(ink = st.ink.copy(underline = on))
                            "ulnone" -> st = st.copy(ink = st.ink.copy(underline = false))
                            "fs" -> st = st.copy(ink = st.ink.copy(size = (v ?: 24) / 2f))
                            "cf" -> st = st.copy(ink = st.ink.copy(color = colors.getOrNull(v ?: 0)))
                            "f" -> st = st.copy(font = v ?: 0)
                            "plain" -> st = st.copy(ink = Ink(size = 12f))
                            "red" -> { rgb[0] = v ?: 0; seen = true }
                            "green" -> { rgb[1] = v ?: 0; seen = true }
                            "blue" -> { rgb[2] = v ?: 0; seen = true }
                            "fonttbl", "colortbl" -> st = st.copy(dest = word)
                            "stylesheet", "info", "pict", "expandedcolortbl", "listtable", "listoverridetable", "listtext" -> st = st.copy(dest = "ignored")
                            "endash" -> out('–'); "emdash" -> out('—'); "bullet" -> out('•')
                            "lquote" -> out('‘'); "rquote" -> out('’'); "ldblquote" -> out('“'); "rdblquote" -> out('”')
                            else -> if (star) st = st.copy(dest = "ignored")
                        }
                        star = false
                    } else {
                        i += 2
                        when (n) {
                            '\'' -> { val h = src.substring(i, minOf(i + 2, src.length)).toIntOrNull(16); i += 2; if (drop > 0) drop-- else if (h != null) out(String(byteArrayOf(h.toByte()), cp1252)[0]) }
                            '*' -> star = true
                            '~' -> out(' ')
                            '\n', '\r' -> { if (n == '\r' && src.getOrNull(i) == '\n') i++; out('\n') }
                            '\\', '{', '}' -> out(n)
                            '_' -> out('‑')
                        }
                    }
                }
                else -> { i++; if (drop > 0) drop-- else out(c) }
            }
        }
        return RichDoc(text.toString(), inks)
    }
}

/** Couleurs de fond et d'encre proposées pour les notes. */
object NotePalette {
    val backgrounds = listOf(null, "#F6E7B0", "#F9D2C4", "#F4C6D9", "#D9CCF2", "#C9DDF7", "#C8EBD9", "#E3D5C3", "#3A2C22", "#1E2633")
    val inks = listOf(null, "#C0392B", "#D35400", "#B7950B", "#1E8449", "#1F618D", "#7D3C98", "#8E5A2B", "#FFFFFF", "#000000")
}
