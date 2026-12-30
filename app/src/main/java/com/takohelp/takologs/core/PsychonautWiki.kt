package com.takohelp.takologs.core

import com.takohelp.takologs.TakoApp
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Fiche PsychonautWiki lue en direct : données de l'API et présentation de l'article. */
class WikiCard(val data: JSONObject, val extract: String)

/** Mêmes sources que l'app iPhone : l'API publique d'abord, puis le relais du site TakoLogs. */
object PsychonautWiki {
    private const val HOUR = 3_600_000L
    private const val QUERY = """query (${'$'}q: String) { substances(query: ${'$'}q) {
        name url commonNames systematicName addictionPotential toxicity crossTolerances
        class { chemical psychoactive } tolerance { full half zero }
        dangerousInteractions { name } unsafeInteractions { name } uncertainInteractions { name }
        images { image thumb }
        roas { name
          dose { units threshold light { min max } common { min max } strong { min max } heavy }
          duration { onset { min max units } comeup { min max units } peak { min max units } offset { min max units } total { min max units } afterglow { min max units } }
          bioavailability { min max } } } }"""

    private val cache = ConcurrentHashMap<String, Pair<Long, WikiCard>>()

    private fun relay() = TakoApp.instance.account.baseUrl() + "/pw-api.php"

    private suspend fun ask(url: String, body: JSONObject): JSONObject? = runCatching { Http.request(url, body = body, timeoutMs = 15_000) }.getOrNull()
        ?.takeIf { it.status in 200..299 }?.let { runCatching { JSONObject(it.body) }.getOrNull() }

    private suspend fun search(q: String): List<JSONObject> {
        fun body() = JSONObject().put("query", QUERY).put("variables", JSONObject().put("q", q))
        fun found(o: JSONObject?) = o?.optJSONObject("data")?.optJSONArray("substances").mapObjects { it }
        return found(ask("https://api.psychonautwiki.org/", body())).ifEmpty { found(ask(relay(), body().put("kind", "graphql"))) }
    }

    private suspend fun extract(title: String): String {
        val url = "https://psychonautwiki.org/w/api.php?action=query&prop=extracts&exintro=1&explaintext=1&redirects=1&format=json&origin=*&titles=" + URLEncoder.encode(title, "UTF-8")
        val pages = runCatching { JSONObject(Http.request(url, "GET", timeoutMs = 15_000).body) }.getOrNull()?.optJSONObject("query")?.optJSONObject("pages")
        val text = pages?.keys()?.asSequence()?.firstOrNull()?.let { pages.optJSONObject(it)?.str("extract") }?.trim()?.replace(Regex("\\s+"), " ")
        if (text != null && text.length > 40) return text
        return ask(relay(), JSONObject().put("kind", "extract").put("title", title))?.str("extract")?.takeIf { it.length > 40 } ?: ""
    }

    /** Cherche la fiche d'une substance par son nom anglais, son nom, ses alias puis son identifiant. */
    suspend fun fetch(s: Substance): WikiCard? {
        cache[s.slug]?.let { (at, card) -> if (System.currentTimeMillis() - at < HOUR) return card }
        val names = (listOf(s.en?.str("name"), s.name) + s.aliases + s.slug.replace('-', ' ')).mapNotNull { it?.trim()?.ifEmpty { null } }.distinctBy { it.lowercase() }.take(6)
        val known = names.map { it.lowercase() }
        for (q in names) {
            val found = search(q).ifEmpty { null } ?: continue
            val pick = found.firstOrNull { it.optString("name").lowercase() in known }
                ?: found.firstOrNull { o -> o.optJSONArray("commonNames").strings().any { it.lowercase() in known } } ?: found[0]
            return WikiCard(pick, extract(pick.optString("name"))).also { cache[s.slug] = System.currentTimeMillis() to it }
        }
        return null
    }
}
