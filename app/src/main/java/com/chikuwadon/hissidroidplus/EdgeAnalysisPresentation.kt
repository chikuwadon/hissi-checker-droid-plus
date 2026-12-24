package com.chikuwadon.hissidroidplus

/** Only recognized, complete distributions become charts. Keep other site text in source order. */
internal object EdgeAnalysisPresentation {
    sealed interface Item
    data class Narrative(val text: String) : Item
    data class Metric(val label: String, val value: String) : Item {
        val percent: Int? get() = value.takeIf { it.endsWith("%") }?.dropLast(1)?.toIntOrNull()
    }
    data class Distribution(val metrics: List<Metric>) : Item

    private val metricPattern = Regex("([^/:：\\n]{1,30})\\s*[:：]\\s*(\\d{1,3}%|[SABCDEF][+-]?)(?=\\s|/|$)")
    private fun clean(text: String) = text.trim().trim('/').trim()

    fun items(body: String): List<Item> {
        val result = mutableListOf<Item>()
        val pending = mutableListOf<Metric>()
        fun flush() {
            if (pending.size >= 2 && pending.all { it.percent?.let { percent -> percent in 0..100 } == true } &&
                pending.sumOf { it.percent ?: 0 } == 100) {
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
            if (metric.percent == null) {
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
