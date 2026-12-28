package com.chikuwadon.hissidroidplus

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream

/** Explicit portable schema. Never copy preference/database files or WebView storage. */
internal object AppBackup {
    private const val FORMAT = "hissi-checker-droid-plus"
    private const val VERSION = 1
    private val bools = setOf("tab_switch_animations", "archive_search_bottom", "keep_search_results",
        "history_archive_mode", "favorites_archive_mode", "show_hourly_chart") +
        MainNavigation.configurable.map { "navigation_visible_" + it.name }
    private val settings = bools + setOf("theme", "external_link_mode", "thread_open_mode",
        "archive_font_percent", "last_main_destination", "history_limit", "archive_history_limit",
        "archive_keyword_history_v1")
    private val home = setOf("board", "last_id", "last_date", "edge_board", "edge_last_id",
        "edge_last_date", "hissi_recent_search", "edge_any_date", "favorite_boards")
    private val archive = setOf("provider") + ArchiveProvider.entries.flatMap { listOf(it.name + "_code", it.name + "_name") }
    private val keys = mapOf("checker_settings" to settings, "HomeActivity" to home,
        "archive_selection" to archive, "other_archive_boards" to setOf("root", "favorites"))
    private val tables = listOf("idRecent", "idFavorites", "archiveRecent", "archiveFavorites")
    internal data class Snapshot(val prefs: Map<String, JSONObject>,
        val rows: Map<String, List<SearchHistory.Entry>>, val results: Map<String, JSONObject>)

