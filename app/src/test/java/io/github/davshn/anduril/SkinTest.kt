package io.github.davshn.anduril

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinTest {
    private val css = File("src/main/assets/page/skin.css").readText().replace(Regex("\\s+"), " ")

    @Test
    fun aNarrowScreenLetsTheBotRowShrinkSoNodsButtonsStayOnScreen() {
        val narrow = Regex("@media \\(max-width: 760px\\) \\{(.*?)\\} \\}").find(css)?.groupValues?.get(1)
        assertTrue("no narrow-screen block in skin.css", narrow != null)
        assertTrue(narrow!!.contains(".sidebar .bot-nav { min-width: 0;"))
        assertTrue(narrow.contains(".sidebar .bot-list { min-width: 0; flex: 1 1 auto;"))
    }
}
