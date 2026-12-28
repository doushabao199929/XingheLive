package com.xinghe.livetv.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghe.livetv.LiveUiState
import com.xinghe.livetv.LiveViewModel
import com.xinghe.livetv.R
import com.xinghe.livetv.VodState
import com.xinghe.livetv.data.vod.HomeTab
import com.xinghe.livetv.data.vod.NasEntry
import com.xinghe.livetv.data.vod.NasProtocol
import com.xinghe.livetv.data.vod.NasServer
import com.xinghe.livetv.data.vod.VodItem
import com.xinghe.livetv.data.vod.VodRules
import com.xinghe.livetv.data.vod.VodSource
import com.xinghe.livetv.ui.theme.AccentCyan
import com.xinghe.livetv.ui.theme.AccentGradient
import com.xinghe.livetv.ui.theme.Gold
import com.xinghe.livetv.ui.theme.LiveRed
import com.xinghe.livetv.ui.theme.OnAccent
import com.xinghe.livetv.ui.theme.Stroke
import com.xinghe.livetv.ui.theme.Surface1
import com.xinghe.livetv.ui.theme.Surface2
import com.xinghe.livetv.ui.theme.Surface3
import com.xinghe.livetv.ui.theme.TextPrimary
import com.xinghe.livetv.ui.theme.TextSecondary
import com.xinghe.livetv.ui.theme.TextTertiary

// 视频 / 文件夹 / 服务器的图标底色（固定渐变色，不随主题变化，与频道头像风格一致）
private val VideoGradientLocal = listOf(Color(0xFF6366F1), Color(0xFF38BDF8))
private val VideoGradientNas = listOf(Color(0xFF8B5CF6), Color(0xFFEC4899))
private val FolderGradient = listOf(Color(0xFFFFB300), Color(0xFFFF7043))
private val ServerGradient = listOf(Color(0xFF0EA5E9), Color(0xFF14B8A6))

/** 主题适配的胶囊按钮：primary 用主题渐变，否则用表面色 + 描边。 */
@Composable
fun ActionPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    !enabled -> SolidColor(Surface3.copy(alpha = 0.6f))
                    primary -> AccentGradient
                    else -> SolidColor(Surface2)
                }
            )
            .border(1.dp, if (primary && enabled) Color.Transparent else Stroke.copy(alpha = 0.7f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = if (!enabled) TextTertiary else if (primary) OnAccent else TextPrimary,
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = text,
            color = if (!enabled) TextTertiary else if (primary) OnAccent else TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * 栏目切换条：直播 / 本地视频 / NAS 影视。
 * 竖屏位于页面底部，横屏位于右侧面板底部；只切换下方浏览区域，不打断当前播放。
 * [tabs] 只传入当前可见的栏目（「设置 → 栏目显示」中被隐藏的栏目不会出现）；只剩一个栏目时仍显示该栏目的选中胶囊。
 */
@Composable
fun HomeTabBar(
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
    modifier: Modifier = Modifier,
    translucent: Boolean = false,
    tabs: List<HomeTab> = HomeTab.entries,
) {
    val shape = RoundedCornerShape(18.dp)
    val bgAlpha = if (translucent) 0.15f else 1f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface1.copy(alpha = bgAlpha))
            .border(1.dp, Stroke.copy(alpha = if (translucent) 0.75f else 0.55f), shape)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (tab in tabs) {
            val active = tab == selected
            val icon = when (tab) {
                HomeTab.LIVE -> R.drawable.ic_tv
                HomeTab.LOCAL -> R.drawable.ic_video_library
                HomeTab.NAS -> R.drawable.ic_server
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) AccentGradient else SolidColor(Color.Transparent))
                    .clickable { onSelect(tab) }
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = if (active) OnAccent else TextSecondary,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = tab.label,
                    color = if (active) OnAccent else TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 「自动连播下一集」开关卡片。
 * 默认关闭：当前视频播完后停在结尾，不会自动播放下一个视频；
 * 用户手动打开后，播完当前视频才会自动播放列表中的下一集。选择会保存到本机。
 */
@Composable
fun AutoPlayNextToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    translucent: Boolean = false,
) {
    val shape = RoundedCornerShape(16.dp)
    val bgAlpha = if (translucent) 0.15f else 1f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface1.copy(alpha = bgAlpha))
            .border(1.dp, Stroke.copy(alpha = if (translucent) 0.75f else 0.55f), shape)
            .clickable { onCheckedChange(!checked) }
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = if (checked) "自动连播下一集 · 已开启" else "自动连播下一集 · 已关闭",
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (checked) {
                    "当前视频播完后，自动播放列表里的下一个视频"
                } else {
                    "播完当前视频后停止，不会自动播放下一个（可手动点「下一集」）"
                },
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }
        Spacer(Modifier.width(6.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AccentCyan,
                checkedBorderColor = AccentCyan,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = Surface3,
                uncheckedBorderColor = Stroke,
            ),
        )
    }
}

