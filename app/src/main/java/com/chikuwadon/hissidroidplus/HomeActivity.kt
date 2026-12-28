package com.chikuwadon.hissidroidplus

import androidx.core.content.edit
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.text.TextWatcher
import android.text.Editable
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.FragmentContainerView
import androidx.lifecycle.Lifecycle
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.min
import kotlin.math.roundToInt

/** Independent search UI with a live and cached official 5ch board menu. */
class HomeActivity : CheckerActivity() {
    private lateinit var board: EditText
    private lateinit var id: EditText
    private lateinit var edge: EditText
    private lateinit var edgeBoard: EditText
    private lateinit var edgeId: EditText
    private lateinit var edgeDateSummary: Button
    private lateinit var hissiAnyDate: CheckBox
    private lateinit var edgeAnyDate: CheckBox
    private val edgeSelected = Calendar.getInstance()
    private lateinit var dateSummary: Button
    private val selected = Calendar.getInstance()
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var prefs: SharedPreferences
    private var searchMotion: WorkIndicator? = null
    private val homeRequests = HomeRequestGate()
    private val busy get() = homeRequests.busy
    private var pendingHomeWork: Future<*>? = null
    private var finishAfterDeepLink = false
    private var boardGroups: List<BoardMenu.Category>? = null
    private var boardSource = ""
    private var themeAtCreation: String? = null
    private lateinit var homeContent: View
    private lateinit var sectionContainer: FragmentContainerView
    private lateinit var sectionBack: OnBackPressedCallback
    private var pendingDestination: MainNavigation.Destination? = null
    private var restoreResultOnResume = false
    private var suppressInitialVisit = false
    private var retainHostForDeepLink = false
    private var hostedSectionsInitialized = false
    var activeDestination = MainNavigation.Destination.HOME
        private set

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppSettings.themeContext(base))
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ThemeColors.color(this@HomeActivity, R.color.surface))
        }
        val area = FrameLayout(this)
        homeContent = layoutInflater.inflate(R.layout.activity_home, area, false)
        area.addView(homeContent, FrameLayout.LayoutParams(-1, -1))
        searchMotion = WorkIndicator(this, morph = true).also {
            area.addView(it, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER))
        }
        Expressive.press(homeContent.findViewById(R.id.search))
        Expressive.press(homeContent.findViewById(R.id.edge_search))
        sectionContainer = FragmentContainerView(this).apply {
            id = R.id.main_section_container
            visibility = View.GONE
        }
        area.addView(sectionContainer, FrameLayout.LayoutParams(-1, -1))
        shell.addView(area, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(shell)
        AppTitle.apply(findViewById(R.id.app_title))
        AppSettings.configureBars(this)
        themeAtCreation = AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)
        MainNavigation.attach(this, shell, MainNavigation.Destination.HOME)
        sectionBack = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val active = supportFragmentManager.findFragmentByTag(activeDestination.name)
                if ((active as? HistoryFragment)?.handleBack() == true) return
                if (!MainNavigation.backToPrevious(this@HomeActivity, activeDestination)) {
                    MainNavigation.exitFromHome(this@HomeActivity)
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, sectionBack)
        MainNavigation.registerHome(this)
        applyInsets()
        board = findViewById(R.id.board)
        id = findViewById(R.id.user_id)
        edge = findViewById(R.id.edge_url)
        findViewById<View>(R.id.choose_network).setOnClickListener { chooseNetwork() }
        edgeBoard = findViewById(R.id.edge_board)
        edgeId = findViewById(R.id.edge_user_id)
        edgeDateSummary = findViewById(R.id.edge_date_summary)
        prefs = getPreferences(MODE_PRIVATE)
        edgeBoard.setText(prefs.getString("edge_board", KyodemoId.DEFAULT_BOARD))
        edgeBoard.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { refreshKyodemoSelection() }
            override fun afterTextChanged(s: Editable?) {}
        })
        refreshKyodemoSelection()
        dateSummary = findViewById(R.id.date_summary)
        hissiAnyDate = findViewById(R.id.hissi_any_date)
        edgeAnyDate = findViewById(R.id.edge_any_date)
        hissiAnyDate.isChecked = prefs.getBoolean("hissi_recent_search", false)
        edgeAnyDate.isChecked = prefs.getBoolean("edge_any_date", false)
        dateSummary.visibility = if (hissiAnyDate.isChecked) View.GONE else View.VISIBLE
        edgeDateSummary.visibility = if (edgeAnyDate.isChecked) View.GONE else View.VISIBLE
        hissiAnyDate.setOnCheckedChangeListener { _, checked ->
            prefs.edit { putBoolean("hissi_recent_search", checked) }
            dateSummary.visibility = if (checked) View.GONE else View.VISIBLE
        }
        edgeAnyDate.setOnCheckedChangeListener { _, checked ->
            prefs.edit { putBoolean("edge_any_date", checked) }
            edgeDateSummary.visibility = if (checked) View.GONE else View.VISIBLE
        }
        board.setText(prefs.getString("board", ""))
        id.setText(prefs.getString("last_id", ""))
        val time = prefs.getLong("last_date", -1L)
        if (time > 0) selected.timeInMillis = time
        refreshDate()
        val savedEdgeDay = prefs.getLong("edge_last_date", -1L)
        if (savedEdgeDay > 0) edgeSelected.timeInMillis = savedEdgeDay
        refreshEdgeDate()
        edgeDateSummary.setOnClickListener {
            CalendarDialog.show(this, LocalDate.of(edgeSelected.get(Calendar.YEAR),
                edgeSelected.get(Calendar.MONTH) + 1, edgeSelected.get(Calendar.DAY_OF_MONTH))) { day ->
                edgeSelected.set(day.year, day.monthValue - 1, day.dayOfMonth)
                prefs.edit { putLong("edge_last_date", edgeSelected.timeInMillis) }
                refreshEdgeDate()
            }
        }
        findViewById<View>(R.id.edge_search).setOnClickListener {
            try {
                val code = edgeBoard.text.toString().trim()
                val user = edgeId.text.toString().trim()
                    .replaceFirst(Regex("(?i)^ID\\s*[:：]\\s*"), "").trim()
                if (!code.matches(Regex("[A-Za-z0-9_]{1,60}"))) {
                    throw IllegalArgumentException("板コードが不正です")
                }
                if (!user.matches(Regex("[A-Za-z0-9+./_-]{1,64}"))) {
                    throw IllegalArgumentException("IDが不正です")
                }
                val date = formatDate(edgeSelected)
                CheckerQuery.validateDate(date)
                prefs.edit {
                    putString("edge_board", code)
                    putString("edge_last_id", user)
                }
                refreshKyodemoSelection()
                cancelHomeWork()
                // Resolve the site's real thread key without intermediate UI.
                openEdgeDirect(code, date, user, edgeAnyDate.isChecked)
            } catch (bad: IllegalArgumentException) {
                toast(bad.message ?: "検索条件が不正です", Toast.LENGTH_LONG)
            }
        }
        fun bindSearch(field: EditText, actionView: View) {
            field.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            field.setOnEditorActionListener { _, action, _ ->
                if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) false
                else {
                    if (actionView.isEnabled) actionView.performClick()
                    true
                }
            }
        }
        bindSearch(edge, findViewById(R.id.open_edge))
        bindSearch(id, findViewById(R.id.search))
        bindSearch(edgeId, findViewById(R.id.edge_search))
        edgeId.setText(prefs.getString("edge_last_id", ""))
        dateSummary.setOnClickListener {
            CalendarDialog.show(this, LocalDate.of(selected.get(Calendar.YEAR),
                selected.get(Calendar.MONTH) + 1, selected.get(Calendar.DAY_OF_MONTH))) { day ->
                selected.set(day.year, day.monthValue - 1, day.dayOfMonth)
                refreshDate()
                prefs.edit { putLong("last_date", selected.timeInMillis) }
            }
        }
        findViewById<View>(R.id.search).setOnClickListener {
            try {
                val query = CheckerQuery.hissi(
                    board.text.toString().trim(), formatDate(selected), id.text.toString().trim()
                )
                prefs.edit {
                    putString("board", query.board)
                    putString("last_id", query.id)
                }
                cancelHomeWork()
                if (hissiAnyDate.isChecked) {
                    searchHissiRecent(query.board, query.id)
                } else if (AppSettings.fiveChKyodemo(this)) {
                    val code = requireNotNull(KyodemoId.fiveBoard(query.board)) { "板コードが不正です" }
                    openEdgeDirect(code, query.date, query.id, false)
                } else {
                    startActivity(Intent(this, ResultActivity::class.java)
                        .putExtra("board", query.board)
                        .putExtra("date", query.date)
                        .putExtra("id", query.id))
                }
            } catch (bad: IllegalArgumentException) {
                toast(bad.message ?: "検索条件が不正です", Toast.LENGTH_LONG)
            }
        }
        findViewById<View>(R.id.open_edge).setOnClickListener {
            try {
                val query = CheckerQuery.parseUrl(edge.text.toString())
                cancelHomeWork()
                startActivity(Intent(this, ResultActivity::class.java)
                    .setData(query.url.toUri()))
            } catch (bad: IllegalArgumentException) {
                toast(bad.message ?: "URLが不正です", Toast.LENGTH_LONG)
            }
        }
        findViewById<View>(R.id.choose_board).setOnClickListener { showBoards() }
        findViewById<View>(R.id.add_favorite).setOnClickListener {
            val current = board.text.toString().trim()
            if (!BoardFavorites.valid(current)) {
                toast("板名を指定してください")
                return@setOnClickListener
            }
            BoardFavorites.add(this, current)
            toast("お気に入りに登録しました")
        }
        findViewById<View>(R.id.show_favorites).setOnClickListener {
            val favorites = BoardFavorites.read(this)
            if (favorites.isEmpty()) {
                toast("お気に入りがありません")
                return@setOnClickListener
            }
            showList("お気に入り", favorites, { index ->
                board.setText(favorites[index])
            }, {
                ThemedMenu.choose(this, "お気に入りをすべて削除しますか？",
                    arrayOf("戻る", "すべて削除"), -1) { choice ->
                    if (choice == 1) BoardFavorites.clear(this)
                }
            })
        }
        val restored = state?.getString("main_destination")
        val explicit = intent.getStringExtra(MainNavigation.EXTRA_DESTINATION)
        val launcher = intent.action == Intent.ACTION_MAIN || (intent.action == null && intent.data == null)
        val requested = restored ?: explicit ?: if (launcher) MainNavigation.lastDestination(this).name else null
        val target = MainNavigation.startDestination(this, requested)
        restoreResultOnResume = target == MainNavigation.Destination.RESULT
        suppressInitialVisit = state == null && intent.action == Intent.ACTION_VIEW &&
            intent.data?.scheme?.equals("hissi", ignoreCase = true) == true
        showDestination(if (restoreResultOnResume) MainNavigation.Destination.HOME else target)
        suppressInitialVisit = false
        if (state == null) handleHissiScheme()
    }

    /** Top-level native sections share one window and navigation bar. */
    fun showDestination(destination: MainNavigation.Destination) {
        if (destination !in MainNavigation.hosted || isFinishing || isDestroyed) return
        if (supportFragmentManager.isStateSaved) {
            pendingDestination = destination
            return
        }
        // A hidden navigation item remains accessible via an explicit result menu or Back.
        val target = destination
        if (target != activeDestination) {
            cancelHomeWork()
            // Clear the outgoing editor before hiding its fragment, including Archive -> Home.
            currentFocus?.clearFocus()
            (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .hideSoftInputFromWindow(homeContent.windowToken, 0)
        }
        pendingDestination = null
        val manager = supportFragmentManager
        if (!hostedSectionsInitialized || target != activeDestination) {
            val transaction = manager.beginTransaction().setReorderingAllowed(true)
            for (section in MainNavigation.hosted.filter { it != MainNavigation.Destination.HOME }) {
                val fragment = manager.findFragmentByTag(section.name)
                if (section == target) {
                    val screen = fragment ?: when (section) {
                        MainNavigation.Destination.ARCHIVE -> ArchiveFragment()
                        MainNavigation.Destination.HISTORY -> HistoryFragment()
                        MainNavigation.Destination.FAVORITES -> FavoritesFragment()
                        MainNavigation.Destination.SETTINGS -> SettingsFragment()
                        else -> error("Unsupported hosted section: $section")
                    }
                    if (fragment == null) transaction.add(R.id.main_section_container, screen, section.name)
                    else transaction.show(screen)
                    transaction.setMaxLifecycle(screen, Lifecycle.State.RESUMED)
                } else if (fragment != null) {
                    transaction.hide(fragment)
                    transaction.setMaxLifecycle(fragment, Lifecycle.State.STARTED)
                }
            }
            transaction.commitNow()
            hostedSectionsInitialized = true
        }
        activeDestination = target
        if (!restoreResultOnResume && !suppressInitialVisit) MainNavigation.rememberDestination(this, target)
        searchMotion?.show(busy && target == MainNavigation.Destination.HOME)
        homeContent.visibility = if (target == MainNavigation.Destination.HOME) View.VISIBLE else View.GONE
        sectionContainer.visibility = if (target == MainNavigation.Destination.HOME) View.GONE else View.VISIBLE
        MainNavigation.setSelected(this, target)
        androidx.core.view.ViewCompat.requestApplyInsets(findViewById(android.R.id.content))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("main_destination", activeDestination.name)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(newIntent: Intent) {
        super.onNewIntent(newIntent)
        cancelHomeWork()
        setIntent(newIntent)
        restoreResultOnResume = false
        if (newIntent.action == Intent.ACTION_VIEW &&
            newIntent.data?.scheme?.equals("hissi", ignoreCase = true) == true) {
            retainHostForDeepLink = true
            handleHissiScheme()
        } else {
            showDestination(MainNavigation.hostDestination(newIntent.getStringExtra(MainNavigation.EXTRA_DESTINATION)))
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        pendingDestination?.let { showDestination(it) }
        if (restoreResultOnResume) {
            restoreResultOnResume = false
            MainNavigation.navigate(this, MainNavigation.Destination.RESULT)
        }
    }

    private fun toast(message: String, duration: Int = Toast.LENGTH_SHORT) {
        Toast.makeText(this, message, duration).show()
    }

    private fun formatDate(calendar: Calendar): String = String.format(
        Locale.ROOT, "%04d%02d%02d", calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH)
    )

    /** ChMate custom URL: hissi:{host}/{board}/{id}[?date=YYYYMMDD]. */
    private fun handleHissiScheme() {
        val inbound = intent
        if (inbound?.action != Intent.ACTION_VIEW ||
            inbound.data?.scheme?.equals("hissi", ignoreCase = true) != true
        ) return
        try {
            val request = HissiScheme.parse(inbound.dataString)
            if (request.site == CheckerQuery.Site.EDGE) {
                setKyodemoBoard(request.board)
                edgeId.setText(request.id)
                val anyDate = request.date.isEmpty()
                edgeAnyDate.isChecked = anyDate
                finishAfterDeepLink = true
                val day = if (anyDate)
                    LocalDate.now(ZoneId.of("Asia/Tokyo")).format(DateTimeFormatter.BASIC_ISO_DATE)
                else request.date
                openEdgeDirect(request.board, day, request.id, anyDate)
            } else {
                board.setText(request.board)
                id.setText(request.id)
                if (request.date.isEmpty()) {
                    hissiAnyDate.isChecked = true
                    finishAfterDeepLink = true
                    searchHissiRecent(request.board, request.id)
                } else {
                    hissiAnyDate.isChecked = false
                    if (AppSettings.fiveChKyodemo(this)) {
                        val code = requireNotNull(KyodemoId.fiveBoard(request.board)) { "板コードが不正です" }
                        finishAfterDeepLink = true
                        openEdgeDirect(code, request.date, request.id, false)
                        return
                    }
                    startActivity(Intent(this, ResultActivity::class.java)
                        .putExtra(ResultActivity.EXTRA_CONNECTED_ORIGIN, !AppSettings.standalone(this))
                        .putExtra("board", request.board)
                        .putExtra("date", request.date)
                        .putExtra("id", request.id))
                    if (!retainHostForDeepLink) finish()
                }
            }
        } catch (bad: IllegalArgumentException) {
            toast(bad.message ?: "hissiリンクが不正です", Toast.LENGTH_LONG)
        }
    }

    private fun refreshDate() {
        dateSummary.text = formatDisplayDate(selected)
    }

    private fun refreshEdgeDate() {
        edgeDateSummary.text = formatDisplayDate(edgeSelected)
    }

    private fun formatDisplayDate(calendar: Calendar): String = String.format(
        Locale.JAPAN, "%04d年%02d月%02d日  ▾",
        calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1,
        calendar.get(Calendar.DAY_OF_MONTH)
    )

    // UI-thread ownership. Canceling an operation also invalidates callbacks
    // already posted to the main queue; interruption alone is insufficient.
    private fun cancelHomeWork() {
        homeRequests.invalidate()
        searchMotion?.show(false)
        pendingHomeWork?.cancel(true)
        pendingHomeWork = null
        finishAfterDeepLink = false
        retainHostForDeepLink = false
    }

    private fun completeHomeWork(request: Long): Boolean {
        if (!homeRequests.finish(request)) return false
        searchMotion?.show(false)
        pendingHomeWork = null
        return !isFinishing && !isDestroyed
    }

    /** Seven one-day lookups at most. Never traverse the whole archive. */
    private fun searchHissiRecent(code: String, user: String) {
        if (busy) return
        val useKyodemo = AppSettings.fiveChKyodemo(this)
        val kyodemoBoard = if (useKyodemo) requireNotNull(KyodemoId.fiveBoard(code)) { "板コードが不正です" } else null
        val revision = KyodemoCookieControl.revision()
        val request = homeRequests.begin()
        searchMotion?.show(true)
        toast("5chの直近7日を検索中…")
        pendingHomeWork = worker.submit {
            var prefetched: ResultRepository.ResolvedEdge? = null
            val found = try {
                HissiRecentSearch.find(
                code, user, LocalDate.now(ZoneId.of("Asia/Tokyo"))
            ) { boardName, day, idValue ->
                if (kyodemoBoard != null) {
                    KyodemoCookieControl.requireCurrent(revision)
                    val query = KyodemoId.search(kyodemoBoard, idValue, day)
                    val check = EdgeAdapter().loadForVerification(query)
                    KyodemoCookieControl.requireCurrent(revision)
                    // Only the parser's explicit no-ID response is a confirmed miss.
                    // Unknown markup, unavailable boards and retry notices stop the lookup.
                    if (check.noMatchingId) return@find false
                    check.edgeRetryNotice?.let { throw IOException(it) }
                    if (check.posts.isEmpty()) {
                        throw IOException("取得ページの形式を確認できませんでした")
                    }
                    val matched = check.posts.any { EdgeSearchValidation.matches(it, day, idValue) }
                    if (matched) prefetched = ResultRepository.ResolvedEdge(query, check, revision)
                    return@find matched
                }
                val url = HissiAdapter.resultUrl(boardName, day, idValue)
                val html = HttpTransport.getForVerification(url, Charset.forName("Shift_JIS"))
                val check = HissiAdapter.parse(html, url)
                if (check.posts.isEmpty() && check.reportedPostCount < 0) {
                    throw IOException("取得ページの形式を確認できませんでした")
                }
                check.posts.isNotEmpty() || check.reportedPostCount > 0
                }
            } catch (failure: Exception) {
                HissiRecentSearch.Result(null, failure.message ?: "通信・解析エラー", 0)
            }
            runOnUiThread {
                if (!completeHomeWork(request)) return@runOnUiThread
                if (found.day != null) {
                    if (kyodemoBoard != null) {
                        if (revision != KyodemoCookieControl.revision()) {
                            toast("セッションが変更されました。再検索してください")
                            return@runOnUiThread
                        }
                        val resolved = requireNotNull(prefetched)
                        val token = EdgeResultTransfer.shared.offer(resolved)
                        if (token != null) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                            { EdgeResultTransfer.shared.expire(token) }, EdgeResultTransfer.TTL_MILLIS)
                        startActivity(Intent(this, ResultActivity::class.java)
                            .setData(resolved.query.url.toUri())
                            .putExtra(ResultActivity.EXTRA_EDGE_TRANSFER, token)
                            .putExtra(ResultActivity.EXTRA_VERIFY_EDGE_SEARCH_DATE, true)
                            .putExtra(ResultActivity.EXTRA_CONNECTED_ORIGIN, finishAfterDeepLink && !AppSettings.standalone(this)))
                        if (finishAfterDeepLink && !retainHostForDeepLink) finish()
                        return@runOnUiThread
                    }
                    startActivity(Intent(this, ResultActivity::class.java)
                        .putExtra(ResultActivity.EXTRA_CONNECTED_ORIGIN, finishAfterDeepLink && !AppSettings.standalone(this))
                        .putExtra("board", code)
                        .putExtra("date", found.day)
                        .putExtra("id", user))
                    if (finishAfterDeepLink && !retainHostForDeepLink) finish()
                } else if (found.error != null) {
                    toast("検索を完了できませんでした（" + found.checkedDays +
                        "日目）: " + found.error, Toast.LENGTH_LONG)
                } else {
                    toast("直近7日間に該当する投稿は見つかりませんでした", Toast.LENGTH_LONG)
                }
            }
        }
    }

    private fun refreshKyodemoSelection() {
        val code = edgeBoard.text.toString().trim()
        val service = KyodemoOtherBoards.serviceFor(code)
        val network = when {
            code == KyodemoId.DEFAULT_BOARD -> "エッヂ"
            code.startsWith("5_") -> "5ch"
            service != null -> service.label
            else -> "掲示板未判定"
        }
        val savedLabel = prefs.getString("edge_selected_label", "").orEmpty()
        val label = if (prefs.getString("edge_selected_label_code", "") == code && savedLabel.isNotBlank())
            savedLabel else service?.let { s ->
                KyodemoOtherBoards.knownBoards(s).firstOrNull { it.code == code }?.name
            } ?: OtherBoardSelection.allFavorites(this).firstOrNull { it.code == code }?.label ?: code
        findViewById<Button>(R.id.choose_network).text = getString(R.string.network_board_value, network, label)
    }

    private fun setKyodemoBoard(code: String, label: String? = null) {
        prefs.edit {
            putString("edge_board", code)
            putString("edge_selected_label_code", code)
            putString("edge_selected_label", label.orEmpty())
        }
        edgeBoard.setText(code)
        refreshKyodemoSelection()
    }

    private fun chooseNetwork() {
        val networks = KyodemoOtherBoards.services
        val favorites = OtherBoardSelection.allFavorites(this)
        val labels = listOf("エッヂ", "5ch（上の板コードを使用）") +
            networks.map { it.label } + favorites.map { "★ " + OtherBoardSelection.displayLabel(it) }
        showList("ビュアデモ · 掲示板", labels, { index ->
            when {
                index == 0 -> setKyodemoBoard(KyodemoId.DEFAULT_BOARD, "エッヂ")
                index == 1 -> {
                    val code = KyodemoId.fiveBoard(board.text.toString().trim())
                    if (code != null) setKyodemoBoard(code, board.text.toString().trim())
                    else toast("先に5chの板を選択してください")
                }
                index - 2 < networks.size -> chooseKyodemoBoard(networks[index - 2], emptyList())
                else -> favorites[index - 2 - networks.size].let { setKyodemoBoard(it.code, it.label) }
            }
        }, null)
    }

    private fun chooseKyodemoBoard(service: KyodemoOtherBoards.Service, parents: List<String>) {
        if (busy) return
        val category = parents.lastOrNull() ?: service.root
        val request = homeRequests.begin()
        searchMotion?.show(true)
        val revision = KyodemoCookieControl.revision()
        toast("板一覧を取得中…")
        pendingHomeWork = worker.submit {
            val menu = runCatching { KyodemoOtherBoards.fetch(service, category) }.getOrNull()
            runOnUiThread {
                if (!completeHomeWork(request) || revision != KyodemoCookieControl.revision()) return@runOnUiThread
                if (menu == null || (menu.boards.isEmpty() && menu.categories.isEmpty())) {
                    toast("板一覧を取得できませんでした")
                    return@runOnUiThread
                }
                val children = menu.categories.filter { it.code !in parents && it.code != service.root }
                val names = children.map { it.label + "  ›" } + menu.boards.map { it.toString() }
                showList(service.label, names, { index ->
                    if (index < children.size) chooseKyodemoBoard(service, parents + children[index].code)
                    else menu.boards[index - children.size].let { setKyodemoBoard(KyodemoId.fromPath(it.code), it.name) }
                }, {
                    if (parents.isEmpty()) chooseNetwork() else chooseKyodemoBoard(service, parents.dropLast(1))
                })
            }
        }
    }

    private fun openEdgeDirect(code: String, date: String, user: String, anyDate: Boolean) {
        if (busy) return
        if (!KyodemoId.legacy(code)) {
            val query = KyodemoId.search(code, user, date.takeUnless { anyDate })
            startActivity(Intent(this, ResultActivity::class.java)
                .setData(query.url.toUri())
                .putExtra(ResultActivity.EXTRA_VERIFY_EDGE_SEARCH_DATE, !anyDate && code.startsWith("5_"))
                .putExtra(ResultActivity.EXTRA_CONNECTED_ORIGIN, finishAfterDeepLink && !AppSettings.standalone(this)))
            if (finishAfterDeepLink && !retainHostForDeepLink) finish()
            return
        }
        val request = homeRequests.begin()
        searchMotion?.show(true)
        toast("エッヂのIDを検索中…")
        pendingHomeWork = worker.submit {
            try {
                val url = if (anyDate) EdgeSearchLink.searchUrlAnyDate(code, user)
                    else EdgeSearchLink.searchUrl(code, date, user)
                val revision = KyodemoCookieControl.revision()
                val html = HttpTransport.get(url, StandardCharsets.UTF_8)
                val matches = EdgeSearchResults.parse(
                    html, url, code, if (anyDate) null else date, user
                )
                val resolved = if (anyDate) null
                    else EdgeCandidateSelection.selectWithResult(matches, date, user, revision)
                val ready = if (anyDate) matches.firstOrNull()?.checkerUrl else resolved?.query?.url
                val noMatches = matches.isNotEmpty() && ready == null
                runOnUiThread {
                    if (!completeHomeWork(request)) return@runOnUiThread
                    if (revision != KyodemoCookieControl.revision()) {
                        toast("ビュアデモの連携状態が変更されました。再度検索してください", Toast.LENGTH_LONG)
                        return@runOnUiThread
                    }
                    if (ready != null) {
                        val token = resolved?.let { EdgeResultTransfer.shared.offer(it) }
                        if (token != null) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                            { EdgeResultTransfer.shared.expire(token) }, EdgeResultTransfer.TTL_MILLIS)
                        startActivity(Intent(this, ResultActivity::class.java)
                            .setData(ready.toUri())
                            .putExtra(ResultActivity.EXTRA_EDGE_TRANSFER, token)
                            .putExtra(ResultActivity.EXTRA_CONNECTED_ORIGIN, finishAfterDeepLink && !AppSettings.standalone(this))
                            .putExtra(ResultActivity.EXTRA_VERIFY_EDGE_SEARCH_DATE, !anyDate))
                        if (finishAfterDeepLink && !retainHostForDeepLink) finish()
                    } else {
                        toast(if (noMatches)
                            "指定した日付・IDに一致する投稿はありません"
                        else if (anyDate)
                            "該当するIDの投稿が見つかりませんでした"
                        else
                            "指定した日付・IDの投稿が見つかりませんでした",
                            Toast.LENGTH_LONG)
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (completeHomeWork(request)) {
                        toast("検索に失敗しました: " +
                            (error.message ?: "通信エラー"), Toast.LENGTH_LONG)
                    }
                }
            }
        }
    }

    private fun showBoards() {
        if (busy) return
        boardGroups?.takeIf { it.isNotEmpty() }?.let {
            showCategories(it, boardSource)
            return
        }
        val request = homeRequests.begin()
        searchMotion?.show(true)
        pendingHomeWork = worker.submit {
            var groups: List<BoardMenu.Category>? = null
            var origin = "保存済みの5ch公式メニュー"
            try {
                openFileInput("bbsmenu_5ch.json").use {
                    groups = BoardMenu.parseJson(readCached(it))
                }
            } catch (_: Exception) {}
            if (groups.isNullOrEmpty()) {
                try {
                    openFileInput("bbsmenu_5ch.html").use {
                        groups = BoardMenu.parseHtml(readCached(it))
                    }
                } catch (_: Exception) {}
            }
            if (groups.isNullOrEmpty()) {
                groups = fetchOfficialMenu()
                origin = "5ch公式メニュー（最新取得）"
            }
            if (groups.isNullOrEmpty()) {
                // Generated independently from the public official 5ch menu.
                try {
                    InputStreamReader(assets.open("offline_boards.tsv"),
                        StandardCharsets.UTF_8).use {
                        groups = BoardMenu.parseOfflineSnapshot(it)
                        origin = "内蔵板一覧（5ch公式メニューの保存版）"
                    }
                } catch (_: Exception) {}
            }
            val ready = groups
            val label = origin
            runOnUiThread {
                if (!completeHomeWork(request)) return@runOnUiThread
                if (ready.isNullOrEmpty()) {
                    toast("板一覧を取得できませんでした。通信環境をご確認ください。板名は直接入力できます",
                        Toast.LENGTH_LONG)
                    return@runOnUiThread
                }
                boardGroups = ready
                boardSource = label
                showCategories(ready, label)
            }
        }
    }

    private fun fetchOfficialMenu(): List<BoardMenu.Category>? {
        try {
            val json = HttpTransport.get(BoardMenu.JSON_URL, StandardCharsets.UTF_8)
            val groups = BoardMenu.parseJson(json)
            if (groups.isNotEmpty()) {
                openFileOutput("bbsmenu_5ch.json", MODE_PRIVATE).use {
                    it.write(json.toByteArray(StandardCharsets.UTF_8))
                }
                deleteFile("bbsmenu_5ch.html")
                return groups
            }
        } catch (_: Exception) {}
        try {
            val html = HttpTransport.get(BoardMenu.HTML_URL, StandardCharsets.UTF_8)
            val groups = BoardMenu.parseHtml(html)
            if (groups.isNotEmpty()) {
                openFileOutput("bbsmenu_5ch.html", MODE_PRIVATE).use {
                    it.write(html.toByteArray(StandardCharsets.UTF_8))
                }
                deleteFile("bbsmenu_5ch.json")
                return groups
            }
        } catch (_: Exception) {}
        return null
    }

    private fun refreshBoards() {
        if (busy) return
        val request = homeRequests.begin()
        searchMotion?.show(true)
        toast("5ch公式メニューを更新中…")
        pendingHomeWork = worker.submit {
            val latest = fetchOfficialMenu()
            runOnUiThread {
                if (!completeHomeWork(request)) return@runOnUiThread
                if (!latest.isNullOrEmpty()) {
                    boardGroups = latest
                    boardSource = "5ch公式メニュー（更新済み）"
                    showCategories(latest, boardSource)
                } else {
                    toast("更新できませんでした。保存済み一覧を表示します", Toast.LENGTH_LONG)
                    boardGroups?.let { showCategories(it, boardSource) }
                }
            }
        }
    }

    private fun readCached(input: InputStream): String =
        String(HttpResponseReader.read(input, 4 * 1024 * 1024, -1), StandardCharsets.UTF_8)

    private fun showCategories(groups: List<BoardMenu.Category>, source: String) {
        val labels = groups.map { it.name + "  （" + it.boards.size + "）" }
        showList("カテゴリを選択\n" + source, labels,
            { index -> showCategory(groups, source, index) }, null, true,
            search = { showBoardSearch(groups, source) })
    }

    private fun showCategory(groups: List<BoardMenu.Category>, source: String, index: Int) {
        val category = groups[index]
        val labels = category.boards.map { it.toString() }
        showList(category.name + "  ·  " + labels.size + "板", labels,
            { position -> board.setText(category.boards[position].code) },
            { showCategories(groups, source) }, search = { showBoardSearch(groups, source) })
    }

    private fun showBoardSearch(groups: List<BoardMenu.Category>, source: String) {
        BoardSearchDialog.show(this, groups, { showCategories(groups, source) }) { entry ->
            board.setText(entry.code)
        }
    }

    /** Scrollable centered dialog, never a bottom sheet. */
    private fun showList(
        title: String, labels: List<String>, pick: (Int) -> Unit,
        back: (() -> Unit)?, refresh: Boolean = false, search: (() -> Unit)? = null
    ) {
        if (isFinishing || isDestroyed) return
        val panel = ThemedMenu.formPanel(this).apply { setPadding(0, 0, 0, 0) }
        val titleRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        panel.addView(titleRow)
        val heading = ThemedMenu.formTitle(this, title).apply {
            setPadding(dp(18), dp(17), 0, dp(11))
        }
        titleRow.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        val searchIcon = search?.let {
            BoardSearchDialog.icon(this).also { icon ->
                titleRow.addView(icon, LinearLayout.LayoutParams(dp(48), dp(48)))
            }
        }
        val update = TextView(this).apply {
            text = "⟳"
            contentDescription = "5ch公式メニューを手動更新"
            textSize = 26f
            setTextColor(getColor(R.color.accent))
            gravity = Gravity.CENTER
            visibility = if (refresh) View.VISIBLE else View.GONE
        }
        titleRow.addView(update, LinearLayout.LayoutParams(dp(54), dp(54)))
        TouchFeedback.foreground(update, 12)
        val list = ListView(this).apply {
            divider = ThemeColors.color(this@HomeActivity, R.color.divider).toDrawable()
            dividerHeight = dp(1)
            selector = TouchFeedback.listSelector(this@HomeActivity)
        }
        val adapter = object : ArrayAdapter<String>(
            this, android.R.layout.simple_list_item_1, labels
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                return (super.getView(position, convertView, parent) as TextView).apply {
                    setTextColor(getColor(R.color.text_primary))
                    textSize = 14f
                    minHeight = dp(49)
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(18), dp(8), dp(14), dp(8))
                }
            }
        }
        list.adapter = adapter
        panel.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        val close = TextView(this).apply {
            text = if (back == null) "閉じる" else "カテゴリに戻る"
            textSize = 14f
            setTextColor(getColor(R.color.accent))
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(dp(18), 0, dp(18), 0)
            height = dp(52)
        }
        panel.addView(close)
        TouchFeedback.foreground(close, 10)
        val dialog = AlertDialog.Builder(this).create().apply {
            setView(panel)
            create()
            show()
            window?.apply {
                setBackgroundDrawableResource(android.R.color.transparent)
                setGravity(Gravity.CENTER)
                setLayout(min(resources.displayMetrics.widthPixels - dp(34), dp(540)),
                    min((resources.displayMetrics.heightPixels * 0.77f).toInt(), dp(700)))
            }
        }
        searchIcon?.setOnClickListener {
            dialog.dismiss()
            search?.invoke()
        }
        update.setOnClickListener {
            dialog.dismiss()
            refreshBoards()
        }
        list.setOnItemClickListener { _, _, position, _ ->
            dialog.dismiss()
            pick(position)
        }
        close.setOnClickListener {
            dialog.dismiss()
            back?.invoke()
        }
    }

    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).roundToInt()

    private fun applyInsets() {
        applyContentInsets(findViewById(android.R.id.content), resizeForIme = true)
    }

    override fun onResume() {
        super.onResume()
        MainNavigation.refresh(this)
        if (!isFinishing && themeAtCreation != AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)) {
            recreate()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            (supportFragmentManager.findFragmentByTag(MainNavigation.Destination.ARCHIVE.name) as? ArchiveFragment)?.trimMemory()
        }
    }

    override fun onStop() {
        cancelHomeWork()
        super.onStop()
    }

    override fun onDestroy() {
        cancelHomeWork()
        MainNavigation.unregisterHome(this)
        worker.shutdownNow()
        super.onDestroy()
    }
}
