package com.xinghe.livetv

import android.app.Application
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.xinghe.livetv.cast.CastDevice
import com.xinghe.livetv.cast.DlnaClient
import com.xinghe.livetv.cast.DlnaException
import com.xinghe.livetv.cast.SsdpDiscovery
import com.xinghe.livetv.data.AspectMode
import com.xinghe.livetv.data.BuiltInChannels
import com.xinghe.livetv.data.Channel
import com.xinghe.livetv.data.ChannelRepository
import com.xinghe.livetv.data.M3UParser
import com.xinghe.livetv.data.TranslateLanguage
import com.xinghe.livetv.translate.LiveTranslateController
import com.xinghe.livetv.translate.TranslateState
import com.xinghe.livetv.ui.theme.XingheThemes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** 导入 M3U 播放列表的结果。 */
sealed interface ImportOutcome {
    data class Success(val added: Int, val total: Int) : ImportOutcome
    data class Failure(val message: String) : ImportOutcome
}

/** 投屏状态：设备发现、连接过程与当前投屏目标。 */
data class CastUiState(
    /** 最近一次扫描发现的局域网投屏设备。 */
    val devices: List<CastDevice> = emptyList(),
    /** 是否正在扫描局域网设备。 */
    val scanning: Boolean = false,
    /** 正在连接 / 切换的投屏设备 id；null 表示空闲。 */
    val connectingDeviceId: String? = null,
    /** 当前正在投屏的设备；未投屏时为 null。 */
    val activeDevice: CastDevice? = null,
    /** 是否处于投屏中（电视端在播放）。 */
    val casting: Boolean = false,
    /** 投屏端是否在播放（投屏中本地 ExoPlayer 已停止，播放键控制的是电视端）。 */
    val castPlaying: Boolean = true,
    /** 最近一次投屏操作的错误（中文说明）。 */
    val error: String? = null,
    /** 一次性提示（成功投屏 / 停止投屏等），由界面消费后清空。 */
    val notice: String? = null,
)

/** 应用整体 UI 状态。 */
data class LiveUiState(
    val channels: List<Channel> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val currentChannelId: String? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val error: String? = null,
    val aspectMode: AspectMode = AspectMode.FIT,
    val fullscreen: Boolean = false,
    val muted: Boolean = false,
    val pipMode: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val translate: TranslateState = TranslateState(),
    /** 当前界面主题 id（见 XingheThemes）。 */
    val themeId: String = XingheThemes.default.id,
    val cast: CastUiState = CastUiState(),
) {
    val currentChannel: Channel?
        get() = channels.firstOrNull { it.id == currentChannelId }
}