/** 竖屏点播时替换「正在播放」条：标题、进度时间、播放状态、上一集 / 下一集 / 全屏。 */
@Composable
fun VodNowPlayingStrip(
    vm: LiveViewModel,
    state: LiveUiState,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vod = state.vod
    val item = vod.current ?: return
    val hasError = vod.error != null
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Surface1,
        border = BorderStroke(1.dp, Stroke.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(AccentGradient)
                    .clickable { vm.toggleVodPlayPause() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(if (vod.playing) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = if (vod.playing) "暂停" else if (vod.ended) "重新播放" else "播放",
                    modifier = Modifier.size(20.dp),
                    tint = OnAccent,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.title,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    SmallTag(if (item.source == VodSource.LOCAL) "本地" else "NAS")
                }
                Spacer(Modifier.height(2.dp))
                val subtitle = when {
                    hasError -> "播放失败 · ${vod.error}"
                    vod.ended -> "已播放完毕 · 点击播放键重新播放"
                    else -> buildString {
                        append(VodRules.formatDuration(vod.positionMs))
                        append(" / ")
                        append(VodRules.formatDuration(vod.durationMs.takeIf { it > 0 } ?: item.durationMs))
                        append(" · ")
                        append(if (vod.buffering) "正在缓冲…" else if (vod.playing) "正在播放" else "已暂停")
                        if (vod.speed != 1f) append(" · ${VodRules.formatSpeed(vod.speed)}")
                    }
                }
                Text(
                    text = subtitle,
                    color = if (hasError) LiveRed.copy(alpha = 0.9f) else TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconBtn(
                icon = R.drawable.ic_skip_previous,
                contentDescription = "上一个视频",
                onClick = { vm.vodPrev() },
                tint = TextSecondary,
                enabled = vod.hasPrev && !hasError,
            )
            IconBtn(
                icon = R.drawable.ic_skip_next,
                contentDescription = "下一个视频",
                onClick = { vm.vodNext() },
                tint = TextSecondary,
                enabled = vod.hasNext && !hasError,
            )
            IconBtn(
                icon = R.drawable.ic_fullscreen,
                contentDescription = "全屏播放",
                onClick = onFullscreen,
                tint = TextPrimary,
            )
        }
    }
}

/** 渐变色圆角方块图标（视频 / 文件夹 / NAS 通用）。 */
@Composable
private fun GradientIconBox(
    @DrawableRes icon: Int,
    colors: List<Color>,
    size: Int = 44,
    iconTint: Color = Color.White,
) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.3f).dp))
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size((size * 0.52f).dp),
            tint = iconTint,
        )
    }
}

