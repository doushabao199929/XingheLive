package com.xinghe.livetv

import com.xinghe.livetv.data.vod.NasEntry
import com.xinghe.livetv.data.vod.NasServer
import com.xinghe.livetv.data.vod.VodItem

/**
 * 点播（本地 / NAS 视频）播放状态。
 * 与直播字段（LiveUiState.playing / buffering / error 等）完全分开，二者共用同一个 ExoPlayer，
 * 由 LiveViewModel 的播放器监听按「当前是否处于点播」分发事件。
 */
data class VodState(
    /** 当前播放器是否在播放点播内容。 */
    val active: Boolean = false,
    /** 当前视频。 */
    val current: VodItem? = null,
    /** 当前播放队列（本地列表或 NAS 当前目录的全部视频）。 */
    val queue: List<VodItem> = emptyList(),
    val index: Int = -1,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val error: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    /** 本次播放的起始续播位置（>0 表示从上次进度继续）。 */
    val resumedFromMs: Long = 0L,
    /** 当前视频已播放到结尾（且没有下一集）。 */
    val ended: Boolean = false,
    /** 一次性提示（如「已从 12:34 继续播放」），界面用 Snackbar 展示后清空。 */
    val notice: String? = null,
) {
    val hasNext: Boolean get() = index >= 0 && index < queue.size - 1
    val hasPrev: Boolean get() = index > 0
}

/** 本地视频页状态。 */
data class LocalUiState(
    /** 通过文件选择器手动添加并持久保存的视频。 */
    val manual: List<VodItem> = emptyList(),
    /** 系统媒体库扫描到的视频（已授权时）。 */
    val media: List<VodItem> = emptyList(),
    val hasPermission: Boolean = false,
    val scanning: Boolean = false,
    val notice: String? = null,
) {
    /** 当前播放队列：手动添加的在前，媒体库在后，按 uri 去重。 */
    val all: List<VodItem>
        get() {
            if (manual.isEmpty()) return media
            val seen = HashSet<String>(manual.size + media.size)
            val out = ArrayList<VodItem>(manual.size + media.size)
            for (v in manual) if (seen.add(v.uri)) out.add(v)
            for (v in media) if (seen.add(v.uri)) out.add(v)
            return out
        }
}

/** NAS 页面状态：服务器列表 ⇄ 目录浏览。 */
data class NasUiState(
    val servers: List<NasServer> = emptyList(),
    /** 正在浏览的服务器 id；null 表示显示服务器列表。 */
    val browsingServerId: String? = null,
    val browsingServerName: String = "",
    /** 该服务器的起始目录（返回上级时不会越过它）。 */
    val rootPath: String = "/",
    val currentPath: String = "",
    val entries: List<NasEntry> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    /** 一次性提示（如「已添加 NAS」），界面用 Snackbar 展示后清空。 */
    val notice: String? = null,
) {
    val browsing: Boolean get() = browsingServerId != null
    val atRoot: Boolean get() = currentPath == rootPath
}
