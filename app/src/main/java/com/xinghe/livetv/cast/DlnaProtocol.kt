package com.xinghe.livetv.cast

import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URL
import javax.xml.parsers.DocumentBuilderFactory

/**
 * DLNA / UPnP AVTransport 用到的纯文本协议工具：XML 转义、DIDL-Lite 元数据、
 * SOAP 信封与设备描述解析。不依赖 Android API，可直接在 JVM 单元测试里验证。
 */
object DlnaProtocol {
    const val AV_TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:1"
    private const val DIDL_NS = "urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/"

    /** XML 文本 / 属性转义，避免标题或地址中的 & < > " ' 破坏报文。 */
    fun escapeXml(value: String): String = buildString(value.length + 16) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    /** 根据直播地址推断投屏时告诉电视的 MIME 类型。 */
    fun guessMime(url: String): String {
        val path = url.substringBefore('#').substringBefore('?').lowercase()
        return when {
            path.endsWith(".m3u8") || path.endsWith(".m3u") || path.contains(".m3u8") ->
                "application/vnd.apple.mpegurl"
            path.endsWith(".mpd") -> "application/dash+xml"
            path.endsWith(".webm") -> "video/webm"
            path.endsWith(".mkv") -> "video/x-matroska"
            path.endsWith(".ts") -> "video/mp2t"
            path.endsWith(".mp3") -> "audio/mpeg"
            path.endsWith(".aac") -> "audio/aac"
            path.endsWith(".flv") -> "video/x-flv"
            else -> "video/mp4"
        }
    }

    /**
     * 构建 SetAVTransportURI 需要的 DIDL-Lite 元数据（最小可用集）。
     * 很多电视靠其中的 title / class / res URL 来识别并播放。
     */
    fun buildDidlLite(title: String, url: String): String {
        val safeTitle = escapeXml(title.ifBlank { "星屿小电视" })
        val safeUrl = escapeXml(url)
        val mime = guessMime(url)
        val upnpClass = if (mime.startsWith("audio/")) "object.item.audioItem" else "object.item.videoItem"
        return "<DIDL-Lite xmlns=\"$DIDL_NS\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
            "xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
            "<item id=\"0\" parentID=\"-1\" restricted=\"1\">" +
            "<dc:title>$safeTitle</dc:title>" +
            "<upnp:class>$upnpClass</upnp:class>" +
            "<res protocolInfo=\"http-get:*:$mime:*\">$safeUrl</res>" +
            "</item></DIDL-Lite>"
    }

    /** 构建 SOAP 1.1 信封；[argumentsXml] 是动作参数（InstanceID 等）。 */
    fun buildSoapEnvelope(serviceType: String, action: String, argumentsXml: String): String =
        "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
            "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
            "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
            "<s:Body><u:$action xmlns:u=\"${escapeXml(serviceType)}\">$argumentsXml</u:$action></s:Body>" +
            "</s:Envelope>"

    /** SetAVTransportURI 动作的完整参数 XML（已对 URL 与元数据做转义）。 */
    fun buildSetAvTransportUriArgs(url: String, title: String): String =
        "<InstanceID>0</InstanceID>" +
            "<CurrentURI>${escapeXml(url)}</CurrentURI>" +
            "<CurrentURIMetaData>${escapeXml(buildDidlLite(title, url))}</CurrentURIMetaData>"

    /** 从 SOAP 响应 / UPnP 错误体中提取播放状态或错误码，仅用于诊断提示。 */
    fun extractTransportState(soapResponse: String): String? =
        Regex("<CurrentTransportState>([^<]+)</CurrentTransportState>")
            .find(soapResponse)?.groupValues?.getOrNull(1)?.trim()

    fun extractUpnpErrorCode(soapResponse: String): Int? =
        Regex("<errorCode>(\\d+)</errorCode>").find(soapResponse)?.groupValues?.getOrNull(1)?.toIntOrNull()

    fun extractUpnpErrorDescription(soapResponse: String): String? =
        Regex("<errorDescription>([^<]+)</errorDescription>").find(soapResponse)?.groupValues?.getOrNull(1)?.trim()

    /**
     * 解析设备描述 XML，找到 AVTransport 服务控制地址。
     *
     * 解析规则：优先取最外层 `<device>` 的 friendlyName / modelName / manufacturer；
     * 服务遍历所有 `<service>`，挑出 serviceType 含 `:service:AVTransport:` 且 controlURL 非空的那个。
     * 没有 AVTransport 的设备（如纯 MediaServer）返回 null。
     *
     * 描述 XML 来自局域网里的不可信设备：禁用 DOCTYPE / 外部实体，避免 XXE。
     */
    fun parseDeviceDescription(xml: String, location: String): CastDevice? {
        return try {
            val factory = DocumentBuilderFactory.newInstance()
            factory.isNamespaceAware = true
            runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { factory.isXIncludeAware = false }
            runCatching { factory.isExpandEntityReferences = false }
            val builder = factory.newDocumentBuilder()
            val doc = builder.parse(InputSource(StringReader(xml)))

            fun firstText(tag: String, scope: Element? = null): String {
                val nodes = if (scope != null) {
                    scope.getElementsByTagNameNS("*", tag)
                } else {
                    doc.getElementsByTagNameNS("*", tag)
                }
                for (i in 0 until nodes.length) {
                    val text = nodes.item(i)?.textContent?.trim().orEmpty()
                    if (text.isNotEmpty()) return text
                }
                return ""
            }

            // 最外层 device 的 friendlyName 可以带有多层嵌套；上面的 firstText 已按文档顺序取第一个非空值。
            val services = doc.getElementsByTagNameNS("*", "service")
            var controlUrl: String? = null
            var serviceType = AV_TRANSPORT
            for (i in 0 until services.length) {
                val svc = services.item(i) as? Element ?: continue
                val type = firstText("serviceType", svc)
                if (!type.contains(":service:AVTransport:", ignoreCase = true)) continue
                val cu = firstText("controlURL", svc)
                if (cu.isNotBlank()) {
                    controlUrl = cu
                    serviceType = type.ifBlank { AV_TRANSPORT }
                    break
                }
            }
            val rawControl = controlUrl ?: return null

            val absoluteControl = try {
                URL(URL(location), rawControl).toString()
            } catch (_: Exception) {
                return null
            }
            val udn = firstText("UDN").ifBlank { location }
            CastDevice(
                udn = udn,
                friendlyName = firstText("friendlyName").ifBlank { "未命名设备" },
                modelName = firstText("modelName"),
                manufacturer = firstText("manufacturer"),
                location = location,
                controlUrl = absoluteControl,
                serviceType = serviceType,
            )
        } catch (_: Throwable) {
            null
        }
    }
}
