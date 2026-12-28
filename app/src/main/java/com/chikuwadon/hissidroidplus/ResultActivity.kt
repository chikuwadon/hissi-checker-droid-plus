package com.chikuwadon.hissidroidplus

import androidx.core.net.toUri

import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.view.isVisible
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.net.URI
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.regex.Pattern
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import org.json.JSONArray
import androidx.lifecycle.ViewModelProvider

/** Native 5ch/Edge result reader, with validated WebView fallback for Edge. */
class ResultActivity : CheckerActivity() {
    companion object {
        const val EXTRA_CONNECTED_ORIGIN = "connected_origin"
        const val EXTRA_RETURN_DESTINATION = "return_destination"
        const val EXTRA_VERIFY_EDGE_SEARCH_DATE = "verify_edge_search_date"
        internal const val EXTRA_EDGE_TRANSFER = "edge_result_transfer"

        /** Preserve an active text-selection controller when a row is recycled. */
        private fun bindResultText(target: TextView, content: CharSequence, reused: Boolean) {
            if (reused || !TextUtils.equals(target.text, content)) {
                target.text = content
                (target as SelectableResultTextView).refreshSelectionAfterRebind()
            }
        }
    }

    private val screenState by lazy { ViewModelProvider(this)[ResultScreenState::class.java] }
    private var themeAtCreation: String? = null
    private val repository = ResultRepository()
    private val worker = Executors.newSingleThreadExecutor()
    private var query: CheckerQuery? = null
    private var inboundEdgeSearch = false
    private var result = CheckerResult()
    private var threadRows: List<PostIndex.ThreadRow> = emptyList()
    private var pageAppender: ResultRepository.PageAppender? = null
    private var incrementalIndex = PostIndex.IncrementalDisplayIndex()
    private var postKeys: List<String> = emptyList()
    private var chartDated: Int? = null
    private var nameCounts: Map<String, Int> = emptyMap()
    private val headerCache = android.util.LruCache<CheckerResult.Post, String>(128)
    private val countLabelCache = BoundedLruMap<Pair<String, Int>, CharSequence>(128)
    private val leadingPostNumber = Pattern.compile("^\\d+")
    private lateinit var analysisImages: AnalysisImageExport
    private val keywordWorker = Executors.newSingleThreadExecutor()
    private var keywordTask: java.util.concurrent.Future<*>? = null
    private var keywordGeneration = 0
    private var criteria = PostKeywordFilter.Criteria()
    private var displayedCriteria = PostKeywordFilter.Criteria()
    private var restoreCriteria: PostKeywordFilter.Criteria? = null
    private var keywordHits: List<PostKeywordFilter.Hit>? = null
    private var keywordPosition = 0
    private var keywordOffset = 0
    private var currentHit = 0
    private var keywordExpanded = false
    private lateinit var keywordInput: android.widget.EditText
    private lateinit var keywordLabel: TextView
    private lateinit var keywordPrevious: TextView
    private lateinit var keywordNext: TextView
    private lateinit var analysisPanel: LinearLayout
    private var analysisTask: java.util.concurrent.Future<*>? = null
    private var analysisGeneration = 0
    private var analysisFiltered = false
    private var analysisCategory = 0
    private var analysisExport: (() -> Unit)? = null
    private var previousListTab = 0
    private var activeDashboard: AnalysisDashboard? = null
    private data class AnalysisReturn(val owner: CheckerResult, val acquired: Int, val dashboard: AnalysisDashboard,
        val criteria: PostKeywordFilter.Criteria, val hits: List<PostKeywordFilter.Hit>?,
        val filtered: Boolean, val expanded: Boolean, val hit: Int, val export: (() -> Unit)?,
        val position: Int, val offset: Int)
    private var analysisReturn: AnalysisReturn? = null

    private fun rememberAnalysisReturn() {
        val dashboard = activeDashboard ?: return
        dashboard.rememberViewport()
        analysisReturn = AnalysisReturn(result, result.posts.size, dashboard, displayedCriteria, keywordHits,
            analysisFiltered, keywordExpanded, currentHit, analysisExport, positions[0], offsets[0])
    }

    private fun restoreAnalysisReturn(): Boolean {
        val saved = analysisReturn ?: return false
        analysisReturn = null
        if (saved.owner !== result || saved.acquired != result.posts.size || loading || paging) return false
        keywordTask?.cancel(true)
        keywordGeneration++
        criteria = saved.criteria
        displayedCriteria = saved.criteria
        keywordHits = saved.hits
        keywordExpanded = saved.expanded
        currentHit = saved.hit
        analysisFiltered = saved.filtered
        positions[0] = saved.position
        offsets[0] = saved.offset
        if (keywordInput.text.toString() != criteria.text) keywordInput.setText(criteria.text)
        val header = findViewById<View>(R.id.result_header)
        (header.parent as? ViewGroup)?.removeView(header)
        saved.dashboard.restoreHeader(header)
        activeDashboard = saved.dashboard
        analysisExport = saved.export
        // The status row belongs to the relocated header, not the Activity while detached.
        header.findViewById<View>(R.id.result_status_row).visibility = View.GONE
        (saved.dashboard.root.parent as? ViewGroup)?.removeView(saved.dashboard.root)
        analysisPanel.removeAllViews()
        analysisPanel.addView(saved.dashboard.root, LinearLayout.LayoutParams(-1, -1))
        saved.dashboard.restoreViewport()
        updateFilteredCount()
        return true
    }
    private fun sourcePostIndex(index: Int): Int =
        keywordHits?.getOrNull(index)?.sourceIndex ?: if (keywordHits == null) index else -1

