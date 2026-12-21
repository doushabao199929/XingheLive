package com.xinghe.livetv.ui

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghe.livetv.LiveUiState
import com.xinghe.livetv.LiveViewModel
import com.xinghe.livetv.R
import com.xinghe.livetv.data.Channel
import com.xinghe.livetv.data.vod.HomeTab
import com.xinghe.livetv.data.vod.NasServer
import com.xinghe.livetv.ui.theme.AccentCyan
import com.xinghe.livetv.ui.theme.AccentGradient
import com.xinghe.livetv.ui.theme.Gold
import com.xinghe.livetv.ui.theme.Ink
import com.xinghe.livetv.ui.theme.InkTop
import com.xinghe.livetv.ui.theme.LiveRed
import com.xinghe.livetv.ui.theme.LocalXinghePalette
import com.xinghe.livetv.ui.theme.OnAccent
import com.xinghe.livetv.ui.theme.Stroke
import com.xinghe.livetv.ui.theme.Surface1
import com.xinghe.livetv.ui.theme.Surface2
import com.xinghe.livetv.ui.theme.Surface3
import com.xinghe.livetv.ui.theme.TextPrimary
import com.xinghe.livetv.ui.theme.TextSecondary
import com.xinghe.livetv.ui.theme.TextTertiary
import com.xinghe.livetv.ui.theme.xinghePanelBackdrop
import java.net.URI

const val CATEGORY_ALL = "全部"
const val CATEGORY_FAV = "收藏"

/** 顶部标题栏。compact 用于横屏侧边栏。 */
@Composable
fun HeaderBar(
    searchActive: Boolean,
    onToggleSearch: () -> Unit,
    onAdd: () -> Unit,
    onOpenTheme: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    tab: HomeTab = HomeTab.LIVE,
    onAddLocal: () -> Unit = {},
    onOpenAddNas: () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 4.dp)
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoMark(if (compact) 30.dp else 34.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "星河直播",
                color = TextPrimary,
                fontSize = if (compact) 17.sp else 20.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp,
            )
            if (!compact) {
                Text(
                    text = when (tab) {
                        HomeTab.LIVE -> "LIVE TV · 随时随地看直播"
                        HomeTab.LOCAL -> "LOCAL VIDEO · 本机视频随时看"
                        HomeTab.NAS -> "NAS MEDIA · 局域网影视库"
                    },
                    color = TextTertiary,
                    fontSize = 10.sp,
                    letterSpacing = 0.4.sp,
                )
            }
        }
        IconBtn(
            icon = R.drawable.ic_palette,
            contentDescription = "切换主题",
            onClick = onOpenTheme,
            tint = TextSecondary,
        )
        when (tab) {
            HomeTab.LIVE -> {
                IconBtn(
                    icon = R.drawable.ic_search,
                    contentDescription = if (searchActive) "关闭搜索" else "搜索频道",
                    onClick = onToggleSearch,
                    tint = if (searchActive) AccentCyan else TextSecondary,
                    background = if (searchActive) AccentCyan.copy(alpha = 0.12f) else Color.Transparent,
                )
                Spacer(Modifier.width(4.dp))
                AddSourcePill(onClick = onAdd)
            }
            HomeTab.LOCAL -> GradientPill(text = "添加视频", icon = R.drawable.ic_add, onClick = onAddLocal)
            HomeTab.NAS -> GradientPill(text = "添加 NAS", icon = R.drawable.ic_add, onClick = onOpenAddNas)
        }
    }
}

