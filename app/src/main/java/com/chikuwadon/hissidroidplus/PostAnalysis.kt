package com.chikuwadon.hissidroidplus

import java.time.LocalDateTime
import java.time.Duration
import android.icu.text.BreakIterator
import java.util.Locale
import java.text.Normalizer

/** Local statistics over acquired posts, independent of site-reported totals. */
internal object PostAnalysis {
    private val timestamp = Regex("""(?<!\d)(20\d{2})[/-](\d{1,2})[/-](\d{1,2})(?:\s*\([^)]{0,12}\))?\s+(\d{1,2}):(\d{2}):(\d{2})(?!\d)""")
    private val anchor = Regex("""(?:>>|＞＞)([0-9]{1,10})(?![0-9])""")
    private val url = Regex("""https?://[^\s<>　]+""", RegexOption.IGNORE_CASE)
    private val stopWords = setOf("は", "が", "を", "に", "へ", "で", "と", "の", "も", "や",
        "て", "た", "だ", "です", "ます", "する", "いる", "ある", "ない", "れる",
        "られる", "よう", "こと", "もの", "これ", "それ", "あれ", "ここ", "そこ", "ため",
        "から", "まで", "ので", "けど", "だけ", "って", "という", "とか", "なっ", "なり", "んだ", "でも", "だから", "やつ", "やら", "じゃ", "すぎ", "ちゃん", "ちょっと", "なが", "たん", "てる", "ちゃう", "やん", "いわゆる", "そもそも", "それどころか", "だけど", "しかし", "そして", "つまり", "また", "ので", "なら", "らしい", "みたい", "なんか", "というか", "だった", "して", "できる")
    private val laughter = Regex("w{2,}")

    internal fun threadSegments(rankedCounts: List<Int>, unknown: Int): List<Int> =
        rankedCounts.take(5).let { it + List(5 - it.size) { 0 } } + listOf(rankedCounts.drop(5).sum(), unknown)

    internal fun urlsIn(body: String) = url.findAll(body)

    internal fun expressionText(body: String): String = url.replace(body, " ")

    internal fun hasLink(body: String): Boolean = url.containsMatchIn(body)
    internal fun hasAnchor(body: String): Boolean = anchor.containsMatchIn(body)

