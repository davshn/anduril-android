package io.github.davshn.anduril

// Which forest Anduril wears at each hour, as anduril-proxy does: light from 6:00 to 17:59, dark the rest of the day.
// The page script and the system bars both read it, so they never disagree.
object Forest {
    const val DAY_START = 6
    const val DAY_END = 18
    const val DAY_GROUND = "#ebf0de"
    const val NIGHT_GROUND = "#141a12"
    const val LEAF = "#9ccc65"

    fun isDay(hour: Int): Boolean = hour in DAY_START until DAY_END

    fun groundOf(hour: Int): String = if (isDay(hour)) DAY_GROUND else NIGHT_GROUND
}
