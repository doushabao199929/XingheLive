package com.xinghe.livetv.ui

import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.xinghe.livetv.LiveUiState
import com.xinghe.livetv.LiveViewModel
import com.xinghe.livetv.R
import com.xinghe.livetv.data.AspectMode
import com.xinghe.livetv.data.Channel
import com.xinghe.livetv.translate.TranslateState
import com.xinghe.livetv.ui.theme.AccentCyan
import com.xinghe.livetv.ui.theme.Gold
import com.xinghe.livetv.ui.theme.OnAccent
import com.xinghe.livetv.ui.theme.TextPrimary
import com.xinghe.livetv.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * 播放器区域：ExoPlayer(PlayerView) + 点击显隐的浮层控制条 + 缓冲 / 错误 / 占位浮层。
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerStage(
    vm: LiveViewModel,
    state: LiveUiState,
    modifier: Modifier = Modifier,
    isFullscreen: Boolean,
    onRequestPip: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenCast: () -> Unit,
) {
    val channel = state.currentChannel
    val pip = state.pipMode
    val cast = state.cast
    val casting = cast.casting && cast.activeDevice != null
    val shownPlaying = if (casting) cast.castPlaying else state.playing
    // 画面比例：「适应 / 铺满 / 拉伸」只在真正的全屏播放时生效。
    // 未全屏（横屏侧栏 / 竖屏内嵌）与画中画始终按「适应」等比完整显示；
    // 否则横屏左侧播放区域不是 16:9 时，之前保存的「铺满(ZOOM)」会裁掉画面边缘。
    val effectiveAspectMode = if (isFullscreen && !state.pipMode) state.aspectMode else AspectMode.FIT
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    // 切换频道时重新显示控制条
    LaunchedEffect(channel?.id) {
        controlsVisible = true
        interactionTick++
    }

    // 播放中 4.2 秒无操作自动隐藏控制条（投屏时以电视端的播放状态为准）
    LaunchedEffect(
        controlsVisible, shownPlaying, casting, cast.connectingDeviceId,
        state.buffering, state.error != null, channel?.id, interactionTick,
    ) {
        if (controlsVisible && shownPlaying && !state.buffering && state.error == null &&
            !(casting && cast.connectingDeviceId != null)
        ) {
            delay(4200)
            controlsVisible = false
        }
    }

    Box(modifier.background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setKeepContentOnPlayerReset(true)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    player = vm.player
                }
            },
            update = { view ->
                view.player = vm.player
                view.resizeMode = when (effectiveAspectMode) {
                    AspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    AspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    AspectMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                }
            },
            modifier = Modifier.matchParentSize(),
        )

        // 点击画面：显示 / 隐藏控制条
        if (!pip) {
            Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = {
                            controlsVisible = !controlsVisible
                            interactionTick++
                        })
                    }
            )
        }

        if (channel == null && !pip) {
            PlaceholderOverlay(Modifier.matchParentSize())
        }

        if (channel != null && state.error == null && state.buffering && !pip && !casting) {
            BufferingIndicator(Modifier.align(Alignment.Center))
        }

        if (channel != null && state.error != null && !pip && !casting) {
            ErrorOverlay(
                message = state.error,
                onRetry = {
                    interactionTick++
                    vm.retry()
                },
                onNext = {
                    interactionTick++
                    vm.playNext()
                },
                modifier = Modifier.matchParentSize(),
            )
        }

        // 实时翻译字幕层：叠加在画面下方（画中画 / 无频道 / 播放出错 / 投屏中时不显示）
        if (!pip && channel != null && state.translate.enabled && state.error == null && !casting) {
            SubtitleOverlay(
                t = state.translate,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        bottom = if (controlsVisible) 70.dp else 20.dp,
                    ),
            )
        }

        // 投屏遮罩：本地 ExoPlayer 已停止，用暗色遮罩盖住最后一帧。控制条隐藏时显示完整投屏信息与「停止投屏」按钮；
        // 控制条显示时（用户点击画面）让位给控制条，投屏状态显示在顶部栏副标题里。
        if (!pip && channel != null && casting && cast.activeDevice != null) {
            CastingOverlay(
                deviceName = cast.activeDevice?.displayName ?: "电视",
                switching = cast.connectingDeviceId != null,
                playing = cast.castPlaying,
                showDetails = !controlsVisible,
                onStop = { vm.stopCast() },
                modifier = Modifier.matchParentSize(),
            )
        }

        if (!pip && channel != null && controlsVisible && state.error == null) {
            ControlsOverlay(
                vm = vm,
                state = state,
                channel = channel,
                isFullscreen = isFullscreen,
                applyInsets = isFullscreen,
                onInteract = { interactionTick++ },
                onRequestPip = onRequestPip,
                onOpenTranslate = onOpenTranslate,
                onOpenCast = onOpenCast,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

@Composable
private fun ControlsOverlay(
    vm: LiveViewModel,
    state: LiveUiState,
    channel: Channel,
    isFullscreen: Boolean,
    applyInsets: Boolean,
    onInteract: () -> Unit,
    onRequestPip: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenCast: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val pipSupported = remember {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
    val topInsetModifier = if (applyInsets) {
        Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    } else Modifier
    val bottomInsetModifier = if (applyInsets) {
        Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
    } else Modifier
    val favorite = channel.id in state.favorites
    val casting = state.cast.casting && state.cast.activeDevice != null
    val displayPlaying = if (casting) state.cast.castPlaying else state.playing

    Box(modifier) {
        // ───── 顶部栏 ─────
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
                .then(topInsetModifier)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isFullscreen) {
                IconBtn(
                    icon = R.drawable.ic_arrow_back,
                    contentDescription = "退出全屏",
                    onClick = {
                        onInteract()
                        vm.setFullscreen(false)
                    },
                    tint = Color.White,
                    background = Color.Black.copy(alpha = 0.35f),
                )
                Spacer(Modifier.width(6.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (casting) {
                        val device = state.cast.activeDevice?.displayName ?: "电视"
                        if (state.cast.connectingDeviceId != null) "正在切换投屏频道…" else "正在投屏到「$device」"
                    } else channel.group,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            LiveBadge()
        }

        // ───── 中间：上一个 / 播放暂停 / 下一个 ─────
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            RoundControl(R.drawable.ic_skip_previous, "上一个频道", 44.dp) {
                onInteract()
                vm.playPrev()
            }
            RoundControl(
                icon = if (displayPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                contentDescription = if (displayPlaying) "暂停" else "播放",
                size = 62.dp,
                primary = true,
            ) {
                onInteract()
                vm.togglePlayPause()
            }
            RoundControl(R.drawable.ic_skip_next, "下一个频道", 44.dp) {
                onInteract()
                vm.playNext()
            }
        }

        // ───── 底部栏 ─────
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))))
                .then(bottomInsetModifier)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBtn(
                icon = if (state.muted) R.drawable.ic_volume_off else R.drawable.ic_volume,
                contentDescription = if (state.muted) "取消静音" else "静音",
                onClick = {
                    onInteract()
                    vm.toggleMute()
                },
                tint = Color.White,
            )
            Spacer(Modifier.weight(1f))
            IconBtn(
                icon = R.drawable.ic_cast,
                contentDescription = if (casting) "正在投屏，点击管理投屏" else "投屏到电视",
                onClick = {
                    onInteract()
                    onOpenCast()
                },
                tint = if (casting) AccentCyan else Color.White,
                background = if (casting) AccentCyan.copy(alpha = 0.16f) else Color.Transparent,
            )
            Spacer(Modifier.width(4.dp))
            IconBtn(
                icon = R.drawable.ic_translate,
                contentDescription = if (state.translate.enabled) "实时翻译（已开启）" else "实时翻译",
                onClick = {
                    onInteract()
                    onOpenTranslate()
                },
                tint = if (state.translate.enabled) AccentCyan else Color.White,
            )
            Spacer(Modifier.width(4.dp))
            // 画面比例选择只对全屏播放有意义；未全屏时画面固定为「适应」完整显示，这里不显示切换按钮。
            if (isFullscreen) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable {
                            onInteract()
                            vm.cycleAspect()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_aspect),
                        contentDescription = "切换画面比例",
                        modifier = Modifier.size(16.dp),
                        tint = Color.White,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = state.aspectMode.label,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.width(4.dp))
            }
            if (pipSupported) {
                IconBtn(
                    icon = R.drawable.ic_pip,
                    contentDescription = "画中画",
                    onClick = {
                        onInteract()
                        onRequestPip()
                    },
                    tint = Color.White,
                )
            }
            IconBtn(
                icon = if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline,
                contentDescription = if (favorite) "取消收藏" else "收藏",
                onClick = {
                    onInteract()
                    vm.toggleFavorite(channel.id)
                },
                tint = if (favorite) Gold else Color.White,
            )
            IconBtn(
                icon = if (isFullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen,
                contentDescription = if (isFullscreen) "退出全屏" else "全屏",
                onClick = {
                    onInteract()
                    vm.setFullscreen(!isFullscreen)
                },
                tint = Color.White,
            )
        }
    }
}