/** 列表分区标题。 */
@Composable
private fun SectionHeader(title: String, trailing: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp)
        Spacer(Modifier.width(8.dp))
        Text(trailing, color = TextTertiary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 通用空状态 / 错误提示块（图标 + 标题 + 说明 + 可选操作按钮）。 */
@Composable
fun EmptyHint(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    iconTint: Color = AccentCyan,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(58.dp).clip(CircleShape).background(Surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(29.dp),
                tint = iconTint,
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            ActionPill(text = actionText, onClick = onAction, icon = R.drawable.ic_refresh)
        }
    }
}

/** 本地视频行：图标 + 标题 + 时长 / 大小 / 来源；正在播放时高亮并显示音频柱。 */
@Composable
private fun VodVideoRow(
    vod: VodState,
    item: VodItem,
    translucent: Boolean,
    isManual: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    val bgAlpha = if (translucent) 0.15f else 1f
    val isCurrent = vod.active && vod.current?.uri == item.uri
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = (if (isCurrent) Surface2 else Surface1).copy(alpha = bgAlpha),
        border = BorderStroke(
            width = 1.dp,
            color = if (isCurrent) AccentCyan.copy(alpha = 0.70f) else Stroke.copy(alpha = if (translucent) 0.75f else 0.55f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 缩略图封面（16:9 圆角），右下角叠加时长角标；正在生成封面时由 VideoThumbnail 显示渐变占位图标
            Box(
                modifier = Modifier
                    .size(width = 78.dp, height = 44.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                VideoThumbnail(uri = item.uri, modifier = Modifier.matchParentSize())
                if (item.durationMs > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.70f))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = VodRules.formatDuration(item.durationMs),
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.title,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isCurrent) {
                        Spacer(Modifier.width(6.dp))
                        SmallTag(if (vod.playing) "播放中" else if (vod.ended) "已播完" else "已暂停", color = if (vod.playing) AccentCyan else TextTertiary)
                    }
                }
                Spacer(Modifier.height(3.dp))
                val meta = buildList {
                    if (item.durationMs > 0) add(VodRules.formatDuration(item.durationMs))
                    VodRules.formatSize(item.sizeBytes).takeIf { it.isNotEmpty() }?.let { add(it) }
                    add(item.location.ifBlank { if (isManual) "已添加的视频" else "本机媒体库" })
                }.joinToString(" · ")
                Text(
                    text = meta,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isCurrent) {
                Spacer(Modifier.width(6.dp))
                EqualizerBars(playing = vod.playing, color = AccentCyan, modifier = Modifier.size(16.dp, 18.dp))
            }
            if (onRemove != null) {
                IconBtn(
                    icon = R.drawable.ic_delete,
                    contentDescription = "从列表移除「${item.title}」",
                    onClick = onRemove,
                    tint = TextTertiary,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
            } else {
                Spacer(Modifier.width(6.dp))
            }
        }
    }
}

