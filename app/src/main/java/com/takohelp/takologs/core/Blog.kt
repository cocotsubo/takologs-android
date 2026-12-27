package com.takohelp.takologs.core

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

// Articles du blog : copie embarquée, plus ceux publiés en ligne. Le texte est découpé en blocs natifs :
// aucune page web, aucun script, et la lecture suit le thème de l'app.

enum class Mark { BOLD, ITALIC, LINK }
data class TextSpan(val start: Int, val end: Int, val mark: Mark, val link: String = "")

/** Texte avec ses passages en gras, en italique et ses liens. */
data class RichText(val text: String, val spans: List<TextSpan> = emptyList()) {
    fun sub(from: Int, to: Int) = RichText(text.substring(from, to), spans.mapNotNull {
        val s = maxOf(it.start, from) - from; val e = minOf(it.end, to) - from
        if (s < e) it.copy(start = s, end = e) else null
    })
    fun trim(): RichText {
        val a = text.indexOfFirst { !it.isWhitespace() }
        return if (a < 0) RichText("") else sub(a, text.indexOfLast { !it.isWhitespace() } + 1)
    }
    fun lines(): List<RichText> {
        val out = mutableListOf<RichText>(); var i = 0
        while (true) { val j = text.indexOf('\n', i); out += sub(i, if (j < 0) text.length else j); if (j < 0) return out; i = j + 1 }
    }
}

sealed interface ArticleBlock {
    data class Text(val text: RichText) : ArticleBlock
    data class Bullets(val items: List<RichText>, val ordered: Boolean = false) : ArticleBlock
    data class Quote(val text: RichText) : ArticleBlock
    /** Encadré : conseil, avertissement, numéros d'aide. */
    data class Note(val text: RichText) : ArticleBlock
    data class Picture(val url: String) : ArticleBlock
    data class Table(val rows: List<List<String>>) : ArticleBlock
}

/** Un titre et ce qui le suit ; sans titre, c'est l'introduction. */
data class ArticlePart(val title: String?, val blocks: List<ArticleBlock>)

