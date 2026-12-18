package io.github.davshn.anduril

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebResourceError
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.concurrent.Executors
import org.json.JSONException
import org.json.JSONObject

// Nod in a WebView, in Anduril's forest: the page script (assets/page) runs at document start on Nod only, and links
// that leave Nod open in the phone's browser.
class MainActivity : ComponentActivity() {
    private lateinit var web: WebView
    private lateinit var frame: FrameLayout
    private var chosen: ValueCallback<Array<Uri>>? = null
    private var microphone: PermissionRequest? = null
    private var pageReady = false
    private var voiceRequestedAt: Long? = null
    private var left: String? = null
    private var asking: AlertDialog? = null
    private val downloader = Executors.newSingleThreadExecutor()
    private var downloads = 0
    private var bridge: JavaScriptReplyProxy? = null
    private var skinScript: ScriptHandler? = null
    private var skinPermission: String? = null
    private val shown = Shown(SystemClock.elapsedRealtime().toInt())
    private var clickedReply: String? = null
    private val clock = Handler(Looper.getMainLooper())
    private var pageFailed = false
    private var lastReload: Long? = null
    private var network: Network? = null
    private var networkBlocked = false
    // A load can fail long after the network came back, when its connection times out, so the page is checked again
    // while the app is on screen.
    private val healing = object : Runnable {
        override fun run() {
            heal()
            clock.postDelayed(this, Healing.MIN_RELOAD_MS)
        }
    }
    private val watcher = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            this@MainActivity.network = network
            heal()
        }

        override fun onBlockedStatusChanged(network: Network, blocked: Boolean) {
            this@MainActivity.network = network
            networkBlocked = blocked
            heal()
        }

        override fun onLost(network: Network) {
            if (this@MainActivity.network == network) this@MainActivity.network = null
        }
    }
    private val tick = object : Runnable {
        override fun run() {
            paintBars()
            clock.postDelayed(this, CHECK_MS)
        }
    }

    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        chosen?.onReceiveValue(uris.toTypedArray())
        chosen = null
    }
    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        chosen?.onReceiveValue(uri?.let { arrayOf(it) })
        chosen = null
    }
    private val askMicrophone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val request = microphone ?: return@registerForActivityResult
        microphone = null
        if (granted) {
            request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
        } else {
            request.deny()
            Toast.makeText(this, R.string.voice_no_microphone, Toast.LENGTH_LONG).show()
        }
    }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tellPermission(if (granted) permission() else "denied")
        keepListening()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // A debug build's page can be inspected from a computer, at chrome://inspect.
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) WebView.setWebContentsDebuggingEnabled(true)

        web = WebView(this).apply { setBackgroundColor(Color.TRANSPARENT) }
        frame = FrameLayout(this).apply { addView(web) }
        setContentView(frame)
        paintBars()
        // The page goes between the system bars and above the keyboard, which Android 15 draws over the app.
        ViewCompat.setOnApplyWindowInsetsListener(frame) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            // A link that opens a new window reaches onCreateWindow, which decides where it goes. A window the page
            // opens with no tap behind it is never made.
            setSupportMultipleWindows(true)
        }
        CookieManager.getInstance().setAcceptCookie(true)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(watcher, clock)
        listen()
        skin()
        web.webViewClient = Client()
        web.webChromeClient = Chrome()
        web.setDownloadListener { url, userAgent, disposition, mimeType, _ -> download(url, userAgent, disposition, mimeType) }

        onBackPressedDispatcher.addCallback(this) {
            if (web.canGoBack()) web.goBack() else moveTaskToBack(true)
        }

        if (savedInstanceState == null) {
            takeVoice(intent)
            takeReply(intent)
        }
        if (savedInstanceState == null || web.restoreState(savedInstanceState) == null) web.loadUrl(Links.HOME)
        if (savedInstanceState == null) openLink(intent)
    }

    // The script carries the notification permission, so it is put in again whenever that changes; the page loaded
    // already hears the change over the bridge.
    private fun skin() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            Log.w(TAG, "This WebView cannot wear the forest: update Android System WebView")
            return
        }
        val permission = permission()
        if (permission == skinPermission) return
        val script = PageScript.build(permission) { path -> assets.open(path).bufferedReader().use { it.readText() } }
        skinScript?.remove()
        skinScript = WebViewCompat.addDocumentStartJavaScript(web, script, setOf(Links.ORIGIN))
        skinPermission = permission
    }

    // Frames inside Nod keep their own navigations; Nod itself leaving for another address opens it outside. A form
    // Nod posts never asks shouldOverrideUrlLoading, so the request itself is refused before it leaves the app.
    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame || Links.isNod(request.url.toString())) return false
            goOut(request.url)
            return true
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (!request.isForMainFrame || Links.isNod(request.url.toString())) return null
            val url = request.url
            clock.post { leave(url) }
            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            pageReady = false
            pageFailed = false
            paintBars()
            if (URLUtil.isNetworkUrl(url) && !Links.isNod(url)) leave(Uri.parse(url))
        }

        override fun onPageFinished(view: WebView, url: String?) {
            pageReady = Links.isNod(url)
            if (!pageReady) return
            startVoice()
            openReply()
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) pageFailed = true
        }
    }

    // Run when the app comes on screen and when Android gives the network back; see Healing.
    private fun heal() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val usable = network != null && !networkBlocked
        if (!usable) return
        if (pageFailed) return take(Healing.step(usable, true, SystemClock.elapsedRealtime(), lastReload))
        web.evaluateJavascript(Healing.STUCK_SCRIPT) { result ->
            take(Healing.step(usable, Healing.stuck(result), SystemClock.elapsedRealtime(), lastReload))
        }
    }

    private fun take(step: Healing.Step) {
        when (step) {
            Healing.Step.WAIT -> Unit
            Healing.Step.RELOAD -> {
                lastReload = SystemClock.elapsedRealtime()
                Log.i(TAG, "Loading Nod again: it did not load while the network was away")
                web.reload()
            }
            Healing.Step.NUDGE -> web.evaluateJavascript(Healing.ONLINE_SCRIPT, null)
        }
    }

    // The window goes back to Nod and the address opens outside, once however many times the WebView reports it.
    private fun leave(url: Uri) {
        web.stopLoading()
        if (!Links.isNod(web.url)) {
            if (web.canGoBack()) web.goBack() else web.loadUrl(Links.HOME)
        }
        val address = url.toString()
        if (address == left) return
        left = address
        clock.postDelayed({ left = null }, LEAVE_MS)
        goOut(url)
    }

    private fun goOut(url: Uri) {
        if (!Links.canGoOut(url.toString())) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
        }
    }

    private inner class Chrome : WebChromeClient() {
        // A new window never shows: a WebView of its own only hears the address it wants, which then goes where any
        // link the page follows goes. One that never asks for an address is dropped after a while. The popup is never
        // attached to a window, so its own post queue never runs: the activity's handler does.
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            if (!isUserGesture) return false
            val popup = WebView(this@MainActivity)
            var done = false
            fun finish() {
                if (done) return
                done = true
                clock.post(popup::destroy)
            }
            fun follow(url: String?) {
                if (done || url == null || url == "about:blank") return
                if (Links.isNod(url)) web.loadUrl(url) else goOut(Uri.parse(url))
                finish()
            }
            popup.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(popupView: WebView, request: WebResourceRequest): Boolean {
                    follow(request.url.toString())
                    return true
                }

                override fun onPageStarted(popupView: WebView, url: String?, favicon: Bitmap?) = follow(url)
            }
            popup.webChromeClient = object : WebChromeClient() {
                override fun onCloseWindow(window: WebView) = finish()
            }
            clock.postDelayed(::finish, POPUP_MS)
            (resultMsg.obj as WebView.WebViewTransport).webView = popup
            resultMsg.sendToTarget()
            return true
        }

        // The microphone, for Nod's voice messages; nothing else any page may ask for.
        override fun onPermissionRequest(request: PermissionRequest) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE !in request.resources || !Links.isNod(request.origin.toString())) {
                request.deny()
                return
            }
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
            } else {
                microphone?.deny()
                microphone = request
                askMicrophone.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            chosen?.onReceiveValue(null)
            chosen = callback
            val types = Accept.mimeTypes(params.acceptTypes) { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
            try {
                if (params.mode == FileChooserParams.MODE_OPEN_MULTIPLE) pickFiles.launch(types) else pickFile.launch(types)
            } catch (_: ActivityNotFoundException) {
                chosen = null
                return false
            }
            return true
        }
    }

    // A file Nod offers goes to the phone's Downloads. Any other address goes to the phone's browser, which asks
    // before it saves; one the page builds itself (blob: or data:) lives only inside the page.
    private fun download(url: String, userAgent: String, disposition: String?, mimeType: String?) {
        if (url.startsWith("blob:") || url.startsWith("data:")) {
            Toast.makeText(this, R.string.download_unsupported, Toast.LENGTH_SHORT).show()
            return
        }
        if (!Links.isNod(url)) {
            goOut(Uri.parse(url))
            return
        }
        val going = getString(R.string.download_started, URLUtil.guessFileName(url, disposition, mimeType))
        Toast.makeText(this, going, Toast.LENGTH_SHORT).show()
        val card = downloads++
        tellDownload(card, going, UNKNOWN)
        downloader.execute {
            var toldAt = 0L
            val name = try {
                save(url, userAgent, disposition, mimeType) { percent ->
                    val now = SystemClock.elapsedRealtime()
                    if (now - toldAt >= PROGRESS_MS) {
                        toldAt = now
                        tellDownload(card, going, percent)
                    }
                }
            } catch (error: IOException) {
                Log.w(TAG, "Download failed", error)
                null
            } catch (error: RuntimeException) {
                Log.w(TAG, "Download failed", error)
                null
            }
            clock.post {
                val text = if (name != null) getString(R.string.download_done, name) else getString(R.string.download_failed)
                if (!tellDownload(card, text, null, saved = name != null)) Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // How a download is going, as a notification when Nod's are allowed: a percent while it runs, UNKNOWN when the
    // server did not say how long the file is, and none once it has ended; a saved file's opens the phone's downloads.
    private fun tellDownload(card: Int, text: String, percent: Int?, saved: Boolean = false): Boolean {
        if (permission() != "granted") return false
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(DOWNLOADS, getString(R.string.notifications_downloads), NotificationManager.IMPORTANCE_LOW),
        )
        val builder = NotificationCompat.Builder(this, DOWNLOADS)
            .setSmallIcon(R.drawable.anduril_idle_frame_01)
            .setColor(Color.parseColor(Forest.LEAF))
            .setContentTitle(text)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
        if (percent != null) builder.setProgress(100, percent.coerceAtLeast(0), percent == UNKNOWN)
        if (saved) {
            val open = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            builder.setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
        }
        return try {
            NotificationManagerCompat.from(this).notify(DOWNLOADS, card, builder.build())
            true
        } catch (error: SecurityException) {
            Log.w(TAG, "Notification refused", error)
            false
        }
    }

    // The app asks for the file itself, one address at a time, so a redirect that leaves Nod never gets the cookie.
    private fun save(url: String, userAgent: String, disposition: String?, mimeType: String?, tell: (percent: Int) -> Unit): String? {
        val file = Downloads.follow(url, CookieManager.getInstance()::getCookie) { address, cookie ->
            val connection = URL(address).openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = DOWNLOAD_WAIT_MS
            connection.readTimeout = DOWNLOAD_WAIT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            cookie?.let { connection.setRequestProperty("Cookie", it) }
            when (val status = connection.responseCode) {
                in 200..299 -> Downloads.Found(connection)
                in 300..399 -> Downloads.Moved(connection.getHeaderField("Location")).also { connection.disconnect() }
                else -> {
                    connection.disconnect()
                    throw IOException("HTTP $status")
                }
            }
        } ?: return null
        try {
            val type = file.contentType?.substringBefore(';')?.trim()?.ifEmpty { null } ?: mimeType
            val name = URLUtil.guessFileName(file.url.toString(), file.getHeaderField("Content-Disposition") ?: disposition, type)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, type)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val item = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("No place in Downloads")
            try {
                val out = contentResolver.openOutputStream(item) ?: throw IOException("Downloads cannot be written")
                out.use { file.inputStream.use { input -> Downloads.copy(input, it, file.contentLengthLong, tell) } }
                contentResolver.update(item, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            } catch (error: Exception) {
                contentResolver.delete(item, null, null)
                throw error
            }
            return name
        } finally {
            file.disconnect()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openLink(intent)
        if (takeVoice(intent) && pageReady) startVoice()
        if (takeReply(intent) && pageReady) openReply()
    }

    // Nod's main frame alone reaches the bridge notify.js talks to.
    private fun listen() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            Log.w(TAG, "This WebView cannot hand Nod's notifications to Android: update Android System WebView")
            return
        }
        WebViewCompat.addWebMessageListener(web, Alerts.BRIDGE, setOf(Links.ORIGIN)) { _, message, origin, isMainFrame, reply ->
            if (!isMainFrame || !Links.isNod(origin.toString())) return@addWebMessageListener
            val data = try {
                JSONObject(message.data ?: return@addWebMessageListener)
            } catch (_: JSONException) {
                return@addWebMessageListener
            }
            bridge = reply
            when (data.optString("type")) {
                "hello" -> tellPermission(permission())
                "request" -> askPermission()
                "show" -> notify(data)
                "close" -> data.optString("id").takeIf(Alerts::isId)?.let(shown::close)?.let {
                    NotificationManagerCompat.from(this).cancel(it, NOTIFICATION)
                }
            }
        }
    }

    private fun canNotify(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun permission(): String = Alerts.permission(canNotify(), NotificationManagerCompat.from(this).areNotificationsEnabled())

    private fun askPermission() {
        if (Alerts.shouldAsk(canNotify(), lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            tellPermission(permission())
        }
    }

    private fun tellPermission(permission: String) {
        skin()
        bridge?.postMessage(Alerts.permissionMessage(permission))
    }

    // Android starts a foreground service only for the app on screen, so this runs while it is; see Listening.
    private fun keepListening() {
        val service = Intent(this, NodListener::class.java)
        if (!Listening.shouldListen(permission())) {
            stopService(service)
            return
        }
        try {
            ContextCompat.startForegroundService(this, service)
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Android did not let Anduril keep listening to Nod", error)
        }
    }

    // The WebView's own focus is not to be trusted, so a notification never shows while the app is on screen.
    private fun notify(data: JSONObject) {
        val id = data.optString("id").takeIf(Alerts::isId) ?: return
        if (permission() != "granted" || lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(REPLIES, getString(R.string.notifications_replies), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val place = shown.show(id, data.optString("tag"), SystemClock.elapsedRealtime())
        if (place == null) {
            bridge?.postMessage(Alerts.refusedMessage(id))
            return
        }
        place.dropped?.let { NotificationManagerCompat.from(this).cancel(it, NOTIFICATION) }
        val open = Intent().setComponent(ComponentName(packageName, Alerts.ENTRY))
            .putExtra(Alerts.EXTRA_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notification = NotificationCompat.Builder(this, REPLIES)
            .setSmallIcon(R.drawable.anduril_idle_frame_01)
            .setColor(Color.parseColor(Forest.LEAF))
            .setContentTitle(Alerts.text(data.optString("title")).ifEmpty { getString(R.string.app_name) })
            .setContentText(Alerts.text(data.optString("body")))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setSilent(place.quiet)
            .setContentIntent(PendingIntent.getActivity(this, place.code, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        try {
            NotificationManagerCompat.from(this).notify(place.tag, NOTIFICATION, notification)
        } catch (error: SecurityException) {
            Log.w(TAG, "Notification refused", error)
        }
    }

    // A tap on a notification is read once, like the widget's, and runs the notification's click on the page that
    // made it; a page loaded since has no such notification, and nothing happens.
    private fun takeReply(intent: Intent?): Boolean {
        if (!Alerts.isReply(intent?.component?.className)) return false
        clickedReply = intent?.getStringExtra(Alerts.EXTRA_ID)?.takeIf(Alerts::isId)
        setIntent(Intent(this, MainActivity::class.java))
        return clickedReply != null
    }

    private fun openReply() {
        val id = clickedReply ?: return
        clickedReply = null
        web.evaluateJavascript(Alerts.clickScript(id), null)
    }

    // A widget tap is read once and then cleared from the activity's intent, so a rotation or a relaunch from Recents
    // never presses the microphone again.
    private fun takeVoice(intent: Intent?): Boolean {
        if (!Voice.isVoice(intent?.component?.className)) return false
        voiceRequestedAt = SystemClock.elapsedRealtime()
        setIntent(Intent(this, MainActivity::class.java))
        return true
    }

    // The page waits for Nod's composer and presses its microphone; Nod asks for the microphone through
    // onPermissionRequest. A tap older than Voice.WAIT_MS is dropped instead.
    private fun startVoice() {
        val requestedAt = voiceRequestedAt ?: return
        voiceRequestedAt = null
        if (Voice.isFresh(requestedAt, SystemClock.elapsedRealtime())) web.evaluateJavascript(Voice.START_SCRIPT, null)
    }

    // Any app on the phone can hand the app a Nod address, and Nod would follow it signed in. Nod's front page opens
    // at once; any other address is shown whole and opens only when the person says so.
    private fun openLink(intent: Intent?) {
        val url = nodIn(intent) ?: return
        if (Links.isHome(url)) {
            web.loadUrl(url)
            return
        }
        if (!Links.canBeAsked(url)) return
        asking?.dismiss()
        asking = AlertDialog.Builder(this)
            .setTitle(R.string.link_title)
            .setMessage(url)
            .setPositiveButton(R.string.link_open) { _, _ -> web.loadUrl(url) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // A Nod address the app was opened with, from a link Android hands it.
    private fun nodIn(intent: Intent?): String? = intent?.data?.toString()?.takeIf(Links::isNod)

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        clock.post(tick)
        tellPermission(permission())
        keepListening()
        clock.post(healing)
    }

    // The sign-in reaches the disk now, not when Android gets to it: a killed app keeps it.
    override fun onPause() {
        clock.removeCallbacks(tick)
        clock.removeCallbacks(healing)
        CookieManager.getInstance().flush()
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        asking?.dismiss()
        stopService(Intent(this, NodListener::class.java))
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(watcher)
        downloader.shutdown()
        web.destroy()
        super.onDestroy()
    }

    // Behind the system bars and the loading page, the forest's ground for the hour, as the page script paints Nod,
    // checked again every minute so the bars turn with the page.
    private fun paintBars() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isDay = Forest.isDay(hour)
        frame.setBackgroundColor(Color.parseColor(Forest.groundOf(hour)))
        WindowCompat.getInsetsController(window, frame).apply {
            isAppearanceLightStatusBars = isDay
            isAppearanceLightNavigationBars = isDay
        }
    }

    companion object {
        private const val TAG = "Anduril"
        private const val CHECK_MS = 60_000L
        private const val POPUP_MS = 30_000L
        private const val LEAVE_MS = 2_000L
        private const val DOWNLOAD_WAIT_MS = 30_000
        private const val PROGRESS_MS = 500L
        private const val UNKNOWN = -1
        private const val REPLIES = "replies"
        private const val DOWNLOADS = "downloads"
        private const val NOTIFICATION = 1
    }
}