/** 投屏中覆盖本地画面的遮罩：控制条隐藏时显示完整信息 + 停止按钮；控制条显示时只保留暗色背景。 */
@Composable
private fun CastingOverlay(
    deviceName: String,
    switching: Boolean,
    playing: Boolean,
    showDetails: Boolean,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(Color.Black.copy(alpha = 0.86f)),
        contentAlignment = Alignment.Center,
    ) {
        if (showDetails) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(AccentCyan.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_cast),
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = AccentCyan,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "正在投屏到「$deviceName」",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = when {
                        switching -> "正在切换投屏频道…"
                        playing -> "电视端正在播放，本机已暂停播放"
                        else -> "电视端已暂停播放"
                    },
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                if (switching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = AccentCyan,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                PillButton(text = "停止投屏", onClick = onStop)
            }
        }
    }
}

/** 实时翻译字幕：中文译文（大字）+ 识别原文（小字）+ 当前状态提示。 */
@Composable
private fun SubtitleOverlay(t: TranslateState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.62f))
            .padding(horizontal = 14.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (t.translated.isNotBlank()) {
            Text(
                text = t.translated,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (t.original.isNotBlank() && t.original != t.translated) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = t.original,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else if (t.original.isNotBlank()) {
            Text(
                text = t.original,
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (t.status.isNotBlank()) {
            if (t.translated.isNotBlank() || t.original.isNotBlank()) Spacer(Modifier.height(2.dp))
            Text(
                text = if (t.isError) t.status else "实时翻译 · ${t.status}",
                color = if (t.isError) Gold else Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RoundControl(
    @DrawableRes icon: Int,
    contentDescription: String,
    size: Dp,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (primary) Color.White.copy(alpha = 0.94f) else Color.Black.copy(alpha = 0.45f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            modifier = Modifier.size(size * 0.46f),
            tint = if (primary) Color(0xFF0A1020) else Color.White,
        )
    }
}

@Composable
private fun BufferingIndicator(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(30.dp),
            color = AccentCyan,
            strokeWidth = 2.5.dp,
        )
        Spacer(Modifier.height(8.dp))
        Text("正在缓冲…", color = Color.White.copy(alpha = 0.88f), fontSize = 12.sp)
    }
}

@Composable
private fun PlaceholderOverlay(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                listOf(Color(0xFF0C1533), Color(0xFF07101E), Color(0xFF0A1A2A))
            )
        ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 16.dp)) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tv),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = AccentCyan,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text("选择频道开始观看", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(
                text = "或点击右上角「添加源」导入 M3U 直播列表",
                color = TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ErrorOverlay(
    message: String,
    onRetry: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(Color.Black.copy(alpha = 0.74f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 18.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_warning),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = Gold,
            )
            Spacer(Modifier.height(4.dp))
            Text("播放失败", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(2.dp))
            Text(
                text = message,
                color = Color.White.copy(alpha = 0.74f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(text = "重试", onClick = onRetry)
                PillButton(text = "下一个频道", onClick = onNext, subtle = true)
            }
        }
    }
}
