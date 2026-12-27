package com.chikuwadon.hissidroidplus

import java.time.Duration

/** Derived observations, not personal characteristics. All counts use the acquired scope. */
internal object AnalysisTopics {
    data class Topic(val label: String, val value: String, val description: String, val category: Int,
        val icon: String, val color: Int, val score: Int, val wide: Boolean = false, val chart: List<Int> = emptyList())
    fun build(s: PostAnalysis.Summary, d: PostAnalysis.Detail, posts: List<CheckerResult.Post>): List<Topic> {
        if (s.acquired == 0) return emptyList()
        val out = ArrayList<Topic>()
        fun add(label: String, value: String, description: String, category: Int, icon: String, color: Int,
            score: Int = 0, wide: Boolean = false, chart: List<Int> = emptyList()) {
            out.add(Topic(label,value,description,category,icon,color,score,wide,chart))
        }
        fun pct(n: Int, total: Int = s.acquired) = AnalysisFormat.percent(n,total)
        val peak = s.hourly.maxOrNull() ?: 0
        if (peak > 0) {
            val hours = s.hourly.indices.filter { s.hourly[it] == peak }
            add("投稿ラッシュ", if (hours.size == 1) "${hours.first()}時台 · ${peak}件" else "${hours.size}時間帯 · 各${peak}件",
                "日時判明投稿の ${pct(peak,s.dated)}（各時間帯）",1,"flame",0,90,true,s.hourly)
            val groups = listOf("深夜" to s.hourly.take(6).sum(), "朝" to s.hourly.subList(6,12).sum(),
                "昼" to s.hourly.subList(12,18).sum(), "夜" to s.hourly.drop(18).sum())
            val best = groups.maxOf { it.second }
            val winners = groups.filter { it.second == best }
            add("投稿が多い時間帯",winners.joinToString("・") { it.first },"${best}件 / 日時判明${s.dated}件",1,"moon",3,if (best*2L>s.dated) 78 else 20)
            add("活動時間帯", "${s.hourly.count { it>0 }}時間帯","24時間のうち投稿があった時間帯",1,"clock",1,15)
            add("活動グループ", "${d.sessions.size}組","30分以上または日付変更で区切り",1,"activity",0,25)
            add("最大15分間", "${s.maximumWindowCounts[1]}件","移動時間窓",1,"flame",2,35)
        }
        s.shortestIntervalSeconds?.let { add("最速投稿",AnalysisFormat.duration(it),"次の投稿まで",1,"zap",1,80) }
        s.longestIntervalSeconds?.let { gap ->
            val pair = d.timeline.asSequence().zipWithNext().firstOrNull { (a,b) -> Duration.between(a.time,b.time).seconds == gap }
            add("最長の無投稿間隔",AnalysisFormat.duration(gap),pair?.let { "${it.first.time.toLocalTime()} → ${it.second.time.toLocalTime()}" } ?: "日時判明投稿間",1,"moon",1,65,true)
        }
        s.medianIntervalSeconds?.let { add("代表的な投稿間隔",AnalysisFormat.duration(it),"中央値",1,"clock",0,30,true) }
        if (s.averageIntervalSeconds != null) add("平均投稿間隔",AnalysisFormat.duration(s.averageIntervalSeconds),"日時判明投稿間",1,"clock",2,10,true)
        add("原稿用紙換算","${AnalysisFormat.decimal(s.characters/400.0)}枚","400字詰め換算",2,"note",2,75)
        s.maximumCharacters?.let { add("最長投稿","${it}文字","取得済み本文",2,"note",2,if(it>=200) 60 else 12) }
        add("平均文字数","${AnalysisFormat.decimal(s.characters.toDouble()/s.acquired)}文字","1投稿あたり",2,"note",3,10)
        add("ひとこと投稿",pct(s.characterHistogram[0]),"20文字以下 / ${s.characterHistogram[0]}件",2,"message",3,35)
        d.wordPosts.firstOrNull()?.let { (w,n) -> add("よく使う単語",w,"${n}投稿 · ${pct(n)}",2,"message",3,85,true) }
        d.phrases.firstOrNull()?.let { (w,n) -> add("頻出フレーズ",w,"${n}回",2,"message",0,50,true) }
        if (d.wordPosts.isNotEmpty()) add("集計された単語","${d.wordPosts.size}種"+if(d.vocabularyTruncated)"以上" else "","表示対象の単語数",2,"note",1,15)
        val laughter = Regex("(?i)w{2,}|草|ワロタ")
        val laugh = posts.count { p -> HttpResponseReader.checkInterrupted(); laughter.containsMatchIn(p.body) }
        if(laugh>0) add("笑いの表現",pct(laugh),"${laugh}件 / 表記上の集計",2,"message",2,45)
        val punctuation = posts.count { p -> HttpResponseReader.checkInterrupted(); p.body.any { it in "!?！？" } }
        if(punctuation>0) add("感嘆・疑問表現",pct(punctuation),"${punctuation}投稿",2,"message",2,35)
        if(s.anchorPosts>0) add("アンカー付き投稿",pct(s.anchorPosts),"${s.anchorPosts}件",2,"reply",1,38)
        if(d.repeated.repeatedPosts>0) add("同一本文の投稿","${d.repeated.repeatedPosts}件","完全一致グループ内",2,"copy",2,60)
        if(d.repeated.crossThreadGroups>0) add("スレッド横断の同一本文","${d.repeated.crossThreadGroups}組","完全一致した本文",3,"copy",2,60,true)
        if(s.threadCounts.isNotEmpty()) {
            add("投稿先スレッド","${s.threadCounts.size}件","所属判明分",3,"thread",1,25)
            val top=s.threadCounts.values.maxOrNull() ?: 0
            add("最多スレッドへの投稿率",pct(top),"${top}投稿",3,"thread",0,50,true)
        }
        var changes=0
        for ((a,b) in d.timeline.asSequence().zipWithNext()) {
            val x=PostIndex.threadKey(posts[a.sourceIndex].link); val y=PostIndex.threadKey(posts[b.sourceIndex].link)
            if(x.isNotBlank() && y.isNotBlank() && x!=y) changes++
        }
        if(changes>0) add("スレッド切り替え","${changes}回","時刻順の隣接投稿・所属判明分",3,"thread",3,48)
        if(s.linkPosts>0) {
            add("リンク共有率",pct(s.linkPosts),"${s.linkPosts}投稿",4,"link",1,65)
            add("異なるURL","${d.uniqueUrls}種類","取得済みURL",4,"link",0,25)
            s.linkDomains.maxByOrNull { it.value }?.let { (host,n) -> add("最多共有ドメイン",host,"${n}回出現",4,"link",1,45,true) }
            d.linkKinds.getOrNull(1)?.takeIf {it>0}?.let { add("画像リンク","${it}回","URL構造から推定",4,"image",1,40) }
            d.linkKinds.getOrNull(2)?.takeIf {it>0}?.let { add("動画リンク","${it}回","URL構造から推定",4,"video",2,40) }
        }
        return out.sortedByDescending { it.score }
    }
}
