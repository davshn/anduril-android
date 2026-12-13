package io.github.davshn.anduril

import java.net.URI

// Which addresses the app opens itself: Nod alone, on its own port. Web, mail and phone links go to the apps that open
// them; any other scheme is dropped, so a page cannot launch an arbitrary app.
object Links {
    const val HOST = "nod.davshn.tech"
    const val ORIGIN = "https://$HOST"
    const val HOME = "$ORIGIN/"
    private const val SCHEME = "https"
    private const val PORT = 443
    const val MAX_ASKED = 2_000
    private val OUTSIDE_SCHEMES = setOf("https", "http", "mailto", "tel")

    private fun uriOf(url: String): URI? = try {
        URI(url)
    } catch (_: Exception) {
        null
    }

    private fun nodOf(url: String?): URI? = url?.let(::uriOf)?.takeIf {
        it.scheme == SCHEME && it.host?.lowercase() == HOST && (it.port == -1 || it.port == PORT)
    }

    fun isNod(url: String?): Boolean = nodOf(url) != null

    // Nod's front page, which asks Nod for nothing: any other address names something to open or to do.
    fun isHome(url: String?): Boolean = nodOf(url)?.let {
        it.rawPath.orEmpty() in setOf("", "/") && it.rawQuery == null && it.rawFragment == null
    } ?: false

    // An address the app asks about is shown whole; one too long to read is not asked about at all.
    fun canBeAsked(url: String): Boolean = url.length <= MAX_ASKED

    fun isSecure(url: String?): Boolean = url != null && uriOf(url)?.let { it.scheme == SCHEME && it.host != null } == true

    fun resolve(base: String, location: String): String? = try {
        URI(base).resolve(location).toString()
    } catch (_: Exception) {
        null
    }

    fun canGoOut(url: String?): Boolean = url != null && uriOf(url)?.scheme?.lowercase() in OUTSIDE_SCHEMES
}
