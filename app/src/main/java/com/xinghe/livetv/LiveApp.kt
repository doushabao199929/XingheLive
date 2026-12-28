package com.xinghe.livetv

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xinghe.livetv.data.vod.HomeTab
import com.xinghe.livetv.data.vod.NasServer
import com.xinghe.livetv.ui.AddNasSheet
import com.xinghe.livetv.data.user.UserProfile
import com.xinghe.livetv.data.user.UserRepository
import com.xinghe.livetv.ui.AddSourceSheet
import com.xinghe.livetv.ui.CastDialog
import com.xinghe.livetv.ui.CATEGORY_ALL
import com.xinghe.livetv.ui.CATEGORY_FAV
import com.xinghe.livetv.ui.DeleteChannelDialog
import com.xinghe.livetv.ui.DeleteNasServerDialog
import com.xinghe.livetv.ui.LandscapeHome
import com.xinghe.livetv.ui.PlayerStage
import com.xinghe.livetv.ui.PortraitHome
import com.xinghe.livetv.ui.SettingsSheet
import com.xinghe.livetv.ui.ThemePickerDialog
import com.xinghe.livetv.ui.TranslateDialog
import com.xinghe.livetv.ui.theme.Ink
import com.xinghe.livetv.ui.theme.InkTop
import com.xinghe.livetv.ui.theme.ThemePatternLayer
import com.xinghe.livetv.ui.theme.XingheTheme
import kotlinx.coroutines.launch

