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
 * 让 ExoPlayer 直接从 SMB 共享读取视频数据的 DataSource。
 *
 * 基于 jcifs-ng 的 SmbRandomAccessFile 实现随机读取（seek），
 * 因此拖动进度条时只需从目标位置继续读，而不必重新下载整个文件。
 * 不可 seek 的文件（例如仍在写入）由 ExoPlayer 自行降级处理。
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
            val position = dataSpec.position
            if (position < 0 || position > size) {
                throw IOException("读取位置超出文件大小（$position > $size）")
            }
            val access = SmbRandomAccessFile(file, "r")
            access.seek(position)
            val requestedLength = dataSpec.length
            val length = if (requestedLength != C.LENGTH_UNSET.toLong()) {
                requestedLength
            } else {
                size - position
            }
            this.conn = connection
            this.raf = access
            this.uri = dataSpec.uri
            this.remaining = length
            return length
        } catch (e: Throwable) {
            runCatching { connection.close() }
            if (e is IOException) throw e
            throw IOException(e.message ?: "SMB 打开文件失败", e)
        }
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining <= 0L) return C.RESULT_END_OF_INPUT
        val access = raf ?: return C.RESULT_END_OF_INPUT
        val toRead = minOf(length.toLong(), remaining).toInt()
        val n = access.read(buffer, offset, toRead)
        if (n <= 0) return C.RESULT_END_OF_INPUT
        remaining -= n
        return n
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
    }
}