/** 正在播放信息条（竖屏）。 */
@Composable
fun NowPlayingStrip(
    state: LiveUiState,
    position: Int,
    total: Int,
    onTogglePlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onFullscreen: () -> Unit,
    onOpenCast: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val channel = state.currentChannel
    val favorite = channel != null && channel.id in state.favorites
    val casting = state.cast.casting
    val shownPlaying = if (casting) state.cast.castPlaying else state.playing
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
                    .background(if (channel != null) AccentGradient else SolidColor(Surface3))
                    .clickable(enabled = channel != null, onClick = onTogglePlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(if (shownPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = if (shownPlaying) "暂停" else "播放",
                    modifier = Modifier.size(20.dp),
                    tint = if (channel != null) OnAccent else TextTertiary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = channel?.name ?: "未在播放",
                    color = if (channel != null) TextPrimary else TextSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                val subtitle = when {
                    channel == null -> "从下方频道列表选择一个频道开始观看"
                    casting -> {
                        val device = state.cast.activeDevice?.displayName ?: "电视"
                        if (state.cast.connectingDeviceId != null) "正在投屏新频道到「$device」…"
                        else "正在投屏到「$device」· ${if (state.cast.castPlaying) "电视播放中" else "电视已暂停"}"
                    }
                    state.error != null -> "播放失败 · ${state.error}"
                    position > 0 -> "${channel.group} · 第 $position/$total 个频道 · ${if (shownPlaying) "正在播放" else "已暂停"}"
                    else -> channel.group
                }
                Text(
                    text = subtitle,
                    color = if (state.error != null) LiveRed.copy(alpha = 0.9f) else TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconBtn(
                icon = R.drawable.ic_cast,
                contentDescription = if (casting) "正在投屏，点击管理投屏设备" else "投屏到电视",
                onClick = onOpenCast,
                tint = if (casting) AccentCyan else TextSecondary,
                background = if (casting) AccentCyan.copy(alpha = 0.12f) else Color.Transparent,
            )
            IconBtn(
                icon = if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline,
                contentDescription = if (favorite) "取消收藏" else "收藏",
                onClick = onToggleFavorite,
                tint = if (favorite) Gold else TextSecondary,
                enabled = channel != null,
            )
            IconBtn(
                icon = R.drawable.ic_fullscreen,
                contentDescription = "全屏播放",
                onClick = onFullscreen,
                tint = TextPrimary,
                enabled = channel != null,
            )
        }
    }
}

/** 横向分类胶囊列表。 */
@Composable
fun CategoryRow(
    categories: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    translucent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(categories, key = { it }) { category ->
            CategoryPill(
                label = category,
                selected = category == selected,
                onClick = { onSelect(category) },
                translucent = translucent,
            )
        }
    }
}

/** 频道列表行。 */
@Composable
fun ChannelRow(
    channel: Channel,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: (() -> Unit)?,
    /** 横屏右侧频道面板：背景使用 15% 不透明度，让主题图案透出，文字与图标保持原样。 */
    translucent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    val bgAlpha = if (translucent) 0.15f else 1f
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = (if (isCurrent) Surface2 else Surface1).copy(alpha = bgAlpha),
        border = BorderStroke(
            width = 1.dp,
            color = if (isCurrent) {
                AccentCyan.copy(alpha = 0.70f)
            } else if (translucent) {
                Stroke.copy(alpha = 0.75f)
            } else {
                Stroke.copy(alpha = 0.55f)
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelAvatar(name = channel.name, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = channel.name,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!channel.builtIn) {
                        Spacer(Modifier.width(6.dp))
                        SmallTag("自建")
                    }
                }
                Spacer(Modifier.height(3.dp))
                val host = remember(channel.url) { hostOf(channel.url) }
                Text(
                    text = if (host.isEmpty()) channel.group else "${channel.group} · $host",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isCurrent) {
                Spacer(Modifier.width(6.dp))
                EqualizerBars(
                    playing = isPlaying,
                    color = AccentCyan,
                    modifier = Modifier.size(16.dp, 18.dp),
                )
            }
            IconBtn(
                icon = if (isFavorite) R.drawable.ic_star else R.drawable.ic_star_outline,
                contentDescription = if (isFavorite) "取消收藏" else "收藏",
                onClick = onToggleFavorite,
                tint = if (isFavorite) Gold else TextTertiary,
                size = 36.dp,
                iconSize = 19.dp,
            )
            if (onDelete != null) {
                IconBtn(
                    icon = R.drawable.ic_delete,
                    contentDescription = "删除频道",
                    onClick = onDelete,
                    tint = TextTertiary,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
            }
        }
    }
}

@Composable
fun EmptyChannels(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(56.dp).clip(CircleShape).background(Surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tv),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = TextTertiary,
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

/** 竖屏主页：标题栏 + 播放器 + 正在播放条 + 栏目内容（直播 / 本地视频 / NAS 影视）+ 底部栏目切换。 */
@Composable
fun PortraitHome(
    vm: LiveViewModel,
    state: LiveUiState,
    categories: List<String>,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    channels: List<Channel>,
    onAddSource: () -> Unit,
    onDeleteRequest: (Channel) -> Unit,
    onRequestPip: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenCast: () -> Unit,
    onSelectTab: (HomeTab) -> Unit,
    onPickLocalFiles: () -> Unit,
    onRequestMediaPermission: () -> Unit,
    onOpenAddNas: () -> Unit,
    onDeleteNasServer: (NasServer) -> Unit,
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }
    val currentIndex = state.channels.indexOfFirst { it.id == state.currentChannelId } + 1
    val tab = state.tab
    val vodActive = state.vod.active

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        HeaderBar(
            searchActive = searchActive,
            onToggleSearch = {
                searchActive = !searchActive
                if (!searchActive) onQueryChange("")
            },
            onAdd = onAddSource,
            onOpenTheme = onOpenTheme,
            tab = tab,
            onAddLocal = onPickLocalFiles,
            onOpenAddNas = onOpenAddNas,
        )

        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(20.dp)),
        ) {
            PlayerStage(
                vm = vm,
                state = state,
                modifier = Modifier.matchParentSize(),
                isFullscreen = false,
                onRequestPip = onRequestPip,
                onOpenTranslate = onOpenTranslate,
                onOpenCast = onOpenCast,
            )
        }

        Spacer(Modifier.height(10.dp))
        // 正在播放条：点播视频与直播频道各自展示对应的信息与控件
        if (vodActive) {
            VodNowPlayingStrip(
                vm = vm,
                state = state,
                onFullscreen = { vm.setFullscreen(true) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        } else {
            NowPlayingStrip(
                state = state,
                position = currentIndex,
                total = state.channels.size,
                onTogglePlay = { if (state.error != null) vm.retry() else vm.togglePlayPause() },
                onToggleFavorite = { state.currentChannel?.let { vm.toggleFavorite(it.id) } },
                onFullscreen = { vm.setFullscreen(true) },
                onOpenCast = onOpenCast,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        when (tab) {
            HomeTab.LIVE -> {
                if (searchActive) {
                    Spacer(Modifier.height(10.dp))
                    SearchRow(
                        query = query,
                        onQueryChange = onQueryChange,
                        onClose = {
                            searchActive = false
                            onQueryChange("")
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                CategoryRow(
                    categories = categories,
                    selected = selectedCategory,
                    onSelect = onSelectCategory,
                )
                Spacer(Modifier.height(4.dp))
                if (channels.isEmpty()) {
                    val searching = query.isNotBlank()
                    EmptyChannels(
                        title = if (searching) "没有找到相关频道" else "暂无频道",
                        subtitle = if (searching) "换个关键词试试吧" else "点击右上角「添加源」导入 M3U 直播列表",
                        modifier = Modifier.weight(1f, fill = false),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(channels, key = { it.id }) { ch ->
                            ChannelRow(
                                channel = ch,
                                isCurrent = !vodActive && ch.id == state.currentChannelId,
                                isPlaying = !vodActive && state.playing && ch.id == state.currentChannelId,
                                isFavorite = ch.id in state.favorites,
                                onClick = { vm.playChannel(ch) },
                                onToggleFavorite = { vm.toggleFavorite(ch.id) },
                                onDelete = if (ch.builtIn) null else ({ onDeleteRequest(ch) }),
                            )
                        }
                    }
                }
            }
            HomeTab.LOCAL -> {
                Spacer(Modifier.height(6.dp))
                LocalVideoPane(
                    vm = vm,
                    state = state,
                    translucent = false,
                    onPickFiles = onPickLocalFiles,
                    onRequestPermission = onRequestMediaPermission,
                    modifier = Modifier.weight(1f),
                )
            }
            HomeTab.NAS -> {
                Spacer(Modifier.height(6.dp))
                NasPane(
                    vm = vm,
                    state = state,
                    translucent = false,
                    onAddServer = onOpenAddNas,
                    onDeleteServer = onDeleteNasServer,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        HomeTabBar(
            selected = tab,
            onSelect = onSelectTab,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
        )
    }
}

/** 横屏（非全屏）主页：左侧播放器 + 右侧内容面板（直播频道 / 本地视频 / NAS 影视）。 */
@Composable
fun LandscapeHome(
    vm: LiveViewModel,
    state: LiveUiState,
    categories: List<String>,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    channels: List<Channel>,
    onAddSource: () -> Unit,
    onDeleteRequest: (Channel) -> Unit,
    onRequestPip: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenCast: () -> Unit,
    onSelectTab: (HomeTab) -> Unit,
    onPickLocalFiles: () -> Unit,
    onRequestMediaPermission: () -> Unit,
    onOpenAddNas: () -> Unit,
    onDeleteNasServer: (NasServer) -> Unit,
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }
    val panelWidth = (LocalConfiguration.current.screenWidthDp * 0.4f).coerceIn(300f, 380f).dp
    val palette = LocalXinghePalette.current
    val tab = state.tab
    val vodActive = state.vod.active

    Row(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color.Black),
        ) {
            PlayerStage(
                vm = vm,
                state = state,
                modifier = Modifier.matchParentSize(),
                isFullscreen = false,
                onRequestPip = onRequestPip,
                onOpenTranslate = onOpenTranslate,
                onOpenCast = onOpenCast,
            )
        }

        Column(
            modifier = Modifier
                .width(panelWidth)
                .fillMaxHeight()
                // 右侧面板：整体背景 15% 不透明度，透出主题底板与樱花粉图案（与 v1.2.1 一致）。
                // 面板内部自带主题底板（渐变 + 图案），避免播放器独立合成层从半透明面板后透出。
                .xinghePanelBackdrop(palette = palette, veilAlpha = 0.15f)
                .padding(top = 4.dp),
        ) {
            HeaderBar(
                searchActive = searchActive,
                onToggleSearch = {
                    searchActive = !searchActive
                    if (!searchActive) onQueryChange("")
                },
                onAdd = onAddSource,
                onOpenTheme = onOpenTheme,
                compact = true,
                tab = tab,
                onAddLocal = onPickLocalFiles,
                onOpenAddNas = onOpenAddNas,
            )
            when (tab) {
                HomeTab.LIVE -> {
                    if (searchActive) {
                        SearchRow(
                            query = query,
                            onQueryChange = onQueryChange,
                            onClose = {
                                searchActive = false
                                onQueryChange("")
                            },
                            translucent = true,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    CategoryRow(
                        categories = categories,
                        selected = selectedCategory,
                        onSelect = onSelectCategory,
                        translucent = true,
                    )
                    Spacer(Modifier.height(2.dp))
                    if (channels.isEmpty()) {
                        val searching = query.isNotBlank()
                        EmptyChannels(
                            title = if (searching) "没有找到相关频道" else "暂无频道",
                            subtitle = if (searching) "换个关键词试试吧" else "点击右上角「添加源」导入 M3U 直播列表",
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(channels, key = { it.id }) { ch ->
                                ChannelRow(
                                    channel = ch,
                                    isCurrent = !vodActive && ch.id == state.currentChannelId,
                                    isPlaying = !vodActive && state.playing && ch.id == state.currentChannelId,
                                    isFavorite = ch.id in state.favorites,
                                    onClick = { vm.playChannel(ch) },
                                    onToggleFavorite = { vm.toggleFavorite(ch.id) },
                                    onDelete = if (ch.builtIn) null else ({ onDeleteRequest(ch) }),
                                    translucent = true,
                                )
                            }
                        }
                    }
                }
                HomeTab.LOCAL -> {
                    LocalVideoPane(
                        vm = vm,
                        state = state,
                        translucent = true,
                        onPickFiles = onPickLocalFiles,
                        onRequestPermission = onRequestMediaPermission,
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 4.dp),
                    )
                }
                HomeTab.NAS -> {
                    NasPane(
                        vm = vm,
                        state = state,
                        translucent = true,
                        onAddServer = onOpenAddNas,
                        onDeleteServer = onDeleteNasServer,
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 4.dp),
                    )
                }
            }
            HomeTabBar(
                selected = tab,
                onSelect = onSelectTab,
                translucent = true,
                modifier = Modifier
                    .padding(horizontal = 14.dp)
                    .padding(top = 6.dp, bottom = 10.dp),
            )
        }
    }
}

private fun hostOf(url: String): String = runCatching {
    (URI(url).host ?: "").removePrefix("www.")
}.getOrDefault("")
