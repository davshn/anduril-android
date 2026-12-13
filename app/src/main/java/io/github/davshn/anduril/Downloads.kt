package io.github.davshn.anduril

// The way to a file Nod offers. Each redirect is followed by hand, so the session's cookie goes to Nod alone: an
// address anywhere else is asked without it, and one that leaves https is never asked.
object Downloads {
    const val MAX_HOPS = 5

    sealed interface Answer<out T>
    class Moved(val location: String?) : Answer<Nothing>
    class Found<T>(val file: T) : Answer<T>

    fun <T> follow(start: String, cookieOf: (String) -> String?, ask: (url: String, cookie: String?) -> Answer<T>): T? {
        var url = start
        repeat(MAX_HOPS) {
            if (!Links.isSecure(url)) return null
            when (val answer = ask(url, if (Links.isNod(url)) cookieOf(url) else null)) {
                is Found -> return answer.file
                is Moved -> url = answer.location?.let { Links.resolve(url, it) } ?: return null
            }
        }
        return null
    }
}