    private fun prefs(context: Context, name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private fun entries(j: JSONObject) = j.keys().asSequence().toList()
    private fun array(a: JSONArray) = (0 until a.length()).asSequence().map { a.get(it) }
    private fun string(value: Any, max: Int): String = (value as? String
        ?: throw IllegalArgumentException("文字列が不正です")).also { require(it.length <= max && !it.any { c -> c.isISOControl() }) }
    private fun integer(value: Any): Long {
        require(value is Int || value is Long)
        return (value as Number).toLong()
    }
    private fun int(value: Any): Int = integer(value).also { require(it in Int.MIN_VALUE..Int.MAX_VALUE) }.toInt()

    private fun validatePref(store: String, key: String, value: Any) {
        require(key in keys.getValue(store))
        when (store) {
            "checker_settings" -> when (key) {
                in bools -> require(value is Boolean)
                "theme" -> require(value in listOf("dark", "amoled", "light", "system"))
                "external_link_mode" -> require(value in listOf("connected", "standalone"))
                "thread_open_mode" -> require(value in AppSettings.THREAD_MODES)
                "archive_font_percent" -> require(ArchiveFontScale.normalize(int(value)) == int(value))
                "history_limit", "archive_history_limit" -> require(HistoryRetention.normalize(int(value)) == int(value))
                "last_main_destination" -> require(value in MainNavigation.Destination.entries.map { it.name })
                "archive_keyword_history_v1" -> {
                    val words = JSONArray(string(value, 50000).also(BackupIntegrity::checkDepth))
                    require(words.length() <= 100)
                    array(words).forEach { require(string(it, 200).isNotBlank()) }
                }
            }
            "HomeActivity" -> when (key) {
                "hissi_recent_search", "edge_any_date" -> require(value is Boolean)
                "last_date", "edge_last_date" -> require(integer(value) in -1L..253402300799999L)
                "favorite_boards" -> {
                    val boards = value as JSONArray
                    require(boards.length() <= 10000)
                    array(boards).forEach { require(BoardFavorites.valid(string(it, 60))) }
                }
                "board", "edge_board" -> require(string(value, 60).let { it.isEmpty() || BoardFavorites.valid(it) })
                else -> string(value, 256)
            }
            "archive_selection" -> when {
                key == "provider" -> require(value in ArchiveProvider.entries.map { it.name })
                key.endsWith("_code") -> require(string(value, 60).let { it.isEmpty() || BoardFavorites.valid(it) })
                else -> string(value, 100)
            }
            "other_archive_boards" -> if (key == "root") {
                require(value in KyodemoOtherBoards.services.map { it.root } + "")
            } else {
                val boards = json(string(value, 1500000))
                require(boards.length() <= 10000)
                entries(boards).forEach { code ->
                    require(KyodemoOtherBoards.validBoard(code))
                    require(string(boards.get(code), 100).isNotBlank())
                }
            }
        }
    }

    private fun capture(context: Context): Snapshot {
        val preferences = keys.mapValues { (name, allowed) ->
            JSONObject().apply {
                for ((key, value) in prefs(context, name).all) {
                    if (key !in allowed || value == null) continue
                    val v = if (value is Set<*>) JSONArray(value.toList()) else value
                    put(key, v)
                }
            }
        }
        val rows = mapOf(
            "idRecent" to SearchHistory.backupRows(context, false),
            "idFavorites" to SearchHistory.backupRows(context, true),
            "archiveRecent" to ArchiveHistory.backupRows(context, false),
            "archiveFavorites" to ArchiveHistory.backupRows(context, true)
        )
        return Snapshot(preferences, rows, SavedSearchResults.backupSnapshots(context))
    }

    private fun rowJson(row: SearchHistory.Entry) = JSONArray().put(row.url).put(row.site).put(row.board)
        .put(row.date).put(row.id).put(row.viewedAt).put(row.posts).put(row.archiveTitle)

    private fun rowsJson(rows: List<SearchHistory.Entry>): JSONArray = JSONArray().apply {
        for (row in rows) put(rowJson(row))
    }

    private fun decodeRows(table: String, data: JSONArray): List<SearchHistory.Entry> {
        require(data.length() <= 100000)
        return (0 until data.length()).map { index ->
            val row = data.getJSONArray(index)
            require(row.length() == 8)
            val url = string(row.get(0), 8192)
            val site = string(row.get(1), 64)
            val board = string(row.get(2), 256)
            val date = string(row.get(3), 100)
            val id = string(row.get(4), 256)
            val time = integer(row.get(5))
            val count = int(row.get(6))
            val title = string(row.get(7), 4096)
            require(time in 0L..253402300799999L && count >= -1)
            if (table.startsWith("archive")) {
                require(site in ArchiveProvider.entries.map { it.name } && title.isNotBlank() &&
                    ArchiveHistory.threadUrl(url).isNotEmpty())
            } else {
                val q = CheckerQuery.parseUrl(url)
                require(site == if (q.site == CheckerQuery.Site.EDGE) "edge" else "5ch")
                require(title.isEmpty())
            }
            SearchHistory.Entry(url, site, board, date, id, time, count, title)
        }.let { BackupIntegrity.mergeRows(emptyList(), it) }
    }

    private fun payload(s: Snapshot, history: JSONObject): String = JSONObject()
        .put("preferences", JSONObject(s.prefs))
        .put("history", history)
        .put("results", JSONObject(s.results)).toString()

    fun export(context: Context, output: OutputStream) {
        val snapshot = capture(context)
        snapshot.prefs.forEach { (name, j) -> entries(j).forEach { validatePref(name, it, j.get(it)) } }
        val history = JSONObject()
        snapshot.rows.forEach { (table, rows) ->
            val encoded = rowsJson(rows)
            decodeRows(table, encoded)
            history.put(table, encoded)
        }
        SavedSearchResults.validateSnapshots(snapshot.results)
        val body = payload(snapshot, history)
        val bytes = JSONObject().put("format", FORMAT).put("version", VERSION)
            .put("sha256", BackupIntegrity.digest(body)).put("payload", body).toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= BackupIntegrity.MAX_BYTES) { "バックアップが大きすぎます" }
        output.write(bytes)
        output.flush()
    }

    private fun json(text: String): JSONObject {
        BackupIntegrity.checkDepth(text)
        val parser = org.json.JSONTokener(text)
        val result = parser.nextValue() as JSONObject
        require(parser.nextClean() == '\u0000')
        return result
    }

