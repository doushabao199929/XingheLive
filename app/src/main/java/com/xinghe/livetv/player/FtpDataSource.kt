package com.xinghe.livetv.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.xinghe.livetv.data.vod.FtpSession
import com.xinghe.livetv.data.vod.NasServer
import com.xinghe.livetv.data.vod.VodRules
import java.io.IOException
import java.io.InputStream

/**
 * 让 ExoPlayer 通过 FTP 读取视频数据的 DataSource（v1.6.0）。
 *
 * open() 时建立 FTP 会话（被动模式 / 二进制 / UTF-8），用 REST（setRestartOffset）定位到 dataSpec.position，
 * 再以 retrieveFileStream 取得数据流顺序读取；seek 时 ExoPlayer 会关闭旧连接并以新位置重新 open()。
 * close() 时读完则 completePendingCommand()，并 logout / disconnect 释放连接。
 */
@OptIn(UnstableApi::class)
class FtpDataSource(
    private val server: NasServer,
    private val path: String,
) : DataSource {

    private var session: FtpSession? = null
    private var input: InputStream? = null
    private var uri: Uri? = null
    private var remaining: Long = 0L
    private var pendingRetrieve: Boolean = false

    override fun addTransferListener(transferListener: TransferListener) {
        // 读取进度统计对本地播放不是必需的，这里不注册监听器。
    }

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        close()
        val s = FtpSession(server)
        try {
            s.connect()
            val c = s.client
            val norm = VodRules.normalizePath(path)
            val pos = dataSpec.position
            if (pos > 0) c.setRestartOffset(pos)
            val stream = c.retrieveFileStream(norm)
                ?: throw IOException("FTP 无法打开文件 $norm（${c.replyCode} ${c.replyString}）")
            val requested = dataSpec.length
            val known = requested != C.LENGTH_UNSET.toLong()
            this.session = s
            this.input = stream
            this.uri = dataSpec.uri
            this.remaining = if (known) requested else C.LENGTH_UNSET.toLong()
            this.pendingRetrieve = true
            return this.remaining
        } catch (e: Throwable) {
            runCatching { s.close() }
            if (e is IOException) throw e
            throw IOException(e.message ?: "FTP 打开文件失败", e)
        }
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val ins = input ?: return C.RESULT_END_OF_INPUT
        val toRead = if (remaining < 0L) length else minOf(length.toLong(), remaining).toInt()
        val n = ins.read(buffer, offset, toRead)
        if (n <= 0) return C.RESULT_END_OF_INPUT
        if (remaining > 0L) remaining -= n
        return n
    }

    override fun getUri(): Uri? = uri

    override fun getResponseHeaders(): Map<String, List<String>> = emptyMap()

    override fun close() {
        val ins = input
        input = null
        runCatching { ins?.close() }
        val s = session
        session = null
        if (s != null) {
            if (pendingRetrieve) runCatching { s.client.completePendingCommand() }
            pendingRetrieve = false
            runCatching { s.close() }
        }
        uri = null
        remaining = 0L
    }
}
