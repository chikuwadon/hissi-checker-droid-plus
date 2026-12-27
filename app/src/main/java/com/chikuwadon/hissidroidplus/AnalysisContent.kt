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
    private val topics: List<AnalysisTopics.Topic>,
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
            setOnClickListener { Expressive.selected(this); task() }
        }, LinearLayout.LayoutParams(-1, -2))
    }
    private fun tinted(color: Int, radius: Int = 16) = GradientDrawable().apply {
        setColor(androidx.core.graphics.ColorUtils.blendARGB(ThemeColors.color(activity,R.color.panel),color,.13f))
        cornerRadius = dp(radius).toFloat()
    }
    private fun valueText(value: String, color: Int, size: Float = 24f) = text(value,size,color).apply {
        typeface = Typeface.DEFAULT_BOLD
        fontFeatureSettings = "tnum"
        val span = android.text.SpannableString(value)
        Regex("時間|分|秒|文字|時間帯|件|枚|回|組|投稿|種|%").findAll(value).forEach {
            span.setSpan(android.text.style.RelativeSizeSpan(.72f),it.range.first,it.range.last+1,0)
        }
        this.text = span
        maxLines = 1
        setAutoSizeTextTypeUniformWithConfiguration(12, size.toInt(), 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        ellipsize = TextUtils.TruncateAt.END
    }
    private fun tile(label: String, value: String, color: Int, icon: String? = null, description: String? = null,
        task: (() -> Unit)? = null): LinearLayout = column().apply {
        background = tinted(color)
        setPadding(dp(12),dp(12),dp(12),dp(12))
        if (icon == null) addView(text(label,12f,muted)) else {
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(AnalysisGlyph(activity,icon,color).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },LinearLayout.LayoutParams(dp(24),dp(24)).apply { marginEnd=dp(4) })
                addView(text(label,12f,muted).apply { setPadding(0,0,0,0) },
                    LinearLayout.LayoutParams(0,-2,1f))
            }, LinearLayout.LayoutParams(-1,-2))
        }
        addView(valueText(value,color),LinearLayout.LayoutParams(-1,-2))
        if(description != null) addView(text(description,11f,muted))
        if(task != null) {
            minimumHeight=dp(48); TouchFeedback.foreground(this,16); isFocusable=true
            setOnClickListener { Expressive.selected(this); task() }
        }
    }
    private fun LinearLayout.tileRow(views: List<View>) {
        addView(LinearLayout(activity).apply {
            views.forEachIndexed { i, v -> addView(v,LinearLayout.LayoutParams(0,-1,1f).apply { if(i>0) marginStart=dp(10) }) }
        },LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(10) })
    }
    private fun LinearLayout.metricGrid(items: List<Pair<String, String>>) {
        val compact = activity.resources.configuration.screenWidthDp >= 340 && activity.resources.configuration.fontScale <= 1.3f
        var pending: View? = null
        for ((index,item) in items.withIndex()) {
            val (label,value)=item
            val view=tile(label,value,AnalysisChart.palette(activity,index%5))
            if(!compact || value.length>9) {
                pending?.let { tileRow(listOf(it)) };pending=null
                tileRow(listOf(view))
            } else if(pending==null) pending=view else {
                tileRow(listOf(pending!!,view));pending=null
            }
        }
        pending?.let { tileRow(listOf(it)) }
    }
    private fun LinearLayout.valueRows(items: List<Pair<String, String>>) {
        metricGrid(items)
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
                    if (hour != null) {
                        if (activateBin(hour) && summary.hourly[hour] > 0) onFilter(base.copy(hour = hour, quarter = null))
                    } else if (wasPointerClick()) activateBin(null)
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
                    if (quarter != null) {
                        if (activateBin(quarter) && summary.quarterHourCounts[quarter] > 0) onFilter(base.copy(hour = null, quarter = quarter))
                    } else if (wasPointerClick()) activateBin(null)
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
    private fun LinearLayout.ring(items: List<Pair<String, Int>>, label: String = "総投稿数", tap: ((Int) -> Unit)? = null) {
        val counts = items.map { it.second }
        if (counts.sum() == 0) { note("集計対象なし"); return }
        val chart = AnalysisChart(activity, counts, AnalysisChart.Type.DONUT, label)
        val legend = mutableMapOf<Int, View>()
        fun select(index: Int) {
            if (counts[index] <= 0) return
            if (chart.activateBin(index)) {
                if (tap != null) tap(index) else chart.activateBin(null)
            }
        }
        chart.contentDescription = items.joinToString("、") { "${it.first} ${it.second}" }
        chart.isFocusable = true
        chart.selectionChanged = { selected ->
            legend.forEach { (i, row) ->
                row.isSelected = selected == i
                row.alpha = if (selected == null || selected == i) 1f else .63f
            }
        }
        chart.setOnClickListener {
            val chosen = chart.consumeSelectedBin()
            val pointer = chart.wasPointerClick()
            if (chosen != null) select(chosen)
            else if (pointer) chart.activateBin(null)
            else ThemedMenu.choose(activity, label, items.map { "${it.first} · ${it.second}" }.toTypedArray(), -1) { select(it) }
        }
        addView(chart, LinearLayout.LayoutParams(dp(164), dp(164)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(8) })
        val compact = activity.resources.configuration.screenWidthDp >= 340 && activity.resources.configuration.fontScale <= 1.3f
        var pending: View? = null
        items.forEachIndexed { i, (name, n) ->
            if (n == 0) return@forEachIndexed
            val row = LinearLayout(activity).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(6), dp(8), dp(6))
                background = tinted(AnalysisChart.palette(activity,i),12)
                addView(View(activity).apply { background = rounded(AnalysisChart.palette(activity, i)) },
                    LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(8) })
                addView(column().apply {
                    addView(text(name).apply { maxLines = 3; ellipsize = TextUtils.TruncateAt.END })
                    addView(text("$n 件 · ${AnalysisFormat.percent(n, counts.sum())}", 13f, AnalysisChart.palette(activity, i)).apply {
                        typeface = Typeface.DEFAULT_BOLD
                    })
                }, LinearLayout.LayoutParams(0, -2, 1f))
                minimumHeight = dp(48)
                TouchFeedback.foreground(this)
                setOnClickListener { select(i) }
                isFocusable = true
            }
            legend[i] = row
            if (compact && name.length <= 12) {
                if(pending == null) pending = row else { tileRow(listOf(pending!!,row)); pending=null }
            } else {
                pending?.let { tileRow(listOf(it)) };pending=null
                tileRow(listOf(row))
            }
        }
        pending?.let { tileRow(listOf(it)) }
    }

    private fun LinearLayout.threadChart(interactive: Boolean, anonymous: Boolean = false) {
        val singles = threads.count { it.value == 1 }
        if (anonymous && threads.size > 5 && singles * 2 >= threads.size) {
            metricGrid(listOf("単発投稿のスレッド" to "$singles", "複数投稿のスレッド" to "${threads.size-singles}"))
            ring(listOf("単発投稿" to singles, "複数投稿" to threads.filter { it.value > 1 }.sumOf { it.value },
                "所属不明" to summary.unknownThread), tap = if (interactive) { i -> if (i == 2) onFilter(base.copy(thread = "")) else onCategory(3) } else null)
        } else {
            val labels = threadSegments.mapIndexed { i, n ->
                val thread = threads.getOrNull(i).takeIf { i < 5 }
                (if (i == 6) "所属不明" else if (thread == null) "その他" else if (anonymous) "上位 ${i+1}" else titles[thread.key] ?: "タイトル未取得") to n
            }
            ring(labels, tap = if (interactive) { i ->
                if (i == 6) onFilter(base.copy(thread = "")) else if (i == 5) onCategory(3)
                else threads.getOrNull(i)?.let { onFilter(base.copy(thread = it.key)) }
            } else null)
        }
    }
    private fun LinearLayout.hero(label: String, value: String, subtitle: String) {
        addView(column().apply {
            background = GradientDrawable().apply {
                setColor(ThemeColors.color(activity, R.color.panel_pressed)); cornerRadius = dp(20).toFloat()
            }
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addView(text(label, 13f, muted))
            addView(valueText(value, accent, 34f), LinearLayout.LayoutParams(-1,-2))
            note(subtitle)
        }, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(8) })
    }
    fun render(parent: LinearLayout, category: Int) {
        if (summary.acquired == 0) {
            card(parent, "投稿なし") { note("現在の集計範囲に投稿がありません。分析範囲を変更してください。") }
            return
        }
        when (category) {
            0 -> {
                card(parent, "投稿サマリー") {
                    hero("取得済み投稿", "${summary.acquired}件", "${threads.size}スレッド / 日時判明 ${summary.dated}件")
                    metricGrid(listOf("平均文字数" to average,
                        "異なる本文の割合" to AnalysisFormat.percent(summary.nonblankBodies-summary.duplicateBodies,summary.nonblankBodies),
                        "活動時間帯" to "${summary.hourly.count { it > 0 }}時間帯",
                        "代表的な投稿間隔" to AnalysisFormat.duration(summary.medianIntervalSeconds)))
                    if (summary.unknownThread > 0 || summary.dated != summary.acquired)
                        note("日時不明 ${summary.acquired-summary.dated}件 / 所属不明 ${summary.unknownThread}件")
                }
                card(parent, "投稿アクティビティ") {
                    val max = summary.hourly.maxOrNull() ?: 0
                    if (max > 0) note("最多 ${summary.hourly.indices.filter { summary.hourly[it] == max }.joinToString("・")}時台 · ${max}件")
                    hourly(false, true)
                    note("タップで件数、同じ時間帯を再タップで投稿一覧")
                    metricGrid(listOf("最大15分間" to "${summary.maximumWindowCounts[1]}件",
                        "活動グループ" to "${detail.sessions.size}組"))
                    action("投稿活動の詳細 ›") { onCategory(1) }
                }
                card(parent, "スレッドへの投稿傾向") {
                    threadChart(true)
                    metricGrid(buildList {
                        if (threads.isNotEmpty()) add("最多スレッドへの投稿率" to AnalysisFormat.percent(threads.first().value, summary.acquired))
                        if (threads.size > 3) add("上位3スレッドの投稿率" to AnalysisFormat.percent(threads.take(3).sumOf { it.value },summary.acquired))
                    })
                    action("スレッドの詳細 ›") { onCategory(3) }
                }
                card(parent, "文章の特徴") {
                    metricGrid(listOf("文字数中央値" to AnalysisFormat.decimal(summary.medianCharacters),
                        "アンカー付き" to AnalysisFormat.percent(summary.anchorPosts, summary.acquired),
                        "同一本文の投稿" to "${detail.repeated.repeatedPosts}件",
                        "複数スレッドに出現" to "${detail.repeated.crossThreadGroups}組"))
                    if (detail.expressions.isNotEmpty()) addView(AnalysisWordCloud(activity, detail.expressions.take(12)) { onCategory(2) })
                    action("文章の詳細 ›") { onCategory(2) }
                }
                card(parent, "リンク共有") {
                    ring(listOf("URL付き投稿" to summary.linkPosts, "URLなし" to summary.acquired-summary.linkPosts))
                    action("リンクの詳細 ›") { onCategory(4) }
                }
                if (detail.names.size > 1) card(parent, "名前の使用割合") {
                    val top = detail.names.take(5)
                    ring(top + ("その他" to (summary.acquired-top.sumOf { it.second })))
                }
            }
            1 -> activityPage(parent)
            2 -> writingPage(parent)
            3 -> threadPage(parent)
            4 -> linkPage(parent)
            5 -> topicsPage(parent)
        }
        if (category == 2 && detail.vocabularyTruncated) parent.note("単語・組み合わせの集計表示上限あり")
        if (category == 4 && detail.urlsTruncated) parent.note("URLの集計表示上限あり")
        if (category == 4 && summary.linkDomainsTruncated) parent.note("ドメインの集計表示上限あり")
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
            note("表示日時基準 · タップで件数、再タップで投稿一覧")
        }
        card(parent, "投稿密度") {
            heatmap(true)
            note("15分区間 · タップで件数、再タップで投稿一覧")
            addView(heading("最大投稿密度"))
            bars(listOf(5, 15, 30, 60).zip(summary.maximumWindowCounts).map { (m,n) -> "${m}分間" to n })
            note("移動時間窓で集計（終了時刻を含まない）")
        }
        card(parent, "投稿ペース") {
            hero("代表的な投稿間隔（中央値）", AnalysisFormat.duration(summary.medianIntervalSeconds),
                if (summary.medianIntervalSeconds == null) "日時判明の投稿が2件以上必要" else "投稿間隔の中央にあたる値")
            tileRow(listOf(tile("最短",AnalysisFormat.duration(summary.shortestIntervalSeconds),AnalysisChart.palette(activity,1),"zap"),
                tile("平均",AnalysisFormat.duration(summary.averageIntervalSeconds),AnalysisChart.palette(activity,2),"clock")))
            if (summary.firstIntervalQuartile != null && summary.medianIntervalSeconds != null && summary.thirdIntervalQuartile != null) {
                addView(heading("投稿間隔の傾向"))
                addView(AnalysisInfographic(activity,listOf(summary.shortestIntervalSeconds?.toDouble() ?: 0.0, summary.firstIntervalQuartile,summary.medianIntervalSeconds,summary.thirdIntervalQuartile),AnalysisInfographic.Kind.QUARTILE),LinearLayout.LayoutParams(-1,dp(92)))
                note("各区分は25%（時間に比例した幅ではありません）。")
                note("中央50%の範囲: ${AnalysisFormat.duration(summary.firstIntervalQuartile)} ～ ${AnalysisFormat.duration(summary.thirdIntervalQuartile)}")
            }
            ring(listOf("30秒未満","30秒～1分未満","1～5分未満","5～30分未満","30分以上")
                .zip(PostAnalysis.intervalDistribution(detail.timeline)), "間隔数")
            tileRow(listOf(tile("最長の無投稿間隔",AnalysisFormat.duration(summary.longestIntervalSeconds),AnalysisChart.palette(activity,2),"moon")))
        }
        card(parent, "活動時間") {
            val span = if (summary.first != null && summary.last != null) java.time.Duration.between(summary.first, summary.last).seconds else null
            hero("初回から最終投稿まで", AnalysisFormat.duration(span), "連続して活動した時間ではありません")
            val first=summary.first; val last=summary.last
            if(first!=null && last!=null) {
                val dayCount=java.time.temporal.ChronoUnit.DAYS.between(first.toLocalDate(),last.toLocalDate())+1
                addView(AnalysisInfographic(activity,listOf(first.toLocalTime().toSecondOfDay()/86400.0/dayCount,
                    ((dayCount-1)+last.toLocalTime().toSecondOfDay()/86400.0)/dayCount,dayCount.toDouble()),AnalysisInfographic.Kind.SPAN),LinearLayout.LayoutParams(-1,dp(60)))
                addView(AnalysisInfographic(activity,summary.hourly.map { it.toDouble() },AnalysisInfographic.Kind.MINI),LinearLayout.LayoutParams(-1,dp(42)))
                note("下の棒は24時間帯別の投稿数（複数日の場合は合算）")
                tileRow(listOf(tile("初回投稿",first.toLocalTime().toString(),AnalysisChart.palette(activity,1),"clock",first.toLocalDate().toString()),
                    tile("最終投稿",last.toLocalTime().toString(),accent,"flag",last.toLocalDate().toString())))
            }
        }
        timelinePage(parent)
    }

    private fun topicsPage(parent: LinearLayout) {
        fun LinearLayout.grid(items: List<AnalysisTopics.Topic>) {
            var pending: View? = null
            val compact = activity.resources.configuration.screenWidthDp >= 340 && activity.resources.configuration.fontScale <= 1.3f
            for (topic in items) {
                val color = AnalysisChart.palette(activity, topic.color)
                val view = tile(topic.label, topic.value, color, topic.icon, topic.description) { onCategory(topic.category) }
                if (topic.chart.isNotEmpty()) view.addView(AnalysisInfographic(activity,topic.chart.map { it.toDouble() },AnalysisInfographic.Kind.MINI),LinearLayout.LayoutParams(-1,dp(40)))
                else topic.value.removeSuffix("%").takeIf { topic.value.endsWith("%") }?.toDoubleOrNull()?.let { percent ->
                    view.addView(AnalysisInfographic(activity,listOf(percent/100),AnalysisInfographic.Kind.PROGRESS),LinearLayout.LayoutParams(-1,dp(12)))
                }
                if (!compact || topic.wide || topic.value.length > 9) {
                    pending?.let { tileRow(listOf(it)) }; pending = null
                    tileRow(listOf(view))
                } else if (pending == null) pending = view else {
                    tileRow(listOf(pending!!,view)); pending = null
                }
            }
            pending?.let { tileRow(listOf(it)) }
        }
        card(parent, "注目のトピックス") {
            grid(AnalysisTopics.highlights(topics))
            note("取得済み投稿の特徴を表示。各項目から関連分析へ移動できます。")
        }
        val groups = topics.groupBy { it.category }
        for ((id,label) in listOf(1 to "投稿活動・ペース",2 to "文章・表現",3 to "スレッド",4 to "リンク")) {
            val items = groups[id].orEmpty()
            if (items.isEmpty()) continue
            card(parent, "$label · ${items.size}項目") {
                grid(items)
            }
        }
    }

    private fun timelinePage(parent: LinearLayout) {
        card(parent,"投稿タイムライン") {
            if (detail.timeline.isEmpty()) {
                note("日時が判明した投稿はありません")
                return@card
            }
            val dates = detail.timeline.map { it.time.toLocalDate() }.distinct()
            val first = dates.first()
            val last = dates.last()
            val dateLabel = if (first == last) first.toString() else "$first ～ $last"
            addView(column().apply {
                background = tinted(accent,18)
                setPadding(dp(12),dp(12),dp(12),dp(12))
                addView(text(dateLabel,13f,muted))
                metricGrid(listOf("日時判明投稿" to "${detail.timeline.size}件","活動時間帯" to "${summary.hourly.count { it>0 }}"))
                addView(AnalysisInfographic(activity,summary.hourly.map { it.toDouble() },AnalysisInfographic.Kind.OCCUPANCY),LinearLayout.LayoutParams(-1,dp(46)))
            },LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(12) })
            if (summary.dated < summary.acquired) note("日時不明 ${summary.acquired-summary.dated}件は対象外")
            val modes = LinearLayout(activity)
            val grouped = column()
            val all = column().apply { visibility=View.GONE }
            var allBuilt=false
            fun timeLabel(e: PostAnalysis.TimelineEntry) = e.time.toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss",Locale.ROOT))
            fun compactTime(e: PostAnalysis.TimelineEntry) = timeLabel(e).take(5)
            fun LinearLayout.entries(session: List<PostAnalysis.TimelineEntry>) {
                paged(session.withIndex().toList(),12,gap=0) { indexed ->
                    val pos=indexed.index
                    val entry=indexed.value
                    val post=posts[entry.sourceIndex]
                    val key=PostIndex.threadKey(post.link)
                    val color=AnalysisChart.palette(activity,if(key.isBlank()) 5 else (key.hashCode() and Int.MAX_VALUE)%5)
                    LinearLayout(activity).apply {
                        gravity=Gravity.TOP
                        minimumHeight=dp(48)
                        addView(AnalysisInfographic(activity,listOf(if(pos==0) 0.0 else 1.0,if(pos==session.lastIndex) 0.0 else 1.0,color.toDouble()),AnalysisInfographic.Kind.NODE),LinearLayout.LayoutParams(dp(24),-1))
                        addView(column().apply {
                            setPadding(dp(4),dp(3),0,dp(6))
                            addView(text(timeLabel(entry),16f,color).apply { typeface=Typeface.DEFAULT_BOLD; fontFeatureSettings="tnum" })
                            if (pos==0 || key.isBlank() || PostIndex.threadKey(posts[session[pos-1].sourceIndex].link)!=key)
                                addView(text(titles[key]?.takeIf { it.isNotBlank() } ?: post.title.ifBlank { "タイトル未取得" },12f,color).apply { maxLines=2;ellipsize=TextUtils.TruncateAt.END })
                            addView(text(post.body.replace('\n',' ').take(180)).apply { maxLines=2;ellipsize=TextUtils.TruncateAt.END })
                            if(pos<session.lastIndex) addView(text("◷  ${AnalysisFormat.duration(java.time.Duration.between(entry.time,session[pos+1].time).seconds)}後",11f,muted).apply { setPadding(0,dp(8),0,dp(8)) })
                        },LinearLayout.LayoutParams(0,-2,1f))
                        TouchFeedback.foreground(this);isFocusable=true
                        setOnClickListener { Expressive.selected(this); onPost(entry.sourceIndex) }
                    }
                }
            }
            fun showMode(index: Int) {
                if(index==1 && !allBuilt) {
                    val byDate=detail.timeline.groupBy { it.time.toLocalDate() }.entries.toList()
                    all.paged(byDate,7,gap=10) { (date,dayEntries) -> column().apply {
                        background=tinted(accent,18);setPadding(dp(12),dp(12),dp(12),dp(12))
                        addView(text("$date · ${dayEntries.size}件",14f,accent))
                        entries(dayEntries)
                    } }
                    allBuilt=true
                }
                grouped.visibility=if(index==0) View.VISIBLE else View.GONE
                all.visibility=if(index==1) View.VISIBLE else View.GONE
                for(i in 0 until modes.childCount) (modes.getChildAt(i) as TextView).apply {
                    isSelected=i==index;setTextColor(if(isSelected) accent else muted);background=tinted(if(isSelected) accent else muted,20)
                }
                Expressive.enter(if(index==0) grouped else all)
            }
            listOf("活動グループ","全投稿").forEachIndexed { index,label ->
                modes.addView(ThemedMenu.formAction(activity,label).apply {
                    gravity=Gravity.CENTER; minimumHeight=dp(48)
                    setOnClickListener { Expressive.selected(this); showMode(index) }
                },LinearLayout.LayoutParams(0,dp(48),1f).apply { if(index==0) marginEnd=dp(10) })
            }
            addView(modes,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(12) })
            addView(grouped);addView(all)
            grouped.paged(detail.sessions.withIndex().toList(),8,gap=10) { item ->
                val session=item.value
                val start=session.first();val end=session.last()
                column().apply {
                    val previous=detail.sessions.getOrNull(item.index-1)?.last()
                    if(previous!=null) addView(text("◷  投稿なし · ${AnalysisFormat.duration(java.time.Duration.between(previous.time,start.time).seconds)}",12f,muted).apply {
                        gravity=Gravity.CENTER;setPadding(0,dp(4),0,dp(12))
                    })
                    if(dates.size>1 && previous?.time?.toLocalDate()!=start.time.toLocalDate()) note(start.time.toLocalDate().toString())
                    addView(column().apply {
                        background=tinted(accent,18);setPadding(dp(12),dp(12),dp(12),dp(12))
                        val rows=column().apply { visibility=View.GONE }
                        val arrow=text("⌄",18f,muted)
                        val range=if(compactTime(start)==compactTime(end)) compactTime(start) else "${compactTime(start)} – ${compactTime(end)}"
                        fun expand(open:Boolean) {
                            if(open && rows.childCount==0) rows.entries(session)
                            rows.visibility=if(open) View.VISIBLE else View.GONE
                            arrow.text=if(open) "⌃" else "⌄"
                            if(open) Expressive.enter(rows)
                        }
                        addView(LinearLayout(activity).apply {
                            gravity=Gravity.CENTER_VERTICAL;minimumHeight=dp(48)
                            addView(column().apply {
                                addView(text(range,19f,accent).apply { typeface=Typeface.DEFAULT_BOLD })
                                if(session.size>1) note("${AnalysisFormat.duration(java.time.Duration.between(start.time,end.time).seconds)}の間に${session.size}件")
                            },LinearLayout.LayoutParams(0,-2,1f))
                            addView(text("${session.size}件",16f,primary).apply { typeface=Typeface.DEFAULT_BOLD })
                            addView(arrow,LinearLayout.LayoutParams(dp(24),-2).apply { marginStart=dp(8) })
                            TouchFeedback.foreground(this);isFocusable=true
                            setOnClickListener { Expressive.selected(this);expand(rows.visibility!=View.VISIBLE) }
                        })
                        addView(rows)
                        if(item.index==0) expand(true)
                    })
                }
            }
            showMode(0)
            note("30分以上の間隔または日付変更でグループを区切ります")
        }
    }

    private fun writingPage(parent: LinearLayout) {
        card(parent, "") {
            var cloud = true
            var deduplicated = false
            var expanded = false
            var byPosts = true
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
                    (if (byPosts) "出現投稿数" else "出現回数") + " · タップで詳細、再タップで投稿一覧")
                fun select(i: Int) {
                    onFilter(base.copy(analysisWord = entries[i].first))
                }
                if (entries.isEmpty()) note("集計対象の単語がありません")
                else if (cloud) {
                    val info = text("単語を選択", 14f, muted)
                    var active = -1
                    addView(AnalysisWordCloud(activity, entries) { i ->
                        if (active == i) select(i) else {
                            active = i
                            info.text = "${entries[i].first} · ${entries[i].second} / 再タップで投稿一覧"
                        }
                    }.apply { setOnLongClickListener {
                        if (active < 0) false else {
                            val word = entries[active].first
                            ThemedMenu.choose(activity, word, arrayOf("該当投稿", "コピー"), -1) {
                                if (it == 0) select(active) else activity.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("単語", word))
                            }
                            true
                        }
                    } })
                    addView(info)
                    note("入りきらない単語はランキングで確認できます")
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
        if (detail.cooccurrences.isNotEmpty()) card(parent, "共起ネットワーク") {
            note("上位語が同じ投稿内で使われた回数。線の太さは共起投稿数。")
            addView(AnalysisCooccurrenceView(activity, detail.cooccurrences))
            bars(detail.cooccurrences.take(8).map { "${it.first} × ${it.second}" to it.count })
        }
        card(parent, "アンカー") {
            ring(listOf("アンカー付き" to summary.anchorPosts, "アンカーなし" to summary.acquired-summary.anchorPosts))
            valueRows(listOf("アンカー総数" to summary.anchors.toString(),
                "アンカー付き投稿" to "${summary.anchorPosts}/${summary.acquired}件"))
            if (summary.anchorPosts > 0) action("アンカー付き投稿を表示 ›") { onFilter(base.copy(anchorsOnly = true)) }
        }
        card(parent, "同一本文・転載候補") {
            val repeats = detail.repeated
            ring(listOf("異なる本文" to summary.nonblankBodies-summary.duplicateBodies,
                "重複分" to summary.duplicateBodies), "非空本文")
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
        card(parent, "スレッド別投稿割合") {
            threadChart(true)
            val counts = threads.map { it.value }
            var previous = -1
            var rank = 0
            val ranked = threads.mapIndexed { i, entry ->
                if (previous != entry.value) rank = i+1
                previous = entry.value
                rank to entry
            }
            val singles = ranked.filter { it.second.value == 1 }
            fun row(item: Pair<Int, Map.Entry<String, Int>>): View {
                val (position, entry) = item
                return column().apply {
                    minimumHeight = dp(48)
                    setPadding(dp(4),dp(8),dp(4),dp(8))
                    addView(text("${position}位   ${entry.value}件 · ${AnalysisFormat.percent(entry.value, summary.acquired)}", 13f, accent))
                    addView(text(titles[entry.key] ?: "タイトル未取得").apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
                    val avg = (summary.threadCharacterCounts[entry.key] ?: 0L).toDouble() / entry.value
                    note("平均 ${AnalysisFormat.decimal(avg)}文字")
                    addView(LinearLayout(activity).apply {
                        background = rounded(ThemeColors.color(activity,R.color.divider))
                        val max = counts.firstOrNull() ?: 1
                        addView(View(activity).apply { background = rounded(accent) }, LinearLayout.LayoutParams(0,-1,entry.value.toFloat()))
                        if (max > entry.value) addView(View(activity),LinearLayout.LayoutParams(0,-1,(max-entry.value).toFloat()))
                    }, LinearLayout.LayoutParams(-1,dp(5)))
                    TouchFeedback.foreground(this); isFocusable = true
                    setOnClickListener { ThemedMenu.choose(activity, titles[entry.key] ?: "スレッド", arrayOf("該当投稿を表示"), -1) { onFilter(base.copy(thread = entry.key)) } }
                }
            }
            paged(ranked.filter { it.second.value > 1 }, 10, row=::row)
            if (singles.isNotEmpty()) {
                val group = column().apply { visibility = View.GONE }
                action("単発投稿のスレッド ${singles.size}件 ▾") {
                    if (group.visibility == View.VISIBLE) group.visibility = View.GONE else {
                        if (group.childCount == 0) group.paged(singles, 12, row=::row)
                        group.visibility = View.VISIBLE; Expressive.enter(group)
                    }
                }
                addView(group)
            }
            if (summary.unknownThread > 0) action("所属不明 ${summary.unknownThread}件 ›") { onFilter(base.copy(thread = "")) }
        }
    }
    private fun linkPage(parent: LinearLayout) {
        if (summary.linkCount == 0L) {
            card(parent, "リンクなし") { note("集計範囲にURL付き投稿はありません") }
            return
        }
        card(parent, "リンク共有") {
            hero("URL付き投稿率", AnalysisFormat.percent(summary.linkPosts,summary.acquired), "${summary.linkPosts} / ${summary.acquired}件")
            metricGrid(listOf("総URL数" to summary.linkCount.toString(), "異なるURL" to "${detail.uniqueUrls}",
                "表示対象ドメイン" to "${summary.linkDomains.size}", "繰り返し共有URL" to "${detail.repeatedUrls}"))
            if (detail.crossThreadUrls > 0) note("複数スレッドで共有 ${detail.crossThreadUrls}種類")
            ring(PostAnalysis.linkKindLabels.zip(detail.linkKinds), "URL数")
            note("URL構造から推定。リンク先への自動通信なし")
            action("URL付き投稿を表示 ›") { onFilter(base.copy(linksOnly = true)) }
        }
        card(parent, "リンク先") {
            val groups = detail.links.groupBy { (url, _) -> runCatching { java.net.URI(url).host?.lowercase(Locale.ROOT) }.getOrNull() ?: "不明" }
            val body = column()
            var kind = -1
            fun redraw() {
                body.removeAllViews()
                val visible = groups.mapValues { (_, urls) -> urls.filter { kind < 0 || PostAnalysis.linkKind(it.first) == kind } }.filterValues { it.isNotEmpty() }
                body.paged(visible.entries.toList().sortedByDescending { it.value.sumOf { pair -> pair.second } }, 10, gap=10) { entry ->
                    column().apply {
                        val nested=column().apply { visibility=View.GONE }
                        val domainCount=entry.value.sumOf { it.second }
                        val total=summary.linkCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                        val color=AnalysisChart.palette(activity,PostAnalysis.linkKind(entry.value.first().first)%5)
                        background=tinted(color,18)
                        setPadding(dp(10),dp(8),dp(10),dp(8))
                        val header=LinearLayout(activity).apply {
                            gravity=Gravity.CENTER_VERTICAL
                            addView(AnalysisGlyph(activity,"link",color),LinearLayout.LayoutParams(dp(36),dp(36)).apply { marginEnd=dp(8) })
                            addView(column().apply {
                                addView(text(entry.key,16f).apply { typeface=Typeface.DEFAULT_BOLD;maxLines=1;ellipsize=TextUtils.TruncateAt.END })
                                note("${domainCount}回 / ${entry.value.size}種類")
                            },LinearLayout.LayoutParams(0,-2,1f))
                            addView(text(AnalysisFormat.percent(domainCount,total),16f,color).apply { typeface=Typeface.DEFAULT_BOLD })
                            addView(text("  ▾",16f,muted))
                            minimumHeight=dp(48);TouchFeedback.foreground(this);isFocusable=true
                            setOnClickListener {
                                if(nested.visibility==View.VISIBLE) nested.visibility=View.GONE else {
                                    if(nested.childCount==0) nested.paged(entry.value,4) { (url,count)->linkRow(url,count) }
                                    nested.visibility=View.VISIBLE;Expressive.enter(nested)
                                }
                            }
                        }
                        addView(header)
                        addView(AnalysisInfographic(activity,listOf(domainCount.toDouble()/total.coerceAtLeast(1)),AnalysisInfographic.Kind.PROGRESS),LinearLayout.LayoutParams(-1,dp(10)))
                        addView(nested)
                    }
                }
            }
            val chips=android.widget.HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled=false }
            val chipRow=LinearLayout(activity)
            val choices=listOf(-1 to "すべて",1 to "画像",2 to "動画",0 to "Web",3 to "ファイル",4 to "不明")
            fun updateChips() {
                for(i in choices.indices) (chipRow.getChildAt(i) as TextView).apply {
                    isSelected=choices[i].first==kind
                    background=tinted(if(isSelected) accent else muted,20)
                    setTextColor(if(isSelected) accent else muted)
                }
            }
            choices.forEach { (key,label) ->
                chipRow.addView(ThemedMenu.formAction(activity,label).apply {
                    setPadding(dp(12),0,dp(12),0);minHeight=dp(48)
                    setOnClickListener { kind=key;updateChips();redraw() }
                },LinearLayout.LayoutParams(-2,dp(48)).apply { marginEnd=dp(4) })
            }
            chips.addView(chipRow);addView(chips,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(12) });updateChips()
            addView(body); redraw()
        }
    }
    private fun linkRow(url: String, count: Int): View = LinearLayout(activity).apply {
        gravity=Gravity.CENTER_VERTICAL
        minimumHeight=dp(56)
        val kind=PostAnalysis.linkKind(url)
        val color=AnalysisChart.palette(activity,kind%5)
        val uri=runCatching { java.net.URI(url) }.getOrNull()
        val path=uri?.rawPath?.takeIf { it.isNotBlank() && it!="/" } ?: url
        val label=if(kind==0) path else path.substringAfterLast('/').ifBlank { path }
        addView(AnalysisGlyph(activity,when(kind){1->"image";2->"video";else->"link"},color).apply { background=tinted(color,12) },LinearLayout.LayoutParams(dp(36),dp(36)).apply { marginEnd=dp(8) })
        addView(column().apply {
            addView(text(label,14f).apply { typeface=Typeface.DEFAULT_BOLD;maxLines=2;ellipsize=TextUtils.TruncateAt.MIDDLE })
            addView(text("${PostAnalysis.linkKindLabels[kind]} · ${count}回出現",12f,muted))
            contentDescription="$url、${count}回出現、投稿一覧"
            minimumHeight=dp(48);TouchFeedback.foreground(this);isFocusable=true
            setOnClickListener { onFilter(base.copy(text=url,mode=PostKeywordFilter.Mode.EXACT,field=PostKeywordFilter.Field.BODY,linksOnly=true)) }
        },LinearLayout.LayoutParams(0,-2,1f))
        fun icon(name:String,description:String,action:()->Unit) {
            addView(AnalysisGlyph(activity,name,primary).apply {
                contentDescription=description;isFocusable=true;TouchFeedback.foreground(this)
                setOnClickListener { action() }
            },LinearLayout.LayoutParams(dp(48),dp(48)))
        }
        icon("copy","URLをコピー") { activity.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("URL",url)) }
        icon("open","ブラウザで開く") { BrowserLauncher.open(activity,url) }
    }

    private fun <T> LinearLayout.paged(items: List<T>, batch: Int, gap: Int = 0, row: (T) -> View) {
        if (items.isEmpty()) { note("該当なし"); return }
        val group = column()
        addView(group)
        var shown = 0
        val more = ThemedMenu.formAction(activity, "さらに表示").apply { minimumHeight = dp(48) }
        fun append() {
            group.removeView(more)
            val end = minOf(shown + batch, items.size)
            for (i in shown until end) group.addView(row(items[i]), LinearLayout.LayoutParams(-1, -2).apply { if (i>0) topMargin=dp(gap) })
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
                "中央50%の下限" to AnalysisFormat.duration(summary.firstIntervalQuartile),
                "中央50%の上限" to AnalysisFormat.duration(summary.thirdIntervalQuartile)))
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
