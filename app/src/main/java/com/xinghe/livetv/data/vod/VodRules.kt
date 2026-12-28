package com.xinghe.livetv.data.vod

import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * 点播相关的纯规则函数（不依赖 Android 框架），覆盖：目录过滤排序、续播位置、
 * 时间/大小格式化、路径规范化、URL 编解码与 NAS 表单校验。均有 JVM 单元测试覆盖。
 */
object VodRules {

    /** ExoPlayer 可渐进播放的常见视频容器扩展名（不含 AVI / RMVB 等不支持的格式）。 */
    val VIDEO_EXTENSIONS: Set<String> = setOf(
        "mp4", "m4v", "mov", "mkv", "webm", "ts", "m2ts", "mts", "flv", "3gp", "3g2",
        "mpg", "mpeg", "wmv", "asf", "ogv", "ogg",
    )

    /** NAS 上常见的隐藏 / 系统目录（不以 . 开头的那些），浏览时不展示也不允许进入。 */
    private val SYSTEM_ENTRIES: Set<String> = setOf(
        "@eadir", "#recycle", "@recycle", "\$recycle.bin", "system volume information",
        "lost+found", ".trash", ".trashes", ".spotlight-v100", ".fseventsd", ".temporaryitems",
        "thumbnail", "thumbnails", "recycler",
    )

    /** 少于 5 秒的进度不值得续播。 */
    const val MIN_RESUME_MS = 5_000L

    /** 距离结尾不足 10 秒视为已看完，不再续播。 */
    const val RESUME_TAIL_MS = 10_000L

    // ───────────────────────── 文件类型 ─────────────────────────

    fun extensionOf(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
        val dot = base.lastIndexOf('.')
        return if (dot <= 0 || dot == base.length - 1) "" else base.substring(dot + 1).lowercase(Locale.US)
    }

    fun isVideoFile(name: String): Boolean = extensionOf(name) in VIDEO_EXTENSIONS

    /** 是否应当从 NAS 目录列表中隐藏（隐藏文件、系统目录）。 */
    fun isSystemEntry(name: String): Boolean {
        val n = name.trim()
        if (n.isEmpty()) return true
        if (n.startsWith(".")) return true
        return n.lowercase(Locale.US) in SYSTEM_ENTRIES
    }

    /** 过滤出文件夹 + 可播放的视频文件，文件夹优先，再按名称（忽略大小写）排序。 */
    fun sortEntries(entries: List<NasEntry>): List<NasEntry> =
        entries
            .filter { !isSystemEntry(it.name) }
            .filter { it.isDirectory || isVideoFile(it.name) }
            .sortedWith(
                compareBy<NasEntry> { !it.isDirectory }
                    .thenBy { it.name.lowercase(Locale.US) }
                    .thenBy { it.name }
            )

    // ───────────────────────── 续播与进度 ─────────────────────────

    /**
     * 根据已保存的进度计算本次应当跳转到的续播位置；不需要续播时返回 0。
     * 规则：保存位置不足 5 秒 → 从头；已知时长时距结尾不足 10 秒或已过 97% → 从头。
     */
    fun resumePosition(savedMs: Long, durationMs: Long): Long {
        if (savedMs < MIN_RESUME_MS) return 0
        if (durationMs > 0) {
            if (savedMs >= durationMs - RESUME_TAIL_MS) return 0
            if (savedMs.toDouble() >= durationMs.toDouble() * 0.97) return 0
        }
        return savedMs
    }

    /** 写入进度前裁剪：位置不足 5 秒或已接近结尾 → 返回 0（表示清除该视频的进度）。 */
    fun progressToStore(positionMs: Long, durationMs: Long): Long {
        if (positionMs < MIN_RESUME_MS) return 0
        if (durationMs > 0 && resumePosition(positionMs, durationMs) == 0L) return 0
        return positionMs
    }

    /**
     * 当前视频播完后是否自动播放下一个，以及下一个的索引。
     * 自动连播关闭时一律返回 null（播完即停，不自动播放）；开启时返回队列中的下一个索引，已是最后一个也返回 null。
     */
    fun nextIndexOnEnded(index: Int, queueSize: Int, autoPlayNext: Boolean): Int? {
        if (!autoPlayNext) return null
        if (index < 0 || index >= queueSize) return null
        val next = index + 1
        return if (next < queueSize) next else null
    }

    // ───────────────────────── 栏目显示（设置 → 栏目显示）─────────────────────────

