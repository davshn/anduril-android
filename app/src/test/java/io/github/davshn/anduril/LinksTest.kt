package io.github.davshn.anduril

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinksTest {
    @Test
    fun nodOpensInTheApp() {
        assertTrue(Links.isNod("https://nod.davshn.tech/"))
        assertTrue(Links.isNod("https://NOD.davshn.tech/chats/42?x=1"))
    }

    @Test
    fun everythingElseGoesOut() {
        assertFalse(Links.isNod("http://nod.davshn.tech/"))
        assertFalse(Links.isNod("https://davshn.tech/"))
        assertFalse(Links.isNod("https://nod.davshn.tech.evil.com/"))
        assertFalse(Links.isNod("https://github.com/davshn"))
        assertFalse(Links.isNod("not a url"))
        assertFalse(Links.isNod(null))
    }
}
