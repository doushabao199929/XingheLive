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
class SmbConnection(server: NasServer) : Closeable {

    private val base: BaseContext
    private val ctx: CIFSContext
    private val shareUrl: String

    init {
        val props = Properties().apply {
            // 连接 / 响应超时（毫秒）：NAS 关机或不在线时尽快给出中文错误，而不是长时间卡住
            setProperty("jcifs.smb.client.connTimeout", "12000")
            setProperty("jcifs.smb.client.responseTimeout", "15000")
            setProperty("jcifs.smb.client.soTimeout", "30000")
            // 只走 DNS 解析主机名，避免 NetBIOS 广播等待
            setProperty("jcifs.resolveOrder", "DNS")
        }
        base = BaseContext(PropertyConfiguration(props))
        ctx = if (server.username.isEmpty() && server.password.isEmpty()) {
            base
        } else {
            base.withCredentials(NtlmPasswordAuthenticator(server.domain, server.username, server.password))
        }
        val encodedShare = VodRules.percentEncodeSegment(server.share.trim('/'))
        shareUrl = "smb://${server.host}:${server.port}/$encodedShare/"
    }

    /**
     * 解析共享内路径为 SmbFile。逐段用「父目录 + 原始名称」构造，
     * 因此目录 / 文件名里的中文、空格、#、& 等字符无需手工转义。
     */
    @Throws(IOException::class)
    fun resolve(path: String): SmbFile {
        val norm = VodRules.normalizePath(path)
        var cur = SmbFile(shareUrl, ctx)
        if (norm == "/") return cur
        for (segment in norm.trim('/').split('/')) {
            cur = SmbFile(cur, segment)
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
            val dir = conn.resolve(norm)
            val files = dir.listFiles() ?: return emptyList()
            val entries = ArrayList<NasEntry>(files.size)
            for (f in files) {
                val name = runCatching { f.name }.getOrNull() ?: continue
                if (name == "." || name == "..") continue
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
