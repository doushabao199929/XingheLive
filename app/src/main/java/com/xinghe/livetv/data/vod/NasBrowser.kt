package com.xinghe.livetv.data.vod

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * NAS 目录浏览的统一接口（阻塞式，必须在 IO 线程调用）。
 * list(path) 只返回当前目录下可展示的项：文件夹 + 视频文件，已过滤系统/隐藏项并按「文件夹优先、名称排序」排列。
 */
interface NasBrowser {
    @Throws(IOException::class)
    fun list(path: String): List<NasEntry>
}

/** 根据服务器协议创建对应的浏览器。 */
object NasBrowserFactory {
    fun create(server: NasServer): NasBrowser = when (server.protocol) {
        NasProtocol.SMB -> SmbBrowser(server)
        NasProtocol.WEBDAV -> WebDavBrowser(server)
        NasProtocol.FTP -> FtpBrowser(server)
    }
}

/** WebDAV 服务器返回了非预期的 HTTP 状态码。 */
class WebDavHttpException(val status: Int, message: String) : IOException(message)

/**
 * WebDAV 目录浏览：向目录地址发送 PROPFIND（Depth: 1，Basic 鉴权），解析 207 Multi-Status。
 * 资源文件本身由 ExoPlayer 通过 HTTP GET（带相同的 Authorization 头）直接播放。
 */
class WebDavBrowser(private val server: NasServer) : NasBrowser {

    override fun list(path: String): List<NasEntry> {
        val normPath = VodRules.normalizePath(path)
        var url = URL(dirUrl(normPath))
        var redirects = 0
        while (true) {
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "PROPFIND"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                doInput = true
                doOutput = true
                setRequestProperty("Depth", WebDavProtocol.DEPTH)
                setRequestProperty("Content-Type", "application/xml; charset=utf-8")
                setRequestProperty("Accept", "application/xml, text/xml, */*")
                setRequestProperty("User-Agent", "XingheLive WebDAV Client")
                WebDavProtocol.basicAuthHeader(server.username, server.password)?.let {
                    setRequestProperty("Authorization", it)
                }
            }
            try {
                val body = WebDavProtocol.PROPFIND_BODY.toByteArray(Charsets.UTF_8)
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                        throw IOException("WebDAV 重定向异常（HTTP $code）")
                    }
                    url = URL(url, location)
                    redirects++
                    continue
                }
                if (code == 207 || code == 200) {
                    val text = conn.inputStream.use { input ->
                        String(readLimited(input, MAX_RESPONSE_BYTES), Charsets.UTF_8)
                    }
                    val resources = WebDavProtocol.parseMultistatus(text, normPath)
                    return VodRules.sortEntries(
                        resources.map { r ->
                            NasEntry(
                                name = r.name,
                                path = r.path,
                                isDirectory = r.isDirectory,
                                sizeBytes = r.sizeBytes,
                                lastModified = r.lastModified,
                            )
                        }
                    )
                }
                throw WebDavHttpException(code, "WebDAV PROPFIND 失败：HTTP $code")
            } finally {
                conn.disconnect()
            }
        }
    }

    /** 目录请求地址：以 / 结尾，兼容对目录不带斜杠会 301 的服务器。 */
    private fun dirUrl(normPath: String): String {
        val base = VodRules.webDavUrl(server, normPath)
        return if (base.endsWith("/")) base else "$base/"
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) throw IOException("WebDAV 目录响应过大")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 20_000
        private const val MAX_REDIRECTS = 3
        private const val MAX_RESPONSE_BYTES = 16 * 1024 * 1024
    }
}

/** 把 NAS 连接/浏览/播放过程中的异常翻译成用户能看懂的中文提示。 */
object NasErrors {

