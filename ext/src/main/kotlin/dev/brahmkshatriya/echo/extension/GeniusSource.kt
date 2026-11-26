package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.common.models.Lyrics
import dev.brahmkshatriya.echo.common.models.Track
import dev.brahmkshatriya.echo.common.settings.Setting
import dev.brahmkshatriya.echo.common.settings.Settings

/**
 * Genius. The mobile search API answers JSON, the song API no longer exposes lyrics, so the
 * lyrics page is scraped for its data-lyrics-container blocks. Genius has no timestamps, so
 * the result is always Lyrics.Simple; no timing is invented.
 *
 * The search endpoint rejects a desktop Chrome UA with 403 and accepts a Safari UA, which is
 * why the request carries an explicit one.
 */
internal class GeniusSource : LyricsSource {

    private val throttle = Throttle(500)

    override suspend fun search(track: Track, settings: Settings?): List<Lyrics> {
        val query = track.query()
        if (query.title.isBlank() || query.artist.isBlank()) return emptyList()
        val term = Http.encode(track.title + " " + query.artist)
        throttle.await()
        val body = runCatching {
            Http.get("https://genius.com/api/search/multi?q=$term", HEADERS)
        }.getOrNull() ?: return emptyList()
        val sections = runCatching {
            Http.json(body).obj()?.obj("response")?.arr("sections").objects()
        }.getOrNull() ?: return emptyList()

        val results = mutableListOf<Pair<Candidate, String>>()
        for (section in sections) {
            for (hit in section.arr("hits").objects()) {
                val result = hit.obj("result") ?: continue
                val url = result.str("url") ?: continue
                val title = result.str("title") ?: result.str("full_title") ?: continue
                val artist = result.obj("primary_artist")?.str("name").orEmpty()
                if (url.contains("/albums/") || url.contains("/artists/")) continue
                results += Candidate(title, artist) to url
            }
        }

        return results.filter { Match.accept(query, it.first) }
            .sortedByDescending { Match.score(query, it.first) }
            .distinctBy { (_, url) -> url }
            .take(6)
            .map { (candidate, url) ->
                Lyrics(
                    id = "genius:" + candidateId(url),
                    title = candidate.title,
                    subtitle = candidate.artist + " • Genius (plain)",
                    lyrics = null,
                    extras = mapOf("url" to url),
                )
            }
    }

    override suspend fun load(lyrics: Lyrics, settings: Settings?): Lyrics {
        val url = lyrics.extras["url"] ?: throw LyricsException("Genius candidate is missing its page URL")
        throttle.await()
        val html = Http.get(url, PAGE_HEADERS)
        val text = extractLyrics(html)
        if (text.isBlank()) throw LyricsException("Genius page had no lyrics containers")
        return lyrics.copy(lyrics = plain(text))
    }

    companion object {
        private const val SAFARI_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
            "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"

        private val HEADERS = mapOf(
            "User-Agent" to SAFARI_UA,
            "Accept" to "application/json",
            "Referer" to "https://genius.com/",
        )

        /** The song page is HTML and answers 404 when the client asks for JSON. */
        private val PAGE_HEADERS = mapOf(
            "User-Agent" to SAFARI_UA,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "en-US,en;q=0.9",
            "Referer" to "https://genius.com/",
        )

        fun settings(): List<Setting> = emptyList()
    }
}

private val CONTAINER_START = Regex("""<div[^>]*data-lyrics-container\s*=\s*["']true["'][^>]*>""", RegexOption.IGNORE_CASE)
private val DIV_TAG = Regex("""<(/?)div\b[^>]*>""", RegexOption.IGNORE_CASE)
private val BREAK = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
private val PARAGRAPH_END = Regex("""</(?:p|div)\s*>""", RegexOption.IGNORE_CASE)
private val ANY_TAG = Regex("""<[^>]+>""")
private val SECTION_HEADER = Regex("""^\[[^]]{0,60}]$""")
private val SCRIPT = Regex("""<script\b[^>]*>[\s\S]*?</script\s*>""", RegexOption.IGNORE_CASE)
private val STYLE = Regex("""<style\b[^>]*>[\s\S]*?</style\s*>""", RegexOption.IGNORE_CASE)

/** Extracts and cleans the text of every data-lyrics-container block. */
internal fun extractLyrics(page: String): String {
    // Script bodies contain markup-looking strings that would break the div depth count.
    val html = SCRIPT.replace(STYLE.replace(page, " "), " ")
    val builder = StringBuilder()
    var cursor = 0
    while (true) {
        val start = CONTAINER_START.find(html, cursor) ?: break
        val contentStart = start.range.last + 1
        var depth = 1
        var index = contentStart
        var end = html.length
        while (index < html.length) {
            val tag = DIV_TAG.find(html, index) ?: break
            depth += if (tag.groupValues[1].isEmpty()) 1 else -1
            index = tag.range.last + 1
            if (depth == 0) {
                end = tag.range.first
                break
            }
        }
        builder.append(html.substring(contentStart, end)).append('\n')
        cursor = end + 1
    }
    return clean(builder.toString())
}

private fun clean(html: String): String {
    var text = BREAK.replace(html, "\n")
    text = PARAGRAPH_END.replace(text, "\n")
    text = ANY_TAG.replace(text, "")
    text = decodeEntities(text)
    return text.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !SECTION_HEADER.matches(it) }
        .joinToString("\n")
}
