package com.xinghe.livetv.data

/**
 * 一个电视频道（直播源）。
 *
 * @param id      频道唯一标识。内置频道为 "builtin_xxx"，用户添加的为 "custom_<uuid>"。
 * @param name    频道显示名称。
 * @param group   频道分组（例如：新闻资讯、我的频道）。
 * @param url     播放地址，支持 HLS(m3u8)、DASH(mpd)、RTSP 以及直链媒体。
 * @param builtIn 是否为内置频道（内置频道不可删除）。
 */
data class Channel(
    val id: String,
    val name: String,
    val group: String,
    val url: String,
    val builtIn: Boolean = false,
)