    internal fun normalizeWord(token: String): String? {
        val normalized = Normalizer.normalize(token, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val length = normalized.codePointCount(0, normalized.length)
        if (normalized in stopWords || (length !in 2..64 && normalized != "草") ||
            !normalized.codePoints().anyMatch { Character.isLetter(it) }) return null
        return if (laughter.matches(normalized)) "www" else normalized
    }

    /** One tokenizer for counts, phrase boundaries and exact drill-down. Null separates phrases. */
    internal fun tokens(body: String, boundaries: BreakIterator): Sequence<String?> = sequence {
        val clean = anchor.replace(url.replace(body, "。"), "。")
        boundaries.setText(clean)
        var start = boundaries.first()
        var end = boundaries.next()
        while (end != BreakIterator.DONE) {
            HttpResponseReader.checkInterrupted()
            if (end - start <= 128 && boundaries.ruleStatus >= BreakIterator.WORD_NUMBER)
                yield(normalizeWord(clean.substring(start, end)))
            else if ((start until end).any { !clean[it].isWhitespace() }) yield(null)
            start = end
            end = boundaries.next()
        }
    }
    data class Cooccurrence(val first: String, val second: String, val count: Int)

    internal fun cooccurrences(index: Map<String, List<Int>>, words: List<String>): List<Cooccurrence> {
        val result = ArrayList<Cooccurrence>()
        for (i in words.indices) for (j in i+1 until words.size) {
            val a = index[words[i]].orEmpty()
            val b = index[words[j]].orEmpty()
            var x = 0; var y = 0; var count = 0
            while (x < a.size && y < b.size) {
                when {
                    a[x] < b[y] -> x++
                    a[x] > b[y] -> y++
                    else -> { count++; x++; y++ }
                }
            }
            if (count > 0) result.add(Cooccurrence(words[i], words[j], count))
        }
        return result.sortedWith(compareByDescending<Cooccurrence> { it.count }.thenBy { it.first }.thenBy { it.second })
    }
    data class TimelineEntry(val sourceIndex: Int, val time: LocalDateTime)
    data class Detail(val timeline: List<TimelineEntry>, val expressions: List<Pair<String, Int>>,
        val links: List<Pair<String, Int>>, val vocabularyTruncated: Boolean, val duplicateIndexes: List<Int>,
        val uniqueExpressions: List<Pair<String, Int>> = emptyList(),
        val wordPosts: List<Pair<String, Int>> = emptyList(),
        val uniqueWordPosts: List<Pair<String, Int>> = emptyList(),
        val phrases: List<Pair<String, Int>> = emptyList(),
        val repeated: RepeatedPosts = RepeatedPosts(emptyList(), 0, 0, 0, emptyList(), 0, false),
        val urlsTruncated: Boolean = false, val uniqueUrls: Int = 0,
        val linkKinds: List<Int> = emptyList(), val repeatedUrls: Int = 0,
        val crossThreadUrls: Int = 0, val sessions: List<List<TimelineEntry>> = emptyList(),
        val names: List<Pair<String, Int>> = emptyList(),
        val cooccurrences: List<Cooccurrence> = emptyList())

    data class RepeatGroup(val indexes: List<Int>, val knownThreads: Int)
    data class SimilarPair(val first: Int, val second: Int, val percent: Int)
    data class RepeatedPosts(val groups: List<RepeatGroup>, val groupCount: Int,
        val repeatedPosts: Int, val crossThreadGroups: Int, val similar: List<SimilarPair>,
        val inspected: Int, val limited: Boolean)

    /** Exact groups over all nonblank bodies; similarity is an explicitly bounded sample
     * of distinct, whitespace-normalized bodies using character trigram Jaccard. */
    internal fun repeatedPosts(posts: List<CheckerResult.Post>): RepeatedPosts {
        val exact = LinkedHashMap<String, MutableList<Int>>()
        for ((i, post) in posts.withIndex()) {
            HttpResponseReader.checkInterrupted()
            if (post.body.isNotBlank()) exact.getOrPut(post.body) { ArrayList(1) }.add(i)
        }
        val groups = exact.values.filter { it.size > 1 }.map { indexes ->
            RepeatGroup(indexes, indexes.map { PostIndex.threadKey(posts[it].link) }.filter { it.isNotBlank() }.distinct().size)
        }.sortedByDescending { it.indexes.size }
        val samples = LinkedHashMap<String, Pair<Int, Set<String>>>()
        val whitespace = Regex("[\\s　]+")
        var limited = false
        for ((body, indexes) in exact) {
            HttpResponseReader.checkInterrupted()
            val value = whitespace.replace(Normalizer.normalize(body, Normalizer.Form.NFKC).trim(), " ")
            if (value.length < 12 || samples.containsKey(value)) continue
            if (value.length > 512 || samples.size >= 200) { limited = true; continue }
            samples[value] = indexes.first() to (0..value.length - 3).mapTo(HashSet()) { value.substring(it, it + 3) }
        }
        val candidates = samples.values.toList()
        val pairs = ArrayList<SimilarPair>()
        for (i in candidates.indices) {
            HttpResponseReader.checkInterrupted()
            val (first, a) = candidates[i]
            for (j in i + 1 until candidates.size) {
                val (second, b) = candidates[j]
                val small = minOf(a.size, b.size)
                val large = maxOf(a.size, b.size)
                if (small * 5 < large * 4) continue
                val intersection = if (a.size <= b.size) a.count { it in b } else b.count { it in a }
                val union = a.size + b.size - intersection
                if (union > 0 && intersection * 5 >= union * 4)
                    pairs.add(SimilarPair(first, second, intersection * 100 / union))
            }
        }
        return RepeatedPosts(groups.take(100), groups.size, groups.sumOf { it.indexes.size },
            groups.count { it.knownThreads > 1 }, pairs.sortedByDescending { it.percent }.take(30),
            candidates.size, limited || groups.size > 100 || pairs.size > 30)
    }

    private val imageExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "avif", "svg")
    private val videoExtensions = setOf("mp4", "webm", "mov", "m3u8")
    private val fileExtensions = setOf("pdf", "zip", "apk", "txt", "docx", "xlsx", "7z")

