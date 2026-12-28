package com.chikuwadon.hissidroidplus

/** Only recognized, complete distributions become charts. Keep other site text in source order. */
internal object EdgeAnalysisPresentation {
    sealed interface Item
    data class Narrative(val text: String) : Item
    data class Metric(val label: String, val value: String) : Item {
        val percent: Int? = value.takeIf { it.endsWith("%") }?.dropLast(1)?.toIntOrNull()
        val numericPercent: Double? = value.trim().takeIf { it.endsWith("%") || it.endsWith("％") }?.dropLast(1)?.trim()?.toDoubleOrNull()
    }
    data class Distribution(val metrics: List<Metric>) : Item

    fun distributionSweeps(metrics: List<Metric>): List<Float> {
        val total = metrics.sumOf { it.numericPercent ?: 0.0 }
        return metrics.map { if (total > 0.0) ((it.numericPercent ?: 0.0) / total * 360.0).toFloat() else 0f }
    }

    fun topPercent(detail: String): Float? =
        Regex("""上位\s*(\d+(?:\.\d+)?)\s*[%％]""").find(detail)
            ?.groupValues?.get(1)?.toFloatOrNull()?.takeIf { it in 0f..100f }

    fun splitTrend(title: String, items: List<Item>): Boolean =
        title == "投稿診断" && items.lastOrNull() is Distribution &&
            items.dropLast(1).any { it is Metric && it.numericPercent == null }

    fun compactPickup(title: String, body: String) =
        title.contains("ピックアップ") && body.trim() == "今回は選出なし"

    private val metricPattern = Regex("([^/:：\\n]{1,30})\\s*[:：]\\s*(\\d{1,3}(?:\\.\\d+)?\\s*[%％]|[SABCDEF][+-]?)(?=\\s|/|$)")
    private fun clean(text: String) = text.trim().trim('/').trim()

    fun items(body: String): List<Item> {
        val result = mutableListOf<Item>()
        val pending = mutableListOf<Metric>()
        fun flush() {
            if (pending.size >= 2 && pending.all { it.numericPercent?.let { percent -> percent in 0.0..100.0 } == true } &&
                kotlin.math.abs(pending.sumOf { it.numericPercent ?: 0.0 } - 100.0) <= 1.0) {
                result.add(Distribution(pending.toList()))
            } else {
                result.addAll(pending)
            }
            pending.clear()
        }
        fun narrative(text: String) {
            val value = clean(text)
            if (value.isNotEmpty()) {
                flush()
                result.add(Narrative(value))
            }
        }
        var cursor = 0
        for (match in metricPattern.findAll(body)) {
            val label = clean(match.groupValues[1])
            if (label.isEmpty()) continue
            narrative(body.substring(cursor, match.range.first))
            val metric = Metric(label, match.groupValues[2])
            if (metric.numericPercent == null) {
                flush()
                result.add(metric)
            } else {
                pending.add(metric)
            }
            cursor = match.range.last + 1
        }
        narrative(body.substring(cursor))
        flush()
        return result
    }
}

internal object DistributionPalette {
    fun slots(labels: List<String>): List<Int> {
        val known = labels.map {
            when (it) {
                "有益", "好意的" -> 0
                "雑談", "中立的" -> 1
                "攻撃", "否定的" -> 2
                "中身なし" -> 3
                else -> -1
            }
        }
        val available = (0..6).filterNot { it in known }.iterator()
        return known.mapIndexed { i, k -> if (k >= 0) k else if (available.hasNext()) available.next() else i % 7 }
    }

    fun gap(sweep: Float) = if (sweep >= 359.99f) 0f else minOf(3.6f, sweep / 3f)
}
