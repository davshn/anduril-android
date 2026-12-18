package io.github.davshn.anduril

// The one script the WebView runs at document start on Nod: Anduril's styles adopted at once, the forest that follows
// the clock, and the voice message the widget starts, Nod's notifications handed to Android, and a watch on the loads Nod never tries again. Each file runs in a function of its own, so one that throws leaves the other running. `read`
// gives an asset's text. `notifications` is the permission Android gives Nod when the page loads: Nod checks it as soon as
// it starts, before notify.js could hear it from the app, and switches its own notifications off when it is not granted.
object PageScript {
    private const val STYLES = "page/skin.css"
    private val SCRIPTS = listOf("page/skin.js", "page/theme.js", "page/voice.js", "page/notify.js", "page/heal.js")

    fun build(notifications: String, read: (String) -> String): String = buildString {
        append("(() => {\n")
        append("if (window.top !== window || self.andurilLoaded) return\n")
        append("self.andurilLoaded = true\n")
        append("const run = (name, code) => { try { code() } catch (error) { console.error('anduril: ' + name, error) } }\n")
        append("const ANDURIL_CSS = ${jsString(read(STYLES))}\n")
        append("const ANDURIL_DAY_START = ${Forest.DAY_START}\n")
        append("const ANDURIL_DAY_END = ${Forest.DAY_END}\n")
        append("const ANDURIL_NOTIFICATIONS = ${jsString(notifications)}\n")
        SCRIPTS.forEach { path -> append("run(${jsString(path)}, function () {\n${read(path)}\n})\n") }
        append("})()\n")
    }

    // A JavaScript string literal holding `text` as it is.
    fun jsString(text: String): String = buildString {
        append('"')
        for (c in text) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                ' ' -> append("\\u2028")
                ' ' -> append("\\u2029")
                else -> append(c)
            }
        }
        append('"')
    }
}