/** 应用根 Composable：根据全屏 / 画中画 / 横竖屏切换不同形态。 */
@Composable
fun LiveApp(
    vm: LiveViewModel,
    profile: UserProfile?,
    userRepo: UserRepository,
    onProfileChange: (UserProfile) -> Unit,
    onCreateAccount: () -> Unit,
    onLogout: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
    val activity = context as? MainActivity
    val pipSupported = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
    val requestPip: () -> Unit = { activity?.tryEnterPip() }

    // v1.5.0：认证通过后才同步系统栏样式与全屏状态（登录页阶段不会创建 vm）
    LaunchedEffect(state.fullscreen) { activity?.syncFullscreen(state.fullscreen) }
    LaunchedEffect(state.themeId) { activity?.syncSystemBarStyle(state.themeId) }

    var selectedCategory by rememberSaveable { mutableStateOf(CATEGORY_ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var showTranslateDialog by rememberSaveable { mutableStateOf(false) }
    val openTranslate: () -> Unit = { showTranslateDialog = true }
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showCastDialog by rememberSaveable { mutableStateOf(false) }
    val openTheme: () -> Unit = { showThemeDialog = true }
    val openCast: () -> Unit = { showCastDialog = true }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // ── 本地视频与 NAS 影视：文件选择、媒体库权限、添加 NAS 弹层 ──
    var showAddNasSheet by rememberSaveable { mutableStateOf(false) }
    // 左上角「设置」入口打开的设置面板（外观主题 / 自动连播 / NAS 管理 / 本机媒体 / 关于）
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteNasId by rememberSaveable { mutableStateOf<String?>(null) }
    // 系统文件选择器（可多选视频）：返回的 Uri 由 ViewModel 申请持久读权限并读取时长等信息
    val pickLocalVideos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.addLocalDocuments(uris)
    }
    val onPickLocalFiles: () -> Unit = { pickLocalVideos.launch(arrayOf("video/*")) }
    val mediaPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_VIDEO
        else Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val mediaPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.onMediaPermissionResult(granted)
    }
    val onRequestMediaPermission: () -> Unit = {
        if (vm.state.value.local.hasPermission) vm.refreshLocalMedia() else mediaPermissionLauncher.launch(mediaPermission)
    }
    val onSelectTab: (HomeTab) -> Unit = { vm.setTab(it) }
    val onOpenAddNas: () -> Unit = { showAddNasSheet = true }
    val onDeleteNasServer: (NasServer) -> Unit = { pendingDeleteNasId = it.id }

    val categories = remember(state.channels) {
        listOf(CATEGORY_ALL, CATEGORY_FAV) +
            state.channels.map { it.group }.filter { it.isNotBlank() }.distinct()
    }

    LaunchedEffect(categories) {
        if (selectedCategory !in categories) selectedCategory = CATEGORY_ALL
    }

    val filteredChannels = remember(state.channels, state.favorites, selectedCategory, query) {
        val q = query.trim()
        state.channels.filter { ch ->
            val inCategory = when (selectedCategory) {
                CATEGORY_ALL -> true
                CATEGORY_FAV -> ch.id in state.favorites
                else -> ch.group == selectedCategory
            }
            inCategory && (
                q.isEmpty() ||
                    ch.name.contains(q, ignoreCase = true) ||
                    ch.group.contains(q, ignoreCase = true)
                )
        }
    }

    LaunchedEffect(pendingDeleteId, state.channels) {
        val id = pendingDeleteId
        if (id != null && state.channels.none { it.id == id }) {
            pendingDeleteId = null
        }
    }

    LaunchedEffect(pendingDeleteNasId, state.nas.servers) {
        val id = pendingDeleteNasId
        if (id != null && state.nas.servers.none { it.id == id }) {
            pendingDeleteNasId = null
        }
    }

    BackHandler(enabled = state.fullscreen) {
        vm.setFullscreen(false)
    }
    // NAS 目录浏览：返回键先回上一级目录，在起始目录时回到服务器列表
    BackHandler(enabled = !state.fullscreen && state.tab == HomeTab.NAS && state.nas.browsing) {
        vm.nasGoBack()
    }

    XingheTheme(themeId = state.themeId) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(InkTop, Ink, Ink))),
        ) {
            // 主题背景装饰（樱花粉主题的猫爪 / 草莓图案）。它在所有内容之下，
            // 会从页面留白和 15% 不透明度的右侧频道面板中透出来。
            ThemePatternLayer(modifier = Modifier.matchParentSize())

            // 一次性投屏提示（开始投屏 / 停止投屏 / 投屏失败回退本地播放）
            LaunchedEffect(state.cast.notice) {
                val notice = state.cast.notice ?: return@LaunchedEffect
                // 先显示完再消费：清空 notice 会让本 effect 重启并取消正在显示的 Snackbar
                snackbarHostState.showSnackbar(notice)
                vm.consumeCastNotice()
            }

            // 一次性提示：点播续播（「已从 12:34 继续播放」）
            LaunchedEffect(state.vod.notice) {
                val notice = state.vod.notice ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(notice)
                vm.consumeVodNotice()
            }
            // 一次性提示：本地视频（已添加 N 个视频 / 未授权说明 / 已移除）
            LaunchedEffect(state.local.notice) {
                val notice = state.local.notice ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(notice)
                vm.consumeLocalNotice()
            }
            // 一次性提示：NAS（已添加 / 已删除）
            LaunchedEffect(state.nas.notice) {
                val notice = state.nas.notice ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(notice)
                vm.consumeNasNotice()
            }

            when {
                state.pipMode -> PipContent(vm, state)

                state.fullscreen -> FullscreenContent(
                    vm = vm,
                    state = state,
                    onRequestPip = requestPip,
                    onOpenTranslate = openTranslate,
                    onOpenCast = openCast,
                )

                isLandscape -> LandscapeHome(
                    vm = vm,
                    state = state,
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it },
                    query = query,
                    onQueryChange = { query = it },
                    channels = filteredChannels,
                    onAddSource = { showAddSheet = true },
                    onDeleteRequest = { pendingDeleteId = it.id },
                    onRequestPip = requestPip,
                    onOpenTranslate = openTranslate,
                    onOpenTheme = openTheme,
                    onOpenCast = openCast,
                    onSelectTab = onSelectTab,
                    onPickLocalFiles = onPickLocalFiles,
                    onRequestMediaPermission = onRequestMediaPermission,
                    onOpenAddNas = onOpenAddNas,
                    onDeleteNasServer = onDeleteNasServer,
                    onOpenSettings = { showSettings = true },
                )

                else -> PortraitHome(
                    vm = vm,
                    state = state,
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it },
                    query = query,
                    onQueryChange = { query = it },
                    channels = filteredChannels,
                    onAddSource = { showAddSheet = true },
                    onDeleteRequest = { pendingDeleteId = it.id },
                    onRequestPip = requestPip,
                    onOpenTranslate = openTranslate,
                    onOpenTheme = openTheme,
                    onOpenCast = openCast,
                    onSelectTab = onSelectTab,
                    onPickLocalFiles = onPickLocalFiles,
                    onRequestMediaPermission = onRequestMediaPermission,
                    onOpenAddNas = onOpenAddNas,
                    onDeleteNasServer = onDeleteNasServer,
                    onOpenSettings = { showSettings = true },
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(12.dp),
            )

            if (showTranslateDialog) {
                TranslateDialog(
                    vm = vm,
                    t = state.translate,
                    onDismiss = { showTranslateDialog = false },
                )
            }

            if (showThemeDialog) {
                ThemePickerDialog(
                    themeId = state.themeId,
                    onSelect = { vm.setTheme(it) },
                    onDismiss = { showThemeDialog = false },
                )
            }

            if (showCastDialog) {
                CastDialog(
                    vm = vm,
                    cast = state.cast,
                    currentChannelName = state.currentChannel?.name,
                    onDismiss = { showCastDialog = false },
                )
            }

            if (showAddSheet) {
                AddSourceSheet(
                    vm = vm,
                    onDismiss = { showAddSheet = false },
                    onNotify = { message ->
                        scope.launch { snackbarHostState.showSnackbar(message) }
                    },
                )
            }

            if (showAddNasSheet) {
                AddNasSheet(vm = vm, onDismiss = { showAddNasSheet = false })
            }

            if (showSettings) {
                SettingsSheet(
                    vm = vm,
                    state = state,
                    onDismiss = { showSettings = false },
                    onOpenNasManager = {
                        showSettings = false
                        vm.exitNasBrowse()
                        vm.setTab(HomeTab.NAS)
                    },
                    onNotify = { message ->
                        scope.launch { snackbarHostState.showSnackbar(message) }
                    },
                    profile = profile,
                    userRepo = userRepo,
                    onProfileChange = onProfileChange,
                    onCreateAccount = onCreateAccount,
                    onLogout = onLogout,
                )
            }

            val nasVictim = pendingDeleteNasId?.let { id -> state.nas.servers.firstOrNull { it.id == id } }
            if (nasVictim != null) {
                DeleteNasServerDialog(
                    server = nasVictim,
                    onConfirm = {
                        vm.removeNasServer(nasVictim.id)
                        pendingDeleteNasId = null
                    },
                    onDismiss = { pendingDeleteNasId = null },
                )
            }

            val victim = pendingDeleteId?.let { id -> state.channels.firstOrNull { it.id == id } }
            if (victim != null) {
                DeleteChannelDialog(
                    channel = victim,
                    onConfirm = {
                        vm.removeCustomChannel(victim.id)
                        pendingDeleteId = null
                    },
                    onDismiss = { pendingDeleteId = null },
                )
            }
        }
    }
}

/** 画中画模式：只显示纯播放画面，不显示任何控件。 */
@Composable
private fun PipContent(vm: LiveViewModel, state: LiveUiState) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        PlayerStage(
            vm = vm,
            state = state,
            modifier = Modifier.fillMaxSize(),
            isFullscreen = true,
            onRequestPip = {},
            onOpenTranslate = {},
            onOpenCast = {},
        )
    }
}

/** 全屏播放模式：播放器铺满整个屏幕，浮层控制条自动显隐。 */
@Composable
private fun FullscreenContent(
    vm: LiveViewModel,
    state: LiveUiState,
    onRequestPip: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenCast: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        PlayerStage(
            vm = vm,
            state = state,
            modifier = Modifier.fillMaxSize(),
            isFullscreen = true,
            onRequestPip = onRequestPip,
            onOpenTranslate = onOpenTranslate,
            onOpenCast = onOpenCast,
        )
    }
}
