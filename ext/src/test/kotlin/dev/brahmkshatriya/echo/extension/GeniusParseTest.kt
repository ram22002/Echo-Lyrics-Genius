package dev.brahmkshatriya.echo.extension

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeniusParseTest {

    @Test
    fun extractsContainersAndStripsMarkup() {
        val html = """
            <div class="x"><div data-lyrics-container="true" class="Lyrics__Container">
              <div>First <b>line</b></div><br/>Second &amp; third
            </div></div>
            <div data-lyrics-container='true'><div>[Verse 1]</div><div>Fourth</div></div>
        """.trimIndent()
        val text = extractLyrics(html)
        assertTrue(text.contains("First line"))
        assertTrue(text.contains("Second & third"))
        assertTrue(text.contains("Fourth"))
        assertEquals(false, text.contains("[Verse 1]"))
        assertEquals(false, text.contains("<div"))
        assertEquals(false, text.contains("data-lyrics-container"))
    }

    @Test
    fun emptyPageYieldsNothing() {
        assertEquals("", extractLyrics("<html><body>nothing</body></html>"))
    }
}