@OptIn(UnstableApi::class)
class LiveViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = ChannelRepository(app)

    private val _state = MutableStateFlow(LiveUiState())
    val state: StateFlow<LiveUiState> = _state.asStateFlow()

    /** 实时翻译：系统语音识别 + 必应翻译，识别结果通过 LiveUiState.translate 推送。 */
    private val translateController = LiveTranslateController(
        context = app,
        scope = viewModelScope,
        onState = { t -> _state.update { it.copy(translate = t) } },
    )

    private var customChannels: List<Channel> = repo.loadCustomChannels()

    /** 无扩展名地址先按 HLS 尝试，解析失败后是否已回退为渐进式流。 */
    private var fallbackToProgressive = false

    // ── 直播流自动重连：很多公共直播源每隔一两分钟会断开一次连接，这里自动重连而不打断观看 ──
    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoRetryCount = 0
    /** 最近一次进入 STATE_READY 的时刻（elapsedRealtime），用于判断这次播放是否稳定过。 */
    private var readySinceAt = 0L
    private var pendingAutoRetryChannelId: String? = null
    private var scanJob: Job? = null
    private var castJob: Job? = null

    private val httpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(ChannelRepository.USER_AGENT)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(25_000)
        .setAllowCrossProtocolRedirects(true)

    private val dataSourceFactory = DefaultDataSource.Factory(app, httpDataSourceFactory)
    private val defaultMediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(playing = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                if (readySinceAt == 0L) readySinceAt = SystemClock.elapsedRealtime()
                _state.update { it.copy(buffering = false, error = null) }
            } else {
                _state.update { s ->
                    s.copy(buffering = playbackState == Player.STATE_BUFFERING)
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val channel = _state.value.currentChannel
            if (channel != null && kindOf(channel) == SourceKind.OTHER && !fallbackToProgressive &&
                isParsingError(error.errorCode)
            ) {
                // 无扩展名的直链：HLS 解析失败时自动尝试按普通媒体流播放。
                fallbackToProgressive = true
                startPlayback(channel)
                return
            }
            val now = SystemClock.elapsedRealtime()
            if (readySinceAt > 0 && now - readySinceAt >= STABLE_PLAY_MS) {
                // 刚才已经稳定播放了一段时间，这次属于中途断流：重置重连计数。
                autoRetryCount = 0
            }
            readySinceAt = 0L
            if (channel != null && isAutoRetryable(error) && autoRetryCount < MAX_AUTO_RETRIES) {
                autoRetryCount++
                _state.update {
                    it.copy(
                        error = "直播源连接中断，正在自动重连（第 $autoRetryCount/$MAX_AUTO_RETRIES 次）…",
                        buffering = true,
                        playing = false,
                    )
                }
                scheduleAutoRetry(channel)
                return
            }
            _state.update {
                it.copy(
                    error = describeError(error),
                    buffering = false,
                    playing = false,
                )
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _state.update { it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height) }
        }
    }

    val player: ExoPlayer = ExoPlayer.Builder(app).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true,
        )
        setHandleAudioBecomingNoisy(true)
        repeatMode = Player.REPEAT_MODE_ONE
        addListener(playerListener)
    }

    init {
        val all = BuiltInChannels.list + customChannels
        _state.value = LiveUiState(
            channels = all,
            favorites = repo.loadFavorites(),
            aspectMode = repo.loadAspectMode(),
            themeId = XingheThemes.byId(repo.loadThemeId()).id,
        )
        // 恢复上次观看的频道并自动播放。
        val last = all.firstOrNull { it.id == repo.loadLastChannelId() }
        if (last != null) {
            playChannel(last)
        }
    }

    // ───────────────────────── 播放控制 ─────────────────────────

    fun playChannel(channel: Channel) {
        if (channel.url.isBlank() || !M3UParser.isSupportedUrl(channel.url)) {
            _state.update {
                it.copy(
                    currentChannelId = channel.id,
                    error = "该频道地址不受支持（仅支持 http / https / rtsp 直播源）",
                    buffering = false,
                    playing = false,
                )
            }
            return
        }
        fallbackToProgressive = false
        mainHandler.removeCallbacks(autoRetryRunnable)
        pendingAutoRetryChannelId = null
        autoRetryCount = 0
        readySinceAt = 0L
        val cast = _state.value.cast
        val castDevice = cast.activeDevice
        val castActive = cast.casting && castDevice != null
        _state.update {
            it.copy(
                currentChannelId = channel.id,
                error = null,
                buffering = !castActive,
                videoWidth = 0,
                videoHeight = 0,
            )
        }
        if (castActive && castDevice != null) {
            // 投屏中切换频道：把新频道投到同一台设备，本地播放器保持停止。
            castToDevice(castDevice, channel)
        } else {
            startPlayback(channel)
        }
        repo.saveLastChannelId(channel.id)
    }

    /** 安排一次自动重连：不重置重连计数，等待一小段时间后重新 prepare 当前频道。 */
    private fun scheduleAutoRetry(channel: Channel) {
        pendingAutoRetryChannelId = channel.id
        mainHandler.removeCallbacks(autoRetryRunnable)
        mainHandler.postDelayed(autoRetryRunnable, AUTO_RETRY_DELAY_MS)
    }

    private val autoRetryRunnable = Runnable {
        val ch = _state.value.currentChannel ?: return@Runnable
        if (ch.id != pendingAutoRetryChannelId) return@Runnable
        if (_state.value.error?.startsWith("直播源连接中断") != true) return@Runnable
        _state.update {
            it.copy(
                error = null,
                buffering = true,
                playing = false,
                videoWidth = 0,
                videoHeight = 0,
            )
        }
        startPlayback(ch)
    }

    private fun startPlayback(channel: Channel) {
        try {
            player.setMediaSource(buildMediaSource(channel))
            player.prepare()
            player.playWhenReady = true
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    error = "无法播放该频道：${e.message ?: "未知错误"}",
                    buffering = false,
                    playing = false,
                )
            }
        }
    }

    fun togglePlayPause() {
        val s = _state.value
        val current = s.currentChannel ?: return
        val cast = s.cast
        val castDevice = cast.activeDevice
        if (cast.casting && castDevice != null) {
            // 投屏中：播放 / 暂停键控制的是电视端，而不是本机播放器。
            val targetPlay = !cast.castPlaying
            _state.update { it.copy(cast = it.cast.copy(castPlaying = targetPlay, error = null)) }
            viewModelScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val client = DlnaClient(castDevice)
                        if (targetPlay) client.play() else client.pause()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update {
                        it.copy(cast = it.cast.copy(castPlaying = !targetPlay, error = describeCastError(e)))
                    }
                }
            }
            return
        }
        if (s.error != null) {
            playChannel(current)
            return
        }
        if (player.currentMediaItem == null || player.playbackState == Player.STATE_IDLE) {
            playChannel(current)
            return
        }
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun retry() {
        val current = _state.value.currentChannel ?: return
        val cast = _state.value.cast
        val castDevice = cast.activeDevice
        if (cast.casting && castDevice != null) {
            _state.update { it.copy(cast = it.cast.copy(error = null, castPlaying = true)) }
            castToDevice(castDevice, current)
            return
        }
        playChannel(current)
    }

    fun playNext() = step(1)

    fun playPrev() = step(-1)

    private fun step(delta: Int) {
        val list = _state.value.channels
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == _state.value.currentChannelId }
        val next = if (idx < 0) 0 else ((idx + delta) % list.size + list.size) % list.size
        playChannel(list[next])
    }

    fun toggleMute() {
        val muted = !_state.value.muted
        player.volume = if (muted) 0f else 1f
        _state.update { it.copy(muted = muted) }
    }

    fun cycleAspect() {
        val modes = AspectMode.entries
        val next = modes[(modes.indexOf(_state.value.aspectMode) + 1) % modes.size]
        repo.saveAspectMode(next)
        _state.update { it.copy(aspectMode = next) }
    }

    // ───────────────────────── 界面状态 ─────────────────────────

    fun setFullscreen(value: Boolean) {
        _state.update { it.copy(fullscreen = value) }
    }

    fun setPipMode(value: Boolean) {
        _state.update { it.copy(pipMode = value) }
    }

    /** 应用退到后台且未进入画中画时调用：暂停播放并暂停实时翻译的语音识别。 */
    fun onAppBackground() {
        translateController.onAppBackground()
        if (player.playWhenReady) {
            player.playWhenReady = false
        }
    }

    // ───────────────────────── 主题切换 ─────────────────────────

    /** 切换界面主题并持久化；下次启动仍使用该主题。 */
    fun setTheme(themeId: String) {
        val palette = XingheThemes.byId(themeId)
        if (palette.id == _state.value.themeId) return
        repo.saveThemeId(palette.id)
        _state.update { it.copy(themeId = palette.id) }
    }

    // ───────────────────────── 投屏（DLNA / UPnP） ─────────────────────────

    /** 扫描同一局域网内的 DLNA 投屏设备；重复调用会取消上一次扫描。 */
    fun scanCastDevices() {
        scanJob?.cancel()
        _state.update { it.copy(cast = it.cast.copy(scanning = true, error = null)) }
        val app = getApplication<Application>()
        scanJob = viewModelScope.launch {
            val devices = try {
                SsdpDiscovery.discover(app)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            _state.update { it.copy(cast = it.cast.copy(scanning = false, devices = devices)) }
        }
    }

    /**
     * 把当前频道投到指定设备。
     * 成功前本地保持原样播放；成功后停止本地 ExoPlayer 以节省带宽，改由电视拉流播放。
     */
    fun startCast(device: CastDevice) {
        val s = _state.value
        val channel = s.currentChannel
        if (channel == null) {
            _state.update { it.copy(cast = it.cast.copy(error = "请先选择一个频道，再开始投屏")) }
            return
        }
        if (!channel.url.startsWith("http://", true) && !channel.url.startsWith("https://", true)) {
            _state.update { it.copy(cast = it.cast.copy(error = "该频道地址不支持投屏（DLNA 仅支持 http / https 直播源）")) }
            return
        }
        if (s.cast.connectingDeviceId != null) return

        val previousDevice = s.cast.activeDevice
        castJob?.cancel()
        _state.update {
            it.copy(
                cast = it.cast.copy(
                    connectingDeviceId = device.id,
                    error = null,
                    notice = null,
                ),
            )
        }
        castJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { DlnaClient(device).cast(channel.url, channel.name) }
                onCastStarted(device, previousDevice)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        cast = it.cast.copy(
                            connectingDeviceId = null,
                            error = describeCastError(e),
                        ),
                    )
                }
            }
        }
    }

    /** 停止投屏：通知电视停止播放，并恢复本机播放当前频道。 */
    fun stopCast() {
        val cast = _state.value.cast
        val oldDevice = cast.activeDevice
        val connecting = cast.connectingDeviceId?.let { id -> cast.devices.firstOrNull { it.id == id } }
        castJob?.cancel()
        castJob = null
        _state.update {
            it.copy(
                cast = it.cast.copy(
                    connectingDeviceId = null,
                    activeDevice = null,
                    casting = false,
                    castPlaying = false,
                    error = null,
                    notice = if (oldDevice != null) "已停止投屏" else null,
                ),
            )
        }
        val toStop = listOfNotNull(oldDevice, connecting).distinctBy { it.id }
        if (toStop.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                for (d in toStop) runCatching { DlnaClient(d).stopAndDetach() }
            }
        }
        val current = _state.value.currentChannel ?: return
        mainHandler.removeCallbacks(autoRetryRunnable)
        pendingAutoRetryChannelId = null
        autoRetryCount = 0
        readySinceAt = 0L
        _state.update { it.copy(error = null, buffering = true, playing = false) }
        startPlayback(current)
    }

    /** 清空一次性提示（界面已用 Snackbar 展示后调用）。 */
    fun consumeCastNotice() {
        _state.update { it.copy(cast = it.cast.copy(notice = null)) }
    }

    /** 清空投屏错误（用户关闭弹窗或重新操作时调用）。 */
    fun clearCastError() {
        _state.update { it.copy(cast = it.cast.copy(error = null)) }
    }

    /** 投屏成功后的统一收尾：停止本地播放、更新状态、停掉旧设备、提示用户。 */
    private fun onCastStarted(device: CastDevice, previousDevice: CastDevice?) {
        mainHandler.removeCallbacks(autoRetryRunnable)
        pendingAutoRetryChannelId = null
        // 停止本地播放器，释放本地占用的带宽；投屏期间播放控制改由 DLNA 客户端负责。
        player.stop()
        _state.update {
            it.copy(
                playing = false,
                buffering = false,
                error = null,
                cast = it.cast.copy(
                    connectingDeviceId = null,
                    activeDevice = device,
                    casting = true,
                    castPlaying = true,
                    error = null,
                    notice = "已开始投屏到「${device.displayName}」",
                ),
            )
        }
        if (previousDevice != null && previousDevice.id != device.id) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { DlnaClient(previousDevice).stopAndDetach() }
            }
        }
    }

    /**
     * 投屏中切换频道的内部实现：把 [channel] 投到 [device]。
     * 失败时退出投屏状态并回退为本机播放该频道，避免用户停在黑屏上。
     */
    private fun castToDevice(device: CastDevice, channel: Channel) {
        castJob?.cancel()
        _state.update {
            it.copy(
                cast = it.cast.copy(
                    connectingDeviceId = device.id,
                    error = null,
                    notice = null,
                ),
            )
        }
        castJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { DlnaClient(device).cast(channel.url, channel.name) }
                _state.update {
                    it.copy(
                        playing = false,
                        buffering = false,
                        error = null,
                        cast = it.cast.copy(
                            connectingDeviceId = null,
                            activeDevice = device,
                            casting = true,
                            castPlaying = true,
                            error = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 投屏端拒绝了这个频道：退出投屏，回到本地正常播放。
                _state.update {
                    it.copy(
                        buffering = true,
                        error = null,
                        cast = it.cast.copy(
                            connectingDeviceId = null,
                            activeDevice = null,
                            casting = false,
                            castPlaying = false,
                            error = null,
                            notice = "电视端播放失败，已恢复本机播放：${describeCastError(e)}",
                        ),
                    )
                }
                mainHandler.removeCallbacks(autoRetryRunnable)
                pendingAutoRetryChannelId = null
                autoRetryCount = 0
                readySinceAt = 0L
                startPlayback(channel)
            }
        }
    }

    /** 把投屏异常翻译成用户能看懂的中文提示。 */
    private fun describeCastError(e: Exception): String {
        val upnpCode = (e as? DlnaException)?.upnpErrorCode
        val reason = when (upnpCode) {
            701 -> "电视暂时无法切换播放状态（UPnP 701），请稍后重试"
            714 -> "电视不支持这种直播格式（UPnP 714）"
            716 -> "电视无法找到或访问该直播地址（UPnP 716）"
            else -> e.message ?: "未知错误"
        }
        return "投屏失败：$reason"
    }

    // ───────────────────────── 实时翻译 ─────────────────────────

    /** 应用回到前台时调用：若实时翻译仍处于开启状态则恢复语音识别。 */
    fun onAppForeground() {
        translateController.onAppForeground()
    }

    fun startTranslate(language: TranslateLanguage) = translateController.start(language)

    fun stopTranslate() = translateController.stop()

    fun setTranslateLanguage(language: TranslateLanguage) = translateController.setLanguage(language)

    // ───────────────────────── 频道管理 ─────────────────────────

    fun toggleFavorite(id: String) {
        val favs = _state.value.favorites.toMutableSet()
        if (!favs.add(id)) favs.remove(id)
        repo.saveFavorites(favs)
        _state.update { it.copy(favorites = favs) }
    }

    /** 添加单个自定义频道。成功返回 null，失败返回错误提示。 */
    fun addCustomChannel(name: String, group: String, url: String): String? {
        val n = name.trim()
        val u = url.trim()
        val g = group.trim().ifEmpty { "我的频道" }
        if (n.isEmpty()) return "请输入频道名称"
        if (!M3UParser.isSupportedUrl(u)) return "播放地址需以 http://、https:// 或 rtsp:// 开头"
        if (_state.value.channels.any { it.url == u }) return "该播放地址已经在频道列表中了"
        val ch = Channel(
            id = "custom_" + UUID.randomUUID(),
            name = n.take(60),
            group = g.take(30),
            url = u,
            builtIn = false,
        )
        customChannels = customChannels + ch
        repo.saveCustomChannels(customChannels)
        publishChannels()
        return null
    }

    fun removeCustomChannel(id: String) {
        val ch = _state.value.channels.firstOrNull { it.id == id } ?: return
        if (ch.builtIn) return
        customChannels = customChannels.filterNot { it.id == id }
        repo.saveCustomChannels(customChannels)
        val favs = _state.value.favorites - id
        repo.saveFavorites(favs)
        val wasCurrent = _state.value.currentChannelId == id
        if (wasCurrent) {
            player.stop()
            player.clearMediaItems()
            repo.saveLastChannelId(null)
        }
        _state.update { s ->
            s.copy(
                channels = BuiltInChannels.list + customChannels,
                favorites = favs,
                currentChannelId = if (wasCurrent) null else s.currentChannelId,
                playing = if (wasCurrent) false else s.playing,
                buffering = if (wasCurrent) false else s.buffering,
                error = if (wasCurrent) null else s.error,
            )
        }
    }

    private fun publishChannels() {
        _state.update { it.copy(channels = BuiltInChannels.list + customChannels) }
    }

    // ───────────────────────── M3U 导入 ─────────────────────────

    suspend fun importFromUrl(url: String): ImportOutcome {
        val u = url.trim()
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) {
            return ImportOutcome.Failure("请输入以 http:// 或 https:// 开头的 M3U 播放列表地址")
        }
        val text = try {
            withContext(Dispatchers.IO) { repo.fetchPlaylist(u) }
        } catch (e: Exception) {
            return ImportOutcome.Failure("获取播放列表失败：${e.message ?: "网络错误"}")
        }
        return importTextInternal(text)
    }

    suspend fun importFromText(text: String): ImportOutcome =
        withContext(Dispatchers.Default) { importTextInternal(text) }

    private fun importTextInternal(text: String): ImportOutcome {
        if (!text.contains("#EXTINF", ignoreCase = true) && !text.contains("#EXTM3U", ignoreCase = true)) {
            return ImportOutcome.Failure("内容不是有效的 M3U 播放列表")
        }
        val entries = try {
            M3UParser.parse(text)
        } catch (e: Exception) {
            return ImportOutcome.Failure("解析播放列表失败：${e.message ?: "格式错误"}")
        }
        if (entries.isEmpty()) {
            return ImportOutcome.Failure("未在播放列表中找到可用的直播源")
        }
        val existingUrls = HashSet<String>()
        _state.value.channels.mapTo(existingUrls) { it.url }
        val newChannels = ArrayList<Channel>()
        for (e in entries) {
            if (newChannels.size >= MAX_IMPORT_CHANNELS) break
            if (!existingUrls.add(e.url)) continue
            newChannels.add(
                Channel(
                    id = "custom_" + UUID.randomUUID(),
                    name = e.name,
                    group = e.group.ifBlank { "导入频道" },
                    url = e.url,
                    builtIn = false,
                )
            )
        }
        if (newChannels.isNotEmpty()) {
            customChannels = customChannels + newChannels
            repo.saveCustomChannels(customChannels)
            publishChannels()
        }
        return ImportOutcome.Success(added = newChannels.size, total = entries.size)
    }

    // ───────────────────────── 内部工具 ─────────────────────────

    private enum class SourceKind { HLS, DASH, PROGRESSIVE, RTSP, OTHER }

    private fun kindOf(channel: Channel): SourceKind {
        val uri = Uri.parse(channel.url)
        val scheme = uri.scheme?.lowercase().orEmpty()
        val path = uri.path?.lowercase().orEmpty()
        return when {
            scheme.startsWith("rtsp") -> SourceKind.RTSP
            path.endsWith(".m3u8") || path.endsWith(".m3u") || channel.url.contains(".m3u8", ignoreCase = true) -> SourceKind.HLS
            path.endsWith(".mpd") -> SourceKind.DASH
            path.endsWith(".mp4") || path.endsWith(".ts") || path.endsWith(".flv") || path.endsWith(".mkv") ||
                path.endsWith(".webm") || path.endsWith(".mp3") || path.endsWith(".aac") || path.endsWith(".m4a") ->
                SourceKind.PROGRESSIVE
            scheme.startsWith("http") -> SourceKind.OTHER
            else -> SourceKind.RTSP
        }
    }

    private fun buildMediaSource(channel: Channel): MediaSource {
        val item = MediaItem.fromUri(Uri.parse(channel.url))
        return when (kindOf(channel)) {
            SourceKind.RTSP -> defaultMediaSourceFactory.createMediaSource(item)
            SourceKind.DASH -> DashMediaSource.Factory(dataSourceFactory).createMediaSource(item)
            SourceKind.PROGRESSIVE -> ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(item)
            SourceKind.HLS -> hlsSource(item)
            SourceKind.OTHER ->
                if (fallbackToProgressive) ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(item)
                else hlsSource(item)
        }
    }

    private fun hlsSource(item: MediaItem): HlsMediaSource =
        HlsMediaSource.Factory(dataSourceFactory)
            .setAllowChunklessPreparation(true)
            .createMediaSource(item)

    /** 中途断流 / 网络抖动 / 直播窗口过期等“过一会儿再试通常能恢复”的错误。 */
    private fun isAutoRetryable(error: PlaybackException): Boolean = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
        PlaybackException.ERROR_CODE_TIMEOUT,
        PlaybackException.ERROR_CODE_REMOTE_ERROR,
        -> true
        else -> false
    }

    private fun isParsingError(code: Int): Boolean = when (code) {
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        -> true
        else -> false
    }

    private fun describeError(error: PlaybackException): String {
        val httpCode = ((error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode)
            ?: (error.cause?.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        return when {
            httpCode != null && httpCode !in 200..299 ->
                "直播源返回错误（HTTP $httpCode），该源可能已失效"

            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "网络连接失败或超时，请检查网络后重试"

            error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "直播源不存在或暂时无法访问"

            isParsingError(error.errorCode) ->
                "无法解析该直播源，它可能已失效或格式不受支持"

            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
                "当前设备无法解码该频道的音视频格式"

            else -> "播放失败（${error.errorCodeName}）"
        }
    }

    override fun onCleared() {
        mainHandler.removeCallbacks(autoRetryRunnable)
        scanJob?.cancel()
        castJob?.cancel()
        translateController.release()
        player.removeListener(playerListener)
        player.release()
        super.onCleared()
    }

    companion object {
        private const val MAX_IMPORT_CHANNELS = 3000
        /** 自动重连的等待时间与最大连续尝试次数（稳定播放 8 秒以上后计数清零）。 */
        private const val AUTO_RETRY_DELAY_MS = 1500L
        private const val MAX_AUTO_RETRIES = 5
        private const val STABLE_PLAY_MS = 8_000L
    }
}
