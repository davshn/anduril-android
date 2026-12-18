package io.github.davshn.anduril

import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebSettings
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant

// One event of a server-sent event stream at a time: the data lines of an event come back joined once a blank line
// ends it; comments and the other fields are skipped.
class EventLines {
    private val data = StringBuilder()
    private var any = false

    fun feed(line: String): String? {
        if (line.isEmpty()) {
            if (!any) return null
            val event = data.toString()
            data.clear()
            any = false
            return event
        }
        if (!line.startsWith("data:")) return null
        if (any) data.append('\n')
        data.append(line.removePrefix("data:").removePrefix(" "))
        any = true
        return null
    }
}

// What NodStream asks of Nod and when: the state again after a refresh or a finished reply, Nod's own addresses only,
// and a longer wait after each failure.
object Events {
    const val MIN_WAIT_MS = 1_000L
    const val MAX_WAIT_MS = 60_000L

    fun wantsState(type: String?, done: Boolean): Boolean = type == "refresh" || (type == "delta" && done)

    fun address(path: String): String? = if (path.startsWith("/") && !path.startsWith("//")) Links.ORIGIN + path else null

    fun stream(account: String): String = "/api/events?account=" + URLEncoder.encode(account, "UTF-8").replace("+", "%20")

    fun nextWait(wait: Long): Long = (wait * 2).coerceAtMost(MAX_WAIT_MS)
}

// Nod's event stream, heard by the app itself: Chromium stops Nod's page soon after it leaves the screen, so the page
// cannot tell of a reply then. NodStream asks Nod which account is signed in, reads the state after each refresh, and
// hands `tell` each reply Nod would notify of. The sign-in goes with each request to Nod only, and a redirect is never
// followed, so it cannot reach another site.
class NodStream(private val context: Context, private val tell: (Reply) -> Unit) {
    @Volatile
    private var running = false

    @Volatile
    private var open: HttpURLConnection? = null
    private var thread: Thread? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread(::run, "nod-stream").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        open?.disconnect()
        thread?.interrupt()
        thread = null
    }

    private fun run() {
        var account: String? = null
        var replies = Replies()
        var wait = Events.MIN_WAIT_MS
        while (running) {
            var heard = false
            try {
                val now = account()
                if (now != account) {
                    account = now
                    replies = Replies()
                }
                check(now, replies)
                heard = listen(now) { check(now, replies) }
            } catch (error: IOException) {
                Log.i(TAG, "Nod's event stream stopped: ${error.message}")
            } catch (error: JSONException) {
                Log.w(TAG, "Nod answered something the app could not read", error)
            } catch (error: RuntimeException) {
                Log.w(TAG, "Nod's event stream failed", error)
            }
            if (!running) return
            // A stream that closes before telling anything is waited on longer each time, like a failure.
            if (heard) wait = Events.MIN_WAIT_MS
            try {
                Thread.sleep(wait)
            } catch (_: InterruptedException) {
                return
            }
            wait = Events.nextWait(wait)
        }
    }

    private fun account(): String {
        val id = JSONObject(get("/api/session", account = null)).optJSONObject("user")?.optString("id")
        return id?.takeIf(Alerts::isId) ?: throw IOException("no one is signed in to Nod")
    }

    private fun check(account: String, replies: Replies) {
        val found = replies.take(snapshot(JSONObject(get("/api/state", account))))
        if (found.isEmpty()) return
        val choice = context.getSharedPreferences(Listening.CHOICES, Context.MODE_PRIVATE).getString(account, null)
        val quiet = quiet(JSONObject(get("/api/preferences", account))).covers(Instant.now())
        val onScreen = Listening.onScreen
        Log.i(TAG, "Nod has ${found.size} new replies: notifications ${choice ?: "unset"}, quiet hours $quiet, on screen $onScreen")
        if (running && Listening.shouldNotify(choice, quiet, onScreen)) found.forEach(tell)
    }

    // Whether the stream told anything before it ended.
    private fun listen(account: String, refreshed: () -> Unit): Boolean {
        val connection = connect(Events.stream(account), account = null, readMs = STREAM_READ_MS)
        connection.setRequestProperty("Accept", "text/event-stream")
        open = connection
        var heard = false
        try {
            if (!running) return false
            answer(connection)
            val events = EventLines()
            connection.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (!running) return heard
                    val data = events.feed(line) ?: continue
                    heard = true
                    val event = try {
                        JSONObject(data)
                    } catch (_: JSONException) {
                        continue
                    }
                    if (Events.wantsState(event.optString("type").ifEmpty { null }, event.optBoolean("done"))) refreshed()
                }
            }
            return heard
        } finally {
            open = null
            connection.disconnect()
        }
    }

    private fun get(path: String, account: String?): String {
        val connection = connect(path, account, readMs = READ_MS)
        try {
            answer(connection)
            return connection.inputStream.bufferedReader().use { reader ->
                val body = StringBuilder()
                val buffer = CharArray(BUFFER)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    body.appendRange(buffer, 0, count)
                    if (body.length > MAX_BODY) throw IOException("$path answered too much")
                }
                body.toString()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun connect(path: String, account: String?, readMs: Int): HttpURLConnection {
        val address = Events.address(path) ?: throw IOException("not an address of Nod: $path")
        return (URL(address).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = CONNECT_MS
            readTimeout = readMs
            setRequestProperty("User-Agent", WebSettings.getDefaultUserAgent(context))
            CookieManager.getInstance().getCookie(Links.HOME)?.let { setRequestProperty("Cookie", it) }
            account?.let { setRequestProperty("x-nod-account", it) }
        }
    }

    private fun answer(connection: HttpURLConnection) {
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) throw IOException("Nod answered $code")
    }

    private fun snapshot(state: JSONObject): Snapshot {
        val messages = state.optJSONArray("messages")
        val bots = state.optJSONArray("bots")
        return Snapshot(
            state.optString("threadId"),
            (0 until (messages?.length() ?: 0)).mapNotNull { at ->
                messages!!.optJSONObject(at)?.let { Snapshot.Message(it.optString("id"), it.optString("role")) }
            },
            (0 until (bots?.length() ?: 0)).mapNotNull { at ->
                bots!!.optJSONObject(at)?.let { bot ->
                    Snapshot.Bot(bot.optString("id"), bot.optJSONObject("latestReply")?.optString("at")?.ifEmpty { null })
                }
            },
        )
    }

    private fun quiet(preferences: JSONObject) = Quiet(
        enabled = preferences.optBoolean("quietHoursEnabled"),
        start = preferences.optString("quietStart"),
        end = preferences.optString("quietEnd"),
        zone = preferences.optString("timeZone"),
    )

    companion object {
        private const val TAG = "Anduril"
        private const val CONNECT_MS = 15_000
        private const val READ_MS = 15_000
        private const val STREAM_READ_MS = 5 * 60_000
        private const val MAX_BODY = 4 * 1024 * 1024
        private const val BUFFER = 8 * 1024
    }
}
