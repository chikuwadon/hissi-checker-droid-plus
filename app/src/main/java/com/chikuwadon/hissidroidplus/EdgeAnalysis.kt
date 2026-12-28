package com.chikuwadon.hissidroidplus

import java.util.Collections
import java.util.LinkedHashMap
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/** Preserve unknown Edge analysis sections and site-supplied explanations. */
class EdgeAnalysis private constructor(
    items: List<Section>,
    @JvmField val startAvailable: Boolean,
    @JvmField val hasStartButton: Boolean
) {
    data class Topic(val label: String, val description: String)
    data class Ranking(val label: String, val position: String, val total: String, val detail: String)

    class Section(
        @JvmField val title: String,
        @JvmField val body: String,
        @JvmField val notes: String,
        explanations: Map<String, String>,
        topics: List<Topic>,
        rankings: List<Ranking>
    ) {
        @JvmField val explanations: Map<String, String> =
            Collections.unmodifiableMap(LinkedHashMap(explanations))
        @JvmField val topics: List<Topic> = Collections.unmodifiableList(ArrayList(topics))
        @JvmField val rankings: List<Ranking> = Collections.unmodifiableList(ArrayList(rankings))
    }

    @JvmField val sections: List<Section> = Collections.unmodifiableList(items)

    fun hasResult(): Boolean = sections.isNotEmpty()

    companion object {
        private val RANKING_PATTERN = Regex("""^(.{1,40}?)\s*[:：]\s*([\d,，]+)\s*[/／]\s*([\d,，]+)(?:\s*[（(]([^）)]*)[）)])?\s*$""")
        private val NARRATIVE_PREFIX = Regex("^[\\s/]+")
        private fun isHeading(element: Element): Boolean =
            element.hasClass("title") || when (element.tagName()) {
                "h2", "h3", "h4", "h5", "h6" -> true
                else -> false
            }

        internal fun narrativeRemainder(body: String, pattern: java.util.regex.Pattern): String =
            pattern.matcher(body).replaceAll(" ").replace(NARRATIVE_PREFIX, "").trim()

        @JvmStatic
        fun parse(html: String?): EdgeAnalysis {
            val doc = Jsoup.parse(html ?: "")
            var start: Element? = null
            for (item in doc.select("a.button, button")) {
                val value = item.text().trim()
                if (value == "分析" || value == "分析を開始") {
                    start = item
                    break
                }
            }
            val found = start != null
            val available = start != null &&
                !start.hasAttr("disabled") &&
                !start.hasClass("is-disabled") &&
                !start.hasClass("disabled")

            val result = ArrayList<Section>()
            val roots = listOfNotNull(doc.selectFirst("#toggle-w-tawindow"), doc.selectFirst("#wt")).distinct()
            for (root in roots) {
                val candidates = root.select(".d-box").toList()
                val boxes = candidates.filter { candidate ->
                    candidate.parents().none { it in candidates }
                }.ifEmpty { listOfNotNull(root) }
                for (box in boxes) {
                    var title = ""
                    val body = StringBuilder()
                    val notes = StringBuilder()
                    val explanations = LinkedHashMap<String, String>()
                    val topics = ArrayList<Topic>()
                    val rankings = ArrayList<Ranking>()
                    for (child in analysisChildren(box)) {
                        val heading = isHeading(child)
                        if (heading) {
                            append(result, title, body, notes, explanations, topics, rankings)
                            title = child.text().trim()
                            body.setLength(0)
                            notes.setLength(0)
                            explanations.clear()
                            topics.clear()
                            rankings.clear()
                        } else if (title.isNotEmpty() && child.tagName() != "br") {
                            // Isolate sibling-sensitive extraction from adjacent analysis sections.
                            val safe = child.clone()
                            for (reason in safe.select("details")) {
                                parseExplanations(reason, explanations, notes)
                                reason.remove()
                            }
                            safe.select("script,style,template,noscript").remove()
                            extractTopics(safe, topics)
                            extractRanking(safe, rankings)
                            for (metric in safe.select("span,li")) {
                                if (metric.selectFirst("b,strong") != null && metric.text().any { it == ':' || it == '：' }) metric.after("<br>")
                            }
                            val value = safe.wholeText().replace('\u00a0', ' ').trim()
                            if (value.isNotEmpty()) {
                                if (body.isNotEmpty()) body.append('\n')
                                body.append(value)
                            }
                        }
                    }
                    append(result, title, body, notes, explanations, topics, rankings)
                }
                if (result.isNotEmpty()) break
            }
            return EdgeAnalysis(result, available, found)
        }

        private fun extractTopics(element: Element, topics: MutableList<Topic>) {
            for (label in element.select(".un-label").toList()) {
                val name = label.text().trim()
                if (name.isEmpty()) continue
                val content = Element("div")
                val siblings = ArrayList<Node>()
                var next = label.nextSibling()
                while (next != null) {
                    if (next is Element && (next.hasClass("un-label") ||
                            next.selectFirst(".un-label") != null)) break
                    siblings.add(next)
                    content.appendChild(next.clone())
                    next = next.nextSibling()
                }
                val description = content.wholeText().replace('\u00a0', ' ').trim()
                if (description.isEmpty()) continue
                topics.add(Topic(name, description))
                siblings.forEach { it.remove() }
                label.remove()
            }
        }

        private fun extractRanking(element: Element, rankings: MutableList<Ranking>) {
            val candidates = if (element.hasClass("ranking")) listOf(element)
                else element.select(".ranking").toList()
            for (candidate in candidates) {
                val match = RANKING_PATTERN.matchEntire(candidate.text().trim()) ?: continue
                val (label, position, total, detail) = match.destructured
                rankings.add(Ranking(label.trim(), position, total, detail))
                if (candidate !== element) candidate.remove()
                else candidate.empty()
            }
        }

        private fun parseExplanations(
            note: Element,
            explanations: MutableMap<String, String>,
            extras: StringBuilder
        ) {
            // Preserve nested details for subsequent extraction from the original subtree.
            val copy = (note.selectFirst(".details-c") ?: note).clone()
            copy.select("script,style,summary,template,details").remove()
            val labelNodes = copy.select(".bx-label")
            for (label in labelNodes) {
                label.before("<br>")
                label.after("<br>")
            }
            var label = ""
            val description = StringBuilder()
            val labels = labelNodes.map { it.text().trim() }.toSet()
            fun flush() {
                val value = description.toString().trim()
                if (label.isNotEmpty() && value.isNotEmpty()) explanations[label] = value
                else addExtra(extras, value)
                description.setLength(0)
            }
            for (line in copy.wholeText().lineSequence().map { it.trim() }.filter { it.isNotEmpty() }) {
                if (line in labels) {
                    flush()
                    label = line
                } else {
                    if (description.isNotEmpty()) description.append('\n')
                    description.append(line)
                }
            }
            flush()
        }

        private fun analysisChildren(box: Element): List<Element> {
            val result = ArrayList<Element>()
            for (node in box.childNodes()) {
                if (node is TextNode) {
                    if (node.text().isNotBlank()) result.add(Element("span").appendChild(node.clone()))
                    continue
                }
                val child = node as? Element ?: continue
                val heading = isHeading(child)
                if (!heading && child.selectFirst(".title,h2,h3,h4,h5,h6") != null)
                    result.addAll(analysisChildren(child))
                else result.add(child)
            }
            return result
        }

        private fun addExtra(extras: StringBuilder, value: String) {
            if (value.isEmpty()) return
            if (extras.isNotEmpty()) extras.append('\n')
            extras.append(value)
        }

        private fun append(
            out: MutableList<Section>,
            title: String,
            body: StringBuilder,
            notes: StringBuilder,
            explanations: Map<String, String>,
            topics: List<Topic>,
            rankings: List<Ranking>
        ) {
            val description = body.toString().trim()
            val extra = notes.toString().trim()
            if (title.isNotEmpty() &&
                (description.isNotEmpty() || extra.isNotEmpty() || explanations.isNotEmpty() ||
                    topics.isNotEmpty() || rankings.isNotEmpty())
            ) out.add(Section(title, description, extra, explanations, topics, rankings))
        }
    }
}
