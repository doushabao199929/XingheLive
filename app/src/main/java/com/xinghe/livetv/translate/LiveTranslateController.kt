package com.xinghe.livetv.translate

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.xinghe.livetv.data.TranslateLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 「实时翻译」界面状态。 */
data class TranslateState(
    val enabled: Boolean = false,
    val languageBcp47: String = TranslateLanguage.DEFAULT.bcp47,
    /** 状态提示：正在聆听… / 识别中… / 翻译中… / 出错提示 */
    val status: String = "",
    val isError: Boolean = false,
    /** 语音识别出的原文（电视节目语言） */
    val original: String = "",
    /** 必应翻译返回的中文译文 */
    val translated: String = "",
) {
    val language: TranslateLanguage get() = TranslateLanguage.fromBcp47(languageBcp47)
}

/**
 * 实时翻译控制器：系统语音识别（SpeechRecognizer）持续收听电视声音 → 识别成文字 →
 * 调用必应翻译（[BingTranslator]）翻译成简体中文 → 通过 [onState] 推送给界面叠加显示。
 *
 * 识别循环：一次识别结束（出结果或报错）后自动延迟重启，实现“持续字幕”；
 * 识别过程中先用中间结果（partial results）节流翻译，句末再对最终结果翻译一次。
 *
 * 所有公开方法都应在主线程调用（ViewModel 的普通方法即满足）。
 */
