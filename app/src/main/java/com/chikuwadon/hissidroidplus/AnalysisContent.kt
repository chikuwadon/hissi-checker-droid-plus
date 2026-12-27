package com.chikuwadon.hissidroidplus

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/** Rendering is category-scoped; aggregate data is reused across selections. */
internal class AnalysisContent(
    private val activity: ResultActivity,
    private val summary: PostAnalysis.Summary,
    private val detail: PostAnalysis.Detail,
    private val posts: List<CheckerResult.Post>,
    private val titles: Map<String, String>,
    private val onCategory: (Int) -> Unit,
    private val onFilter: (PostKeywordFilter.Criteria) -> Unit,
    private val base: PostKeywordFilter.Criteria,
    private val onPost: (Int) -> Unit
) {
    private fun dp(n: Int) = MainNavigation.dp(activity, n)
    private val accent = activity.getColor(R.color.accent)
    private val muted = activity.getColor(R.color.text_secondary)
    private val primary = activity.getColor(R.color.text_primary)
    private val threads = summary.threadCounts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    private val histogramLabels = listOf("0～20", "21～50", "51～100", "101～200", "201～500", "501以上")
    private val cumulative = summary.hourly.runningFold(0) { total, count -> total + count }.drop(1)
    private val average = AnalysisFormat.decimal(if (summary.acquired == 0) null else summary.characters.toDouble() / summary.acquired)
    private val threadSegments = PostAnalysis.threadSegments(threads.map { it.value }, summary.unknownThread)
    private fun column() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private fun text(value: String, size: Float = 14f, color: Int = primary) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(color)
        setPadding(0, dp(3), 0, dp(3))
    }
    private fun heading(value: String) = AnalysisUi.heading(activity, value)
    private fun card(parent: LinearLayout, title: String, body: LinearLayout.() -> Unit) {
        parent.addView(AnalysisUi.panel(activity).apply {
            if (title.isNotEmpty()) addView(heading(title))
            body()
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
    }
    private fun LinearLayout.note(value: String) { addView(text(value, 12f, muted)) }
    private fun LinearLayout.action(value: String, task: () -> Unit) {
        addView(ThemedMenu.formAction(activity, value).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setOnClickListener { task() }
        }, LinearLayout.LayoutParams(-1, -2))
    }
    private fun LinearLayout.metricGrid(items: List<Pair<String, String>>) {
        for (pair in items.chunked(2)) addView(LinearLayout(activity).apply {
            pair.forEach { (label, value) ->
                addView(column().apply {
                    setPadding(dp(6), dp(6), dp(6), dp(8))
                    addView(text(label, 12f, muted))
                    addView(text(value, 24f, accent).apply {
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        fontFeatureSettings = "tnum"
                    })
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }
            if (pair.size == 1) addView(View(activity), LinearLayout.LayoutParams(0, 0, 1f))
        })
    }
    private fun LinearLayout.valueRows(items: List<Pair<String, String>>) {
        items.forEach { (label, value) ->
            addView(LinearLayout(activity).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(text(label, 13f, muted), LinearLayout.LayoutParams(0, -2, 1f))
                addView(text(value).apply { gravity = Gravity.END; fontFeatureSettings = "tnum" },
                    LinearLayout.LayoutParams(-2, -2))
            }, LinearLayout.LayoutParams(-1, -2))
        }
    }
    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(4).toFloat()
    }
    private fun LinearLayout.bars(items: List<Pair<String, Int>>, total: Int? = null,
        onClick: ((Int) -> Unit)? = null) {
        if (items.isEmpty()) { note("該当なし"); return }
        val maximum = (total ?: items.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
        items.forEachIndexed { index, (label, count) ->
            addView(column().apply {
                setPadding(0, dp(5), 0, dp(5))
                addView(LinearLayout(activity).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(text(label).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END },
                        LinearLayout.LayoutParams(0, -2, 1f))
                    addView(text(if (total == null) "$count" else "${count}件  ${AnalysisFormat.percent(count, total)}",
                        13f, muted).apply { fontFeatureSettings = "tnum" })
                })
                addView(LinearLayout(activity).apply {
                    background = rounded(ThemeColors.color(activity, R.color.divider))
                    if (count > 0) addView(View(activity).apply { background = rounded(accent) },
                        LinearLayout.LayoutParams(0, -1, count.toFloat()))
                    if (maximum > count) addView(View(activity), LinearLayout.LayoutParams(0, -1, (maximum-count).toFloat()))
                }, LinearLayout.LayoutParams(-1, dp(9)))
                if (onClick != null) {
                    minimumHeight = dp(48)
                    TouchFeedback.foreground(this)
                    isFocusable = true
                    setOnClickListener { onClick(index) }
                }
            })
        }
    }
    private fun LinearLayout.hourly(cum: Boolean, interactive: Boolean) {
        val values = if (cum) cumulative else summary.hourly
        val chart = AnalysisChart(activity, values,
            if (cum) AnalysisChart.Type.CUMULATIVE else AnalysisChart.Type.HOURLY).apply {
            contentDescription = (if (cum) "時刻別累積投稿数" else "時間帯別投稿数") +
                values.mapIndexed { i, n -> "${i}時 $n 件" }.joinToString("、", "。")
            if (interactive) {
                isFocusable = true
                setOnClickListener {
                    val hour = consumeSelectedBin()
                    if (hour != null && summary.hourly[hour] > 0) onFilter(base.copy(hour = hour, quarter = null))
                    else pickHour(false, if (cum) cumulative else null)
                }
            }
        }
        addView(chart)
    }
    private fun pickHour(quarter: Boolean, cumulative: List<Int>? = null) {
        val values = if (quarter) summary.quarterHourCounts else summary.hourly
        val indices = values.indices.filter { values[it] > 0 }
        if (indices.isEmpty()) return
        val labels = indices.map { i ->
            if (quarter) "%02d:%02d / %d件".format(Locale.ROOT, i/4, i%4*15, values[i])
            else "%02d時 / %d件".format(Locale.ROOT, i, values[i]) +
                (cumulative?.let { " / 累積 ${it[i]}件" } ?: "")
        }
        ThemedMenu.choose(activity, "投稿時間帯", labels.toTypedArray(), -1) { which ->
            val i = indices[which]
            onFilter(if (quarter) base.copy(hour = null, quarter = i) else base.copy(hour = i, quarter = null))
        }
    }
    private fun LinearLayout.heatmap(interactive: Boolean) {
        addView(AnalysisChart(activity, summary.quarterHourCounts, AnalysisChart.Type.HEATMAP).apply {
            contentDescription = "15分別投稿密度。横軸0～23時、縦軸00、15、30、45分。" +
                summary.quarterHourCounts.mapIndexed { index, n -> "%02d:%02d %d件".format(Locale.ROOT,index/4,index%4*15,n) }.joinToString("、")
            if (interactive) {
                isFocusable = true
                setOnClickListener {
                    val quarter = consumeSelectedBin()
                    if (quarter != null && summary.quarterHourCounts[quarter] > 0) onFilter(base.copy(hour = null, quarter = quarter))
                    else pickHour(true)
                }
            }
        })
        addView(LinearLayout(activity).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            addView(text("0件  ", 12f, muted))
            for (i in 0..4) addView(View(activity).apply {
                background = rounded(if (i == 0) ThemeColors.color(activity, R.color.divider) else accent)
                alpha = if (i == 0) 1f else .25f + i*.185f
            }, LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginEnd = dp(3) })
            addView(text(" ${summary.quarterHourCounts.maxOrNull() ?: 0}件", 12f, muted))
        })
    }
    private fun LinearLayout.threadChart(interactive: Boolean, anonymous: Boolean = false) {
        val singles = threads.count { it.value == 1 }
        if (threads.size > 5 && singles * 2 >= threads.size) {
            metricGrid(listOf("1件のみのスレッド" to "${singles}件",
                "複数投稿のスレッド" to "${threads.size - singles}件"))
            bars(listOf("1件のみ" to singles, "複数投稿" to threads.filter { it.value > 1 }.sumOf { it.value },
                "所属不明" to summary.unknownThread).filter { it.second > 0 }, summary.acquired)
            return
        }
        val horizontal = activity.resources.configuration.screenWidthDp >= 340 &&
            activity.resources.configuration.fontScale <= 1.25f
        val group = LinearLayout(activity).apply {
            orientation = if (horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        addView(group, LinearLayout.LayoutParams(-1, -2))
        group.addView(AnalysisChart(activity, threadSegments, AnalysisChart.Type.DONUT).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(104), dp(104)).apply {
            if (horizontal) marginEnd = dp(12) else gravity = Gravity.CENTER_HORIZONTAL
        })
        val legend = column()
        group.addView(legend, if (horizontal) LinearLayout.LayoutParams(0, -2, 1f)
            else LinearLayout.LayoutParams(-1, -2))
        threadSegments.forEachIndexed { i, count ->
            if (count == 0) return@forEachIndexed
            val thread = threads.getOrNull(i).takeIf { i < 5 }
            val label = if (i == 6) "所属スレッド不明" else if (thread == null) "その他のスレッド" else
                if (anonymous) "上位${i+1}" else titles[thread.key] ?: "スレッド ${i+1}"
            legend.addView(LinearLayout(activity).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(2), 0, dp(2))
                addView(View(activity).apply { background = GradientDrawable().apply { setColor(AnalysisChart.palette(activity, i)); shape = GradientDrawable.OVAL } },
                    LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(8) })
                addView(text(label).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END },
                    LinearLayout.LayoutParams(0, -2, 1f))
                addView(text("${count}件\n${AnalysisFormat.percent(count, summary.acquired)}", 12f, AnalysisChart.palette(activity, i)).apply {
                    gravity = Gravity.END; fontFeatureSettings = "tnum"
                })
                if (interactive) {
                    minimumHeight = dp(48); isFocusable = true; TouchFeedback.foreground(this)
                    setOnClickListener {
                        if (i == 6) onFilter(base.copy(thread = "")) else if (thread == null) onCategory(3) else onFilter(base.copy(thread = thread.key))
                    }
                }
            })
        }
    }
    fun render(parent: LinearLayout, category: Int) {
        if (summary.acquired == 0) {
            card(parent, "投稿なし") { note("現在の集計範囲に投稿がありません。分析範囲を変更してください。") }
            return
        }
        when (category) {
            0 -> {
                card(parent, "") {
                    metricGrid(listOf("総投稿数" to "${summary.acquired}件", "スレッド" to "${summary.threadCounts.size}件",
                        "平均文字数" to average, "アンカー付き" to AnalysisFormat.percent(summary.anchorPosts, summary.acquired)))
                    if (summary.dated != summary.acquired || summary.unknownThread > 0)
                        note("日時不明 ${summary.acquired-summary.dated}件 / スレッド不明 ${summary.unknownThread}件")
                }
                card(parent, "投稿アクティビティ") {
                    val max = summary.hourly.maxOrNull() ?: 0
                    if (max > 0) note("最多 ${summary.hourly.indexOf(max)}時台 · ${max}件")
                    hourly(false, true)
                    action("投稿活動の詳細 ›") { onCategory(1) }
                }
                card(parent, "スレッド別投稿割合") {
                    threadChart(true)
                    action("スレッドの詳細 ›") { onCategory(3) }
                }
                card(parent, "文章の特徴") {
                    valueRows(listOf("文字数中央値" to AnalysisFormat.decimal(summary.medianCharacters),
                        "URL付き投稿" to "${summary.linkPosts}件", "完全一致重複超過" to "${summary.duplicateBodies}件"))
                    action("文章の詳細 ›") { onCategory(2) }
                }
            }
            1 -> activityPage(parent)
            2 -> writingPage(parent)
            3 -> threadPage(parent)
            4 -> linkPage(parent)
        }
        if ((category == 2 && detail.vocabularyTruncated) || (category == 4 && (detail.vocabularyTruncated || summary.linkDomainsTruncated))) {
            parent.note("集計上限により一部の単語・URL・ドメインを省略しています")
        }
    }
    private fun activityPage(parent: LinearLayout) {
        card(parent, "投稿数の推移") {
            val chart = column()
            val buttons = LinearLayout(activity)
            fun draw(cum: Boolean) {
                chart.removeAllViews()
                chart.hourly(cum, true)
                for (i in 0 until buttons.childCount) {
                    val item = buttons.getChildAt(i) as TextView
                    item.isSelected = (i == 1) == cum
                    item.setTextColor(if (item.isSelected) accent else muted)
                }
            }
            listOf("時間帯別", "累積").forEachIndexed { i, label ->
                buttons.addView(ThemedMenu.formButton(activity, label, false).apply {
                    setOnClickListener { draw(i == 1); Expressive.selected(this) }
                }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = if (i == 0) dp(4) else 0 })
            }
            addView(buttons); addView(chart); draw(false)
            note("日時判明 ${summary.dated}件 / 不明 ${summary.acquired-summary.dated}件")
            note("表示日時基準 · グラフをタップして投稿を絞り込み")
        }
        card(parent, "投稿密度") {
            heatmap(true)
            note("15分区間 · タップして絞り込み")
            addView(heading("最大投稿密度"))
            bars(listOf(5, 15, 30, 60).zip(summary.maximumWindowCounts).map { (m,n) -> "${m}分間" to n })
            note("移動時間窓で集計（終了時刻を含まない）")
        }
        card(parent, "投稿間隔") {
            metricGrid(listOf("最短" to AnalysisFormat.duration(summary.shortestIntervalSeconds),
                "中央値" to AnalysisFormat.duration(summary.medianIntervalSeconds),
                "平均" to AnalysisFormat.duration(summary.averageIntervalSeconds),
                "最長" to AnalysisFormat.duration(summary.longestIntervalSeconds)))
            valueRows(listOf("第1四分位" to AnalysisFormat.duration(summary.firstIntervalQuartile),
                "第3四分位" to AnalysisFormat.duration(summary.thirdIntervalQuartile)))
            note("最初 ${summary.first?.toString()?.replace('T',' ') ?: "不明"}")
            note("最後 ${summary.last?.toString()?.replace('T',' ') ?: "不明"}")
        }
        card(parent, "タイムライン") {
            note("日時判明 ${detail.timeline.size}件")
            paged(detail.timeline, 12) { entry ->
                val post = posts[entry.sourceIndex]
                column().apply {
                    minimumHeight = dp(48)
                    setPadding(0, dp(5), 0, dp(5))
                    addView(text("${entry.time.toString().replace('T', ' ')}  ·  ${post.title.ifBlank { if (post.link.isBlank()) "所属不明" else "タイトル未取得" }}", 12f, muted).apply {
                        maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                    })
                    addView(text(post.body.replace('\n', ' ').take(220).ifBlank { "本文なし" }).apply {
                        maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                    })
                    TouchFeedback.foreground(this)
                    isFocusable = true
                    setOnClickListener { onPost(entry.sourceIndex) }
                }
            }
        }
    }
    private fun writingPage(parent: LinearLayout) {
        card(parent, "") {
            var cloud = true
            var deduplicated = false
            var expanded = false
            var byPosts = false
            fun showWords() {
                removeAllViews()
                addView(LinearLayout(activity).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(heading("頻出単語"), LinearLayout.LayoutParams(0, -2, 1f))
                    addView(AppBar.action(activity, AppBar.Icon.MORE, "頻出単語の表示設定").apply {
                        setOnClickListener {
                            ThemedMenu.choose(activity, "頻出単語の表示", arrayOf(
                                if (cloud) "ランキングに切替" else "ワードクラウドに切替",
                                if (deduplicated) "全投稿で集計" else "完全一致重複を除外",
                                if (byPosts) "出現回数で集計" else "出現投稿数で集計"), -1) {
                                when (it) { 0 -> cloud = !cloud; 1 -> deduplicated = !deduplicated; 2 -> byPosts = !byPosts }
                                expanded = false
                                showWords()
                            }
                        }
                    }, LinearLayout.LayoutParams(dp(48), dp(48)))
                })
                val source = if (byPosts) {
                    if (deduplicated) detail.uniqueWordPosts else detail.wordPosts
                } else if (deduplicated) detail.uniqueExpressions else detail.expressions
                val entries = source.take(if (expanded) 100 else 24)
                note((if (deduplicated) "重複除外" else "全投稿") + " / " +
                    (if (byPosts) "出現投稿数" else "出現回数") + " · タップで本文の文字列検索")
                fun select(i: Int) {
                    onFilter(base.copy(text = entries[i].first, mode = PostKeywordFilter.Mode.EXACT,
                        field = PostKeywordFilter.Field.BODY, ignoreCase = true))
                }
                if (entries.isEmpty()) note("集計対象の単語がありません")
                else if (cloud) {
                    val words = android.text.SpannableStringBuilder()
                    val max = entries.first().second.coerceAtLeast(1)
                    entries.forEachIndexed { i, (word, count) ->
                        if (i > 0) words.append("　")
                        val start = words.length
                        words.append(word)
                        val size = 14 + (24 * kotlin.math.sqrt(count.toDouble() / max)).toInt()
                        words.setSpan(android.text.style.AbsoluteSizeSpan(size, true), start, words.length, 33)
                        words.setSpan(object : android.text.style.ClickableSpan() {
                            override fun onClick(widget: View) { select(i) }
                            override fun updateDrawState(ds: android.text.TextPaint) {
                                ds.color = AnalysisChart.palette(activity, i % 5)
                                ds.isUnderlineText = false
                            }
                        }, start, words.length, 33)
                    }
                    addView(text("").apply {
                        setText(words, TextView.BufferType.SPANNABLE)
                        gravity = Gravity.CENTER
                        setLineSpacing(dp(6).toFloat(), 1f)
                        movementMethod = android.text.method.LinkMovementMethod.getInstance()
                    })
                } else bars(entries, onClick = { select(it) })
                if (source.size > 24) action(if (expanded) "上位24語のみ" else "さらに表示") { expanded = !expanded; showWords() }
            }
            showWords()
        }
        card(parent, "文字数分布") {
            bars(histogramLabels.zip(summary.characterHistogram), summary.acquired)
            metricGrid(listOf("平均" to average, "中央値" to AnalysisFormat.decimal(summary.medianCharacters),
                "最短" to "${summary.minimumCharacters ?: "—"}文字", "最長" to "${summary.maximumCharacters ?: "—"}文字"))
            note("総文字数 ${summary.characters}（コードポイント） / 総行数 ${summary.totalLines}")
        }
        card(parent, "頻出語の組み合わせ") {
            note("連続する有効語2語の出現回数（同じ投稿内）")
            bars(detail.phrases.take(10))
        }
        card(parent, "アンカー") {
            valueRows(listOf("アンカー総数" to summary.anchors.toString(),
                "アンカー付き投稿" to "${summary.anchorPosts}/${summary.acquired}件"))
            if (summary.anchorPosts > 0) action("アンカー付き投稿を表示 ›") { onFilter(base.copy(anchorsOnly = true)) }
        }
        card(parent, "同一本文・転載候補") {
            val repeats = detail.repeated
            metricGrid(listOf("完全一致グループ" to "${repeats.groupCount}",
                "該当投稿数" to "${repeats.repeatedPosts}件",
                "複数スレッドに出現" to "${repeats.crossThreadGroups}組",
                "重複超過" to "${summary.duplicateBodies}件"))
            note("空白正規化後の重複超過 ${summary.normalizedDuplicateBodies}件 / 非空本文 ${summary.nonblankBodies}件")
            paged(repeats.groups, 8) { group ->
                column().apply {
                    minimumHeight = dp(48)
                    addView(text(posts[group.indexes.first()].body.take(160)).apply {
                        maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                    })
                    note("${group.indexes.size}投稿 / 所属判明 ${group.knownThreads}スレッド")
                    TouchFeedback.foreground(this); isFocusable = true
                    setOnClickListener {
                        val choices = group.indexes.take(100)
                        ThemedMenu.choose(activity, if (choices.size < group.indexes.size) "一致した投稿（先頭100件）" else "一致した投稿", choices.map { i ->
                            "${posts[i].meta.take(80)} / ${posts[i].title.take(80)}"
                        }.toTypedArray(), -1) { onPost(choices[it]) }
                    }
                }
            }
        }
        card(parent, "類似本文の候補") {
            note("12～512 UTF-16単位の異なる正規化本文を最大200件比較 / 3単位集合のJaccard類似度80%以上")
            note("比較対象 ${detail.repeated.inspected}件" + if (detail.repeated.limited) " / 表示・比較上限あり" else "")
            paged(detail.repeated.similar, 6) { pair ->
                column().apply {
                    minimumHeight = dp(48)
                    note("類似度 ${pair.percent}%")
                    addView(text(posts[pair.first].body.take(100)).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
                    addView(text(posts[pair.second].body.take(100), 13f, muted).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
                    TouchFeedback.foreground(this); isFocusable = true
                    setOnClickListener {
                        ThemedMenu.choose(activity, "比較した投稿", arrayOf("1件目を見る", "2件目を見る"), -1) {
                            onPost(if (it == 0) pair.first else pair.second)
                        }
                    }
                }
            }
        }
    }

    private fun threadPage(parent: LinearLayout) {
        card(parent, "投稿割合") { threadChart(false) }
        card(parent, "スレッド別ランキング") {
            paged(threads, 15) { entry ->
                val avg = (summary.threadCharacterCounts[entry.key] ?: 0L).toDouble() / entry.value
                column().apply {
                    minimumHeight = dp(48)
                    addView(text(titles[entry.key] ?: "タイトル未取得").apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
                    note("${entry.value}件 · ${AnalysisFormat.percent(entry.value, summary.acquired)} · 平均 ${AnalysisFormat.decimal(avg)}文字")
                    isFocusable = true; TouchFeedback.foreground(this)
                    setOnClickListener { onFilter(base.copy(thread = entry.key)) }
                }
            }
            if (summary.unknownThread > 0) action("スレッド不明 ${summary.unknownThread}件 ›") { onFilter(base.copy(thread = "")) }
        }
    }
    private fun linkPage(parent: LinearLayout) {
        if (summary.linkCount == 0L) {
            card(parent, "リンクなし") { note("集計範囲にURL付き投稿はありません") }
            return
        }
        card(parent, "リンク集計") {
            metricGrid(listOf("URL付き投稿" to "${summary.linkPosts}件", "総URL数" to summary.linkCount.toString()))
            if (summary.linkPosts > 0) action("URL付き投稿を表示 ›") { onFilter(base.copy(linksOnly = true)) }
        }
        card(parent, "リンク先ドメイン") {
            val entries = summary.linkDomains.entries.toList()
            paged(entries, 10) { entry ->
                text("${entry.key}  ·  ${entry.value}件").apply {
                    minimumHeight = dp(48); gravity = Gravity.CENTER_VERTICAL
                    isFocusable = true; TouchFeedback.foreground(this)
                    setOnClickListener { onFilter(base.copy(text = entry.key, mode = PostKeywordFilter.Mode.EXACT,
                        field = PostKeywordFilter.Field.BODY, ignoreCase = true, linksOnly = true)) }
                }
            }
        }
        card(parent, "URL一覧") {
            paged(detail.links, 10) { (url, count) ->
                text("$url  ·  $count 件").apply {
                    minimumHeight = dp(48); gravity = Gravity.CENTER_VERTICAL; maxLines = 2
                    ellipsize = TextUtils.TruncateAt.MIDDLE; contentDescription = "$url、$count 件"
                    isFocusable = true; TouchFeedback.foreground(this)
                    setOnClickListener {
                        ThemedMenu.choose(activity, "URL", arrayOf("投稿を検索", "URLをコピー"), -1) {
                            if (it == 0) onFilter(base.copy(text = url, mode = PostKeywordFilter.Mode.EXACT,
                                field = PostKeywordFilter.Field.BODY, linksOnly = true))
                            else {
                                val clip = activity.getSystemService(android.content.ClipboardManager::class.java)
                                clip?.setPrimaryClip(android.content.ClipData.newPlainText("URL", url))
                            }
                        }
                    }
                }
            }
        }
    }
    private fun <T> LinearLayout.paged(items: List<T>, batch: Int, row: (T) -> View) {
        if (items.isEmpty()) { note("該当なし"); return }
        val group = column()
        addView(group)
        var shown = 0
        val more = ThemedMenu.formAction(activity, "さらに表示").apply { minimumHeight = dp(48) }
        fun append() {
            group.removeView(more)
            val end = minOf(shown + batch, items.size)
            for (i in shown until end) group.addView(row(items[i]), LinearLayout.LayoutParams(-1, -2))
            shown = end
            if (shown < items.size) {
                more.text = "さらに表示（残り ${items.size-shown}件）"
                group.addView(more)
            }
        }
        more.setOnClickListener { append() }
        append()
    }

    /** Export only aggregate statistics; never include titles, IDs, words, or URLs. */
    fun report(scope: String): LinearLayout = column().apply {
        setPadding(dp(20), dp(20), dp(20), dp(20))
        setBackgroundColor(ThemeColors.color(activity, R.color.surface))
        addView(heading("独自分析レポート"))
        note(scope)
        card(this, "基本集計") {
            metricGrid(listOf("投稿数" to "${summary.acquired}件", "スレッド" to "${summary.threadCounts.size}件",
                "平均文字数" to average, "日時判明" to "${summary.dated}件"))
            valueRows(listOf("日時不明" to "${summary.acquired-summary.dated}件", "スレッド不明" to "${summary.unknownThread}件",
                "総文字数" to summary.characters.toString(), "総行数" to summary.totalLines.toString()))
        }
        card(this, "時刻別投稿数") { hourly(false, false); hourly(true, false); heatmap(false) }
        card(this, "投稿間隔・密度") {
            bars(listOf(5,15,30,60).zip(summary.maximumWindowCounts).map { (m,n) -> "${m}分間" to n })
            valueRows(listOf("最短" to AnalysisFormat.duration(summary.shortestIntervalSeconds),
                "平均" to AnalysisFormat.duration(summary.averageIntervalSeconds),
                "中央値" to AnalysisFormat.duration(summary.medianIntervalSeconds),
                "最長" to AnalysisFormat.duration(summary.longestIntervalSeconds),
                "第1四分位" to AnalysisFormat.duration(summary.firstIntervalQuartile),
                "第3四分位" to AnalysisFormat.duration(summary.thirdIntervalQuartile)))
            note("最初 ${summary.first ?: "不明"} / 最後 ${summary.last ?: "不明"}")
        }
        card(this, "文章・リンク") {
            bars(histogramLabels.zip(summary.characterHistogram), summary.acquired)
            valueRows(listOf("最小" to "${summary.minimumCharacters ?: "—"}文字", "最大" to "${summary.maximumCharacters ?: "—"}文字",
                "中央値" to AnalysisFormat.decimal(summary.medianCharacters), "アンカー総数" to summary.anchors.toString(),
                "アンカー付き投稿" to "${summary.anchorPosts}件",
                "URL付き投稿" to "${summary.linkPosts}件", "総URL数" to summary.linkCount.toString(),
                "完全一致重複超過" to "${summary.duplicateBodies}/${summary.nonblankBodies}件",
                "空白正規化後重複超過" to "${summary.normalizedDuplicateBodies}/${summary.nonblankBodies}件"))
        }
        card(this, "同一本文") {
            valueRows(listOf("完全一致グループ" to detail.repeated.groupCount.toString(),
                "該当投稿数" to detail.repeated.repeatedPosts.toString(),
                "複数スレッドに出現" to detail.repeated.crossThreadGroups.toString()))
        }
        card(this, "スレッド別割合") { threadChart(false, anonymous = true) }
        note("本文・ID・スレッド名・個別URL・頻出語は非掲載")
    }
}
