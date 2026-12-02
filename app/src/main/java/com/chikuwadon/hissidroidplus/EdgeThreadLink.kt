package com.chikuwadon.hissidroidplus

import java.net.URI
import java.util.regex.Pattern

/** Normalize known Edge URLs to the ChMate-compatible /test/read.cgi/ form. */
object EdgeThreadLink {
    private val ARCHIVE = Pattern.compile(
        "^/sdemo/r/e_e_([A-Za-z0-9_]{1,60})/(\\d{10,20})(?:/(\\d{1,6}))?/?$"
    )
    private val SHORT = Pattern.compile(
        "^/([A-Za-z0-9_]{1,60})/(\\d{10,20})(?:/(\\d{1,6}))?/?$"
    )
    private val READ_CGI = Pattern.compile(
        "^/test/read\\.cgi/([A-Za-z0-9_]{1,60})/(\\d{10,20})(?:/(\\d{1,6}))?/?$"
    )

    internal data class Target(val board: String, val key: String, val response: String?)

    /** Only known thread/post paths on exact web origins are accepted.
     * Use the raw path to reject encoded separators and disguised paths. */
    internal fun parse(input: String?): Target? {
        if (input.isNullOrEmpty() || input.length > 8192 || !ExternalUrlPolicy.isWebUrl(input)) return null
        val uri = URI.create(input)
        if (uri.port != -1) return null
        val path = uri.rawPath ?: return null
        val matched = when {
            uri.host.equals("kyodemo.net", true) || uri.host.equals("www.kyodemo.net", true) ->
                ARCHIVE.matcher(path)
            uri.host.equals("bbs.eddibb.cc", true) -> {
                val short = SHORT.matcher(path)
                if (short.matches()) short else READ_CGI.matcher(path)
            }
            else -> return null
        }
        if (!matched.matches()) return null
        return Target(matched.group(1), matched.group(2), matched.group(3))
    }

    @JvmStatic
    fun original(input: String?): String {
        val target = parse(input) ?: return input.orEmpty()
        return "https://bbs.eddibb.cc/test/read.cgi/${target.board}/${target.key}/" + target.response.orEmpty()
    }
}
