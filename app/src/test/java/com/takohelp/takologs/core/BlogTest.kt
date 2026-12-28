package com.takohelp.takologs.core

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class BlogTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
    private fun parse(h: String) = ArticleHtml.parse(h)
    private fun marked(t: RichText, m: Mark) = t.spans.filter { it.mark == m }.map { t.text.substring(it.start, it.end) }

    @Test fun articleIsCutIntoBlocks() {
        val parts = parse("""<p>Le <b>Dry&nbsp;January</b> &amp; toi.</p>
            <h2>🌱 Un</h2><ul>
            <li>Un <b>meilleur
            sommeil</b>.</li><li>Lire <a href="https://ansm.sante.fr/a?b=1&amp;c=2">la <i>notice</i></a><ul><li>Détail</li></ul></li></ul>
            <div style="border-left:4px solid #2E9E62;padding:1px">🆘 <b>Aide</b> : <p>0 800 23 13 13</p></div>
            <h3>Deux</h3><blockquote><p>Une</p><p>citation</p></blockquote><ol><li>a</li><li>b</li></ol>
            <table><tr><th>Dose</th><th>Effet</th></tr><tr><td>1<br>mg</td><td>x &lt; y</td></tr></table>
            <p><img src="https://www.takologs.com/cms-api/media/83"></p>
            <!--tako-share--><div><p>Partage cet article</p><a href="https://wa.me/">WhatsApp</a></div><!--/tako-share-->""")
        assertEquals(listOf(null, "🌱 Un", "Deux"), parts.map { it.title })
        val intro = (parts[0].blocks.single() as ArticleBlock.Text).text
        assertEquals("Le Dry\u00a0January & toi.", intro.text)
        assertEquals(listOf("Dry\u00a0January"), marked(intro, Mark.BOLD))
        val list = parts[1].blocks[0] as ArticleBlock.Bullets
        assertEquals(listOf("Un meilleur sommeil.", "Lire la notice", "Détail"), list.items.map { it.text })
        assertEquals("https://ansm.sante.fr/a?b=1&c=2", list.items[1].spans.first { it.mark == Mark.LINK }.link)
        assertEquals(listOf("notice"), marked(list.items[1], Mark.ITALIC))
        assertEquals("🆘 Aide :\n\n0 800 23 13 13", (parts[1].blocks[1] as ArticleBlock.Note).text.text)
        assertEquals("Une\n\ncitation", (parts[2].blocks[0] as ArticleBlock.Quote).text.text)
        assertTrue((parts[2].blocks[1] as ArticleBlock.Bullets).ordered)
        assertEquals(listOf(listOf("Dose", "Effet"), listOf("1\nmg", "x < y")), (parts[2].blocks[2] as ArticleBlock.Table).rows)
        assertEquals("https://www.takologs.com/cms-api/media/83", (parts[2].blocks[3] as ArticleBlock.Picture).url)
        assertEquals(4, parts[2].blocks.size)
    }

    @Test fun scriptsAndUnsafeLinksAreDropped() {
        val parts = parse("""<script>alert('<p>x</p>')</script><style>p{}</style><p onclick="x()">Lis <a href="javascript:alert(1)">ceci</a>, <a href='intent://x#Intent;end'>cela</a> et <a href="/#/blog/un-article">ça</a></p><img src="http://x.org/a.png"><img src="file:///data/a"><iframe src="https://x.org"></iframe>""")
        val t = (parts.single().blocks.single() as ArticleBlock.Text).text
        assertEquals("Lis ceci, cela et ça", t.text)
        assertEquals(listOf("https://www.takologs.com/#/blog/un-article"), t.spans.filter { it.mark == Mark.LINK }.map { it.link })
        assertEquals("un-article", ArticleHtml.slugOf("https://www.takologs.com/#/blog/un-article"))
        assertNull(ArticleHtml.slugOf("https://takologs.com.evil.org/#/blog/un-article"))
        assertNull(ArticleHtml.slugOf("https://www.takologs.com/#/blog/../x"))
    }

    @Test fun brokenHtmlNeverFails() {
        for (h in listOf("", "<", "a < b", "<p", "<p title=\"x", "</li></ul></td></table></blockquote></div>texte", "<ul><li>a<li>b", "&#xD800;&#99999999999;&nope;&amp", "<b>gras <p>suite</b> fin", "<!-- jamais fermé", "<h2></h2><h2>  </h2>")) parse(h)
        assertEquals("a < b", ArticleHtml.plain("a < b"))
        val t = parse("<b>gras<p>suite</p></b> fin").single().blocks.map { (it as ArticleBlock.Text).text }
        assertEquals(listOf("gras", "suite", "fin"), t.map { it.text })
        assertEquals(listOf("suite"), marked(t[1], Mark.BOLD)); assertTrue(t[2].spans.isEmpty())
    }

    private fun bundled() = JSONArray(File("src/main/assets/blog.json").readText()).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

    @Test fun bundledArticlesKeepAllTheirText() {
        fun squeeze(s: String) = s.filterNot { it.isWhitespace() || it in "•-–" }
        for (o in bundled()) {
            val post = BlogPost.bundled(o)
            val body = o.getJSONArray("body")
            val want = (0 until body.length()).joinToString("") { body.getJSONObject(it).let { b -> b.optString("h") + b.optString("p") } }
            assertEquals(post.slug, squeeze(want), squeeze(post.parts.joinToString("") { (it.title ?: "") + it.blocks.joinToString("") { b -> text(b) } }))
            assertTrue(post.slug, post.parts.size > 1 && post.title.isNotEmpty() && post.cover!!.startsWith("https://"))
        }
    }

    private fun online(slug: String, date: String, status: String = "published") = JSONObject().put("slug", slug).put("status", status).put("date", date + "T08:00:00.000Z").put("title", JSONObject().put("rendered", "Titre &amp; $slug"))
        .put("content", JSONObject().put("rendered", "<p>${"mot ".repeat(450)}</p><h2>Suite</h2><p>fin</p>")).put("excerpt", JSONObject().put("rendered", "")).put("tags", JSONArray(listOf("rdr"))).put("x_cover", "https://www.takologs.com/cms-api/media/1")

    @Test fun onlineArticlesJoinTheBundledOnesAndStayOffline() = runBlocking {
        val known = bundled().first().getString("slug")
        var net: String? = JSONArray(listOf(online("tout-neuf", "2027-01-02"), online(known, "2026-12-30"), online("brouillon", "2027-01-03", "draft"), JSONObject())).toString()
        fun store() = BlogStore(ctx).apply { fetch = { net?.let { Http.Raw(200, it.toByteArray()) } ?: throw IOException("hors ligne") } }
        val s = store()
        assertTrue(s.refresh())
        val n = bundled().size
        assertEquals(n + 1, s.posts.value.size)
        assertEquals(listOf("tout-neuf", known), s.posts.value.take(2).map { it.slug })
        val first = s.posts.value.first()
        assertEquals("Titre & tout-neuf", first.title); assertEquals(2, first.minutes); assertEquals("rdr", first.tag)
        assertTrue(first.lead!!.length <= 201 && first.lead!!.endsWith("…"))
        // Sans réseau : la dernière version relevée reste lisible.
        net = null
        val off = store()
        assertFalse(off.refresh())
        assertEquals("tout-neuf", off.posts.value.first().slug)
        assertFalse(off.loading.value)
        // Une réponse vide ou illisible n'efface rien.
        net = "[]"; assertFalse(off.refresh(force = true)); net = "<html>"; assertFalse(off.refresh(force = true))
        assertEquals(n + 1, off.posts.value.size)
    }

    private fun text(b: ArticleBlock): String = when (b) {
        is ArticleBlock.Text -> b.text.text; is ArticleBlock.Quote -> b.text.text; is ArticleBlock.Note -> b.text.text
        is ArticleBlock.Bullets -> b.items.joinToString("") { it.text }; is ArticleBlock.Table -> b.rows.flatten().joinToString(""); is ArticleBlock.Picture -> ""
    }
}
