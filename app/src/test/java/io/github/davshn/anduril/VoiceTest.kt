package io.github.davshn.anduril

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    @Test
    fun onlyTheWidgetsActionStartsAVoiceMessage() {
        assertTrue(Voice.isVoice(Voice.ACTION))
        assertFalse(Voice.isVoice("android.intent.action.MAIN"))
        assertFalse(Voice.isVoice("android.intent.action.VIEW"))
        assertFalse(Voice.isVoice(null))
    }

    @Test
    fun theStartScriptCallsWhatVoiceJsDefines() {
        assertTrue(Voice.START_SCRIPT.contains("self.andurilStartVoice()"))
        assertTrue("it does nothing on a page without the script", Voice.START_SCRIPT.startsWith("self.andurilStartVoice &&"))
    }
}