    private var tab = 0
    private val positions = IntArray(3)
    private val offsets = IntArray(3)
    private lateinit var status: TextView
    private lateinit var list: ListView
    private val adapter = RowAdapter()
    private var workMotion: WorkIndicator? = null
    private var loading = true
        set(value) {
            field = value
            workMotion?.show(value || paging)
            if (!value && !paging && tab == 3 && ::analysisPanel.isInitialized && analysisPanel.isVisible)
                analysisPanel.post { if (tab == 3 && !loading && !paging) openLocalAnalysis() }
        }
    private var paging = false
        set(value) {
            field = value
            workMotion?.show(loading || value)
            if (!value && !loading && tab == 3 && ::analysisPanel.isInitialized && analysisPanel.isVisible)
                analysisPanel.post { if (tab == 3 && !loading && !paging) openLocalAnalysis() }
        }
    private var noMorePages = false
    private var nextPage = 1
    private var fallbackAttempted = false
    private var edgeDiagnostic = "未取得"
    private var fallbackView: WebView? = null
    private val fallbackHandler = Handler(Looper.getMainLooper())
    private lateinit var swipeContainer: SwipeTabContainer
    private var previewOverlay: ImageView? = null
    private var previewBitmap: Bitmap? = null
    private var previewFrom = -1
    private var previewTo = -1
    private var previewCompletion = true
    private var previewGeneration = 0
    private var rowActionPending = false

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppSettings.themeContext(base))
    }

    private fun verifyEdgeSearchDate(): Boolean =
        query?.site == CheckerQuery.Site.EDGE &&
            (inboundEdgeSearch ||
                intent.getBooleanExtra(EXTRA_VERIFY_EDGE_SEARCH_DATE, false))

    private fun showWrongDay() {
        loading = false
        showMessage("指定日の投稿なし",
            "このIDについて、選択した日付に一致する投稿は確認できませんでした。別の日付の投稿は表示しません。",
            "戻る", { exitResults() }, null, null)
    }

    // ListView owns accessibility clicks; a separate listener handles swipes.
    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        analysisImages = AnalysisImageExport(this)
        if (redirectNonCheckerWebLink()) return
        if (state == null && routeStandaloneLinkToOwnTask()) return
        setContentView(R.layout.activity_results)
        AppSettings.configureBars(this)
        themeAtCreation = AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)
        findViewById<View>(R.id.stat_summary).setOnClickListener {
            val chart = findViewById<View>(R.id.hourly_chart)
            val expanding = chart.visibility != View.VISIBLE
            chart.visibility = if (expanding) View.VISIBLE else View.GONE
            AppSettings.prefs(this).edit { putBoolean("show_hourly_chart", expanding) }
            updateStats()
        }
        HttpTransport.setUserAgent(WebSettings.getDefaultUserAgent(this))
        HttpTransport.enableWebViewCookies()
        applySystemInsets()
        analysisPanel = findViewById(R.id.analysis_panel)
        setupKeywordPanel()
        status = findViewById(R.id.status)
        workMotion = WorkIndicator(this).also {
            findViewById<android.widget.LinearLayout>(R.id.result_root).addView(it, 1,
                android.widget.LinearLayout.LayoutParams(-1, -2))
            it.show(loading)
        }
        list = findViewById(R.id.items)
        swipeContainer = findViewById(R.id.swipe_container)
        list.adapter = adapter
        swipeContainer.callback = object : SwipeTabContainer.Callback {
            override fun onStart(dx: Float) {
                clearTabPreview(previewCompletion)
                val next = tab + if (dx < 0f) 1 else -1
                if (AppSettings.tabAnimations(this@ResultActivity) && next in 0..2) {
                    beginTabPreview(next)
                }
            }

            override fun onDrag(dx: Float) = dragTabPreview(dx)

            override fun onRelease(dx: Float, dy: Float, velocityX: Float) {
                val previous = if (previewFrom >= 0) previewFrom else tab
                val target = TabSwipePolicy.destination(
                    previous, 4, dx, dy, velocityX,
                    dp(42).toFloat(), dp(15).toFloat(), dp(480).toFloat()
                )
                if (previewFrom >= 0) {
                    finishTabPreview(target == previewTo)
                } else if (target != tab) {
                    if (target == 3) analysisCategory = 0
                    selectTab(target)
                } else {
                    settleEdgeSwipe()
                }
            }

            override fun onCancel() {
                if (previewFrom >= 0) finishTabPreview(false)
                else settleEdgeSwipe()
            }
        }
        findViewById<View>(R.id.tab_posts).setOnClickListener {
            TouchFeedback.pulse(it)
            selectTab(0)
        }
        findViewById<View>(R.id.tab_threads).setOnClickListener {
            TouchFeedback.pulse(it)
            selectTab(1)
        }
        findViewById<View>(R.id.tab_names).setOnClickListener {
            TouchFeedback.pulse(it)
            selectTab(2)
        }
        findViewById<View>(R.id.tab_analysis).setOnClickListener {
            TouchFeedback.pulse(it)
            selectTab(3)
        }
        // Foreground ripples preserve the selected tab's underline and background.
        intArrayOf(
            R.id.tab_posts, R.id.tab_threads, R.id.tab_names,
            R.id.toolbar_more, R.id.stat_summary, R.id.tab_analysis, R.id.toolbar_search
        ).forEach { TouchFeedback.foreground(findViewById(it)) }
        AppBar.setIcon(this, findViewById<ImageButton>(R.id.toolbar_more), AppBar.Icon.MORE, false)
        findViewById<View>(R.id.toolbar_more).setOnClickListener { anchor ->
            val edge = query?.site == CheckerQuery.Site.EDGE
            val actions = ResultMenuAction.forSite(edge).filter { it != ResultMenuAction.ANALYSIS }
            val alternate = alternateQuery() != null
            val export = if (tab == 3) analysisExport else null
            val labels = actions.map { it.label } +
                (if (alternate) listOf("別サービスで再検索") else emptyList()) +
                (if (export != null) listOf("分析画像を出力") else emptyList())
            ThemedMenu.showOverflow(this, anchor, labels.toTypedArray()) { which ->
                if (which == actions.size && alternate) {
                    searchAlternateService()
                    return@showOverflow
                }
                if (which == actions.size + (if (alternate) 1 else 0)) {
                    export?.invoke()
                    return@showOverflow
                }
                when (actions.getOrNull(which)) {
                    ResultMenuAction.ANALYSIS -> openEdgeAnalysis()
                    ResultMenuAction.BROWSER -> openExternalBrowser(resultUrl())
                    ResultMenuAction.COPY_URL -> copyResultUrl()
                    ResultMenuAction.COPY_ID -> copySearchedId()
                    ResultMenuAction.COPY_THREADS -> copyWrittenThreads()
                    ResultMenuAction.COPY_POSTS -> copyAllVisible()
                    null -> Unit
                }
            }
        }
        restoreNavigationState(state)
        updateKeywordPanel()
        refreshTabLabels()
        list.setOnItemClickListener { _, _, index, _ -> showEntryAfterRipple(index) }
        list.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView, state: Int) = Unit

            override fun onScroll(
                view: AbsListView, firstVisibleItem: Int,
                visibleItemCount: Int, totalItemCount: Int
            ) {
                if (tab == 0 && totalItemCount > 0 &&
                    firstVisibleItem + visibleItemCount >= totalItemCount - 2
                ) loadNextPage()
            }
        })
        val restoreSaved = MainNavigation.consumeRestoreToken(intent.getStringExtra(MainNavigation.EXTRA_RESTORE_RESULT)) ||
            (state != null && intent.hasExtra(MainNavigation.EXTRA_RESTORE_RESULT) && intent.action == null)
        if (restoreSaved) {
            MainNavigation.registerResult(this)
            registerBackAction { backFromResult() }
            MainNavigation.attach(this, findViewById(R.id.result_root), MainNavigation.Destination.RESULT)
            status.text = "検索結果を復元中…"
            val retained = screenState.snapshot
            if (retained != null) {
                showSavedResult(retained)
                return
            }
            val readRevision = SavedSearchResults.readRevision(archive = false)
            worker.execute {
                val saved = SavedSearchResults.readId(this)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (saved != null && SavedSearchResults.canPublishRead(this, archive = false, revision = readRevision)) showSavedResult(saved)
                    else {
                        MainNavigation.rememberDestination(this, MainNavigation.Destination.HOME)
                        toast("保存された検索結果がありません")
                        finish()
                    }
                }
            }
            return
        }
        query = try {
            extract(intent)
        } catch (bad: Exception) {
            showError(bad.message)
            return
        }
        val initial = query ?: return
        MainNavigation.registerResult(this)
        registerBackAction { backFromResult() }
        MainNavigation.attach(this, findViewById(R.id.result_root), MainNavigation.Destination.RESULT)
        inboundEdgeSearch = initial.site == CheckerQuery.Site.EDGE && initial.url.isEmpty()
        // Only a surviving ViewModel can reuse the fetched model. Process death reloads normally.
        val retained = if (state != null) screenState.snapshot else null
        if (retained != null) {
            query = retained.query
            result = retained.result
            nextPage = retained.nextPage
            noMorePages = retained.noMorePages
            edgeDiagnostic = retained.edgeDiagnostic
            rebuildIndexes()
            loading = false
            showTabContents(tab)
            updateHeader()
            return
        }
        status.text = if (initial.site == CheckerQuery.Site.EDGE)
            KyodemoId.label(initial.board) + " / 取得中…" else "5ch / 取得中…"
        val verifyDate = verifyEdgeSearchDate()
        val sessionRevision = KyodemoCookieControl.revision()
        val transfer = if (verifyDate && initial.site == CheckerQuery.Site.EDGE)
            EdgeResultTransfer.shared.take(intent.getStringExtra(EXTRA_EDGE_TRANSFER), initial) else null
        intent.removeExtra(EXTRA_EDGE_TRANSFER)
        worker.execute {
            val outcome = repository.load(initial, verifyDate, transfer, sessionRevision)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (initial.site == CheckerQuery.Site.EDGE &&
                    sessionRevision != KyodemoCookieControl.revision()) {
                    showError("ビュアデモの連携状態が変更されました。再度検索してください")
                    return@runOnUiThread
                }
                when (outcome) {
                    ResultRepository.Load.NotFound -> {
                        loading = false
                        showMessage("該当する投稿が見つかりませんでした",
                            "指定した板・日付・IDの投稿を確認できませんでした。",
                            "閉じる", { exitResults() }, null, null)
                    }
                    is ResultRepository.Load.WrongDay -> {
                        query = outcome.query
                        showWrongDay()
                    }
                    is ResultRepository.Load.SearchError -> {
                        query = outcome.query
                        showError(outcome.message)
                    }
                    is ResultRepository.Load.WebFallback -> {
                        query = outcome.query
                        outcome.diagnostic?.let { edgeDiagnostic = it }
                        loadEdgeWithWebView(outcome.reason, sessionRevision)
                    }
                    is ResultRepository.Load.Ready -> {
                        query = outcome.query
                        result = outcome.result
                        rebuildIndexes()
                        loading = false
                        showTabContents(tab)
                        updateHeader()
                        rememberLoadedResult()
                        if (result.posts.isNotEmpty()) SearchHistory.record(this, outcome.query, result)
                        if (result.posts.isEmpty()) showEmpty()
                    }
                    is ResultRepository.Load.Failed -> {
                        if (outcome.resolvingEdge) {
                            loading = false
                            showMessage("ビュアデモのID検索",
                                outcome.message ?: "検索結果を取得できませんでした",
                                "閉じる", { exitResults() }, null, null)
                        } else {
                            showError(outcome.message)
                        }
                    }
                }
            }
        }
    }

    private fun loadNextPage() {
        val current = query ?: return
        if (criteria.active || restoreCriteria?.active == true || current.site != CheckerQuery.Site.HISSI || loading || paging || noMorePages ||
            result.sourceUrl.isEmpty() || result.posts.isEmpty() || nextPage > 20 ||
            result.reportedPostCount < 0 ||
            result.posts.size >= result.reportedPostCount
        ) return
        paging = true
        val page = nextPage
        val sourceUrl = result.sourceUrl
        val owner = result
        val index = incrementalIndex
        val detached = CheckerResult().apply {
            if (pageAppender == null) posts.addAll(owner.posts)
            names.addAll(owner.names)
            threads.putAll(owner.threads)
        }
        val appender = pageAppender ?: ResultRepository.PageAppender(detached)
        worker.execute {
            try {
                val addition = repository.nextPage(sourceUrl, page)
                val before = appender.size
                val added = appender.append(addition)
                val newPosts = appender.postsAfter(before)
                val display = if (added) index.snapshot(appender.indexInput(detached.names, detached.threads)) else null
                runOnUiThread {
                    if (isFinishing || isDestroyed || result !== owner || incrementalIndex !== index) return@runOnUiThread
                    pageAppender = appender
                    if (!added) noMorePages = true
                    nextPage = page + 1
                    if (display != null) {
                        result.posts.addAll(newPosts)
                        applyDisplayIndex(display)
                        if (criteria.active) applyPostFilter(criteria)
                        adapter.notifyDataSetChanged()
                        updateHeader()
                    }
                    rememberLoadedResult()
                    paging = false
                }
            } catch (_: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed || result !== owner || incrementalIndex !== index) return@runOnUiThread
                    pageAppender = null
                    incrementalIndex = PostIndex.IncrementalDisplayIndex()
                    incrementalIndex.snapshot(result)
                    paging = false
                    noMorePages = true
                    if (!isFinishing && !isDestroyed) {
                        rememberLoadedResult()
                        toast("追加レスを取得できませんでした", Toast.LENGTH_LONG)
                    }
                }
            }
        }
    }

    /**
     * On old Android versions App Links cannot be restricted by query.
     * Redirect non-ID kyodemo pages to a browser without looping.
     */
    private fun redirectNonCheckerWebLink(): Boolean {
        val incoming = intent ?: return false
        if (incoming.action != Intent.ACTION_VIEW || incoming.data == null) return false
        val url = incoming.dataString ?: return false
        return try {
            val host = URI.create(url).host
            if (host == null ||
                (!host.equals("kyodemo.net", true) &&
                    !host.equals("www.kyodemo.net", true))
            ) return false
            CheckerQuery.parseUrl(url)
            false
        } catch (_: IllegalArgumentException) {
            BrowserLauncher.open(this, url)
            finish()
            true
        }
    }

    /** Connected mode stays in the caller task; standalone mode starts our task once. */
    private fun routeStandaloneLinkToOwnTask(): Boolean {
        val incoming = intent ?: return false
        val action = incoming.action
        if (action != Intent.ACTION_VIEW && action != Intent.ACTION_SEND) return false
        if (!AppSettings.standalone(this) ||
            incoming.getBooleanExtra("internal_standalone_routed", false)
        ) return false
        val standalone = Intent(this, ResultActivity::class.java).apply {
            this.action = action
            if (incoming.type != null) setDataAndType(incoming.data, incoming.type)
            else data = incoming.data
            incoming.extras?.let { putExtras(it) }
            putExtra("internal_standalone_routed", true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        }
        startActivity(standalone)
        finish()
        return true
    }

    private fun launchedExternally(): Boolean =
        intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_VIEW ||
            intent.getBooleanExtra(EXTRA_CONNECTED_ORIGIN, false)

    private var backDestination = MainNavigation.Destination.HOME
    private var enteredViaNavigation = false

    fun setBackDestination(destination: MainNavigation.Destination) {
        backDestination = destination
        enteredViaNavigation = true
    }

    private fun backFromResult() {
        if (tab == 3) { if (activeDashboard?.back() != true) selectTab(previousListTab); return }
        if (analysisReturn != null) {
            clearTabPreview(previewCompletion)
            showTabContents(3)
            return
        }
        if (keywordExpanded && !criteria.active) { keywordExpanded = false; hideKeywordKeyboard(); updateKeywordPanel(); return }
        // Every entry path, including ChMate/Haiagaru, consumes the same actual tab history.
        if (MainNavigation.backToPrevious(this, MainNavigation.Destination.RESULT)) return
        MainNavigation.exitFromResult(this)
    }

    private fun exitResults() {
        if (launchedExternally() && isTaskRoot) finishAndRemoveTask() else finish()
    }

    private fun extract(incoming: Intent): CheckerQuery {
        val shared = incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)
        return CheckerQuery.fromExternalPayload(incoming.dataString, shared?.toString(),
            incoming.getStringExtra("board"), incoming.getStringExtra("date"),
            incoming.getStringExtra("id"))
    }

    private fun updateHeader() {
        val request = query ?: return
        val source = if (request.site == CheckerQuery.Site.EDGE) KyodemoId.label(request.board) else "5ch"
        val reported = if (result.reportedPostCount < 0) ""
            else getString(R.string.result_reported_count, result.reportedPostCount)
        status.text = getString(R.string.result_summary_status, source,
            request.id.ifEmpty { request.board }, result.posts.size, reported)
        updateFilteredCount()

        findViewById<TextView>(R.id.tab_threads).text =
            getString(R.string.result_thread_tab, threadRows.size)
        findViewById<TextView>(R.id.tab_names).text =
            getString(R.string.result_name_tab, result.names.size)
        refreshTabLabels()
        updateStats()
        restoreCriteria?.let {
            restoreCriteria = null
            if (it.active) applyPostFilter(it, restoring = true)
        }
    }

    private fun alternateQuery(): CheckerQuery? {
        val current = query ?: return null
        if (loading || paging || current.date.isEmpty() || current.id.isEmpty()) return null
        return runCatching {
            if (current.site == CheckerQuery.Site.HISSI) {
                KyodemoId.search(requireNotNull(KyodemoId.fiveBoard(current.board)), current.id, current.date)
            } else if (current.board.startsWith("5_")) {
                CheckerQuery.hissi(KyodemoId.path(current.board), current.date, current.id)
            } else null
        }.getOrNull()
    }

    private fun searchAlternateService() {
        val target = alternateQuery() ?: return
        val label = if (target.site == CheckerQuery.Site.EDGE) "ビュアデモ" else "hissi.org"
        AlertDialog.Builder(this).setTitle("別サービスで再検索")
            .setMessage("$label で同じ板・日付・IDを検索します。取得先設定は変更しません。")
            .setNegativeButton("キャンセル", null)
            .setPositiveButton("検索") { _, _ ->
                val request = Intent(this, ResultActivity::class.java)
                    .putExtra(EXTRA_CONNECTED_ORIGIN, launchedExternally())
                if (target.site == CheckerQuery.Site.EDGE) {
                    request.data = target.url.toUri()
                    request.putExtra(EXTRA_VERIFY_EDGE_SEARCH_DATE, true)
                } else {
                    request.putExtra("board", target.board)
                        .putExtra("date", target.date).putExtra("id", target.id)
                }
                startActivity(request)
            }.show()
    }

    private fun stopLocalAnalysis() {
        val suspended = activeDashboard != null && analysisReturn?.dashboard === activeDashboard
        activeDashboard = null
        if (!suspended) {
            analysisGeneration++
            analysisTask?.cancel(true)
            analysisTask = null
        }
        analysisExport = null
        // Restore the original header before removing its temporary AppBar host.
        val root = findViewById<LinearLayout>(R.id.result_root)
        val header = findViewById<View>(R.id.result_header)
        if (header != null && header.parent !== root) {
            (header.parent as? ViewGroup)?.removeView(header)
            root.addView(header, 0, LinearLayout.LayoutParams(-1, -2))
        }
        findViewById<View>(R.id.result_status_row).visibility = View.VISIBLE
        analysisPanel.removeAllViews()
    }

    private fun openLocalAnalysis() {
        if (tab != 3 || isFinishing || isDestroyed) return
        stopLocalAnalysis()
        if (loading || paging) {
            analysisPanel.addView(TextView(this).apply {
                text = "投稿を取得中…"
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(-1, dp(72)))
            return
        }
        val filtered = analysisFiltered && keywordHits != null && criteria == displayedCriteria
        if (!filtered && restoreCriteria == null && criteria == displayedCriteria) analysisFiltered = false
        showLocalAnalysis(filtered)
    }

    private fun showLocalAnalysis(filtered: Boolean) {
        val generation = analysisGeneration
        val live = { tab == 3 && analysisGeneration == generation && !isDestroyed && !isFinishing }
        val analysisHits = keywordHits
        val sourceIndexes = if (filtered) analysisHits.orEmpty().map { it.sourceIndex }
            else result.posts.indices.toList()
        val snapshot = sourceIndexes.map { result.posts[it] }
        val analysisResult = result
        val source = if (query?.site == CheckerQuery.Site.EDGE) "ビュアデモ" else "hissi.org"
        val scope = if (filtered) "絞り込み" else "取得済み全投稿"
        val acquired = result.posts.size
        val reported = result.reportedPostCount.takeIf { it >= 0 }?.toString() ?: "不明"
        val requestedDate = query?.date.orEmpty()
        val scopeText = "取得元: $source\n対象日: ${requestedDate.ifBlank { "指定なし" }}\n集計範囲: $scope (${snapshot.size}/${acquired}件)\nサイト報告件数: $reported\n取得完全性: 不明（取得済みデータのみ）"
        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
        }
        if (query?.site == CheckerQuery.Site.EDGE) {
            val theme = Expressive.themed(this)
            val group = com.google.android.material.button.MaterialButtonToggleGroup(theme).apply {
                isSingleSelection = true
                isSelectionRequired = true
            }
            val buttons = listOf("独自分析", "ビュアデモ").map { label ->
                com.google.android.material.button.MaterialButton(theme, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    id = View.generateViewId()
                    text = label
                    textSize = 12f
                    isAllCaps = false
                    minWidth = 0
                    minimumWidth = 0
                    setPadding(dp(4), 0, dp(4), 0)
                    val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
                    backgroundTintList = android.content.res.ColorStateList(states, intArrayOf(
                        ThemeColors.color(this@ResultActivity, R.color.panel_pressed),
                        ThemeColors.color(this@ResultActivity, R.color.button_surface)))
                    setTextColor(android.content.res.ColorStateList(states, intArrayOf(
                        getColor(R.color.accent), getColor(R.color.text_primary))))
                    strokeColor = android.content.res.ColorStateList.valueOf(ThemeColors.color(this@ResultActivity, R.color.divider))
                    rippleColor = android.content.res.ColorStateList.valueOf(getColor(R.color.ripple))
                    group.addView(this, LinearLayout.LayoutParams(0, dp(48), 1f))
                }
            }
            group.check(buttons[0].id)
            group.addOnButtonCheckedListener { _, id, checked ->
                if (checked && id == buttons[1].id && live()) {
                    group.post { group.check(buttons[0].id); if (live()) openEdgeAnalysis() }
                }
            }
            controls.addView(group, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        val targetId = query?.id.orEmpty()
        val idLabel = "ID:${targetId.ifBlank { "不明" }}"
        val identity = ThemedMenu.formAction(this, idLabel).apply {
            textSize = 12f
            isAllCaps = false
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(4), 0, dp(4), 0)
            text = SpannableString(idLabel).apply {
                setSpan(ForegroundColorSpan(getColor(R.color.text_primary)), 0, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(ForegroundColorSpan(getColor(R.color.accent)), 3, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            contentDescription = "対象ID: $targetId、取得範囲を表示"
            setOnClickListener {
                if (live()) ThemedMenu.information(this@ResultActivity, "取得範囲",
                    status.text.toString() + "\n" + scopeText)
            }
        }
        val controlRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        controlRows.addView(controls, LinearLayout.LayoutParams(-1, -2))
        val narrow = query?.site == CheckerQuery.Site.EDGE &&
            (resources.configuration.screenWidthDp < 400 ||
                resources.configuration.fontScale > 1.15f || targetId.length > 12)
        val identityRow = if (narrow) LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            controlRows.addView(this, LinearLayout.LayoutParams(-1, -2))
        } else controls
        identityRow.addView(identity, if (narrow || query?.site != CheckerQuery.Site.EDGE)
            LinearLayout.LayoutParams(0, dp(48), 1f) else LinearLayout.LayoutParams(-2, dp(48)))
        identityRow.addView(AppBar.action(this, AppBar.Icon.SEARCH, "投稿内検索").apply {
            setOnClickListener { if (live()) findViewById<View>(R.id.toolbar_search).performClick() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        if (analysisHits != null && criteria == displayedCriteria) {
            controlRows.addView(ThemedMenu.formAction(this, "分析対象: $scope (${snapshot.size}/${acquired}件)").apply {
                setOnClickListener {
                    if (!live()) return@setOnClickListener
                    ThemedMenu.choose(this@ResultActivity, "分析対象",
                        arrayOf("取得済み全投稿", "絞り込み中の投稿"), if (filtered) 1 else 0) { which ->
                        if (live() && analysisFiltered != (which == 1)) {
                            analysisFiltered = which == 1
                            openLocalAnalysis()
                        }
                    }
                }
            }, LinearLayout.LayoutParams(-1, dp(48)))
        }
        // Reparent rather than duplicate the result actions and accessibility nodes.
        findViewById<View>(R.id.result_status_row).visibility = View.GONE
        val header = findViewById<View>(R.id.result_header)
        (header.parent as ViewGroup).removeView(header)
        val dashboard = try {
            AnalysisDashboard(this, header, controlRows, analysisCategory) { analysisCategory = it }
        } catch (_: Exception) {
            (header.parent as? ViewGroup)?.removeView(header)
            findViewById<LinearLayout>(R.id.result_root).addView(header, 0, LinearLayout.LayoutParams(-1, -2))
            findViewById<View>(R.id.result_status_row).visibility = View.VISIBLE
            showAnalysisFailure(analysisPanel)
            return
        }
        activeDashboard = dashboard
        dashboard.onPreviousTab = { selectTab(2) }
        analysisPanel.addView(dashboard.root, LinearLayout.LayoutParams(-1, -1))
        val content = dashboard.content
        val progress = WorkIndicator(this, morph = true)
        content.addView(progress, LinearLayout.LayoutParams(-1, -2))
        content.addView(TextView(this).apply {
            text = "取得済み投稿を端末内で分析中…"
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(12), 0, dp(12))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        })
        progress.show(true)
        analysisTask = keywordWorker.submit {
            try {
                val summary = PostAnalysis.analyze(snapshot)
                val detail = PostAnalysis.details(snapshot)
                val topics = AnalysisTopics.build(summary, detail, snapshot)
                runOnUiThread {
                    if (!live()) return@runOnUiThread
                    progress.show(false)
                    content.removeAllViews()
                    try {
                        fun validAnalysis(): Boolean = live() && result === analysisResult &&
                            keywordHits === analysisHits && criteria == displayedCriteria &&
                            result.posts.size == acquired && !paging && !loading
                        val baseFilter = if (filtered) displayedCriteria else PostKeywordFilter.Criteria()
                        fun applyFromAnalysis(next: PostKeywordFilter.Criteria) {
                            if (!validAnalysis()) { toast("検索結果が変更されました"); return }
                            rememberAnalysisReturn()
                            clearTabPreview(previewCompletion)
                            showTabContents(0)
                            applyPostFilter(next)
                        }
                        fun jumpToPost(index: Int) {
                            if (!validAnalysis()) { toast("検索結果が変更されました"); return }
                            val sourceIndex = sourceIndexes.getOrNull(index) ?: return
                            rememberAnalysisReturn()
                            if (!filtered && criteria.active) clearKeywordSearch()
                            clearTabPreview(previewCompletion)
                            showTabContents(0)
                            // The filtered adapter uses hit positions, not source corpus indices.
                            val position = if (filtered) index else sourceIndex
                            if (filtered) {
                                currentHit = position
                                updateKeywordPanel()
                            }
                            list.setSelectionFromTop(position, 0)
                        }
                        val renderer = AnalysisContent(this, summary, detail, snapshot, topics, buildMap {
                            putAll(threadRows.associate { PostIndex.threadKey(it.key) to it.value }.filterValues { it.isNotBlank() })
                            for (post in snapshot) if (post.title.isNotBlank() && post.link.isNotBlank()) {
                                val key = PostIndex.threadKey(post.link)
                                if (get(key).isNullOrBlank() || get(key) == "スレッド") put(key, post.title)
                            }
                        }, dashboard::navigate,
                            ::applyFromAnalysis, baseFilter, ::jumpToPost)
                        dashboard.ready { category ->
                            if (validAnalysis()) {
                                try { renderer.render(content, category) }
                                catch (_: Exception) { showAnalysisFailure(content) }
                            }
                        }
                        analysisExport = {
                            if (validAnalysis()) {
                                val report = renderer.report(scopeText)
                                val width = content.width
                                if (width > 0) {
                                    report.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                                    report.layout(0, 0, width, report.measuredHeight)
                                    analysisImages.start(report, { validAnalysis() })
                                }
                            }
                        }
                    } catch (_: Exception) {
                        if (live()) showAnalysisFailure(content)
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    if (live()) {
                        progress.show(false)
                        showAnalysisFailure(content)
                    }
                }
            }
        }
    }

    private fun showAnalysisFailure(content: LinearLayout) {
        analysisExport = null
        content.removeAllViews()
        content.addView(TextView(this).apply {
            text = "分析を完了できませんでした。再試行してください。"
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, dp(16), 0, dp(16))
        })
        content.addView(ThemedMenu.formButton(this, "再試行").apply {
            setOnClickListener { openLocalAnalysis() }
        }, LinearLayout.LayoutParams(-1, dp(48)))
    }

    private fun openEdgeAnalysis() {
        val request = query ?: return
        if (request.site != CheckerQuery.Site.EDGE) return
        val url = result.sourceUrl.ifEmpty { request.url }
        if (url.isEmpty()) { toast("分析元のURLを取得できませんでした"); return }
        startActivity(Intent(this, EdgeAnalysisActivity::class.java)
            .putExtra(EdgeAnalysisActivity.EXTRA_URL, url))
    }

    private fun updateStats() {
        val block = findViewById<View>(R.id.stat_block)
        val summary = findViewById<TextView>(R.id.stat_summary)
        val chart = findViewById<HourlyChartView>(R.id.hourly_chart)
        if (tab == 3 || result.posts.isEmpty()) {
            block.visibility = View.GONE
            return
        }
        block.visibility = View.VISIBLE
        val dated = chartDated ?: run {
            val counts = result.hourlyCounts
            val computed = if (counts != null) {
                chart.setCounts(counts)
                1
            } else chart.setPosts(result.posts)
            chartDated = computed
            computed
        }
        val label = StringBuilder()
        if (result.rank.isNotEmpty()) label.append(result.rank).append("  ·  ")
        label.append("レス ").append(if (result.reportedPostCount >= 0)
            result.reportedPostCount else result.posts.size)
        label.append("  /  スレ ").append(if (result.reportedThreadCount >= 0)
            result.reportedThreadCount else threadRows.size)
        if (result.referencedCount >= 0) label.append("  /  被参照 ")
            .append(result.referencedCount)
        val statsText = label.toString()
        if (dated > 0) {
            val show = AppSettings.prefs(this).getBoolean("show_hourly_chart", true)
            chart.visibility = if (show) View.VISIBLE else View.GONE
            label.append(if (show) "  ▴" else "  ▾")
        } else {
            chart.visibility = View.GONE
        }
        summary.text = label.toString()
        summary.isClickable = dated > 0
        summary.contentDescription = if (dated > 0) {
            statsText + if (chart.isVisible)
                "、時間帯グラフを閉じる" else "、時間帯グラフを開く"
        } else summary.text
    }

    private fun updateFilteredCount() {
        val hits = keywordHits
        findViewById<TextView>(R.id.tab_posts).text = if (hits == null)
            getString(R.string.result_post_tab, result.posts.size)
        else "投稿 ${hits.size}/${result.posts.size}"
    }

    private fun setupKeywordPanel() {
        val panel = findViewById<LinearLayout>(R.id.keyword_panel)
        val inputRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        keywordInput = ThemedMenu.formInput(this, "").apply {
            hint = "投稿内検索"
            filters = arrayOf(android.text.InputFilter.LengthFilter(256))
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, action, _ ->
                if (action == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                    submitKeyword()
                    true
                } else false
            }
        }
        inputRow.addView(keywordInput, LinearLayout.LayoutParams(0, dp(48), 1f))
        inputRow.addView(ThemedMenu.formButton(this, "検索").apply {
            setOnClickListener { submitKeyword() }
        }, LinearLayout.LayoutParams(-2, dp(48)).apply { marginStart = dp(6) })
        inputRow.addView(ThemedMenu.formButton(this, "条件").apply {
            contentDescription = "詳細な検索条件"
            setOnClickListener { showKeywordSearch() }
        }, LinearLayout.LayoutParams(-2, dp(48)).apply { marginStart = dp(6) })
        panel.addView(inputRow)
        val hitRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        keywordLabel = TextView(this).apply {
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        hitRow.addView(keywordLabel, LinearLayout.LayoutParams(0, -2, 1f))
        fun navigation(label: String, description: String, action: () -> Unit) =
            ThemedMenu.formAction(this, label).apply {
                contentDescription = description
                minWidth = dp(48)
                minHeight = dp(48)
                setOnClickListener { action() }
                hitRow.addView(this)
            }
        keywordPrevious = navigation("‹", "前の一致投稿") { moveKeywordHit(-1) }
        keywordNext = navigation("›", "次の一致投稿") { moveKeywordHit(1) }
        navigation("解除", "検索条件を解除") { clearKeywordSearch() }
        panel.addView(hitRow)
        val search = findViewById<ImageButton>(R.id.toolbar_search)
        AppBar.setIcon(this, search, AppBar.Icon.SEARCH, false)
        search.setOnClickListener {
            if (loading || paging || query == null) { toast("投稿の取得をお待ちください"); return@setOnClickListener }
            val wasPosts = tab == 0
            if (!wasPosts) selectTab(0)
            keywordExpanded = if (wasPosts) !keywordExpanded else true
            updateKeywordPanel()
            if (keywordExpanded) {
                keywordInput.requestFocus()
                keywordInput.post {
                    (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                        .showSoftInput(keywordInput, 0)
                }
            } else hideKeywordKeyboard()
        }
    }

    private fun hideKeywordKeyboard() {
        if (!::keywordInput.isInitialized) return
        (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
            .hideSoftInputFromWindow(keywordInput.windowToken, 0)
        keywordInput.clearFocus()
    }

    private fun submitKeyword() {
        if (loading || paging || query == null) { toast("投稿の取得をお待ちください"); return }
        hideKeywordKeyboard()
        applyPostFilter(criteria.copy(text = keywordInput.text.toString()))
    }

    private fun updateKeywordPanel() {
        if (!::keywordInput.isInitialized) return
        findViewById<View>(R.id.keyword_panel).isVisible = tab == 0 && (keywordExpanded || criteria.active)
        AppBar.setIcon(this, findViewById(R.id.toolbar_search), AppBar.Icon.SEARCH, criteria.active || keywordExpanded)
        val hits = keywordHits
        val pending = criteria != displayedCriteria
        keywordLabel.text = when {
            pending -> "検索中…"
            hits == null -> "取得済み投稿を検索"
            hits.isEmpty() -> "一致なし"
            displayedCriteria.analysisUrls.isNotEmpty() -> "URL一致 · ${currentHit + 1}/${hits.size}投稿"
            displayedCriteria.analysisWord != null -> "${displayedCriteria.analysisWord} · ${currentHit + 1}/${hits.size}投稿"
            displayedCriteria.text.isBlank() -> "${currentHit + 1}/${hits.size}投稿"
            else -> "${currentHit + 1}/${hits.size}投稿 · ${hits.sumOf { it.count }}箇所"
        }
        keywordPrevious.isEnabled = !pending && !hits.isNullOrEmpty()
        keywordNext.isEnabled = keywordPrevious.isEnabled
        keywordPrevious.alpha = if (keywordPrevious.isEnabled) 1f else .4f
        keywordNext.alpha = keywordPrevious.alpha
    }

    private fun showKeywordSearch() {
        if (loading || paging || query == null) return
        val previous = criteria.copy(text = keywordInput.text.toString())
        val input = ThemedMenu.formInput(this, previous.text).apply {
            setSingleLine(true)
            hint = "キーワード"
            setText(previous.text)
            filters = arrayOf(android.text.InputFilter.LengthFilter(256))
        }
        val exclude = ThemedMenu.formInput(this, previous.exclude).apply {
            setSingleLine(true)
            hint = "除外語（空白区切り）"
            setText(previous.exclude)
            filters = arrayOf(android.text.InputFilter.LengthFilter(256))
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(8))
            addView(input, LinearLayout.LayoutParams(-1, dp(48)))
        }
        fun spinner(label: String, options: List<String>, selected: Int): android.widget.Spinner {
            panel.addView(TextView(this).apply { text = label; setPadding(0, dp(8), 0, 0) })
            return android.widget.Spinner(this).apply {
                adapter = android.widget.ArrayAdapter(this@ResultActivity, android.R.layout.simple_spinner_dropdown_item, options)
                setSelection(selected)
                panel.addView(this, LinearLayout.LayoutParams(-1, dp(48)))
            }
        }
        val mode = spinner("一致条件", listOf("文字列全体", "すべての語 (AND)", "いずれかの語 (OR)"), previous.mode.ordinal)
        val field = spinner("対象", listOf("全項目", "本文", "スレッド名", "名前欄"), previous.field.ordinal)
        panel.addView(exclude, LinearLayout.LayoutParams(-1, dp(48)))
        fun toggle(label: String, enabled: Boolean) = android.widget.CheckBox(this).apply {
            buttonTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(getColor(R.color.accent), getColor(R.color.text_secondary)))
            setTextColor(getColor(R.color.text_primary))
            minHeight = dp(48)
            text = label
            isChecked = enabled
            panel.addView(this)
        }
        val case = toggle("英字の大小を区別しない", previous.ignoreCase)
        val links = toggle("URL付きのみ", previous.linksOnly)
        val anchors = toggle("アンカー付きのみ", previous.anchorsOnly)
        if (previous.hour != null || previous.quarter != null || previous.thread != null || previous.analysisWord != null || previous.analysisUrls.isNotEmpty()) {
            panel.addView(TextView(this).apply { text = "グラフからの絞り込みも適用中（解除で全条件をクリア）" })
        }
        val container = android.widget.ScrollView(this).apply { addView(panel) }
        AlertDialog.Builder(this).setTitle("検索条件").setView(container)
            .setNegativeButton("キャンセル", null)
            .setNeutralButton("解除") { _, _ -> clearKeywordSearch() }
            .setPositiveButton("検索") { _, _ ->
                val next = previous.copy(text = input.text.toString(), exclude = exclude.text.toString(),
                    mode = PostKeywordFilter.Mode.entries[mode.selectedItemPosition],
                    field = PostKeywordFilter.Field.entries[field.selectedItemPosition],
                    ignoreCase = case.isChecked, linksOnly = links.isChecked, anchorsOnly = anchors.isChecked)
                applyPostFilter(next)
            }.show()
    }

    private fun applyPostFilter(value: PostKeywordFilter.Criteria, restoring: Boolean = false) {
        if (!value.active) { clearKeywordSearch(); return }
        if (!restoring && !criteria.active) {
            if (tab == 0) rememberTabPosition()
            keywordPosition = positions[0]
            keywordOffset = offsets[0]
        }
        criteria = value
        if (!restoring) keywordExpanded = true
        if (keywordInput.text.toString() != value.text) keywordInput.setText(value.text)
        updateKeywordPanel()
        val generation = ++keywordGeneration
        keywordTask?.cancel(true)
        val owner = result
        val snapshot = owner.posts.toList()
        keywordTask = keywordWorker.submit {
            val hits = try {
                PostKeywordFilter.search(snapshot, value)
            } catch (_: Exception) {
                runOnUiThread {
                    if (!isDestroyed && !isFinishing && generation == keywordGeneration && result === owner) {
                        criteria = displayedCriteria
                        updateKeywordPanel()
                        toast("検索を完了できませんでした")
                    }
                }
                return@submit
            }
            runOnUiThread {
                if (isDestroyed || isFinishing || generation != keywordGeneration || result !== owner) return@runOnUiThread
                displayedCriteria = value
                keywordHits = hits
                currentHit = if (restoring) currentHit.coerceIn(0, (hits.size - 1).coerceAtLeast(0)) else 0
                if (!restoring) {
                    positions[0] = 0
                    offsets[0] = 0
                }
                clearTabPreview(previewCompletion)
                if (!restoring && tab != 0 && tab != 3) rememberTabPosition()
                showTabContents(if (restoring || tab == 3) tab else 0)
                updateFilteredCount()
                refreshTabLabels()
                updateKeywordPanel()
            }
        }
    }

    private fun clearKeywordSearch() {
        if (!criteria.active && keywordHits == null) {
            if (::keywordInput.isInitialized) keywordInput.setText("")
            updateKeywordPanel()
            return
        }
        keywordGeneration++
        keywordTask?.cancel(true)
        criteria = PostKeywordFilter.Criteria()
        displayedCriteria = PostKeywordFilter.Criteria()
        keywordHits = null
        currentHit = 0
        analysisFiltered = false
        if (::keywordInput.isInitialized) keywordInput.setText("")
        positions[0] = keywordPosition
        offsets[0] = keywordOffset
        if (tab == 0) showTabContents(0)
        updateFilteredCount()
        refreshTabLabels()
        updateKeywordPanel()
    }

    private fun moveKeywordHit(delta: Int) {
        val hits = keywordHits ?: return
        if (hits.isEmpty() || criteria != displayedCriteria) return
        clearTabPreview(previewCompletion)
        if (tab != 0) {
            rememberTabPosition()
            showTabContents(0)
        }
        currentHit = PostKeywordFilter.nextHitIndex(currentHit, delta, hits.size) ?: return
        list.setSelectionFromTop(currentHit, 0)
        updateKeywordPanel()
    }

    private fun highlightKeyword(value: CharSequence, field: PostKeywordFilter.Field,
        prepared: List<PostKeywordFilter.Match>? = null): CharSequence {
        if (prepared != null) return highlightRanges(value, prepared)
        if (keywordHits == null || displayedCriteria.text.isBlank() ||
            (displayedCriteria.field != PostKeywordFilter.Field.ALL && displayedCriteria.field != field)) return value
        return highlightRanges(value, PostKeywordFilter.highlight(value.toString(), displayedCriteria))
    }

    private fun highlightRanges(value: CharSequence, matches: List<PostKeywordFilter.Match>): CharSequence {
        if (matches.isEmpty()) return value
        val spans = SpannableString(value)
        for (match in matches) {
            spans.setSpan(android.text.style.BackgroundColorSpan(getColor(R.color.accent)),
                match.start, match.endExclusive, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            spans.setSpan(ForegroundColorSpan(getColor(R.color.on_accent)), match.start, match.endExclusive, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return spans
    }

    private fun rememberTabPosition() {
        if (tab !in 0..2 || adapter.count == 0) return
        positions[tab] = list.firstVisiblePosition
        offsets[tab] = list.getChildAt(0)?.top ?: 0
    }

    private fun showTabContents(index: Int) {
        val old = tab
        if (old == 3 && index != 3) stopLocalAnalysis()
        if (old == 0 && index != 0) hideKeywordKeyboard()
        if (index == 3 && old in 0..2 && analysisReturn == null) previousListTab = old
        tab = index
        adapter.notifyDataSetChanged()
        swipeContainer.isVisible = index != 3
        analysisPanel.isVisible = index == 3
        if (index == 3) {
            if (!restoreAnalysisReturn()) openLocalAnalysis()
        } else {
            if (adapter.count > 0) list.setSelectionFromTop(positions[index].coerceIn(0, adapter.count - 1), offsets[index])
        }
        updateStats()
        updateKeywordPanel()
        refreshTabLabels()
    }

    private fun refreshTabLabels() {
        val tabs = intArrayOf(R.id.tab_posts, R.id.tab_threads, R.id.tab_names, R.id.tab_analysis)
        tabs.forEachIndexed { position, res ->
            val button = findViewById<TextView>(res)
            if (position == tab && !button.isSelected) Expressive.selected(button)
            button.isSelected = position == tab
            button.setTextColor(getColor(
                if (position == tab) R.color.accent else R.color.text_secondary
            ))
            button.contentDescription = button.text.toString() +
                if (position == tab) "、選択中" else ""
        }
    }

    /** Release both the bitmap and the overlay after each transition. */
    private fun disposeTabOverlay() {
        previewOverlay?.let {
            it.animate().cancel()
            swipeContainer.removeView(it)
            it.setImageDrawable(null)
        }
        previewOverlay = null
        previewBitmap?.recycle()
        previewBitmap = null
    }

    /** Complete interrupted transitions before handling a fresh gesture. */
    private fun clearTabPreview(commit: Boolean) {
        previewGeneration++
        if (::list.isInitialized) {
            list.animate().cancel()
            list.translationX = 0f
            list.alpha = 1f
        }
        if (::swipeContainer.isInitialized) disposeTabOverlay()
        val previous = previewFrom
        previewFrom = -1
        previewTo = -1
        if (!commit && previous >= 0 && ::list.isInitialized) {
            showTabContents(previous)
        } else if (::list.isInitialized && ::status.isInitialized) {
            refreshTabLabels()
        }
    }

    /** Capture only the visible page; no off-screen posts or WebViews are copied. */
    private fun beginTabPreview(index: Int): Boolean {
        if (tab == 3 || index !in 0..2 || index == tab || list.width <= 0 || list.height <= 0 ||
            (keywordExpanded || criteria.active) && (index == 0 || tab == 0)) {
            return false
        }
        // Skip snapshots on oversized windows and when system motion is disabled.
        if (!android.animation.ValueAnimator.areAnimatorsEnabled() ||
            list.width.toLong() * list.height * 4 > minOf(16L shl 20, Runtime.getRuntime().maxMemory() / 16)
        ) return false
        val bitmap = try {
            createBitmap(list.width, list.height, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return false
        }
        val canvas = Canvas(bitmap)
        canvas.drawColor(ThemeColors.color(this@ResultActivity, R.color.surface))
        list.draw(canvas)
        val old = tab
        rememberTabPosition()
        previewFrom = old
        previewTo = index
        previewCompletion = true
        previewBitmap = bitmap
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_XY
            setImageBitmap(bitmap)
            isClickable = false
        }
        previewOverlay = image
        swipeContainer.addView(image, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // The next page is a real ListView underneath the outgoing snapshot.
        showTabContents(index)
        val width = swipeContainer.width.toFloat()
        list.translationX = if (index > old) width else -width
        return true
    }

    /** Two adjacent pages track the finger instead of snapping after ACTION_UP. */
    private fun dragTabPreview(dx: Float) {
        val from = previewFrom
        val target = previewTo
        if (from >= 0 && target >= 0) {
            val width = swipeContainer.width.toFloat()
            if (width <= 0f) return
            val distance = if (target > from) dx.coerceIn(-width, 0f)
                else dx.coerceIn(0f, width)
            previewOverlay?.translationX = distance
            list.translationX = distance + if (target > from) width else -width
        } else if (AppSettings.tabAnimations(this) && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            // Gentle resistance at the first/last tab.
            val maxBounce = dp(36).toFloat()
            list.translationX = (dx * 0.16f).coerceIn(-maxBounce, maxBounce)
        }
    }

    private fun settleEdgeSwipe() {
        if (!AppSettings.tabAnimations(this)) {
            list.animate().cancel()
            list.translationX = 0f
            return
        }
        list.animate().cancel()
        list.animate().translationX(0f).setDuration(165L)
            .setInterpolator(DecelerateInterpolator(1.5f)).start()
    }

    private fun finishTabPreview(commit: Boolean) {
        val from = previewFrom
        val to = previewTo
        val overlay = previewOverlay
        if (from < 0 || to < 0 || overlay == null) {
            clearTabPreview(true)
            return
        }
        previewCompletion = commit
        val width = swipeContainer.width.toFloat()
        val direction = if (to > from) 1f else -1f
        val listEnd = if (commit) 0f else direction * width
        val overlayEnd = if (commit) -direction * width else 0f
        val remaining = kotlin.math.abs(listEnd - list.translationX) / width.coerceAtLeast(1f)
        val duration = (135f + 85f * remaining.coerceIn(0f, 1f)).toLong()
        val generation = ++previewGeneration
        val ease = DecelerateInterpolator(1.65f)
        list.animate().cancel()
        overlay.animate().cancel()
        list.animate().translationX(listEnd).setDuration(duration)
            .setInterpolator(ease).start()
        overlay.animate().translationX(overlayEnd).setDuration(duration)
            .setInterpolator(ease).withEndAction {
                if (generation == previewGeneration && !isFinishing && !isDestroyed) {
                    clearTabPreview(commit)
                }
            }.start()
    }

    private fun selectTab(index: Int) {
        if (index !in 0..3) return
        clearTabPreview(previewCompletion)
        if (index == tab) {
            refreshTabLabels()
            return
        }
        if (AppSettings.tabAnimations(this) && beginTabPreview(index)) {
            finishTabPreview(true)
        } else {
            rememberTabPosition()
            showTabContents(index)
        }
    }

    /**
     * Dispatch the action on the next frame, not after a fixed ripple delay.
     * The row begins its native ripple on ACTION_DOWN.
     */
    private fun showEntryAfterRipple(index: Int) {
        if (rowActionPending) return
        val tappedTab = tab
        val tappedGeneration = keywordGeneration
        val tappedHits = keywordHits
        rowActionPending = true
        list.postOnAnimation {
            rowActionPending = false
            if (tappedGeneration != keywordGeneration || tappedHits !== keywordHits) return@postOnAnimation
            if (!isFinishing && !isDestroyed && hasWindowFocus() && tappedTab == tab) showEntry(index)
        }
    }

    private fun showEntry(index: Int) {
        if (loading || query == null) return
        when (tab) {
            0 -> {
                val post = result.posts.getOrNull(sourcePostIndex(index)) ?: return
                showMenu(post.title, arrayOf(
                    "スレを開く", "スレタイと全体をコピー", "全体をコピー",
                    "本文をコピー", "スレタイと全体を追加コピー", "全体を追加コピー",
                    "IDをコピー", "リンクをコピー"
                )) { which ->
                    when (which) {
                        0 -> openThread(post.link)
                        1 -> copy(PostFormatter.withThread(post), false)
                        2 -> copy(PostFormatter.full(post), false)
                        3 -> copy(post.body.trim(), false)
                        4 -> copy(PostFormatter.withThread(post), true)
                        5 -> copy(PostFormatter.full(post), true)
                        6 -> {
                            val id = PostFormatter.id(post)
                            if (id.isEmpty()) toast("IDが見つかりません")
                            else copy(id, false)
                        }
                        7 -> copy(PostFormatter.threadLink(post.link), false)
                    }
                }
            }
            1 -> {
                if (index >= threadRows.size) return
                val entry = threadRows[index]
                showMenu(entry.value, arrayOf(
                    "スレを開く", "スレタイをコピー", "リンクをコピー",
                    "スレタイとリンクをコピー", "スレタイとリンクを追加コピー"
                )) { which ->
                    when (which) {
                        0 -> openThread(entry.key)
                        1 -> copy(entry.value, false)
                        2 -> copy(PostFormatter.threadLink(entry.key), false)
                        3 -> copy(entry.value + "\n" + PostFormatter.threadLink(entry.key), false)
                        4 -> copy(entry.value + "\n" + PostFormatter.threadLink(entry.key), true)
                    }
                }
            }
            else -> {
                if (index >= result.names.size) return
                val name = result.names[index]
                showMenu(name, arrayOf("名前をコピー", "名前を追加コピー")) {
                    copy(name, it == 1)
                }
            }
        }
    }

    private fun dialogText(value: String, size: Int, color: Int): TextView =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            fontFeatureSettings = "kern"
            if (size >= 17) typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }

    private fun dialogPanel(title: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(17), dp(18), dp(12))
            setBackgroundResource(R.drawable.dialog_background)
            addView(dialogText(title, 17, getColor(R.color.text_primary)).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, 0, 0, dp(11))
            })
        }

    private fun buttonText(value: String): TextView =
        dialogText(value, 14, getColor(R.color.accent)).apply {
            gravity = Gravity.CENTER
            minWidth = dp(76)
            minHeight = dp(48)
            TouchFeedback.foreground(this)
        }

    private fun finishPanel(
        panel: LinearLayout, dialog: AlertDialog, right: String,
        rightAction: (() -> Unit)?
    ) {
        val buttons = LinearLayout(this).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
        }
        val cancel = buttonText(right)
        cancel.setOnClickListener {
            dialog.dismiss()
            rightAction?.invoke()
        }
        buttons.addView(cancel)
        panel.addView(buttons)
        dialog.setView(panel)
        showCentered(dialog)
    }

    private fun showMenu(title: String?, items: Array<String>, callback: (Int) -> Unit) {
        val panel = dialogPanel(title?.takeIf { it.isNotEmpty() } ?: "操作")
        val dialog = AlertDialog.Builder(this).create()
        items.forEachIndexed { index, item ->
            val row = dialogText(item, 15, getColor(R.color.text_primary)).apply {
                gravity = Gravity.CENTER_VERTICAL
                minHeight = dp(49)
                setPadding(dp(9), 0, dp(9), 0)
                TouchFeedback.foreground(this)
            }
            panel.addView(row, LinearLayout.LayoutParams(-1, -2))
            row.setOnClickListener {
                dialog.dismiss()
                callback(index)
            }
        }
        finishPanel(panel, dialog, "キャンセル", null)
    }

    private fun showMessage(
        title: String, body: String, left: String?, onLeft: (() -> Unit)?,
        right: String?, onRight: (() -> Unit)?
    ) {
        val panel = dialogPanel(title)
        val message = dialogText(body, 14, getColor(R.color.text_secondary)).apply {
            setTextIsSelectable(true)
            setPadding(0, 0, 0, dp(15))
        }
        panel.addView(message)
        val dialog = AlertDialog.Builder(this).create()
        val buttons = LinearLayout(this).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        if (left != null) {
            val leftButton = buttonText(left)
            buttons.addView(leftButton)
            leftButton.setOnClickListener {
                dialog.dismiss()
                onLeft?.invoke()
            }
        }
        if (right != null) {
            val rightButton = buttonText(right).apply {
                setTextColor(getColor(R.color.text_primary))
            }
            buttons.addView(rightButton)
            rightButton.setOnClickListener {
                dialog.dismiss()
                onRight?.invoke()
            }
        }
        panel.addView(buttons)
        dialog.setView(panel)
        showCentered(dialog)
    }

    private fun showCentered(dialog: AlertDialog) {
        if (isFinishing || isDestroyed) return
        dialog.create()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            attributes = attributes.apply {
                gravity = Gravity.CENTER
                y = 0
            }
            setLayout(min(resources.displayMetrics.widthPixels - dp(28), dp(480)),
                WindowManager.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private fun rebuildIndexes(append: Boolean = false) {
        if (!append) {
            incrementalIndex = PostIndex.IncrementalDisplayIndex()
            pageAppender = null
            paging = false
        }
        applyDisplayIndex(incrementalIndex.snapshot(result))
    }

    private fun applyDisplayIndex(index: PostIndex.DisplayIndex) {
        threadRows = index.threads
        postKeys = index.postKeys
        nameCounts = index.nameCounts
        result.names.clear()
        result.names.addAll(index.names)
        headerCache.evictAll()
        countLabelCache.clear()
        chartDated = null
    }

    private fun applySystemInsets() {
        applyContentInsets(findViewById(android.R.id.content), resizeForIme = true)
    }

    private fun showEmpty() {
        val request = query
        val page = result.sourceUrl.ifEmpty { request?.url ?: "" }
        var message = "ページが存在しないか、HTML形式が想定と違う可能性があります。"
        if (request?.site == CheckerQuery.Site.HISSI && result.reportedPostCount > 0) {
            message = "5chのサイトでは" + result.reportedPostCount +
                "件の投稿が確認できますが、レス本文を解析できませんでした。\n診断: " +
                result.diagnostic
        }
        showMessage("レスを確認できませんでした", message,
            page.takeIf { it.isNotEmpty() }, { openExternalBrowser(page) },
            "閉じる", { exitResults() })
    }

    private fun copy(value: String?, append: Boolean) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        var text = value ?: ""
        val clip = clipboard.primaryClip
        if (append && clipboard.hasPrimaryClip() && clip != null && clip.itemCount > 0) {
            val old = clip.getItemAt(0).coerceToText(this)?.toString() ?: ""
            text = PostFormatter.append(old, value)
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("必死チェッカーdroid +", text))
        // Android 13+ provides its own clipboard confirmation overlay.
        if (Build.VERSION.SDK_INT < 33) toast("コピーしました")
    }

    /** WebView fallback for anti-bot/JS pages, never mislabeling access denial as no posts. */
    @SuppressLint("SetJavaScriptEnabled")
    private fun loadEdgeWithWebView(firstError: String?, sessionRevision: Int) {
        if (fallbackAttempted) {
            showError(firstError ?: "ビュアデモのページ構造を解析できませんでした")
            return
        }
        val request = query ?: return
        if (!ExternalUrlPolicy.isCheckerWebOrigin(request.url)) {
            showError("WebViewの接続先が不正です")
            return
        }
        if (sessionRevision != KyodemoCookieControl.revision()) {
            showError(KyodemoSessionChangedException().message)
            return
        }
        fallbackAttempted = true
        edgeDiagnostic = firstError ?: "通信成功 / ネイティブ解析0件"
        status.setText(R.string.kyodemo_retry)
        val web = WebView(this).apply {
            alpha = 0.01f
            isClickable = false
        }
        fallbackView = web
        findViewById<FrameLayout>(android.R.id.content).addView(
            web, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        web.settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            domStorageEnabled = true
            loadsImagesAutomatically = false
            blockNetworkImage = true
        }
        val completed = booleanArrayOf(false)
        val parsing = booleanArrayOf(false)
        val detail = arrayOf(firstError ?: "解析できるレスがありませんでした")
        fun stopIfSessionChanged(): Boolean {
            if (completed[0] || isFinishing || isDestroyed || fallbackView !== web) return true
            if (sessionRevision == KyodemoCookieControl.revision()) return false
            completed[0] = true
            cleanupWebView(web)
            showError(KyodemoSessionChangedException().message)
            return true
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false)
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView, incoming: WebResourceRequest
            ): Boolean {
                if (!ExternalUrlPolicy.isCheckerWebOrigin(incoming.url.toString())) {
                    detail[0] = "外部サイトへリダイレクトされました"
                    return true
                }
                return false
            }

            override fun onReceivedError(
                view: WebView, incoming: WebResourceRequest, error: WebResourceError
            ) {
                if (incoming.isForMainFrame) {
                    detail[0] = "WebView通信エラー: " + error.errorCode
                    edgeDiagnostic = detail[0]
                }
            }

            override fun onReceivedHttpError(
                view: WebView, incoming: WebResourceRequest, response: WebResourceResponse
            ) {
                if (incoming.isForMainFrame) {
                    detail[0] = "ビュアデモ側のHTTP応答: " + response.statusCode
                    edgeDiagnostic = detail[0]
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (fallbackView !== view || completed[0] || view.url != url ||
                    !ExternalUrlPolicy.isCheckerWebOrigin(url)) return
                if (stopIfSessionChanged()) return
                // Some pages attach posts after DOMContentLoaded; poll DOM.
                for (delay in intArrayOf(0, 900, 2200, 4200, 7100)) {
                    fallbackHandler.postDelayed({
                        if (completed[0] || isFinishing || isDestroyed || fallbackView !== view ||
                            !ExternalUrlPolicy.isCheckerWebOrigin(view.url)) return@postDelayed
                        if (stopIfSessionChanged()) return@postDelayed
                        val capturedUrl = view.url
                        view.evaluateJavascript(
                            "(function(){var h=document.documentElement.outerHTML;return h.length<=4194304?h:null;})()"
                        ) { json ->
                            if (completed[0] || parsing[0] || isFinishing || isDestroyed ||
                                fallbackView !== view || !ExternalUrlPolicy.isCheckerWebOrigin(view.url)) {
                                return@evaluateJavascript
                            }
                            if (stopIfSessionChanged() || capturedUrl != view.url) return@evaluateJavascript
                            if (json == null || json == "null" || json.length > 12 * 1024 * 1024) {
                                detail[0] = "WebViewから取得したHTMLが大きすぎます"
                                return@evaluateJavascript
                            }
                            parsing[0] = true
                            val verify = verifyEdgeSearchDate()
                            try {
                                worker.execute {
                                    try {
                                        val html = JSONArray("[" + json + "]").getString(0)
                                        val original = EdgeAdapter.parse(html, request)
                                        val retryNotice = original.edgeRetryNotice
                                        val found = if (verify && retryNotice == null)
                                            EdgeSearchValidation.matchingPosts(original,
                                                request.date, request.id) else original
                                        val wrongDay = verify && original.posts.isNotEmpty() &&
                                            found.posts.isEmpty()
                                        val cause = retryNotice ?: if (found.posts.isEmpty())
                                            EdgeAdapter.explainEmptyPage(html) else ""
                                        val length = html.length
                                        runOnUiThread {
                                            parsing[0] = false
                                            if (completed[0] || isFinishing || isDestroyed ||
                                                fallbackView !== view || !ExternalUrlPolicy.isCheckerWebOrigin(view.url)
                                            ) return@runOnUiThread
                                            if (stopIfSessionChanged() || capturedUrl != view.url) return@runOnUiThread
                                            if (retryNotice != null) {
                                                completed[0] = true
                                                cleanupWebView(view)
                                                showError(retryNotice)
                                                return@runOnUiThread
                                            }
                                            if (!EdgeSearchValidation.sameCheckerPage(request, capturedUrl)) {
                                                detail[0] = "検索条件がリダイレクトで失われました"
                                                return@runOnUiThread
                                            }
                                            if (wrongDay) {
                                                completed[0] = true
                                                cleanupWebView(view)
                                                showWrongDay()
                                                return@runOnUiThread
                                            }
                                            if (found.posts.isEmpty()) {
                                                if (!detail[0].matches(Regex(".*HTTP.*\\d{3}.*")) ||
                                                    !cause.contains("HTML構造未対応")
                                                ) detail[0] = cause
                                                edgeDiagnostic = detail[0] +
                                                    " / HTML=" + length + "文字"
                                            } else {
                                                completed[0] = true
                                                found.sourceUrl = request.url
                                                result = found
                                                rebuildIndexes()
                                                loading = false
                                                showTabContents(tab)
                                                updateHeader()
                                                rememberLoadedResult()
                                                SearchHistory.record(this@ResultActivity,
                                                    request, result)
                                                cleanupWebView(view)
                                            }
                                        }
                                    } catch (_: Exception) {
                                        runOnUiThread {
                                            parsing[0] = false
                                            if (!completed[0]) {
                                                detail[0] = "WebViewのHTML解析に失敗しました"
                                            }
                                        }
                                    }
                                }
                            } catch (_: RejectedExecutionException) {
                                parsing[0] = false
                            }
                        }
                    }, delay.toLong())
                }
            }
        }
        web.loadUrl(request.url)
        fallbackHandler.postDelayed({
            if (!completed[0] && !isFinishing && !isDestroyed && fallbackView === web) {
                if (stopIfSessionChanged()) return@postDelayed
                completed[0] = true
                showError(detail[0])
                cleanupWebView(web)
            }
        }, 11000L)
    }

    private fun cleanupWebView(view: WebView?) {
        if (view == null || fallbackView !== view) return
        fallbackView = null
        fallbackHandler.removeCallbacksAndMessages(null)
        view.stopLoading()
        view.webViewClient = WebViewClient()
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }

    private fun showError(message: String?) {
        loading = false
        status.text = "取得に失敗しました"
        var text = message ?: "通信・解析エラーが発生しました"
        val missing = HissiSearchFeedback.missingSearchResult(query, text)
        if (missing) {
            text = "指定した板・日付・IDに該当するページが見つかりませんでした。" +
                "投稿がない場合や、サイト側で結果が公開されていない場合などに表示されます。"
            status.text = "該当する投稿が見つかりませんでした"
        }
        if (query?.site == CheckerQuery.Site.EDGE) edgeDiagnostic = text
        val url = query?.url ?: ""
        showMessage(if (missing) "該当する投稿が見つかりませんでした"
            else "レスを取得できませんでした", text,
            url.takeIf { it.isNotEmpty() }, { openExternalBrowser(url) },
            "閉じる", { exitResults() })
    }

    // Accessed only by the single result worker. Never fetch the full menu per post.
    private var resolvedFiveBoard: BoardCatalog.Board? = null

    private fun openThread(url: String) {
        val current = query
        if (current != null && current.site == CheckerQuery.Site.EDGE && !KyodemoId.legacy(current.board)) {
            val target = KyodemoId.target(url, current.board) ?: return
            val base = PostIndex.openableThreadUrl(url)
            val revision = KyodemoCookieControl.revision()
            worker.execute {
                val original = runCatching {
                    if (current.board.startsWith("5_")) {
                        val code = KyodemoId.path(current.board)
                        val source = resolvedFiveBoard?.takeIf { it.code == code }
                            ?: BoardMenu.fetch().asSequence().flatMap { it.boards.asSequence() }
                                .firstOrNull { it.code == code }?.also { resolvedFiveBoard = it }
                        val address = source?.address.orEmpty()
                        ArchiveOriginalLink.kyodemo5ch(base, code, address).takeUnless { it == base }.orEmpty()
                    } else ArchiveOriginalLink.resolveOther(base)
                }.getOrDefault("")
                runOnUiThread {
                    if (isFinishing || isDestroyed || query !== current) return@runOnUiThread
                    if (!hasWindowFocus() || revision != KyodemoCookieControl.revision()) return@runOnUiThread
                    when {
                        original.isEmpty() -> BrowserLauncher.open(this, url)
                        ThreadOpener.validated5chThreadUrl(original).isNotEmpty() ||
                            ThreadOpener.validatedOtherThreadUrl(original).isNotEmpty() ->
                            ThreadOpener.open(this, original.trimEnd('/') + "/" + target.response.orEmpty(), false)
                        else -> BrowserLauncher.open(this, original)
                    }
                }
            }
            return
        }
        ThreadOpener.open(this, url, query?.site == CheckerQuery.Site.EDGE)
    }

    /** Browser-only actions must never bounce back through our own deep links. */
    private fun openExternalBrowser(url: String?) {
        if (url.isNullOrEmpty()) {
            toast("リンクがありません")
            return
        }
        BrowserLauncher.open(this, url)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, "表示中のレスをすべてコピー")
        menu.add(0, 2, 1, "検索結果URLを開く")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            1 -> {
                copyAllVisible()
                true
            }
            2 -> {
                openExternalBrowser(result.sourceUrl.ifEmpty { query?.url ?: "" })
                true
            }
            else -> super.onOptionsItemSelected(item)
        }

    private fun resultUrl(): String {
        if (result.sourceUrl.isNotEmpty()) return result.sourceUrl
        val current = query ?: return ""
        if (current.url.isNotEmpty()) return current.url
        if (current.site == CheckerQuery.Site.HISSI &&
            current.date.isNotEmpty() && current.id.isNotEmpty()
        ) return HissiAdapter.resultUrl(current.board, current.date, current.id)
        return ""
    }

    private fun copyResultUrl() {
        val url = resultUrl()
        if (url.isEmpty()) {
            toast("URLがありません")
            return
        }
        copy(url, false)
    }

    private fun copyWrittenThreads() {
        val value = ThreadSummaryFormatter.format(query, result)
        if (value.isEmpty()) {
            toast("書き込みスレがありません")
            return
        }
        copy(value, false)
    }

    private fun copySearchedId() {
        var id = query?.id ?: ""
        if (id.isNotEmpty()) id = "ID:" +
            id.replaceFirst(Regex("(?i)^ID\\s*[:：]\\s*"), "")
        if (id.isEmpty() && result.posts.isNotEmpty()) {
            id = PostFormatter.id(result.posts[0])
        }
        if (id.isEmpty()) {
            toast("IDが見つかりません")
            return
        }
        copy(id, false)
    }

    private fun copyAllVisible() {
        val builder = StringBuilder()
        val titlesAdded = HashSet<String>()
        val visiblePosts = keywordHits?.mapNotNull { result.posts.getOrNull(it.sourceIndex) } ?: result.posts
        for (post in visiblePosts) {
            if (builder.isNotEmpty()) builder.append("\n\n")
            val key = PostIndex.threadKey(post.link)
            val first = titlesAdded.add(key)
            builder.append(if (first) PostFormatter.withThread(post) else PostFormatter.full(post))
        }
        copy(builder.toString(), false)
    }

    private fun showSavedResult(saved: ResultScreenState.Snapshot) {
        query = saved.query
        result = saved.result
        nextPage = saved.nextPage
        noMorePages = saved.noMorePages
        edgeDiagnostic = saved.edgeDiagnostic
        screenState.snapshot = saved
        rebuildIndexes()
        // Prevent automatic pagination while restoring the initial layout.
        paging = true
        loading = false
        showTabContents(tab)
        updateHeader()
        list.post { paging = false }
    }

    private fun rememberLoadedResult() {
        val current = query ?: return
        if (result.posts.isNotEmpty()) {
            screenState.snapshot = ResultScreenState.Snapshot(current, result, nextPage, noMorePages, edgeDiagnostic)
            SavedSearchResults.saveId(this, screenState.snapshot!!)
        }
    }

    private fun restoreNavigationState(state: Bundle?) {
        if (state == null) return
        tab = state.getInt("result_tab", 0).coerceIn(0, 3)
        previousListTab = state.getInt("previous_list_tab", 0).coerceIn(0, 2)
        keywordExpanded = state.getBoolean("keyword_expanded")
        currentHit = state.getInt("keyword_current_hit", 0)
        analysisCategory = state.getInt("analysis_category", 0).coerceIn(AnalysisDashboard.CATEGORIES.indices)
        analysisFiltered = state.getBoolean("analysis_filtered", false)
        keywordPosition = state.getInt("keyword_position", 0)
        keywordOffset = state.getInt("keyword_offset", 0)
        state.getIntArray("result_positions")?.takeIf { it.size == positions.size }?.copyInto(positions)
        state.getIntArray("result_offsets")?.takeIf { it.size == offsets.size }?.copyInto(offsets)
        backDestination = MainNavigation.hostDestination(state.getString("result_back_destination"))
        enteredViaNavigation = state.getBoolean("result_entered_via_navigation")
        restoreCriteria = PostKeywordFilter.Criteria(
            text = state.getString("filter_text").orEmpty(),
            mode = PostKeywordFilter.Mode.entries.getOrElse(state.getInt("filter_mode")) { PostKeywordFilter.Mode.EXACT },
            ignoreCase = state.getBoolean("filter_case"),
            exclude = state.getString("filter_exclude").orEmpty(),
            field = PostKeywordFilter.Field.entries.getOrElse(state.getInt("filter_field")) { PostKeywordFilter.Field.ALL },
            hour = state.getInt("filter_hour", -1).takeIf { it in 0..23 },
            quarter = state.getInt("filter_quarter", -1).takeIf { it in 0..95 },
            thread = state.getString("filter_thread"),
            linksOnly = state.getBoolean("filter_links"),
            anchorsOnly = state.getBoolean("filter_anchors"),
            analysisWord = state.getString("filter_analysis_word"),
            analysisUrls = state.getStringArrayList("filter_analysis_urls").orEmpty().toSet(),
            priorWords = state.getStringArrayList("filter_prior_words").orEmpty().toSet())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::list.isInitialized) {
            clearTabPreview(previewCompletion)
            rememberTabPosition()
            outState.putInt("result_tab", tab)
            outState.putInt("previous_list_tab", previousListTab)
            outState.putBoolean("keyword_expanded", keywordExpanded)
            outState.putInt("keyword_current_hit", currentHit)
            outState.putInt("analysis_category", analysisCategory)
            outState.putBoolean("analysis_filtered", analysisFiltered)
            outState.putInt("keyword_position", keywordPosition)
            outState.putInt("keyword_offset", keywordOffset)
            outState.putIntArray("result_positions", positions.copyOf())
            outState.putIntArray("result_offsets", offsets.copyOf())
            outState.putString("result_back_destination", backDestination.name)
            outState.putBoolean("result_entered_via_navigation", enteredViaNavigation)
            val filter = restoreCriteria ?: criteria
            outState.putString("filter_text", filter.text)
            outState.putInt("filter_mode", filter.mode.ordinal)
            outState.putBoolean("filter_case", filter.ignoreCase)
            outState.putString("filter_exclude", filter.exclude)
            outState.putInt("filter_field", filter.field.ordinal)
            outState.putInt("filter_hour", filter.hour ?: -1)
            outState.putInt("filter_quarter", filter.quarter ?: -1)
            outState.putString("filter_thread", filter.thread)
            outState.putBoolean("filter_links", filter.linksOnly)
            outState.putBoolean("filter_anchors", filter.anchorsOnly)
            outState.putString("filter_analysis_word", filter.analysisWord)
            outState.putStringArrayList("filter_analysis_urls", ArrayList(filter.analysisUrls))
            outState.putStringArrayList("filter_prior_words", ArrayList(filter.priorWords))
        }
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        MainNavigation.refresh(this)
        if (::list.isInitialized && !isFinishing) MainNavigation.rememberDestination(this, MainNavigation.Destination.RESULT)
        if (::list.isInitialized && !isFinishing &&
            themeAtCreation != AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)) {
            recreate()
        }
    }

    override fun onDestroy() {
        MainNavigation.unregisterResult(this)
        if (::swipeContainer.isInitialized) swipeContainer.callback = null
        clearTabPreview(previewCompletion)
        keywordGeneration++
        keywordTask?.cancel(true)
        analysisTask?.cancel(true)
        if (::analysisImages.isInitialized) analysisImages.close()
        keywordWorker.shutdownNow()
        worker.shutdownNow()
        cleanupWebView(fallbackView)
        super.onDestroy()
    }

    /** Muted reference badge is UI-only, excluded from copied data and name aggregation. */
    private fun displayHeader(post: CheckerResult.Post): CharSequence {
        val header = headerCache.get(post) ?: PostFormatter.header(post).also {
            // Do not retain oversized headers; normal scrolling only needs recent rows.
            if (it.length <= 4096) headerCache.put(post, it)
        }
        if (post.referenceCount <= 0) return header
        val number = leadingPostNumber.matcher(header)
        if (!number.find()) return header
        val at = number.end()
        val mark = "(" + post.referenceCount + ")"
        val span = SpannableString(header.substring(0, at) + mark + header.substring(at))
        val accent = getColor(R.color.accent)
        val secondary = getColor(R.color.text_secondary)
        val mixed = Color.rgb(
            (Color.red(accent) * 55 + Color.red(secondary) * 45) / 100,
            (Color.green(accent) * 55 + Color.green(secondary) * 45) / 100,
            (Color.blue(accent) * 55 + Color.blue(secondary) * 45) / 100
        )
        span.setSpan(ForegroundColorSpan(mixed), at, at + mark.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span.setSpan(RelativeSizeSpan(0.88f), at, at + mark.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return span
    }

    /** Count suffix uses ordinary text color; it is never part of copied data. */
    private fun labelWithCount(label: String, count: Int): CharSequence {
        if (count <= 0) return label
        return countLabelCache.getOrPut(label to count) {
            SpannableString(label + " (" + count + ")").apply {
                setSpan(ForegroundColorSpan(getColor(R.color.text_primary)),
                    label.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    private fun toast(message: String, duration: Int = Toast.LENGTH_SHORT) {
        Toast.makeText(this, message, duration).show()
    }

    /** One set of child references and click handlers per physical list row. */
    private inner class RowBinding(view: LinearLayout) {
        val title = view.findViewById<SelectableResultTextView>(R.id.item_title)
        val subtitle = view.findViewById<SelectableResultTextView>(R.id.item_subtitle)
        val body = view.findViewById<SelectableResultTextView>(R.id.item_body)
        var index = -1
        var page = -1

        init {
            val showActions = View.OnClickListener { showEntryAfterRipple(index) }
            title.setOnClickListener(showActions)
            subtitle.setOnClickListener(showActions)
            body.setOnClickListener(showActions)
            view.minimumHeight = dp(48)
            view.gravity = Gravity.CENTER_VERTICAL
        }
    }

    private inner class RowAdapter : BaseAdapter() {
        override fun getCount(): Int = when (tab) {
            0 -> keywordHits?.size ?: result.posts.size
            1 -> threadRows.size
            2 -> result.names.size
            else -> 0
        }

        override fun getItem(position: Int): Any = position
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(index: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(this@ResultActivity)
                .inflate(R.layout.item_row, parent, false)
            val row = (view.tag as? RowBinding) ?: RowBinding(view as LinearLayout).also { identity ->
                view.tag = identity
            }
            val reused = row.index != index || row.page != tab
            row.index = index
            row.page = tab
            val title = row.title
            val subtitle = row.subtitle
            val body = row.body
            when (tab) {
                0 -> {
                    val source = sourcePostIndex(index)
                    val post = result.posts[source]
                    val sameThread = keywordHits == null && index > 0 && postKeys[index] == postKeys[index - 1]
                    title.visibility = if (sameThread) View.GONE else View.VISIBLE
                    bindResultText(title, highlightKeyword(post.title, PostKeywordFilter.Field.TITLE), reused || keywordHits != null || title.text is Spanned)
                    subtitle.visibility = View.VISIBLE
                    bindResultText(subtitle, highlightKeyword(displayHeader(post), PostKeywordFilter.Field.AUTHOR), reused || keywordHits != null || subtitle.text is Spanned)
                    bindResultText(body, highlightKeyword(post.body, PostKeywordFilter.Field.BODY, keywordHits?.getOrNull(index)?.body), reused || keywordHits != null || body.text is Spanned)
                    body.visibility = View.VISIBLE
                }
                1 -> {
                    title.visibility = View.VISIBLE
                    val entry = threadRows[index]
                    val count = entry.count
                    bindResultText(title, labelWithCount(entry.value, count), reused)
                    subtitle.visibility = View.GONE
                    body.visibility = View.GONE
                }
                else -> {
                    title.visibility = View.VISIBLE
                    val name = result.names[index]
                    val count = nameCounts.getOrDefault(name, 0)
                    bindResultText(title, labelWithCount(name, count), reused)
                    subtitle.visibility = View.GONE
                    body.visibility = View.GONE
                }
            }
            return view
        }
    }
}



