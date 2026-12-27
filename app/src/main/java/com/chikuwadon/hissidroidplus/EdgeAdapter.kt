package com.chikuwadon.hissidroidplus

import java.io.IOException
import java.nio.charset.Charset
import java.util.HashSet
import java.util.Locale
import java.util.regex.Pattern
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** Edge checker HTML reader, separate from UI and the 5ch parser. */
class EdgeAdapter {
    @Throws(IOException::class)
    fun load(query: CheckerQuery): CheckerResult =
        decode(HttpTransport.get(query.url, Charset.forName("Shift_JIS")), query)

    @Throws(IOException::class)
    fun loadForVerification(query: CheckerQuery): CheckerResult =
        decode(HttpTransport.getForVerification(query.url, Charset.forName("Shift_JIS")), query)

    companion object {
        private val WHITESPACE = Regex("\\s+")

        private val LINKED_NUMBER = Regex("\\d{1,6}(?:\\(\\d+\\))?")
        private val NUMBER_SUFFIX = Regex("[^0-9].*$")
        private val HEADER_NUMBER = Regex("^\\s*(\\d+).*$")
        private val AUTHOR_ID = Regex("\\s+ID:.*$")
        private const val BLOCKS =
            "article, li.post, tr.post, .post, .res, .post-item, " +
            ".response, .resitem, .res-item, .res-row, .post-row, .posting, dl"
        private const val BODIES =
            "blockquote, .message, .body, .post-content, .resbody, " +
            ".res-body, .res-text, .message-body, .post-body, .posttext, .post_message, " +
            ".comment-body, .comment, .msg, .text-content, dd"
        private val POST_DATE = Pattern.compile("20\\d{2}[/-]\\d{1,2}[/-]\\d{1,2}")
        private val RES_DATE = Pattern.compile(
            "20\\d{2}/\\d{2}/\\d{2}\\([^)]*\\)\\s+\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?"
        )
        private val POST_HEAD = Pattern.compile("^\\s*\\d{1,6}(?:\\(\\d+\\))?\\s*[:：]?\\s*")
        private val POST_REF = Pattern.compile("^\\s*\\d{1,6}\\s*\\((\\d+)\\)")
        private val SUMMARY = Pattern.compile("(?m)^(レス数|被参照数|スレッド数)\\s*[:：]\\s*(\\d+)")
        private val SEARCH_ERROR = Regex("ID\\s*検索エラー\\s*[:：]?\\s*しばらくしてからアクセスし直してください")
        private const val SEARCH_ERROR_MESSAGE = "ビュアデモのID検索エラー: しばらくしてからアクセスし直してください"
        private val KNOWN_BLOCKS = setOf("res", "post", "response", "post-item", "res-row", "posting")

        private fun decode(html: String, query: CheckerQuery): CheckerResult =
            parse(html, query).also {
                it.sourceUrl = query.url
                if (it.diagnostic.isEmpty()) it.diagnostic = describePage(html)
            }

        @JvmStatic
        fun parse(html: String?, query: CheckerQuery): CheckerResult {
            val result = CheckerResult()
            if (html.isNullOrEmpty()) return result
            HttpResponseReader.checkInterrupted()
            val doc = Jsoup.parse(html, query.url)
            parseKyodemo(doc, result, query)
            if (result.posts.isNotEmpty()) {
                PostIndex.collectNames(result)
                result.diagnostic = describeDocument(doc, html.length)
                return result
            }
            // An account menu and a retry notice can share an article/dl with a
            // recent thread link. Never treat that page as a fallback post.
            if (hasSearchError(doc)) return CheckerResult().apply {
                diagnostic = SEARCH_ERROR_MESSAGE
                edgeRetryNotice = SEARCH_ERROR_MESSAGE
            }
            if (!KyodemoId.legacy(query.board)) {
                val notice = when {
                    doc.text().contains("IDが見つかりませんでした") -> "該当するIDの投稿が見つかりませんでした"
                    doc.title().trim() == "ビュアデモ" && doc.selectFirst(".post, .r-head") == null -> "この板を利用できません。ビュアデモ連携と板の設定を確認してください"
                    else -> null
                }
                return CheckerResult().apply {
                    edgeRetryNotice = notice
                    noMatchingId = notice == "該当するIDの投稿が見つかりませんでした"
                    diagnostic = describeDocument(doc, html.length)
                }
            }
            val seen = HashSet<String>()
            val visited = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Element, Boolean>())
            for (node in doc.select(BLOCKS)) {
                if (visited.add(node)) parseBlock(node, result, seen, false)
            }
            for (anchor in doc.select("a[href]")) {
                HttpResponseReader.checkInterrupted()
                if (!isThreadLink(anchor.absUrl("href"))) continue
                var ancestor: Element? = anchor
                for (depth in 0 until 7) {
                    val current = ancestor ?: break
                    val type = current.tagName()
                    if (type == "article" || type == "tr" || type == "li" ||
                        type == "dl" || type == "section" ||
                        (type == "div" &&
                            (current.classNames().any { it in KNOWN_BLOCKS } ||
                                current.selectFirst(BODIES) != null))
                    ) {
                        if (visited.add(current)) parseBlock(current, result, seen, false)
                        break
                    }
                    ancestor = current.parent()
                }
            }
            if (result.posts.isEmpty()) {
                for (row in doc.select("tr, li, article, dl, .res-row, .post-row")) {
                    parseBlock(row, result, seen, true)
                }
            }
            PostIndex.collectNames(result)
            result.diagnostic = describeDocument(doc, html.length)
            return result
        }