    /**
     * 计算在「设置 → 栏目显示」中切换某个栏目（显示/隐藏）后的栏目可见列表与当前栏目。
     * - 直播模块默认开启；本地视频 / NAS 影视可自由隐藏或展示；
     * - 至少保留一个栏目可见：若本次操作会导致全部栏目都被隐藏，返回 null（拒绝该操作）；
     * - 若隐藏的正是当前正在浏览的栏目，自动切到下一个可见栏目（优先直播 → 本地视频 → NAS 影视）。
     *
     * @return Pair(可见栏目列表（固定顺序）, 切换后的当前栏目)；操作不被允许时为 null。
     */
    fun applyTabVisibility(
        currentTab: HomeTab,
        live: Boolean,
        local: Boolean,
        nas: Boolean,
        target: HomeTab,
        visible: Boolean,
    ): Pair<List<HomeTab>, HomeTab>? {
        val newLive = if (target == HomeTab.LIVE) visible else live
        val newLocal = if (target == HomeTab.LOCAL) visible else local
        val newNas = if (target == HomeTab.NAS) visible else nas
        val tabs = HomeTab.entries.filter { tab ->
            when (tab) {
                HomeTab.LIVE -> newLive
                HomeTab.LOCAL -> newLocal
                HomeTab.NAS -> newNas
            }
        }
        if (tabs.isEmpty()) return null
        val newTab = if (!visible && currentTab == target) {
            when {
                newLive -> HomeTab.LIVE
                newLocal -> HomeTab.LOCAL
                else -> HomeTab.NAS
            }
        } else {
            currentTab
        }
        return tabs to newTab
    }

    // ───────────────────────── 显示格式 ─────────────────────────

    /** 毫秒 → "mm:ss" 或 "h:mm:ss"；负数（未知时长）→ "--:--"。 */
    fun formatDuration(ms: Long): String {
        if (ms < 0) return "--:--"
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    /** 字节数 → 友好大小；未知（负数）→ 空串。 */
    fun formatSize(bytes: Long): String {
        if (bytes < 0) return ""
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        if (gb < 1024) return String.format(Locale.US, "%.2f GB", gb)
        return String.format(Locale.US, "%.2f TB", gb / 1024.0)
    }

    /** 倍速显示，例如 1.0 → "1.0x"，0.75 → "0.75x"。 */
    fun formatSpeed(speed: Float): String {
        val rounded = Math.round(speed * 100f) / 100f
        return if (rounded == rounded.toInt().toFloat()) String.format(Locale.US, "%.1fx", rounded)
        else "${rounded}x"
    }

    // ───────────────────────── 路径处理 ─────────────────────────

    /**
     * 规范化路径：统一分隔符为 /，以 / 开头，去掉重复斜杠与结尾斜杠，解析 "." 与 ".."。
     * 根目录返回 "/"。SMB 共享内路径与 WebDAV URL 路径共用。
     */
    fun normalizePath(path: String): String {
        val parts = path.replace('\\', '/').split('/')
        val clean = ArrayList<String>()
        for (raw in parts) {
            val p = raw
            if (p.isEmpty() || p == ".") continue
            if (p == "..") {
                if (clean.isNotEmpty()) clean.removeAt(clean.size - 1)
                continue
            }
            clean.add(p)
        }
        return if (clean.isEmpty()) "/" else "/" + clean.joinToString("/")
    }

    /** 取路径最后一段（名称）；根目录返回空串。 */
    fun lastSegment(path: String): String {
        val p = normalizePath(path)
        return if (p == "/") "" else p.substringAfterLast('/')
    }

    /** 取父目录；根目录仍返回 "/"。 */
    fun parentPath(path: String): String {
        val p = normalizePath(path)
        if (p == "/") return "/"
        val idx = p.lastIndexOf('/')
        return if (idx <= 0) "/" else p.substring(0, idx)
    }

    /** 拼接子路径。 */
    fun childPath(parent: String, name: String): String {
        val p = normalizePath(parent)
        return if (p == "/") "/$name" else "$p/$name"
    }

    // ───────────────────────── URL 编解码 ─────────────────────────

    private fun isUnreserved(c: Int): Boolean =
        c in 'A'.code..'Z'.code || c in 'a'.code..'z'.code || c in '0'.code..'9'.code ||
            c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code

    /** 对单个路径段做 UTF-8 百分号编码（保留 unreserved 字符，空格编码为 %20）。 */
    fun percentEncodeSegment(segment: String): String {
        if (segment.isEmpty()) return ""
        val bytes = segment.toByteArray(Charsets.UTF_8)
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            if (isUnreserved(c)) sb.append(c.toChar())
            else sb.append('%').append(String.format(Locale.US, "%02X", c))
        }
        return sb.toString()
    }

