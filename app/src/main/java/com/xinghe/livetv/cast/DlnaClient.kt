package com.xinghe.livetv.cast

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** DLNA 投屏控制失败：携带可展示的中文说明与 UPnP 错误码（如有）。 */
class DlnaException(
    message: String,
    val upnpErrorCode: Int? = null,
) : IOException(message)

/**
 * UPnP AVTransport SOAP 控制客户端：把直播地址交给 DLNA 渲染器并控制播放 / 暂停 / 停止。
 *
 * 所有方法都是阻塞的网络调用，请在 IO 线程使用。
 */
class DlnaClient(private val device: CastDevice) {

    /** 把直播地址设置到设备上（只是设置，不自动开始播放）。 */
    fun setAvTransportUri(url: String, title: String) {
        soap("SetAVTransportURI", DlnaProtocol.buildSetAvTransportUriArgs(url, title))
    }

    fun play() = soap("Play", "<InstanceID>0</InstanceID><Speed>1</Speed>")

    fun pause() = soap("Pause", "<InstanceID>0</InstanceID>")

    fun stop() = soap("Stop", "<InstanceID>0</InstanceID>")

    /** 查询当前传输状态（PLAYING / PAUSED_PLAYBACK / STOPPED / TRANSITIONING / NO_MEDIA_PRESENT）。 */
    fun getTransportState(): String? = DlnaProtocol.extractTransportState(
        soap("GetTransportInfo", "<InstanceID>0</InstanceID>")
    )

    /** 一步到位：设置地址 → 开始播放。 */
    fun cast(url: String, title: String) {
        // 若设备之前处于其它状态，先尝试停止以便干净地切换媒体；失败不致命，继续设置。
        runCatching { stop() }
        setAvTransportUri(url, title)
        play()
    }

    /** 停止投屏并清空设备上的媒体（用于"停止投屏"）。 */
    fun stopAndDetach() {
        runCatching { stop() }
    }

    private fun soap(action: String, argumentsXml: String): String {
        val body = DlnaProtocol.buildSoapEnvelope(device.serviceType, action, argumentsXml)
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(device.controlUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 8000
                doOutput = true
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
                setRequestProperty("SOAPAction", "\"${device.serviceType}#$action\"")
                setRequestProperty("Accept", "text/xml, application/xml")
                setRequestProperty("User-Agent", "XingheLive/1.2 UPnP/1.0 DLNADOC/1.50")
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val response = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.use { it.readBytes().toString(Charsets.UTF_8) }
                .orEmpty()
            if (code !in 200..299) {
                val upnpCode = DlnaProtocol.extractUpnpErrorCode(response)
                val upnpDesc = DlnaProtocol.extractUpnpErrorDescription(response)
                throw DlnaException(
                    message = "电视返回错误（HTTP $code" +
                        (upnpCode?.let { "，UPnP $it" } ?: "") +
                        (upnpDesc?.let { "：$it" } ?: "") + "）",
                    upnpErrorCode = upnpCode,
                )
            }
            return response
        } catch (e: DlnaException) {
            throw e
        } catch (e: IOException) {
            throw DlnaException("连接投屏设备失败：${e.message ?: "网络异常"}")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