    fun describe(e: Throwable, server: NasServer? = null): String {
        val chain = generateSequence(e) { cur -> if (cur.cause === cur) null else cur.cause }.take(8).toList()

        chain.filterIsInstance<WebDavHttpException>().firstOrNull()?.let {
            return describeWebDavStatus(it.status)
        }

        val types = chain.map { it.javaClass.name }
        val raw = chain.mapNotNull { it.message }.joinToString(" | ")
        val lower = raw.lowercase()

        // ── SMB 认证 / 权限 / 共享相关 ──
        if (types.any { it.endsWith("SmbAuthException") } ||
            "status_logon_failure" in lower || "logon failure" in lower ||
            "status_wrong_password" in lower || "status_account_restriction" in lower
        ) {
            return "SMB 认证失败：用户名或密码不正确（域环境请同时填写域名）"
        }
        if ("account is disabled" in lower || "status_account_disabled" in lower) {
            return "SMB 账号已被禁用，请在 NAS 上检查该账号状态"
        }
        if ("status_bad_network_name" in lower || "network name cannot be found" in lower ||
            "specified share" in lower || "status_share_not_found" in lower
        ) {
            val share = server?.share?.takeIf { it.isNotBlank() }?.let { "「$it」" } ?: ""
            return "找不到共享文件夹$share，请检查共享名是否正确"
        }
        if ("status_access_denied" in lower || "access is denied" in lower || "status_cannot_delete" in lower) {
            return "没有访问权限：请检查该账号对此共享目录的读取权限"
        }
        if ("status_object_name_not_found" in lower || "status_object_path_not_found" in lower ||
            "no such file or directory" in lower
        ) {
            return "NAS 上的目录或文件不存在（可能已被移动、删除或重命名）"
        }
        if ("status_user_session_deleted" in lower || "status_network_session_expired" in lower ||
            "session expired" in lower || "status_invalid_handle" in lower
        ) {
            return "NAS 会话已失效，请返回重试"
        }

        // ── 网络层 ──
        if (chain.any { it is UnknownHostException }) {
            val host = server?.host?.takeIf { it.isNotBlank() }?.let { "「$it」" } ?: ""
            return "无法解析 NAS 地址$host，请检查 IP 或主机名是否填写正确"
        }
        if (chain.any { it is SocketTimeoutException || it is ConnectException || it is NoRouteToHostException } ||
            "timed out" in lower || "timeout" in lower || "failed to connect" in lower ||
            "connection refused" in lower || "no route to host" in lower ||
            "network is unreachable" in lower || "no response" in lower ||
            "connection reset" in lower || "broken pipe" in lower || "failed to negotiate" in lower
        ) {
            val addr = server?.let { "${it.host}${if (it.protocol == NasProtocol.SMB) ":${it.port}" else ""}" } ?: ""
            return "无法连接到 NAS${if (addr.isNotBlank()) "（$addr）" else ""}，请确认 NAS 已开机、地址端口正确且与本机处于同一局域网"
        }
        if (chain.any { it is javax.net.ssl.SSLException }) {
            return "HTTPS 证书校验失败：请确认 NAS 的证书受信任，或改用 http 地址 / 开启安全的证书配置"
        }

        val detail = raw.ifBlank { e.javaClass.simpleName }.take(120)
        return "连接失败：$detail"
    }

    private fun describeWebDavStatus(status: Int): String = when (status) {
        401 -> "WebDAV 认证失败：用户名或密码不正确"
        403 -> "WebDAV 拒绝访问：该账号没有此目录的权限"
        404 -> "WebDAV 地址或目录不存在，请检查服务器地址和起始目录"
        405, 501 -> "该地址不支持 WebDAV（PROPFIND 被拒绝），请确认端口和路径"
        409, 423 -> "WebDAV 目录被锁定或状态冲突（HTTP $status）"
        507 -> "NAS 存储空间不足（HTTP 507）"
        in 500..599 -> "WebDAV 服务器内部错误（HTTP $status），请检查 NAS 上的 WebDAV 服务是否正常"
        else -> "WebDAV 服务器返回错误（HTTP $status）"
    }
}
