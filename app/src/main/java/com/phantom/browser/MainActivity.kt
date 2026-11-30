package com.phantom.browser

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.SafeBrowsingResponse
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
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

    private val bg = Color.rgb(12, 18, 31)
    private val panel = Color.rgb(23, 32, 51)
    private val accent = Color.rgb(100, 210, 255)
    private val textColor = Color.rgb(235, 244, 255)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        val go = makeButton("اذهب") { navigate(address.text.toString()) }
        addressRow.addView(go, LinearLayout.LayoutParams(68, 48).apply { leftMargin = 8 })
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
            text = "حماية التصفح الآمن مفعّلة"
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
            javaScriptEnabled = true
            domStorageEnabled = true
            loadsImagesAutomatically = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                safeBrowsingEnabled = true
            }
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(browser, thirdPartyCookiesAllowed)

        browser.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme?.lowercase()
                if (scheme != "https" && scheme != "http") {
                    Toast.makeText(this@MainActivity, "تم حظر مخطط رابط غير مدعوم", Toast.LENGTH_SHORT).show()
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                address.setText(url)
                progress.visibility = View.VISIBLE
                status.text = "جارٍ تحميل الصفحة…"
            }

            override fun onPageFinished(view: WebView, url: String) {
                address.setText(url)
                progress.visibility = View.GONE
                status.text = if (url.startsWith("https://")) "اتصال HTTPS" else "تنبيه: اتصال غير مشفر"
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
        val url = when {
            value.startsWith("https://") || value.startsWith("http://") -> value
            value.contains(" ") || !value.contains(".") -> "https://www.google.com/search?q=" + android.net.Uri.encode(value)
            else -> "https://$value"
        }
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
            if (thirdPartyCookiesAllowed) "تعطيل ملفات تعريف الارتباط للطرف الثالث" else "السماح بملفات تعريف الارتباط للطرف الثالث",
            "مسح بيانات المواقع وسجل التصفح",
            "معلومات الخصوصية وحدود الحماية"
        )
        AlertDialog.Builder(this)
            .setTitle("لوحة الخصوصية")
            .setItems(choices) { _, which ->
                when (which) {
                    0 -> {
                        thirdPartyCookiesAllowed = !thirdPartyCookiesAllowed
                        CookieManager.getInstance().setAcceptThirdPartyCookies(browser, thirdPartyCookiesAllowed)
                        Toast.makeText(this, "تم تحديث إعداد ملفات تعريف الارتباط", Toast.LENGTH_SHORT).show()
                    }
                    1 -> clearBrowsingData()
                    2 -> AlertDialog.Builder(this)
                        .setTitle("معلومات مهمة")
                        .setMessage(
                            "يوفر التطبيق إعدادات خصوصية أساسية وحظر المحتوى المختلط. " +
                            "لا يغيّر هوية الجهاز أو بصمة المتصفح، ولا يضمن منع كل أنواع التتبع أو تسرب الشبكة. " +
                            "إعداد SOCKS5 على مستوى WebView غير مدعوم مباشرة من واجهات Android القياسية."
                        )
                        .setPositiveButton("حسناً", null)
                        .show()
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun clearBrowsingData() {
        browser.clearHistory()
        browser.clearCache(true)
        browser.clearFormData()
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            runOnUiThread {
                Toast.makeText(this, "اكتمل مسح بيانات التصفح", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onBackPressed() {
        if (::browser.isInitialized && browser.canGoBack()) browser.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::browser.isInitialized) {
            browser.stopLoading()
            browser.destroy()
        }
        super.onDestroy()
    }
}
