package io.github.davshn.anduril

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForestTest {
    @Test
    fun isDayFromSixToFiveFiftyNine() {
        assertTrue((6..17).all(Forest::isDay))
    }

    @Test
    fun isNightFromSixInTheEveningToFiveFiftyNine() {
        assertFalse((0..5).any(Forest::isDay))
        assertFalse((18..23).any(Forest::isDay))
    }

    @Test
    fun theGroundFollowsTheHour() {
        assertEquals("#ebf0de", Forest.groundOf(6))
        assertEquals("#ebf0de", Forest.groundOf(17))
        assertEquals("#141a12", Forest.groundOf(18))
        assertEquals("#141a12", Forest.groundOf(5))
    }
}
