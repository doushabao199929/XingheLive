package com.xinghe.livetv.cast

import android.content.Context
import android.net.wifi.WifiManager
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.URL

/**
 * 通过 SSDP（UPnP 的局域网设备发现协议）查找同一 Wi-Fi / 局域网内的 DLNA 媒体渲染器。
 *
 * 流程：
 *  1. 向组播地址 239.255.255.250:1900 发送 M-SEARCH（MediaRenderer:1 与 ssdp:all）；
 *  2. 在超时窗口内收集单播响应，取出其中的 LOCATION 设备描述地址；
 *  3. 拉取设备描述 XML，筛出带 AVTransport 服务的设备（真正的可投屏设备）。
 *
 * 全程只用标准 Java Socket / HttpURLConnection，不引入第三方库。
 */
object SsdpDiscovery {
    private const val TAG = "XingheCast"
    private const val SSDP_ADDRESS = "239.255.255.250"
    private const val SSDP_PORT = 1900
    private const val DEFAULT_TIMEOUT_MS = 3800L
    private const val MAX_DESCRIPTION_BYTES = 512 * 1024
    private const val MAX_RESPONSE_BYTES = 64 * 1024

    private val SEARCH_TARGETS = listOf(
        "urn:schemas-upnp-org:device:MediaRenderer:1",
        "ssdp:all",
    )

    /** SSDP 响应里我们关心的字段。 */
    internal data class SsdpHit(val location: String, val usn: String, val st: String)

    /**
     * 发现局域网内可投屏的设备。会阻塞调用线程直到超时窗口结束，
     * 所以必须在 IO 线程调用（内部已 `withContext(Dispatchers.IO)`）。
     *
     * @param timeoutMs 收集 SSDP 响应的时长，默认约 3.8 秒。
     * @return 去重后的设备列表（可能为空，不会抛异常）。
     */
    suspend fun discover(context: Context, timeoutMs: Long = DEFAULT_TIMEOUT_MS): List<CastDevice> =
        withContext(Dispatchers.IO) {
            val multicastLock = acquireMulticastLock(context)
            val sockets = ArrayList<MulticastSocket>()
            try {
                val interfaces = localMulticastInterfaces()
                for (ni in interfaces) {
                    runCatching {
                        val s = MulticastSocket(null)
                        s.reuseAddress = true
                        s.bind(InetSocketAddress(0))
                        s.soTimeout = 180
                        s.networkInterface = ni
                        s.timeToLive = 4
                        sockets += s
                    }
                }
                // 没有任何可用组播接口时退回默认网络
                if (sockets.isEmpty()) {
                    runCatching {
                        val s = MulticastSocket(null)
                        s.reuseAddress = true
                        s.bind(InetSocketAddress(0))
                        s.soTimeout = 180
                        sockets += s
                    }
                }
                if (sockets.isEmpty()) {
                    Log.w(TAG, "discover: no usable multicast sockets (interfaces=${interfaces.map { it.name }})")
                    return@withContext emptyList()
                }
                Log.d(TAG, "discover: sockets=${sockets.size}, interfaces=${interfaces.map { it.name }}")

                val group = InetAddress.getByName(SSDP_ADDRESS)
                val requestBytes = SEARCH_TARGETS.map { buildSearchRequest(it) }
                val hits = LinkedHashMap<String, SsdpHit>() // key: location + st，避免重复
                val start = SystemClock.elapsedRealtime()
                val deadline = start + timeoutMs.coerceAtLeast(800L)
                var nextSendAt = start
                var rounds = 0
                val buffer = ByteArray(4096)

                while (SystemClock.elapsedRealtime() < deadline) {
                    val now = SystemClock.elapsedRealtime()
                    if (rounds < 3 && now >= nextSendAt) {
                        for (s in sockets) {
                            for (bytes in requestBytes) {
                                runCatching {
                                    s.send(DatagramPacket(bytes, bytes.size, group, SSDP_PORT))
                                }
                            }
                        }
                        rounds++
                        nextSendAt = now + 900
                    }
                    for (s in sockets) {
                        try {
                            val packet = DatagramPacket(buffer, buffer.size)
                            s.receive(packet)
                            val text = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                            val hit = parseSsdpResponse(text)
                            Log.d(TAG, "rx ${packet.length}B from ${packet.address?.hostAddress}:${packet.port} -> hit=${hit != null} loc=${hit?.location} st=${hit?.st}")
                            if (hit == null) continue
                            hits.putIfAbsent(hit.location + "|" + hit.st, hit)
                        } catch (_: java.net.SocketTimeoutException) {
                            // 这个 socket 本轮没收到，继续轮询其它 socket
                        } catch (_: IOException) {
                            // 单个 socket 出错不影响整体发现
                        }
                    }
                }
                if (hits.isEmpty()) {
                    Log.d(TAG, "discover: no SSDP hits in ${timeoutMs}ms (rounds=$rounds)")
                    return@withContext emptyList()
                }
                Log.d(TAG, "discover: hits=${hits.size} -> ${hits.values.map { it.location }}")

                // 并行拉取设备描述并筛出带 AVTransport 的设备
                val devices = coroutineScope {
                    hits.values.map { hit ->
                        async {
                            runCatching { fetchDeviceDescription(hit.location) }.getOrNull()
                        }
                    }.awaitAll()
                }
                devices.filterNotNull()
                    .distinctBy { it.udn }
                    .sortedBy { it.displayName.lowercase() }
                    .also { Log.d(TAG, "discover: devices=${it.map { d -> d.displayName }}") }
            } catch (t: Throwable) {
                Log.w(TAG, "discover failed: ${t.javaClass.simpleName}: ${t.message}")
                emptyList()
            } finally {
                for (s in sockets) runCatching { s.close() }
                runCatching { multicastLock?.release() }
            }
        }

