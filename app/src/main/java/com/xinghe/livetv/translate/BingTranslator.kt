package com.xinghe.livetv.translate

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** 必应翻译调用失败时抛出，message 为可直接展示给用户的中文说明。 */
class TranslateException(message: String) : Exception(message)

/**
 * 必应翻译（Bing Translator）客户端。
 *
 * 走必应翻译网页版（www.bing.com/translator → cn.bing.com）使用的免费公开接口，无需申请密钥：
 * 1. GET 翻译页面，收集 Cookie，并从 HTML 中取回 IG、IID 及 params_AbusePreventionHelper 中的 key / token；
 * 2. POST /ttranslatev3 提交待翻译文本，解析 JSON 返回译文。
 * 页面会话缓存在内存中（约 40 分钟），过期或接口返回 401/403 等时自动重新获取并重试一次。
 *
 * 所有方法均为阻塞调用，请在 IO 线程执行。
 */
class BingTranslator {

    private data class Session(
        val host: String,
        val ig: String,
        val iid: String,
        val key: String,
        val token: String,
        val cookies: String,
        val createdAt: Long,
    )

    /** 内部信号：当前会话不可用，需要重新获取。 */
    private class NeedsNewSession(message: String) : Exception(message)

    @Volatile
    private var session: Session? = null

    /**
     * 把 [text] 从 [fromBingCode]（如 "en"、"ja"，或 "auto" 自动检测）翻译成 [toBingCode]（默认简体中文 "zh-Hans"）。
     */
    @Synchronized
    fun translate(text: String, fromBingCode: String, toBingCode: String = "zh-Hans"): String {
        val input = text.trim().take(MAX_INPUT_CHARS)
        if (input.isEmpty()) return ""
        val from = if (fromBingCode.isBlank() || fromBingCode == "auto") "auto-detect" else fromBingCode
        val cached = session?.takeIf { System.currentTimeMillis() - it.createdAt < SESSION_TTL_MS }
        val s = cached ?: createSession()
        return try {
            postTranslate(s, input, from, toBingCode)
        } catch (e: NeedsNewSession) {
            session = null
            val fresh = createSession()
            try {
                postTranslate(fresh, input, from, toBingCode)
            } catch (e2: NeedsNewSession) {
                throw TranslateException(e2.message ?: "必应翻译暂时不可用")
            }
        }
    }

    // ───────────── 会话（页面令牌） ─────────────

    private fun createSession(): Session {
        var url = URL(TRANSLATOR_PAGE)
        val cookies = LinkedHashMap<String, String>()
        var redirects = 0

        while (true) {
            val conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                if (cookies.isNotEmpty()) setRequestProperty("Cookie", cookieHeader(cookies))
            }
            try {
                val code = conn.responseCode
                collectCookies(conn, cookies)
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (location.isNullOrBlank() || ++redirects > MAX_REDIRECTS) {
                        throw TranslateException("必应翻译页面跳转异常")
                    }
                    url = URL(url, location)
                    continue
                }
                if (code != 200) {
                    conn.disconnect()
                    throw TranslateException("必应翻译页面访问失败（HTTP $code）")
                }
                val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                conn.disconnect()

                val ig = Regex("IG:\"([^\"]+)\"").find(html)?.groupValues?.get(1)
                    ?: throw TranslateException("必应翻译页面解析失败（IG）")
                val iid = Regex("data-iid=\"([^\"]+)\"").find(html)?.groupValues?.get(1)
                    ?: throw TranslateException("必应翻译页面解析失败（IID）")
                val helper = Regex("params_AbusePreventionHelper\\s*=\\s*\\[(\\d+),\"([^\"]+)\",(\\d+)\\]")
                    .find(html)
                    ?: throw TranslateException("必应翻译页面解析失败（令牌）")

                val created = Session(
                    host = url.host,
                    ig = ig,
                    iid = iid,
                    key = helper.groupValues[1],
                    token = helper.groupValues[2],
                    cookies = cookieHeader(cookies),
                    createdAt = System.currentTimeMillis(),
                )
                session = created
                return created
            } catch (e: TranslateException) {
                conn.disconnect()
                throw e
            } catch (e: IOException) {
                conn.disconnect()
                throw TranslateException("无法连接必应翻译，请检查网络（${e.message ?: "IO 错误"}）")
            }
        }
    }

    private fun collectCookies(conn: HttpURLConnection, jar: MutableMap<String, String>) {
        val values = conn.headerFields
            ?.entries
            ?.firstOrNull { it.key.equals("Set-Cookie", ignoreCase = true) }
            ?.value
            ?: return
        for (raw in values) {
            val pair = raw.substringBefore(';').trim()
            val idx = pair.indexOf('=')
            if (idx > 0) {
                jar[pair.substring(0, idx).trim()] = pair.substring(idx + 1).trim()
            }
        }
    }

    private fun cookieHeader(jar: Map<String, String>): String =
        jar.entries.joinToString("; ") { "${it.key}=${it.value}" }

    // ───────────── 翻译请求 ─────────────

    private fun postTranslate(s: Session, text: String, from: String, to: String): String {
        val endpoint = "https://${s.host}/ttranslatev3?isVertical=1&&IG=${s.ig}&IID=${s.iid}"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("Origin", "https://${s.host}")
            setRequestProperty("Referer", "https://${s.host}/translator")
            setRequestProperty("Cookie", s.cookies)
        }
        val form = buildString {
            append("fromLang=").append(enc(from))
            append("&to=").append(enc(to))
            append("&text=").append(enc(text))
            append("&token=").append(enc(s.token))
            append("&key=").append(enc(s.key))
        }
        try {
            conn.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code == 401 || code == 403 || code == 429 || code in 500..599) {
                conn.disconnect()
                throw NeedsNewSession("必应翻译暂时拒绝了请求（HTTP $code），请稍后再试")
            }
            if (code != 200) {
                conn.disconnect()
                throw TranslateException("必应翻译请求失败（HTTP $code）")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            return parseResult(body)
        } catch (e: NeedsNewSession) {
            throw e
        } catch (e: TranslateException) {
            throw e
        } catch (e: IOException) {
            conn.disconnect()
            throw TranslateException("必应翻译网络错误（${e.message ?: "IO 错误"}）")
        }
    }

    private fun parseResult(body: String): String {
        val trimmed = body.trim()
        if (trimmed.startsWith("[")) {
            return try {
                val arr = JSONArray(trimmed)
                val first = arr.getJSONObject(0)
                val translations = first.getJSONArray("translations")
                val out = translations.getJSONObject(0).optString("text")
                if (out.isBlank()) throw TranslateException("必应翻译返回了空结果")
                out
            } catch (e: TranslateException) {
                throw e
            } catch (_: Exception) {
                throw TranslateException("必应翻译结果解析失败")
            }
        }
        // 非数组响应：通常是 {"ShowCaptcha":true} 或错误对象，重新拿会话后再试一次。
        val obj = runCatching { JSONObject(trimmed) }.getOrNull()
        if (obj?.optBoolean("ShowCaptcha") == true) {
            throw NeedsNewSession("必应翻译请求过于频繁，请稍后再试")
        }
        throw NeedsNewSession("必应翻译返回异常响应，请稍后再试")
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    companion object {
        /** 使用较新的桌面 Chrome UA：旧版 Edge UA 会被必应接口以 403 拒绝。 */
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36"

        private const val TRANSLATOR_PAGE = "https://www.bing.com/translator"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val MAX_REDIRECTS = 5
        private const val MAX_INPUT_CHARS = 600
        private const val SESSION_TTL_MS = 40L * 60 * 1000
    }
}