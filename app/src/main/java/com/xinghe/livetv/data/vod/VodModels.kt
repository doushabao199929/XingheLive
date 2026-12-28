package com.xinghe.livetv.data.vod

/** 主页的内容栏目：直播 / 本地视频 / NAS 影视。栏目只切换下方浏览区域，不会打断当前播放。 */
enum class HomeTab(val label: String) {
    LIVE("直播"),
    LOCAL("本地视频"),
    NAS("NAS 影视"),
}

/** 点播视频的来源。 */
enum class VodSource { LOCAL, NAS }

/**
 * 一个可播放的点播视频（本地媒体库 / 文件选择器添加 / NAS 上的视频文件）。
 *
 * @param id          列表内唯一标识（本地为 "local:..."，NAS 为 "nas:<serverId>:<path>"）。
 * @param title       显示名称（文件名）。
 * @param uri         播放地址：content:// / file:// / smb:// / http(s)://；同时作为续播进度的键。
 * @param source      来源（本地 / NAS）。
 * @param sizeBytes   文件大小（未知为 -1）。
 * @param durationMs  时长（未知为 -1）。
 * @param location    来源描述，例如「本机媒体库」「我的NAS · /电影」。
 * @param nasServerId NAS 视频所属的服务器配置 id（本地视频为 null）。
 * @param nasPath     NAS 视频在服务器上的路径（SMB：共享内路径；WebDAV：URL 绝对路径）；播放时据此构造数据源。
 */
data class VodItem(
    val id: String,
    val title: String,
    val uri: String,
    val source: VodSource,
    val sizeBytes: Long = -1L,
    val durationMs: Long = -1L,
    val location: String = "",
    val nasServerId: String? = null,
    val nasPath: String? = null,
)

/** NAS 连接协议。 */
enum class NasProtocol(val label: String) {
    SMB("SMB"),
    WEBDAV("WebDAV"),
    FTP("FTP"),
}

/**
 * 用户保存的一台 NAS 服务器配置。
 *
 * SMB 使用 host / port / share / basePath；WebDAV 使用 url（origin）+ basePath（子目录）。
 * basePath 是打开服务器后首先进入的目录（规范化路径，以 / 开头，根目录为 "/"）。
 */
data class NasServer(
    val id: String,
    val name: String,
    val protocol: NasProtocol,
    val host: String = "",
    val port: Int = 445,
    val share: String = "",
    val url: String = "",
    val basePath: String = "/",
    val username: String = "",
    val password: String = "",
    val domain: String = "",
) {
    /** 用于在服务器列表上展示的连接地址（不包含密码）。 */
    val addressLabel: String
        get() = when (protocol) {
            NasProtocol.SMB -> "smb://$host:$port/$share"
            NasProtocol.WEBDAV -> url
            NasProtocol.FTP -> "ftp://$host:$port"
        }

    /** 打开服务器时的起始目录。 */
    val initialPath: String
        get() = VodRules.normalizePath(basePath)
}

/** NAS 目录浏览的一项（文件夹或视频文件）。 */
data class NasEntry(
    val name: String,
    /** SMB：共享内路径；WebDAV：URL 绝对路径（已解码）。均以 / 开头。 */
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = -1L,
    val lastModified: Long = 0L,
)

/** 「添加 NAS」表单的原始输入（UI 持有并传给 ViewModel 校验、测试连接）。 */
data class NasForm(
    val protocol: NasProtocol = NasProtocol.SMB,
    val name: String = "",
    /** SMB：IP 或主机名。 */
    val host: String = "",
    /** SMB：端口文本，默认 445。 */
    val port: String = "445",
    /** SMB：共享名。 */
    val share: String = "",
    /** WebDAV：地址（可带 http(s):// 前缀与子路径）。 */
    val url: String = "",
    /** 起始目录：SMB 为共享内目录，WebDAV 为服务器子目录；留空表示根目录。 */
    val basePath: String = "",
    val username: String = "",
    val password: String = "",
    val domain: String = "",
)

/** 表单校验结果。 */
sealed interface NasFormResult {
    data class Ok(val server: NasServer) : NasFormResult
    data class Error(val message: String) : NasFormResult
}