    /** M-SEARCH 请求报文。MX 给设备留的响应延迟；MAN 固定格式。 */
    private fun buildSearchRequest(st: String): ByteArray {
        val msg = buildString {
            append("M-SEARCH * HTTP/1.1\r\n")
            append("HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n")
            append("MAN: \"ssdp:discover\"\r\n")
            append("MX: 1\r\n")
            append("ST: $st\r\n")
            append("\r\n")
        }
        return msg.toByteArray(Charsets.UTF_8)
    }

    /** 解析一条 SSDP 响应；不是有效响应或与投屏无关时返回 null。 */
    internal fun parseSsdpResponse(text: String): SsdpHit? {
        if (!text.startsWith("HTTP/1.1 200", ignoreCase = true) && !text.startsWith("HTTP/1.0 200", ignoreCase = true)) {
            return null
        }
        val headers = HashMap<String, String>()
        for (line in text.lineSequence().drop(1)) {
            val idx = line.indexOf(':')
            if (idx <= 0) continue
            val key = line.substring(0, idx).trim().lowercase()
            val value = line.substring(idx + 1).trim()
            if (key.isNotEmpty()) headers[key] = value
        }
        val location = headers["location"] ?: return null
        if (!location.startsWith("http://", ignoreCase = true)) return null
        val st = headers["st"].orEmpty()
        val usn = headers["usn"].orEmpty()
        val relevant = st.contains("MediaRenderer", ignoreCase = true) ||
            usn.contains("MediaRenderer", ignoreCase = true) ||
            st.contains("AVTransport", ignoreCase = true) ||
            st.equals("upnp:rootdevice", ignoreCase = true) ||
            st.equals("ssdp:all", ignoreCase = true) ||
            st.isBlank()
        if (!relevant) return null
        return SsdpHit(location = location, usn = usn, st = st.ifBlank { usn })
    }

    /** 拉取设备描述 XML 并解析成 [CastDevice]；不是可投屏设备时返回 null。 */
    internal fun fetchDeviceDescription(location: String): CastDevice? {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(location).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 3000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "text/xml, application/xml, */*")
                setRequestProperty("User-Agent", "XingheLive/1.2 UPnP/1.0 DLNADOC/1.50")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                Log.d(TAG, "desc $location -> HTTP $code")
                return null
            }
            val bytes = conn.inputStream.use { readLimited(it, MAX_DESCRIPTION_BYTES) }
            val xml = String(bytes, Charsets.UTF_8)
            val device = DlnaProtocol.parseDeviceDescription(xml, location)
            Log.d(TAG, "desc $location -> ${bytes.size}B, device=${device?.displayName}, control=${device?.controlUrl}")
            return device
        } catch (t: Throwable) {
            Log.d(TAG, "desc $location failed: ${t.javaClass.simpleName}: ${t.message}")
            return null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun readLimited(input: java.io.InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) throw IOException("response too large")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** 有 IPv4 地址、处于启用状态、支持组播的物理/虚拟接口（Wi-Fi、热点、以太网等）。 */
    private fun localMulticastInterfaces(): List<NetworkInterface> {
        return try {
            java.util.Collections.list(NetworkInterface.getNetworkInterfaces())
                .filter { ni ->
                    runCatching {
                        ni.isUp && !ni.isLoopback && ni.supportsMulticast() &&
                            ni.inetAddresses.toList().any { it is java.net.Inet4Address && !it.isLoopbackAddress }
                    }.getOrDefault(false)
                }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /** Android 上接收 / 发送组播通常需要 MulticastLock；拿不到锁也继续尝试。 */
    private fun acquireMulticastLock(context: Context): WifiManager.MulticastLock? {
        return try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifi?.createMulticastLock("xinghe_cast_discovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Throwable) {
            null
        }
    }
}