/** 本地视频页（竖屏 / 横屏右栏共用）：授权卡 + 已添加的视频 + 本机媒体库。 */
@Composable
fun LocalVideoPane(
    vm: LiveViewModel,
    state: LiveUiState,
    translucent: Boolean,
    onPickFiles: () -> Unit,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val local = state.local
    val vod = state.vod
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "local-library-card") {
            LocalLibraryCard(
                local = local,
                translucent = translucent,
                onPickFiles = onPickFiles,
                onRequestPermission = onRequestPermission,
                onRescan = { vm.refreshLocalMedia() },
            )
        }
        item(key = "autoplay-next-toggle") {
            AutoPlayNextToggle(
                checked = state.autoPlayNext,
                onCheckedChange = { vm.setAutoPlayNext(it) },
                translucent = translucent,
            )
        }
        if (local.manual.isNotEmpty()) {
            item(key = "manual-header") {
                SectionHeader("已添加的视频", "共 ${local.manual.size} 个 · 长按列表中的删除按钮可移除", Modifier.padding(top = 2.dp))
            }
            items(local.manual, key = { "manual:" + it.uri }) { item ->
                VodVideoRow(
                    vod = vod,
                    item = item,
                    translucent = translucent,
                    isManual = true,
                    onClick = { vm.playLocalVideo(item) },
                    onRemove = { vm.removeLocalDocument(item) },
                )
            }
        }
        if (local.hasPermission) {
            item(key = "media-header") {
                SectionHeader(
                    "本机媒体库",
                    if (local.scanning) "正在扫描…" else "共 ${local.media.size} 个视频 · 按最近修改排序",
                    Modifier.padding(top = 2.dp),
                )
            }
            if (local.media.isEmpty() && !local.scanning) {
                item(key = "media-empty") {
                    EmptyHint(
                        icon = R.drawable.ic_video_library,
                        title = "媒体库里还没有视频",
                        subtitle = "拍摄或下载视频后再回来看看，也可以点击「添加视频」手动选择文件",
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Surface1.copy(alpha = if (translucent) 0.15f else 1f)),
                    )
                }
            }
            items(local.media, key = { "media:" + it.id }) { item ->
                VodVideoRow(
                    vod = vod,
                    item = item,
                    translucent = translucent,
                    isManual = false,
                    onClick = { vm.playLocalVideo(item) },
                    onRemove = null,
                )
            }
        } else if (local.manual.isEmpty()) {
            item(key = "local-empty") {
                EmptyHint(
                    icon = R.drawable.ic_video_library,
                    title = "还没有本地视频",
                    subtitle = "点击「扫描本机视频」授权读取平板媒体库，自动列出相册里的视频；\n或者点击「添加视频」通过系统文件选择器单独选择（无需存储权限）",
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Surface1.copy(alpha = if (translucent) 0.15f else 1f)),
                )
            }
        }
    }
}

