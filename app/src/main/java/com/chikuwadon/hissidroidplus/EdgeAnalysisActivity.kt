package com.chikuwadon.hissidroidplus

import androidx.core.view.isEmpty

import androidx.core.view.isVisible

import androidx.core.view.isGone

import android.annotation.SuppressLint
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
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
    private lateinit var noticeRow: LinearLayout
    private lateinit var loadingIndicator: WorkIndicator
    private lateinit var resultPage: ScrollView
    private lateinit var busyPage: ScrollView
    private var resultAnimator: ValueAnimator? = null
    private val frames = mutableListOf<(Float) -> Unit>()
    private var resumed = false
    private lateinit var runButton: TextView
    private var loaded = false
    private var checkingSite = false
    private var started = false
    private var refreshNeeded = false
    private var refreshInProgress = false
    private lateinit var analysisImages: AnalysisImageExport
    private val parserWorker = Executors.newSingleThreadExecutor()
    private val analysisHandler = Handler(Looper.getMainLooper())
    private var parsingPage = false
    private var cycle = 0
    private var lastHttpError = 0
    private var pendingScrollY: Int? = null
    private val distributionSelections = Bundle()

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppSettings.themeContext(base))
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).roundToInt()

    private fun availablePageWidth(): Int = minOf(
        resultPage.width.takeIf { it > 0 } ?: dp(resources.configuration.screenWidthDp), dp(760)
    )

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
        pendingScrollY = state?.getInt("analysis_scroll_y")
        state?.getBundle("analysis_selections")?.let { distributionSelections.putAll(it) }
        analysisImages = AnalysisImageExport(this)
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
            AppBar.title(this, "ビュアデモ分析", false),
            LinearLayout.LayoutParams(0, -1, 1f)
        )
        val overflow = AppBar.action(this, AppBar.Icon.MORE, "分析メニュー")
        toolbar.addView(overflow, LinearLayout.LayoutParams(dp(48), -1))
        overflow.setOnClickListener {
            ThemedMenu.showOverflow(this, overflow, arrayOf("サイトで開く", "画像出力")) { which ->
                if (which == 0) openBrowser() else exportAnalysis()
            }
        }

        notice = makeText("サイトの分析情報を確認しています…", 13,
            getColor(R.color.text_secondary))
        noticeRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }
        notice.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        noticeRow.addView(notice, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(noticeRow, LinearLayout.LayoutParams(-1, -2))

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
            when {
                !loaded -> checkSitePage()
                refreshNeeded -> refreshSiteAnalysis()
                else -> startSiteAnalysis()
            }
        }

        Expressive.press(runButton)
        loadingIndicator = WorkIndicator(this, large = true)
        busyPage = ScrollView(this).apply {
            isFillViewport = true
            visibility = View.GONE
            addView(loadingIndicator, -1, -2)
        }
        root.addView(busyPage, LinearLayout.LayoutParams(-1, 0, 1f))
        val scroll = ScrollView(this).apply { isFillViewport = false }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        entries = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(12), dp(16))
        }
        scroll.addView(entries, FrameLayout.LayoutParams(-1, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        scroll.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) {
                val target = minOf(r - l, dp(760))
                if (entries.layoutParams.width != target) entries.layoutParams = entries.layoutParams.apply { width = target }
            }
        }
        resultPage = scroll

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
                    showSiteError("サイトのHTTP応答: " + lastHttpError +
                        "。アクセス制限がある場合はブラウザで操作してください。")
                }
            }

            override fun onReceivedError(
                view: WebView, request: WebResourceRequest, error: WebResourceError
            ) {
                if (web === view && !isFinishing && !isDestroyed && request.isForMainFrame) {
                    showSiteError("サイトに接続できません。外部ブラウザで確認してください。")
                }
            }

            override fun onPageFinished(view: WebView, at: String) {
                if (web !== view || isFinishing || isDestroyed || !ExternalUrlPolicy.isCheckerWebOrigin(at) ||
                    !ExternalUrlPolicy.isCheckerWebOrigin(view.url)) return
                if (lastHttpError != 0) return
                inspectPage()
            }
        }
        root.addView(siteWeb, LinearLayout.LayoutParams(dp(1), dp(1)))
        siteWeb.alpha = 0.01f
        checkSitePage()
    }

    private fun checkSitePage() {
        val currentWeb = web ?: return
        cycle++
        val mark = cycle
        analysisHandler.removeCallbacksAndMessages(null)
        parsingPage = false
        loaded = false
        refreshNeeded = false
        checkingSite = true
        lastHttpError = 0
        runButton.visibility = View.GONE
        runButton.isEnabled = false
        entries.removeAllViews()
        showNotice("サイトの分析情報を確認しています…", busy = true)
        currentWeb.stopLoading()
        loadFreshPage()
        analysisHandler.postDelayed({
            if (web === currentWeb && mark == cycle && checkingSite && !isFinishing && !isDestroyed) {
                currentWeb.stopLoading()
                showInitialRetry("サイトの分析情報を取得できませんでした。再試行できます。")
            }
        }, 15000L)
    }

    private fun showInitialRetry(message: String) {
        checkingSite = false
        loaded = false
        cycle++
        parsingPage = false
        analysisHandler.removeCallbacksAndMessages(null)
        showNotice(message)
        runButton.text = "再試行"
        runButton.visibility = View.VISIBLE
        runButton.isEnabled = true
    }

    /** Status is visible only while checking, waiting or reporting errors. */
    private fun showNotice(value: String, busy: Boolean = false) {
        noticeRow.visibility = if (busy) View.GONE else View.VISIBLE
        notice.text = value
        busyPage.visibility = if (busy) View.VISIBLE else View.GONE
        resultPage.visibility = if (busy) View.GONE else View.VISIBLE
        loadingIndicator.show(busy, value)
    }

    private fun hideNotice() {
        loadingIndicator.show(false)
        busyPage.visibility = View.GONE
        resultPage.visibility = View.VISIBLE
        noticeRow.visibility = View.GONE
    }

    private fun inspectPage() {
        val currentWeb = web ?: return
        if (isFinishing || isDestroyed || parsingPage ||
            (!checkingSite && !loaded && !refreshInProgress && !started) ||
            !ExternalUrlPolicy.isCheckerWebOrigin(currentWeb.url)) return
        parsingPage = true
        val requestedCycle = cycle
        currentWeb.evaluateJavascript(
            "(function(){var h=document.documentElement.outerHTML;return h.length<=4194304?h:null;})()"
        ) { json ->
            if (isFinishing || isDestroyed || web !== currentWeb || requestedCycle != cycle ||
                !ExternalUrlPolicy.isCheckerWebOrigin(currentWeb.url)) return@evaluateJavascript
            if (json == null || json == "null" || json.length > 12 * 1024 * 1024) {
                parsingPage = false
                if (checkingSite) showInitialRetry("分析情報を読み取れません。再試行できます。")
                return@evaluateJavascript
            }
            try {
                parserWorker.execute {
                    try {
                        val html = JSONArray("[" + json + "]").getString(0)
                        val analysis = EdgeAnalysis.parse(html)
                        runOnUiThread {
                            if (isFinishing || isDestroyed || requestedCycle != cycle) {
                                return@runOnUiThread
                            }
                            parsingPage = false
                            if (web !== currentWeb || !ExternalUrlPolicy.isCheckerWebOrigin(currentWeb.url)) {
                                return@runOnUiThread
                            }
                            if (checkingSite) {
                                checkingSite = false
                                loaded = true
                                analysisHandler.removeCallbacksAndMessages(null)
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
                                hideNotice()
                                entries.removeAllViews()
                                renderResults(analysis.sections)
                                pendingScrollY?.let { position ->
                                    resultPage.post {
                                        if (!isFinishing && !isDestroyed && pendingScrollY == position) {
                                            resultPage.scrollTo(0, position)
                                            pendingScrollY = null
                                        }
                                    }
                                }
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
                                        showInitialRetry(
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
                            if (requestedCycle != cycle) return@runOnUiThread
                            parsingPage = false
                            if (!isFinishing && !isDestroyed && web === currentWeb &&
                                !started && !refreshInProgress) {
                                showInitialRetry("分析情報を読み取れません。再試行できます。")
                            }
                        }
                    }
                }
            } catch (_: RejectedExecutionException) {
                parsingPage = false
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::resultPage.isInitialized) {
            outState.putInt("analysis_scroll_y", pendingScrollY ?: resultPage.scrollY)
        }
        outState.putBundle("analysis_selections", Bundle(distributionSelections))
        super.onSaveInstanceState(outState)
    }

    private fun renderResults(sections: List<EdgeAnalysis.Section>) {
        resultAnimator?.end()
        frames.clear()
        for (section in sections) section.rankings.forEach(::renderRanking)
        var trend: LinearLayout? = null
        for (section in sections) {
            val join = trend?.takeIf { section.title.contains("反応") }
            trend = renderSection(section, join)
        }
        if (resumed && ValueAnimator.areAnimatorsEnabled()) {
            for (i in 0 until min(6, entries.childCount)) Expressive.enter(entries.getChildAt(i), 32L * i)
            if (frames.isEmpty()) return
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 850L
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener { animator ->
                    val progress = animator.animatedFraction
                    frames.forEach { it(progress) }
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        frames.clear()
                        resultAnimator = null
                    }
                })
                resultAnimator = this
                start()
            }
        } else {
            frames.clear()
        }
    }

    private fun counted(view: TextView, value: String): TextView {
        val target = value.removeSuffix("%").replace(",", "").toIntOrNull() ?: return view
        val suffix = if (value.endsWith("%")) "%" else ""
        view.contentDescription = value
        view.minWidth = kotlin.math.ceil(view.paint.measureText(value)).toInt()
        view.gravity = Gravity.CENTER
        var previous = -1
        frames.add { progress ->
            val current = (target * progress).roundToInt()
            if (current != previous || progress == 1f) {
                view.text = if (progress == 1f) value else current.toString() + suffix
                previous = current
            }
        }
        return view
    }

    private fun renderRanking(rank: EdgeAnalysis.Ranking) {
        val panel = newPanel()
        panel.addView(heading(rank.label))
        val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        panel.addView(line)
        val score = counted(numberText(rank.position, 26), rank.position)
        val total = makeText(" / " + rank.total, 15, getColor(R.color.text_secondary))
        val detail = numberText(rank.detail, 15)
        val needed = listOf(score, total, detail).sumOf { it.paint.measureText(it.text.toString()).toDouble() }
        val fits = needed + dp(64) <= availablePageWidth()
        line.addView(score, LinearLayout.LayoutParams(-2, -2))
        line.addView(total, LinearLayout.LayoutParams(0, -2, 1f))
        if (rank.detail.isNotBlank()) {
            if (fits) line.addView(detail, LinearLayout.LayoutParams(-2, -2))
            else panel.addView(detail)
        }
        EdgeAnalysisPresentation.topPercent(rank.detail)?.let { percent ->
            val track = LinearLayout(this).apply {
                background = roundedColor(ThemeColors.color(context, R.color.panel_pressed), 3)
                weightSum = 100f
            }
            panel.addView(track, LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(6) })
            if (percent > 0f) track.addView(View(this).apply {
                background = roundedColor(getColor(R.color.accent), 3)
                pivotX = 0f
                frames.add { fraction -> scaleX = fraction }
            }, LinearLayout.LayoutParams(0, -1, percent))
        }
    }

    private fun newPanel(): LinearLayout {
        val panel = AnalysisUi.panel(this)
        entries.addView(panel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        return panel
    }

    private fun heading(title: String) = AnalysisUi.heading(this, title)

    private fun renderSection(section: EdgeAnalysis.Section, join: LinearLayout?): LinearLayout? {
        val items = EdgeAnalysisPresentation.items(section.body)
        val plain = section.explanations.isEmpty() && section.topics.isEmpty() && section.notes.isBlank()
        if (plain && items.isEmpty() && section.rankings.any { it.label == section.title }) return null
        var panel = join ?: newPanel()
        if (join != null) addDivider(panel)
        val title = heading(section.title)
        if (plain && EdgeAnalysisPresentation.compactPickup(section.title, section.body)) {
            val empty = makeText(section.body.trim(), 13, getColor(R.color.text_secondary))
            val needed = title.paint.measureText(section.title) + empty.paint.measureText(section.body.trim())
            if (needed + dp(60) <= availablePageWidth()) {
                val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
                title.setPadding(0, 0, 0, 0)
                line.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
                line.addView(empty, LinearLayout.LayoutParams(-2, -2))
                panel.addView(line)
                return null
            }
        }
        panel.addView(title)
        val split = EdgeAnalysisPresentation.splitTrend(section.title, items)
        val shownExplanations = mutableSetOf<String>()
        var first = true
        fun separate() {
            if (!first) addDivider(panel)
            first = false
        }
        fun explanation(parent: LinearLayout, name: String) {
            section.explanations[name]?.takeIf { it.isNotEmpty() }?.let {
                shownExplanations.add(name)
                addNarrative(parent, it, 12, getColor(R.color.text_secondary))
            }
        }
        for (item in items) {
            if (split && item === items.last()) {
                panel = newPanel()
                panel.addView(heading("投稿傾向"))
                first = true
            }
            separate()
            when (item) {
                is EdgeAnalysisPresentation.Narrative ->
                    addNarrative(panel, item.text, 13, getColor(R.color.text_primary))
                is EdgeAnalysisPresentation.Metric -> {
                    val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
                    panel.addView(row)
                    val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    row.addView(column, LinearLayout.LayoutParams(0, -2, 1f))
                    column.addView(makeText(item.label, 13, getColor(R.color.text_primary)))
                    explanation(column, item.label)
                    row.addView(numberText(item.value, if (item.numericPercent == null) 22 else 16).apply {
                        if (item.numericPercent == null) {
                            gravity = Gravity.CENTER
                            frames.add { fraction ->
                                val size = 1f + .10f * kotlin.math.sin(fraction * Math.PI).toFloat()
                                scaleX = size
                                scaleY = size
                            }
                            minWidth = dp(38)
                            minHeight = dp(38)
                            setPadding(dp(5), 0, dp(5), 0)
                            background = roundedColor(ThemeColors.color(context, R.color.button_surface), 12)
                        }
                    }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
                    item.numericPercent?.takeIf { it in 0.0..100.0 }?.let { percent ->
                        val track = LinearLayout(this).apply {
                            background = roundedColor(ThemeColors.color(this@EdgeAnalysisActivity, R.color.panel_pressed), 3)
                            weightSum = 100f
                        }
                        panel.addView(track, LinearLayout.LayoutParams(-1, dp(5)).apply { topMargin = dp(4) })
                        if (percent > 0) track.addView(View(this).apply {
                            background = roundedColor(getColor(R.color.accent), 3)
                        }, LinearLayout.LayoutParams(0, -1, percent.toFloat()))
                    }
                }
                is EdgeAnalysisPresentation.Distribution -> {
                    addDistribution(panel, item.metrics, section.title.contains("反応"), section.title) { parent, name ->
                        explanation(parent, name)
                    }
                }
            }
        }
        for (topic in section.topics) {
            separate()
            panel.addView(makeText(topic.label, 14, getColor(R.color.accent)).apply {
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            })
            addNarrative(panel, topic.description, 13, getColor(R.color.text_primary))
        }
        for ((name, explanation) in section.explanations) {
            if (name !in shownExplanations) {
                separate()
                addNarrative(panel, name, 13, getColor(R.color.accent))
                addNarrative(panel, explanation, 12, getColor(R.color.text_secondary))
            }
        }
        if (section.notes.isNotBlank()) {
            separate()
            addNarrative(panel, section.notes, 12, getColor(R.color.text_secondary))
        }
        return panel.takeIf { split || section.title == "投稿傾向" }
    }

    private fun roundedColor(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun numberText(value: String, size: Int) =
        makeText(value, size, getColor(R.color.accent)).apply {
            fontFeatureSettings = "tnum"
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }

    private fun addDivider(parent: LinearLayout) {
        parent.addView(View(this).apply {
            setBackgroundColor(ThemeColors.color(this@EdgeAnalysisActivity, R.color.divider))
        }, LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(5)
            bottomMargin = dp(5)
        })
    }

    private fun addDistribution(
        parent: LinearLayout,
        values: List<EdgeAnalysisPresentation.Metric>,
        segmented: Boolean,
        sectionTitle: String,
        explanation: (LinearLayout, String) -> Unit
    ) {
        val semanticSlots = intArrayOf(0, 1, 4, 5, 2, 3, 6)
        val colors = DistributionPalette.slots(values.map { it.label }).map { AnalysisChart.palette(this, semanticSlots[it]) }
        fun amount(index: Int, size: Int): TextView {
            val value = values[index].value
            return counted(numberText(value, size), value).apply { setTextColor(colors[index]) }
        }
        val sweeps = EdgeAnalysisPresentation.distributionSweeps(values)
        val selectionKey = sectionTitle + "\u001f" + values.map { it.label }.sorted().joinToString("\u001f")
        var selected: Int? = null
        var emphasis = 1f
        val legends = mutableMapOf<Int, View>()
        var centerUpdate: ((Int?) -> Unit)? = null
        val chart = object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val bounds = RectF()
            var fraction = 1f
            var selectionAnimator: ValueAnimator? = null
            override fun onDetachedFromWindow() {
                selectionAnimator?.cancel()
                emphasis = 1f
                super.onDetachedFromWindow()
            }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                if (segmented) {
                    var left = 0f
                    paint.style = Paint.Style.FILL
                    values.forEachIndexed { index, _ ->
                        val right = left + width * fraction * sweeps[index] / 360f
                        paint.color = colors[index]
                        paint.alpha = if (selected == null || selected == index) 255 else 120
                        if (right > left) {
                            val gap = if (right >= width - .01f) 0f else min(dp(3).toFloat(), (right - left) / 3f)
                            val half = dp(6).toFloat() + if (selected == index) dp(4) * emphasis.coerceIn(0f, 1.15f) else 0f
                            canvas.drawRoundRect(left, height / 2f - half, right - gap, height / 2f + half,
                                dp(4).toFloat(), dp(4).toFloat(), paint)
                        }
                        left = right
                    }
                } else {
                    AnalysisRing.draw(canvas, paint, bounds, width, height, dp(21).toFloat(),
                        sweeps, colors, fraction, selected, emphasis)
                }
            }
        }
        fun legendDescription(index: Int, active: Boolean): String =
            values[index].let { "${it.label}、${it.value}" } + if (active) "、選択中" else ""
        fun select(index: Int?) {
            if (index != null && (values[index].numericPercent ?: 0.0) <= 0) return
            selected = if (selected == index) null else index
            selected?.let { distributionSelections.putString(selectionKey, values[it].label) }
                ?: distributionSelections.remove(selectionKey)
            legends.forEach { (i, view) ->
                view.isSelected = selected == i
                view.contentDescription = legendDescription(i, selected == i)
                view.alpha = if (selected == null || selected == i) 1f else .63f
            }
            centerUpdate?.invoke(selected)
            chart.selectionAnimator?.cancel()
            chart.selectionAnimator = AnalysisSelectionMotion.start(this, selected != null) {
                emphasis = it
                chart.invalidate()
            }
            chart.invalidate()
        }
        fun restoreSelection() {
            val label = distributionSelections.getString(selectionKey) ?: return
            val index = values.indexOfFirst { it.label == label && (it.numericPercent ?: 0.0) > 0.0 }
            if (index >= 0) select(index) else distributionSelections.remove(selectionKey)
        }
        var hit: Int? = null
        chart.setOnTouchListener { _, event ->
            if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN || event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) hit = null
            if (event.actionMasked == android.view.MotionEvent.ACTION_UP) {
                val x = event.x - chart.width / 2f
                val y = event.y - chart.height / 2f
                val radius = kotlin.math.sqrt(x*x+y*y)
                val fraction = chart.fraction.coerceIn(0f, 1f)
                val angle = if (segmented) event.x / (chart.width.coerceAtLeast(1) * fraction.coerceAtLeast(.0001f)) * 360f else
                    ((Math.toDegrees(kotlin.math.atan2(y.toDouble(), x.toDouble())) + 450.0) % 360.0).toFloat()
                val stroke = dp(21).toFloat()
                val ringRadius = AnalysisRing.radius(chart.width, chart.height, stroke)
                var start = 0f
                hit = sweeps.indices.firstOrNull { i ->
                    val sweep = sweeps[i]
                    val end = start + sweep
                    val extra = if (selected == i) emphasis.coerceIn(0f, 1.15f) else 0f
                    val inside = if (segmented) {
                        val half = dp(6) + dp(4) * extra
                        val right = chart.width * fraction * end / 360f
                        val left = chart.width * fraction * start / 360f
                        val gap = if (right >= chart.width - .01f) 0f else min(dp(3).toFloat(), (right - left) / 3f)
                        kotlin.math.abs(y) <= half && event.x >= left && event.x < right - gap
                    } else {
                        val r = AnalysisRing.selectedRadius(ringRadius, stroke, extra)
                        val half = AnalysisRing.selectedStroke(stroke, extra) / 2f
                        val gap = DistributionPalette.gap(sweep)
                        radius in (r - half)..(r + half) && angle >= start + gap / 2f &&
                            angle < min(end - gap / 2f, fraction * 360f)
                    }
                    start = end
                    fraction > 0f && sweep > 0f && inside
                }
            }
            false
        }
        chart.setOnClickListener { hit?.let { select(it) }; hit = null }
        fun bindLegend(index: Int, view: View) {
            legends[index] = view
            view.contentDescription = legendDescription(index, false)
            view.minimumHeight = dp(if (segmented || resources.configuration.fontScale > 1.25f) 48 else 28)
            if ((values[index].numericPercent ?: 0.0) > 0) {
                view.isFocusable = true
                view.setOnClickListener { select(index) }
            }
        }
        // The textual legend carries every value, including zero.
        frames.add { chart.fraction = it; chart.invalidate() }
        chart.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        val compactLabels = values.size <= 6 && values.all { it.label.length <= 12 } &&
            resources.configuration.fontScale <= 1.25f
        val horizontal = !segmented && compactLabels && resources.configuration.screenWidthDp >= 360
        val group = LinearLayout(this).apply {
            orientation = if (horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        parent.addView(group, LinearLayout.LayoutParams(-1, -2))
        if (segmented) {
            group.addView(chart, LinearLayout.LayoutParams(-1, dp(24)).apply { bottomMargin = dp(5) })
        } else {
            val ring = FrameLayout(this)
            val ringSize = 144
            val ringParams = LinearLayout.LayoutParams(dp(ringSize), dp(ringSize)).apply {
                if (horizontal) marginEnd = dp(16) else gravity = Gravity.CENTER_HORIZONTAL
            }
            group.addView(ring, ringParams)
            ring.addView(chart, FrameLayout.LayoutParams(-1, -1))
            val leading = values.maxByOrNull { it.numericPercent ?: 0.0 }
            if (leading != null && resources.configuration.fontScale <= 1.25f) {
                val center = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                }
                val name = makeText(leading.label, 11, getColor(R.color.text_secondary))
                name.maxLines = 1
                name.ellipsize = android.text.TextUtils.TruncateAt.END
                center.addView(name, dp(ringSize / 2), -2)
                name.gravity = Gravity.CENTER
                val centerAmount = numberText(leading.value, 18).apply { setTextColor(colors[values.indexOf(leading)]) }
                center.addView(centerAmount, -2, -2)
                centerUpdate = { index ->
                    val i = index ?: values.indexOf(leading)
                    name.text = values[i].label
                    centerAmount.text = values[i].value
                    centerAmount.setTextColor(colors[i])
                }
                ring.addView(center, FrameLayout.LayoutParams(-1, -1))
            }
        }
        if (segmented && values.size in 2..3 && resources.configuration.fontScale <= 1.3f &&
            availablePageWidth() >= dp(320) && values.all { it.label.length <= 5 }) {
            val columns = LinearLayout(this)
            group.addView(columns, LinearLayout.LayoutParams(-1, -2))
            values.forEachIndexed { index, item ->
                val column = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                columns.addView(column, LinearLayout.LayoutParams(0, -2, 1f))
                column.addView(amount(index, 18), -2, -2)
                val key = makeText(item.label, 12, getColor(R.color.text_primary))
                val dot = roundedColor(colors[index], 4)
                dot.setBounds(0, 0, dp(8), dp(8))
                key.setCompoundDrawablesRelative(dot, null, null, null)
                key.compoundDrawablePadding = dp(4)
                column.addView(key, -2, -2)
                bindLegend(index, column)
                explanation(column, item.label)
            }
            restoreSelection()
            return
        }
        val legendColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        group.addView(legendColumn, if (horizontal) LinearLayout.LayoutParams(dp(136), -2)
            else LinearLayout.LayoutParams(-1, -2))
        values.forEachIndexed { index, item ->
            val legend = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(2), 0, dp(2))
            }
            legend.addView(View(this).apply {
                background = roundedColor(colors[index], 5)
            }, LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(6) })
            legend.addView(makeText(item.label, 13, getColor(R.color.text_primary)),
                LinearLayout.LayoutParams(0, -2, 1f))
            legend.addView(amount(index, 13).apply { setPadding(dp(6), 0, 0, 0) })
            bindLegend(index, legend)
            legendColumn.addView(legend, LinearLayout.LayoutParams(-1, -2))
            explanation(legendColumn, item.label)
        }
        restoreSelection()
        if (!segmented && compactLabels) {
            val ring = group.getChildAt(0)
            fun adapt(width: Int) {
                if (width <= 0) return
                val sideBySide = width >= dp(288)
                val size = if (sideBySide) (width - dp(152)).coerceIn(dp(136), dp(152)) else min(width, dp(144))
                val orientation = if (sideBySide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
                val rp = ring.layoutParams as LinearLayout.LayoutParams
                val lp = legendColumn.layoutParams as LinearLayout.LayoutParams
                val legendWidth = if (sideBySide) dp(136) else -1
                val margin = if (sideBySide) dp(16) else 0
                if (group.orientation == orientation && rp.width == size && rp.height == size && rp.marginEnd == margin && lp.width == legendWidth) return
                group.orientation = orientation
                rp.width = size; rp.height = size; rp.marginEnd = margin
                rp.gravity = Gravity.CENTER
                ring.layoutParams = rp
                lp.width = legendWidth
                legendColumn.layoutParams = lp
            }
            group.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
                if (right - left != oldRight - oldLeft) adapt(right - left)
            }
        }
    }

    private fun addNarrative(parent: LinearLayout, value: String, size: Int, color: Int) {
        if (value.isEmpty()) return
        val body = makeText(value, size, color).apply {
            setTextIsSelectable(true)
            setLineSpacing(dp(1).toFloat(), 1f)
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
        runButton.visibility = View.GONE
        runButton.isEnabled = false
        showNotice("サイト側の分析を実行しています…", busy = true)
        analysisHandler.postDelayed({
            if (started && mark == cycle && !isFinishing) {
                started = false
                refreshNeeded = true
                showRefreshAvailable("分析結果がまだ反映されていません。更新して再確認できます。")
            }
        }, 48000L)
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
            if (!started) return@evaluateJavascript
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
            } else {
                started = false
                refreshNeeded = true
                showRefreshAvailable("サイト側の分析ボタンを実行できません。ページを更新して確認してください。")
            }
        }
    }

    private fun showSiteError(message: String) {
        if (started || refreshInProgress) {
            started = false
            refreshInProgress = false
            refreshNeeded = true
            cycle++
            analysisHandler.removeCallbacksAndMessages(null)
            parsingPage = false
            showRefreshAvailable(message)
        } else {
            showInitialRetry(message)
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
        runButton.visibility = View.GONE
        runButton.isEnabled = false
        showNotice("サイトから最新の分析結果を取得しています…", busy = true)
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
        resumed = true
        if (!isFinishing && themeAtCreation != AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)) {
            recreate()
            return
        }
        // Returning from another screen can mean analysis completed server-side.
        if (loaded && refreshNeeded && !started && !refreshInProgress) {
            refreshSiteAnalysis()
        }
    }

    private fun exportAnalysis() {
            if (!noticeRow.isGone || !resultPage.isVisible ||
                entries.isEmpty() || started || refreshInProgress || parsingPage) {
                android.widget.Toast.makeText(this, "分析結果の表示後に出力できます", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                resultAnimator?.end()
                for (i in 0 until entries.childCount) entries.getChildAt(i).clearAnimation()
                val generation = cycle
                analysisImages.start(entries, { cycle == generation && !started && !refreshInProgress &&
                    noticeRow.isGone && resultPage.isVisible }, sensitive = true)
            }
    }

    private fun openBrowser() {
        BrowserLauncher.open(this, url + "#wt")
    }

    override fun onPause() {
        resumed = false
        if (::entries.isInitialized) {
            for (i in 0 until entries.childCount) entries.getChildAt(i).clearAnimation()
        }
        resultAnimator?.end()
        super.onPause()
    }

    override fun onDestroy() {
        if (::analysisImages.isInitialized) analysisImages.close()
        resultAnimator?.end()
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