        private fun parseKyodemo(doc: Document, result: CheckerResult, query: CheckerQuery) {
            val summary = doc.selectFirst("textarea#copy-mess")
            if (summary != null) {
                val info = summary.wholeText()
                if (info.length <= 100_000 &&
                    info.contains("書き込みスレッド一覧") && info.contains("ID:")
                ) result.sourceThreadSummary = info.trim()
                val matched = SUMMARY.matcher(info)
                while (matched.find()) {
                    val value = matched.group(2).toIntOrNull() ?: continue
                    when (matched.group(1)) {
                        "レス数" -> result.reportedPostCount = value
                        "被参照数" -> result.referencedCount = value
                        else -> result.reportedThreadCount = value
                    }
                }
            }
            val strict = !KyodemoId.legacy(query.board)
            val seen = HashSet<EdgeThreadLink.Target>()
            for (section in doc.select(".box.content, .box.post-group, .thread-content, .post-group")) {
                val heading = section.select("h2 a[href], h3 a[href], .thread-title a[href]").firstOrNull {
                    KyodemoId.target(it.absUrl("href"), query.board) != null
                } ?: continue
                val title = heading.text().trim()
                val groupLink = heading.absUrl("href")
                val group = KyodemoId.target(groupLink, query.board) ?: continue
                if (title.isEmpty()) continue
                val threadUrl = PostIndex.openableThreadUrl(groupLink)
                for (node in section.select(".post")) {
                    HttpResponseReader.checkInterrupted()
                    val head = node.selectFirst(".r-head") ?: continue
                    val link = head.select("a[href]").firstOrNull {
                        val candidate = KyodemoId.target(it.absUrl("href"), query.board)
                        candidate != null && candidate.key == group.key && candidate.response != null
                    } ?: continue
                    val href = link.absUrl("href")
                    val target = KyodemoId.target(href, query.board) ?: continue
                    if (target.board != group.board || target.key != group.key || target.response == null) continue
                    val meta = head.text().trim()
                    val linkedNumber = link.text().trim()
                    // A Kyodemo post has a numbered response header, not a menu link.
                    if (!strict && !POST_HEAD.matcher(meta).find() && !linkedNumber.matches(LINKED_NUMBER)) continue
                    var number = if (strict) target.response.orEmpty() else linkedNumber.replaceFirst(NUMBER_SUFFIX, "")
                    if (number.isEmpty()) {
                        number = meta.replaceFirst(HEADER_NUMBER, "$1")
                    }
                    var refs = 0
                    var matchedRef = POST_REF.matcher(linkedNumber)
                    var found = matchedRef.find()
                    if (!found) {
                        matchedRef = POST_REF.matcher(meta)
                        found = matchedRef.find()
                    }
                    if (found) refs = matchedRef.group(1).toIntOrNull() ?: 0
                    val raw = POST_HEAD.matcher(meta).replaceFirst("").trim()
                    val date = RES_DATE.matcher(raw)
                    val author = if (date.find()) {
                        PostIndex.cleanAuthor(raw.substring(0, date.start()))
                    } else {
                        PostIndex.cleanAuthor(raw.replaceFirst(AUTHOR_ID, ""))
                    }
                    val header = PostFormatter.header(
                        CheckerResult.Post(title, author, number + " " + raw, "", href)
                    )
                    if (strict) {
                        val post = CheckerResult.Post(title, author, header, "", href)
                        if (PostFormatter.id(post) != "ID:" + query.id) continue
                    }
                    if (target in seen) continue
                    val bodyNode = node.clone()
                    bodyNode.select(".r-head").remove()
                    var body = bodyNode.wholeText().replace('\u00a0', ' ').trim()
                    if (body.isEmpty()) body = bodyNode.text().trim()
                    if (body.isEmpty() || body.length > 30_000) continue
                    if (!seen.add(target)) continue
                    result.threads.putIfAbsent(threadUrl, title)
                    result.posts.add(CheckerResult.Post(title, author, header, body, href, refs))
                }
            }
            if (strict) {
                result.reportedPostCount = result.posts.size
                result.reportedThreadCount = result.threads.size
                result.sourceThreadSummary = ""
                result.referencedCount = result.posts.sumOf { it.referenceCount }
            }
        }

