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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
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

        // 全屏状态变化 → 隐藏/显示系统栏 + 横屏/恢复方向
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state
                    .map { it.fullscreen }
                    .distinctUntilChanged()
                    .collect { fullscreen -> applyFullscreen(fullscreen) }
            }
        }

        // 主题变化 → 浅色主题（樱花粉）使用深色系统栏图标，深色主题使用浅色图标
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state
                    .map { it.themeId }
                    .distinctUntilChanged()
                    .collect { themeId -> applySystemBarStyle(XingheThemes.byId(themeId).isLight) }
            }
        }

        setContent {
            LiveApp(vm)
        }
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