    val linkKindLabels = listOf("Web", "画像", "動画", "ファイル", "不明")
    fun linkKind(value: String): Int {
        val uri = runCatching { java.net.URI(value) }.getOrNull() ?: return 4
        val host = uri.host?.lowercase(Locale.ROOT) ?: return 4
        val extension = uri.path.orEmpty().substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when {
            extension in imageExtensions -> 1
            extension in videoExtensions || host == "youtu.be" ||
                host == "youtube.com" || host.endsWith(".youtube.com") || host == "video.twimg.com" -> 2
            extension in fileExtensions -> 3
            else -> 0
        }
    }

    fun sessions(timeline: List<TimelineEntry>, gapSeconds: Long = 1800): List<List<TimelineEntry>> {
        val groups = ArrayList<MutableList<TimelineEntry>>()
        for (entry in timeline) {
            val last = groups.lastOrNull()
            if (last == null || Duration.between(last.last().time, entry.time).seconds >= gapSeconds ||
                last.last().time.toLocalDate() != entry.time.toLocalDate()) groups.add(arrayListOf(entry))
            else last.add(entry)
        }
        return groups
    }

    fun intervalDistribution(timeline: List<TimelineEntry>): List<Int> {
        val bins = IntArray(5)
        for (i in 1 until timeline.size) {
            val seconds = Duration.between(timeline[i-1].time, timeline[i].time).seconds
            bins[when { seconds < 30 -> 0; seconds < 60 -> 1; seconds < 300 -> 2; seconds < 1800 -> 3; else -> 4 }]++
        }
        return bins.toList()
    }

    /** Compute expensive details on demand, bounding distinct-key storage. */
    fun details(posts: List<CheckerResult.Post>): Detail {
        val boundaries = BreakIterator.getWordInstance(Locale.JAPANESE)
        val timeline = ArrayList<TimelineEntry>()
        val seenBodies = HashSet<String>()
        val duplicateIndexes = ArrayList<Int>()
        val words = HashMap<String, Int>()
        val uniqueWords = HashMap<String, Int>()
        val links = HashMap<String, Int>()
        val wordPosts = HashMap<String, Int>()
        val uniqueWordPosts = HashMap<String, Int>()
        val phrases = HashMap<String, Int>()
        val wordIndex = HashMap<String, MutableList<Int>>()
        var associations = 0
        var truncated = false
        var urlsTruncated = false
        val kinds = IntArray(5)
        val firstThreads = HashMap<String, String>()
        val crossThread = HashSet<String>()
        val names = HashMap<String, Int>()
        fun count(map: MutableMap<String, Int>, key: String) {
            val old = map[key]
            if (old != null) map[key] = old + 1
            else if (map.size < 10000) map[key] = 1
            else if (map === links) urlsTruncated = true else truncated = true
        }
        for ((index, post) in posts.withIndex()) {
            HttpResponseReader.checkInterrupted()
            parseTime(post.meta)?.let { timeline.add(TimelineEntry(index, it)) }
            val duplicate = post.body.isNotBlank() && !seenBodies.add(post.body)
            if (duplicate) duplicateIndexes.add(index)
            count(names, post.author.ifBlank { "不明" })
            val thread = PostIndex.threadKey(post.link)
            for (match in url.findAll(post.body)) {
                HttpResponseReader.checkInterrupted()
                val value = match.value
                kinds[if (value.length <= 2048) linkKind(value) else 4]++
                if (value.length <= 2048) {
                    count(links, value)
                    if (value in links && thread.isNotBlank()) {
                        val first = firstThreads.putIfAbsent(value, thread)
                        if (first != null && first != thread) crossThread.add(value)
                    }
                } else urlsTruncated = true
            }
            val seenWords = HashSet<String>()
            var previous: String? = null
            for (word in tokens(post.body, boundaries)) {
                if (word != null) {
                    count(words, word)
                    if (!duplicate) count(uniqueWords, word)
                    if (seenWords.add(word)) {
                        count(wordPosts, word)
                        if (!duplicate) count(uniqueWordPosts, word)
                        if (associations < 200000 && word in wordPosts) {
                            wordIndex.getOrPut(word) { ArrayList() }.add(index)
                            associations++
                        } else truncated = true
                    }
                    previous?.let { count(phrases, "$it $word") }
                }
                previous = word
            }
        }
        fun ranked(map: Map<String, Int>) = map.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(100).map { it.key to it.value }
        val sortedTimeline = timeline.sortedWith(compareBy<TimelineEntry> { it.time }.thenBy { it.sourceIndex })
        val rankedWordPosts = ranked(wordPosts)
        return Detail(sortedTimeline,
            ranked(words), ranked(links), truncated || words.size > 100 || uniqueWords.size > 100 || wordPosts.size > 100 || uniqueWordPosts.size > 100 || phrases.size > 100, duplicateIndexes, ranked(uniqueWords), rankedWordPosts, ranked(uniqueWordPosts),
            ranked(phrases.filterValues { it > 1 }), repeatedPosts(posts),
            urlsTruncated || links.size > 100, links.size, kinds.toList(), links.count { it.value > 1 },
            crossThread.size, sessions(sortedTimeline), ranked(names),
            cooccurrences(wordIndex, rankedWordPosts.take(12).map { it.first }))
    }

