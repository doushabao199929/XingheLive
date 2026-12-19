package com.xinghe.livetv

import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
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
import com.xinghe.livetv.ui.AddSourceSheet
import com.xinghe.livetv.ui.CastDialog
import com.xinghe.livetv.ui.CATEGORY_ALL
import com.xinghe.livetv.ui.CATEGORY_FAV
import com.xinghe.livetv.ui.DeleteChannelDialog
import com.xinghe.livetv.ui.LandscapeHome
import com.xinghe.livetv.ui.PlayerStage
import com.xinghe.livetv.ui.PortraitHome
import com.xinghe.livetv.ui.ThemePickerDialog
import com.xinghe.livetv.ui.TranslateDialog
import com.xinghe.livetv.ui.theme.Ink
import com.xinghe.livetv.ui.theme.InkTop
import com.xinghe.livetv.ui.theme.ThemePatternLayer
import com.xinghe.livetv.ui.theme.XingheTheme
import kotlinx.coroutines.launch

/** 应用根 Composable：根据全屏 / 画中画 / 横竖屏切换不同形态。 */
@Composable
fun LiveApp(vm: LiveViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
    val activity = context as? MainActivity
    val pipSupported = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
    val requestPip: () -> Unit = { activity?.tryEnterPip() }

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

    BackHandler(enabled = state.fullscreen) {
        vm.setFullscreen(false)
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
