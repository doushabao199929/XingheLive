package com.xinghe.livetv.data.vod

import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import java.io.IOException

/**
 * 一个已登录的 FTP 会话（v1.6.0）。
 * 明文 FTP + 被动模式 + UTF-8 文件名；每次目录浏览 / 播放打开文件都独立连接，用完即关。
 */
class FtpSession(val server: NasServer) : AutoCloseable {
    val client: FTPClient = FTPClient()

    @Throws(IOException::class)
    fun connect() {
        client.setControlEncoding("UTF-8")
        client.connectTimeout = 12_000
        client.defaultTimeout = 15_000
        client.connect(server.host, if (server.port > 0) server.port else 21)
        if (!FTPReply.isPositiveCompletion(client.replyCode)) {
            val code = client.replyCode
            val msg = client.replyString
            runCatching { client.disconnect() }
            throw IOException("FTP 服务器拒绝连接（$code $msg）")
        }
        client.enterLocalPassiveMode()
        if (!client.login(server.username, server.password)) {
            val code = client.replyCode
            val msg = client.replyString
            runCatching { client.disconnect() }
            throw IOException("FTP 登录失败（$code $msg）")
        }
        client.setFileType(FTP.BINARY_FILE_TYPE)
    }

    override fun close() {
        runCatching {
            if (client.isConnected) runCatching { client.logout() }
            client.disconnect()
        }
    }
}

/**
 * FTP 目录浏览：登录 → 被动模式 → 进入路径 → LIST → 转为 NasEntry。
 * 返回条目按「文件夹在前、名称排序」规则（与 SMB / WebDAV 浏览器一致）。
 */
class FtpBrowser(private val server: NasServer) : NasBrowser {
    override fun list(path: String): List<NasEntry> {
        val norm = VodRules.normalizePath(path)
        val s = FtpSession(server)
        try {
            s.connect()
            val c = s.client
            if (norm != "/" && !c.changeWorkingDirectory(norm)) {
                throw IOException("无法进入 FTP 目录 $norm（${c.replyCode} ${c.replyString}）")
            }
            val files = c.listFiles() ?: throw IOException("FTP 列目录失败（${c.replyCode} ${c.replyString}）")
            val entries = ArrayList<NasEntry>(files.size)
            for (f in files) {
                val name = (f.name ?: "").trim()
                if (name.isEmpty() || name == "." || name == "..") continue
                val isDir = f.isDirectory
                val size = if (isDir) -1L else f.size
                val modified = f.timestamp?.timeInMillis ?: 0L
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
        } finally {
            s.close()
        }
    }
}
