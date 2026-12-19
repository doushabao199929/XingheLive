package com.xinghe.livetv.data

/** M3U 解析出的一条频道记录。 */
data class ParsedEntry(
    val name: String,
    val group: String,
    val url: String,
)

/**
 * 通用的 M3U / M3U8 播放列表解析器。
 *
 * 兼容常见的 IPTV 列表写法：
 * ```
 * #EXTM3U
 * #EXTINF:-1 tvg-id="xxx" tvg-name="CCTV1" tvg-logo="..." group-title="央视",CCTV-1 综合
 * #EXTVLCOPT:http-user-agent=xxx
 * http://example.com/live/cctv1.m3u8
 * ```
 */
object M3UParser {

    private val attrRegex = Regex("""([A-Za-z0-9_\-]+)\s*=\s*"([^"]*)"""")

    private val supportedPrefixes = listOf("http://", "https://", "rtsp://", "rtsps://")

    fun isSupportedUrl(url: String): Boolean {
        val u = url.trim()
        return supportedPrefixes.any { u.startsWith(it, ignoreCase = true) }
    }

    fun parse(text: String): List<ParsedEntry> {
        val result = ArrayList<ParsedEntry>()
        val rawLines = text.replace("\uFEFF", "").split('\n')
        var pendingName: String? = null
        var pendingGroup: String = ""

        for (raw in rawLines) {
            val line = raw.trim()
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val comma = line.lastIndexOf(',')
                    val header = if (comma >= 0) line.substring(0, comma) else line
                    val title = if (comma >= 0) line.substring(comma + 1).trim() else ""
                    val attrs = HashMap<String, String>()
                    attrRegex.findAll(header).forEach { m ->
                        attrs[m.groupValues[1].lowercase()] = m.groupValues[2].trim()
                    }
                    pendingGroup = attrs["group-title"].orEmpty().ifEmpty { "未分组" }
                    // 标题与 tvg-name 都缺失时置空，取到地址后再从 URL 末段推导名称。
                    pendingName = title.ifEmpty { attrs["tvg-name"].orEmpty() }.ifEmpty { null }
                }

                line.startsWith("#") -> {
                    // #EXTM3U、#EXTVLCOPT、#EXTGRP 等指令行直接跳过。
                    // 特例：#EXTGRP:分组名 可以作为分组信息。
                    if (line.startsWith("#EXTGRP:", ignoreCase = true)) {
                        val g = line.substringAfter(':').trim()
                        if (g.isNotEmpty()) pendingGroup = g
                    }
                }

                else -> {
                    // 普通文本行视为播放地址。
                    if (isSupportedUrl(line)) {
                        result.add(
                            ParsedEntry(
                                name = (pendingName ?: fallbackName(line)).take(80),
                                group = pendingGroup.ifEmpty { "未分组" }.take(40),
                                url = line,
                            )
                        )
                    }
                    pendingName = null
                    pendingGroup = ""
                }
            }
        }
        return result
    }

    private fun fallbackName(url: String): String {
        val tail = url.substringAfterLast('/').substringBefore('?')
        return tail.ifEmpty { "未命名频道" }.let { if (it.contains(".")) it.substringBeforeLast('.') else it }
    }
}