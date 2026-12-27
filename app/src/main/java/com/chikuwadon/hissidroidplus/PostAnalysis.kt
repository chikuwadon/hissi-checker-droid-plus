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
        "て", "た", "だ", "です", "ます", "する", "いる", "ある")
    private val laughter = Regex("w{2,}")

    internal fun normalizeWord(token: String): String? {
        val normalized = Normalizer.normalize(token, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        if (normalized in stopWords || normalized.codePointCount(0, normalized.length) > 64 ||
            !normalized.codePoints().anyMatch { Character.isLetter(it) }) return null
        return if (laughter.matches(normalized)) "www" else normalized
    }

    data class TimelineEntry(val sourceIndex: Int, val time: LocalDateTime)
    data class Detail(val timeline: List<TimelineEntry>, val expressions: List<Pair<String, Int>>,
        val links: List<Pair<String, Int>>, val vocabularyTruncated: Boolean)

    /** Compute expensive details on demand, bounding distinct-key storage. */
    fun details(posts: List<CheckerResult.Post>): Detail {
        val boundaries = BreakIterator.getWordInstance(Locale.JAPANESE)
        val timeline = ArrayList<TimelineEntry>()
        val words = HashMap<String, Int>()
        val links = HashMap<String, Int>()
        var truncated = false
        fun count(map: MutableMap<String, Int>, key: String) {
            val old = map[key]
            if (old != null) map[key] = old + 1
            else if (map.size < 10000) map[key] = 1
            else truncated = true
        }
        for ((index, post) in posts.withIndex()) {
            HttpResponseReader.checkInterrupted()
            parseTime(post.meta)?.let { timeline.add(TimelineEntry(index, it)) }
            for (match in url.findAll(post.body)) {
                HttpResponseReader.checkInterrupted()
                if (match.value.length <= 2048) count(links, match.value) else truncated = true
            }
            val body = url.replace(post.body, " ")
            boundaries.setText(body)
            var start = boundaries.first()
            var end = boundaries.next()
            while (end != BreakIterator.DONE) {
                HttpResponseReader.checkInterrupted()
                if (end - start <= 128 && boundaries.ruleStatus >= BreakIterator.WORD_NUMBER) {
                    val token = body.substring(start, end)
                    normalizeWord(token)?.let { count(words, it) }
                }
                start = end
                end = boundaries.next()
            }
        }
        fun ranked(map: Map<String, Int>) = map.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(100).map { it.key to it.value }
        return Detail(timeline.sortedWith(compareBy<TimelineEntry> { it.time }.thenBy { it.sourceIndex }),
            ranked(words), ranked(links), truncated)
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
        val averageIntervalSeconds: Double?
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
        val threads = LinkedHashMap<String, Int>()
        val bodies = HashSet<String>()
        var unknown = 0
        var characters = 0L
        var anchors = 0L
        var duplicates = 0
        for (post in posts) {
            HttpResponseReader.checkInterrupted()
            parseTime(post.meta)?.let { times.add(it); hours[it.hour]++ }
            val key = PostIndex.threadKey(post.link)
            if (key.isBlank()) unknown++ else threads[key] = (threads[key] ?: 0) + 1
            characters += post.body.codePointCount(0, post.body.length).toLong()
            anchors += anchor.findAll(post.body).count().toLong()
            if (post.body.isNotBlank() && !bodies.add(post.body)) duplicates++
        }
        times.sort()
        var shortest: Long? = null
        var longest: Long? = null
        for (i in 1 until times.size) {
            HttpResponseReader.checkInterrupted()
            val seconds = Duration.between(times[i - 1], times[i]).seconds
            shortest = minOf(shortest ?: seconds, seconds)
            longest = maxOf(longest ?: seconds, seconds)
        }
        val average = if (times.size > 1)
            Duration.between(times.first(), times.last()).seconds.toDouble() / (times.size - 1)
        else null
        return Summary(posts.size, times.size, hours.toList(), threads.toMap(), unknown,
            characters, anchors, duplicates, times.firstOrNull(), times.lastOrNull(),
            shortest, longest, average)
    }
}
