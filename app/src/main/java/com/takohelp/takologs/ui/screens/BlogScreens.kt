package com.takohelp.takologs.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.takohelp.takologs.ui.kit.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Share
import com.takohelp.takologs.ui.kit.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.takohelp.takologs.ui.kit.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.ArticleBlock
import com.takohelp.takologs.core.ArticleHtml
import com.takohelp.takologs.core.ArticlePart
import com.takohelp.takologs.core.BlogPost
import com.takohelp.takologs.core.Mark
import com.takohelp.takologs.core.RichText
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.EmptyState
import com.takohelp.takologs.ui.LocalPalette
import com.takohelp.takologs.ui.SectionHeader
import com.takohelp.takologs.ui.TakoCard
import com.takohelp.takologs.ui.TakoChip
import com.takohelp.takologs.ui.TakoScreen
import com.takohelp.takologs.ui.inkOn
import com.takohelp.takologs.ui.rememberFileImage
import kotlinx.coroutines.launch
import java.io.File

// Blog : liste des articles, et lecture en blocs (introduction, parties numérotées, listes, citations, encadrés).

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlogScreen(nav: NavHostController) {
    val blog = TakoApp.instance.blog
    val p = LocalPalette.current
    val scope = rememberMainScope()
    val posts by blog.posts.collectAsState()
    val loading by blog.loading.collectAsState()
    var offline by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { offline = !blog.refresh() }
    TakoScreen("Blog", { nav.popBackStack() }) { m ->
        PullToRefreshBox(loading && posts.isNotEmpty(), { scope.launch { offline = !blog.refresh(force = true) } }, m.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { SectionHeader(tl("Réduction des risques", "Harm reduction"), tl("Articles", "Articles")) }
                if (offline) item { Text(tl("Pas de connexion : voici les articles gardés sur ton téléphone.", "No connection: here are the articles kept on your phone."), style = MaterialTheme.typography.bodySmall, color = p.secondary) }
                if (posts.isEmpty() && !loading) item { EmptyState("📰", tl("Aucun article", "No articles"), tl("Tire vers le bas pour réessayer.", "Pull down to try again.")) }
                items(posts, key = { it.slug }) { post ->
                    TakoCard(onClick = { nav.navigate("blog/${post.slug}") }, padding = 0.dp) {
                        Picture(post.cover, 160.dp)
                        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Meta(post)
                            Text(post.title, style = MaterialTheme.typography.titleMedium, color = p.foreground)
                            post.lead?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = p.secondary, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Meta(post: BlogPost) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        post.tag?.let { Text(it, Modifier.clip(CircleShape).background(p.accent.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = p.foreground) }
        Box(Modifier.weight(1f))
        Text(tl("${post.minutes} min de lecture", "${post.minutes} min read"), style = MaterialTheme.typography.labelMedium, color = p.secondary)
    }
}

/** Couverture d'un article : son image, ou l'emoji de la substance dont il parle sur un dégradé. */
@Composable
fun BlogCover(post: BlogPost, height: Dp) {
    val app = TakoApp.instance
    val about = remember(post.slug) { (post.title + " " + post.tag.orEmpty()).split(Regex("[ ,:;!?«»()’']+")).filter { it.length >= 3 }.firstNotNullOfOrNull { app.catalog.find(it) } }
    Picture(post.cover, height, about?.emoji ?: "📰", about?.let { categoryTint(it.category) })
}

/** Image d'article ; sans réseau, un dégradé aux couleurs du thème. `height` nul : proportions de l'image. */
@Composable
internal fun Picture(url: String?, height: Dp?, emoji: String = "📰", tint: Color? = null) {
    val p = LocalPalette.current
    val blog = TakoApp.instance.blog
    val file by produceState<File?>(null, url) { value = url?.let { blog.picture(it) } }
    val img = rememberFileImage(file, 1280)
    if (height == null && img == null) return
    val shape = if (height == null) Modifier.aspectRatio(img!!.let { (it.width.toFloat() / it.height).coerceIn(0.5f, 3f) }).clip(RoundedCornerShape(16.dp)) else Modifier.height(height)
    Box(Modifier.fillMaxWidth().then(shape).background(Brush.linearGradient((tint ?: p.accent).let { listOf(it.copy(alpha = 0.75f), it.copy(alpha = 0.25f), p.accent.copy(alpha = 0.35f)) })), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Text(emoji, Modifier.clearAndSetSemantics {}, fontSize = 50.sp)
    }
}

private fun open(ctx: Context, nav: NavHostController, link: String) {
    val slug = ArticleHtml.slugOf(link)
    if (slug != null) nav.navigate("blog/$slug") else runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
fun BlogPostScreen(nav: NavHostController, slug: String) {
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val blog = TakoApp.instance.blog
    val posts by blog.posts.collectAsState()
    var ready by remember { mutableStateOf(false) }
    val post = posts.firstOrNull { it.slug == slug }
    LaunchedEffect(slug) { blog.open(); if (blog.posts.value.none { it.slug == slug }) blog.refresh(force = true); ready = true }
    fun share(b: BlogPost) = ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, b.title).putExtra(Intent.EXTRA_TEXT, "${b.title}\n${b.webUrl}"), tl("Partager cet article", "Share this article")))
    TakoScreen("", { nav.popBackStack() }, actions = { if (post != null) IconButton({ share(post) }) { Icon(Icons.Default.Share, tl("Partager cet article", "Share this article"), tint = p.foreground) } }) { m ->
        if (post == null) { if (ready) EmptyState("📰", tl("Article introuvable", "Article not found"), tl("Il a peut-être été retiré, ou la connexion manque.", "It may have been removed, or there is no connection.")); return@TakoScreen }
        val link: (String) -> Unit = { open(ctx, nav, it) }
        SelectionContainer(m) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { Box(Modifier.clip(RoundedCornerShape(26.dp))) { Picture(post.cover, 210.dp) } }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        post.kicker?.let { Text(it.uppercase(), style = MaterialTheme.typography.labelMedium, color = p.accent) }
                        Text(post.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, color = p.foreground)
                        Meta(post)
                    }
                }
                if (post.html == null) post.lead?.let { item { Lead { Text(it, style = big(), color = p.foreground) } } }
                val titled = post.parts.any { it.title != null }
                val first = post.parts.indexOfFirst { it.title != null }
                items(post.parts.size) { i ->
                    val part = post.parts[i]
                    // Introduction en avant, sauf pour un article sans aucune partie.
                    if (part.title == null && titled && i < first && post.html != null) Lead { Blocks(part, link, lead = true) }
                    else TakoCard(padding = 18.dp) {
                        part.title?.let { t ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(28.dp).clip(CircleShape).background(p.accent).clearAndSetSemantics {}, contentAlignment = Alignment.Center) { Text("${i - first + 1}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = inkOn(p.accent)) }
                                Text(t, Modifier.padding(start = 10.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = p.foreground)
                            }
                        }
                        Blocks(part, link)
                    }
                }
                post.quote?.let { item { TakoCard(tint = p.accent, padding = 18.dp) { Quote(RichText(it), link) } } }
                item {
                    TakoCard {
                        Text(tl("Partage cet article : ça peut aider un·e pote.", "Share this article: it might help a friend."), style = MaterialTheme.typography.titleSmall, color = p.foreground)
                        Button({ share(post) }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Share, null); Text(tl("Partager…", "Share…"), Modifier.padding(start = 8.dp)) }
                    }
                }
            }
        }
    }
}

