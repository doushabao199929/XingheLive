package com.xinghe.livetv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class M3UParserTest {

    @Test
    fun `parses standard extinf entries with attributes`() {
        val text = """
            #EXTM3U
            #EXTINF:-1 tvg-id="cctv1" tvg-name="CCTV1" tvg-logo="http://x/logo.png" group-title="央视",CCTV-1 综合
            http://example.com/live/cctv1.m3u8
            #EXTINF:-1 group-title="卫视",浙江卫视
            https://example.com/live/zj.m3u8?token=abc
        """.trimIndent()

        val list = M3UParser.parse(text)
        assertEquals(2, list.size)
        assertEquals("CCTV-1 综合", list[0].name)
        assertEquals("央视", list[0].group)
        assertEquals("http://example.com/live/cctv1.m3u8", list[0].url)
        assertEquals("浙江卫视", list[1].name)
        assertEquals("卫视", list[1].group)
    }

    @Test
    fun `handles vlc options and blank lines between extinf and url`() {
        val text = "#EXTM3U\r\n#EXTINF:-1 group-title=\"News\",News One\r\n#EXTVLCOPT:http-user-agent=VLC\r\n\r\nhttp://a.b/live.m3u8\r\n"

        val list = M3UParser.parse(text)
        assertEquals(1, list.size)
        assertEquals("News One", list[0].name)
        assertEquals("News", list[0].group)
        assertEquals("http://a.b/live.m3u8", list[0].url)
    }

    @Test
    fun `falls back for missing title and group`() {
        val text = "#EXTINF:-1 tvg-name=\"Fallback Name\"\nhttps://host/path/channel.m3u8"
        val list = M3UParser.parse(text)
        assertEquals(1, list.size)
        assertEquals("Fallback Name", list[0].name)
        assertEquals("未分组", list[0].group)

        val noName = M3UParser.parse("#EXTINF:-1\nhttps://host/path/demo_stream.m3u8")
        assertEquals("demo_stream", noName[0].name)
    }

    @Test
    fun `skips unsupported schemes and keeps rtsp`() {
        val text = """
            #EXTINF:-1,RTMP only
            rtmp://example.com/live/abc
            #EXTINF:-1,RTSP cam
            rtsp://192.168.1.10:554/stream
            #EXTINF:-1,Plain file
            file:///sdcard/a.mp4
        """.trimIndent()
        val list = M3UParser.parse(text)
        assertEquals(1, list.size)
        assertEquals("RTSP cam", list[0].name)
        assertTrue(M3UParser.isSupportedUrl("https://a.b/c.m3u8"))
        assertTrue(M3UParser.isSupportedUrl("RTSP://a.b/c"))
        assertFalse(M3UParser.isSupportedUrl("rtmp://a.b/c"))
        assertFalse(M3UParser.isSupportedUrl("not a url"))
    }

    @Test
    fun `extgrp overrides group`() {
        val text = "#EXTINF:-1,Channel X\n#EXTGRP:体育\nhttp://e.f/x.m3u8"
        val list = M3UParser.parse(text)
        assertEquals("体育", list[0].group)
    }
}