package io.github.davshn.anduril

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.util.Log
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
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
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.Calendar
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
    private var bridge: JavaScriptReplyProxy? = null
    private val shown = Shown()
    private var clickedReply: String? = null
    private val clock = Handler(Looper.getMainLooper())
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
        getPreferences(MODE_PRIVATE).edit().putBoolean(REFUSED, !granted).apply()
        tellPermission(permission())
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
            // A link that opens a new window reaches onCreateWindow, which decides where it goes.
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
        }
        CookieManager.getInstance().setAcceptCookie(true)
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
        if (savedInstanceState == null || web.restoreState(savedInstanceState) == null) web.loadUrl(nodIn(intent) ?: Links.HOME)
    }

    private fun skin() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            Log.w(TAG, "This WebView cannot wear the forest: update Android System WebView")
            return
        }
        val script = PageScript.build { path -> assets.open(path).bufferedReader().use { it.readText() } }
        WebViewCompat.addDocumentStartJavaScript(web, script, setOf(Links.ORIGIN))
    }

    // Frames inside Nod keep their own navigations; Nod itself leaving for another address opens it outside.
    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame || Links.isNod(request.url.toString())) return false
            goOut(request.url)
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            pageReady = false
            paintBars()
        }

        override fun onPageFinished(view: WebView, url: String?) {
            pageReady = Links.isNod(url)
            if (!pageReady) return
            startVoice()
            openReply()
        }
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

    // A file Nod offers goes to the phone's Downloads with the session's cookie. Any other address goes to the phone's
    // browser, which asks before it saves; one the page builds itself (blob: or data:) lives only inside the page.
    private fun download(url: String, userAgent: String, disposition: String?, mimeType: String?) {
        if (url.startsWith("blob:") || url.startsWith("data:")) {
            Toast.makeText(this, R.string.download_unsupported, Toast.LENGTH_SHORT).show()
            return
        }
        if (!Links.isNod(url)) {
            goOut(Uri.parse(url))
            return
        }
        val name = URLUtil.guessFileName(url, disposition, mimeType)
        try {
            val request = DownloadManager.Request(Uri.parse(url))
                .setMimeType(mimeType)
                .addRequestHeader("User-Agent", userAgent)
                .setTitle(name)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
            getSystemService(DownloadManager::class.java).enqueue(request)
            Toast.makeText(this, getString(R.string.download_started, name), Toast.LENGTH_SHORT).show()
        } catch (error: RuntimeException) {
            Log.w(TAG, "Download failed: $url", error)
            Toast.makeText(this, R.string.download_failed, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        nodIn(intent)?.let(web::loadUrl)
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

    private fun permission(): String = Alerts.permission(
        granted = canNotify(),
        enabled = NotificationManagerCompat.from(this).areNotificationsEnabled(),
        refused = getPreferences(MODE_PRIVATE).getBoolean(REFUSED, false),
    )

    // Android's dialog shows only over the app on screen; a page in the background hears where things stand instead.
    private fun askPermission() {
        val onScreen = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        if (canNotify() || !onScreen || permission() == "denied") tellPermission(permission())
        else askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun tellPermission(permission: String) {
        bridge?.postMessage(Alerts.permissionMessage(permission))
    }

    // The WebView's own focus is not to be trusted, so a notification never shows while the app is on screen.
    private fun notify(data: JSONObject) {
        val id = data.optString("id").takeIf(Alerts::isId) ?: return
        if (permission() != "granted" || lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(REPLIES, getString(R.string.notifications_replies), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val tag = shown.show(id, data.optString("tag"))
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
            .setContentIntent(PendingIntent.getActivity(this, tag.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        try {
            NotificationManagerCompat.from(this).notify(tag, NOTIFICATION, notification)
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
    }

    // The sign-in reaches the disk now, not when Android gets to it: a killed app keeps it.
    override fun onPause() {
        clock.removeCallbacks(tick)
        CookieManager.getInstance().flush()
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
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
        private const val REPLIES = "replies"
        private const val NOTIFICATION = 1
        private const val REFUSED = "notifications_refused"
    }
}
