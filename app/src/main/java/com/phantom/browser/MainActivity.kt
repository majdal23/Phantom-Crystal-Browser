package com.phantom.browser

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.SslErrorHandler
import android.net.http.SslError
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var browser: WebView
    private lateinit var address: EditText
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView
    private var thirdPartyCookiesAllowed = false
    private var javaScriptEnabled = true
    private var httpsOnly = true
    private var cookiesEnabled = true
    private val bg = Color.rgb(12, 18, 31)
    private val panel = Color.rgb(23, 32, 51)
    private val accent = Color.rgb(100, 210, 255)
    private val textColor = Color.rgb(235, 244, 255)
    private val prefs by lazy { getSharedPreferences("browser_settings", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        thirdPartyCookiesAllowed = prefs.getBoolean("third_party_cookies", false)
        javaScriptEnabled = prefs.getBoolean("javascript", true)
        httpsOnly = prefs.getBoolean("https_only", true)
        cookiesEnabled = prefs.getBoolean("cookies", true)
        buildUi()
        configureBrowser()
        if (savedInstanceState == null) browser.loadUrl("https://www.google.com")
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(14, 18, 14, 10)
        }
        val header = TextView(this).apply {
            text = "PHANTOM  /  CRYSTAL"
            textSize = 17f
            setTextColor(accent)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = 0.12f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 4, 4, 12)
        }
        root.addView(header, LinearLayout.LayoutParams(-1, 42))
        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        address = EditText(this).apply {
            hint = "أدخل عنوان الموقع أو ابحث"
            setSingleLine(true)
            textSize = 14f
            setTextColor(textColor)
            setHintTextColor(Color.LTGRAY)
            setPadding(14, 0, 10, 0)
            setBackgroundColor(panel)
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    navigate(address.text.toString())
                    true
                } else false
            }
        }
        addressRow.addView(address, LinearLayout.LayoutParams(0, 48, 1f))
        addressRow.addView(makeButton("اذهب") { navigate(address.text.toString()) },
            LinearLayout.LayoutParams(68, 48).apply { leftMargin = 8 })
        root.addView(addressRow)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(accent)
            visibility = View.GONE
        }
        root.addView(progress, LinearLayout.LayoutParams(-1, 3))
        browser = WebView(this)
        root.addView(browser, LinearLayout.LayoutParams(-1, 0, 1f))
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 0)
        }
        actions.addView(makeButton("رجوع") { if (browser.canGoBack()) browser.goBack() })
        actions.addView(makeButton("تقدم") { if (browser.canGoForward()) browser.goForward() })
        actions.addView(makeButton("تحديث") { browser.reload() })
        actions.addView(makeButton("الخصوصية") { showPrivacyDialog() })
        root.addView(actions, LinearLayout.LayoutParams(-1, 48))
        status = TextView(this).apply {
            text = "HTTPS فقط • التصفح الآمن مفعّل"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 7, 0, 0)
        }
        root.addView(status, LinearLayout.LayoutParams(-1, 24))
        setContentView(root)
    }

    private fun configureBrowser() {
        browser.setBackgroundColor(Color.WHITE)
        browser.settings.apply {
            javaScriptEnabled = this@MainActivity.javaScriptEnabled
            domStorageEnabled = true
            loadsImagesAutomatically = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            if (android.os.Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = true
        }
        CookieManager.getInstance().setAcceptCookie(cookiesEnabled)
        CookieManager.getInstance().setAcceptThirdPartyCookies(browser, thirdPartyCookiesAllowed)
        browser.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme?.lowercase()
                if (scheme != "https" && scheme != "http") {
                    Toast.makeText(this@MainActivity, "تم حظر نوع الرابط غير المدعوم", Toast.LENGTH_SHORT).show()
                    return true
                }
                if (httpsOnly && scheme == "http") {
                    view.loadUrl(request.url.buildUpon().scheme("https").build().toString())
                    return true
                }
                return false
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                Toast.makeText(this@MainActivity, "تم رفض اتصال HTTPS بشهادة غير موثوقة", Toast.LENGTH_LONG).show()
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                address.setText(url)
                progress.visibility = View.VISIBLE
                status.text = "جارٍ تحميل الصفحة…"
            }

            override fun onPageFinished(view: WebView, url: String) {
                address.setText(url)
                progress.visibility = View.GONE
                status.text = if (url.startsWith("https://")) "اتصال HTTPS • HTTPS فقط: " + if (httpsOnly) "مفعّل" else "متوقف"
                    else "تحذير: اتصال غير مشفر"
            }
        }
        browser.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }
        }
    }

    private fun navigate(input: String) {
        val value = input.trim()
        if (value.isEmpty()) return
        var url = when {
            value.startsWith("https://") || value.startsWith("http://") -> value
            value.contains(" ") || !value.contains(".") -> "https://www.google.com/search?q=" + android.net.Uri.encode(value)
            else -> "https://$value"
        }
        if (httpsOnly && url.startsWith("http://")) url = "https://" + url.removePrefix("http://")
        browser.loadUrl(url)
    }

    private fun makeButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 11f
            isAllCaps = false
            setTextColor(textColor)
            setBackgroundColor(panel)
            setOnClickListener { action() }
        }

    private fun showPrivacyDialog() {
        val choices = arrayOf(
            "HTTPS فقط: " + if (httpsOnly) "مفعّل" else "متوقف",
            "JavaScript: " + if (javaScriptEnabled) "مفعّل" else "متوقف",
            "ملفات تعريف الارتباط: " + if (cookiesEnabled) "مفعّلة" else "متوقفة",
            "ملفات الطرف الثالث: " + if (thirdPartyCookiesAllowed) "مسموحة" else "محظورة",
            "مسح بيانات المواقع وسجل التصفح",
            "إعداد DNS الخاص في أندرويد",
            "حدود الحماية"
        )
        AlertDialog.Builder(this).setTitle("لوحة الخصوصية").setItems(choices) { _, which ->
            when (which) {
                0 -> { httpsOnly = !httpsOnly; prefs.edit().putBoolean("https_only", httpsOnly).apply(); browser.reload() }
                1 -> { javaScriptEnabled = !javaScriptEnabled; prefs.edit().putBoolean("javascript", javaScriptEnabled).apply(); browser.settings.javaScriptEnabled = javaScriptEnabled; browser.reload() }
                2 -> { cookiesEnabled = !cookiesEnabled; prefs.edit().putBoolean("cookies", cookiesEnabled).apply(); CookieManager.getInstance().setAcceptCookie(cookiesEnabled) }
                3 -> { thirdPartyCookiesAllowed = !thirdPartyCookiesAllowed; prefs.edit().putBoolean("third_party_cookies", thirdPartyCookiesAllowed).apply(); CookieManager.getInstance().setAcceptThirdPartyCookies(browser, thirdPartyCookiesAllowed) }
                4 -> clearBrowsingData()
                5 -> openPrivateDnsSettings()
                6 -> showPrivacyLimits()
            }
        }.setNegativeButton("إغلاق", null).show()
    }

    private fun openPrivateDnsSettings() {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            try { startActivity(Intent("android.settings.PRIVATE_DNS_SETTINGS")) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        } else {
            AlertDialog.Builder(this).setMessage("إعداد DNS الخاص يتطلب Android 9 أو أحدث، ويُضبط من إعدادات النظام وليس داخل WebView.")
                .setPositiveButton("حسناً", null).show()
        }
    }

    private fun showPrivacyLimits() {
        AlertDialog.Builder(this).setTitle("حدود الحماية").setMessage(
            "المتاح: حظر المحتوى المختلط، رفض شهادات HTTPS غير الموثوقة، وضع HTTPS فقط، التحكم في JavaScript والكوكيز، والتصفح الآمن.\\n\\n" +
            "DNS الخاص يُضبط من أندرويد. WebView القياسي لا يوفر إعداد SOCKS5 مستقلاً ولا عزل جلسات متعددة موثوقاً داخل التطبيق. ولا تضمن هذه النسخة منع تسرب WebRTC.\\n\\n" +
            "هذه الأدوات للخصوصية والأمان فقط؛ لا تغيّر بصمة الجهاز أو الموقع ولا تتجاوز شروط الأهلية أو أنظمة مكافحة الاحتيال."
        ).setPositiveButton("حسناً", null).show()
    }

    private fun clearBrowsingData() {
        browser.clearHistory()
        browser.clearCache(true)
        browser.clearFormData()
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            runOnUiThread { Toast.makeText(this, "اكتمل مسح بيانات التصفح", Toast.LENGTH_SHORT).show() }
        }
    }

    override fun onBackPressed() {
        if (::browser.isInitialized && browser.canGoBack()) browser.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::browser.isInitialized) {
            browser.stopLoading()
            browser.destroy()
        }
        super.onDestroy()
    }
}