data class BlogPost(
    val slug: String, val title: String, val date: String, val tag: String?, val kicker: String?, val minutes: Int,
    val lead: String?, val quote: String?, val cover: String?, val html: String?, private val body: List<Pair<String?, String?>> = emptyList(),
) {
    val webUrl: String get() = "https://www.takologs.com/#/blog/$slug"
    val parts: List<ArticlePart> by lazy { if (html != null) ArticleHtml.parse(html) else ArticleHtml.fromBody(body) }

    companion object {
        /** Article embarqué dans l'app. */
        fun bundled(o: JSONObject) = BlogPost(
            o.optString("slug"), o.optString("title"), o.optString("date"), o.str("tag"), o.str("kicker"), o.optInt("minutes", 1),
            o.str("lead"), o.str("quote"), o.str("cover"), null, o.optJSONArray("body").mapObjects { it.str("h") to it.str("p") },
        )

        /** Article publié en ligne ; null s'il est inutilisable ou pas encore publié. */
        fun remote(o: JSONObject): BlogPost? {
            val slug = o.str("slug")?.takeIf { it.isNotBlank() } ?: return null
            if (o.optString("status", "published") !in setOf("published", "publish")) return null
            fun part(k: String) = o.optJSONObject(k)?.optString("rendered") ?: ""
            val html = part("content")
            val plain = ArticleHtml.plain(html)
            val excerpt = ArticleHtml.plain(part("excerpt"))
            return BlogPost(
                slug, ArticleHtml.plain(part("title")).ifEmpty { slug }, o.optString("date").take(10), o.optJSONArray("tags").strings().firstOrNull(), null,
                maxOf(1, plain.split(' ').size / 200), excerpt.ifEmpty { shorten(firstParagraph(html) ?: plain) }.ifEmpty { null }, null, o.str("x_cover"), html,
            )
        }
        private val paragraph = Regex("<p\\b[^>]*>(.*?)</p>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private fun firstParagraph(html: String) = paragraph.findAll(html).map { ArticleHtml.plain(it.groupValues[1]) }.firstOrNull { it.isNotEmpty() }
        private fun shorten(s: String) = if (s.length <= 200) s else s.take(200).substringBeforeLast(' ') + "…"

        /** Le site fait foi ; ce qui n'y est plus reste lisible grâce à la copie embarquée. */
        fun merge(remote: List<BlogPost>, bundled: List<BlogPost>): List<BlogPost> {
            val all = bundled.associateBy { it.slug }.toMutableMap()
            for (r in remote) { val b = all[r.slug]; all[r.slug] = if (b == null) r else r.copy(kicker = b.kicker, quote = b.quote, cover = r.cover ?: b.cover, tag = r.tag ?: b.tag) }
            return all.values.sortedWith(compareByDescending<BlogPost> { it.date }.thenBy { it.title })
        }
    }
}

/** Découpe un article en blocs. Balises inconnues : ignorées, leur texte est gardé. */
object ArticleHtml {
    private const val SITE = "https://www.takologs.com/"
    /** Boutons de partage ajoutés par le site : l'app a les siens. */
    private val share = Regex("<!--tako-share-->.*?(?:<!--/tako-share-->|$)", RegexOption.DOT_MATCHES_ALL)
    private val dots = listOf("• ", "- ", "– ")
    private val inline = setOf("b", "strong", "i", "em", "a", "span", "font", "u", "mark", "small", "code", "sup", "sub")
    private val entities = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00a0", "rsquo" to "’", "lsquo" to "‘", "ldquo" to "“", "rdquo" to "”",
        "laquo" to "«", "raquo" to "»", "hellip" to "…", "ndash" to "–", "mdash" to "—", "bull" to "•", "middot" to "·", "deg" to "°", "euro" to "€", "times" to "×",
        "eacute" to "é", "egrave" to "è", "ecirc" to "ê", "agrave" to "à", "acirc" to "â", "ccedil" to "ç", "icirc" to "î", "ocirc" to "ô", "ugrave" to "ù", "ucirc" to "û", "oelig" to "œ",
        "Eacute" to "É", "Agrave" to "À", "Ccedil" to "Ç", "micro" to "µ", "frac12" to "½", "rarr" to "→",
    )

    fun fromBody(body: List<Pair<String?, String?>>): List<ArticlePart> = Parts().apply {
        for ((h, p) in body) {
            if (!h.isNullOrBlank()) title(h)
            p?.split("\n\n")?.forEach { text(RichText(it).trim()) }
        }
    }.done()

    fun parse(html: String): List<ArticlePart> = Parser().run(html.replace(share, ""))

    fun plain(html: String): String {
        val sb = StringBuilder()
        scan(html.replace(share, ""), { sb.append(it) }, { name, _, _ -> if (name !in inline) sb.append(' ') })
        return sb.toString().replace(Regex("[\\s\u00a0]+"), " ").trim()
    }

    /** Lien complet et sans danger, ou null (jamais de `javascript:` ni de `intent:`). */
    fun link(raw: String): String? {
        val u = raw.trim()
        return when {
            listOf("https://", "http://", "mailto:", "tel:").any { u.startsWith(it, true) } -> u
            u.startsWith("//") -> "https:$u"
            u.startsWith("#/") -> SITE + u
            u.startsWith("/") -> SITE + u.drop(1)
            else -> null
        }
    }
    /** Article désigné par un lien du site. */
    fun slugOf(link: String): String? = Regex("^https?://(?:www\\.)?takologs\\.com/(?:#/)?blog/([\\w-]+)/?$").find(link)?.groupValues?.get(1)

    internal fun decode(s: String): String = if ('&' !in s) s else Regex("&(#[xX]?[0-9a-fA-F]+|\\w+);").replace(s) { m ->
        val k = m.groupValues[1]
        if (!k.startsWith("#")) entities[k] ?: m.value
        else (if (k[1] == 'x' || k[1] == 'X') k.drop(2).toIntOrNull(16) else k.drop(1).toIntOrNull())
            ?.takeIf { it in 1..0x10FFFF && it !in 0xD800..0xDFFF }?.let { String(Character.toChars(it)) } ?: ""
    }

    /** Lit le HTML : `text` reçoit le texte décodé, `tag` le nom, vrai si la balise ferme, et ses attributs. */
    private fun scan(html: String, text: (String) -> Unit, tag: (String, Boolean, String) -> Unit) {
        var i = 0
        while (i < html.length) {
            val lt = html.indexOf('<', i)
            if (lt < 0) { text(decode(html.substring(i))); return }
            val c = html.getOrNull(lt + 1)
            if (c == null || !(c.isLetter() || c == '/' || c == '!' || c == '?')) { text(decode(html.substring(i, lt + 1))); i = lt + 1; continue }
            if (lt > i) text(decode(html.substring(i, lt)))
            if (html.startsWith("<!--", lt)) { val e = html.indexOf("-->", lt); i = if (e < 0) html.length else e + 3; continue }
            var q = '\u0000'; var e = lt + 1
            while (e < html.length && (q != '\u0000' || html[e] != '>')) { val h = html[e]; if (q != '\u0000') { if (h == q) q = '\u0000' } else if (h == '"' || h == '\'') q = h; e++ }
            val closing = c == '/'
            val inner = html.substring(minOf(lt + if (closing) 2 else 1, e), e)
            val name = inner.takeWhile { it.isLetterOrDigit() }.lowercase()
            i = minOf(e + 1, html.length)
            if (!closing && (name == "script" || name == "style")) { val end = html.indexOf("</$name", i, true); i = if (end < 0) html.length else end; continue }
            if (name.isNotEmpty()) tag(name, closing, inner.drop(name.length))
        }
    }
    private fun attr(attrs: String, name: String): String? =
        Regex("(?:^|\\s)$name\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE).find(attrs)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.let(::decode)

    /** Range les blocs sous leur titre. */
    private class Parts {
        private val parts = mutableListOf<ArticlePart>()
        private var title: String? = null
        private var blocks = mutableListOf<ArticleBlock>()

        fun title(t: String) { close(); title = t.replace('\n', ' ').trim() }
        fun block(b: ArticleBlock) { blocks += b }
        /** Un paragraphe ; des lignes qui commencent toutes par une puce deviennent une liste. */
        fun text(t: RichText) {
            if (t.text.isEmpty()) return
            val l = t.lines().map { it.trim() }.filter { it.text.isNotEmpty() }
            if (!l.all { x -> dots.any { x.text.startsWith(it) } } || (l.size == 1 && !t.text.startsWith("• "))) { blocks += ArticleBlock.Text(t); return }
            val items = l.map { it.sub(2, it.text.length).trim() }
            val last = blocks.lastOrNull() as? ArticleBlock.Bullets
            if (last != null && !last.ordered) blocks[blocks.size - 1] = last.copy(items = last.items + items) else blocks += ArticleBlock.Bullets(items)
        }
        private fun close() { if (title != null || blocks.isNotEmpty()) parts += ArticlePart(title, blocks); title = null; blocks = mutableListOf() }
        fun done(): List<ArticlePart> { close(); return parts }
    }

    private class Parser {
        private class Open(val name: String, var start: Int, val marks: List<Pair<Mark, String>>)
        private class ListOf(val ordered: Boolean) { val items = mutableListOf<RichText>(); var fresh = true }

        private val out = Parts()
        private val text = StringBuilder()
        private val spans = mutableListOf<TextSpan>()
        private val open = mutableListOf<Open>()
        private val lists = ArrayDeque<ListOf>()
        /** Encadrés (`div` à filet) : vrai pour un encadré, faux pour un `div` ordinaire. */
        private val divs = ArrayDeque<Boolean>()
        private var quotes = 0
        /** Paragraphes de la citation ou de l'encadré en cours. */
        private val held = mutableListOf<RichText>()
        private var rows: MutableList<List<String>>? = null
        private var row = mutableListOf<String>()
        private var cell: StringBuilder? = null

        fun run(html: String): List<ArticlePart> {
            scan(html, ::chars, ::tag)
            flush(); release()
            while (lists.isNotEmpty()) endList()
            return out.done()
        }

        /** En HTML, plusieurs blancs valent une espace. */
        private fun chars(s: String) {
            for (c in s) if (c == '\u00a0' || !c.isWhitespace()) text.append(c) else if (text.isNotEmpty() && text.last() != ' ' && text.last() != '\n') text.append(' ')
        }

        private fun tag(name: String, closing: Boolean, attrs: String) {
            when (name) {
                in inline -> if (!closing) open += Open(name, text.length, marks(name, attrs)) else open.lastOrNull { it.name == name }?.let { mark(it); open -= it }
                "br" -> if (text.isNotEmpty()) text.append('\n')
                "h1", "h2", "h3" -> if (!closing) flush() else {
                    // Un titre dans une liste ou un tableau n'ouvre pas une nouvelle partie.
                    if (lists.isEmpty() && cell == null && held.isEmpty()) take().text.let { if (it.isNotEmpty()) out.title(it) } else flush()
                }
                "ul", "ol" -> { flush(); if (closing) endList() else lists.addLast(ListOf(name == "ol")) }
                "li" -> { flush(); lists.lastOrNull()?.fresh = true }
                "blockquote" -> { flush(); if (!closing) { if (quotes++ == 0) release() } else if (quotes > 0 && --quotes == 0) release(quote = true) }
                "div" -> { flush(); if (!closing) { val note = "border-left" in attrs; if (note) release(); divs.addLast(note) } else if (divs.removeLastOrNull() == true) release() }
                "table" -> { flush(); if (!closing) rows = mutableListOf() else { rows?.takeIf { it.isNotEmpty() }?.let { out.block(ArticleBlock.Table(it)) }; rows = null } }
                "tr" -> { flush(); if (!closing) row = mutableListOf() else if (row.any { it.isNotBlank() }) rows?.add(row) }
                "td", "th" -> { flush(); if (!closing) cell = StringBuilder() else { cell?.let { row.add(it.toString()) }; cell = null } }
                "img" -> { flush(); attr(attrs, "src")?.takeIf { it.startsWith("data:image/") || link(it)?.startsWith("https://") == true }?.let { out.block(ArticleBlock.Picture(link(it) ?: it)) } }
                else -> flush()
            }
        }

        private fun marks(name: String, attrs: String): List<Pair<Mark, String>> {
            val style = attr(attrs, "style")?.lowercase() ?: ""
            return buildList {
                if (name == "b" || name == "strong" || Regex("font-weight:\\s*(bold|[6-9]00)").containsMatchIn(style)) add(Mark.BOLD to "")
                if (name == "i" || name == "em" || Regex("font-style:\\s*italic").containsMatchIn(style)) add(Mark.ITALIC to "")
                if (name == "a") attr(attrs, "href")?.let(::link)?.let { add(Mark.LINK to it) }
            }
        }
        private fun mark(o: Open) { if (o.start < text.length) o.marks.forEach { (m, l) -> spans += TextSpan(o.start, text.length, m, l) } }

        /** Texte accumulé ; un effet encore ouvert continue dans le bloc suivant. */
        private fun take(): RichText {
            open.forEach { mark(it); it.start = 0 }
            val r = RichText(text.toString(), spans.toList()).trim()
            text.clear(); spans.clear()
            return r
        }
        private fun flush() {
            val r = take(); if (r.text.isEmpty()) return
            val c = cell; val l = lists.lastOrNull()
            when {
                c != null -> { if (c.isNotEmpty()) c.append('\n'); c.append(r.text) }
                l != null -> { if (l.fresh || l.items.isEmpty()) l.items += r else l.items += join(listOf(l.items.removeAt(l.items.size - 1), r), "\n"); l.fresh = false }
                quotes > 0 || divs.any { it } -> held += r
                else -> out.text(r)
            }
        }
        private fun release(quote: Boolean = false) {
            if (held.isEmpty()) return
            val r = join(held, "\n\n"); held.clear()
            out.block(if (quote) ArticleBlock.Quote(r) else ArticleBlock.Note(r))
        }
        private fun endList() {
            val l = lists.removeLastOrNull() ?: return
            if (l.items.isEmpty()) return
            val up = lists.lastOrNull()
            when {
                up != null -> { up.items += l.items; up.fresh = false } // sous-liste : à la suite
                quotes > 0 || divs.any { it } -> held += join(l.items.map { join(listOf(RichText("•"), it), " ") }, "\n")
                else -> out.block(ArticleBlock.Bullets(l.items, l.ordered))
            }
        }
        private fun join(l: List<RichText>, sep: String): RichText {
            val sb = StringBuilder(); val sp = mutableListOf<TextSpan>()
            for (r in l) { if (sb.isNotEmpty()) sb.append(sep); val o = sb.length; sb.append(r.text); r.spans.forEach { sp += it.copy(start = it.start + o, end = it.end + o) } }
            return RichText(sb.toString(), sp)
        }
    }
}

/** Articles : copie embarquée tout de suite, puis relevé en ligne (au plus toutes les 2 min), gardé pour le hors-ligne. */
class BlogStore(private val context: Context) {
    private val cache = File(context.cacheDir, "blog-v1.json")
    private val pictures = File(context.cacheDir, "blog")
    private val lock = Mutex()
    private var bundled: List<BlogPost>? = null
    private var last = 0L
    /** Remplacé dans les tests. */
    internal var fetch: suspend (String) -> Http.Raw = { Http.raw(it, "GET") }

    private val _posts = MutableStateFlow<List<BlogPost>>(emptyList())
    val posts: StateFlow<List<BlogPost>> = _posts
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading

    /** Articles lisibles sans réseau. */
    suspend fun open() = withContext(Dispatchers.IO) {
        lock.withLock {
            if (bundled != null) return@withLock
            val b = runCatching { JSONArray(context.assets.open("blog.json").bufferedReader().use { it.readText() }).mapObjects { BlogPost.bundled(it) } }.getOrDefault(emptyList())
            bundled = b
            _posts.value = BlogPost.merge(runCatching { decode(cache.readText()) }.getOrDefault(emptyList()), b)
        }
    }

    /** Vrai si la liste est à jour. */
    suspend fun refresh(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        open()
        if (!force && System.currentTimeMillis() - last < 120_000) return@withContext true
        if (!_loading.compareAndSet(expect = false, update = true)) return@withContext true
        try {
            val r = fetch(FEED)
            val body = r.bytes.toString(Charsets.UTF_8)
            val list = if (r.status == 200) runCatching { decode(body) }.getOrDefault(emptyList()) else emptyList()
            if (list.isEmpty()) return@withContext false
            last = System.currentTimeMillis()
            runCatching { cache.writeText(body) }
            _posts.value = BlogPost.merge(list, bundled ?: emptyList())
            true
        } catch (e: java.io.IOException) { false } finally { _loading.value = false }
    }
    private fun decode(s: String) = JSONArray(s).mapObjects { it }.mapNotNull { BlogPost.remote(it) }

    /** Image d'article, réduite et gardée en cache ; https seulement. */
    suspend fun picture(url: String): File? = withContext(Dispatchers.IO) {
        val name = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
        val f = File(pictures, "$name.jpg")
        if (f.exists()) return@withContext f
        val data = runCatching {
            if (url.startsWith("data:image/")) Base64.decode(url.substringAfter("base64,", ""), Base64.DEFAULT)
            else if (url.startsWith("https://")) fetch(url).takeIf { it.status == 200 }?.bytes else null
        }.getOrNull() ?: return@withContext null
        val jpeg = Images.jpeg(data, 1280, 0.82, 600_000) ?: return@withContext null
        pictures.mkdirs()
        pictures.listFiles()?.sortedByDescending { it.lastModified() }?.drop(150)?.forEach { it.delete() }
        val tmp = File(pictures, "$name.tmp"); tmp.writeBytes(jpeg); tmp.renameTo(f)
        f.takeIf { it.exists() }
    }

    companion object { const val FEED = "https://www.takologs.com/cms-api/wp-json/wp/v2/posts?per_page=100" }
}
