package com.chikuwadon.hissidroidplus

import java.time.LocalDateTime
import java.time.Duration

/** Local statistics over acquired posts, independent of site-reported totals. */
internal object PostAnalysis {
    private val timestamp = Regex("""(?<!\d)(20\d{2})[/-](\d{1,2})[/-](\d{1,2})(?:\s*\([^)]{0,12}\))?\s+(\d{1,2}):(\d{2}):(\d{2})(?!\d)""")
    private val anchor = Regex("""(?:>>|＞＞)([0-9]{1,10})(?![0-9])""")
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
