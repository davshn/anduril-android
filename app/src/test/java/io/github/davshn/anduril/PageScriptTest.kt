package io.github.davshn.anduril

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageScriptTest {
    private val script = PageScript.build { path -> if (path.endsWith(".css")) "/* $path */ a { content: \"x\" }" else "// $path" }

    @Test
    fun theStylesComeBeforeTheScriptsThatUseThem() {
        val at = listOf("const ANDURIL_CSS", "// page/skin.js", "// page/theme.js", "// page/voice.js", "// page/notify.js", "// page/heal.js").map(script::indexOf)
        assertTrue("every part is in: $at", at.all { it >= 0 })
        assertTrue("in order: $at", at.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun theStylesGoInAsOneQuotedString() {
        assertTrue(script.contains("const ANDURIL_CSS = \"/* page/skin.css */ a { content: \\\"x\\\" }\""))
    }

    @Test
    fun thePageReadsTheSameDayAsTheBars() {
        assertTrue(script.contains("const ANDURIL_DAY_START = ${Forest.DAY_START}\n"))
        assertTrue(script.contains("const ANDURIL_DAY_END = ${Forest.DAY_END}\n"))
    }

    @Test
    fun runsOnlyOnceAndOnlyInTheTopFrame() {
        assertTrue(script.contains("window.top !== window"))
        assertTrue(script.contains("self.andurilLoaded"))
    }

    @Test
    fun quotesWhatWouldBreakAString() {
        assertEquals("\"a\\\\b\\\"c\\nd\\re\\u2028f\\u2029\"", PageScript.jsString("a\\b\"c\nd\re f "))
    }
}
