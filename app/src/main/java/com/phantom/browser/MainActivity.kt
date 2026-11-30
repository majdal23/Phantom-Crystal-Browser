package com.phantom.browser

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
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
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream

class MainActivity : Activity() {
    private data class BrowserTab(
        val id: Int,
        val webView: WebView,
        var title: String,
        var url: String,
        var group: String = "عام",
        var desktopLayout: Boolean = false
    )

    private val tabs = mutableListOf<BrowserTab>()
    private val recentlyClosed = mutableListOf<Pair<String, String>>()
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
    private var desktopLayout = false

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
        desktopLayout = prefs.getBoolean("desktop_layout", false)
        buildUi()
        val startUrl = intent?.getStringExtra("start_url") ?: homePage()
        addTab(startUrl)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun current(): BrowserTab? = tabs.firstOrNull { it.id == activeTabId }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(12), dp(9), dp(12), dp(7))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = TextView(this).apply {
            text = "PHANTOM"
            textSize = 20f
            letterSpacing = .13f
            setTextColor(accent)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        top.addView(logo, LinearLayout.LayoutParams(0, dp(42), 1f))
        top.addView(makeButton("＋") { addTab(homePage()) }, LinearLayout.LayoutParams(dp(48), dp(42)))
        top.addView(makeButton("⋮") { showMainMenu() }, LinearLayout.LayoutParams(dp(48), dp(42)))
        root.addView(top)

        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        tabStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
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
                if (action == EditorInfo.IME_ACTION_GO) {
                    navigate(text.toString())
                    true
                } else false
            }
        }
        addressRow.addView(address, LinearLayout.LayoutParams(0, dp(48), 1f))
        addressRow.addView(makeButton("اذهب") { navigate(address.text.toString()) },
            LinearLayout.LayoutParams(dp(62), dp(42)))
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
        addControl(bottom, "⌂") { current()?.webView?.loadUrl(homePage()) }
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
        row.addView(makeButton(label, action),
            LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(3) })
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

    private fun addTab(url: String, group: String = "عام") {
        val id = nextTabId++
        val web = WebView(this)
        configureWebView(web, id)
        val tab = BrowserTab(id, web, "تبويب جديد", url, group, desktopLayout)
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
            useWideViewPort = desktopLayout
            loadWithOverviewMode = desktopLayout
            if (android.os.Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = true
        }
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(cookiesEnabled)
        cm.setAcceptThirdPartyCookies(web, thirdPartyCookiesAllowed)

        web.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            enqueueDownload(url, userAgent, contentDisposition, mimeType)
        }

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
                tab.title = view.title?.take(60)?.takeIf { it.isNotBlank() } ?: (Uri.parse(url).host ?: "موقع")
                if (activeTabId == tabId) {
                    address.setText(url)
                    progress.visibility = View.GONE
                    status.text = if (url.startsWith("https://")) {
                        if (trackingProtection) "HTTPS • حظر المتتبعات الأساسي مفعّل" else "اتصال HTTPS"
                    } else "تحذير: اتصال غير مشفّر"
                }
                if (url.startsWith("http")) saveEntry("history", tab.title, url, 120)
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
                if (!title.isNullOrBlank()) tab.title = title.take(60)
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
                text = tab.title.take(16) + if (tab.group != "عام") " · " + tab.group.take(7) else ""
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
        if (removed.url.startsWith("http")) {
            recentlyClosed.add(0, removed.title to removed.url)
            while (recentlyClosed.size > 20) recentlyClosed.removeAt(recentlyClosed.lastIndex)
        }
        pageHost.removeView(removed.webView)
        removed.webView.stopLoading()
        removed.webView.destroy()
        if (tabs.isEmpty()) {
            activeTabId = -1
            addTab(homePage())
        } else if (activeTabId == id) {
            selectTab(tabs[(index - 1).coerceAtLeast(0)].id)
        } else rebuildTabs()
    }

    private fun navigate(input: String) {
        val value = input.trim()
        if (value.isEmpty()) return
        val raw = when {
            value.startsWith("https://", true) || value.startsWith("http://", true) -> value
            value.contains(" ") || !value.contains(".") -> searchUrl(value)
            else -> "https://$value"
        }
        val target = if (httpsOnly && raw.startsWith("http://", true)) "https://" + raw.substring(7) else raw
        current()?.webView?.loadUrl(target)
    }

    private fun searchUrl(query: String): String {
        val base = when (prefs.getString("search_engine", "Google")) {
            "Bing" -> "https://www.bing.com/search?q="
            "DuckDuckGo" -> "https://duckduckgo.com/?q="
            else -> "https://www.google.com/search?q="
        }
        return base + Uri.encode(query)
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
        val labels = tabs.mapIndexed { i, tab ->
            (i + 1).toString() + ". " + tab.title + " [" + tab.group + "]"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("علامات التبويب • " + tabs.size)
            .setItems(labels) { _, which -> selectTab(tabs[which].id) }
            .setNeutralButton("تبويب جديد") { _, _ -> addTab(homePage()) }
            .setNegativeButton("إغلاق", null).show()
    }

    private fun showMainMenu() {
        val choices = arrayOf(
            "علامة تبويب جديدة",
            "علامة تبويب خاصة",
            "إضافة إلى مجموعة جديدة",
            "السجل",
            "حذف بيانات التصفح",
            "عناصر التحكم في الموقع",
            "عمليات التنزيل",
            "الإشارات المرجعية",
            "علامات التبويب الأخيرة",
            "مشاركة الصفحة",
            "البحث في الصفحة",
            "ترجمة الصفحة",
            "عرض وضع القراءة",
            "إضافة اختصار إلى الشاشة الرئيسية",
            "موقع سطح المكتب",
            "الإعدادات",
            "المساعدة والملاحظات"
        )
        AlertDialog.Builder(this).setTitle("Phantom • القائمة").setItems(choices) { _, which ->
            when (which) {
                0 -> addTab(homePage())
                1 -> showPrivateTabNotice()
                2 -> createTabGroup()
                3 -> showStoredPages("history", "السجل", "لا يوجد سجل محفوظ")
                4 -> confirmClearData()
                5 -> showSiteControls()
                6 -> openDownloads()
                7 -> showBookmarks()
                8 -> showRecentlyClosed()
                9 -> shareCurrentPage()
                10 -> showFindInPage()
                11 -> translateCurrentPage()
                12 -> showReaderMode()
                13 -> pinHomeShortcut()
                14 -> toggleDesktopLayout()
                15 -> showSettings()
                16 -> showHelp()
            }
        }.show()
    }

    private fun showPrivateTabNotice() {
        AlertDialog.Builder(this)
            .setTitle("التصفح الخاص")
            .setMessage(
                "ميزة التصفح الخاص المعزول غير مفعّلة في هذه النسخة. محرك Android WebView المستخدم هنا لا يوفر ملفات تعريف خاصة مستقلة لكل تبويب؛ لذلك لن أضع تبويباً عادياً وأصفه بأنه خاص."
            )
            .setPositiveButton("حسناً", null)
            .show()
    }

    private fun createTabGroup() {
        val input = EditText(this).apply {
            hint = "اسم المجموعة"
            setSingleLine(true)
        }
        AlertDialog.Builder(this).setTitle("إنشاء مجموعة تبويب")
            .setView(input)
            .setPositiveButton("إضافة") { _, _ ->
                val name = input.text.toString().trim().ifBlank { "مجموعة" }
                current()?.group = name.take(18)
                rebuildTabs()
                Toast.makeText(this, "أُضيف التبويب إلى المجموعة", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إلغاء", null).show()
    }

    private fun saveEntry(key: String, title: String, url: String, max: Int) {
        val old = readEntries(key).filterNot { it.second == url }
        val array = JSONArray()
        array.put(JSONObject().put("title", title).put("url", url).put("time", System.currentTimeMillis()))
        old.take(max - 1).forEach { (t, u) ->
            array.put(JSONObject().put("title", t).put("url", u))
        }
        prefs.edit().putString(key, array.toString()).apply()
    }

    private fun readEntries(key: String): List<Pair<String, String>> {
        return try {
            val array = JSONArray(prefs.getString(key, "[]"))
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val url = item.optString("url")
                if (url.isBlank()) null else item.optString("title", url) to url
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun showStoredPages(key: String, title: String, empty: String) {
        val entries = readEntries(key)
        if (entries.isEmpty()) {
            AlertDialog.Builder(this).setTitle(title).setMessage(empty)
                .setPositiveButton("موافق", null).show()
            return
        }
        val labels = entries.map { it.first + "\n" + it.second }.toTypedArray()
        AlertDialog.Builder(this).setTitle(title)
            .setItems(labels) { _, which -> navigate(entries[which].second) }
            .setNeutralButton("مسح الكل") { _, _ ->
                prefs.edit().remove(key).apply()
                Toast.makeText(this, "تم المسح", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إغلاق", null).show()
    }

    private fun showBookmarks() {
        val entries = readEntries("bookmarks")
        val labels = entries.map { it.first + "\n" + it.second }.toTypedArray()
        val builder = AlertDialog.Builder(this).setTitle("الإشارات المرجعية")
        if (entries.isEmpty()) {
            builder.setMessage("لا توجد إشارات مرجعية بعد.")
        } else {
            builder.setItems(labels) { _, which -> navigate(entries[which].second) }
        }
        builder.setPositiveButton("إضافة الصفحة الحالية") { _, _ -> addCurrentBookmark() }
        builder.setNegativeButton("إغلاق", null).show()
    }

    private fun addCurrentBookmark() {
        val tab = current() ?: return
        if (tab.url.isBlank()) return
        val existed = readEntries("bookmarks").any { it.second == tab.url }
        if (existed) {
            val array = JSONArray()
            readEntries("bookmarks").filterNot { it.second == tab.url }.forEach {
                array.put(JSONObject().put("title", it.first).put("url", it.second))
            }
            prefs.edit().putString("bookmarks", array.toString()).apply()
            Toast.makeText(this, "أُزيلت الإشارة المرجعية", Toast.LENGTH_SHORT).show()
        } else {
            saveEntry("bookmarks", tab.title, tab.url, 300)
            Toast.makeText(this, "أُضيفت إلى الإشارات المرجعية", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showRecentlyClosed() {
        if (recentlyClosed.isEmpty()) {
            AlertDialog.Builder(this).setTitle("علامات التبويب الأخيرة")
                .setMessage("لا توجد علامات تبويب مغلقة مؤخراً.")
                .setPositiveButton("موافق", null).show()
            return
        }
        val labels = recentlyClosed.map { it.first + "\n" + it.second }.toTypedArray()
        AlertDialog.Builder(this).setTitle("علامات التبويب الأخيرة")
            .setItems(labels) { _, which ->
                val item = recentlyClosed.removeAt(which)
                addTab(item.second)
            }
            .setNegativeButton("إغلاق", null).show()
    }

    private fun shareCurrentPage() {
        val tab = current() ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, tab.title + "\n" + tab.url)
        }
        startActivity(Intent.createChooser(send, "مشاركة الصفحة"))
    }

    private fun showFindInPage() {
        val query = EditText(this).apply {
            hint = "ابحث عن كلمة في الصفحة"
            setSingleLine(true)
        }
        val dialog = AlertDialog.Builder(this).setTitle("البحث في الصفحة").setView(query)
            .setPositiveButton("بحث", null)
            .setNeutralButton("التالي", null)
            .setNegativeButton("إغلاق") { _, _ -> current()?.webView?.clearMatches() }
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val text = query.text.toString()
                if (text.isNotBlank()) current()?.webView?.findAllAsync(text)
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                current()?.webView?.findNext(true)
            }
        }
        dialog.show()
    }

    private fun translateCurrentPage() {
        val url = current()?.url ?: return
        val translated = "https://translate.google.com/translate?sl=auto&tl=ar&u=" + Uri.encode(url)
        addTab(translated)
    }

    private fun showReaderMode() {
        val web = current()?.webView ?: return
        val script = "(function(){return JSON.stringify({title:document.title,text:(document.body?document.body.innerText:'').slice(0,16000)});})()"
        web.evaluateJavascript(script) { result ->
            try {
                val decoded = JSONTokener(result).nextValue() as? String ?: return@evaluateJavascript
                val data = JSONObject(decoded)
                val title = data.optString("title", "وضع القراءة")
                val text = data.optString("text", "").trim()
                if (text.isBlank()) {
                    Toast.makeText(this, "لم أتمكن من استخراج نص الصفحة", Toast.LENGTH_SHORT).show()
                    return@evaluateJavascript
                }
                val content = TextView(this).apply {
                    this.text = text
                    textSize = 18f
                    setTextColor(Color.rgb(35, 39, 46))
                    setPadding(dp(18), dp(18), dp(18), dp(18))
                    setTextIsSelectable(true)
                }
                val scroll = ScrollView(this).apply {
                    setBackgroundColor(Color.rgb(248, 248, 244))
                    addView(content)
                }
                AlertDialog.Builder(this).setTitle(title.take(70))
                    .setView(scroll).setPositiveButton("تم", null).show()
            } catch (_: Exception) {
                Toast.makeText(this, "وضع القراءة غير متاح لهذه الصفحة", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun pinHomeShortcut() {
        val tab = current() ?: return
        val manager = getSystemService(ShortcutManager::class.java)
        if (manager == null || !manager.isRequestPinShortcutSupported) {
            Toast.makeText(this, "مشغّل الهاتف لا يدعم تثبيت الاختصارات", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra("start_url", tab.url)
        }
        val shortcut = ShortcutInfo.Builder(this, "phantom_" + System.currentTimeMillis())
            .setShortLabel(tab.title.take(10).ifBlank { "Phantom" })
            .setIntent(intent)
            .setIcon(Icon.createWithResource(this, applicationInfo.icon))
            .build()
        manager.requestPinShortcut(shortcut, null)
    }

    private fun toggleDesktopLayout() {
        desktopLayout = !desktopLayout
        prefs.edit().putBoolean("desktop_layout", desktopLayout).apply()
        tabs.forEach { tab ->
            tab.desktopLayout = desktopLayout
            tab.webView.settings.useWideViewPort = desktopLayout
            tab.webView.settings.loadWithOverviewMode = desktopLayout
        }
        Toast.makeText(
            this,
            if (desktopLayout) "تم تفعيل العرض الواسع؛ قد لا يدعم الموقع نسخة سطح المكتب دون تغيير وكيل المستخدم." else "تم إيقاف العرض الواسع",
            Toast.LENGTH_LONG
        ).show()
        current()?.webView?.reload()
    }

    private fun enqueueDownload(url: String, userAgent: String, disposition: String, mime: String) {
        try {
            val request = DownloadManager.Request(Uri.parse(url))
            val fileName = URLUtil.guessFileName(url, disposition, mime)
            request.setTitle(fileName)
            request.setDescription("تنزيل بواسطة Phantom")
            request.setMimeType(mime)
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            request.setAllowedOverMetered(true)
            request.setAllowedOverRoaming(false)
            if (userAgent.isNotBlank()) request.addRequestHeader("User-Agent", userAgent)
            val cookie = CookieManager.getInstance().getCookie(url)
            if (!cookie.isNullOrBlank()) request.addRequestHeader("Cookie", cookie)
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            Toast.makeText(this, "بدأ التنزيل: $fileName", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "تعذّر بدء التنزيل", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openDownloads() {
        try {
            startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
        } catch (_: Exception) {
            Toast.makeText(this, "افتح مجلد Downloads في مدير الملفات", Toast.LENGTH_LONG).show()
        }
    }

    private fun showSiteControls() {
        val host = current()?.url?.let { Uri.parse(it).host } ?: "لا يوجد موقع"
        val entries = arrayOf(
            "JavaScript: " + if (javaScriptEnabled) "مفعّل" else "متوقف",
            "ملفات الارتباط: " + if (cookiesEnabled) "مفعّلة" else "متوقفة",
            "كوكيز الطرف الثالث: " + if (thirdPartyCookiesAllowed) "مسموحة" else "محظورة",
            "معلومات الاتصال وTLS"
        )
        AlertDialog.Builder(this).setTitle("عناصر التحكم في الموقع")
            .setMessage("الموقع الحالي: $host\nتؤثر مفاتيح JavaScript والكوكيز في جميع المواقع، وليست أذونات مستقلة لكل نطاق.")
            .setItems(entries) { _, which ->
                when (which) {
                    0 -> toggleSetting("javascript")
                    1 -> toggleSetting("cookies")
                    2 -> toggleSetting("third_party_cookies")
                    3 -> showConnectionInfo()
                }
            }.setNegativeButton("إغلاق", null).show()
    }

    private fun showConnectionInfo() {
        val url = current()?.url ?: "لا يوجد عنوان"
        val secure = url.startsWith("https://")
        AlertDialog.Builder(this).setTitle("معلومات الاتصال")
            .setMessage("العنوان: $url\nالاتصال المشفّر: " + if (secure) "نعم، HTTPS" else "لا")
            .setPositiveButton("موافق", null).show()
    }

    private fun toggleSetting(key: String) {
        when (key) {
            "javascript" -> {
                javaScriptEnabled = !javaScriptEnabled
                prefs.edit().putBoolean(key, javaScriptEnabled).apply()
                tabs.forEach { it.webView.settings.javaScriptEnabled = javaScriptEnabled }
                current()?.webView?.reload()
            }
            "cookies" -> {
                cookiesEnabled = !cookiesEnabled
                prefs.edit().putBoolean(key, cookiesEnabled).apply()
                CookieManager.getInstance().setAcceptCookie(cookiesEnabled)
            }
            "third_party_cookies" -> {
                thirdPartyCookiesAllowed = !thirdPartyCookiesAllowed
                prefs.edit().putBoolean(key, thirdPartyCookiesAllowed).apply()
                tabs.forEach {
                    CookieManager.getInstance().setAcceptThirdPartyCookies(it.webView, thirdPartyCookiesAllowed)
                }
            }
        }
        showSiteControls()
    }

    private fun homePage(): String = prefs.getString("home_page", "https://www.google.com") ?: "https://www.google.com"

    private fun showSettings() {
        val options = arrayOf(
            "محرك البحث",
            "الصفحة الرئيسية",
            "الخصوصية والأمان",
            "التحقق من الأمان",
            "علامات التبويب ومجموعات التبويب",
            "الإشعارات",
            "المظهر",
            "تسهيل الاستخدام",
            "إعدادات الموقع الإلكتروني",
            "اللغات",
            "عمليات التنزيل",
            "الملء التلقائي وكلمات المرور",
            "Developer options",
            "حول Phantom"
        )
        AlertDialog.Builder(this).setTitle("الإعدادات").setItems(options) { _, which ->
            when (which) {
                0 -> chooseSearchEngine()
                1 -> editHomePage()
                2 -> showPrivacySettings()
                3 -> runSafetyCheck()
                4 -> showTabSettings()
                5 -> openNotificationSettings()
                6 -> showAppearanceSettings()
                7 -> showAccessibilitySettings()
                8 -> showSiteControls()
                9 -> openLanguageSettings()
                10 -> openDownloads()
                11 -> showAutofillInfo()
                12 -> showDeveloperSettings()
                13 -> showAbout()
            }
        }.setNegativeButton("إغلاق", null).show()
    }

    private fun chooseSearchEngine() {
        val engines = arrayOf("Google", "Bing", "DuckDuckGo")
        val current = prefs.getString("search_engine", "Google")
        val selected = engines.indexOf(current).coerceAtLeast(0)
        AlertDialog.Builder(this).setTitle("محرك البحث")
            .setSingleChoiceItems(engines, selected) { dialog, which ->
                prefs.edit().putString("search_engine", engines[which]).apply()
                dialog.dismiss()
            }.setNegativeButton("إغلاق", null).show()
    }

    private fun editHomePage() {
        val input = EditText(this).apply {
            setSingleLine(true)
            hint = "https://example.com"
            setText(homePage())
        }
        AlertDialog.Builder(this).setTitle("الصفحة الرئيسية").setView(input)
            .setPositiveButton("حفظ") { _, _ ->
                var value = input.text.toString().trim()
                if (value.isNotBlank()) {
                    if (!value.startsWith("https://") && !value.startsWith("http://")) value = "https://$value"
                    prefs.edit().putString("home_page", value).apply()
                }
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun showPrivacySettings() {
        val options = arrayOf(
            "HTTPS فقط: " + if (httpsOnly) "مفعّل" else "متوقف",
            "حظر المتتبعات: " + if (trackingProtection) "مفعّل" else "متوقف",
            "JavaScript: " + if (javaScriptEnabled) "مفعّل" else "متوقف",
            "ملفات الارتباط: " + if (cookiesEnabled) "مفعّلة" else "متوقفة",
            "كوكيز الطرف الثالث: " + if (thirdPartyCookiesAllowed) "مسموحة" else "محظورة",
            "DNS الخاص في أندرويد",
            "إعداد VPN في أندرويد",
            "مسح بيانات التصفح"
        )
        AlertDialog.Builder(this).setTitle("الخصوصية والأمان").setItems(options) { _, which ->
            when (which) {
                0 -> { httpsOnly = !httpsOnly; prefs.edit().putBoolean("https_only", httpsOnly).apply(); current()?.webView?.reload() }
                1 -> { trackingProtection = !trackingProtection; prefs.edit().putBoolean("tracking_protection", trackingProtection).apply(); current()?.webView?.reload() }
                2 -> toggleSetting("javascript")
                3 -> toggleSetting("cookies")
                4 -> toggleSetting("third_party_cookies")
                5 -> openSystemSettings("android.settings.PRIVATE_DNS_SETTINGS")
                6 -> openSystemSettings("android.settings.VPN_SETTINGS")
                7 -> confirmClearData()
            }
        }.setNegativeButton("إغلاق", null).show()
    }

    private fun runSafetyCheck() {
        val webVersion = WebView.getCurrentWebViewPackage()?.versionName ?: "غير معروف"
        AlertDialog.Builder(this).setTitle("التحقق من الأمان")
            .setMessage(
                "إصدار Android WebView: $webVersion\n" +
                "HTTPS فقط: " + if (httpsOnly) "مفعّل" else "متوقف" + "\n" +
                "حظر المتتبعات: " + if (trackingProtection) "مفعّل" else "متوقف" + "\n" +
                "كوكيز الطرف الثالث: " + if (thirdPartyCookiesAllowed) "مسموحة" else "محظورة" +
                "\n\nهذه مراجعة لإعدادات التطبيق وليست فحصاً شاملاً للجهاز أو للشبكة."
            ).setPositiveButton("موافق", null).show()
    }

    private fun showTabSettings() {
        val groups = tabs.map { it.group }.distinct()
        val message = "عدد التبويبات المفتوحة: " + tabs.size +
            "\nالمجموعات: " + if (groups.isEmpty()) "لا توجد" else groups.joinToString("، ") +
            "\nالتبويبات تشترك في بيانات المواقع وملفات الارتباط."
        AlertDialog.Builder(this).setTitle("علامات التبويب ومجموعات التبويب")
            .setMessage(message)
            .setPositiveButton("إنشاء مجموعة") { _, _ -> createTabGroup() }
            .setNeutralButton("عرض التبويبات") { _, _ -> showTabsDialog() }
            .setNegativeButton("إغلاق", null).show()
    }

    private fun openNotificationSettings() {
        try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            startActivity(intent)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun showAppearanceSettings() {
        AlertDialog.Builder(this).setTitle("المظهر")
            .setMessage("واجهة Phantom تستخدم حالياً المظهر الداكن. يجري ضبط تفضيل المظهر على مستوى التطبيق في تحديث لاحق.")
            .setPositiveButton("موافق", null).show()
    }

    private fun showAccessibilitySettings() {
        val levels = arrayOf("صغير 85٪", "عادي 100٪", "كبير 115٪", "كبير جداً 130٪")
        AlertDialog.Builder(this).setTitle("حجم نص صفحات الويب")
            .setItems(levels) { _, which ->
                val zoom = when (which) { 0 -> 85; 1 -> 100; 2 -> 115; else -> 130 }
                tabs.forEach { it.webView.settings.textZoom = zoom }
            }.show()
    }

    private fun openLanguageSettings() {
        try {
            startActivity(Intent("android.settings.APP_LOCALE_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", packageName))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_LOCALE_SETTINGS))
        }
    }

    private fun showAutofillInfo() {
        AlertDialog.Builder(this).setTitle("الملء التلقائي وكلمات المرور")
            .setMessage("يعتمد حفظ كلمات المرور والملء التلقائي هنا على خدمة الملء التلقائي التي يوفّرها أندرويد أو مدير كلمات مرور موثوق. لا يحتفظ Phantom بنسخة مستقلة من كلمات المرور.")
            .setPositiveButton("إعدادات أندرويد") { _, _ -> startActivity(Intent(Settings.ACTION_SETTINGS)) }
            .setNegativeButton("إغلاق", null).show()
    }

    private fun showDeveloperSettings() {
        val enabled = prefs.getBoolean("web_debugging", false)
        AlertDialog.Builder(this).setTitle("Developer options")
            .setMessage("تصحيح WebView عن بُعد: " + (if (enabled) "مفعّل" else "متوقف") +
                "\nلا تفعّل هذا الخيار إلا أثناء تطوير التطبيق؛ فقد يسمح لأدوات التطوير بفحص محتوى الصفحات.")
            .setPositiveButton(if (enabled) "إيقاف" else "تفعيل") { _, _ ->
                val next = !enabled
                prefs.edit().putBoolean("web_debugging", next).apply()
                WebView.setWebContentsDebuggingEnabled(next)
            }.setNegativeButton("إغلاق", null).show()
    }

    private fun showAbout() {
        val version = WebView.getCurrentWebViewPackage()?.versionName ?: "غير معروف"
        AlertDialog.Builder(this).setTitle("حول Phantom Crystal")
            .setMessage("Phantom Crystal Browser\nالإصدار 1.0.0\nالمحرك: Android System WebView\nإصدار WebView: $version")
            .setPositiveButton("موافق", null).show()
    }

    private fun showHelp() {
        AlertDialog.Builder(this).setTitle("المساعدة والملاحظات")
            .setMessage("تجد السجل والإشارات المرجعية والتنزيلات والبحث داخل الصفحة من قائمة ⋮. بعض وظائف Chrome الأصلية غير متاحة في WebView، كما لا توجد في هذا الإصدار ملفات تعريف خاصة معزولة.")
            .setPositiveButton("موافق", null).show()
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
        prefs.edit().remove("history").apply()
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            runOnUiThread {
                Toast.makeText(this, "تم مسح بيانات التصفح", Toast.LENGTH_SHORT).show()
            }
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
