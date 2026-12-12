package io.github.davshn.anduril

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class AcceptTest {
    private val types = mapOf("pdf" to "application/pdf", "png" to "image/png")
    private fun of(vararg accept: String) = Accept.mimeTypes(arrayOf(*accept)) { types[it] }

    @Test
    fun anEmptyListAllowsAnyFile() {
        assertArrayEquals(arrayOf("*/*"), of())
        assertArrayEquals(arrayOf("*/*"), of("", " "))
    }

    @Test
    fun mimeTypesPassAsTheyAre() {
        assertArrayEquals(arrayOf("image/*", "application/pdf"), of("image/*", "application/pdf"))
    }

    @Test
    fun extensionsBecomeTheirType() {
        assertArrayEquals(arrayOf("application/pdf", "image/png"), of(".PDF", ".png"))
    }

    @Test
    fun commaJoinedEntriesAreSplitAndRepeatsDropped() {
        assertArrayEquals(arrayOf("application/pdf", "image/png"), of(".pdf, application/pdf,image/png"))
    }

    @Test
    fun onlyUnknownExtensionsAllowAnyFile() {
        assertArrayEquals(arrayOf("*/*"), of(".xyz"))
        assertArrayEquals(arrayOf("application/pdf"), of(".xyz", ".pdf"))
    }
}