        private fun parseBlock(
            node: Element, result: CheckerResult, seen: MutableSet<String>, allowLoose: Boolean
        ) {
            HttpResponseReader.checkInterrupted()
            val anchor = node.select("a[href]").firstOrNull {
                isThreadLink(it.absUrl("href"))
            } ?: return
            val href = anchor.absUrl("href")
            var content = node.selectFirst(BODIES)
            if (content == null && allowLoose && POST_DATE.matcher(node.text()).find()) {
                for (part in node.select("p, td, .content, .text")) {
                    if (part === anchor || part.selectFirst("a[href]") != null) continue
                    if (part.text().trim().length > 6) {
                        content = part
                        break
                    }
                }
            }
            val body = content?.wholeText()?.trim() ?: return
            if (body.isEmpty() || body.length > 30_000) return
            if (!seen.add(href + "\n" + body)) return
            var title = node.select("h2,h3,.thread-title,.thread_title,.title").text()
            if (title.isEmpty()) title = anchor.attr("title").trim()
            if (title.isEmpty()) title = anchor.text().trim()
            val author = node.select(
                ".name,.username,.resname,.res-name,.post-name,.author,.poster-name"
            ).text()
            val meta = node.select(".date,.time,.meta,.resdate,.post-time,.poster-meta").text()
            result.posts.add(CheckerResult.Post(title, author, meta, body, href))
            result.threads.putIfAbsent(
                PostIndex.openableThreadUrl(href), if (title.isEmpty()) "スレッド" else title
            )
        }

        @JvmStatic
        fun isThreadLink(href: String?): Boolean = EdgeThreadLink.parse(href) != null

        /** Ignore error text inside structurally recognizable posts, including quotes. */
        internal fun hasSearchError(doc: Document): Boolean {
            if (!SEARCH_ERROR.containsMatchIn(doc.text())) return false
            val visible = doc.clone()
            for (post in visible.select(".post, .res, .response, .post-item, .res-item, .res-row, .posting, article, tr")) {
                val head = post.selectFirst(".r-head, .date, .time, .meta, .resdate, .post-time, .poster-meta")
                val body = post.selectFirst(BODIES)
                val hasResponseLink = post.select("a[href]").any {
                    EdgeThreadLink.parse(it.absUrl("href"))?.response != null
                }
                if (hasResponseLink && ((head != null && POST_DATE.matcher(head.text()).find()) ||
                        (body != null && post.selectFirst(".name,.username,.resname,.res-name,.post-name,.author,.poster-name")?.text()?.isNotBlank() == true))) {
                    post.remove()
                }
            }
            return SEARCH_ERROR.containsMatchIn(visible.text())
        }

        /** Guard against the exact false row already persisted by earlier versions. */
        internal fun isSavedSearchError(post: CheckerResult.Post): Boolean =
            post.author.isBlank() && !POST_DATE.matcher(post.meta).find() &&
                SEARCH_ERROR.containsMatchIn(post.body.replace(WHITESPACE, " "))

        @JvmStatic
        fun explainEmptyPage(html: String?): String {
            if (html.isNullOrBlank()) return "取得したページが空です"
            val doc = Jsoup.parse(html)
            if (hasSearchError(doc)) return SEARCH_ERROR_MESSAGE
            val plain = doc.text().lowercase(Locale.ROOT)
            if (plain.contains("403 forbidden") || plain.contains("access denied") ||
                plain.contains("error 403")) return "アクセスが拒否されています（HTTP 403）"
            if (plain.contains("captcha") || plain.contains("cloudflare") ||
                plain.contains("verify you are human") || plain.contains("just a moment")) {
                return "サイト側の認証・アクセス制限画面です"
            }
            if (plain.contains("404 not found")) return "ページが見つかりません（404）"
            return "ページは取得できましたが、レスを抽出できません（HTML構造未対応の可能性）"
        }

        @JvmStatic
        fun describePage(html: String?): String {
            if (html.isNullOrEmpty()) return "受信内容なし"
            return describeDocument(Jsoup.parse(html), html.length)
        }

        private fun describeDocument(doc: Document, length: Int): String {
            val anchors = doc.select("a[href]")
            val links = anchors.size
            var thread = anchors.count { isThreadLink(it.absUrl("href")) }
            if (thread == 0) {
                thread = anchors.count {
                    val href = it.attr("href")
                    href.contains("/sdemo/r/e_e_") || href.contains("/test/read.cgi/")
                }
            }
            val bodies = doc.select(BODIES).size
            val blocks = doc.select(BLOCKS).size
            val all = doc.text().lowercase(Locale.ROOT)
            val blocked = all.contains("403 forbidden") || all.contains("access denied") ||
                all.contains("captcha") || all.contains("cloudflare") ||
                all.contains("verify you are human")
            return "HTML=" + length + "文字 / リンク=" + links +
                " / スレリンク=" + thread + " / 本文候補=" + bodies +
                " / 投稿候補=" + blocks + (if (blocked) " / アクセス制限の疑い" else "")
        }
    }
}
