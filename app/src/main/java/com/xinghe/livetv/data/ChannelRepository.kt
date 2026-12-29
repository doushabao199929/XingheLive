package com.xinghe.livetv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 本地数据仓库：自定义频道、收藏、上次播放的频道、画面比例等，
 * 以及拉取远程 M3U 播放列表的网络方法。
 */
class ChannelRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("xinghe_live_prefs", Context.MODE_PRIVATE)

    // ───────────── 自定义频道 ─────────────

    /** v1.7.1：用户删除的内置频道 id 集合（内置频道也允许删除，重启后保持删除状态）。 */
    fun loadHiddenBuiltIns(): Set<String> = prefs.getStringSet(KEY_HIDDEN_BUILTINS, emptySet())?.toSet() ?: emptySet()

    fun saveHiddenBuiltIns(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_HIDDEN_BUILTINS, HashSet(ids)).apply()
    }

    fun loadCustomChannels(): List<Channel> {
        val raw = prefs.getString(KEY_CUSTOM, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val name = o.optString("name")
                    val url = o.optString("url")
                    if (id.isNotEmpty() && name.isNotEmpty() && url.isNotEmpty()) {
                        add(
                            Channel(
                                id = id,
                                name = name,
                                group = o.optString("group").ifEmpty { "我的频道" },
                                url = url,
                                builtIn = false,
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomChannels(list: List<Channel>) {
        val arr = JSONArray()
        for (ch in list) {
            arr.put(
                JSONObject().apply {
                    put("id", ch.id)
                    put("name", ch.name)
                    put("group", ch.group)
                    put("url", ch.url)
                }
            )
        }
        prefs.edit().putString(KEY_CUSTOM, arr.toString()).apply()
    }

    // ───────────── 收藏 ─────────────

    fun loadFavorites(): Set<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()

    fun saveFavorites(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITES, HashSet(ids)).apply()
    }

    // ───────────── 上次播放 ─────────────

    fun loadLastChannelId(): String? = prefs.getString(KEY_LAST_CHANNEL, null)

    fun saveLastChannelId(id: String?) {
        val editor = prefs.edit()
        if (id == null) editor.remove(KEY_LAST_CHANNEL) else editor.putString(KEY_LAST_CHANNEL, id)
        editor.apply()
    }

    // ───────────── 画面比例 ─────────────

    fun loadAspectMode(): AspectMode {
        val name = prefs.getString(KEY_ASPECT_MODE, null) ?: return AspectMode.FIT
        return runCatching { AspectMode.valueOf(name) }.getOrDefault(AspectMode.FIT)
    }

    fun saveAspectMode(mode: AspectMode) {
        prefs.edit().putString(KEY_ASPECT_MODE, mode.name).apply()
    }

    // ───────────── 界面主题 ─────────────

    /** 读取上次选择的主题 id；没有记录或记录无效时由调用方回退到默认主题。 */
    fun loadThemeId(): String? = prefs.getString(KEY_THEME_ID, null)

    fun saveThemeId(themeId: String) {
        prefs.edit().putString(KEY_THEME_ID, themeId).apply()
    }

    // ───────────── 网络：拉取 M3U ─────────────

    /**
     * 下载远程 M3U 播放列表文本。手动处理跨协议重定向，限制最大 8MB。
     */
    @Throws(IOException::class)
    fun fetchPlaylist(url: String): String {
        var current = URL(url.trim())
        var redirects = 0

        while (true) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 25_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/x-mpegURL, application/vnd.apple.mpegurl, text/plain, */*")
                setRequestProperty("Accept-Encoding", "identity")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                        throw IOException("重定向异常（HTTP $code）")
                    }
                    current = URL(current, location)
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IOException("服务器返回 HTTP $code")
                }
                val bytes = conn.inputStream.use { readLimited(it, MAX_PLAYLIST_BYTES) }
                return String(bytes, Charsets.UTF_8)
            } finally {
                conn.disconnect()
            }
        }
    }

    @Throws(IOException::class)
    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) throw IOException("播放列表文件过大（超过 8MB）")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        const val USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"

        private const val MAX_PLAYLIST_BYTES = 8 * 1024 * 1024
        private const val MAX_REDIRECTS = 5

        private const val KEY_CUSTOM = "custom_channels_v1"
        private const val KEY_HIDDEN_BUILTINS = "hidden_builtin_channels_v1"
        private const val KEY_FAVORITES = "favorites_v1"
        private const val KEY_LAST_CHANNEL = "last_channel_v1"
        private const val KEY_ASPECT_MODE = "aspect_mode_v1"
        private const val KEY_THEME_ID = "theme_id_v1"
    }
}