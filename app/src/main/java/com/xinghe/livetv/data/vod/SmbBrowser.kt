package com.xinghe.livetv.data.vod

import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile
import java.io.Closeable
import java.io.IOException
import java.util.Properties

/**
 * 一次 SMB 会话：持有一个独立的 jcifs-ng 上下文（连接池）与凭据。
 * 浏览目录、播放文件各用各的会话，用完必须 close() 释放连接。
 */
class SmbConnection(private val server: NasServer) : Closeable {

    private val base: BaseContext
    private val ctx: CIFSContext
    private val rootUrl: String

    init {
        val props = Properties().apply {
            // 连接 / 响应超时（毫秒）：NAS 关机或不在线时尽快给出中文错误，而不是长时间卡住
            setProperty("jcifs.smb.client.connTimeout", "12000")
            setProperty("jcifs.smb.client.responseTimeout", "15000")
            setProperty("jcifs.smb.client.soTimeout", "30000")
            // v1.5.1：加大 SMB2 收发缓冲（默认 64KB），配合 SmbDataSource 的 512KB 预读提升吞吐
            setProperty("jcifs.smb.client.rcvBufSize", "1048576")
            setProperty("jcifs.smb.client.sendBufSize", "1048576")
            // 只走 DNS 解析主机名，避免 NetBIOS 广播等待
            setProperty("jcifs.resolveOrder", "DNS")
        }
        base = BaseContext(PropertyConfiguration(props))
        ctx = if (server.username.isEmpty() && server.password.isEmpty()) {
            base
        } else {
            base.withCredentials(NtlmPasswordAuthenticator(server.domain, server.username, server.password))
        }
        // 只保留主机根地址；共享名与路径在 resolve() 里以「父 SmbFile + 原始名称」逐段构造。
        rootUrl = "smb://${server.host}:${server.port}/"
    }

    /**
     * 解析共享内路径为 SmbFile（v1.4.1 修复版，已在飞牛 fnOS 真实外接盘共享上验证）。
     *
     * jcifs-ng 2.1.10 的两个坑：
     * 1. `SmbFile(String url)` 不会解码 URL 里的百分号编码——若把中文共享名先 percentEncode 再拼进 URL
     *    （如 smb://host/%E6%9D%83%E9%99%90/），服务器会返回 "The network name cannot be found"；
     * 2. `SmbFile(parent, name)` 在 parent 的 URL 不以 "/" 结尾时，会把得到的对象当成「非目录」解析——
     *    `listFiles()` 虽然能返回条目，但每个子项的 URL 会缺少目录层（例如 .../视频 的子项 URL 变成
     *    .../生活碎片/，名字前还多出「视频」），继续进入子目录或打开文件都会失败。
     *
     * 因此这里统一逐级构造：根 `smb://host:port/` → 共享名`/` → 各级目录`/`；读取文件时最后一段文件名
     * 不加尾斜杠，其余（共享与目录）一律带尾斜杠。中文、空格等原始名称由 jcifs 自行处理。
     *
     * @param asDirectory true 表示 path 是目录（浏览用，末尾目录也带 "/"）；false 表示最后一段是文件。
     */
    @Throws(IOException::class)
    fun resolve(path: String, asDirectory: Boolean = true): SmbFile {
        val shareName = server.share.trim('/')
        val norm = VodRules.normalizePath(path)
        val segments = ArrayList<String>()
        segments.add(shareName)
        if (norm != "/") segments.addAll(norm.trim('/').split('/'))
        var cur = SmbFile(rootUrl, ctx)
        for ((index, segment) in segments.withIndex()) {
            val isLast = index == segments.lastIndex
            val child = if (isLast && !asDirectory) segment else "$segment/"
            cur = SmbFile(cur, child)
        }
        return cur
    }

    override fun close() {
        runCatching { ctx.close() }
        if (ctx !== base) runCatching { base.close() }
    }
}

/** SMB 目录浏览（SMB2 / SMB3，兼容旧 SMB1 协商）。 */
class SmbBrowser(private val server: NasServer) : NasBrowser {

    override fun list(path: String): List<NasEntry> {
        val norm = VodRules.normalizePath(path)
        SmbConnection(server).use { conn ->
            val dir = conn.resolve(norm, asDirectory = true)
            val files = dir.listFiles() ?: return emptyList()
            val entries = ArrayList<NasEntry>(files.size)
            for (f in files) {
                // jcifs 的 SmbFile.name 对目录带尾斜杠（如 "视频/"），去掉后再展示与拼子路径
                val name = (runCatching { f.name }.getOrNull() ?: continue).trimEnd('/')
                if (name.isEmpty() || name == "." || name == "..") continue
                val isDir = runCatching { f.isDirectory }.getOrDefault(false)
                val size = if (isDir) -1L else runCatching { f.length() }.getOrDefault(-1L)
                val modified = runCatching { f.lastModified() }.getOrDefault(0L)
                entries.add(
                    NasEntry(
                        name = name,
                        path = VodRules.childPath(norm, name),
                        isDirectory = isDir,
                        sizeBytes = size,
                        lastModified = modified,
                    )
                )
            }
            return VodRules.sortEntries(entries)
        }
    }
}