@Composable private fun big() = MaterialTheme.typography.titleMedium.copy(lineHeight = 26.sp)
@Composable private fun body() = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp)

/** Filet à gauche : introduction, encadré. */
@Composable
internal fun Lead(content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.accent.copy(alpha = 0.12f)).height(IntrinsicSize.Min).padding(16.dp)) {
        Box(Modifier.width(4.dp).fillMaxHeight().clip(CircleShape).background(p.accent))
        Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun Quote(t: RichText, link: (String) -> Unit) {
    val p = LocalPalette.current
    Row {
        Icon(Icons.Default.FormatQuote, null, Modifier.size(26.dp), tint = p.accent)
        Text(rich(t, link), Modifier.padding(start = 10.dp), style = big().copy(fontStyle = FontStyle.Italic), color = p.foreground)
    }
}

@Composable
private fun Blocks(part: ArticlePart, link: (String) -> Unit, lead: Boolean = false) {
    val p = LocalPalette.current
    val style: TextStyle = body()
    part.blocks.forEachIndexed { i, b ->
        when (b) {
            is ArticleBlock.Text -> Text(rich(b.text, link), style = if (lead && i == 0) big() else style, color = p.foreground)
            is ArticleBlock.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                b.items.forEachIndexed { n, t ->
                    Row {
                        if (b.ordered) Text("${n + 1}.", Modifier.padding(end = 10.dp), style = style.copy(fontWeight = FontWeight.Bold), color = p.accent)
                        else Box(Modifier.padding(top = 10.dp, end = 12.dp).size(7.dp).clip(CircleShape).background(p.accent))
                        Text(rich(t, link), style = style, color = p.foreground)
                    }
                }
            }
            is ArticleBlock.Quote -> Quote(b.text, link)
            is ArticleBlock.Note -> Lead { Text(rich(b.text, link), style = style, color = p.foreground) }
            is ArticleBlock.Picture -> Picture(b.url, null)
            is ArticleBlock.Table -> Table(b.rows)
        }
    }
}

@Composable
private fun Table(rows: List<List<String>>) {
    val p = LocalPalette.current
    val n = rows.maxOf { it.size }
    // Au-delà de trois colonnes, le tableau défile au lieu de s'écraser.
    val wide = n > 3
    Column((if (wide) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()).clip(RoundedCornerShape(12.dp)).background(p.foreground.copy(alpha = 0.05f))) {
        rows.forEachIndexed { r, row ->
            Row(if (r == 0) Modifier.background(p.accent.copy(alpha = 0.16f)) else Modifier) {
                repeat(n) { c -> Text(row.getOrElse(c) { "" }, (if (wide) Modifier.width(150.dp) else Modifier.weight(1f)).padding(8.dp), style = MaterialTheme.typography.bodySmall, fontWeight = if (r == 0) FontWeight.Bold else null, color = p.foreground) }
            }
        }
    }
}

/** Texte de l'article avec ses gras, italiques et liens. */
@Composable
private fun rich(t: RichText, open: (String) -> Unit): AnnotatedString {
    val accent = LocalPalette.current.accent
    return remember(t, accent) {
        buildAnnotatedString {
            append(t.text)
            for (s in t.spans) when (s.mark) {
                Mark.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), s.start, s.end)
                Mark.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), s.start, s.end)
                Mark.LINK -> addLink(LinkAnnotation.Clickable(s.link, TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline))) { open(s.link) }, s.start, s.end)
            }
        }
    }
}
