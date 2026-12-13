package io.github.davshn.anduril

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class DownloadsTest {
    private val cookieOf = { _: String -> "session=secret" }

    private fun follow(pages: Map<String, String?>): Pair<String?, List<Pair<String, String?>>> {
        val asked = mutableListOf<Pair<String, String?>>()
        val found = Downloads.follow("https://nod.davshn.tech/file", cookieOf) { url, cookie ->
            asked += url to cookie
            if (url in pages) Downloads.Moved(pages[url]) else Downloads.Found(url)
        }
        return found to asked
    }

    @Test
    fun aFileOnNodIsAskedWithTheCookie() {
        val (found, asked) = follow(emptyMap())
        assertEquals("https://nod.davshn.tech/file", found)
        assertEquals(listOf("https://nod.davshn.tech/file" to "session=secret"), asked)
    }

    @Test
    fun aRedirectToAnotherSiteNeverCarriesTheCookie() {
        val (found, asked) = follow(mapOf("https://nod.davshn.tech/file" to "https://cdn.example.com/f.bin"))
        assertEquals("https://cdn.example.com/f.bin", found)
        assertEquals("https://cdn.example.com/f.bin" to null, asked.last())
    }

    @Test
    fun aRedirectToAnotherPortOfNodNeverCarriesTheCookie() {
        val (_, asked) = follow(mapOf("https://nod.davshn.tech/file" to "https://nod.davshn.tech:8443/f.bin"))
        assertEquals("https://nod.davshn.tech:8443/f.bin" to null, asked.last())
    }

    @Test
    fun aRelativeRedirectStaysOnNodWithTheCookie() {
        val (found, asked) = follow(mapOf("https://nod.davshn.tech/file" to "/files/1.bin"))
        assertEquals("https://nod.davshn.tech/files/1.bin", found)
        assertEquals("session=secret", asked.last().second)
    }

    @Test
    fun aRedirectOffHttpsIsRefused() {
        assertNull(follow(mapOf("https://nod.davshn.tech/file" to "http://cdn.example.com/f.bin")).first)
        assertNull(follow(mapOf("https://nod.davshn.tech/file" to "file:///sdcard/x")).first)
        assertNull(follow(mapOf("https://nod.davshn.tech/file" to null)).first)
    }

    @Test
    fun anEndlessRedirectIsDropped() {
        val (found, asked) = follow(mapOf("https://nod.davshn.tech/file" to "https://nod.davshn.tech/file"))
        assertNull(found)
        assertEquals(Downloads.MAX_HOPS, asked.size)
    }

    @Test
    fun aCopyTellsEachPercentOnce() {
        val bytes = ByteArray(1_000_000) { it.toByte() }
        val out = ByteArrayOutputStream()
        val told = mutableListOf<Int>()
        Downloads.copy(ByteArrayInputStream(bytes), out, bytes.size.toLong(), told::add)
        assertTrue(bytes.contentEquals(out.toByteArray()))
        assertEquals(told.distinct(), told)
        assertEquals(told.sorted(), told)
        assertEquals(100, told.last())
        assertTrue(told.all { it in 1..100 })
    }

    @Test
    fun aCopyOfUnknownLengthTellsNothing() {
        val out = ByteArrayOutputStream()
        val told = mutableListOf<Int>()
        Downloads.copy(ByteArrayInputStream(ByteArray(50_000)), out, -1, told::add)
        assertEquals(50_000, out.size())
        assertTrue(told.isEmpty())
    }

    @Test
    fun aCopyLongerThanItSaidStopsAtAHundred() {
        val told = mutableListOf<Int>()
        Downloads.copy(ByteArrayInputStream(ByteArray(50_000)), ByteArrayOutputStream(), 10_000, told::add)
        assertEquals(100, told.max())
    }
}
