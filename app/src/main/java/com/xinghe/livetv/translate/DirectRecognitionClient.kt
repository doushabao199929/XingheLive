package com.xinghe.livetv.translate

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.util.Log

/**
 * 直接绑定系统语音识别服务（[RecognitionService]）的轻量客户端。
 *
 * 背景：在 Android 11+ 上，[SpeechRecognizer.createSpeechRecognizer] 只会使用“默认语音识别服务”
 * （系统设置 secure `voice_recognition_service`）。部分国产平板/手机（如小米平板）出厂并未配置该项，
 * 系统里明明有可用的识别服务（例如小米小爱语音引擎），但 SpeechRecognizer 会直接报
 * “no selected voice recognition service” 而无法启动。
 *
 * 这里改为自己通过 `bindService` 绑定系统里已导出的识别服务，并用原始 Binder 事务调用它的
 * `startListening / cancel`（对应框架隐藏的 IRecognitionService AIDL，事务码自 Android 1.0 起保持稳定），
 * 服务回调通过自定义 [Binder] 接收后转成标准的 [RecognitionListener] 回调。
 * 这样无需用户或 adb 修改系统设置，也不需要任何隐藏 API / 反射。
 */
class DirectRecognitionClient(context: Context) {

    private val appContext: Context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var remote: IBinder? = null
    private var listener: RecognitionListener? = null
    private var pendingStart: Intent? = null
    private var bound = false
    private var destroyed = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (destroyed) {
                runCatching { appContext.unbindService(this) }
                bound = false
                return
            }
            remote = service
            val intent = pendingStart
            pendingStart = null
            if (intent != null) sendStart(intent)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            remote = null
            if (!destroyed) {
                main.post { listener?.onError(SpeechRecognizer.ERROR_SERVER) }
            }
        }

        override fun onBindingDied(name: ComponentName?) {
            remote = null
            if (!destroyed) {
                main.post { listener?.onError(SpeechRecognizer.ERROR_SERVER) }
            }
        }

        override fun onNullBinding(name: ComponentName?) {
            remote = null
            if (!destroyed) {
                main.post { listener?.onError(SpeechRecognizer.ERROR_SERVER) }
            }
        }
    }

    fun setListener(l: RecognitionListener?) {
        listener = l
    }

    fun startListening(intent: Intent) {
        if (destroyed) return
        val r = remote
        if (r != null && r.isBinderAlive) {
            sendStart(intent)
            return
        }
        val component = findService(appContext)
        if (component == null) {
            main.post { listener?.onError(SpeechRecognizer.ERROR_CLIENT) }
            return
        }
        pendingStart = intent
        if (!bound) {
            val bindIntent = Intent(RecognitionService.SERVICE_INTERFACE).setComponent(component)
            bound = try {
                appContext.bindService(bindIntent, connection, Context.BIND_AUTO_CREATE)
            } catch (t: Throwable) {
                Log.w(TAG, "bindService failed", t)
                false
            }
            if (!bound) {
                pendingStart = null
                main.post { listener?.onError(SpeechRecognizer.ERROR_CLIENT) }
            }
        }
    }

    fun cancel() {
        pendingStart = null
        val r = remote ?: return
        val data = Parcel.obtain()
        try {
            data.writeInterfaceToken(DESCRIPTOR_SERVICE)
            data.writeStrongBinder(callbackBinder)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Android 12+ AIDL: cancel(in IRecognitionListener listener, boolean isShutdown)
                data.writeBoolean(false)
            }
            r.transact(TRANSACTION_CANCEL, data, null, 0)
        } catch (t: Throwable) {
            Log.w(TAG, "cancel failed", t)
        } finally {
            data.recycle()
        }
    }

    fun destroy() {
        destroyed = true
        pendingStart = null
        runCatching { cancel() }
        if (bound) {
            runCatching { appContext.unbindService(connection) }
            bound = false
        }
        remote = null
        listener = null
    }

    private fun sendStart(intent: Intent) {
        val r = remote ?: return
        val data = Parcel.obtain()
        try {
            data.writeInterfaceToken(DESCRIPTOR_SERVICE)
            // in Intent recognizerIntent（可空类型：先写存在标志，再写 Parcelable）
            data.writeInt(1)
            intent.writeToParcel(data, 0)
            // in IRecognitionListener listener
            data.writeStrongBinder(callbackBinder)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Android 12+ AIDL: startListening(in Intent, in IRecognitionListener, in AttributionSource)
                val source = appContext.attributionSource
                data.writeInt(1) // AttributionSource 非空
                source.writeToParcel(data, 0)
            }
            val ok = r.transact(TRANSACTION_START_LISTENING, data, null, 0)
            if (!ok) {
                remote = null
                main.post { listener?.onError(SpeechRecognizer.ERROR_SERVER) }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "startListening failed", t)
            main.post { listener?.onError(SpeechRecognizer.ERROR_SERVER) }
        } finally {
            data.recycle()
        }
    }

    /** 服务回调：框架通过 IRecognitionListener 代理以 oneway 事务回调本 Binder。 */
    private val callbackBinder = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            when (code) {
                CB_READY_FOR_SPEECH -> {
                    data.enforceInterface(DESCRIPTOR_LISTENER)
                    val params = readBundleArg(data)
                    main.post { listener?.onReadyForSpeech(params) }
                    return true
                }
                CB_BEGINNING_OF_SPEECH -> {
                    data.enforceInterface(DESCRIPTOR_LISTENER)
                    main.post { listener?.onBeginningOfSpeech() }
                    return true
                }
                CB_RMS_CHANGED -> return true // 不需要音量回调，直接丢弃
                CB_BUFFER_RECEIVED -> return true
                CB_END_OF_SPEECH -> {
                    data.enforceInterface(DESCRIPTOR_LISTENER)
                    main.post { listener?.onEndOfSpeech() }
                    return true
                }
                CB_ERROR -> {
                    data.enforceInterface(DESCRIPTOR_LISTENER)
                    val error = data.readInt()
                    main.post { listener?.onError(error) }
                    return true
                }
                CB_RESULTS -> {
                    data.enforceInterface(DESCRIPTOR_LISTENER)
                    val results = readBundleArg(data)
                    main.post { listener?.onResults(results) }
                    return true
                }
                CB_PARTIAL_RESULTS -> {
                    data.enforceInterface(DESCRIPTOR_LISTENER)
                    val partial = readBundleArg(data)
                    main.post { listener?.onPartialResults(partial) }
                    return true
                }
                // Android 12+ 的分段识别 / 语种检测回调：本应用用不到，忽略。
                CB_SEGMENT_RESULTS -> return true
                CB_END_OF_SEGMENTED_SESSION -> return true
                CB_LANGUAGE_DETECTION -> return true
                CB_EVENT -> {
                    data.enforceInterface(DESCRIPTOR_LISTENER)
                    val eventType = data.readInt()
                    val params = readBundleArg(data)
                    main.post { listener?.onEvent(eventType, params) }
                    return true
                }
                else -> return super.onTransact(code, data, reply, flags)
            }
        }
    }

    companion object {
        private const val TAG = "XhDirectAsr"
        private const val DESCRIPTOR_SERVICE = "android.speech.IRecognitionService"
        private const val DESCRIPTOR_LISTENER = "android.speech.IRecognitionListener"

        // IRecognitionService 事务码（按 AIDL 方法声明顺序，从 1 开始）
        private const val TRANSACTION_START_LISTENING = 1
        private const val TRANSACTION_CANCEL = 3

        // IRecognitionListener 回调码
        private const val CB_READY_FOR_SPEECH = 1
        private const val CB_BEGINNING_OF_SPEECH = 2
        private const val CB_RMS_CHANGED = 3
        private const val CB_BUFFER_RECEIVED = 4
        private const val CB_END_OF_SPEECH = 5
        private const val CB_ERROR = 6
        private const val CB_RESULTS = 7
        private const val CB_PARTIAL_RESULTS = 8
        // 注意：Android 12 起在 onPartialResults 与 onEvent 之间插入了分段识别、语种检测三个回调，
        // onEvent 的事务码随之从 9 变为 12（见 AOSP IRecognitionListener.aidl）。这里只关心 1~8 与 12。
        private const val CB_SEGMENT_RESULTS = 9
        private const val CB_END_OF_SEGMENTED_SESSION = 10
        private const val CB_LANGUAGE_DETECTION = 11
        private const val CB_EVENT = 12

        /**
         * AIDL 生成代码对 Bundle 参数使用 writeTypedObject / readTypedObject：先写一个“是否存在”的 int，
         * 再写 Bundle 本体。这里手动按同样格式读取（Parcel.readBundle 读的是 writeBundle 的裸格式，会错位）。
         */
        private fun readBundleArg(data: Parcel): Bundle? {
            return if (data.readInt() != 0) Bundle.CREATOR.createFromParcel(data) else null
        }

        /** 查找系统里可用的语音识别服务（受 manifest 的 <queries> 声明影响）。 */
        fun findService(context: Context): ComponentName? {
            return try {
                val services = context.packageManager.queryIntentServices(
                    Intent(RecognitionService.SERVICE_INTERFACE), 0
                )
                services?.firstOrNull { it.serviceInfo?.enabled == true }?.serviceInfo?.let {
                    ComponentName(it.packageName, it.name)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "queryIntentServices failed", t)
                null
            }
        }

        /** 系统是否配置了“默认语音识别服务”（SpeechRecognizer 依赖它）。 */
        fun hasDefaultService(context: Context): Boolean {
            val value = try {
                android.provider.Settings.Secure.getString(
                    context.contentResolver, "voice_recognition_service"
                )
            } catch (t: Throwable) {
                null
            }
            return !value.isNullOrBlank()
        }
    }
}