package com.minimallauncher

import java.net.URI
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Headline(val title: String, val link: String, val source: String, val time: Long)

/** A small, forgiving RSS and Atom reader: real feeds are often not valid XML. */
object Feed {
    private val opt = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    private val item = Regex("<(item|entry)(?:\\s[^>]*)?>(.*?)</\\1\\s*>", opt)
    private val linkTag = Regex("<link\\b([^>]*)>", opt)
    private val attr = Regex("([a-zA-Z:-]+)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')", opt)

    fun isFeed(body: String): Boolean {
        val head = body.take(3000).lowercase(Locale.ROOT)
        return "<rss" in head || "<rdf:rdf" in head || "<feed" in head
    }

    fun parse(body: String, source: String, max: Int = 30): List<Headline> =
        item.findAll(body).take(max).mapNotNull { m ->
            val block = m.groupValues[2]
            val title = tag(block, "title")?.let(::clean).orEmpty()
            val link = linkOf(block)
            if (title.isEmpty() || !link.startsWith("http")) null
            else Headline(title, link, source, dateOf(block))
        }.toList()

    /** Looks in a web page for the feed it advertises. */
    fun discover(html: String, base: String): String? =
        linkTag.findAll(html).map { attrs(it.groupValues[1]) }
            .firstOrNull { a ->
                val type = a["type"].orEmpty().lowercase(Locale.ROOT)
                "alternate" in a["rel"].orEmpty().lowercase(Locale.ROOT) &&
                    ("rss" in type || "atom" in type) &&
                    "comment" !in a["title"].orEmpty().lowercase(Locale.ROOT) && a["href"] != null
            }?.get("href")?.let { resolve(base, decode(it)) }

    /** Addresses many sites use for a feed they do not advertise. */
    fun guesses(url: String): List<String> {
        val page = url.trimEnd('/')
        return listOf("$page/feed", "$page/rss", "$page/rss.xml").distinct()
    }

    /** Last resort for a site without its own feed: its stories as listed by Google News. */
    fun googleNews(url: String): String {
        val u = runCatching { URI(url) }.getOrNull()
        val host = u?.host.orEmpty().removePrefix("www.")
        val q = URLEncoder.encode("site:$host when:30d", "UTF-8")
        return "https://news.google.com/rss/search?q=$q&hl=id&gl=ID&ceid=ID:id"
    }

    fun tidyAddress(raw: String): String? {
        val t = raw.trim()
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        val url = when {
            t.startsWith("https://", true) -> t
            t.startsWith("http://", true) -> "https://" + t.substring(7)
            "://" in t -> return null
            else -> "https://$t"
        }
        val host = runCatching { URI(url).host }.getOrNull() ?: return null
        return if ('.' in host) url else null
    }

    private fun linkOf(block: String): String {
        tag(block, "link")?.let(::clean)?.takeIf { it.startsWith("http") }?.let { return it }
        val links = linkTag.findAll(block).map { attrs(it.groupValues[1]) }.filter { it["href"] != null }.toList()
        val best = links.firstOrNull { it["rel"] == null || it["rel"] == "alternate" } ?: links.firstOrNull()
        return best?.get("href")?.let(::decode) ?: tag(block, "guid")?.let(::clean).orEmpty()
    }

    private fun attrs(s: String): Map<String, String> = attr.findAll(s).associate {
        it.groupValues[1].lowercase(Locale.ROOT) to (it.groupValues[3] + it.groupValues[4])
    }

    private fun tag(block: String, name: String): String? =
        Regex("<$name(?:\\s[^>]*)?(?<!/)>(.*?)</$name\\s*>", opt).find(block)?.groupValues?.get(1)

    private fun dateOf(block: String): Long {
        val raw = (tag(block, "pubDate") ?: tag(block, "published") ?: tag(block, "updated") ?: tag(block, "dc:date"))
            ?.let(::clean) ?: return 0
        return date(raw)
    }

    fun date(raw: String): Long {
        for (f in listOf(DateTimeFormatter.RFC_1123_DATE_TIME, DateTimeFormatter.ISO_OFFSET_DATE_TIME)) {
            runCatching { return OffsetDateTime.parse(raw, f).toEpochSecond() }
        }
        return runCatching { LocalDateTime.parse(raw.take(19).replace(' ', 'T')).toEpochSecond(ZoneOffset.UTC) }.getOrDefault(0)
    }

    private fun clean(s: String): String {
        val raw = s.replace("<![CDATA[", "").replace("]]>", "")
        // Decoded twice because many feeds escape their titles twice.
        return decode(decode(raw).replace(Regex("<[^>]+>"), "")).replace(Regex("\\s+"), " ").trim()
    }

    private val named = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "rsquo" to "\u2019", "lsquo" to "\u2018", "rdquo" to "\u201D", "ldquo" to "\u201C",
        "ndash" to "\u2013", "mdash" to "\u2014", "hellip" to "\u2026",
    )

    private fun decode(s: String): String = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);").replace(s) { m ->
        val e = m.groupValues[1]
        val code = when {
            e.startsWith("#x", true) -> e.drop(2).toIntOrNull(16)
            e.startsWith("#") -> e.drop(1).toIntOrNull()
            else -> return@replace named[e] ?: m.value
        }
        if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
    }

    private fun resolve(base: String, href: String): String? = runCatching { URI(base).resolve(href).toString() }.getOrNull()
}
