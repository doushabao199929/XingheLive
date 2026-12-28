package com.xinghe.livetv

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.xinghe.livetv.data.vod.NasBrowser
import com.xinghe.livetv.data.vod.NasErrors
import com.xinghe.livetv.data.vod.NasProtocol
import com.xinghe.livetv.data.vod.NasServer
import com.xinghe.livetv.data.vod.VodItem
import com.xinghe.livetv.data.vod.VodRepository
import com.xinghe.livetv.data.vod.VodRules
import com.xinghe.livetv.data.vod.VodSource
import com.xinghe.livetv.data.vod.WebDavProtocol
import com.xinghe.livetv.player.SmbDataSource
import com.xinghe.livetv.player.FtpDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * 点播播放控制器：本地视频与 NAS 视频共用 LiveViewModel 的唯一 ExoPlayer。
 *
 * 负责：播放队列（上一集 / 下一集 / 播完自动下一集）、进度条与拖动、暂停继续、倍速、
 * 续播（每个视频独立记住上次位置，看完则清除）、点播错误的中文说明，
 * 以及按来源构造 MediaSource（本地 content://、WebDAV http(s) + Basic 鉴权、SMB 自定义随机读取 DataSource）。
 *
 * 所有公开方法都在主线程调用（ViewModel 与 Player.Listener 回调均为主线程）。
 */
