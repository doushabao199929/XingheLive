package com.xinghe.livetv.data.vod

import android.media.MediaDataSource
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import jcifs.smb.SmbRandomAccessFile
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * v1.7.0：把 NAS 上的视频（SMB / WebDAV / FTP）包装成 [MediaDataSource]，
 * 供 MediaMetadataRetriever 随机读取少量数据并抽取预览帧（不需要下载整部影片）。
 *
 * - SMB：复用 SmbConnection + SmbRandomAccessFile 随机 seek 读取；
 * - FTP：FTP 无法真正随机读，这里用「范围缓冲」：每次从请求位置 REST 重新连接并顺序预读最多 2MB 到内存，
 *   随后落在该区间内的多次小 readAt 直接命中内存，显著减少 FTP 往返次数；
 * - WebDAV：HTTP Range GET（带 Basic 鉴权，兼容忽略 Range 返回 200 的服务器会跳过前缀）。
 *
 * 每次抽帧独立创建、用完 close()；带总超时保护，超时后 readAt 返回 -1 让抽取尽快失败回退到占位图标。
 */
@RequiresApi(Build.VERSION_CODES.Q)
class NasVideoMediaDataSource(
    private val server: NasServer,
    path: String,
    private val knownSize: Long = -1L,
    timeoutMs: Long = 25_000L,
) : MediaDataSource() {

    private val norm: String = VodRules.normalizePath(path)
    private val deadline: Long = SystemClock.uptimeMillis() + timeoutMs
    private var closed: Boolean = false

    // SMB
    private var smbConn: SmbConnection? = null
    private var smbRaf: SmbRandomAccessFile? = null
    private var smbSize: Long = -1L

    // FTP 范围缓冲
    private var ftpSize: Long = knownSize
    private val ftpBuf = ByteArray(FTP_CHUNK_BYTES)
    private var ftpBufStart: Long = 0L
    private var ftpBufLen: Int = 0

    private fun expired(): Boolean = closed || SystemClock.uptimeMillis() > deadline

    override fun getSize(): Long {
        return when (server.protocol) {
            NasProtocol.SMB -> openSmb().let { smbSize }
            NasProtocol.WEBDAV -> knownSize
            NasProtocol.FTP -> if (ftpSize > 0L) ftpSize else queryFtpSize()
        }
    }

    @Throws(IOException::class)
    private fun openSmb(): SmbRandomAccessFile {
        smbRaf?.let { return it }
        val conn = SmbConnection(server)
        try {
            val file = conn.resolve(norm, asDirectory = false)
            smbSize = file.length()
            val raf = SmbRandomAccessFile(file, "r")
            smbConn = conn
            smbRaf = raf
            return raf
        } catch (t: Throwable) {
            runCatching { conn.close() }
            throw if (t is IOException) t else IOException(t.message ?: "SMB 打开失败", t)
        }
    }

    /** FTP：用 LIST 某个文件获取大小（部分服务器不支持 MLST/SIZE，但 LIST 文件路径普遍可用）。 */
    private fun queryFtpSize(): Long {
        val s = FtpSession(server)
        return try {
            s.connect()
            val name = norm.substringAfterLast('/')
            val files = s.client.listFiles(norm)
            val hit = files?.firstOrNull { ((it.name ?: "").trim() == name) || ((it.name ?: "").trim() == norm) }
            val size = hit?.size ?: -1L
            if (size > 0L) ftpSize = size
            size
        } catch (_: Throwable) {
            -1L
        } finally {
            runCatching { s.close() }
        }
    }

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size <= 0 || offset < 0 || size > buffer.size - offset) return -1
        if (expired()) return -1
        return try {
            when (server.protocol) {
                NasProtocol.SMB -> readSmb(position, buffer, offset, size)
                NasProtocol.WEBDAV -> readWebDav(position, buffer, offset, size)
                NasProtocol.FTP -> readFtp(position, buffer, offset, size)
            }
        } catch (_: Throwable) {
            -1
        }
    }

    private fun readSmb(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        val raf = openSmb()
        val total = smbSize
        if (position < 0L || total <= 0L) return -1
        if (position >= total) return if (position == total) 0 else -1
        val want = minOf(size.toLong(), total - position).toInt()
        if (want <= 0) return 0
        raf.seek(position)
        val n = raf.read(buffer, offset, want)
        return if (n > 0) n else -1
    }

    private fun readWebDav(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        val total = knownSize
        if (position < 0L || (total > 0L && position >= total)) return if (total > 0L && position == total) 0 else -1
        val want = if (total > 0L) minOf(size.toLong(), total - position).toInt() else size
        if (want <= 0) return 0
        val conn = URL(VodRules.webDavUrl(server, norm)).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 8_000
            conn.readTimeout = 15_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Range", "bytes=$position-${position + want - 1}")
            WebDavProtocol.basicAuthHeader(server.username, server.password)?.let {
                conn.setRequestProperty("Authorization", it)
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_PARTIAL && code != HttpURLConnection.HTTP_OK) return -1
            conn.inputStream.use { ins ->
                if (code == HttpURLConnection.HTTP_OK) {
                    // 服务器忽略 Range：跳过 position 字节后读取
                    var skip = position
                    while (skip > 0) {
                        val s = ins.skip(skip)
                        if (s <= 0) break
                        skip -= s
                    }
                }
                val cap = if (code == HttpURLConnection.HTTP_OK && total > 0L) minOf(want.toLong(), total - position).toInt() else want
                var got = 0
                while (got < cap) {
                    val n = ins.read(buffer, offset + got, cap - got)
                    if (n <= 0) break
                    got += n
                }
                return if (got > 0) got else -1
            }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun readFtp(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        val total = if (ftpSize > 0L) ftpSize else queryFtpSize()
        if (position < 0L || total <= 0L) return -1
        if (position >= total) return if (position == total) 0 else -1
        val want = minOf(size.toLong(), total - position).toInt()
        if (want <= 0) return 0
        val bufEnd = ftpBufStart + ftpBufLen
        if (ftpBufLen == 0 || position < ftpBufStart || position + want > bufEnd) {
            fillFtp(position, total)
        }
        if (ftpBufLen <= 0) return -1
        val off = (position - ftpBufStart).toInt()
        if (off < 0 || off >= ftpBufLen) return -1
        val n = minOf(ftpBufLen - off, want)
        System.arraycopy(ftpBuf, off, buffer, offset, n)
        return n
    }

    /**
     * 从 position 起建立一次 FTP 连接：REST 定位 → RETR → 顺序预读最多 2MB 到范围缓冲。
     * 读满或超时后直接断开连接（不等待整文件传完）。
     */
    @Throws(IOException::class)
    private fun fillFtp(position: Long, total: Long) {
        ftpBufLen = 0
        ftpBufStart = position
        val toRead = minOf(FTP_CHUNK_BYTES.toLong(), total - position).toInt()
        if (toRead <= 0) return
        val s = FtpSession(server)
        try {
            s.connect()
            val c = s.client
            if (position > 0L) c.setRestartOffset(position)
            val ins = c.retrieveFileStream(norm) ?: throw IOException("FTP 无法读取缩略图数据（${c.replyCode}）")
            var got = 0
            try {
                while (got < toRead && !expired()) {
                    val n = ins.read(ftpBuf, got, toRead - got)
                    if (n <= 0) break
                    got += n
                }
            } finally {
                runCatching { ins.close() }
            }
            ftpBufLen = got
        } finally {
            // 直接断开以中止未完成的传输（避免 logout/completePendingCommand 等待整文件结束）
            runCatching { s.client.disconnect() }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        val raf = smbRaf
        smbRaf = null
        runCatching { raf?.close() }
        val c = smbConn
        smbConn = null
        runCatching { c?.close() }
        ftpBufLen = 0
    }

    companion object {
        private const val FTP_CHUNK_BYTES = 2 * 1024 * 1024
    }
}
