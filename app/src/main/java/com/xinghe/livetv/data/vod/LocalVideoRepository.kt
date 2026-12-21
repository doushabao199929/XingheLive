package com.xinghe.livetv.data.vod

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.IOException

/**
 * 本机视频仓库：
 * - 通过 MediaStore 扫描系统媒体库里的视频（需要 READ_MEDIA_VIDEO / READ_EXTERNAL_STORAGE 权限）；
 * - 通过系统文件选择器（SAF）导入单个视频文件（无需存储权限，持久保留读取授权）；
 * - 读取文件名 / 大小 / 时长等元数据。所有方法都是阻塞的，调用方需放在 IO 线程。
 */
class LocalVideoRepository(private val context: Context) {

    /** 当前系统版本读取媒体库视频所需的运行时权限。 */
    fun mediaPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_VIDEO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun hasMediaPermission(): Boolean =
        context.checkSelfPermission(mediaPermission()) == PackageManager.PERMISSION_GRANTED

    /**
     * 查询系统媒体库中的视频（所有外部存储卷），按修改时间倒序。
     * 没有权限或查询失败时返回空列表（不抛出异常）。
     */
    fun queryMediaStore(): List<VodItem> {
        val collection: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATE_MODIFIED,
        )
        val result = ArrayList<VodItem>()
        try {
            context.contentResolver.query(
                collection,
                projection,
                "${MediaStore.Video.Media.SIZE} > 0",
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC",
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durationCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val name = if (c.isNull(nameCol)) "" else c.getString(nameCol).orEmpty()
                    if (name.isBlank()) continue
                    val size = if (c.isNull(sizeCol)) -1L else c.getLong(sizeCol)
                    val duration = if (c.isNull(durationCol)) -1L else c.getLong(durationCol)
                    val uri = ContentUris.withAppendedId(collection, id).toString()
                    result.add(
                        VodItem(
                            id = "local:media:$id",
                            title = name,
                            uri = uri,
                            source = VodSource.LOCAL,
                            sizeBytes = size,
                            durationMs = if (duration > 0) duration else -1L,
                            location = "本机媒体库",
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // SecurityException（无权限）/ 部分 ROM 的异常：返回已读到的部分
        }
        return result
    }

    /**
     * 导入文件选择器返回的 Uri：申请持久读权限并读取文件名、大小、时长。
     * 不是视频文件或无法访问时返回 null。
     */
    @Throws(IOException::class)
    fun importDocument(uri: Uri): VodItem? {
        var name: String? = null
        var size = -1L
        var readable = false
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0 && !c.isNull(nIdx)) name = c.getString(nIdx)
                    if (sIdx >= 0 && !c.isNull(sIdx)) size = c.getLong(sIdx)
                }
            }
        } catch (_: Exception) {
            // 某些提供者不支持查询元数据，继续尝试读取内容判断是否有效
        }
        // 通过实际打开输入流确认可读，同时保留持久授权（部分提供者不支持持久授权，忽略失败）
        try {
            context.contentResolver.openInputStream(uri)?.use {
                readable = true
                if (size < 0) {
                    // 不支持 OpenableColumns.SIZE 时尝试通过流的总长度估值（仅当可用）
                    runCatching { size = it.available().toLong() }
                }
            }
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) {
            return null
        }
        if (!readable) return null
        val title = name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: return null
        if (!isProbablyVideo(title, uri)) return null
        val duration = readDuration(uri)
        return VodItem(
            id = "local:doc:$uri",
            title = title,
            uri = uri.toString(),
            source = VodSource.LOCAL,
            sizeBytes = size,
            durationMs = duration,
            location = "已添加的视频",
        )
    }

    fun releasePersistable(uri: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun readDuration(uri: Uri): Long = runCatching {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(context, uri)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: -1L
        } finally {
            runCatching { mmr.release() }
        }
    }.getOrDefault(-1L)

    private fun isProbablyVideo(name: String, uri: Uri): Boolean {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        if (mime.startsWith("video/")) return true
        if (mime.isNotEmpty() && !mime.startsWith("application/octet-stream")) {
            // 某些文件管理器会把视频标成 application/ 其它类型，仍按扩展名兜底
        }
        val ext = VodRules.extensionOf(name)
        return ext.isEmpty() || ext in VodRules.VIDEO_EXTENSIONS || ext in setOf("avi", "rmvb", "rm", "vob", "dat", "divx")
    }
}