class LiveTranslateController(
    context: Context,
    private val scope: CoroutineScope,
    private val onState: (TranslateState) -> Unit,
    private val translator: BingTranslator = BingTranslator(),
) {

    private val appContext: Context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    private var state = TranslateState()
    private var recognizer: SpeechRecognizer? = null

    /**
     * 系统没有配置“默认语音识别服务”时（部分国产 ROM 出厂即如此），SpeechRecognizer 无法工作，
     * 此时改用 [DirectRecognitionClient] 直接绑定系统里已导出的识别服务。
     */
    private val useDirectClient: Boolean = !DirectRecognitionClient.hasDefaultService(appContext)
    private var directClient: DirectRecognitionClient? = null

    /** 用户已开启翻译、且当前处于前台（期望麦克风在听）。 */
    private var wantListening = false
    /** 退到后台时曾暂停监听，回到前台需恢复。 */
    private var suspendedByBackground = false
    private var destroyed = false

    private var errorStreak = 0
    private var lastPartialShown = ""
    private var lastTranslatedPartial = ""
    private var lastPartialTranslateAt = 0L
    private var translateJob: Job? = null
    private var restartRunnable: Runnable? = null

    // ───────────── 对外接口 ─────────────

    fun start(language: TranslateLanguage) {
        if (destroyed) return
        cancelRestart()
        translateJob?.cancel()
        lastPartialShown = ""
        lastTranslatedPartial = ""
        lastPartialTranslateAt = 0L
        errorStreak = 0
        suspendedByBackground = false

        emit(
            TranslateState(
                enabled = true,
                languageBcp47 = language.bcp47,
                status = "正在启动语音识别…",
            )
        )
        wantListening = true

        val hasService = SpeechRecognizer.isRecognitionAvailable(appContext) &&
            DirectRecognitionClient.findService(appContext) != null
        if (!hasService) {
            wantListening = false
            emit(state.copy(status = "本机没有可用的系统语音识别服务，无法开启实时翻译", isError = true))
            return
        }
        ensureRecognizer()
        doStartListening()
    }

    fun stop() {
        wantListening = false
        suspendedByBackground = false
        cancelRestart()
        translateJob?.cancel()
        translateJob = null
        cancelRecognizer()
        lastPartialShown = ""
        lastTranslatedPartial = ""
        emit(TranslateState(enabled = false, languageBcp47 = state.languageBcp47))
    }

    /** 切换识别语言；翻译开启中会立即用新语言重新开始识别。 */
    fun setLanguage(language: TranslateLanguage) {
        val target = language.bcp47
        if (state.languageBcp47 == target) return
        if (!state.enabled) {
            emit(state.copy(languageBcp47 = target))
            return
        }
        lastPartialShown = ""
        lastTranslatedPartial = ""
        lastPartialTranslateAt = 0L
        translateJob?.cancel()
        cancelRestart()
        cancelRecognizer()
        emit(
            state.copy(
                languageBcp47 = target,
                original = "",
                translated = "",
                status = "正在切换识别语言…",
                isError = false,
            )
        )
        if (wantListening) doStartListening()
    }

    /** 应用退到后台（非画中画）：暂停识别，保留开启状态，回前台后恢复。 */
    fun onAppBackground() {
        if (!state.enabled) return
        suspendedByBackground = wantListening
        wantListening = false
        cancelRestart()
        translateJob?.cancel()
        cancelRecognizer()
    }

    /** 应用回到前台：恢复被后台暂停的识别。 */
    fun onAppForeground() {
        if (!state.enabled || !suspendedByBackground || destroyed) {
            suspendedByBackground = false
            return
        }
        suspendedByBackground = false
        wantListening = true
        errorStreak = 0
        emit(state.copy(status = "正在聆听…", isError = false))
        ensureRecognizer()
        doStartListening()
    }

    fun release() {
        destroyed = true
        wantListening = false
        cancelRestart()
        translateJob?.cancel()
        translateJob = null
        destroyRecognizer()
    }

    // ───────────── 识别器管理 ─────────────

    private fun ensureRecognizer() {
        if (useDirectClient) {
            if (directClient == null) {
                directClient = DirectRecognitionClient(appContext).also { it.setListener(listener) }
            }
        } else {
            if (recognizer != null) return
            recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).also {
                it.setRecognitionListener(listener)
            }
        }
    }

    private fun recreateRecognizer() {
        destroyRecognizer()
        ensureRecognizer()
    }

    private fun cancelRecognizer() {
        runCatching { recognizer?.cancel() }
        runCatching { directClient?.cancel() }
    }

    private fun destroyRecognizer() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        runCatching { directClient?.destroy() }
        directClient = null
    }

    private fun doStartListening() {
        if (!wantListening || destroyed) return
        val speech = recognizer
        val direct = directClient
        if (speech == null && direct == null) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, state.languageBcp47)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, state.languageBcp47)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // 与系统 SpeechRecognizer 行为保持一致：告诉识别服务调用方包名
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
        }
        try {
            if (direct != null) direct.startListening(intent) else speech!!.startListening(intent)
        } catch (_: Exception) {
            // 个别 ROM 在识别器状态异常后需要重建实例才能继续。
            recreateRecognizer()
            scheduleRestart(500)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!wantListening || destroyed) return
        cancelRestart()
        val run = Runnable {
            restartRunnable = null
            if (!wantListening || destroyed) return@Runnable
            if (errorStreak >= 4) {
                // 连续出错时重建识别器再试。
                errorStreak = 0
                recreateRecognizer()
            }
            doStartListening()
        }
        restartRunnable = run
        main.postDelayed(run, delayMs)
    }

    private fun cancelRestart() {
        restartRunnable?.let { main.removeCallbacks(it) }
        restartRunnable = null
    }

    // ───────────── 识别回调 ─────────────

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!wantListening) return
            errorStreak = 0
            emit(state.copy(status = "正在聆听…", isError = false))
        }

        override fun onBeginningOfSpeech() {
            if (!wantListening) return
            lastPartialShown = ""
            emit(state.copy(status = "正在识别…", isError = false))
        }

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            if (!wantListening) return
            emit(state.copy(status = "识别中…"))
        }

        override fun onError(error: Int) {
            if (!wantListening || destroyed) return
            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    stopWithError("未获得麦克风权限，无法继续实时翻译。请点「译」按钮重新开启")
                }
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                -> {
                    // 没听清或一段时间静音：属于正常情况，直接开始下一轮。
                    scheduleRestart(220)
                }
                SpeechRecognizer.ERROR_CLIENT,
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                -> {
                    errorStreak++
                    scheduleRestart(500)
                }
                else -> {
                    // 网络错误 / 服务端错误 / 音频错误等：退避重试。
                    errorStreak++
                    if (errorStreak == 3) {
                        emit(state.copy(status = "语音识别异常，正在重试…", isError = false))
                    }
                    scheduleRestart(if (errorStreak >= 3) 1200 else 450)
                }
            }
        }

        override fun onResults(results: Bundle?) {
            if (!wantListening || destroyed) return
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                errorStreak = 0
                submitFinal(text)
            }
            scheduleRestart(260)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!wantListening || destroyed) return
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.trim().orEmpty()
            if (text.isNotEmpty()) onPartial(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun stopWithError(message: String) {
        wantListening = false
        cancelRestart()
        translateJob?.cancel()
        cancelRecognizer()
        emit(state.copy(status = message, isError = true))
    }

    // ───────────── 识别文本 → 翻译 ─────────────

    private fun onPartial(text: String) {
        if (text == lastPartialShown) return
        lastPartialShown = text
        errorStreak = 0
        emit(
            state.copy(
                original = text,
                status = if (state.isError) "正在聆听…" else state.status,
                isError = false,
            )
        )
        val now = System.currentTimeMillis()
        if (text.length >= MIN_PARTIAL_TRANSLATE_CHARS &&
            text != lastTranslatedPartial &&
            now - lastPartialTranslateAt >= PARTIAL_TRANSLATE_INTERVAL_MS
        ) {
            lastTranslatedPartial = text
            lastPartialTranslateAt = now
            launchTranslate(text)
        }
    }

    private fun submitFinal(text: String) {
        lastPartialShown = text
        lastTranslatedPartial = text
        lastPartialTranslateAt = System.currentTimeMillis()
        emit(state.copy(original = text, status = "正在翻译…", isError = false))
        launchTranslate(text)
    }

    private fun launchTranslate(text: String) {
        translateJob?.cancel()
        val language = state.language
        translateJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { translator.translate(text, language.bingCode, "zh-Hans") }
            }
            if (!state.enabled || !wantListening) return@launch
            result.onSuccess { translated ->
                emit(
                    state.copy(
                        original = text,
                        translated = translated,
                        status = if (wantListening) "正在聆听…" else state.status,
                        isError = false,
                    )
                )
            }.onFailure { e ->
                if (e is CancellationException) throw e
                emit(state.copy(status = e.message ?: "翻译失败，请稍后再试", isError = true))
            }
        }
    }

    private fun emit(next: TranslateState) {
        state = next
        onState(next)
    }

    companion object {
        /** 中间结果至少这么长才触发翻译，避免翻译半截单词。 */
        private const val MIN_PARTIAL_TRANSLATE_CHARS = 10
        /** 两次“中间结果翻译”的最小间隔，防止请求过密被必应限流。 */
        private const val PARTIAL_TRANSLATE_INTERVAL_MS = 1600L
    }
}