package com.xinghe.livetv.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghe.livetv.LiveUiState
import com.xinghe.livetv.LiveViewModel
import com.xinghe.livetv.R
import com.xinghe.livetv.data.vod.HomeTab
import com.xinghe.livetv.ui.theme.AccentCyan
import com.xinghe.livetv.ui.theme.AccentGradient
import com.xinghe.livetv.ui.theme.Stroke
import com.xinghe.livetv.ui.theme.Surface1
import com.xinghe.livetv.ui.theme.Surface2
import com.xinghe.livetv.ui.theme.Surface3
import com.xinghe.livetv.ui.theme.TextPrimary
import com.xinghe.livetv.ui.theme.TextSecondary
import com.xinghe.livetv.ui.theme.TextTertiary
import com.xinghe.livetv.ui.theme.XingheThemes

/**
 * 设置面板（v1.4.0 新增）：由顶栏左上角的齿轮按钮打开。
 * 包含：外观主题、播放偏好（自动连播下一集）、内容与 NAS（NAS 管理入口 / 重新扫描本机视频 / 清除缩略图缓存）与关于。
 * 面板本身位于皮肤区域之上，因此配色跟随当前主题；顶栏则始终为固定的中性纯白独立栏。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
fun SettingsSheet(
    vm: LiveViewModel,
    state: LiveUiState,
    onDismiss: () -> Unit,
    onOpenNasManager: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty().ifEmpty { "1.4.0" }
    }
    val versionCode = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        }.getOrDefault(9L)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Surface1,
        contentColor = TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Surface3) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .navigationBarsPadding(),
        ) {
            // ───── 标题 ─────
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentCyan.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = null,
                        modifier = Modifier.size(21.dp),
                        tint = AccentCyan,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("设置", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text("外观主题、播放偏好与 NAS 管理", fontSize = 12.sp, color = TextSecondary)
                }
                IconBtn(R.drawable.ic_close, "关闭设置", onDismiss, tint = TextSecondary)
            }
            Spacer(Modifier.height(16.dp))

            // ───── 外观 ─────
            SettingsSectionTitle("外观主题")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (p in XingheThemes.all) {
                    val selected = p.id == state.themeId
                    val shape = RoundedCornerShape(14.dp)
                    Row(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(shape)
                            .background(if (selected) AccentCyan.copy(alpha = 0.14f) else Surface2)
                            .border(1.dp, if (selected) AccentCyan else Stroke.copy(alpha = 0.6f), shape)
                            .clickable { vm.setTheme(p.id) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(p.accentBlue, p.accentCyan))),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = p.displayName,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                        if (selected) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = "当前主题",
                                modifier = Modifier.size(14.dp),
                                tint = AccentCyan,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "点击色块即可实时预览并自动保存。顶栏颜色跟随当前主题沉浸适配，与皮肤保持一致。",
                color = TextTertiary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(16.dp))

            // ───── 栏目显示 ─────
            SettingsSectionTitle("栏目显示")
            SettingsCard {
                val tabRows = listOf(
                    Triple(HomeTab.LIVE, "直播模块", "默认开启 · 隐藏后不显示直播栏目入口"),
                    Triple(HomeTab.LOCAL, "本地视频", "隐藏后不显示本地视频栏目入口"),
                    Triple(HomeTab.NAS, "NAS 影视", "隐藏后不显示 NAS 影视栏目入口"),
                )
                tabRows.forEachIndexed { index, (targetTab, title, subtitle) ->
                    if (index > 0) SettingsDivider()
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val icon = when (targetTab) {
                            HomeTab.LIVE -> R.drawable.ic_tv
                            HomeTab.LOCAL -> R.drawable.ic_video_library
                            HomeTab.NAS -> R.drawable.ic_server
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(AccentCyan.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(icon),
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                                tint = AccentCyan,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Text(subtitle, color = TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                        Spacer(Modifier.width(6.dp))
                        Switch(
                            checked = state.isTabVisible(targetTab),
                            onCheckedChange = { on ->
                                if (!vm.setTabVisible(targetTab, on)) {
                                    onNotify("至少需要保留一个栏目，无法全部隐藏")
                                }
                            },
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
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "隐藏只移除栏目入口（竖屏底部 / 横屏右侧面板底部的切换条），正在播放的直播或点播视频不受影响。直播模块默认开启，至少保留一个栏目可见。",
                color = TextTertiary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(16.dp))

            // ───── 播放 ─────
            SettingsSectionTitle("播放")
            SettingsCard {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("自动连播下一集", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (state.autoPlayNext) {
                                "已开启：当前视频播完后自动播放列表中的下一个视频"
                            } else {
                                "已关闭：播完当前视频后停止，不会自动播放下一个（可手动点「下一集」）"
                            },
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = state.autoPlayNext,
                        onCheckedChange = { vm.setAutoPlayNext(it) },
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
            Spacer(Modifier.height(16.dp))

            // ───── 内容与 NAS ─────
            SettingsSectionTitle("内容与 NAS")
            SettingsCard {
                val servers = state.nas.servers
                SettingsActionRow(
                    icon = R.drawable.ic_server,
                    title = "NAS 管理",
                    subtitle = if (servers.isEmpty()) {
                        "尚未添加 NAS · 点击前往「NAS 影视」添加 SMB / WebDAV 服务器"
                    } else {
                        "已添加 ${servers.size} 台：" + servers.joinToString("、") { it.name } + " · 点击进入管理"
                    },
                    onClick = onOpenNasManager,
                )
                SettingsDivider()
                SettingsActionRow(
                    icon = R.drawable.ic_refresh,
                    title = "重新扫描本机视频",
                    subtitle = if (state.local.hasPermission) {
                        "刷新媒体库列表（当前 ${state.local.media.size} 个视频，另有 ${state.local.manual.size} 个手动添加）"
                    } else {
                        "尚未授权读取媒体库 · 请先到「本地视频」页点击「扫描本机视频」授权"
                    },
                    onClick = {
                        if (!state.local.hasPermission) {
                            onNotify("尚未授权读取媒体库，请先在「本地视频」页点击「扫描本机视频」授权")
                        } else {
                            vm.refreshLocalMedia()
                            onNotify("正在重新扫描本机媒体库…")
                        }
                    },
                )
                SettingsDivider()
                SettingsActionRow(
                    icon = R.drawable.ic_movie,
                    title = "清除缩略图缓存",
                    subtitle = "释放本地视频封面占用的内存缓存，再次显示时会重新生成",
                    onClick = {
                        VideoThumbnailLoader.clear()
                        onNotify("已清除缩略图缓存")
                    },
                )
            }
            Spacer(Modifier.height(16.dp))

            // ───── 关于 ─────
            SettingsSectionTitle("关于")
            SettingsCard {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF2F6BFF), Color(0xFF22C3E6)))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_play),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = Color.White,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("星河直播", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "版本 v$versionName（$versionCode）· com.xinghe.livetv",
                            color = TextSecondary,
                            fontSize = 11.sp,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = "直播 · 本地视频 · NAS 影视（SMB / WebDAV）· 实时翻译",
                            color = TextTertiary,
                            fontSize = 11.sp,
                        )
                    }
                }
                SettingsDivider()
                Text(
                    text = "源码与安装包：github.com/doushabao199929/XingheLive",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "提示：顶栏右侧的齿轮按钮可随时打开本设置；顶栏跟随主题配色，并保留细分隔线与下方内容区分开。",
                color = TextTertiary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Row(
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(13.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(AccentGradient),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.3.sp,
        )
    }
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface2)
            .border(1.dp, Stroke.copy(alpha = 0.6f), shape)
            .padding(vertical = 2.dp),
        content = content,
    )
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(1.dp)
            .background(Stroke.copy(alpha = 0.45f)),
    )
}

@Composable
private fun SettingsActionRow(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AccentCyan.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(19.dp),
                tint = AccentCyan,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = TextSecondary, fontSize = 11.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(6.dp))
        Text("›", color = TextTertiary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}
