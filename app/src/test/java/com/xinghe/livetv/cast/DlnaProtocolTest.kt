package com.xinghe.livetv.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DlnaProtocolTest {

    @Test
    fun `escapeXml escapes the five special characters`() {
        assertEquals(
            "Tom &amp; Jerry &lt;3 &quot;live&quot; &apos;tv&apos; &gt;",
            DlnaProtocol.escapeXml("Tom & Jerry <3 \"live\" 'tv' >"),
        )
    }

    @Test
    fun `guessMime detects hls dash and progressive streams`() {
        assertEquals("application/vnd.apple.mpegurl", DlnaProtocol.guessMime("https://a.b/live/cctv13.m3u8?token=x"))
        assertEquals("application/dash+xml", DlnaProtocol.guessMime("https://a.b/live/manifest.mpd"))
        assertEquals("video/mp4", DlnaProtocol.guessMime("https://a.b/live/stream.mp4"))
        assertEquals("video/mp4", DlnaProtocol.guessMime("https://a.b/live/channel?id=1"))
    }

    @Test
    fun `didl lite contains escaped title and url and video class`() {
        val didl = DlnaProtocol.buildDidlLite("CCTV & 新闻 <1>", "https://a.b/live.m3u8?x=1&y=2")
        assertTrue(didl.contains("<dc:title>CCTV &amp; 新闻 &lt;1&gt;</dc:title>"))
        assertTrue(didl.contains("https://a.b/live.m3u8?x=1&amp;y=2"))
        assertTrue(didl.contains("object.item.videoItem"))
        assertTrue(didl.contains("protocolInfo=\"http-get:*:application/vnd.apple.mpegurl:*\""))
    }

    @Test
    fun `didl lite uses audio class for audio streams`() {
        val didl = DlnaProtocol.buildDidlLite("电台", "http://a.b/live.mp3")
        assertTrue(didl.contains("object.item.audioItem"))
    }

    @Test
    fun `soap envelope includes action service and arguments`() {
        val args = DlnaProtocol.buildSetAvTransportUriArgs("https://a.b/live?a=1&b=2", "频道")
        val envelope = DlnaProtocol.buildSoapEnvelope(DlnaProtocol.AV_TRANSPORT, "SetAVTransportURI", args)
        assertTrue(envelope.contains("<u:SetAVTransportURI xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">"))
        assertTrue(envelope.contains("</u:SetAVTransportURI></s:Body></s:Envelope>"))
        assertTrue(envelope.contains("<CurrentURI>https://a.b/live?a=1&amp;b=2</CurrentURI>"))
        // DIDL 作为 XML 文本整体转义一层：< > " 变成 &lt; &gt; &quot;，内部的 &amp; 再被转义成 &amp;amp;
        assertTrue(envelope.contains("&lt;DIDL-Lite"))
        assertTrue(envelope.contains("&lt;dc:title&gt;频道&lt;/dc:title&gt;"))
        assertTrue(envelope.contains("https://a.b/live?a=1&amp;amp;b=2"))
        // 把 CurrentURIMetaData 还原一层后，应得到一份合法的 DIDL-Lite 字符串
        val meta = Regex("<CurrentURIMetaData>([^<]*)</CurrentURIMetaData>").find(envelope)
        assertNotNull("SOAP 参数里应包含 CurrentURIMetaData", meta)
        val didlText = meta!!.groupValues[1]
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
        assertTrue(didlText.startsWith("<DIDL-Lite"))
        assertTrue(didlText.contains("<dc:title>频道</dc:title>"))
        assertTrue(didlText.contains(">https://a.b/live?a=1&amp;b=2</res>"))
    }

    @Test
    fun `extracts transport state and upnp errors from soap responses`() {
        val ok = "<s:Envelope><s:Body><u:GetTransportInfoResponse><CurrentTransportState>PLAYING</CurrentTransportState></u:GetTransportInfoResponse></s:Body></s:Envelope>"
        assertEquals("PLAYING", DlnaProtocol.extractTransportState(ok))

        val err = "<s:Envelope><s:Body><s:Fault><detail><UPnPError><errorCode>714</errorCode><errorDescription>Illegal MIME-Type</errorDescription></UPnPError></detail></s:Fault></s:Body></s:Envelope>"
        assertEquals(714, DlnaProtocol.extractUpnpErrorCode(err))
        assertEquals("Illegal MIME-Type", DlnaProtocol.extractUpnpErrorDescription(err))
        assertNull(DlnaProtocol.extractTransportState(err))
    }

    @Test
    fun `parses device description and resolves absolute control url`() {
        val xml = """
            <?xml version="1.0"?>
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <deviceType>urn:schemas-upnp-org:device:MediaRenderer:1</deviceType>
                <friendlyName>客厅的小电视</friendlyName>
                <manufacturer>Xinghe</manufacturer>
                <modelName>StarTV</modelName>
                <UDN>uuid:test-device-1</UDN>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <controlURL>/soap/control</controlURL>
                  </service>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType>
                    <controlURL>/soap/rendering</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()
        val device = DlnaProtocol.parseDeviceDescription(xml, "http://192.168.1.50:49152/desc.xml")
        assertNotNull(device)
        device!!
        assertEquals("客厅的小电视", device.friendlyName)
        assertEquals("Xinghe", device.manufacturer)
        assertEquals("StarTV", device.modelName)
        assertEquals("http://192.168.1.50:49152/soap/control", device.controlUrl)
        assertEquals("uuid:test-device-1", device.id)
        assertEquals(DlnaProtocol.AV_TRANSPORT, device.serviceType)
    }

    @Test
    fun `resolves relative control url against description location`() {
        val xml = """
            <?xml version="1.0"?>
            <root><device>
              <friendlyName>卧室盒子</friendlyName>
              <UDN>uuid:test-device-2</UDN>
              <serviceList><service>
                <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                <controlURL>control/avt</controlURL>
              </service></serviceList>
            </device></root>
        """.trimIndent()
        val device = DlnaProtocol.parseDeviceDescription(xml, "http://10.0.0.8:8080/desc/device.xml")
        assertNotNull(device)
        assertEquals("http://10.0.0.8:8080/desc/control/avt", device!!.controlUrl)
    }

    @Test
    fun `rejects devices without avtransport service`() {
        val xml = """
            <?xml version="1.0"?>
            <root><device>
              <friendlyName>仅媒体服务器</friendlyName>
              <UDN>uuid:server-1</UDN>
              <serviceList><service>
                <serviceType>urn:schemas-upnp-org:service:ContentDirectory:1</serviceType>
                <controlURL>/cds/control</controlURL>
              </service></serviceList>
            </device></root>
        """.trimIndent()
        assertNull(DlnaProtocol.parseDeviceDescription(xml, "http://10.0.0.9/desc.xml"))
    }

    @Test
    fun `rejects malformed or doctype device descriptions`() {
        assertNull(DlnaProtocol.parseDeviceDescription("not xml at all", "http://10.0.0.9/desc.xml"))

        val xxe = """
            <?xml version="1.0"?>
            <!DOCTYPE root [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <root><device>
              <friendlyName>&xxe;</friendlyName>
              <UDN>uuid:evil-1</UDN>
              <serviceList><service>
                <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                <controlURL>/soap/control</controlURL>
              </service></serviceList>
            </device></root>
        """.trimIndent()
        assertNull(DlnaProtocol.parseDeviceDescription(xxe, "http://10.0.0.10/desc.xml"))
    }
}
