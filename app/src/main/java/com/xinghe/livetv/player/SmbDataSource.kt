package com.xinghe.livetv.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.xinghe.livetv.data.vod.NasServer
import com.xinghe.livetv.data.vod.SmbConnection
import com.xinghe.livetv.data.vod.VodRules
import jcifs.smb.SmbRandomAccessFile
import java.io.IOException

/**
 * 让 ExoPlayer 直接从 SMB 共享读取视频数据的 DataSource（v1.5.1 提速版）。
 *
 * 优化：ExoPlayer 解析 MP4 moov / MKV 时每次只请求几十 KB，旧实现每次 read() 都直接发起一次 SMB 往返，
 * 局域网延迟叠加后起播很慢。现在内部维护一个 512KB 读缓冲：一次 SMB 读填满缓冲，后续小读取直接内存命中；
 * 顺序读时只有缓冲耗尽才发生下一次 SMB 读取，SMB 请求次数下降一个数量级以上。
 */
@OptIn(UnstableApi::class)
class SmbDataSource(
    private val server: NasServer,
    private val path: String,
) : DataSource {

    private var conn: SmbConnection? = null
    private var raf: SmbRandomAccessFile? = null
    private var uri: Uri? = null
    private var remaining: Long = 0L
    private var position: Long = 0L
    private val buffer = ByteArray(READ_AHEAD_BYTES)
    private var bufferStart: Long = 0L
    private var bufferLength: Int = 0

    override fun addTransferListener(transferListener: TransferListener) {
        // 读取进度统计对本地播放不是必需的，这里不注册监听器。
    }

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        close()
        val connection = SmbConnection(server)
        try {
            val file = connection.resolve(VodRules.normalizePath(path), asDirectory = false)
            val size = file.length()
            val pos = dataSpec.position
            if (pos < 0 || pos > size) {
                throw IOException("读取位置超出文件大小（$pos > $size）")
            }
            val access = SmbRandomAccessFile(file, "r")
            access.seek(pos)
            val requestedLength = dataSpec.length
            val length = if (requestedLength != C.LENGTH_UNSET.toLong()) requestedLength else size - pos
            this.conn = connection
            this.raf = access
            this.uri = dataSpec.uri
            this.remaining = length
            this.position = pos
            this.bufferStart = pos
            this.bufferLength = 0
            return length
        } catch (e: Throwable) {
            runCatching { connection.close() }
            if (e is IOException) throw e
            throw IOException(e.message ?: "SMB 打开文件失败", e)
        }
    }

    @Throws(IOException::class)
    override fun read(out: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining <= 0L) return C.RESULT_END_OF_INPUT
        val access = raf ?: return C.RESULT_END_OF_INPUT
        val toRead = minOf(length.toLong(), remaining).toInt()
        var copied = 0
        while (copied < toRead) {
            val bufEnd = bufferStart + bufferLength
            if (position < bufferStart || position >= bufEnd) {
                // 缓冲未命中：从当前位置开始一次预读（默认 512KB），大幅减少 SMB 往返
                if (position != bufEnd) access.seek(position)
                bufferStart = position
                val want = minOf(buffer.size.toLong(), remaining).toInt().coerceAtLeast(1)
                val n = access.read(buffer, 0, want)
                if (n <= 0) break
                bufferLength = n
            }
            val inBuf = (position - bufferStart).toInt()
            val avail = bufferLength - inBuf
            val take = minOf(avail, toRead - copied)
            System.arraycopy(buffer, inBuf, out, offset + copied, take)
            copied += take
            position += take
            remaining -= take
        }
        if (copied > 0) return copied
        return C.RESULT_END_OF_INPUT
    }

    override fun getUri(): Uri? = uri

    override fun getResponseHeaders(): Map<String, List<String>> = emptyMap()

    override fun close() {
        val access = raf
        raf = null
        runCatching { access?.close() }
        val connection = conn
        conn = null
        runCatching { connection?.close() }
        uri = null
        remaining = 0L
        position = 0L
        bufferStart = 0L
        bufferLength = 0
    }

    companion object {
        /** 预读缓冲大小：一次 SMB 读请求最多取 512KB（SMB2 大块读，局域网千兆/Wi-Fi 6 下延迟远小于多次小读）。 */
        private const val READ_AHEAD_BYTES = 512 * 1024
    }
}
