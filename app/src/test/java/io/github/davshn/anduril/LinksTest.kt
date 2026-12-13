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

    @Test
    fun webMailAndPhoneLinksCanGoOut() {
        assertTrue(Links.canGoOut("https://github.com/davshn"))
        assertTrue(Links.canGoOut("http://example.com"))
        assertTrue(Links.canGoOut("mailto:someone@example.com"))
        assertTrue(Links.canGoOut("tel:+34600000000"))
    }

    @Test
    fun otherSchemesNeverLaunchAnApp() {
        assertFalse(Links.canGoOut("intent://scan#Intent;scheme=zxing;end"))
        assertFalse(Links.canGoOut("market://details?id=x"))
        assertFalse(Links.canGoOut("javascript:alert(1)"))
        assertFalse(Links.canGoOut("file:///sdcard/x"))
        assertFalse(Links.canGoOut(null))
    }

    @Test
    fun onlyTheDefaultPortIsNod() {
        assertTrue(Links.isNod("https://nod.davshn.tech:443/"))
        assertFalse(Links.isNod("https://nod.davshn.tech:8443/"))
        assertFalse(Links.isNod("https://nod.davshn.tech:80/"))
    }

    @Test
    fun onlyTheFrontPageIsHome() {
        assertTrue(Links.isHome("https://nod.davshn.tech"))
        assertTrue(Links.isHome("https://nod.davshn.tech/"))
        assertFalse(Links.isHome("https://nod.davshn.tech/chats/42"))
        assertFalse(Links.isHome("https://nod.davshn.tech/?do=delete-all"))
        assertFalse(Links.isHome("https://nod.davshn.tech/#/settings"))
        assertFalse(Links.isHome("https://example.com/"))
    }

    @Test
    fun onlyAnAddressShortEnoughToReadIsAsked() {
        assertTrue(Links.canBeAsked("https://nod.davshn.tech/chat/1"))
        assertTrue(Links.canBeAsked("https://nod.davshn.tech/" + "a".repeat(Links.MAX_ASKED - 24)))
        assertFalse(Links.canBeAsked("https://nod.davshn.tech/" + "a".repeat(Links.MAX_ASKED - 23)))
    }
}