    /** 对完整路径做百分号编码（保留 / 分隔符）。 */
    fun percentEncodePath(path: String): String =
        path.split('/').joinToString("/") { percentEncodeSegment(it) }

    /** 百分号解码（UTF-8）；'+' 保持原样（路径里不是空格）；非法转义原样保留。 */
    fun percentDecode(s: String): String {
        if ('%' !in s) return s
        val out = ByteArrayOutputStream(s.length)
        var i = 0
        var plainStart = 0
        fun flush(end: Int) {
            if (end > plainStart) {
                val chunk = s.substring(plainStart, end).toByteArray(Charsets.UTF_8)
                out.write(chunk, 0, chunk.size)
            }
        }
        while (i < s.length) {
            if (s[i] == '%' && i + 2 < s.length) {
                val hi = Character.digit(s[i + 1], 16)
                val lo = Character.digit(s[i + 2], 16)
                if (hi >= 0 && lo >= 0) {
                    flush(i)
                    out.write((hi shl 4) or lo)
                    i += 3
                    plainStart = i
                    continue
                }
            }
            i++
        }
        flush(s.length)
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    /** 给 ExoPlayer 与进度记录用的 smb:// 地址（不包含用户名密码）。 */
    fun smbUri(server: NasServer, path: String): String {
        val share = percentEncodeSegment(server.share.trim('/'))
        val p = normalizePath(path)
        val pathPart = if (p == "/") "" else percentEncodePath(p)
        return "smb://${server.host}:${server.port}/$share$pathPart"
    }

    /** WebDAV 资源完整地址 = 服务器 origin + 编码后的绝对路径。 */
    fun webDavUrl(server: NasServer, path: String): String =
        server.url.trimEnd('/') + percentEncodePath(normalizePath(path))

    // ───────────────────────── NAS 表单校验 ─────────────────────────

    /**
     * 解析用户填写的 WebDAV 地址与子目录：
     * 返回 (origin, 起始目录)；地址非法返回 null。支持省略协议（默认 http://）以及地址中自带子路径。
     */
    fun parseWebDavLocation(urlInput: String, subDirInput: String): Pair<String, String>? {
        var s = urlInput.trim()
        if (s.isEmpty()) return null
        if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "http://$s"
        val schemeEnd = s.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = s.substring(0, schemeEnd).lowercase(Locale.US)
        if (scheme != "http" && scheme != "https") return null
        val rest = s.substring(schemeEnd + 3)
        val slash = rest.indexOf('/')
        val authority = (if (slash >= 0) rest.substring(0, slash) else rest).trim()
        val urlPath = if (slash >= 0) rest.substring(slash) else ""
        if (authority.isEmpty() || authority.any { it.isWhitespace() } || authority.contains('@')) return null
        // 端口部分必须是数字
        val colon = authority.lastIndexOf(':')
        if (colon >= 0 && colon < authority.length - 1) {
            val portPart = authority.substring(colon + 1)
            if (portPart.isNotEmpty() && portPart.toIntOrNull() == null) return null
        }
        val origin = "$scheme://$authority"
        val baseFromUrl = percentDecode(urlPath)
        val sub = subDirInput.trim()
        val combined = when {
            baseFromUrl.isBlank() || baseFromUrl == "/" -> if (sub.isEmpty()) "/" else "/$sub"
            sub.isEmpty() -> baseFromUrl
            else -> baseFromUrl.trimEnd('/') + "/" + sub
        }
        return origin to normalizePath(combined)
    }

    /**
     * 校验「添加 NAS」表单并生成服务器配置（id 由调用方生成）。
     * 失败时返回中文错误说明。
     */
    fun buildServer(id: String, form: NasForm): NasFormResult {
        return when (form.protocol) {
            NasProtocol.SMB -> buildSmbServer(id, form)
            NasProtocol.WEBDAV -> buildWebDavServer(id, form)
            NasProtocol.FTP -> buildFtpServer(id, form)
        }
    }

    private fun buildSmbServer(id: String, form: NasForm): NasFormResult {
        var host = form.host.trim()
        if (host.startsWith("smb://", ignoreCase = true)) host = host.substring(6)
        host = host.trimEnd('/')
        if (host.isEmpty()) return NasFormResult.Error("请填写 SMB 服务器地址（NAS 的 IP 或主机名）")
        if (host.any { it.isWhitespace() }) return NasFormResult.Error("SMB 服务器地址不能包含空格")
        if (host.contains('/')) return NasFormResult.Error("SMB 服务器地址只填 IP 或主机名；共享文件夹请填在下方「共享名」")
        var portText = form.port.trim()
        // 允许用户把「主机:端口」一起填进地址栏
        val colon = host.indexOf(':')
        if (colon > 0 && host.indexOf(':', colon + 1) < 0) {
            val portInHost = host.substring(colon + 1)
            if (portInHost.isNotEmpty() && portInHost.all { it.isDigit() }) {
                if (portText.isEmpty() || portText == "445") portText = portInHost
                host = host.substring(0, colon)
            }
        }
        if (host.isEmpty()) return NasFormResult.Error("请填写 SMB 服务器地址（NAS 的 IP 或主机名）")
        val port = if (portText.isEmpty()) 445 else portText.toIntOrNull()
            ?: return NasFormResult.Error("端口必须是 1–65535 之间的数字")
        if (port !in 1..65535) return NasFormResult.Error("端口必须是 1–65535 之间的数字")
        val share = form.share.trim().trim('/')
        if (share.isEmpty()) return NasFormResult.Error("请填写共享文件夹名称（例如 video、homes）")
        if (share.contains('/')) return NasFormResult.Error("共享名不能包含 /（进入后可以选择子目录）")
        val basePath = normalizePath(form.basePath.ifBlank { "/" })
        val name = form.name.trim().ifEmpty { share }.take(40)
        return NasFormResult.Ok(
            NasServer(
                id = id,
                name = name,
                protocol = NasProtocol.SMB,
                host = host,
                port = port,
                share = share,
                url = "",
                basePath = basePath,
                username = form.username.trim(),
                password = form.password,
                domain = form.domain.trim(),
            )
        )
    }

    /** FTP：host + port(默认 21) + 起始目录 + 账号密码（被动模式）。 */
    private fun buildFtpServer(id: String, form: NasForm): NasFormResult {
        var host = form.host.trim()
        if (host.startsWith("ftp://", ignoreCase = true)) host = host.substring(6)
        host = host.trimEnd('/')
        if (host.isEmpty()) return NasFormResult.Error("请填写 FTP 服务器地址（NAS 的 IP 或主机名）")
        if (host.any { it.isWhitespace() }) return NasFormResult.Error("FTP 服务器地址不能包含空格")
        if (host.contains('/')) return NasFormResult.Error("FTP 服务器地址只填 IP 或主机名；文件夹请填在「起始目录」")
        var hostOnly = host
        var port: Int? = null
        val colon = host.indexOf(':')
        if (colon > 0 && host.indexOf(':', colon + 1) < 0) {
            val p = host.substring(colon + 1).toIntOrNull()
                ?: return NasFormResult.Error("端口必须是 1–65535 之间的数字（FTP 默认 21）")
            hostOnly = host.substring(0, colon)
            port = p
        }
        val portText = form.port.trim()
        if (portText.isNotEmpty()) {
            val p = portText.toIntOrNull()
                ?: return NasFormResult.Error("端口必须是 1–65535 之间的数字（FTP 默认 21）")
            if (port == null) port = p
        }
        val finalPort = port ?: 21
        if (finalPort !in 1..65535) return NasFormResult.Error("端口必须是 1–65535 之间的数字（FTP 默认 21）")
        val rawBase = form.basePath.trim().replace('\\', '/').ifEmpty { "/" }
        val base = normalizePath(if (rawBase.startsWith("/")) rawBase else "/$rawBase")
        val name = form.name.trim().ifEmpty { "FTP · $hostOnly" }.take(40)
        return NasFormResult.Ok(
            NasServer(
                id = id,
                name = name,
                protocol = NasProtocol.FTP,
                host = hostOnly,
                port = finalPort,
                share = "",
                url = "",
                basePath = base,
                username = form.username.trim(),
                password = form.password,
                domain = "",
            )
        )
    }

    private fun buildWebDavServer(id: String, form: NasForm): NasFormResult {
        val (origin, base) = parseWebDavLocation(form.url, form.basePath)
            ?: return NasFormResult.Error("WebDAV 地址格式不正确，例如 http://192.168.1.10:5005 或 https://nas.example.com:5006")
        val authority = origin.substringAfter("://")
        val hostOnly = authority.substringBeforeLast(':').ifEmpty { authority }
        val name = form.name.trim().ifEmpty { hostOnly }.take(40)
        return NasFormResult.Ok(
            NasServer(
                id = id,
                name = name,
                protocol = NasProtocol.WEBDAV,
                host = hostOnly,
                port = 0,
                share = "",
                url = origin,
                basePath = base,
                username = form.username.trim(),
                password = form.password,
                domain = "",
            )
        )
    }
}
