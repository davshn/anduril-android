package io.github.davshn.anduril

import java.io.InputStream
import java.io.OutputStream

// The way to a file Nod offers. Each redirect is followed by hand, so the session's cookie goes to Nod alone: an
// address anywhere else is asked without it, and one that leaves https is never asked.
object Downloads {
    const val MAX_HOPS = 5
    private const val BUFFER = 8 * 1024

    sealed interface Answer<out T>
    class Moved(val location: String?) : Answer<Nothing>
    class Found<T>(val file: T) : Answer<T>

    // Copies a file and tells how far it is, once for each percent, when the server said how long the file is.
    fun copy(input: InputStream, output: OutputStream, total: Long, tell: (percent: Int) -> Unit) {
        val buffer = ByteArray(BUFFER)
        var copied = 0L
        var told = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return
            output.write(buffer, 0, read)
            copied += read
            if (total <= 0) continue
            val percent = (copied * 100 / total).coerceAtMost(100).toInt()
            if (percent > told) {
                told = percent
                tell(percent)
            }
        }
    }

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
