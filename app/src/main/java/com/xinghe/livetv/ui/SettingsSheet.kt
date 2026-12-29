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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.xinghe.livetv.data.user.UserProfile
import com.xinghe.livetv.data.user.UserRepository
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
    profile: UserProfile?,
    userRepo: UserRepository,
    onProfileChange: (UserProfile) -> Unit,
    onCreateAccount: () -> Unit,
    onLogout: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var showAvatarPicker by remember { mutableStateOf(false) }
    var showEditNickname by remember { mutableStateOf(false) }
    var showEditUsername by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty().ifEmpty { "1.5.0" }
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

            if (profile == null) {
                // v1.6.0：未设置本地账户（游客模式）——首次进入不强制注册，可随时从这里创建账户与密码
                SettingsSectionTitle("个人设置")
                SettingsCard {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(AccentCyan.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_tv), contentDescription = null, modifier = Modifier.size(28.dp), tint = AccentCyan)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("尚未设置本地账户", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "当前可直接使用全部功能；设置账户后可使用头像、昵称、登录密码与「进入应用的密码」启动验证。",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                        }
                    }
                    SettingsDivider()
                    SettingsActionRow(icon = R.drawable.ic_settings, title = "设置账户与密码", subtitle = "自行设置账户名、昵称、密码与头像（可随时在个人设置中修改）", onClick = onCreateAccount)
                }
                Spacer(Modifier.height(16.dp))
            } else {
            // ───── 个人设置（v1.5.0）─────
            SettingsSectionTitle("个人设置")
            SettingsCard {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatar(profile.avatarKey, 56.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(profile.displayName, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(2.dp))
                        Text("@${profile.username} · 本地账户", color = TextSecondary, fontSize = 11.sp)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(AccentCyan.copy(alpha = 0.14f))
                            .clickable { showAvatarPicker = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text("更换头像", color = AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                SettingsDivider()
                SettingsActionRow(icon = R.drawable.ic_tv, title = "修改昵称", subtitle = "当前昵称：${profile.displayName}", onClick = { showEditNickname = true })
                SettingsDivider()
                SettingsActionRow(icon = R.drawable.ic_server, title = "修改账户名", subtitle = "当前账户名：${profile.username}（2–20 位中文、字母、数字或 _ . -）", onClick = { showEditUsername = true })
                SettingsDivider()
                SettingsActionRow(icon = R.drawable.ic_settings, title = "修改登录密码", subtitle = "验证当前密码后设置新密码（PBKDF2 加盐哈希保存在本机）", onClick = { showChangePassword = true })
                SettingsDivider()
                SettingsActionRow(icon = R.drawable.ic_close, title = "退出登录", subtitle = "回到登录界面；本机账户、头像、主题、NAS 与播放记录都会保留", onClick = { showLogoutConfirm = true })
            }
            Spacer(Modifier.height(16.dp))

            // ───── 安全（v1.5.0）─────
            SettingsSectionTitle("安全")
            SettingsCard {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("进入应用的密码", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (profile.requirePasswordOnLaunch) {
                                "已开启：每次打开软件（含重启后）都会显示登录验证界面，需输入登录密码"
                            } else {
                                "已关闭：打开软件直接进入主页；可随时在此重新开启"
                            },
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = profile.requirePasswordOnLaunch,
                        onCheckedChange = { on ->
                            val p = userRepo.setRequirePasswordOnLaunch(on)
                            if (p != null) {
                                onProfileChange(p)
                                onNotify(if (on) "已开启「进入应用的密码」：下次启动需要输入登录密码" else "已关闭「进入应用的密码」：下次启动直接进入主页")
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
            Spacer(Modifier.height(16.dp))

            }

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
                // v1.6.0：FTP 连接开关（关闭后「添加 NAS」隐藏 FTP 选项，并拒绝新增 FTP 服务器）
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AccentCyan.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_link),
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                            tint = AccentCyan,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("FTP 连接", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (state.ftpEnabled) "已开启：添加 NAS 时可选择 FTP 协议（默认端口 21，明文传输，适合家庭局域网）" else "已关闭：添加 NAS 时隐藏 FTP 协议，无法新增 FTP 服务器",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = state.ftpEnabled,
                        onCheckedChange = { on ->
                            vm.setFtpEnabled(on)
                            onNotify(if (on) "已开启「FTP 连接」：添加 NAS 时可以选择 FTP 协议" else "已关闭「FTP 连接」：添加 NAS 时不再显示 FTP 协议")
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
                SettingsDivider()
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
                    subtitle = "释放本地视频与 NAS / FTP 视频预览缩略图的缓存，再次显示时会重新生成",
                    onClick = {
                        VideoThumbnailLoader.clear()
                        NasThumbnailLoader.clear(context)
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
                        Text("星屿小电视", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "版本 v$versionName（$versionCode）· com.xinghe.livetv",
                            color = TextSecondary,
                            fontSize = 11.sp,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = "直播 · 本地视频 · NAS 影视（SMB / WebDAV / FTP）· 实时翻译",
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

            // ───── v1.5.0 个人设置 / 安全的对话框 ─────
            if (showAvatarPicker) {
                AvatarPickerDialog(
                    currentKey = profile?.avatarKey ?: "",
                    onPick = { key ->
                        val p = userRepo.updateAvatar(key)
                        if (p != null) {
                            onProfileChange(p)
                            onNotify("头像已更新")
                        }
                    },
                    onDismiss = { showAvatarPicker = false },
                )
            }
            if (showEditNickname) {
                EditTextDialog(
                    title = "修改昵称",
                    label = "昵称",
                    initial = profile?.displayName ?: "",
                    placeholder = "1–16 个字符",
                    onConfirm = { v ->
                        val name = v.trim()
                        when {
                            name.isEmpty() -> "昵称不能为空"
                            name.length > 16 -> "昵称最多 16 个字符"
                            else -> {
                                val p = userRepo.updateDisplayName(name)
                                if (p != null) {
                                    onProfileChange(p)
                                    onNotify("昵称已更新")
                                }
                                null
                            }
                        }
                    },
                    onDismiss = { showEditNickname = false },
                )
            }
            if (showEditUsername) {
                EditTextDialog(
                    title = "修改账户名",
                    label = "账户名",
                    initial = profile?.username ?: "",
                    placeholder = "2–20 位中文、字母、数字或 _ . -",
                    onConfirm = { v ->
                        val name = v.trim()
                        if (!Regex("^[\\p{L}\\p{N}_.-]{2,20}$").matches(name)) {
                            "账户名需为 2–20 位中文、字母、数字或 _ . -"
                        } else {
                            val p = userRepo.updateUsername(name)
                            if (p != null) {
                                onProfileChange(p)
                                onNotify("账户名已更新")
                            }
                            null
                        }
                    },
                    onDismiss = { showEditUsername = false },
                )
            }
            if (showChangePassword) {
                ChangePasswordDialog(
                    onConfirm = { old, new ->
                        if (userRepo.changePassword(old, new)) {
                            onNotify("登录密码已修改，下次登录请使用新密码")
                            null
                        } else {
                            "当前密码不正确"
                        }
                    },
                    onDismiss = { showChangePassword = false },
                )
            }
            if (showLogoutConfirm) {
                AlertDialog(
                    onDismissRequest = { showLogoutConfirm = false },
                    containerColor = Surface1,
                    title = { Text("退出登录", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
                    text = {
                        Text(
                            "退出后将回到登录界面，需要输入登录密码才能再次进入；本机保存的账户、头像、主题、NAS 与播放记录都会保留。",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showLogoutConfirm = false
                            onLogout()
                        }) { Text("退出登录", color = AccentCyan, fontWeight = FontWeight.Bold) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showLogoutConfirm = false }) { Text("取消", color = TextSecondary) }
                    },
                )
            }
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
