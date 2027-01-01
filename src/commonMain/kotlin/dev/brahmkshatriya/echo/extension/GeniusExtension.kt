package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.Extension
import dev.brahmkshatriya.echo.dsl.extension
import dev.brahmkshatriya.echo.models.toFeedPage

/**
 * Echo Wasm entry point for Genius.
 */
@Extension("echo_lyrics_genius")
val echo_lyrics_genius = extension {
    val lyricsSettings: LyricsSettings? = null
    val source: LyricsSource = GeniusSource()

    lyrics {
        forTrack { track, _ ->
            source.search(http, track, lyricsSettings).toFeedPage()
        }
        load { lyrics ->
            val loaded = source.load(http, lyrics, lyricsSettings)
            if (loaded.content == null) throw LyricsException("No lyrics available for this candidate")
            loaded
        }
    }
}
