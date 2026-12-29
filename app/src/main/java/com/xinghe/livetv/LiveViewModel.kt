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
import com.xinghe.livetv.data.vod.HomeTab
import com.xinghe.livetv.data.vod.LocalVideoRepository
import com.xinghe.livetv.data.vod.NasBrowserFactory
import com.xinghe.livetv.data.vod.NasEntry
import com.xinghe.livetv.data.vod.NasErrors
import com.xinghe.livetv.data.vod.NasProtocol
import com.xinghe.livetv.data.vod.NasServer
import com.xinghe.livetv.data.vod.VodItem
import com.xinghe.livetv.data.vod.VodRepository
import com.xinghe.livetv.data.vod.VodRules
import com.xinghe.livetv.data.vod.VodSource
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
    /** 点播（本地 / NAS 视频）播放状态，与直播状态分开。 */
    val vod: VodState = VodState(),
    /** 本地视频页状态。 */
    val local: LocalUiState = LocalUiState(),
    /** NAS 页面状态。 */
    val nas: NasUiState = NasUiState(),
    /** 当前所在栏目：直播 / 本地视频 / NAS 影视。 */
    val tab: HomeTab = HomeTab.LIVE,
    /** 自动连播下一集：默认关闭，播完当前视频即停止；由本地 / NAS 页面上的开关控制并持久化。 */
    val autoPlayNext: Boolean = false,
    /** 栏目显示：直播模块默认开启；本地视频、NAS 影视默认展示，可在「设置 → 栏目显示」中隐藏或展示。 */
    val showLiveTab: Boolean = true,
    val showLocalTab: Boolean = true,
    val showNasTab: Boolean = true,
    /** v1.6.0：设置中的「FTP 连接」开关；开启时添加 NAS 表单才显示 FTP 协议。 */
    val ftpEnabled: Boolean = true,
) {
    val currentChannel: Channel?
        get() = channels.firstOrNull { it.id == currentChannelId }

    /** 指定栏目当前是否展示在栏目切换条中。 */
    fun isTabVisible(tab: HomeTab): Boolean = when (tab) {
        HomeTab.LIVE -> showLiveTab
        HomeTab.LOCAL -> showLocalTab
        HomeTab.NAS -> showNasTab
    }

    /** 当前可见的栏目（固定顺序：直播 → 本地视频 → NAS 影视）。 */
    val visibleTabs: List<HomeTab>
        get() = HomeTab.entries.filter { isTabVisible(it) }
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

    /** v1.7.1：已删除的内置频道 id（持久化；内置频道现在也允许删除，重启后仍不显示）。 */
    private var hiddenBuiltIns: MutableSet<String> = repo.loadHiddenBuiltIns().toMutableSet()

    /** 当前可见的内置频道（排除用户已删除的）。 */
    private fun visibleBuiltIns(): List<Channel> = BuiltInChannels.list.filterNot { it.id in hiddenBuiltIns }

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

    // ── 点播：本地视频与 NAS 影视 ──
    private val vodRepository = VodRepository(app)
    private val localVideoRepository = LocalVideoRepository(app)
    private var nasBrowseJob: Job? = null
    private var localScanJob: Job? = null
    /** NAS 浏览请求序号：快速切换目录时丢弃过期响应。 */
    private var nasRequestSeq = 0L

    private val httpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(ChannelRepository.USER_AGENT)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(25_000)
        .setAllowCrossProtocolRedirects(true)

    private val dataSourceFactory = DefaultDataSource.Factory(app, httpDataSourceFactory)
    private val defaultMediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (vodController.isActive()) {
                vodController.onIsPlayingChanged(isPlaying)
            } else {
                _state.update { it.copy(playing = isPlaying) }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (vodController.isActive()) {
                vodController.onPlaybackStateChanged(playbackState)
                return
            }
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
            if (vodController.isActive()) {
                vodController.onPlayerError(error)
                return
            }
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

    // v1.5.1：NAS / 本地视频起播提速——把起播缓冲门槛从默认 2.5 秒降到 0.8 秒（缓冲不足再等 1.2 秒），
    // 同时保留 15–60 秒的持续缓冲以应对 SMB 网络抖动。
    val player: ExoPlayer = ExoPlayer.Builder(app)
        .setLoadControl(
            androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(15_000, 60_000, 800, 1_200)
                .build()
        )
        .build().apply {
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

    /**
     * 点播控制器：与直播共用同一个 ExoPlayer。
     * playerListener 按「是否处于点播」分发事件：点播时只更新 LiveUiState.vod，不污染直播的频道状态。
     */
    private val vodController = VodPlaybackController(
        app = app,
        player = player,
        repo = vodRepository,
        scope = viewModelScope,
        serverLookup = { id -> _state.value.nas.servers.firstOrNull { it.id == id } },
        isAutoPlayNextEnabled = { _state.value.autoPlayNext },
        onState = { v -> _state.update { it.copy(vod = v) } },
    )

    init {
        val all = visibleBuiltIns() + customChannels
        val hasMediaPermission = localVideoRepository.hasMediaPermission()
        val liveVisible = vodRepository.loadTabVisible(HomeTab.LIVE)
        val localVisible = vodRepository.loadTabVisible(HomeTab.LOCAL)
        val nasVisible = vodRepository.loadTabVisible(HomeTab.NAS)
        // 容错：若读取到三个栏目全被隐藏，强制开启直播模块（直播默认开启）；正常情况下至少保留一个栏目
        val showLive = if (!liveVisible && !localVisible && !nasVisible) true else liveVisible
        _state.value = LiveUiState(
            channels = all,
            favorites = repo.loadFavorites(),
            aspectMode = repo.loadAspectMode(),
            themeId = XingheThemes.byId(repo.loadThemeId()).id,
            local = LocalUiState(
                manual = vodRepository.loadLocalFiles(),
                hasPermission = hasMediaPermission,
            ),
            nas = NasUiState(servers = vodRepository.loadServers()),
            autoPlayNext = vodRepository.loadAutoPlayNext(),
            ftpEnabled = vodRepository.loadFtpEnabled(),
            showLiveTab = showLive,
            showLocalTab = localVisible,
            showNasTab = nasVisible,
        )
        // 恢复上次观看的频道并自动播放。
        val last = all.firstOrNull { it.id == repo.loadLastChannelId() }
        if (last != null) {
            playChannel(last)
        }
        // 已有媒体库权限时自动扫描本机视频（不主动弹权限请求）。
        if (hasMediaPermission) refreshLocalMedia()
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
        // 之前可能在播放本地 / NAS 点播视频：先退出点播（保存进度、恢复直播的默认播放设置与循环模式）。
        if (vodController.isActive()) vodController.exit()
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
        vodController.onAppBackground()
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

    // ───────────────────────── 点播：本地视频与 NAS 影视 ─────────────────────────

    /** 切换栏目：只切换下方浏览区域，不打断当前播放。 */
    fun setTab(tab: HomeTab) {
        val cur = _state.value
        if (cur.tab == tab || !cur.isTabVisible(tab)) return
        _state.update { it.copy(tab = tab) }
        // 进入本地视频页时刷新媒体库（已授权时），以便看到新拍摄 / 下载的视频
        if (tab == HomeTab.LOCAL) refreshLocalMedia()
    }

    /**
     * 显示 / 隐藏栏目（设置 → 栏目显示）：直播模块默认开启，本地视频与 NAS 影视可自由隐藏或展示。
     * - 至少保留一个栏目可见；若本次操作会隐藏最后一个可见栏目则拒绝并返回 false；
     * - 隐藏的栏目不再出现在栏目切换条中，也不会被切换过去；正在播放的内容不受影响；
     * - 若隐藏的正是当前正在浏览的栏目，自动切到下一个可见栏目（优先直播）。
     * 选择保存在本机，下次启动仍然生效。
     */
    fun setTabVisible(tab: HomeTab, visible: Boolean): Boolean {
        val s = _state.value
        if (s.isTabVisible(tab) == visible) return true
        val (tabs, newTab) = VodRules.applyTabVisibility(
            currentTab = s.tab,
            live = s.showLiveTab,
            local = s.showLocalTab,
            nas = s.showNasTab,
            target = tab,
            visible = visible,
        ) ?: return false
        val newLive = HomeTab.LIVE in tabs
        val newLocal = HomeTab.LOCAL in tabs
        val newNas = HomeTab.NAS in tabs
        vodRepository.saveTabVisible(tab, visible)
        _state.update {
            it.copy(
                showLiveTab = newLive,
                showLocalTab = newLocal,
                showNasTab = newNas,
                tab = newTab,
            )
        }
        if (newTab == HomeTab.LOCAL && newTab != s.tab) refreshLocalMedia()
        return true
    }

    /**
     * 开始播放点播队列中的视频。
     * 若正在 DLNA 投屏则先停止电视端播放；若正在直播则停止直播并取消自动重连；
     * 若开启了实时翻译则先关闭（实时翻译只用于直播）。
     */
    private fun startVod(queue: List<VodItem>, index: Int) {
        stopCastingForVod()
        mainHandler.removeCallbacks(autoRetryRunnable)
        pendingAutoRetryChannelId = null
        autoRetryCount = 0
        readySinceAt = 0L
        if (_state.value.translate.enabled) translateController.stop()
        // 直播状态清零：点播期间直播的 playing / buffering / error 均不再生效
        _state.update { it.copy(playing = false, buffering = false, error = null) }
        vodController.play(queue, index)
    }

    /** 点播开始前停止投屏（不调用 stopCast：它会重新启动直播）。 */
    private fun stopCastingForVod() {
        val cast = _state.value.cast
        val oldDevice = cast.activeDevice
        val connecting = cast.connectingDeviceId?.let { id -> cast.devices.firstOrNull { it.id == id } }
        if (oldDevice == null && connecting == null && cast.connectingDeviceId == null && !cast.casting) return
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
                    notice = "已停止投屏，改为本机播放",
                )
            )
        }
        val toStop = listOfNotNull(oldDevice, connecting).distinctBy { it.id }
        if (toStop.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                for (d in toStop) runCatching { DlnaClient(d).stopAndDetach() }
            }
        }
    }

    fun toggleVodPlayPause() = vodController.toggle()
    fun vodNext() = vodController.next()
    fun vodPrev() = vodController.prev()
    fun vodSeekTo(positionMs: Long) = vodController.seekTo(positionMs)
    fun vodCycleSpeed() = vodController.cycleSpeed()
    fun vodRetry() = vodController.retry()
    fun consumeVodNotice() = vodController.consumeNotice()

    /**
     * 开关「自动连播下一集」（默认关闭）：关闭时视频播完即停在结尾，不会自动播放列表里的下一个；
     * 开启后播完当前视频自动播放队列中的下一集。选择会保存，下次打开应用仍然生效。
     */
    /** v1.6.0：FTP 连接开关（持久化到点播偏好；关闭后添加 NAS 表单隐藏 FTP 协议，并拒绝新增 FTP 服务器）。 */
    fun setFtpEnabled(enabled: Boolean) {
        if (_state.value.ftpEnabled == enabled) return
        vodRepository.saveFtpEnabled(enabled)
        _state.update { it.copy(ftpEnabled = enabled) }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        if (_state.value.autoPlayNext == enabled) return
        vodRepository.saveAutoPlayNext(enabled)
        _state.update { it.copy(autoPlayNext = enabled) }
    }

    // ── 本地视频 ──

    /** 重新扫描系统媒体库（无权限时只更新权限状态，不弹窗）。 */
    fun refreshLocalMedia() {
        val permitted = localVideoRepository.hasMediaPermission()
        if (!permitted) {
            localScanJob?.cancel()
            _state.update { it.copy(local = it.local.copy(hasPermission = false, media = emptyList(), scanning = false)) }
            return
        }
        _state.update { it.copy(local = it.local.copy(hasPermission = true, scanning = true)) }
        localScanJob?.cancel()
        localScanJob = viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { localVideoRepository.queryMediaStore() }
            _state.update {
                it.copy(local = it.local.copy(media = list, hasPermission = true, scanning = false))
            }
        }
    }

    /** 媒体库读取权限请求结果回调。 */
    fun onMediaPermissionResult(granted: Boolean) {
        if (granted) {
            refreshLocalMedia()
        } else {
            _state.update {
                it.copy(
                    local = it.local.copy(
                        hasPermission = false,
                        media = emptyList(),
                        scanning = false,
                        notice = "未获得媒体库权限；仍可点击「添加视频」通过文件选择器选择单个视频",
                    )
                )
            }
        }
    }

    /** 处理系统文件选择器（可多选）返回的 Uri：申请持久读权限并加入「已添加的视频」。 */
    fun addLocalDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val (imported, failed) = withContext(Dispatchers.IO) {
                val ok = ArrayList<VodItem>()
                var fail = 0
                for (u in uris) {
                    val item = runCatching { localVideoRepository.importDocument(u) }.getOrNull()
                    if (item != null) ok.add(item) else fail++
                }
                ok to fail
            }
            if (imported.isEmpty()) {
                _state.update { it.copy(local = it.local.copy(notice = "没有可添加的视频（所选文件不是视频或无法读取）")) }
                return@launch
            }
            val existing = _state.value.local.manual
            val seen = existing.mapTo(HashSet()) { it.uri }
            val newOnes = imported.filter { seen.add(it.uri) }
            if (newOnes.isEmpty()) {
                _state.update { it.copy(local = it.local.copy(notice = "所选视频已在「已添加的视频」列表中")) }
                return@launch
            }
            val merged = newOnes + existing
            vodRepository.saveLocalFiles(merged)
            val msg = buildString {
                append("已添加 ${newOnes.size} 个视频")
                if (failed > 0) append("，$failed 个文件无法读取")
            }
            _state.update { it.copy(local = it.local.copy(manual = merged, notice = msg)) }
        }
    }

    /** 从「已添加的视频」移除（只影响列表与读取授权，不会删除手机里的文件）。 */
    fun removeLocalDocument(item: VodItem) {
        val manual = _state.value.local.manual
        if (manual.none { it.uri == item.uri }) return
        val remaining = manual.filterNot { it.uri == item.uri }
        vodRepository.saveLocalFiles(remaining)
        _state.update { it.copy(local = it.local.copy(manual = remaining, notice = "已从列表移除「${item.title}」")) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { localVideoRepository.releasePersistable(Uri.parse(item.uri)) }
        }
    }

    /** 播放本地视频：播放队列 = 当前本地列表（手动添加的在前 + 媒体库视频）。 */
    fun playLocalVideo(item: VodItem) {
        val queue = _state.value.local.all
        val index = queue.indexOfFirst { it.uri == item.uri }
        if (queue.isEmpty() || index < 0) {
            startVod(listOf(item), 0)
        } else {
            startVod(queue, index)
        }
    }

    fun consumeLocalNotice() {
        _state.update { it.copy(local = it.local.copy(notice = null)) }
    }

    // ── NAS 影视 ──

    fun consumeNasNotice() {
        _state.update { it.copy(nas = it.nas.copy(notice = null)) }
    }

    /** 打开一台 NAS：进入它的起始目录并异步加载。 */
    fun openNasServer(serverId: String) {
        val server = _state.value.nas.servers.firstOrNull { it.id == serverId } ?: return
        nasBrowse(server, server.initialPath)
    }

    /** 刷新当前 NAS 目录。 */
    fun refreshNas() {
        val nas = _state.value.nas
        val server = nas.servers.firstOrNull { it.id == nas.browsingServerId } ?: return
        nasBrowse(server, nas.currentPath.ifBlank { server.initialPath })
    }

    /** 返回上一级目录；已在起始目录时回到服务器列表。返回 true 表示已处理。 */
    fun nasGoBack(): Boolean {
        val nas = _state.value.nas
        if (!nas.browsing) return false
        if (nas.atRoot) {
            exitNasBrowse()
            return true
        }
        val server = nas.servers.firstOrNull { it.id == nas.browsingServerId }
        if (server == null) {
            exitNasBrowse()
            return true
        }
        val parent = VodRules.parentPath(nas.currentPath)
        val target = if (parent.length < nas.rootPath.length) nas.rootPath else parent
        nasBrowse(server, target)
        return true
    }

    /** 从目录浏览返回服务器列表。 */
    fun exitNasBrowse() {
        nasBrowseJob?.cancel()
        nasRequestSeq++
        _state.update {
            it.copy(
                nas = it.nas.copy(
                    browsingServerId = null,
                    browsingServerName = "",
                    rootPath = "/",
                    currentPath = "",
                    entries = emptyList(),
                    loading = false,
                    error = null,
                )
            )
        }
    }

    private fun nasBrowse(server: NasServer, path: String) {
        nasBrowseJob?.cancel()
        val seq = ++nasRequestSeq
        val root = server.initialPath
        _state.update {
            it.copy(
                nas = it.nas.copy(
                    browsingServerId = server.id,
                    browsingServerName = server.name,
                    rootPath = root,
                    currentPath = path,
                    entries = emptyList(),
                    loading = true,
                    error = null,
                )
            )
        }
        nasBrowseJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { NasBrowserFactory.create(server).list(path) }
            }
            if (seq != nasRequestSeq) return@launch
            result.fold(
                onSuccess = { entries ->
                    _state.update { it.copy(nas = it.nas.copy(entries = entries, loading = false, error = null)) }
                },
                onFailure = { e ->
                    if (e is CancellationException) throw e
                    _state.update {
                        it.copy(nas = it.nas.copy(entries = emptyList(), loading = false, error = NasErrors.describe(e, server)))
                    }
                },
            )
        }
    }

    /**
     * 测试连接（真实列出起始目录）→ 成功后才保存服务器。
     * 成功返回 null，失败返回中文错误说明。
     */
    suspend fun addNasServer(server: NasServer): String? {
        if (server.protocol == NasProtocol.FTP && !_state.value.ftpEnabled) {
            return "FTP 连接已在「设置 → 内容与 NAS → FTP 连接」中关闭，请先开启后再添加 FTP 服务器"
        }
        val result = withContext(Dispatchers.IO) {
            runCatching { NasBrowserFactory.create(server).list(server.initialPath) }
        }
        val failure = result.exceptionOrNull()
        if (failure != null) return NasErrors.describe(failure, server)
        val servers = _state.value.nas.servers + server
        vodRepository.saveServers(servers)
        _state.update {
            it.copy(nas = it.nas.copy(servers = servers, notice = "已添加「${server.name}」，点击即可浏览"))
        }
        return null
    }

    /** 删除 NAS 服务器配置；若正在播放该服务器上的视频，则停止点播并恢复直播。 */
    fun removeNasServer(serverId: String) {
        val nas = _state.value.nas
        val target = nas.servers.firstOrNull { it.id == serverId } ?: return
        val remaining = nas.servers.filterNot { it.id == serverId }
        vodRepository.saveServers(remaining)
        var newNas = nas.copy(servers = remaining, notice = "已删除「${target.name}」")
        if (nas.browsingServerId == serverId) {
            nasBrowseJob?.cancel()
            nasRequestSeq++
            newNas = newNas.copy(
                browsingServerId = null,
                browsingServerName = "",
                rootPath = "/",
                currentPath = "",
                entries = emptyList(),
                loading = false,
                error = null,
            )
        }
        _state.update { it.copy(nas = newNas) }
        val vod = _state.value.vod
        if (vod.active && vod.current?.nasServerId == serverId) {
            val channel = _state.value.currentChannel
            if (channel != null) playChannel(channel) else vodController.exit()
        }
    }

    /** 播放 NAS 当前目录中的某个视频：播放队列 = 当前目录下的全部视频（按列表顺序）。 */
    fun playNasEntry(entry: NasEntry) {
        val nas = _state.value.nas
        val server = nas.servers.firstOrNull { it.id == nas.browsingServerId } ?: return
        if (entry.isDirectory || !VodRules.isVideoFile(entry.name)) return
        val videos = nas.entries.filter { !it.isDirectory && VodRules.isVideoFile(it.name) }
        val index = videos.indexOfFirst { it.path == entry.path }
        if (index < 0) return
        val queue = videos.map { toVodItem(server, it, nas.currentPath) }
        startVod(queue, index)
    }

    /** 点击 NAS 目录中的一项：文件夹进入浏览，视频开始播放。 */
    fun openNasEntry(entry: NasEntry) {
        if (entry.isDirectory) {
            val nas = _state.value.nas
            val server = nas.servers.firstOrNull { it.id == nas.browsingServerId } ?: return
            nasBrowse(server, entry.path)
        } else {
            playNasEntry(entry)
        }
    }

    private fun toVodItem(server: NasServer, entry: NasEntry, currentDir: String): VodItem {
        val uri = when (server.protocol) {
            NasProtocol.SMB -> VodRules.smbUri(server, entry.path)
            NasProtocol.WEBDAV -> VodRules.webDavUrl(server, entry.path)
            NasProtocol.FTP -> "ftp://${server.host}:${server.port}${entry.path}"
        }
        return VodItem(
            id = "nas:${server.id}:${entry.path}",
            title = entry.name,
            uri = uri,
            source = VodSource.NAS,
            sizeBytes = entry.sizeBytes,
            durationMs = -1L,
            location = "${server.name} · $currentDir",
            nasServerId = server.id,
            nasPath = entry.path,
        )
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
        // v1.7.1：内置频道也允许删除 —— 记入隐藏集合（持久化）；自建 / 导入频道从自定义列表移除
        if (ch.builtIn) {
            hiddenBuiltIns.add(id)
            repo.saveHiddenBuiltIns(hiddenBuiltIns)
        } else {
            customChannels = customChannels.filterNot { it.id == id }
            repo.saveCustomChannels(customChannels)
        }
        val favs = _state.value.favorites - id
        repo.saveFavorites(favs)
        val wasCurrent = _state.value.currentChannelId == id
        // 正在播放点播视频时删掉“上次的直播频道”不应打断点播（播放器正被点播占用）
        val stopLivePlayback = wasCurrent && !vodController.isActive()
        if (wasCurrent) {
            if (stopLivePlayback) {
                player.stop()
                player.clearMediaItems()
            }
            repo.saveLastChannelId(null)
        }
        _state.update { s ->
            s.copy(
                channels = visibleBuiltIns() + customChannels,
                favorites = favs,
                currentChannelId = if (wasCurrent) null else s.currentChannelId,
                playing = if (stopLivePlayback) false else s.playing,
                buffering = if (stopLivePlayback) false else s.buffering,
                error = if (stopLivePlayback) null else s.error,
            )
        }
    }

    private fun publishChannels() {
        _state.update { it.copy(channels = visibleBuiltIns() + customChannels) }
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
        nasBrowseJob?.cancel()
        localScanJob?.cancel()
        vodController.release()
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
