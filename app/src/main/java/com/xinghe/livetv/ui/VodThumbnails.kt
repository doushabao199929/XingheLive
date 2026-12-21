package com.xinghe.livetv.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections

/**
 * 本地视频缩略图加载器：
 * - Android 10+ 优先使用 ContentResolver.loadThumbnail（系统缩略图缓存，速度快）；
 * - 失败或 Android 8.x 退回 MediaMetadataRetriever 解码首帧；
 * - 解码结果以 ImageBitmap 存入 16MB 的 LRU 内存缓存，列表滚动时复用；
 * - 失败过的 uri 记录在内存中，避免每次重组都重复尝试。
 * 解码全部在 IO 线程执行，不会阻塞界面。
 */
object VideoThumbnailLoader {
    private const val THUMB_W = 256
    private const val THUMB_H = 144
    private const val MAX_CACHE_BYTES = 16 * 1024 * 1024

    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }
    private val failed: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun peek(uri: String): ImageBitmap? = cache.get(uri)

    fun isFailed(uri: String): Boolean = failed.contains(uri)

    /** 读取缓存；未命中时在 IO 线程解码。返回 null 表示该视频暂无可用封面。 */
    suspend fun load(context: Context, uri: String): ImageBitmap? {
        cache.get(uri)?.let { return it }
        if (failed.contains(uri)) return null
        val bitmap = withContext(Dispatchers.IO) {
            val parsed = runCatching { Uri.parse(uri) }.getOrNull() ?: return@withContext null
            decode(context, parsed)
        }
        if (bitmap == null) {
            failed.add(uri)
            return null
        }
        val image = bitmap.asImageBitmap()
        cache.put(uri, image)
        return image
    }

    private fun decode(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // 系统缩略图（已正确处理视频旋转方向）
            runCatching { resolver.loadThumbnail(uri, Size(THUMB_W, THUMB_H), null) }
                .getOrNull()
                ?.let { return it }
        }
        // 兼容 Android 8.x（没有 loadThumbnail）以及部分不支持 loadThumbnail 的文档提供者
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                mmr.getScaledFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, THUMB_W, THUMB_H)
            } else {
                mmr.frameAtTime
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { mmr.release() }
        }
    }

    /** 清空缓存（例如重新扫描媒体库后）。 */
    fun clear() {
        cache.evictAll()
        failed.clear()
    }
}

/**
 * 视频缩略图封面：按 uri 异步加载并缓存，填充到父容器（16:9 圆角矩形）。
 * 尚未加载完成或无法生成封面时显示蓝紫渐变底 + 电影图标占位，不影响列表点击。
 */
@Composable
fun VideoThumbnail(uri: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf(VideoThumbnailLoader.peek(uri)) }
    LaunchedEffect(uri) {
        if (bitmap == null && !VideoThumbnailLoader.isFailed(uri)) {
            bitmap = VideoThumbnailLoader.load(context.applicationContext, uri)
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF0EA5E9)))),
        contentAlignment = Alignment.Center,
    ) {
        val frame = bitmap
        if (frame != null) {
            Image(
                bitmap = frame,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_movie),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}
