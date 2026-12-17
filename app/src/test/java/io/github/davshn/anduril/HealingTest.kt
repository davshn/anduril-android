package io.github.davshn.anduril

import io.github.davshn.anduril.Healing.Step
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HealingTest {
    @Test
    fun waitsWhileAndroidKeepsTheNetworkFromTheApp() {
        assertEquals(Step.WAIT, Healing.step(usable = false, stuck = true, now = 50_000, lastReload = null))
        assertEquals(Step.WAIT, Healing.step(usable = false, stuck = false, now = 50_000, lastReload = null))
    }

    @Test
    fun reloadsAPageLeftStuckOnceTheNetworkIsBack() {
        assertEquals(Step.RELOAD, Healing.step(usable = true, stuck = true, now = 50_000, lastReload = null))
    }

    @Test
    fun onlyTellsAPageThatLoadedThatTheNetworkIsBack() {
        assertEquals(Step.NUDGE, Healing.step(usable = true, stuck = false, now = 50_000, lastReload = null))
    }

    @Test
    fun doesNotReloadAgainSoonAfterAReload() {
        val last = 50_000L
        assertEquals(Step.NUDGE, Healing.step(true, true, last + Healing.MIN_RELOAD_MS - 1, last))
        assertEquals(Step.RELOAD, Healing.step(true, true, last + Healing.MIN_RELOAD_MS, last))
    }

    @Test
    fun theStuckCheckAsksThePageScript() {
        assertEquals(true, Healing.stuck("true"))
        assertEquals(false, Healing.stuck("false"))
        assertEquals(false, Healing.stuck("null"))
        assertEquals(false, Healing.stuck(null))
        assertTrue(Healing.STUCK_SCRIPT.contains("self.andurilStuck"))
    }

    @Test
    fun thePageScriptWatchesNodsAccountAndChat() {
        val heal = File("src/main/assets/page/heal.js").readText()
        assertTrue(heal.contains("'/api/session'"))
        assertTrue(heal.contains("'/api/state'"))
        assertTrue(heal.contains("self.andurilStuck"))
    }
}