    /** Parse and validate all stores before making any mutation. */
    fun read(input: InputStream): Snapshot {
        val envelope = json(String(HttpResponseReader.read(input, BackupIntegrity.MAX_BYTES, -1), Charsets.UTF_8))
        require(entries(envelope).toSet() == setOf("format", "version", "sha256", "payload"))
        require(envelope.get("format") == FORMAT && int(envelope.get("version")) == VERSION) { "非対応のバックアップ形式です" }
        val body = envelope.getString("payload")
        require(envelope.getString("sha256") == BackupIntegrity.digest(body)) { "バックアップの整合性エラー" }
        val data = json(body)
        require(entries(data).toSet() == setOf("preferences", "history", "results"))
        val p = data.getJSONObject("preferences")
        require(entries(p).toSet() == keys.keys)
        val preferences = keys.mapValues { (name, _) ->
            p.getJSONObject(name).also { j -> entries(j).forEach { validatePref(name, it, j.get(it)) } }
        }
        val h = data.getJSONObject("history")
        require(entries(h).toSet() == tables.toSet())
        val rows = tables.associateWith { decodeRows(it, h.getJSONArray(it)) }
        val r = data.getJSONObject("results")
        val snapshots = entries(r).associateWith { r.getJSONObject(it) }
        SavedSearchResults.validateSnapshots(snapshots)
        return Snapshot(preferences, rows, snapshots)
    }

    private fun mergePreferences(old: Map<String, JSONObject>, incoming: Map<String, JSONObject>): Map<String, JSONObject> =
        keys.mapValues { (name, _) ->
            val before = old.getValue(name)
            val after = incoming.getValue(name)
            val out = JSONObject(before.toString())
            for (key in entries(after)) {
                val next = after.get(key)
                val previous = before.opt(key)
                val value = when {
                    previous == null -> next
                    name == "HomeActivity" && key == "favorite_boards" ->
                        JSONArray((array(previous as JSONArray) + array(next as JSONArray)).distinct().toList())
                    name == "other_archive_boards" && key == "favorites" -> {
                        val all = JSONObject(previous as String)
                        val add = JSONObject(next as String)
                        entries(add).forEach { all.put(it, add.get(it)) }
                        all.toString()
                    }
                    key == "archive_keyword_history_v1" ->
                        JSONArray((array(JSONArray(next as String)) + array(JSONArray(previous as String))).distinct().take(100).toList()).toString()
                    else -> next
                }
                validatePref(name, key, value)
                out.put(key, value)
            }
            out
        }

    // KTX edit discards commit success, which is required for transactional restore.
    @Suppress("UseKtx")
    private fun restorePreferenceStore(context: Context, name: String, j: JSONObject) {
        val edit = prefs(context, name).edit()
        keys.getValue(name).forEach { edit.remove(it) }
        for (key in entries(j)) when (val v = j.get(key)) {
            is Boolean -> edit.putBoolean(key, v)
            is String -> edit.putString(key, v)
            is JSONArray -> edit.putStringSet(key, array(v).map { it as String }.toSet())
            is Number -> if (key == "last_date" || key == "edge_last_date") edit.putLong(key, v.toLong())
                else edit.putInt(key, v.toInt())
            else -> error("Unsupported setting")
        }
        check(edit.commit())
    }

    private fun restorePreferences(context: Context, values: Map<String, JSONObject>) {
        for ((name, j) in values) restorePreferenceStore(context, name, j)
    }

    fun restore(context: Context, incoming: Snapshot, merge: Boolean) {
        val old = capture(context)
        val preferences = if (merge) mergePreferences(old.prefs, incoming.prefs) else incoming.prefs
        val rows = if (merge) tables.associateWith {
            BackupIntegrity.mergeRows(old.rows.getValue(it), incoming.rows.getValue(it))
        } else incoming.rows
        val results = if (preferences.getValue("checker_settings").optBoolean("keep_search_results", true)) {
            if (merge) old.results + incoming.results else incoming.results
        } else emptyMap()
        fun id(r: Map<String, List<SearchHistory.Entry>>) = SearchHistory.restoreRows(context,
            r.getValue("idRecent"), r.getValue("idFavorites"))
        fun archive(r: Map<String, List<SearchHistory.Entry>>) = ArchiveHistory.restoreRows(context,
            r.getValue("archiveRecent"), r.getValue("archiveFavorites"))
        BackupIntegrity.applyWithRollback({
            id(rows)
            archive(rows)
            restorePreferences(context, preferences)
            SavedSearchResults.restoreSnapshots(context, results)
        }, listOf<() -> Unit>({ id(old.rows) }, { archive(old.rows) }) +
            old.prefs.map { (name, j) -> { restorePreferenceStore(context, name, j) } } +
            listOf({ SavedSearchResults.restoreSnapshots(context, old.results) }))
    }
}
