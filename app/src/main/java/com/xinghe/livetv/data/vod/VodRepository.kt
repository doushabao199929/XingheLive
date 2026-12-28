package com.xinghe.livetv.data.vod

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 点播相关的本地持久化（应用私有 SharedPreferences）：
 * - NAS 服务器配置（含账号密码，仅保存在本应用私有目录，不会上传到任何地方）
 * - 通过系统文件选择器手动添加的本地视频
 * - 每个视频的续播进度（键为视频 uri）
 */
class VodRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("xinghe_vod_prefs", Context.MODE_PRIVATE)

    // ───────────────────────── NAS 服务器 ─────────────────────────

    fun loadServers(): List<NasServer> {
        val raw = prefs.getString(KEY_SERVERS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val name = o.optString("name")
                    val proto = runCatching { NasProtocol.valueOf(o.optString("protocol")) }.getOrNull() ?: continue
                    if (id.isEmpty()) continue
                    add(
                        NasServer(
                            id = id,
                            name = name.ifBlank { "NAS" },
                            protocol = proto,
                            host = o.optString("host"),
                            port = o.optInt("port", if (proto == NasProtocol.SMB) 445 else 0),
                            share = o.optString("share"),
                            url = o.optString("url"),
                            basePath = o.optString("basePath").ifBlank { "/" },
                            username = o.optString("username"),
                            password = o.optString("password"),
                            domain = o.optString("domain"),
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveServers(servers: List<NasServer>) {
        val arr = JSONArray()
        for (s in servers) {
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("protocol", s.protocol.name)
                    put("host", s.host)
                    put("port", s.port)
                    put("share", s.share)
                    put("url", s.url)
                    put("basePath", s.basePath)
                    put("username", s.username)
                    put("password", s.password)
                    put("domain", s.domain)
                }
            )
        }
        prefs.edit().putString(KEY_SERVERS, arr.toString()).apply()
    }

    // ───────────────────────── 手动添加的本地视频 ─────────────────────────

    fun loadLocalFiles(): List<VodItem> {
        val raw = prefs.getString(KEY_LOCAL_FILES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uri = o.optString("uri")
                    val title = o.optString("title")
                    if (uri.isEmpty()) continue
                    add(
                        VodItem(
                            id = o.optString("id").ifBlank { "local:doc:$uri" },
                            title = title.ifBlank { uri.substringAfterLast('/') },
                            uri = uri,
                            source = VodSource.LOCAL,
                            sizeBytes = o.optLong("sizeBytes", -1L),
                            durationMs = o.optLong("durationMs", -1L),
                            location = "已添加的视频",
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveLocalFiles(files: List<VodItem>) {
        val arr = JSONArray()
        for (f in files) {
            arr.put(
                JSONObject().apply {
                    put("id", f.id)
                    put("title", f.title)
                    put("uri", f.uri)
                    put("sizeBytes", f.sizeBytes)
                    put("durationMs", f.durationMs)
                }
            )
        }
        prefs.edit().putString(KEY_LOCAL_FILES, arr.toString()).apply()
    }

    // ───────────────────────── 点播偏好 ─────────────────────────

    /** 自动连播下一集；默认关闭（播完当前视频即停止，不自动播放下一个）。 */
    fun loadAutoPlayNext(): Boolean = prefs.getBoolean(KEY_AUTO_PLAY_NEXT, false)

    /** v1.6.0：设置中的「FTP 连接」开关，默认开启。 */
    fun loadFtpEnabled(): Boolean = prefs.getBoolean(KEY_FTP_ENABLED, true)

    fun saveFtpEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FTP_ENABLED, enabled).apply()
    }

    fun saveAutoPlayNext(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_PLAY_NEXT, enabled).apply()
    }

    // ───────────────────────── 栏目显示偏好 ─────────────────────────

    /** 某个栏目是否展示（直播 / 本地视频 / NAS 影视）；默认全部展示（直播模块默认开启）。 */
    fun loadTabVisible(tab: HomeTab): Boolean = prefs.getBoolean(tabVisibleKey(tab), true)

    fun saveTabVisible(tab: HomeTab, visible: Boolean) {
        prefs.edit().putBoolean(tabVisibleKey(tab), visible).apply()
    }

    private fun tabVisibleKey(tab: HomeTab): String = "tab_visible_${tab.name.lowercase()}_v1"

    // ───────────────────────── 续播进度 ─────────────────────────

    fun loadProgress(): Map<String, Long> {
        val raw = prefs.getString(KEY_PROGRESS, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val map = HashMap<String, Long>(obj.length())
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optLong(k, 0L)
                if (k.isNotEmpty() && v > 0) map[k] = v
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveProgress(progress: Map<String, Long>) {
        val obj = JSONObject()
        for ((k, v) in progress) {
            if (v > 0) obj.put(k, v)
        }
        prefs.edit().putString(KEY_PROGRESS, obj.toString()).apply()
    }

    companion object {
        private const val KEY_SERVERS = "nas_servers_v1"
        private const val KEY_LOCAL_FILES = "local_files_v1"
        private const val KEY_PROGRESS = "play_progress_v1"
        private const val KEY_AUTO_PLAY_NEXT = "auto_play_next_v1"
        private const val KEY_FTP_ENABLED = "ftp_enabled_v1"
    }
}
