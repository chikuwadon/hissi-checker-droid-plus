package com.chikuwadon.hissidroidplus

import java.time.Duration

/** Derived observations, not personal characteristics. All counts use the acquired scope. */
internal object AnalysisTopics {
    data class Topic(val label: String, val value: String, val description: String, val category: Int,
        val icon: String, val color: Int, val score: Int, val wide: Boolean = false, val chart: List<Int> = emptyList())
    /** Select strong observations while reserving space for distinct analysis categories. */
    fun highlights(topics: List<Topic>): List<Topic> {
        val sorted = topics.sortedByDescending { it.score }
        val unique = sorted.filter { it.score > 0 }.distinctBy { it.category }.take(4)
        return (unique + sorted.filterNot { it in unique }.take(8-unique.size)).sortedByDescending { it.score }
    }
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
        var laugh = 0
        var punctuation = 0
        for (post in posts) {
            HttpResponseReader.checkInterrupted()
            val text = PostAnalysis.expressionText(post.body)
            if (laughter.containsMatchIn(text)) laugh++
            if (text.any { it in "!?！？" }) punctuation++
        }
        if(laugh>0) add("笑いの表現",pct(laugh),"${laugh}件 / 表記上の集計",2,"message",2,45)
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
            add("異なるURL","${d.uniqueUrls}種類",if(d.urlsTruncated) "保持できたURLの集計" else "取得済みURL",4,"link",0,25)
            s.linkDomains.maxByOrNull { it.value }?.let { (host,n) -> add("最多共有ドメイン",host,"${n}回出現",4,"link",1,45,true) }
            d.linkKinds.getOrNull(1)?.takeIf {it>0}?.let { add("画像リンク","${it}回","URL構造から推定",4,"image",1,40) }
            d.linkKinds.getOrNull(2)?.takeIf {it>0}?.let { add("動画リンク","${it}回","URL構造から推定",4,"video",2,40) }
        }
        // Observations are conditional: absent denominators must not become zero-valued trends.
        if (s.dated > 0) {
            val dates = d.timeline.map { it.time.toLocalDate() }.distinct()
            add("投稿があった日","${dates.size}日","日時判明投稿",1,"clock",1,20)
            s.first?.let { add("初回投稿",it.toLocalTime().toString(),it.toLocalDate().toString(),1,"clock",1,12) }
            s.last?.let { add("最終投稿",it.toLocalTime().toString(),it.toLocalDate().toString(),1,"flag",0,12) }
            if (s.first!=null && s.last!=null) add("初回から最終まで",AnalysisFormat.duration(Duration.between(s.first,s.last).seconds),"連続活動時間ではない",1,"clock",0,22,true)
            for ((i,minutes) in listOf(5,15,30,60).withIndex()) {
                if(minutes!=15) add("最大${minutes}分間","${s.maximumWindowCounts[i]}件","終了時刻を含まない移動窓",1,"flame",i%5,25)
            }
            d.sessions.maxByOrNull { it.size }?.let { session ->
                add("最多活動グループ","${session.size}件","${session.first().time.toLocalDate()} · ${session.first().time.toLocalTime()}",1,"activity",0,55,true)
            }
            add("単発活動グループ","${d.sessions.count { it.size==1 }}組","1投稿だけの活動グループ",1,"activity",1,12)
            if (d.timeline.size>1) {
                val bins=PostAnalysis.intervalDistribution(d.timeline)
                val labels=listOf("30秒未満","30秒～1分未満","1～5分未満","5～30分未満","30分以上")
                for (i in bins.indices) add("間隔: ${labels[i]}",pct(bins[i],d.timeline.size-1),"${bins[i]} / ${d.timeline.size-1}間隔",1,"clock",i,if(bins[i]*2L>d.timeline.size-1) 45 else 10)
                if(s.firstIntervalQuartile!=null && s.thirdIntervalQuartile!=null) add("中央50%の投稿間隔",
                    "${AnalysisFormat.duration(s.firstIntervalQuartile)} ～ ${AnalysisFormat.duration(s.thirdIntervalQuartile)}","上下25%を除く範囲",1,"clock",2,22,true)
            }
            listOf("深夜","朝","昼","夜").forEachIndexed { i,label ->
                val count=s.hourly.subList(i*6,i*6+6).sum()
                add("${label}の投稿率",pct(count,s.dated),"${i*6}～${i*6+5}時台 · ${count}件",1,"moon",i,15)
            }
        }
        add("総文字数","${s.characters}文字","Unicodeコードポイント",2,"note",0,26,true)
        add("総行数","${s.totalLines}行","空本文を除く改行別集計",2,"note",1,16)
        add("文字数中央値","${AnalysisFormat.decimal(s.medianCharacters)}文字","投稿ごとの文字数",2,"note",2,21)
        s.minimumCharacters?.let { add("最短投稿","${it}文字","空本文を含む",2,"note",1,9) }
        for ((i,label) in listOf("21～50","51～100","101～200","201～500","501以上").withIndex()) {
            val n=s.characterHistogram[i+1]
            add("${label}文字の投稿",pct(n),"${n}件",2,"note",i,if(n*2L>s.acquired) 40 else 8)
        }
        var multiLine=0
        var blank=0
        for (post in posts) {
            HttpResponseReader.checkInterrupted()
            if ('\n' in post.body) multiLine++
            if (post.body.isBlank()) blank++
        }
        add("複数行投稿",pct(multiLine),"${multiLine}件",2,"note",1,22)
        add("空白本文","${blank}件","空または空白のみ",2,"note",1,if(blank>0) 25 else 0)
        if(s.nonblankBodies>0) {
            add("異なる本文の割合",pct(s.nonblankBodies-s.duplicateBodies,s.nonblankBodies),"非空本文の完全一致を除外",2,"copy",3,35)
            add("空白正規化後の重複","${s.normalizedDuplicateBodies}件","2件目以降の超過数",2,"copy",2,if(s.normalizedDuplicateBodies>0) 30 else 5)
            add("完全一致グループ","${d.repeated.groupCount}組","非空本文の一致",2,"copy",2,if(d.repeated.groupCount>0) 30 else 5)
        }
        d.repeated.groups.maxOfOrNull { it.indexes.size }?.let { add("最多の同一本文","${it}件","表示対象の一致グループ",2,"copy",2,35) }
        add("アンカー総数","${s.anchors}回","アンカーの出現回数",2,"reply",1,if(s.anchors>0) 22 else 0)
        if(s.anchorPosts>0) add("アンカー付き投稿の平均","${AnalysisFormat.decimal(s.anchors.toDouble()/s.anchorPosts)}回","アンカー付き投稿のみ",2,"reply",1,20)
        d.cooccurrences.firstOrNull()?.let { add("よく一緒に使う語","${it.first} / ${it.second}","${it.count}投稿 · 上位語の共起",2,"message",3,45,true) }
        if(s.threadCounts.isNotEmpty()) {
            val known=s.acquired-s.unknownThread
            val single=s.threadCounts.values.count { it==1 }
            add("単発スレッド","${single}件","1投稿のみ",3,"thread",1,22)
            add("複数投稿スレッド","${s.threadCounts.size-single}件","2投稿以上",3,"thread",3,22)
            add("平均スレッド投稿数",AnalysisFormat.decimal(known.toDouble()/s.threadCounts.size)+"件","所属判明投稿のみ",3,"thread",0,20)
            if(s.threadCounts.size>3) add("上位3スレッド集中率",pct(s.threadCounts.values.sortedDescending().take(3).sum()),"全取得済み投稿の割合",3,"thread",0,44)
            add("所属判明率",pct(known),"${known}投稿",3,"thread",1,12)
        }
        if(s.unknownThread>0) add("所属不明","${s.unknownThread}件","投稿URLから所属を特定できない",3,"thread",5,25)
        d.names.firstOrNull()?.let { (name,count) -> add("最多の表示名",name,"${count}投稿 · 表示名のみ",3,"message",1,25,true) }
        if(s.linkCount>0) {
            val limit=if(d.urlsTruncated) "保持できたURLの集計" else "取得済みURL"
            add("URL出現数","${s.linkCount}回","同じURLも含む",4,"link",0,23)
            add("リンク付き投稿の平均",AnalysisFormat.decimal(s.linkCount.toDouble()/s.linkPosts)+"回","URL付き投稿あたり",4,"link",1,19)
            add("繰り返し共有URL","${d.repeatedUrls}種類",limit,4,"link",2,if(d.repeatedUrls>0) 30 else 5)
            add("スレッド横断URL","${d.crossThreadUrls}種類",limit,4,"link",3,if(d.crossThreadUrls>0) 45 else 5)
            add("集計ドメイン数","${s.linkDomains.size}種類",if(s.linkDomainsTruncated) "保持できたドメイン" else "ホスト判明分",4,"link",1,20)
            for(i in listOf(0,3,4)) d.linkKinds.getOrNull(i)?.let { n ->
                add("${PostAnalysis.linkKindLabels[i]}リンク","${n}回","URL構造から推定",4,"link",i,if(n>0) 16 else 0)
            }
        }
        return out.sortedByDescending { it.score }
    }
}