/** 本地视频页顶部说明 / 授权卡。 */
@Composable
private fun LocalLibraryCard(
    local: com.xinghe.livetv.LocalUiState,
    translucent: Boolean,
    onPickFiles: () -> Unit,
    onRequestPermission: () -> Unit,
    onRescan: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val bgAlpha = if (translucent) 0.15f else 1f
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = Surface1.copy(alpha = bgAlpha),
        border = BorderStroke(1.dp, Stroke.copy(alpha = if (translucent) 0.75f else 0.55f)),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GradientIconBox(icon = R.drawable.ic_video_library, colors = VideoGradientLocal, size = 38)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("本地视频", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            !local.hasPermission -> "未授权读取媒体库 · 可手动添加视频文件"
                            local.scanning -> "正在扫描媒体库…"
                            else -> "媒体库 ${local.media.size} 个视频" + if (local.manual.isNotEmpty()) " · 已添加 ${local.manual.size} 个" else ""
                        },
                        color = TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (local.hasPermission) {
                    ActionPill(text = "重新扫描", onClick = onRescan, primary = true, icon = R.drawable.ic_refresh)
                } else {
                    ActionPill(text = "扫描本机视频", onClick = onRequestPermission, primary = true, icon = R.drawable.ic_search)
                }
                ActionPill(text = "添加视频", onClick = onPickFiles, primary = false, icon = R.drawable.ic_add)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "支持 MP4 / MKV / WebM / TS / MOV 等常见格式。列表显示视频缩略图封面；播放支持进度条拖动、倍速与断点续播（下次从上次位置继续）。",
                color = TextTertiary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

// ═════════════════════════ NAS 页面 ═════════════════════════

/** NAS 页面：未进入目录时显示服务器列表；进入后显示目录内容（文件夹 + 视频）。 */
@Composable
fun NasPane(
    vm: LiveViewModel,
    state: LiveUiState,
    translucent: Boolean,
    onAddServer: () -> Unit,
    onDeleteServer: (NasServer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nas = state.nas
    if (!nas.browsing) {
        LazyColumn(
            modifier = modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (nas.servers.isEmpty()) {
                item(key = "nas-intro") {
                    NasIntroCard(translucent = translucent, onAddServer = onAddServer)
                }
            } else {
                item(key = "nas-header") {
                    SectionHeader("我的 NAS", "共 ${nas.servers.size} 台 · 点击进入影视目录", Modifier.padding(top = 2.dp))
                }
                items(nas.servers, key = { it.id }) { server ->
                    NasServerRow(
                        server = server,
                        translucent = translucent,
                        onClick = { vm.openNasServer(server.id) },
                        onDelete = { onDeleteServer(server) },
                    )
                }
                item(key = "nas-tip") {
                    Text(
                        text = "提示：SMB 默认端口 445，WebDAV 常用端口 5005（http）/ 5006（https），FTP 默认端口 21，以 NAS 上的实际配置为准。",
                        color = TextTertiary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
            }
        }
    } else {
        val browsingServer = state.nas.servers.firstOrNull { it.id == nas.browsingServerId }
        Column(modifier.fillMaxWidth()) {
            NasPathBar(
                serverName = nas.browsingServerName,
                path = nas.currentPath,
                atRoot = nas.atRoot,
                onBack = { vm.nasGoBack() },
                onRefresh = { vm.refreshNas() },
            )
            AutoPlayNextToggle(
                checked = state.autoPlayNext,
                onCheckedChange = { vm.setAutoPlayNext(it) },
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 6.dp),
                translucent = translucent,
            )
            when {
                nas.loading -> Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(30.dp), color = AccentCyan, strokeWidth = 2.5.dp)
                    Spacer(Modifier.height(10.dp))
                    Text("正在读取 NAS 目录…", color = TextSecondary, fontSize = 12.sp)
                }
                nas.error != null -> EmptyHint(
                    icon = R.drawable.ic_warning,
                    iconTint = Gold,
                    title = "无法读取这个目录",
                    subtitle = nas.error,
                    actionText = "重试",
                    onAction = { vm.refreshNas() },
                )
                nas.entries.isEmpty() -> EmptyHint(
                    icon = R.drawable.ic_folder,
                    iconTint = Gold,
                    title = "这个目录里没有视频",
                    subtitle = "只展示子文件夹与可播放的视频（MP4 / MKV / WebM / TS / MOV 等）。\n隐藏文件与系统目录（@eaDir、#recycle 等）不会显示。",
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(nas.entries, key = { it.path }) { entry ->
                        val isCurrent = state.vod.active && state.vod.current?.nasServerId == nas.browsingServerId &&
                            state.vod.current?.nasPath == entry.path
                        NasEntryRow(
                            entry = entry,
                            server = browsingServer,
                            translucent = translucent,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && state.vod.playing,
                            onClick = { vm.openNasEntry(entry) },
                        )
                    }
                }
            }
        }
    }
}

/** 空服务器列表时的引导卡片。 */
@Composable
private fun NasIntroCard(translucent: Boolean, onAddServer: () -> Unit) {
    val bgAlpha = if (translucent) 0.15f else 1f
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Surface1.copy(alpha = bgAlpha),
        border = BorderStroke(1.dp, Stroke.copy(alpha = if (translucent) 0.75f else 0.55f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GradientIconBox(icon = R.drawable.ic_server, colors = ServerGradient, size = 58)
            Spacer(Modifier.height(12.dp))
            Text("添加你的 NAS 影视库", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "支持 SMB、WebDAV 与 FTP 三种协议，直接浏览 NAS 上的文件夹并在线播放视频。\n▸ SMB：Windows 共享、群晖、威联通、飞牛 fnOS、极空间等（SMB2 / SMB3）\n▸ WebDAV：群晖、威联通、飞牛、AList 等开启 WebDAV 服务后使用\n平板与 NAS 需连接在同一局域网；账号密码只保存在本机。",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            ActionPill(text = "添加 NAS 服务器", onClick = onAddServer, icon = R.drawable.ic_add)
        }
    }
}

/** 服务器列表行。 */
@Composable
private fun NasServerRow(
    server: NasServer,
    translucent: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val bgAlpha = if (translucent) 0.15f else 1f
    Surface(
        modifier = Modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick),
        shape = shape,
        color = Surface1.copy(alpha = bgAlpha),
        border = BorderStroke(1.dp, Stroke.copy(alpha = if (translucent) 0.75f else 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GradientIconBox(icon = R.drawable.ic_server, colors = ServerGradient)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.name,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    SmallTag(server.protocol.label, color = if (server.protocol == NasProtocol.SMB) AccentCyan else Gold)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = server.addressLabel,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = (if (server.username.isEmpty()) "匿名访问" else "账号 ${server.username}") +
                        " · 起始目录 ${server.initialPath}",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconBtn(
                icon = R.drawable.ic_delete,
                contentDescription = "删除 NAS 服务器「${server.name}」",
                onClick = onDelete,
                tint = TextTertiary,
                size = 36.dp,
                iconSize = 18.dp,
            )
        }
    }
}

/** 目录浏览顶部路径栏：返回（上一级 / 服务器列表）、服务器名与当前路径、刷新。 */
@Composable
private fun NasPathBar(
    serverName: String,
    path: String,
    atRoot: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBtn(
            icon = R.drawable.ic_arrow_back,
            contentDescription = if (atRoot) "返回 NAS 列表" else "返回上一级目录",
            onClick = onBack,
            tint = TextPrimary,
        )
        Spacer(Modifier.width(2.dp))
        Column(Modifier.weight(1f)) {
            Text(serverName, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = path,
                color = TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconBtn(
            icon = R.drawable.ic_refresh,
            contentDescription = "刷新目录",
            onClick = onRefresh,
            tint = TextSecondary,
        )
    }
}

/** 目录中的一项：文件夹（点击进入）或视频（点击播放）。 */
@Composable
private fun NasEntryRow(
    entry: NasEntry,
    server: NasServer?,
    translucent: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val bgAlpha = if (translucent) 0.15f else 1f
    Surface(
        modifier = Modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick),
        shape = shape,
        color = (if (isCurrent) Surface2 else Surface1).copy(alpha = bgAlpha),
        border = BorderStroke(
            width = 1.dp,
            color = if (isCurrent) AccentCyan.copy(alpha = 0.70f) else Stroke.copy(alpha = if (translucent) 0.75f else 0.55f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (entry.isDirectory) {
                GradientIconBox(icon = R.drawable.ic_folder, colors = FolderGradient, size = 42)
            } else {
                // v1.7.0：NAS / FTP / WebDAV 视频条目自动加载预览缩略图（16:9 小封面，远程抽帧 + 内存/磁盘缓存）
                NasEntryThumbnail(
                    server = server,
                    entry = entry,
                    modifier = Modifier.width(72.dp).height(42.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.name,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isCurrent) {
                        Spacer(Modifier.width(6.dp))
                        SmallTag(if (isPlaying) "播放中" else "已暂停")
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (entry.isDirectory) {
                        "文件夹"
                    } else {
                        buildList {
                            val ext = VodRules.extensionOf(entry.name).uppercase()
                            if (ext.isNotEmpty()) add("$ext 视频")
                            VodRules.formatSize(entry.sizeBytes).takeIf { it.isNotEmpty() }?.let { add(it) }
                        }.joinToString(" · ").ifEmpty { "视频文件" }
                    },
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isCurrent) {
                Spacer(Modifier.width(8.dp))
                EqualizerBars(playing = isPlaying, color = AccentCyan, modifier = Modifier.size(16.dp, 18.dp))
                Spacer(Modifier.width(4.dp))
            }
        }
    }
}

/** 删除 NAS 服务器的确认弹窗。 */
@Composable
fun DeleteNasServerDialog(
    server: NasServer,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("删除 NAS 服务器", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        text = { Text("确定要删除「${server.name}」吗？将同时清除本机保存的地址、账号和密码，之后需要重新添加才能访问。若正在播放该 NAS 上的视频，会停止播放并恢复直播。") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = LiveRed, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = TextSecondary)
            }
        },
    )
}
