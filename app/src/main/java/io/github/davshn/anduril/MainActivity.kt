package io.github.davshn.anduril

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.util.Log
import android.webkit.CookieManager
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.Calendar

// Nod in a WebView, in Anduril's forest: the page script (assets/page) runs at document start on Nod only, and links
// that leave Nod open in the phone's browser.
class MainActivity : ComponentActivity() {
    private lateinit var web: WebView
    private lateinit var frame: FrameLayout
    private var chosen: ValueCallback<Array<Uri>>? = null

    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        chosen?.onReceiveValue(uris.toTypedArray())
        chosen = null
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
        skin()
        web.webViewClient = Client()
        web.webChromeClient = Chrome()
        web.setDownloadListener { url, _, _, _, _ -> goOut(Uri.parse(url)) }

        onBackPressedDispatcher.addCallback(this) {
            if (web.canGoBack()) web.goBack() else moveTaskToBack(true)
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

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (Links.isNod(request.url.toString())) return false
            goOut(request.url)
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) = paintBars()
    }

    private fun goOut(url: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
        }
    }

    private inner class Chrome : WebChromeClient() {
        // A new window never shows: a WebView of its own only hears the address it wants, which then goes where any
        // link the page follows goes.
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            val popup = WebView(this@MainActivity)
            popup.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(popupView: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url
                    if (Links.isNod(url.toString())) web.loadUrl(url.toString()) else goOut(url)
                    popupView.post(popupView::destroy)
                    return true
                }
            }
            (resultMsg.obj as WebView.WebViewTransport).webView = popup
            resultMsg.sendToTarget()
            return true
        }

        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            chosen?.onReceiveValue(null)
            chosen = callback
            val types = params.acceptTypes.filter { it.isNotBlank() }.ifEmpty { listOf("*/*") }
            try {
                pickFiles.launch(types.toTypedArray())
            } catch (_: ActivityNotFoundException) {
                chosen = null
                return false
            }
            return true
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        nodIn(intent)?.let(web::loadUrl)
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
        paintBars()
    }

    // The sign-in reaches the disk now, not when Android gets to it: a killed app keeps it.
    override fun onPause() {
        CookieManager.getInstance().flush()
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    // Behind the system bars and the loading page, the forest's ground for the hour, as the page script paints Nod.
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
    }
}
