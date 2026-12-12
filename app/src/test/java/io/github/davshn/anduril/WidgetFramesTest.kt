package io.github.davshn.anduril

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetFramesTest {
    private val res = File("src/main/res")
    private val frames = (1..18).map { "%02d".format(it) }

    @Test
    fun everyFrameIsAPngShownWithoutFiltering() {
        for (n in frames) {
            assertTrue("anduril_idle_$n.png", File(res, "drawable-nodpi/anduril_idle_$n.png").isFile)
            val wrapper = File(res, "drawable/anduril_idle_frame_$n.xml").readText()
            assertTrue(wrapper.contains("android:src=\"@drawable/anduril_idle_$n\""))
            assertTrue(wrapper.contains("android:filter=\"false\""))
        }
    }

    @Test
    fun theWidgetPlaysTheFramesInOrderAtSixPerSecond() {
        val layout = File(res, "layout/widget_voice.xml").readText()
        val shown = Regex("@drawable/anduril_idle_frame_(\\d\\d)").findAll(layout).map { it.groupValues[1] }.toList()
        assertEquals(frames, shown)
        assertTrue(layout.contains("android:autoStart=\"true\""))
        assertTrue(layout.contains("android:flipInterval=\"167\""))
    }

    @Test
    fun theTwoTapZonesKeepTheirIds() {
        val layout = File(res, "layout/widget_voice.xml").readText()
        assertTrue(layout.contains("@+id/widget_open"))
        assertTrue(layout.contains("@+id/widget_voice"))
    }
}
