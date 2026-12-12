package io.github.davshn.anduril

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    @Test
    fun onlyTheWidgetsEntryStartsAVoiceMessage() {
        assertTrue(Voice.isVoice("io.github.davshn.anduril.VoiceEntry"))
        assertFalse(Voice.isVoice("io.github.davshn.anduril.MainActivity"))
        assertFalse(Voice.isVoice(null))
    }

    @Test
    fun aRequestWaitsForThePageThirtySecondsAtMost() {
        assertTrue(Voice.isFresh(requestedAt = 1_000, now = 1_000))
        assertTrue(Voice.isFresh(requestedAt = 1_000, now = 31_000))
        assertFalse(Voice.isFresh(requestedAt = 1_000, now = 31_001))
        assertFalse("a clock that went back", Voice.isFresh(requestedAt = 1_000, now = 999))
    }

    @Test
    fun theStartScriptCallsWhatVoiceJsDefines() {
        assertTrue(Voice.START_SCRIPT.contains("self.andurilStartVoice()"))
        assertTrue("it does nothing on a page without the script", Voice.START_SCRIPT.startsWith("self.andurilStartVoice &&"))
    }
}
