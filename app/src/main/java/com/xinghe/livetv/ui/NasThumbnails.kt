package com.xinghe.livetv.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.xinghe.livetv.R
import com.xinghe.livetv.data.vod.NasEntry
import com.xinghe.livetv.data.vod.NasServer
import com.xinghe.livetv.data.vod.NasVideoMediaDataSource
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * v1.7.0：NAS 视频（SMB / WebDAV / FTP）预览缩略图加载器。
 *
 * - 自动：只要 NAS 目录列表里的视频条目进入界面（可见），`NasEntryThumbnail` 就会发起加载；
 * - 抽帧：MediaMetadataRetriever + NasVideoMediaDataSource，在远程文件上只读取少量必要数据（moov/cues/关键帧），
 *   取时长 8% 处的同步帧（避开片头黑场；失败再试第 0 秒、50%）；不下载整部影片；
 * - 性能：单线程后台队列（不抢占当前播放的 SMB/FTP 连接、不卡界面）；
 * - 缓存：内存 LRU（最多 80 张）+ 磁盘 `filesDir/nas_thumbs/<sha1>.jpg`（约 320×180 JPEG，重启后直接命中）；
 * - 失败的条目（如不支持的编码 / 不是视频）记入内存 failed 集合，本次运行不再重复尝试；设置「清除缩略图缓存」可重置。
 */
object NasThumbnailLoader {
    private const val DIR = "nas_thumbs"
    private const val THUMB_W = 320
    private const val THUMB_H = 180
    private const val MAX_ENTRIES = 80
    private const val TIMEOUT_MS = 22_000L

    private val cache = object : LruCache<String, ImageBitmap>(MAX_ENTRIES) {}
    private val failed: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "nas-thumb").apply { isDaemon = true }
    }
    private val main = Handler(Looper.getMainLooper())

    fun key(server: NasServer, entry: NasEntry): String {
        val salt = "${server.protocol}|${server.host}|${server.port}|${server.url}|${server.username}|${entry.path}|${entry.sizeBytes}|${entry.lastModified}"
        return runCatching {
            MessageDigest.getInstance("SHA-1").digest(salt.toByteArray()).joinToString("") { "%02x".format(it) }
        }.getOrElse { Integer.toHexString(salt.hashCode()) }
    }

    fun peek(key: String): ImageBitmap? = cache.get(key)

    fun isFailed(key: String): Boolean = failed.contains(key)

    /** 读取缓存或后台生成；返回 null 表示该视频暂无可用封面（调用方显示占位图标）。 */
    suspend fun load(context: Context, server: NasServer, entry: NasEntry): ImageBitmap? {
        val k = key(server, entry)
        cache.get(k)?.let { return it }
        if (failed.contains(k)) return null
        val app = context.applicationContext
        return suspendCancellableCoroutine { cont ->
            executor.execute {
                var result: ImageBitmap? = cache.get(k)
                if (result == null && !failed.contains(k)) {
                    result = try {
                        loadOrGenerate(app, server, entry, k)
                    } catch (_: Throwable) {
                        null
                    }
                    if (result != null) cache.put(k, result) else failed.add(k)
                }
                main.post { if (cont.isActive) cont.resume(result) }
            }
        }
    }

    private fun loadOrGenerate(context: Context, server: NasServer, entry: NasEntry, key: String): ImageBitmap? {
        val dir = File(context.filesDir, DIR)
        runCatching { dir.mkdirs() }
        val file = File(dir, "$key.jpg")
        if (file.isFile && file.length() > 0L) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()?.let { return it.asImageBitmap() }
        }
        val bmp = generate(server, entry) ?: return null
        runCatching { FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 82, out) } }
        return bmp.asImageBitmap()
    }

    private fun generate(server: NasServer, entry: NasEntry): Bitmap? {
        // MediaMetadataRetriever.setDataSource(MediaDataSource) 需要 Android 10 (API 29)+
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val mmr = MediaMetadataRetriever()
        var source: NasVideoMediaDataSource? = null
        return try {
            val ds = NasVideoMediaDataSource(server, entry.path, entry.sizeBytes, TIMEOUT_MS)
            source = ds
            mmr.setDataSource(ds)
            val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: -1L
            fun grab(timeUs: Long): Bitmap? = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    mmr.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, THUMB_W, THUMB_H)
                } else {
                    mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            }.getOrNull()
            var frame: Bitmap? = null
            // 优先取片头 8% 处的同步关键帧，避开黑场 / 台标；失败再退回片头、片中
            if (durMs > 2_000L) frame = grab(durMs * 1_000L * 8L / 100L)
            if (frame == null) frame = grab(0L)
            if (frame == null && durMs > 1_000L) frame = grab(durMs * 1_000L / 2L)
            frame
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { mmr.release() }
            runCatching { source?.close() }
        }
    }

    /** 清空内存缓存、磁盘缓存与失败标记（设置 → 清除缩略图缓存）。 */
    fun clear(context: Context) {
        cache.evictAll()
        failed.clear()
        runCatching { File(context.filesDir, DIR).listFiles()?.forEach { it.delete() } }
    }
}

/**
 * NAS 视频条目的小封面（16:9 圆角）：加载完成前 / 失败时显示蓝紫渐变底 + 电影图标占位，不影响列表点击。
 * 文件夹由调用方继续使用文件夹图标，不会调用本组件。
 */
@Composable
fun NasEntryThumbnail(server: NasServer?, entry: NasEntry, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val key = remember(server?.id, entry.path, entry.sizeBytes, entry.lastModified) {
        if (server == null) "" else NasThumbnailLoader.key(server, entry)
    }
    var image by remember(key) { mutableStateOf(if (key.isNotEmpty()) NasThumbnailLoader.peek(key) else null) }
    LaunchedEffect(key) {
        if (key.isNotEmpty() && image == null && !NasThumbnailLoader.isFailed(key)) {
            image = NasThumbnailLoader.load(context.applicationContext, server!!, entry)
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF0EA5E9)))),
        contentAlignment = Alignment.Center,
    ) {
        val frame = image
        if (frame != null) {
            Image(
                bitmap = frame,
                contentDescription = "视频预览缩略图",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_movie),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
