package com.xinghe.livetv.data.vod

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory

/**
 * WebDAV 协议中与网络无关的纯逻辑：PROPFIND 请求体、207 Multi-Status 响应解析、Basic 鉴权、href 归一化。
 * 仅依赖 JDK（DOM / Base64 / SimpleDateFormat），可在 JVM 单元测试中直接验证。
 */
object WebDavProtocol {

    /** 只列当前目录的一层（文件夹 + 文件）。 */
    const val DEPTH = "1"

    /** PROPFIND 请求体：只要浏览目录需要的属性。 */
    val PROPFIND_BODY: String =
        "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
            "<d:propfind xmlns:d=\"DAV:\"><d:prop>" +
            "<d:displayname/><d:resourcetype/><d:getcontentlength/><d:getlastmodified/><d:getcontenttype/>" +
            "</d:prop></d:propfind>"

    /** 解析到的单个 DAV 资源。path 为解码后的 URL 绝对路径（以 / 开头、无结尾斜杠）。 */
    data class DavResource(
        val path: String,
        val name: String,
        val isDirectory: Boolean,
        val sizeBytes: Long = -1L,
        val lastModified: Long = 0L,
    )

    /** Basic 鉴权头；用户名与密码都为空时返回 null（匿名访问）。 */
    fun basicAuthHeader(username: String, password: String): String? {
        if (username.isEmpty() && password.isEmpty()) return null
        val raw = "$username:$password".toByteArray(Charsets.UTF_8)
        return "Basic " + Base64.getEncoder().encodeToString(raw)
    }

    /**
     * 解析 PROPFIND（Depth: 1）返回的 207 Multi-Status XML。
     *
     * - 只读取状态为 2xx 的 propstat（没有状态时取第一个 prop）；
     * - 跳过目录自身（path == basePath）；
     * - href 支持绝对路径、完整 URL、百分号编码（中文 / 空格）；'+' 当作普通字符；
     * - displayname 为空时用路径最后一段作为名称。
     */
    fun parseMultistatus(xml: String, basePath: String): List<DavResource> {
        val normalizedBase = VodRules.normalizePath(basePath)
        val doc = parseXml(xml)
        val result = ArrayList<DavResource>()
        val responses = doc.getElementsByTagNameNS("*", "response")
        for (i in 0 until responses.length) {
            val resp = responses.item(i) as? Element ?: continue
            val href = childText(resp, "href")?.trim().orEmpty()
            if (href.isEmpty()) continue
            val path = hrefToPath(href) ?: continue
            if (path == normalizedBase) continue
            // 个别服务器会多返回父目录条目，过滤掉避免出现“返回上级”的假文件夹
            if (path == VodRules.parentPath(normalizedBase) && path != normalizedBase) continue
            if (path == "/") continue

            val prop = pickOkProp(resp) ?: continue
            val isDirectory = hasDescendant(prop, "collection")
            val displayName = childText(prop, "displayname")?.trim().orEmpty()
            val size = childText(prop, "getcontentlength")?.trim()?.toLongOrNull() ?: -1L
            val modified = childText(prop, "getlastmodified")?.let { parseHttpDate(it.trim()) } ?: 0L
            val name = displayName.ifEmpty { VodRules.lastSegment(path) }
            if (name.isEmpty()) continue
            result.add(
                DavResource(
                    path = path,
                    name = name,
                    isDirectory = isDirectory,
                    sizeBytes = if (isDirectory) -1L else size,
                    lastModified = modified,
                )
            )
        }
        return result
    }

    /** 把 href（绝对 URL / 绝对路径，可能带百分号编码）转成规范化解码路径；无法解析返回 null。 */
    fun hrefToPath(href: String): String? {
        val h = href.trim()
        if (h.isEmpty()) return null
        val rawPath: String = if (h.startsWith("http://", true) || h.startsWith("https://", true)) {
            val parsed = runCatching { URI(h).rawPath }.getOrNull()
            if (parsed != null) {
                parsed
            } else {
                // href 含非法 URI 字符（例如未编码的空格）：手工跳过 scheme://authority
                val start = h.indexOf("://") + 3
                val slash = h.indexOf('/', start)
                if (slash < 0) "/" else h.substring(slash).substringBefore('?').substringBefore('#')
            }
        } else {
            h.substringBefore('?').substringBefore('#')
        }
        if (rawPath.isEmpty()) return "/"
        if (!rawPath.startsWith("/")) return null
        return VodRules.normalizePath(VodRules.percentDecode(rawPath))
    }

    /** RFC 1123 / RFC 850 风格的 HTTP 日期 → 毫秒时间戳；无法解析返回 0。 */
    fun parseHttpDate(text: String): Long {
        if (text.isEmpty()) return 0L
        val patterns = arrayOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEEE, dd-MMM-yy HH:mm:ss zzz",
            "EEE MMM d HH:mm:ss yyyy",
        )
        for (p in patterns) {
            val sdf = SimpleDateFormat(p, Locale.US).apply { timeZone = TimeZone.getTimeZone("GMT") }
            val t = runCatching { sdf.parse(text)?.time ?: 0L }.getOrDefault(0L)
            if (t > 0) return t
        }
        return 0L
    }

    // ───────────────────────── XML 内部工具 ─────────────────────────

    private fun parseXml(xml: String): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            // 尽力禁用 DOCTYPE（不同 Android 版本的 XML 实现支持度不同，不支持则忽略）
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            isExpandEntityReferences = false
        }
        val builder = factory.newDocumentBuilder()
        return builder.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
    }

    private fun localNameOf(node: Node): String = node.localName ?: node.nodeName.substringAfter(':')

    private fun directChildren(parent: Element, localName: String): List<Element> {
        val out = ArrayList<Element>()
        var n = parent.firstChild
        while (n != null) {
            if (n is Element && localNameOf(n) == localName) out.add(n)
            n = n.nextSibling
        }
        return out
    }

    private fun childText(parent: Element, localName: String): String? {
        val c = directChildren(parent, localName).firstOrNull() ?: return null
        return c.textContent
    }

    private fun hasDescendant(parent: Element, localName: String): Boolean =
        parent.getElementsByTagNameNS("*", localName).length > 0

    /** 取一个 propstat 中的 prop：优先状态码 2xx 的 propstat；没有状态信息时取第一个 prop。 */
    private fun pickOkProp(response: Element): Element? {
        val propstats = directChildren(response, "propstat")
        var fallback: Element? = null
        for (ps in propstats) {
            val prop = directChildren(ps, "prop").firstOrNull() ?: continue
            if (fallback == null) fallback = prop
            val status = childText(ps, "status")?.trim().orEmpty()
            if (status.isEmpty() || Regex("""\s2\d\d\s""").containsMatchIn(" $status ")) return prop
        }
        // 少数实现把 prop 直接放在 response 下
        return fallback ?: directChildren(response, "prop").firstOrNull()
    }
}