@OptIn(UnstableApi::class)
class VodPlaybackController(
    private val app: Application,
    private val player: ExoPlayer,
    private val repo: VodRepository,
    scope: CoroutineScope,
    private val serverLookup: (String) -> NasServer?,
    private val isAutoPlayNextEnabled: () -> Boolean,
    private val onState: (VodState) -> Unit,
) {
    private var state = VodState()

    /** 内存里的续播进度：视频 uri → 毫秒。变更后异步写入 SharedPreferences。 */
    private val progress = HashMap<String, Long>(repo.loadProgress())

    /** 点播倍速（会话内保持，切回直播时播放器恢复 1.0x）。 */
    private var speed = 1f

    /** 正在切换媒体源期间，忽略播放器回调里的进度保存，避免用新源的位置覆盖旧视频的进度。 */
    private var switching = false

    private var lastPersistAt = 0L
    private var ticker: Job? = null

    init {
        ticker = scope.launch {
            while (isActive) {
                delay(TICK_MS)
                onTick()
            }
        }
    }

    fun isActive(): Boolean = state.active

    // ───────────────────────── 播放 / 切集 ─────────────────────────

    /**
     * 播放 [queue] 中下标为 [index] 的视频。
     * 若该视频有未看完的历史进度，则从上次位置继续并提示用户。
     */
    fun play(queue: List<VodItem>, index: Int) {
        if (index !in queue.indices) return
        // 先保存上一个视频的进度（此时 state 仍指向旧视频、播放器仍在旧媒体上）
        persistCurrentProgress()

        val item = queue[index]
        val server = item.nasServerId?.let { id -> serverLookup(id) }
        val startAt = VodRules.resumePosition(progress[item.uri] ?: 0L, item.durationMs)

        val source: MediaSource? = try {
            buildMediaSource(item, server)
        } catch (e: Exception) {
            null
        }
        if (source == null) {
            val message = when {
                item.source == VodSource.NAS && item.nasServerId != null && server == null ->
                    "找不到该 NAS 的服务器配置，可能已被删除；请重新添加后再试"
                else -> "无法播放该视频：地址无效或格式不受支持"
            }
            switching = false
            update(
                VodState(
                    active = true,
                    current = item,
                    queue = queue,
                    index = index,
                    error = message,
                    buffering = false,
                    playing = false,
                    durationMs = item.durationMs.coerceAtLeast(0L),
                    positionMs = 0L,
                    speed = speed,
                )
            )
            return
        }

        switching = true
        try {
            // 点播按队列顺序播放（不循环），播完自动下一集
            player.repeatMode = Player.REPEAT_MODE_OFF
            player.setPlaybackSpeed(speed)
            player.setMediaSource(source, startAt)
            player.prepare()
            player.playWhenReady = true
        } catch (e: Exception) {
            switching = false
            update(
                VodState(
                    active = true,
                    current = item,
                    queue = queue,
                    index = index,
                    error = "无法播放该视频：${e.message ?: "未知错误"}",
                    buffering = false,
                    playing = false,
                    durationMs = item.durationMs.coerceAtLeast(0L),
                    speed = speed,
                )
            )
            return
        }
        switching = false
        lastPersistAt = SystemClock.elapsedRealtime()
        update(
            VodState(
                active = true,
                current = item,
                queue = queue,
                index = index,
                playing = false,
                buffering = true,
                error = null,
                positionMs = startAt,
                durationMs = item.durationMs.coerceAtLeast(0L),
                speed = speed,
                resumedFromMs = startAt,
                notice = if (startAt > 0) "已从 ${VodRules.formatDuration(startAt)} 继续播放" else null,
            )
        )
    }

    /** 播放 / 暂停；出错时重试当前视频，播放结束后再按则从头重播。 */
    fun toggle() {
        if (!state.active) return
        if (state.error != null) {
            retry()
            return
        }
        when {
            state.ended || player.playbackState == Player.STATE_ENDED -> {
                val item = state.current ?: return
                progress.remove(item.uri)
                repo.saveProgress(HashMap(progress))
                play(state.queue, state.index)
            }
            player.isPlaying -> player.pause()
            player.playbackState == Player.STATE_IDLE -> play(state.queue, state.index)
            else -> player.play()
        }
    }

    /** 重试当前视频：从出错前记录的进度继续。 */
    fun retry() {
        if (!state.active || state.queue.isEmpty()) return
        if (state.error == null) return
        play(state.queue, state.index)
    }

    fun next() {
        if (state.active && state.hasNext) play(state.queue, state.index + 1)
    }

    fun prev() {
        if (state.active && state.hasPrev) play(state.queue, state.index - 1)
    }

    /** 拖动 / 点击进度条跳转（毫秒）。 */
    fun seekTo(positionMs: Long) {
        if (!state.active || state.error != null) return
        val duration = state.durationMs
        val target = if (duration > 0) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        val wasEnded = state.ended
        player.seekTo(target)
        val newState = state.copy(positionMs = target, ended = false)
        update(newState)
        // 播完停在结尾时把进度拖回中间：继续播放
        if (wasEnded && player.playWhenReady) player.play()
    }

    /** 切换倍速：0.5x → 0.75x → 1.0x → 1.25x → 1.5x → 2.0x → 0.5x。 */
    fun cycleSpeed() {
        if (!state.active) return
        val idx = SPEEDS.indexOfFirst { kotlin.math.abs(it - speed) < 0.001f }
        setSpeed(SPEEDS[(idx + 1) % SPEEDS.size])
    }

    fun setSpeed(newSpeed: Float) {
        speed = newSpeed.coerceIn(0.25f, 3f)
        player.setPlaybackSpeed(speed)
        if (state.active) update(state.copy(speed = speed))
    }

    /** 退出点播（切回直播 / 删除正在使用的 NAS 时调用）：保存进度并恢复播放器默认设置。 */
    fun exit() {
        if (!state.active) return
        persistCurrentProgress()
        switching = true
        try {
            player.setPlaybackSpeed(1f)
            player.repeatMode = Player.REPEAT_MODE_ONE
        } catch (_: Exception) {
        }
        switching = false
        update(VodState(speed = speed))
    }

    /** 应用退到后台：保存当前进度（调用方随后会暂停播放器）。 */
    fun onAppBackground() {
        if (!state.active) return
        persistCurrentProgress()
    }

    /** 清空一次性提示。 */
    fun consumeNotice() {
        if (state.notice != null) update(state.copy(notice = null))
    }

    /** ViewModel 销毁时调用：保存进度并停止定时器。 */
    fun release() {
        persistCurrentProgress()
        ticker?.cancel()
        ticker = null
    }

    // ───────────────────────── 播放器回调（由 LiveViewModel 转发） ─────────────────────────

    fun onIsPlayingChanged(isPlaying: Boolean) {
        if (!state.active) return
        if (!isPlaying) persistCurrentProgress()
        update(state.copy(playing = isPlaying))
    }

    fun onPlaybackStateChanged(playbackState: Int) {
        if (!state.active) return
        when (playbackState) {
            Player.STATE_READY -> {
                val d = player.duration.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0L
                val pos = player.currentPosition.coerceAtLeast(0L)
                update(
                    state.copy(
                        buffering = false,
                        error = null,
                        durationMs = if (d > 0) d else state.durationMs,
                        positionMs = pos,
                    )
                )
            }
            Player.STATE_BUFFERING -> update(state.copy(buffering = true))
            Player.STATE_ENDED -> onEnded()
            Player.STATE_IDLE -> update(state.copy(buffering = false))
        }
    }

    fun onPlayerError(error: PlaybackException) {
        if (!state.active) return
        persistCurrentProgress()
        update(
            state.copy(
                error = describeError(error),
                buffering = false,
                playing = false,
            )
        )
    }

    // ───────────────────────── 内部逻辑 ─────────────────────────

    private fun onEnded() {
        val item = state.current
        if (item != null) {
            // 播完：清除该视频的续播进度
            progress.remove(item.uri)
            repo.saveProgress(HashMap(progress))
        }
        // 仅在用户开启「自动连播」时自动播放下一集；默认关闭：播完当前视频即停在结尾
        val nextIndex = VodRules.nextIndexOnEnded(state.index, state.queue.size, isAutoPlayNextEnabled())
        if (nextIndex != null) {
            // play 内部会先保存当前进度，此时已到结尾会被裁成 0，无副作用
            play(state.queue, nextIndex)
            return
        }
        val duration = currentDurationMs()
        update(
            state.copy(
                playing = false,
                buffering = false,
                ended = true,
                positionMs = if (duration > 0) duration else state.positionMs,
                durationMs = if (duration > 0) duration else state.durationMs,
            )
        )
    }

    private fun onTick() {
        if (!state.active) return
        if (state.error != null || state.ended) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = currentDurationMs()
        if (pos != state.positionMs || dur != state.durationMs) {
            update(state.copy(positionMs = pos, durationMs = dur))
        }
        if (player.isPlaying) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastPersistAt >= PERSIST_INTERVAL_MS) {
                lastPersistAt = now
                persistCurrentProgress()
            }
        }
    }

    private fun currentDurationMs(): Long {
        val raw = player.duration
        return if (raw > 0 && raw != C.TIME_UNSET) raw else state.durationMs
    }

    /** 把当前播放位置记到内存进度表并异步落盘（接近结尾 / 开头会被裁成 0 即清除）。 */
    private fun persistCurrentProgress() {
        if (switching) return
        val item = state.current ?: return
        if (!state.active || state.error != null) return
        val position = player.currentPosition.coerceAtLeast(0L)
        rememberPosition(item.uri, position, currentDurationMs())
    }

    private fun rememberPosition(uri: String, positionMs: Long, durationMs: Long) {
        val toStore = VodRules.progressToStore(positionMs, durationMs)
        val changed: Boolean = if (toStore > 0) {
            progress.put(uri, toStore) != toStore
        } else {
            progress.remove(uri) != null
        }
        if (changed) repo.saveProgress(HashMap(progress))
    }

    private fun update(newState: VodState) {
        state = newState
        onState(newState)
    }

    // ───────────────────────── 媒体源构造 ─────────────────────────

    @Throws(IOException::class)
    private fun buildMediaSource(item: VodItem, server: NasServer?): MediaSource {
        if (item.source == VodSource.NAS) {
            val s = server ?: throw IOException("找不到 NAS 服务器配置")
            val path = item.nasPath ?: throw IOException("NAS 视频路径缺失")
            return when (s.protocol) {
                NasProtocol.SMB -> {
                    val factory = DataSource.Factory { SmbDataSource(s, path) }
                    ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(Uri.parse(item.uri)))
                }
                NasProtocol.FTP -> {
                    val factory = DataSource.Factory { FtpDataSource(s, path) }
                    ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(Uri.parse(item.uri)))
                }
                NasProtocol.WEBDAV -> {
                    val headers = HashMap<String, String>()
                    WebDavProtocol.basicAuthHeader(s.username, s.password)?.let { headers["Authorization"] = it }
                    val httpFactory = DefaultHttpDataSource.Factory()
                        .setUserAgent(WEBDAV_UA)
                        .setConnectTimeoutMs(15_000)
                        .setReadTimeoutMs(30_000)
                        .setAllowCrossProtocolRedirects(true)
                        .setDefaultRequestProperties(headers)
                    val dataSourceFactory = DefaultDataSource.Factory(app, httpFactory)
                    val playUrl = VodRules.webDavUrl(s, path)
                    // 不指定 MIME，让 extractors 按文件内容嗅探（mkv / mp4 / webm / ts 等）
                    ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(MediaItem.fromUri(playUrl))
                }
            }
        }
        // 本地视频：content://（媒体库 / SAF）或 file://
        val dataSourceFactory = DefaultDataSource.Factory(app)
        return ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(MediaItem.fromUri(item.uri))
    }

    /** 把点播播放异常翻译成中文说明。 */
    private fun describeError(error: PlaybackException): String {
        val causeChain = generateSequence(error.cause) { if (it.cause === it) null else it.cause }.take(8).toList()
        // SMB 认证 / 共享 / 连接类异常：交给 NAS 错误翻译（能区分密码错误、找不到共享等）
        if (causeChain.any { it.javaClass.name.startsWith("jcifs.") }) {
            causeChain.firstOrNull { it.javaClass.name.startsWith("jcifs.") }?.let { c ->
                val msg = NasErrors.describe(c)
                if (!msg.startsWith("连接失败：")) return msg
            }
        }
        val httpCode = causeChain.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
        if (httpCode != null) {
            return when (httpCode) {
                401 -> "WebDAV 认证失败：用户名或密码不正确"
                403 -> "WebDAV 拒绝访问：该账号没有读取此文件的权限"
                404 -> "视频文件不存在或已被移动（HTTP 404）"
                416 -> "无法跳转到该播放位置（HTTP 416）"
                in 500..599 -> "NAS 服务暂时不可用（HTTP $httpCode），请稍后重试"
                else -> "NAS 返回错误（HTTP $httpCode），无法播放该视频"
            }
        }
        val isNas = state.current?.source == VodSource.NAS
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                if (isNas) "网络连接失败或超时：请检查 NAS 是否在线、网络是否稳定" else "读取失败：请稍后重试"

            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                "视频文件不存在或无法访问（可能已被移动、删除，或读取授权已失效）"

            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
            -> if (isNas) "无法读取 NAS 上的视频：连接中断或文件不可访问" else "无法读取该视频文件"

            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            -> "无法解析该视频格式（支持 MP4 / MKV / WebM / TS / MOV 等常见格式，AVI、RMVB 等暂不支持）"

            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            -> "当前设备无法解码该视频的音视频格式"

            else -> "播放失败（${error.errorCodeName}）"
        }
    }

    companion object {
        private const val TICK_MS = 500L
        private const val PERSIST_INTERVAL_MS = 5_000L
        private const val WEBDAV_UA = "XingheLive WebDAV Client"
        private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    }
}