    data class Summary(
        val acquired: Int,
        val dated: Int,
        val hourly: List<Int>,
        val threadCounts: Map<String, Int>,
        val unknownThread: Int,
        val characters: Long,
        val anchors: Long,
        val duplicateBodies: Int,
        val first: LocalDateTime?,
        val last: LocalDateTime?,
        val shortestIntervalSeconds: Long?,
        val longestIntervalSeconds: Long?,
        val averageIntervalSeconds: Double?,
        val medianIntervalSeconds: Double?,
        val minimumCharacters: Int?,
        val maximumCharacters: Int?,
        val medianCharacters: Double?,
        val anchorPosts: Int,
        val linkPosts: Int,
        val linkCount: Long,
        val nonblankBodies: Int,
        val maximumWindowCounts: List<Int>,
        val quarterHourCounts: List<Int>,
        val firstIntervalQuartile: Double?,
        val thirdIntervalQuartile: Double?,
        val characterHistogram: List<Int>,
        val totalLines: Long,
        val normalizedDuplicateBodies: Int,
        val linkDomains: Map<String, Int>,
        val linkDomainsTruncated: Boolean,
        val threadCharacterCounts: Map<String, Long>
    )

    internal fun parseTime(meta: String): LocalDateTime? {
        val m = timestamp.find(meta) ?: return null
        return try {
            val v = m.groupValues
            LocalDateTime.of(v[1].toInt(), v[2].toInt(), v[3].toInt(),
                v[4].toInt(), v[5].toInt(), v[6].toInt())
        } catch (_: java.time.DateTimeException) {
            null
        }
    }

