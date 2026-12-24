package com.chikuwadon.hissidroidplus

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.regex.Pattern
import kotlin.math.min
import kotlin.math.roundToInt
import org.json.JSONArray

/** Displays site-provided analysis and triggers site analysis only on a user tap. */
class EdgeAnalysisActivity : CheckerActivity() {
    private var themeAtCreation: String? = null
    companion object {
        const val EXTRA_URL = "analysis_url"
    }

    private var web: WebView? = null
    private var url = ""
    private lateinit var entries: LinearLayout
    private lateinit var notice: TextView
    private lateinit var runButton: TextView
    private var loaded = false
    private var started = false
    private var refreshNeeded = false
    private var refreshInProgress = false
    private val parserWorker = Executors.newSingleThreadExecutor()
    private val analysisHandler = Handler(Looper.getMainLooper())
    private var parsingPage = false
    private var cycle = 0
    private var lastHttpError = 0

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppSettings.themeContext(base))
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).roundToInt()

    private fun makeText(value: String, size: Int, color: Int): TextView =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            gravity = Gravity.CENTER_VERTICAL
        }

    // Required by the site's analysis flow; same-origin HTTPS navigation is enforced.
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        themeAtCreation = AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)
        AppSettings.configureBars(this)
        url = try {
            val query = CheckerQuery.parseUrl(intent.getStringExtra(EXTRA_URL))
            if (query.site != CheckerQuery.Site.EDGE) throw IllegalArgumentException()
            query.url
        } catch (_: Exception) {
            finish()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ThemeColors.color(this@EdgeAnalysisActivity, R.color.surface))
        }
        setContentView(root)
        applyContentInsets(root)
        val toolbar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(10), 0)
        }
        root.addView(toolbar, LinearLayout.LayoutParams(-1, dp(48)))
        val back = makeText("‹", 32, getColor(R.color.text_primary)).apply {
            gravity = Gravity.CENTER
        }
        back.contentDescription = "戻る"
        TouchFeedback.foreground(back, 24)
        toolbar.addView(back, LinearLayout.LayoutParams(dp(48), -1))
        back.setOnClickListener { finish() }
        toolbar.addView(
            AppBar.title(this, "書き込み分析", false),
            LinearLayout.LayoutParams(0, -1, 1f)
        )
        val open = makeText("サイトで開く", 12, getColor(R.color.accent)).apply {
            gravity = Gravity.CENTER
        }
        open.setPadding(dp(8), 0, dp(8), 0)
        TouchFeedback.foreground(open, 14)
        toolbar.addView(open, LinearLayout.LayoutParams(-2, -1))
        open.setOnClickListener { openBrowser() }

        notice = makeText("サイトの分析情報を確認しています…", 13,
            getColor(R.color.text_secondary))
        notice.setPadding(dp(16), dp(10), dp(16), dp(10))
        root.addView(notice, LinearLayout.LayoutParams(-1, -2))

        runButton = makeText("分析を開始", 14, getColor(R.color.accent)).apply {
            gravity = Gravity.CENTER
            minHeight = dp(48)
            visibility = View.GONE
            setPadding(dp(12), 0, dp(12), 0)
            val shape = GradientDrawable().apply {
                setColor(ThemeColors.color(this@EdgeAnalysisActivity, R.color.button_surface))
                cornerRadius = dp(16).toFloat()
            }
            background = RippleDrawable(
                ColorStateList.valueOf(ThemeColors.color(this@EdgeAnalysisActivity, R.color.panel_pressed)), shape, null
            )
        }
        val buttonParams = LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(16), dp(6), dp(16), dp(6))
        }
        root.addView(runButton, buttonParams)
        runButton.setOnClickListener {
            if (refreshNeeded) refreshSiteAnalysis() else startSiteAnalysis()
        }

        val scroll = ScrollView(this).apply { isFillViewport = false }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        entries = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), dp(20))
        }
        scroll.addView(entries)

        // Keep a same-origin WebView alive for the site's own JS/session,
        // but render sanitized plain-text results in native widgets.
        val siteWeb = WebView(this)
        web = siteWeb
        siteWeb.settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_NO_CACHE
            loadsImagesAutomatically = false
            blockNetworkImage = true
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(siteWeb, false)
        siteWeb.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView, request: WebResourceRequest
            ): Boolean {
                return !ExternalUrlPolicy.isCheckerWebOrigin(request.url.toString())
            }

            override fun onReceivedHttpError(
                view: WebView, request: WebResourceRequest, response: WebResourceResponse
            ) {
                if (web === view && !isFinishing && !isDestroyed && request.isForMainFrame) {
                    lastHttpError = response.statusCode
                    showNotice("サイトのHTTP応答: " + lastHttpError +
                        "。アクセス制限がある場合はブラウザで操作してください。")
                }
            }

            override fun onReceivedError(
                view: WebView, request: WebResourceRequest, error: WebResourceError
            ) {
                if (web === view && !isFinishing && !isDestroyed && request.isForMainFrame) {
                    showNotice("サイトに接続できません。外部ブラウザで確認してください。")
                }
            }

            override fun onPageFinished(view: WebView, at: String) {
                if (web !== view || isFinishing || isDestroyed || !ExternalUrlPolicy.isCheckerWebOrigin(at) ||
                    !ExternalUrlPolicy.isCheckerWebOrigin(view.url)) return
                loaded = true
                inspectPage()
            }
        }
        root.addView(siteWeb, LinearLayout.LayoutParams(dp(1), dp(1)))
        siteWeb.alpha = 0.01f
        siteWeb.loadUrl(url)
    }

    /** Status is visible only while checking, waiting or reporting errors. */
    private fun showNotice(value: String) {
        notice.visibility = View.VISIBLE
        notice.text = value
    }

    private fun inspectPage() {
        val currentWeb = web ?: return
        if (isFinishing || isDestroyed || parsingPage ||
            !ExternalUrlPolicy.isCheckerWebOrigin(currentWeb.url)) return
        parsingPage = true
        val requestedCycle = cycle
        currentWeb.evaluateJavascript(
            "(function(){var h=document.documentElement.outerHTML;return h.length<=4194304?h:null;})()"
        ) { json ->
            if (json == null || json == "null" || json.length > 12 * 1024 * 1024 ||
                isFinishing || isDestroyed || web !== currentWeb || requestedCycle != cycle ||
                !ExternalUrlPolicy.isCheckerWebOrigin(currentWeb.url)
            ) {
                parsingPage = false
                return@evaluateJavascript
            }
            try {
                parserWorker.execute {
                    try {
                        val html = JSONArray("[" + json + "]").getString(0)
                        val analysis = EdgeAnalysis.parse(html)
                        runOnUiThread {
                            parsingPage = false
                            if (isFinishing || isDestroyed || requestedCycle != cycle) {
                                return@runOnUiThread
                            }
                            if (web !== currentWeb || !ExternalUrlPolicy.isCheckerWebOrigin(currentWeb.url)) {
                                return@runOnUiThread
                            }
                            if (analysis.hasResult()) {
                                started = false
                                refreshNeeded = false
                                refreshInProgress = false
                                cycle++
                                analysisHandler.removeCallbacksAndMessages(null)
                                runButton.visibility = View.GONE
                                // Hide the redundant success notice so the cards
                                // begin immediately below the toolbar.
                                notice.visibility = View.GONE
                                entries.removeAllViews()
                                analysis.sections.forEach(::renderSection)
                            } else if (!started && !refreshInProgress) {
                                entries.removeAllViews()
                                if (refreshNeeded) {
                                    showNotice("サイトの分析結果をまだ確認できません。再読み込みできます。")
                                    runButton.text = "分析結果を更新"
                                    runButton.visibility = View.VISIBLE
                                    runButton.isEnabled = true
                                } else if (analysis.startAvailable) {
                                    showNotice("まだ分析されていません。実行するとサイト側で分析が開始されます。")
                                    runButton.text = "分析を開始"
                                    runButton.visibility = View.VISIBLE
                                    runButton.isEnabled = true
                                } else {
                                    runButton.visibility = View.GONE
                                    if (lastHttpError == 0) {
                                        showNotice(
                                            if (analysis.hasStartButton)
                                                "サイト側の分析ボタンが利用できません。サイトで確認してください。"
                                            else
                                                "分析結果または分析ボタンを確認できませんでした。サイトで確認してください。"
                                        )
                                    }
                                }
                            }
                        }
                    } catch (_: Exception) {
                        runOnUiThread {
                            parsingPage = false
                            if (!isFinishing && !isDestroyed && web === currentWeb &&
                                requestedCycle == cycle && !started && !refreshInProgress) {
                                showNotice("分析情報を読み取れません。サイトで確認してください。")
                            }
                        }
                    }
                }
            } catch (_: RejectedExecutionException) {
                parsingPage = false
            }
        }
    }

    /** Group known metric patterns into rows while preserving unknown sections. */
    private fun renderSection(section: EdgeAnalysis.Section) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                setColor(ThemeColors.color(this@EdgeAnalysisActivity, R.color.panel))
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), ThemeColors.color(this@EdgeAnalysisActivity, R.color.divider))
            }
        }
        val params = LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, 0, 0, dp(10))
        }
        entries.addView(panel, params)
        val heading = makeText(section.title, 18, getColor(R.color.accent))
        heading.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        androidx.core.view.ViewCompat.setAccessibilityHeading(heading, true)
        heading.setPadding(0, 0, 0, dp(10))
        panel.addView(heading)
        val body = section.body.trim()
        val pattern = Pattern.compile("([^/:：\\n]{1,30})\\s*[:：]\\s*(\\d{1,3}%|[SABCDEF][+-]?)(?=\\s|/|$)")
        val matcher = pattern.matcher(body)
        val percentages = mutableListOf<Pair<String, Int>>()
        val scan = pattern.matcher(body)
        while (scan.find()) {
            val raw = scan.group(2).orEmpty()
            if (raw.endsWith("%")) raw.removeSuffix("%").toIntOrNull()?.let {
                percentages.add(scan.group(1).orEmpty().trim() to it)
            }
        }
        val chartable = percentages.size >= 2 && percentages.all { it.second in 0..100 } &&
            percentages.sumOf { it.second } == 100
        var chartAdded = false
        val shownExplanations = mutableSetOf<String>()
        var cursor = 0
        while (matcher.find()) {
            val name = (matcher.group(1) ?: "").trim()
                .replaceFirst(Regex("^[/\\s]+"), "").trim()
            val value = matcher.group(2) ?: ""
            if (name.isEmpty()) continue
            val isPercent = value.endsWith("%")
            val preceding = body.substring(cursor, matcher.start()).trim().trim('/').trim()
            addNarrative(panel, preceding, 13, getColor(R.color.text_primary))
            cursor = matcher.end()
            if (isPercent && chartable && !chartAdded) {
                addDistribution(panel, percentages, section.title.contains("反応"))
                chartAdded = true
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    setColor(ThemeColors.color(this@EdgeAnalysisActivity, R.color.button_surface))
                    cornerRadius = dp(18).toFloat()
                }
            }
            panel.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(8)
            })
            val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(line)
            val label = makeText(name, 13, getColor(R.color.text_primary))
            line.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(makeText(value,
                if (isPercent) 16 else 28, getColor(R.color.accent)).apply {
                fontFeatureSettings = "tnum"
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            })
            if (isPercent && !chartable) {
                val count = min(100, value.removeSuffix("%").toInt())
                val track = LinearLayout(this).apply {
                    background = GradientDrawable().apply {
                        setColor(ThemeColors.color(this@EdgeAnalysisActivity, R.color.panel_pressed))
                        cornerRadius = dp(3).toFloat()
                    }
                    weightSum = 100f
                }
                val barParams = LinearLayout.LayoutParams(-1, dp(6)).apply {
                    setMargins(0, dp(5), 0, 0)
                }
                row.addView(track, barParams)
                val bar = View(this).apply {
                    background = GradientDrawable().apply {
                        setColor(getColor(R.color.accent))
                        cornerRadius = dp(3).toFloat()
                    }
                }
                track.addView(bar, LinearLayout.LayoutParams(0, -1, count.toFloat()))
                if (count < 100) {
                    track.addView(View(this),
                        LinearLayout.LayoutParams(0, -1, (100 - count).toFloat()))
                }
            }
            // Explanations stay directly under their corresponding metrics.
            val explanation = section.explanations[name]
            if (!explanation.isNullOrEmpty()) {
                shownExplanations.add(name)
                val margin = LinearLayout.LayoutParams(-1, -2).apply {
                    setMargins(0, dp(5), 0, 0)
                }
                val description = makeText(explanation, 12,
                    getColor(R.color.text_secondary)).apply {
                    setTextIsSelectable(true)
                    setLineSpacing(dp(2).toFloat(), 1f)
                    gravity = Gravity.START
                }
                row.addView(description, margin)
            }
        }
        addNarrative(panel, body.substring(cursor).trim().trim('/').trim(),
            13, getColor(R.color.text_primary))
        for (ranking in section.rankings) {
            val card = analysisCard(panel)
            card.addView(makeText(ranking.label, 13, getColor(R.color.text_secondary)))
            val score = makeText("${ranking.position} / ${ranking.total}", 24, getColor(R.color.accent))
            score.fontFeatureSettings = "tnum"
            score.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            card.addView(score)
            if (ranking.detail.isNotEmpty()) {
                card.addView(makeText(ranking.detail, 13, getColor(R.color.text_primary)))
            }
        }
        for (topic in section.topics) {
            val card = analysisCard(panel)
            card.addView(makeText(topic.label, 15, getColor(R.color.accent)).apply {
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            })
            addNarrative(card, topic.description, 13, getColor(R.color.text_primary))
        }
        for ((name, explanation) in section.explanations) {
            if (name !in shownExplanations) {
                addNarrative(panel, name, 13, getColor(R.color.accent))
                addNarrative(panel, explanation, 12, getColor(R.color.text_secondary))
            }
        }
        if (section.notes.trim().isNotEmpty()) {
            val divider = View(this).apply {
                setBackgroundColor(ThemeColors.color(this@EdgeAnalysisActivity, R.color.divider))
            }
            val dividerParams = LinearLayout.LayoutParams(-1, dp(1)).apply {
                setMargins(0, dp(5), 0, dp(9))
            }
            panel.addView(divider, dividerParams)
            addNarrative(panel, section.notes, 12, getColor(R.color.text_secondary))
        }
    }

    private fun analysisCard(parent: LinearLayout): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(ThemeColors.color(this@EdgeAnalysisActivity, R.color.button_surface))
                cornerRadius = dp(18).toFloat()
            }
        }
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        return card
    }

    private fun addDistribution(parent: LinearLayout, values: List<Pair<String, Int>>, segmented: Boolean) {
        val accent = getColor(R.color.accent)
        val base = ThemeColors.color(this, R.color.panel_pressed)
        val colors = values.indices.map { index ->
            androidx.core.graphics.ColorUtils.blendARGB(accent, base,
                (index % 5) * 0.16f)
        }
        val chart = object : View(this) {
            private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: android.graphics.Canvas) {
                super.onDraw(canvas)
                if (segmented) {
                    var left = 0f
                    values.forEachIndexed { index, item ->
                        val right = left + width * item.second / 100f
                        paint.color = colors[index]
                        paint.style = android.graphics.Paint.Style.FILL
                        if (right > left) canvas.drawRoundRect(left, 0f, right, height.toFloat(),
                            dp(4).toFloat(), dp(4).toFloat(), paint)
                        left = right
                    }
                } else {
                    val stroke = dp(18).toFloat()
                    val radius = (min(width, height) - stroke) / 2f
                    if (radius <= 0f) return
                    val cx = width / 2f
                    val cy = height / 2f
                    val bounds = android.graphics.RectF(cx-radius, cy-radius, cx+radius, cy+radius)
                    paint.style = android.graphics.Paint.Style.STROKE
                    paint.strokeWidth = stroke
                    var angle = -90f
                    values.forEachIndexed { index, item ->
                        val sweep = item.second * 3.6f
                        paint.color = colors[index]
                        if (sweep > 0f) canvas.drawArc(bounds, angle, sweep, false, paint)
                        angle += sweep
                    }
                }
            }
        }
        chart.contentDescription = values.joinToString(" / ") { "${it.first}: ${it.second}%" }
        parent.addView(chart, LinearLayout.LayoutParams(-1, dp(if (segmented) 14 else 132)).apply {
            bottomMargin = dp(12)
        })
        values.forEachIndexed { index, item ->
            val legend = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    setColor(colors[index])
                    cornerRadius = dp(6).toFloat()
                }
            }
            legend.addView(dot, LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(8) })
            legend.addView(makeText(item.first + "  " + item.second + "%", 12, getColor(R.color.text_primary)))
            parent.addView(legend)
        }
    }

    private fun addNarrative(parent: LinearLayout, value: String, size: Int, color: Int) {
        if (value.isEmpty()) return
        val body = makeText(value, size, color).apply {
            setTextIsSelectable(true)
            setLineSpacing(dp(3).toFloat(), 1f)
            gravity = Gravity.START
        }
        parent.addView(body)
    }

    private fun startSiteAnalysis() {
        val currentWeb = web ?: return
        if (!loaded || started || refreshInProgress ||
            !ExternalUrlPolicy.isCheckerWebOrigin(currentWeb.url)) return
        cycle++
        analysisHandler.removeCallbacksAndMessages(null)
        val mark = cycle
        started = true
        refreshNeeded = false
        runButton.text = "分析を実行中…"
        runButton.visibility = View.VISIBLE
        runButton.isEnabled = false
        showNotice("サイト側の分析を実行しています…")
        // The site's analysis action must only be triggered by a user tap.
        val script = "(function(){" +
            "var a=Array.from(document.querySelectorAll('a.button,button')).find(function(e){" +
            "var t=(e.textContent||'').trim();return t==='分析'||t==='分析を開始';});" +
            "if(!a)return 'missing';" +
            "if(a.hasAttribute('disabled')||a.classList.contains('is-disabled'))return 'disabled';" +
            "a.click();return 'clicked';" +
            "})()"
        currentWeb.evaluateJavascript(script) { value ->
            if (isFinishing || isDestroyed || web !== currentWeb || mark != cycle) return@evaluateJavascript
            if (ExternalUrlPolicy.isCheckerWebOrigin(currentWeb.url) && value == "\"clicked\"") {
                // Read the DOM while the site processes its async analysis.
                for (delay in intArrayOf(1200, 3000, 5500, 9000, 13000,
                    18000, 23000, 30000, 37000, 45000)) {
                    analysisHandler.postDelayed({
                        if (web != null && started && mark == cycle) inspectPage()
                    }, delay.toLong())
                }
                analysisHandler.postDelayed({
                    if (web != null && started && mark == cycle) loadFreshPage()
                }, 27000L)
                analysisHandler.postDelayed({
                    if (started && mark == cycle && !isFinishing) {
                        started = false
                        refreshNeeded = true
                        showRefreshAvailable("分析結果がまだ反映されていません。更新して再確認できます。")
                    }
                }, 48000L)
            } else {
                started = false
                refreshNeeded = true
                showRefreshAvailable("サイト側の分析ボタンを実行できません。ページを更新して確認してください。")
            }
        }
    }

    private fun showRefreshAvailable(message: String) {
        showNotice(message)
        runButton.text = "分析結果を更新"
        runButton.visibility = View.VISIBLE
        runButton.isEnabled = true
    }

    private fun loadFreshPage() {
        lastHttpError = 0
        web?.loadUrl(url, mapOf(
            "Cache-Control" to "no-cache, no-store",
            "Pragma" to "no-cache"
        ))
    }

    private fun refreshSiteAnalysis() {
        val currentWeb = web ?: return
        if (started || refreshInProgress) return
        refreshNeeded = true
        refreshInProgress = true
        cycle++
        analysisHandler.removeCallbacksAndMessages(null)
        runButton.text = "分析結果を更新中…"
        runButton.visibility = View.VISIBLE
        runButton.isEnabled = false
        showNotice("サイトから最新の分析結果を取得しています…")
        val mark = cycle
        loadFreshPage()
        for (delay in intArrayOf(800, 2400, 4800, 8000, 13000)) {
            analysisHandler.postDelayed({
                if (web != null && refreshInProgress && mark == cycle) inspectPage()
            }, delay.toLong())
        }
        analysisHandler.postDelayed({
            if (web != null && refreshInProgress && mark == cycle && !isFinishing) {
                refreshInProgress = false
                showRefreshAvailable("分析結果をまだ確認できません。再度更新できます。")
            }
        }, 15000L)
    }

    override fun onResume() {
        super.onResume()
        if (!isFinishing && themeAtCreation != AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)) {
            recreate()
            return
        }
        // Returning from another screen can mean analysis completed server-side.
        if (loaded && refreshNeeded && !started && !refreshInProgress) {
            refreshSiteAnalysis()
        }
    }

    private fun openBrowser() {
        BrowserLauncher.open(this, url + "#wt")
    }

    override fun onDestroy() {
        cycle++
        analysisHandler.removeCallbacksAndMessages(null)
        parserWorker.shutdownNow()
        web?.let { view ->
            view.stopLoading()
            view.webViewClient = WebViewClient()
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        web = null
        super.onDestroy()
    }
}
