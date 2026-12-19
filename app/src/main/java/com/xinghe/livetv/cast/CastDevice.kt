package com.xinghe.livetv.cast

/** 局域网内发现的一台 DLNA/UPnP 媒体渲染器（电视、投影仪、盒子等）。 */
data class CastDevice(
    /** 设备唯一标识（description 里的 UDN，缺失时退回描述地址）。 */
    val udn: String,
    /** 展示给用户的名字（friendlyName）。 */
    val friendlyName: String,
    val modelName: String = "",
    val manufacturer: String = "",
    /** 设备描述 XML 的绝对地址。 */
    val location: String,
    /** AVTransport 控制接口的绝对地址。 */
    val controlUrl: String,
    /** AVTransport 服务类型（用于拼 SOAPAction），通常为 :service:AVTransport:1。 */
    val serviceType: String = DlnaProtocol.AV_TRANSPORT,
) {
    val id: String get() = udn.ifBlank { controlUrl }

    /** 设备名的稳妥回退，避免空名字出现在界面上。 */
    val displayName: String
        get() = friendlyName.trim().ifBlank { "未命名设备" }
}