    fun analyze(posts: List<CheckerResult.Post>): Summary {
        val hours = IntArray(24)
        val times = ArrayList<LocalDateTime>()
        val quarters = IntArray(96)
        val lengths = IntArray(posts.size)
        val threads = LinkedHashMap<String, Int>()
        val bodies = HashSet<String>()
        val normalizedBodies = HashMap<Int, MutableList<String>>()
        val characterHistogram = IntArray(6)
        val threadCharacters = HashMap<String, Long>()
        val domains = HashMap<String, Int>()
        var domainsTruncated = false
        var lines = 0L
        var normalizedDuplicates = 0
        val whitespace = Regex("[\\s　]+")
        var unknown = 0
        var characters = 0L
        var anchors = 0L
        var duplicates = 0
        var anchorPosts = 0
        var linkPosts = 0
        var linkCount = 0L
        var nonblank = 0
        for ((index, post) in posts.withIndex()) {
            HttpResponseReader.checkInterrupted()
            parseTime(post.meta)?.let {
                times.add(it)
                hours[it.hour]++
                quarters[it.hour * 4 + it.minute / 15]++
            }
            val key = PostIndex.threadKey(post.link)
            if (key.isBlank()) unknown++ else threads[key] = (threads[key] ?: 0) + 1
            val length = post.body.codePointCount(0, post.body.length)
            lengths[index] = length
            characters += length.toLong()
            characterHistogram[when {
                length <= 20 -> 0
                length <= 50 -> 1
                length <= 100 -> 2
                length <= 200 -> 3
                length <= 500 -> 4
                else -> 5
            }]++
            if (key.isNotBlank()) threadCharacters[key] = (threadCharacters[key] ?: 0L) + length
            if (post.body.isNotEmpty()) lines += 1L + post.body.count { it == '\n' }

            val anchorCount = anchor.findAll(post.body).count()
            anchors += anchorCount.toLong()
            if (anchorCount > 0) anchorPosts++
            var links = 0
            for (match in url.findAll(post.body)) {
                HttpResponseReader.checkInterrupted()
                links++
                if (match.value.length > 2048) { domainsTruncated = true; continue }
                val host = runCatching { java.net.URI(match.value).host?.lowercase(Locale.ROOT) }.getOrNull()
                    ?: continue
                val old = domains[host]
                if (old != null) domains[host] = old + 1
                else if (domains.size < 10000) domains[host] = 1 else domainsTruncated = true
            }
            linkCount += links.toLong()
            if (links > 0) linkPosts++
            if (post.body.isNotBlank()) {
                nonblank++
                if (!bodies.add(post.body)) duplicates++
                val normalized = whitespace.replace(post.body.trim(), " ")
                // Keep original references, not a second full copy of the body corpus.
                val bucket = normalizedBodies.getOrPut(normalized.hashCode()) { ArrayList(1) }
                if (bucket.any { whitespace.replace(it.trim(), " ") == normalized }) normalizedDuplicates++
                else bucket.add(post.body)
            }
        }
        times.sort()
        var shortest: Long? = null
        var longest: Long? = null
        val intervals = LongArray((times.size - 1).coerceAtLeast(0))
        for (i in 1 until times.size) {
            HttpResponseReader.checkInterrupted()
            val seconds = Duration.between(times[i - 1], times[i]).seconds
            intervals[i - 1] = seconds
            shortest = minOf(shortest ?: seconds, seconds)
            longest = maxOf(longest ?: seconds, seconds)
        }
        val average = if (times.size > 1)
            Duration.between(times.first(), times.last()).seconds.toDouble() / (times.size - 1)
        else null
        intervals.sort()
        lengths.sort()
        fun median(size: Int, value: (Int) -> Double): Double? =
            if (size == 0) null else (value((size - 1) / 2) + value(size / 2)) / 2
        fun quartile(fraction: Double): Double? {
            if (intervals.isEmpty()) return null
            val position = (intervals.size - 1) * fraction
            val lower = position.toInt()
            val upper = (lower + 1).coerceAtMost(intervals.lastIndex)
            return intervals[lower].toDouble() + (intervals[upper] - intervals[lower]) * (position - lower)
        }
        val density = listOf(5L, 15L, 30L, 60L).map { minutes ->
            var start = 0
            var maximum = 0
            for (end in times.indices) {
                HttpResponseReader.checkInterrupted()
                while (Duration.between(times[start], times[end]).seconds >= minutes * 60) start++
                maximum = maxOf(maximum, end - start + 1)
            }
            maximum
        }
        return Summary(posts.size, times.size, hours.toList(), threads.toMap(), unknown,
            characters, anchors, duplicates, times.firstOrNull(), times.lastOrNull(),
            shortest, longest, average, median(intervals.size) { intervals[it].toDouble() },
            lengths.firstOrNull(), lengths.lastOrNull(), median(lengths.size) { lengths[it].toDouble() },
            anchorPosts, linkPosts, linkCount, nonblank, density, quarters.toList(),
            quartile(0.25), quartile(0.75), characterHistogram.toList(), lines, normalizedDuplicates,
            domains.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(100).associate { it.key to it.value }, domainsTruncated || domains.size > 100, threadCharacters.toMap())
    }
}


