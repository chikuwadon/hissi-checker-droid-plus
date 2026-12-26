package com.chikuwadon.hissidroidplus

import androidx.core.database.sqlite.transaction
import android.app.Activity
import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.widget.Toast
import java.net.URI
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Separate database and retention key: ID history and favorites are never migrated or trimmed. */
object ArchiveHistory {
    private const val LIMIT_KEY = "archive_history_limit"
    private var helper: Store? = null
    private class Store(app: Context) : SQLiteOpenHelper(app, "archive_history.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            for (table in listOf("recent", "favorites")) {
                db.execSQL("CREATE TABLE $table (url TEXT PRIMARY KEY NOT NULL, provider TEXT NOT NULL, board TEXT NOT NULL, day TEXT NOT NULL, title TEXT NOT NULL, viewed_at INTEGER NOT NULL, posts INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX ${table}_viewed ON $table(viewed_at DESC)")
            }
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            error("Unsupported archive history database upgrade")
        }
    }

    @Synchronized private fun db(context: Context): SQLiteDatabase {
        val store = helper ?: Store(context.applicationContext).also { helper = it }
        return store.writableDatabase
    }

    @JvmStatic fun dateKey(raw: String): String {
        val parts = Regex("^([0-9]{4})[/-]([0-9]{1,2})[/-]([0-9]{1,2})(?:\\s|$)").find(raw)
            ?: return ""
        return runCatching { LocalDate.of(parts.groupValues[1].toInt(), parts.groupValues[2].toInt(),
            parts.groupValues[3].toInt()).format(DateTimeFormatter.BASIC_ISO_DATE) }.getOrDefault("")
    }

    /** Store actual thread-shaped links only; never a search URL, share token or arbitrary scheme. */
    @JvmStatic fun threadUrl(raw: String): String {
        if (raw.length > 2048 || !ExternalUrlPolicy.isWebUrl(raw)) return ""
        val uri = runCatching { URI.create(raw) }.getOrNull() ?: return ""
        if (uri.port != -1 || uri.rawFragment != null || uri.rawUserInfo != null) return ""
        val host = uri.host.lowercase(java.util.Locale.ROOT)
        val path = uri.rawPath.orEmpty()
        if (host == "n2ch.net") {
            if (uri.scheme != "https" || !path.matches(Regex("/r/-/[A-Za-z0-9_]{1,60}/[0-9]{10}/?"))) return ""
            return "https://n2ch.net" + path.trimEnd('/') + "/?guid=ON"
        }
        if (uri.rawQuery != null) return ""
        if (ExternalUrlPolicy.isCheckerWebOrigin(raw)) {
            if (!path.matches(Regex("/sdemo/r/[A-Za-z0-9_]{1,60}/[0-9]{1,20}/?"))) return ""
            return "https://" + host + path.trimEnd('/') + "/"
        }
        val edge = ThreadOpener.validatedThreadUrl(raw)
        if (edge.isNotEmpty()) return edge
        val known = ThreadOpener.validated5chThreadUrl(raw).ifBlank { ThreadOpener.validatedOtherThreadUrl(raw) }
        if (known.isNotEmpty()) return known.trimEnd('/') + "/"
        if (!host.matches(Regex("[a-z0-9-]+(?:\\.[a-z0-9-]+)+")) ||
            !host.substringAfterLast('.').matches(Regex("[a-z]{2,63}")) ||
            host.endsWith(".local") || host.endsWith(".localhost") || host.endsWith(".internal")) return ""
        if (!path.matches(Regex("(?:/test/read\\.cgi/[A-Za-z0-9_]+/|/bbs/read\\.cgi/(?:[A-Za-z0-9_]+/)+|/[A-Za-z0-9_]+/res/)[0-9]{1,20}(?:/|\\.htm[l]?)?"))) return ""
        return uri.toASCIIString()
    }

    /** Derive the actual board network and board name from the saved thread, not
     * the archive search service. Also supports records from older app versions. */
    @JvmStatic fun boardLabel(providerName: String, stored: String, url: String): String {
        val provider = ArchiveProvider.entries.firstOrNull { it.name == providerName }
        val uri = runCatching { URI.create(url) }.getOrNull()
        val host = uri?.host.orEmpty().lowercase(java.util.Locale.ROOT)
        val path = uri?.rawPath.orEmpty()
        val code = Regex("^/(?:sdemo/r|r/-|test/read\\.cgi|bbs/read\\.cgi)/([A-Za-z0-9_]{1,60})/").find(path)?.groupValues?.get(1).orEmpty()
        val kyodemo = host == "www.kyodemo.net" || host == "kyodemo.net"
        val service = if (kyodemo) KyodemoOtherBoards.serviceFor(code) else null
        val network = when {
            provider == ArchiveProvider.EDGE_ARCHIVE || provider == ArchiveProvider.EDGE_KYODEMO -> "エッヂ"
            provider == ArchiveProvider.FIVECH_KYODEMO || provider == ArchiveProvider.FIVECH_NUKO -> "5ch"
            host == "bbs.punipuni.eu" -> "ぷにぷに"
            host == "bbs.jpnkn.com" -> "JPNKN"
            host == "kenmo.org" || host == "00c.org" -> "オルグ"
            host == "jbbs.shitaraba.net" -> "したらば"
            host == "machi.to" || host == "www.machi.to" -> "まちBBS"
            service != null -> service.label
            else -> host.ifBlank { "その他" }
        }
        // The stored label of new records already includes a verified network.
        if (stored.contains(" / ")) {
            val prefix = stored.substringBefore(" / ")
            if (prefix in KyodemoOtherBoards.services.map { it.label } + listOf("5ch", "エッヂ") || prefix == network)
                return stored
        }
        val otherCode = when (network) {
            "ぷにぷに" -> "e_p_" + code
            "JPNKN" -> "e_j_" + code
            "オルグ" -> "e_o_" + code
            else -> ""
        }
        val knownCode = if (service != null) code else otherCode
        val knownService = KyodemoOtherBoards.serviceFor(knownCode)
        val knownName = knownService?.let { s -> KyodemoOtherBoards.knownBoards(s).firstOrNull { it.code == knownCode }?.name }.orEmpty()
        val searchServiceName = ArchiveProvider.entries.any { it.label == stored }
        val label = if (provider == ArchiveProvider.EDGE_ARCHIVE || provider == ArchiveProvider.EDGE_KYODEMO) {
            if (code == "e_e_liveedge" || code.isEmpty()) "liveedge" else code
        } else if (stored.isNotBlank() && !searchServiceName) stored
        else knownName.ifBlank { code.ifBlank { "不明な板" } }
        return "$network / $label"
    }

    /** Archive menu order is independent of persisted legacy sort IDs. */
    @JvmStatic fun sortModes(): IntArray = intArrayOf(0, 1, 4, 5, 2, 3)
    @JvmStatic fun sortLabels(): Array<String> = arrayOf("新しい順", "古い順", "レス数が多い順", "レス数が少ない順", "板名順", "スレ作成日順")
    @JvmStatic fun sorted(source: List<SearchHistory.Entry>, mode: Int): List<SearchHistory.Entry> = when (mode) {
        4 -> source.sortedWith(compareByDescending<SearchHistory.Entry> { it.posts }.thenByDescending { it.viewedAt }.thenBy { it.url })
        5 -> source.sortedWith(compareBy<SearchHistory.Entry> { it.posts }.thenByDescending { it.viewedAt }.thenBy { it.url })
        2 -> source.map { it to boardLabel(it.site, it.board, it.url).lowercase(java.util.Locale.ROOT) }
            .sortedWith(compareBy<Pair<SearchHistory.Entry, String>> { it.second }
                .thenByDescending { it.first.viewedAt }.thenBy { it.first.url })
            .map { it.first }
        else -> SearchHistory.sorted(source, mode)
    }

    @JvmStatic fun fromThread(provider: ArchiveProvider, thread: ArchiveThread, board: String, target: String): SearchHistory.Entry? {
        val url = threadUrl(target)
        if (url.isEmpty() || thread.title.isBlank()) return null
        val label = boardLabel(provider.name, thread.board.ifBlank { board }, thread.url)
        return SearchHistory.Entry(url, provider.name, label,
            thread.date, "", System.currentTimeMillis(), thread.replies, thread.title)
    }

    private fun values(entry: SearchHistory.Entry) = ContentValues().apply {
        put("url", entry.url); put("provider", entry.site); put("board", entry.board)
        put("day", entry.date); put("title", entry.archiveTitle); put("viewed_at", entry.viewedAt); put("posts", entry.posts)
    }
    fun limit(context: Context): Int = HistoryRetention.normalize(
        AppSettings.prefs(context).getInt(LIMIT_KEY, HistoryRetention.DEFAULT))
    private fun trim(database: SQLiteDatabase, limit: Int) {
        if (limit == HistoryRetention.UNLIMITED) return
        database.execSQL("DELETE FROM recent WHERE url IN (SELECT url FROM recent ORDER BY viewed_at DESC, url ASC LIMIT -1 OFFSET ?)", arrayOf<Any>(limit))
    }
    fun updateLimit(context: Context, value: Int, completion: (Boolean) -> Unit) {
        val app = context.applicationContext
        SearchHistory.runAsync {
            completion(runCatching {
                val normalized = HistoryRetention.normalize(value)
                check(AppSettings.prefs(app).edit().putInt(LIMIT_KEY, normalized).commit())
                trim(db(app), normalized)
                true
            }.getOrDefault(false))
        }
    }
    private fun load(database: SQLiteDatabase, table: String, range: Pair<String, Array<String>>? = null, order: String = "viewed_at DESC, url ASC"): List<SearchHistory.Entry> {
        val rows = ArrayList<SearchHistory.Entry>()
        database.query(table, arrayOf("url","provider","board","day","title","viewed_at","posts"),
            range?.first,range?.second,null,null,order).use { c ->
            while (c.moveToNext()) rows.add(SearchHistory.Entry(c.getString(0), c.getString(1),
                c.getString(2), c.getString(3), "", c.getLong(5), c.getInt(6), c.getString(4)))
        }
        return rows
    }
    /** Called only on the shared history worker, with validated records. */
    internal fun backupRows(context: Context, favorites: Boolean): List<SearchHistory.Entry> =
        load(db(context), if (favorites) "favorites" else "recent")

    internal fun restoreRows(context: Context, recent: List<SearchHistory.Entry>, favorites: List<SearchHistory.Entry>) {
        val database = db(context)
        database.transaction {
            for ((table, rows) in listOf("recent" to recent, "favorites" to favorites)) {
                database.delete(table, null, null)
                for (row in rows) check(database.insertWithOnConflict(table, null, values(row),
                    SQLiteDatabase.CONFLICT_REPLACE) != -1L)
            }
        }
    }

    fun screenSnapshot(context: Context, favorites: Boolean, filter: HistoryFilter, sort: Int): SearchHistory.ScreenSnapshot {
        val database = db(context)
        val table = if (favorites) "favorites" else "recent"
        val range = filter.viewedRange()
        val order = when (sort) {
            1 -> "viewed_at ASC, url ASC"
            4 -> "posts DESC, viewed_at DESC, url ASC"
            5 -> "posts ASC, viewed_at DESC, url ASC"
            else -> "viewed_at DESC, url ASC"
        }
        val source = load(database, table, range, order)
        val total = if (range == null) source.size else database.rawQuery("SELECT COUNT(*) FROM " + table, null).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
        val keys = if (favorites && range == null) source.mapTo(HashSet()) { it.url } else HashSet<String>().apply {
            database.query("favorites", arrayOf("url"), null,null,null,null,null).use { c ->
                while (c.moveToNext()) add(c.getString(0))
            }
        }
        val recentCount = if (!favorites) total else database.rawQuery("SELECT COUNT(*) FROM recent", null).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
        val matched = if (filter.active()) source.filter { filter.matches(it) } else source
        return SearchHistory.ScreenSnapshot(if (sort == 0 || sort == 1 || sort == 4 || sort == 5) matched else sorted(matched, sort),
            recentCount, keys.size, keys, total)
    }
    fun record(context: Context, entry: SearchHistory.Entry) {
        if (!entry.isArchive || threadUrl(entry.url).isEmpty()) return
        val updated = SearchHistory.Entry(entry.url,entry.site,entry.board,entry.date,"",
            System.currentTimeMillis(),entry.posts,entry.archiveTitle)
        val app = context.applicationContext
        SearchHistory.runAsync {
            val database = db(app)
            database.transaction {
                check(database.insertWithOnConflict("recent",null,values(updated),SQLiteDatabase.CONFLICT_REPLACE) != -1L)
                trim(database,limit(app))
                database.update("favorites",values(updated),"url = ?",arrayOf(updated.url))
            }
        }
    }
    fun setFavorite(context: Context, entry: SearchHistory.Entry, enabled: Boolean) {
        val database = db(context)
        if (enabled) {
            require(entry.isArchive && threadUrl(entry.url).isNotEmpty())
            check(database.insertWithOnConflict("favorites",null,values(entry),SQLiteDatabase.CONFLICT_REPLACE) != -1L)
        } else database.delete("favorites","url = ?",arrayOf(entry.url))
    }
    fun addFavorite(context: Context, entry: SearchHistory.Entry, completed: (Boolean) -> Unit) {
        val app = context.applicationContext
        SearchHistory.runAsync { completed(runCatching { setFavorite(app,entry,true); true }.getOrDefault(false)) }
    }
    private fun delete(context: Context, table: String, urls: Set<String>) {
        val database = db(context)
        database.transaction {
            for (chunk in urls.chunked(400)) database.delete(table,
                "url IN (" + chunk.joinToString(",") { "?" } + ")", chunk.toTypedArray())
        }
    }
    fun deleteRecents(context: Context, urls: Set<String>) = delete(context,"recent",urls)
    fun removeFavorites(context: Context, urls: Set<String>) = delete(context,"favorites",urls)
    fun clearRecents(context: Context) { db(context).delete("recent",null,null) }
    fun clearFavorites(context: Context) { db(context).delete("favorites",null,null) }

    fun open(host: Activity, entry: SearchHistory.Entry, opened: () -> Unit) {
        val target = threadUrl(entry.url)
        if (target.isEmpty()) {
            Toast.makeText(host,"履歴のURLが無効です",Toast.LENGTH_SHORT).show()
            return
        }
        when {
            ThreadOpener.validatedThreadUrl(target).isNotEmpty() -> ThreadOpener.open(host,target,true,opened)
            ThreadOpener.validated5chThreadUrl(target).isNotEmpty() ||
                ThreadOpener.validatedOtherThreadUrl(target).isNotEmpty() -> ThreadOpener.open(host,target,false,opened)
            else -> if (BrowserLauncher.open(host,target)) opened()
        }
    }
}
