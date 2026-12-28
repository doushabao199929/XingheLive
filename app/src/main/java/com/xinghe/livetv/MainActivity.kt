package com.xinghe.livetv

import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.xinghe.livetv.data.user.AuthSession
import com.xinghe.livetv.data.user.UserRepository
import com.xinghe.livetv.ui.AuthScreen
import com.xinghe.livetv.ui.theme.XingheThemes
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val vm: LiveViewModel by viewModels()
    private var isInPip = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 顶栏颜色跟随主题（inkDeep → inkTop 渐变），状态栏图标随主题明暗切换
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        // v1.5.0：全屏 / 系统栏样式的同步改到「认证通过后的 Compose 内」（见 LiveApp 与 AuthScreen 的 LaunchedEffect）。
        // 这样在登录界面之前不会访问 vm（by viewModels() 是惰性创建），未登录时不初始化播放器、不播放直播。
        setContent {
            val userRepo = remember { UserRepository(applicationContext) }
            var profile by remember { mutableStateOf(userRepo.loadProfile()) }
            var unlocked by remember {
                mutableStateOf(
                    AuthSession.unlocked || (!AuthSession.forceLogin && (profile == null || !profile!!.requirePasswordOnLaunch))
                )
            }
            // v1.6.0：首次启动不强制注册 —— 没有本地账户时直接进入主界面（游客模式，不访问 vm 以外的任何认证界面）；
            // 用户可随时在「设置 → 个人设置 → 设置账户与密码」进入创建页（创建页也提供「暂不设置，直接进入」）。
            var showCreateAccount by remember { mutableStateOf(false) }
            val current = profile
            if (current != null && !unlocked) {
                // 已设置账户，且「进入应用的密码」开启 / 刚退出登录：先显示登录验证页
                AuthScreen(
                    profile = current,
                    repo = userRepo,
                    onAuthed = { p -> profile = p; unlocked = true },
                    onResetAccount = { profile = null; unlocked = true },
                )
            } else if (showCreateAccount) {
                // 从设置入口进入的「创建本地账户」页（非强制，可取消后直接进入主界面）
                AuthScreen(
                    profile = null,
                    repo = userRepo,
                    onAuthed = { p -> profile = p; unlocked = true; showCreateAccount = false },
                    onResetAccount = {},
                    onCancel = { showCreateAccount = false },
                )
            } else {
                LiveApp(
                    vm = vm,
                    profile = current,
                    userRepo = userRepo,
                    onProfileChange = { p -> profile = p },
                    onCreateAccount = { showCreateAccount = true },
                    onLogout = {
                        // 退出登录：回到登录界面；recreate() 会重建 Activity（新 ViewModel，旧播放器 onCleared 释放）
                        AuthSession.unlocked = false
                        AuthSession.forceLogin = true
                        recreate()
                    },
                )
            }
        }
    }

    /** 认证通过后的 Compose 层按 vm 状态调用：浅色主题（樱花粉 / 薰衣草紫）深色状态栏图标，深色主题浅色图标。 */
    fun syncSystemBarStyle(themeId: String) {
        applySystemBarStyle(XingheThemes.byId(themeId).isLight)
    }

    /** 认证通过后的 Compose 层按 vm 状态调用：全屏隐藏系统栏并横屏，退出全屏恢复。 */
    fun syncFullscreen(fullscreen: Boolean) {
        applyFullscreen(fullscreen)
    }

    private fun applySystemBarStyle(lightTheme: Boolean) {
        // 顶栏颜色跟随主题：浅色主题（如樱花粉）用深色状态栏图标，深色主题用浅色图标。
        if (lightTheme) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            )
        }
    }

    private fun applyFullscreen(fullscreen: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    /** 尝试进入画中画（需要正在播放且设备支持）。 */
    fun tryEnterPip() {
        if (isInPip) return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val s = vm.state.value
        // 直播或点播（本地 / NAS 视频）正在播放时都可以进入画中画
        if (!s.playing && !s.vod.playing) return
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(pipAspectRatio(s.videoWidth, s.videoHeight))
            .build()
        try {
            enterPictureInPictureMode(params)
        } catch (_: Exception) {
            // 个别系统/厂商 ROM 可能拒绝进入画中画，忽略即可。
        }
    }

    private fun pipAspectRatio(width: Int, height: Int): Rational {
        if (width <= 0 || height <= 0) return Rational(16, 9)
        val raw = width.toFloat() / height.toFloat()
        val clamped = raw.coerceIn(0.42f, 2.39f)
        return if (clamped == raw) {
            Rational(width, height)
        } else {
            Rational((clamped * 1000).toInt(), 1000)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // 用户按 Home / 切换应用时，如果正在播放则自动进入画中画继续观看。
        val cur = vm.state.value
        if (!isInPip && (cur.playing || cur.vod.playing)) {
            tryEnterPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPip = isInPictureInPictureMode
        vm.setPipMode(isInPictureInPictureMode)
    }

    override fun onStart() {
        super.onStart()
        // 回到前台：恢复被后台暂停的实时翻译语音识别（如仍开启）。
        vm.onAppForeground()
    }

    override fun onStop() {
        super.onStop()
        // 退到后台（非画中画）时暂停播放，避免后台耗电与流量。
        if (!isInPip) {
            vm.onAppBackground()
        }
    }
}
