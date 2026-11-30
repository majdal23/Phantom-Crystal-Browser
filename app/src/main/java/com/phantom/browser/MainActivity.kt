package com.phantom.browser

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.net.http.SslError
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayInputStream

class MainActivity : Activity() {
    private data class BrowserTab(val id: Int, val webView: WebView, var title: String, var url: String)
    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabId = -1
    private var nextTabId = 1
    private lateinit var tabStrip: LinearLayout
    private lateinit var pageHost: FrameLayout
    private lateinit var address: EditText
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView
    private var httpsOnly = true
    private var javaScriptEnabled = true
    private var cookiesEnabled = true
    private var trackingProtection = true
    private var thirdPartyCookiesAllowed = false
    private val bg = Color.rgb(9, 14, 26)
    private val panel = Color.rgb(20, 29, 47)
    private val panel2 = Color.rgb(29, 42, 65)
    private val accent = Color.rgb(89, 202, 255)
    private val ink = Color.rgb(239, 246, 255)
    private val muted = Color.rgb(155, 172, 195)
    private val prefs by lazy { getSharedPreferences("browser_settings", MODE_PRIVATE) }
    private val trackerHosts = listOf(
        "doubleclick.net", "googlesyndication.com", "google-analytics.com",
        "googletagmanager.com", "connect.facebook.net", "scorecardresearch.com",
        "hotjar.com", "clarity.ms", "segment.io", "mixpanel.com", "amplitude.com",
        "taboola.com", "outbrain.com"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        httpsOnly = prefs.getBoolean("https_only", true)
        javaScriptEnabled = prefs.getBoolean("javascript", true)
        cookiesEnabled = prefs.getBoolean("cookies", true)
        trackingProtection = prefs.getBoolean("tracking_protection", true)
        thirdPartyCookiesAllowed = prefs.getBoolean("third_party_cookies", false)
        buildUi()
        addTab("https://www.google.com")
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun current(): BrowserTab? = tabs.firstOrNull { it.id == activeTabId }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(12), dp(9), dp(12), dp(7))
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val logo = TextView(this).apply {
            text = "PHANTOM"
            textSize = 20f
            letterSpacing = .13f
            setTextColor(accent)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        top.addView(logo, LinearLayout.LayoutParams(0, dp(42), 1f))
        top.addView(makeButton("＋") { addTab("https://www.google.com") }, LinearLayout.LayoutParams(dp(48), dp(42)))
        top.addView(makeButton("⋮") { showMainMenu() }, LinearLayout.LayoutParams(dp(48), dp(42)))
        root.addView(top)

        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        tabStrip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        scroll.addView(tabStrip)
        root.addView(scroll, LinearLayout.LayoutParams(-1, dp(47)))

        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(4), 0)
            setBackgroundColor(panel)
        }
        address = EditText(this).apply {
            hint = "ابحث أو أدخل عنوان موقع"
            textSize = 14f
            setSingleLine(true)
            setTextColor(ink)
            setHintTextColor(muted)
            setBackgroundColor(Color.TRANSPARENT)
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_GO) { navigate(text.toString()); true } else false
            }
        }
        addressRow.addView(address, LinearLayout.LayoutParams(0, dp(48), 1f))
        addressRow.addView(makeButton("اذهب") { navigate(address.text.toString()) }, LinearLayout.LayoutParams(dp(62), dp(42)))
        root.addView(addressRow, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(5) })

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(accent)
            visibility = View.GONE
        }
        root.addView(progress, LinearLayout.LayoutParams(-1, dp(3)))
        pageHost = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }
        root.addView(pageHost, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(6) })

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, 0)
        }
        addControl(bottom, "‹") { goBack() }
        addControl(bottom, "›") { goForward() }
        addControl(bottom, "⌂") { current()?.webView?.loadUrl("https://www.google.com") }
        addControl(bottom, "↻") { current()?.webView?.reload() }
        addControl(bottom, "▢") { showTabsDialog() }
        addControl(bottom, "⚙") { showSettings() }
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(48)))
        status = TextView(this).apply {
            text = "التصفح الآمن • HTTPS"
            textSize = 10.5f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }
        root.addView(status, LinearLayout.LayoutParams(-1, dp(20)))
        setContentView(root)
    }

    private fun addControl(row: LinearLayout, label: String, action: () -> Unit) {
        row.addView(makeButton(label, action), LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(3) })
    }

    private fun makeButton(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 13f
        minHeight = 0
        minWidth = 0
        isAllCaps = false
        setTextColor(ink)
        setBackgroundColor(panel2)
        setPadding(dp(3), 0, dp(3), 0)
        setOnClickListener { action() }
    }

    private fun addTab(url: String) {
        val id = nextTabId++
        val web = WebView(this)
        configureWebView(web, id)
        val tab = BrowserTab(id, web, "تبويب جديد", url)
        tabs.add(tab)
        pageHost.addView(web, FrameLayout.LayoutParams(-1, -1))
        selectTab(id)
        web.loadUrl(url)
    }

    private fun configureWebView(web: WebView, tabId: Int) {
        web.setBackgroundColor(Color.WHITE)
        web.settings.apply {
            javaScriptEnabled = this@MainActivity.javaScriptEnabled
            domStorageEnabled = true
            loadsImagesAutomatically = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            builtInZoomControls = true
            displayZoomControls = false
            if (android.os.Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = true
        }
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(cookiesEnabled)
        cm.setAcceptThirdPartyCookies(web, thirdPartyCookiesAllowed)

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme?.lowercase()
                if (scheme != "https" && scheme != "http") {
                    Toast.makeText(this@MainActivity, "نوع الرابط غير مدعوم", Toast.LENGTH_SHORT).show()
                    return true
                }
                if (httpsOnly && scheme == "http") {
                    view.loadUrl(request.url.buildUpon().scheme("https").build().toString())
                    return true
                }
                return false
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (trackingProtection) {
                    val host = request.url.host?.lowercase().orEmpty()
                    if (trackerHosts.any { host == it || host.endsWith(".$it") }) {
                        return WebResourceResponse("text/plain", "utf-8", 204, "Blocked",
                            emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "رُفضت شهادة HTTPS غير الموثوقة", Toast.LENGTH_LONG).show()
                }
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                val tab = tabs.firstOrNull { it.id == tabId } ?: return
                tab.url = url
                if (activeTabId == tabId) {
                    address.setText(url)
                    progress.visibility = View.VISIBLE
                    status.text = "جارٍ تحميل الصفحة…"
                }
                rebuildTabs()
            }

            override fun onPageFinished(view: WebView, url: String) {
                val tab = tabs.firstOrNull { it.id == tabId } ?: return
                tab.url = url
                tab.title = view.title?.take(22)?.takeIf { it.isNotBlank() } ?: (Uri.parse(url).host ?: "موقع")
                if (activeTabId == tabId) {
                    address.setText(url)
                    progress.visibility = View.GONE
                    status.text = if (url.startsWith("https://")) {
                        if (trackingProtection) "HTTPS • حظر المتتبعات الأساسي مفعّل" else "اتصال HTTPS"
                    } else "تحذير: اتصال غير مشفّر"
                }
                rebuildTabs()
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, value: Int) {
                if (activeTabId == tabId) {
                    progress.progress = value
                    progress.visibility = if (value in 1..99) View.VISIBLE else View.GONE
                }
            }
            override fun onReceivedTitle(view: WebView, title: String?) {
                val tab = tabs.firstOrNull { it.id == tabId } ?: return
                if (!title.isNullOrBlank()) tab.title = title.take(22)
                rebuildTabs()
            }
        }
    }

    private fun selectTab(id: Int) {
        val tab = tabs.firstOrNull { it.id == id } ?: return
        activeTabId = id
        tabs.forEach { it.webView.visibility = if (it.id == id) View.VISIBLE else View.GONE }
        address.setText(tab.url)
        progress.visibility = View.GONE
        rebuildTabs()
    }

    private fun rebuildTabs() {
        if (!::tabStrip.isInitialized) return
        tabStrip.removeAllViews()
        tabs.forEach { tab ->
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(7), 0, dp(3), 0)
                setBackgroundColor(if (tab.id == activeTabId) panel2 else panel)
            }
            val label = TextView(this).apply {
                text = tab.title.ifBlank { "تبويب" }
                textSize = 11f
                setTextColor(if (tab.id == activeTabId) accent else ink)
                maxLines = 1
                setOnClickListener { selectTab(tab.id) }
            }
            chip.addView(label, LinearLayout.LayoutParams(dp(100), dp(38)))
            val close = TextView(this).apply {
                text = "×"
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(muted)
                setOnClickListener { closeTab(tab.id) }
            }
            chip.addView(close, LinearLayout.LayoutParams(dp(27), dp(38)))
            chip.setOnClickListener { selectTab(tab.id) }
            tabStrip.addView(chip, LinearLayout.LayoutParams(-2, dp(38)).apply { marginEnd = dp(5) })
        }
    }

    private fun closeTab(id: Int) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        val removed = tabs.removeAt(index)
        pageHost.removeView(removed.webView)
        removed.webView.stopLoading()
        removed.webView.destroy()
        if (tabs.isEmpty()) {
            activeTabId = -1
            addTab("https://www.google.com")
        } else if (activeTabId == id) {
            selectTab(tabs[(index - 1).coerceAtLeast(0)].id)
        } else rebuildTabs()
    }

    private fun navigate(input: String) {
        val value = input.trim()
        if (value.isEmpty()) return
        val raw = when {
            value.startsWith("https://", true) || value.startsWith("http://", true) -> value
            value.contains(" ") || !value.contains(".") -> "https://www.google.com/search?q=" + Uri.encode(value)
            else -> "https://$value"
        }
        val target = if (httpsOnly && raw.startsWith("http://", true)) "https://" + raw.substring(7) else raw
        current()?.webView?.loadUrl(target)
    }

    private fun goBack() {
        val web = current()?.webView ?: return
        if (web.canGoBack()) web.goBack() else Toast.makeText(this, "لا توجد صفحة سابقة", Toast.LENGTH_SHORT).show()
    }
    private fun goForward() {
        val web = current()?.webView ?: return
        if (web.canGoForward()) web.goForward() else Toast.makeText(this, "لا توجد صفحة تالية", Toast.LENGTH_SHORT).show()
    }

    private fun showTabsDialog() {
        val labels = tabs.mapIndexed { i, tab -> (i + 1).toString() + ". " + tab.title + " — " + tab.url }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("علامات التبويب • " + tabs.size)
            .setItems(labels) { _, which -> selectTab(tabs[which].id) }
            .setNeutralButton("تبويب جديد") { _, _ -> addTab("https://www.google.com") }
            .setNegativeButton("إغلاق", null).show()
    }

    private fun showMainMenu() {
        val choices = arrayOf("تبويب جديد", "علامات التبويب", "الصفحة الرئيسية", "الإعدادات والخصوصية", "إغلاق التبويب الحالي")
        AlertDialog.Builder(this).setItems(choices) { _, which ->
            when (which) {
                0 -> addTab("https://www.google.com")
                1 -> showTabsDialog()
                2 -> current()?.webView?.loadUrl("https://www.google.com")
                3 -> showSettings()
                4 -> current()?.let { closeTab(it.id) }
            }
        }.show()
    }

    private fun showSettings() {
        val options = arrayOf(
            "HTTPS فقط: " + if (httpsOnly) "مفعّل" else "متوقف",
            "حظر المتتبعات: " + if (trackingProtection) "مفعّل" else "متوقف",
            "JavaScript: " + if (javaScriptEnabled) "مفعّل" else "متوقف",
            "ملفات الارتباط: " + if (cookiesEnabled) "مفعّلة" else "متوقفة",
            "كوكيز الطرف الثالث: " + if (thirdPartyCookiesAllowed) "مسموحة" else "محظورة",
            "إعداد DNS الخاص في أندرويد",
            "إعداد VPN في أندرويد",
            "مسح بيانات التصفح",
            "تفاصيل وحدود الحماية"
        )
        AlertDialog.Builder(this).setTitle("الإعدادات والخصوصية").setItems(options) { _, which ->
            when (which) {
                0 -> { httpsOnly = !httpsOnly; prefs.edit().putBoolean("https_only", httpsOnly).apply(); current()?.webView?.reload() }
                1 -> { trackingProtection = !trackingProtection; prefs.edit().putBoolean("tracking_protection", trackingProtection).apply(); current()?.webView?.reload() }
                2 -> {
                    javaScriptEnabled = !javaScriptEnabled
                    prefs.edit().putBoolean("javascript", javaScriptEnabled).apply()
                    tabs.forEach { it.webView.settings.javaScriptEnabled = javaScriptEnabled }
                    current()?.webView?.reload()
                }
                3 -> { cookiesEnabled = !cookiesEnabled; prefs.edit().putBoolean("cookies", cookiesEnabled).apply(); CookieManager.getInstance().setAcceptCookie(cookiesEnabled) }
                4 -> {
                    thirdPartyCookiesAllowed = !thirdPartyCookiesAllowed
                    prefs.edit().putBoolean("third_party_cookies", thirdPartyCookiesAllowed).apply()
                    tabs.forEach { CookieManager.getInstance().setAcceptThirdPartyCookies(it.webView, thirdPartyCookiesAllowed) }
                }
                5 -> openSystemSettings("android.settings.PRIVATE_DNS_SETTINGS")
                6 -> openSystemSettings("android.settings.VPN_SETTINGS")
                7 -> confirmClearData()
                8 -> showPrivacyLimits()
            }
        }.setNegativeButton("إغلاق", null).show()
    }

    private fun openSystemSettings(action: String) {
        try { startActivity(Intent(action)) }
        catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun confirmClearData() {
        AlertDialog.Builder(this).setTitle("مسح بيانات التصفح")
            .setMessage("سيتم حذف السجل والكوكيز وذاكرة التخزين وبيانات المواقع لجميع التبويبات.")
            .setPositiveButton("مسح") { _, _ -> clearBrowsingData() }
            .setNegativeButton("إلغاء", null).show()
    }

    private fun clearBrowsingData() {
        tabs.forEach {
            it.webView.clearHistory()
            it.webView.clearCache(true)
            it.webView.clearFormData()
        }
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            runOnUiThread { Toast.makeText(this, "تم مسح بيانات التصفح", Toast.LENGTH_SHORT).show() }
        }
    }

    private fun showPrivacyLimits() {
        val message = "المتاح: وضع HTTPS للتنقلات الرئيسية، رفض شهادات TLS غير الموثوقة، حظر المحتوى المختلط، التحكم في JavaScript والكوكيز، وقائمة أولية لحظر نطاقات الإعلانات والتحليلات.\n\n" +
            "DNS الخاص وإعداد VPN يفتحان إعدادات أندرويد على مستوى الجهاز؛ لا يوجد حقن SOCKS5 داخل التطبيق. WebView لا يوفّر مفتاحاً موثوقاً لمنع WebRTC في كل الاتصالات، لذلك لا ندّعي منع تسريبه.\n\n" +
            "تظل بصمة WebView وبيانات الجهاز الأصلية كما هي، دون تزوير أو انتحال للموقع أو تجاوز أنظمة الأهلية والتحقق. التبويبات تشترك في الكوكيز وبيانات المواقع وليست ملفات تعريف معزولة."
        AlertDialog.Builder(this).setTitle("تفاصيل وحدود الحماية")
            .setMessage(message).setPositiveButton("مفهوم", null).show()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        val web = current()?.webView
        if (web != null && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        tabs.toList().forEach { it.webView.stopLoading(); it.webView.destroy() }
        tabs.clear()
        super.onDestroy()
    }
}
