package com.xinghe.livetv.vod

import com.xinghe.livetv.data.vod.HomeTab
import com.xinghe.livetv.data.vod.NasEntry
import com.xinghe.livetv.data.vod.NasForm
import com.xinghe.livetv.data.vod.NasFormResult
import com.xinghe.livetv.data.vod.NasProtocol
import com.xinghe.livetv.data.vod.NasServer
import com.xinghe.livetv.data.vod.VodRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 点播纯规则单元测试：格式化、续播判定、路径与 URL 编解码、NAS 表单校验。 */
class VodRulesTest {

    // ───────────── 显示格式 ─────────────

    @Test
    fun formatDuration_handlesUnknownZeroAndHours() {
        assertEquals("--:--", VodRules.formatDuration(-1))
        assertEquals("00:00", VodRules.formatDuration(0))
        assertEquals("00:59", VodRules.formatDuration(59_999))
        assertEquals("01:05", VodRules.formatDuration(65_000))
        assertEquals("59:59", VodRules.formatDuration(3_599_000))
        assertEquals("1:02:05", VodRules.formatDuration(3_725_000))
        assertEquals("10:00:00", VodRules.formatDuration(36_000_000))
    }

    @Test
    fun formatSize_handlesUnknownAndUnits() {
        assertEquals("", VodRules.formatSize(-1))
        assertEquals("512 B", VodRules.formatSize(512))
        assertEquals("2 KB", VodRules.formatSize(2048))
        assertEquals("1.5 MB", VodRules.formatSize(1_572_864))
        assertEquals("5.00 GB", VodRules.formatSize(5_368_709_120))
    }

    @Test
    fun formatSpeed_trimsTrailingZeroOnlyForWholeNumbers() {
        assertEquals("1.0x", VodRules.formatSpeed(1f))
        assertEquals("0.75x", VodRules.formatSpeed(0.75f))
        assertEquals("1.5x", VodRules.formatSpeed(1.5f))
        assertEquals("2.0x", VodRules.formatSpeed(2f))
        assertEquals("0.5x", VodRules.formatSpeed(0.5f))
    }

    // ───────────── 文件类型 / 排序 ─────────────

    @Test
    fun extensionAndVideoRecognition() {
        assertEquals("mkv", VodRules.extensionOf("电影.MKV"))
        assertEquals("mp4", VodRules.extensionOf("a.b.mp4"))
        assertEquals("ts", VodRules.extensionOf("/dir/name.ts"))
        assertEquals("", VodRules.extensionOf("noext"))
        assertEquals("", VodRules.extensionOf(".hidden"))
        assertTrue(VodRules.isVideoFile("Interstellar.2014.1080p.mkv"))
        assertTrue(VodRules.isVideoFile("CLIP.MP4"))
        assertTrue(VodRules.isVideoFile("直播.ts"))
        assertFalse(VodRules.isVideoFile("readme.txt"))
        assertFalse(VodRules.isVideoFile("legacy.avi"))
        assertFalse(VodRules.isVideoFile("noext"))
    }

    @Test
    fun systemEntriesAreHidden() {
        assertTrue(VodRules.isSystemEntry("@eaDir"))
        assertTrue(VodRules.isSystemEntry("#recycle"))
        assertTrue(VodRules.isSystemEntry("@Recycle"))
        assertTrue(VodRules.isSystemEntry("\$RECYCLE.BIN"))
        assertTrue(VodRules.isSystemEntry("System Volume Information"))
        assertTrue(VodRules.isSystemEntry(".hidden"))
        assertTrue(VodRules.isSystemEntry("thumbnails"))
        assertTrue(VodRules.isSystemEntry("  "))
        assertFalse(VodRules.isSystemEntry("电影"))
        assertFalse(VodRules.isSystemEntry("Season 1"))
        assertFalse(VodRules.isSystemEntry("video.mp4"))
    }

    @Test
    fun sortEntries_foldersFirstThenVideosByNameAndFiltersOthers() {
        val input = listOf(
            NasEntry("b.mp4", "/b.mp4", false, 10),
            NasEntry("Zeta", "/Zeta", true),
            NasEntry("notes.txt", "/notes.txt", false, 5),
            NasEntry("A.mkv", "/A.mkv", false, 20),
            NasEntry("alpha", "/alpha", true),
            NasEntry("@eaDir", "/@eaDir", true),
            NasEntry("a.mp4", "/a.mp4", false, 30),
            NasEntry("cover.jpg", "/cover.jpg", false, 1),
        )
        val sorted = VodRules.sortEntries(input)
        assertEquals(listOf("alpha", "Zeta", "A.mkv", "a.mp4", "b.mp4"), sorted.map { it.name })
        assertEquals(listOf(true, true, false, false, false), sorted.map { it.isDirectory })
    }

    // ───────────── 续播规则 ─────────────

    @Test
    fun resumePosition_requiresMeaningfulProgress() {
        assertEquals(0L, VodRules.resumePosition(0, 100_000))
        assertEquals(0L, VodRules.resumePosition(4_999, 100_000))
        assertEquals(5_000L, VodRules.resumePosition(5_000, 100_000))
        assertEquals(60_000L, VodRules.resumePosition(60_000, 100_000))
    }

    @Test
    fun resumePosition_doesNotResumeNearEnd() {
        // 距结尾不足 10 秒
        assertEquals(0L, VodRules.resumePosition(95_000, 100_000))
        assertEquals(0L, VodRules.resumePosition(90_000, 100_000))
        assertEquals(89_999L, VodRules.resumePosition(89_999, 100_000))
        // 超过 97%
        assertEquals(0L, VodRules.resumePosition(970_000, 1_000_000))
        assertEquals(969_999L, VodRules.resumePosition(969_999, 1_000_000))
        // 短视频：接近结尾时也不续播
        assertEquals(0L, VodRules.resumePosition(6_000, 8_000))
        assertEquals(5_000L, VodRules.resumePosition(5_000, 60_000))
    }

    @Test
    fun resumePosition_withUnknownDuration_usesSavedPosition() {
        assertEquals(0L, VodRules.resumePosition(4_000, -1))
        assertEquals(120_000L, VodRules.resumePosition(120_000, -1))
        assertEquals(120_000L, VodRules.resumePosition(120_000, 0))
    }

    @Test
    fun progressToStore_clearsWhenTooEarlyOrFinished() {
        assertEquals(0L, VodRules.progressToStore(0, 100_000))
        assertEquals(0L, VodRules.progressToStore(3_000, 100_000))
        assertEquals(10_000L, VodRules.progressToStore(10_000, 100_000))
        assertEquals(60_000L, VodRules.progressToStore(60_000, 100_000))
        assertEquals(0L, VodRules.progressToStore(98_000, 100_000))
        assertEquals(0L, VodRules.progressToStore(100_000, 100_000))
        assertEquals(30_000L, VodRules.progressToStore(30_000, -1))
    }

    // ───────────── 自动连播开关 ─────────────

    @Test
    fun nextIndexOnEnded_onlyAdvancesWhenToggleIsOn() {
        // 默认关闭（autoPlayNext = false）：即使有下一集也不自动播放
        assertNull(VodRules.nextIndexOnEnded(index = 0, queueSize = 3, autoPlayNext = false))
        assertNull(VodRules.nextIndexOnEnded(index = 1, queueSize = 3, autoPlayNext = false))
        // 开启后：播完自动播队列中的下一个
        assertEquals(1, VodRules.nextIndexOnEnded(index = 0, queueSize = 3, autoPlayNext = true))
        assertEquals(2, VodRules.nextIndexOnEnded(index = 1, queueSize = 3, autoPlayNext = true))
        // 已是最后一个 / 只有一个视频：没有“下一个”
        assertNull(VodRules.nextIndexOnEnded(index = 2, queueSize = 3, autoPlayNext = true))
        assertNull(VodRules.nextIndexOnEnded(index = 0, queueSize = 1, autoPlayNext = true))
        // 异常索引 / 空队列
        assertNull(VodRules.nextIndexOnEnded(index = -1, queueSize = 3, autoPlayNext = true))
        assertNull(VodRules.nextIndexOnEnded(index = 5, queueSize = 3, autoPlayNext = true))
        assertNull(VodRules.nextIndexOnEnded(index = 0, queueSize = 0, autoPlayNext = true))
    }

    // ───────────── 栏目显示（设置 → 栏目显示）─────────────

    @Test
    fun tabVisibility_hideAndShowLocalOrNas() {
        // 隐藏本地视频：直播与 NAS 仍可见；当前就在本地视频时自动切到直播（优先直播）
        val hideLocal = VodRules.applyTabVisibility(HomeTab.LOCAL, live = true, local = true, nas = true, target = HomeTab.LOCAL, visible = false)!!
        assertEquals(listOf(HomeTab.LIVE, HomeTab.NAS), hideLocal.first)
        assertEquals(HomeTab.LIVE, hideLocal.second)
        // 隐藏 NAS 影视：当前在直播 → 当前栏目不变；可见列表只剩 直播 + 本地视频
        val hideNas = VodRules.applyTabVisibility(HomeTab.LIVE, live = true, local = true, nas = true, target = HomeTab.NAS, visible = false)!!
        assertEquals(listOf(HomeTab.LIVE, HomeTab.LOCAL), hideNas.first)
        assertEquals(HomeTab.LIVE, hideNas.second)
        // 重新展示被隐藏的 NAS 影视：恢复三项且当前栏目不变
        val showNas = VodRules.applyTabVisibility(HomeTab.LOCAL, live = true, local = true, nas = false, target = HomeTab.NAS, visible = true)!!
        assertEquals(listOf(HomeTab.LIVE, HomeTab.LOCAL, HomeTab.NAS), showNas.first)
        assertEquals(HomeTab.LOCAL, showNas.second)
    }

    @Test
    fun tabVisibility_liveDefaultsOnButCanBeHidden_andNeverAllHidden() {
        // 默认三项全部可见（直播模块默认开启）
        val initial = VodRules.applyTabVisibility(HomeTab.LIVE, live = true, local = true, nas = true, target = HomeTab.LIVE, visible = true)!!
        assertEquals(listOf(HomeTab.LIVE, HomeTab.LOCAL, HomeTab.NAS), initial.first)
        assertEquals(HomeTab.LIVE, initial.second)
        // 隐藏直播：当前在直播 → 切到本地视频
        val hideLive = VodRules.applyTabVisibility(HomeTab.LIVE, live = true, local = true, nas = true, target = HomeTab.LIVE, visible = false)!!
        assertEquals(listOf(HomeTab.LOCAL, HomeTab.NAS), hideLive.first)
        assertEquals(HomeTab.LOCAL, hideLive.second)
        // 只剩 NAS 可见时，再隐藏本地视频 → 切到 NAS
        val onlyNas = VodRules.applyTabVisibility(HomeTab.LOCAL, live = false, local = true, nas = true, target = HomeTab.LOCAL, visible = false)!!
        assertEquals(listOf(HomeTab.NAS), onlyNas.first)
        assertEquals(HomeTab.NAS, onlyNas.second)
        // 只剩一个可见栏目时，试图隐藏它 → 拒绝（返回 null）
        assertNull(VodRules.applyTabVisibility(HomeTab.NAS, live = false, local = false, nas = true, target = HomeTab.NAS, visible = false))
        assertNull(VodRules.applyTabVisibility(HomeTab.LIVE, live = true, local = false, nas = false, target = HomeTab.LIVE, visible = false))
        assertNull(VodRules.applyTabVisibility(HomeTab.LOCAL, live = false, local = true, nas = false, target = HomeTab.LOCAL, visible = false))
    }

    // ───────────── 路径处理 ─────────────

    @Test
    fun normalizePath_variants() {
        assertEquals("/", VodRules.normalizePath(""))
        assertEquals("/", VodRules.normalizePath("/"))
        assertEquals("/", VodRules.normalizePath("///"))
        assertEquals("/电影/科幻", VodRules.normalizePath("//电影//科幻/"))
        assertEquals("/a/b", VodRules.normalizePath("\\a\\b"))
        assertEquals("/b", VodRules.normalizePath("a/../b"))
        assertEquals("/x", VodRules.normalizePath("../../x"))
        assertEquals("/电影", VodRules.normalizePath("/电影/."))
        assertEquals("/电影 2024 (HD)", VodRules.normalizePath("电影 2024 (HD)"))
        assertEquals("/dav", VodRules.normalizePath("/dav/"))
    }

    @Test
    fun pathNavigation() {
        assertEquals("/", VodRules.parentPath("/"))
        assertEquals("/", VodRules.parentPath("/a"))
        assertEquals("/a", VodRules.parentPath("/a/b"))
        assertEquals("/a/b", VodRules.parentPath("/a/b/c/"))
        assertEquals("b", VodRules.lastSegment("/a/b"))
        assertEquals("", VodRules.lastSegment("/"))
        assertEquals("/电影", VodRules.childPath("/", "电影"))
        assertEquals("/电影/科幻", VodRules.childPath("/电影", "科幻"))
    }

    // ───────────── URL 编解码 ─────────────

    @Test
    fun percentEncoding_handlesSpacesChineseAndReservedChars() {
        assertEquals("hello%20world", VodRules.percentEncodeSegment("hello world"))
        assertEquals("%E7%94%B5%E5%BD%B1", VodRules.percentEncodeSegment("电影"))
        assertEquals("a%23b%26c%3Fd%25e", VodRules.percentEncodeSegment("a#b&c?d%e"))
        assertEquals("A-Z_a.b~0", VodRules.percentEncodeSegment("A-Z_a.b~0"))
        assertEquals(
            "/%E7%94%B5%E5%BD%B1/%E7%AC%AC%201%20%E9%9B%86.mp4",
            VodRules.percentEncodePath("/电影/第 1 集.mp4"),
        )
    }

    @Test
    fun percentDecoding_roundTripsAndKeepsPlus() {
        val samples = listOf("/电影/第 1 集.mp4", "/a+b c#d&e%f", "/Interstellar (2014).mkv", "/日本語/テスト.ts")
        for (s in samples) {
            assertEquals(s, VodRules.percentDecode(VodRules.percentEncodePath(s)))
        }
        assertEquals("a+b", VodRules.percentDecode("a+b"))
        assertEquals("电", VodRules.percentDecode("%E7%94%B5"))
        assertEquals("100%", VodRules.percentDecode("100%"))
        assertEquals("%zz", VodRules.percentDecode("%zz"))
        assertEquals("plain", VodRules.percentDecode("plain"))
    }

    // ───────────── NAS 表单校验 ─────────────

    @Test
    fun buildSmbServer_validInput() {
        val form = NasForm(
            protocol = NasProtocol.SMB,
            name = "",
            host = "192.168.1.100",
            port = "445",
            share = "video/",
            basePath = "电影/科幻/",
            username = " alice ",
            password = "p@ss word",
            domain = "WORKGROUP",
        )
        val result = VodRules.buildServer("id-1", form)
        assertTrue(result is NasFormResult.Ok)
        val s = (result as NasFormResult.Ok).server
        assertEquals("id-1", s.id)
        assertEquals("video", s.name) // 未填名称时用共享名
        assertEquals(NasProtocol.SMB, s.protocol)
        assertEquals("192.168.1.100", s.host)
        assertEquals(445, s.port)
        assertEquals("video", s.share)
        assertEquals("/电影/科幻", s.basePath)
        assertEquals("alice", s.username)
        assertEquals("p@ss word", s.password)
        assertEquals("WORKGROUP", s.domain)
        assertEquals("/电影/科幻", s.initialPath)
        assertEquals("smb://192.168.1.100:445/video", s.addressLabel)
    }

    @Test
    fun buildSmbServer_acceptsHostWithPortOrScheme() {
        val a = VodRules.buildServer("a", NasForm(host = "192.168.1.5:4455", share = "media", port = "445"))
        assertTrue(a is NasFormResult.Ok)
        assertEquals("192.168.1.5", (a as NasFormResult.Ok).server.host)
        assertEquals(4455, a.server.port)

        val b = VodRules.buildServer("b", NasForm(host = "smb://nas.local/", port = "", share = "影视", basePath = ""))
        assertTrue(b is NasFormResult.Ok)
        val sb = (b as NasFormResult.Ok).server
        assertEquals("nas.local", sb.host)
        assertEquals(445, sb.port)
        assertEquals("/", sb.basePath)
        assertEquals("影视", sb.name)
    }

    @Test
    fun buildSmbServer_rejectsInvalidInputs() {
        fun err(form: NasForm): String {
            val r = VodRules.buildServer("x", form)
            assertTrue("expected error but got $r", r is NasFormResult.Error)
            return (r as NasFormResult.Error).message
        }
        assertTrue(err(NasForm(host = "", share = "video")).contains("服务器地址"))
        assertTrue(err(NasForm(host = "192.168.1.5", share = "  ")).contains("共享"))
        assertTrue(err(NasForm(host = "192.168.1.5", share = "a/b")).contains("共享名"))
        assertTrue(err(NasForm(host = "192.168.1.5", share = "v", port = "abc")).contains("端口"))
        assertTrue(err(NasForm(host = "192.168.1.5", share = "v", port = "70000")).contains("端口"))
        assertTrue(err(NasForm(host = "192.168.1.5", share = "v", port = "0")).contains("端口"))
        assertTrue(err(NasForm(host = "smb://192.168.1.5/video", share = "v")).contains("共享名"))
        assertTrue(err(NasForm(host = "nas local", share = "v")).contains("空格"))
    }

    @Test
    fun buildWebDavServer_validInput() {
        val r = VodRules.buildServer(
            "w1",
            NasForm(protocol = NasProtocol.WEBDAV, url = "192.168.1.9:5005/dav/", basePath = "影视/电影", username = "bob", password = "secret"),
        )
        assertTrue(r is NasFormResult.Ok)
        val s = (r as NasFormResult.Ok).server
        assertEquals(NasProtocol.WEBDAV, s.protocol)
        assertEquals("http://192.168.1.9:5005", s.url)
        assertEquals("/dav/影视/电影", s.basePath)
        assertEquals("/dav/影视/电影", s.initialPath)
        assertEquals("bob", s.username)
        assertEquals("192.168.1.9", s.name)
        assertEquals("192.168.1.9", s.host)
        assertEquals("http://192.168.1.9:5005", s.addressLabel)
        assertEquals("http://192.168.1.9:5005/dav/%E5%BD%B1%E8%A7%86/%E7%94%B5%E5%BD%B1", VodRules.webDavUrl(s, s.initialPath))
    }

    @Test
    fun buildWebDavServer_httpsWithRootAndCustomName() {
        val r = VodRules.buildServer(
            "w2",
            NasForm(protocol = NasProtocol.WEBDAV, name = "家里云盘", url = "https://nas.example.com:5006", basePath = ""),
        )
        assertTrue(r is NasFormResult.Ok)
        val s = (r as NasFormResult.Ok).server
        assertEquals("https://nas.example.com:5006", s.url)
        assertEquals("/", s.basePath)
        assertEquals("家里云盘", s.name)
        assertEquals("nas.example.com", s.host)
    }

    @Test
    fun parseWebDavLocation_variants() {
        assertEquals("http://192.168.1.100:5005" to "/", VodRules.parseWebDavLocation("192.168.1.100:5005", ""))
        assertEquals("http://192.168.1.100:5005" to "/dav", VodRules.parseWebDavLocation("http://192.168.1.100:5005/dav", ""))
        assertEquals("https://nas.example.com:5006" to "/影视/电影", VodRules.parseWebDavLocation("https://nas.example.com:5006/", "影视/电影"))
        assertEquals("http://host:5005" to "/dav/video", VodRules.parseWebDavLocation("http://host:5005/dav", "/video/"))
        assertEquals("http://host" to "/", VodRules.parseWebDavLocation("http://host", ""))
        assertEquals("http://host:5005" to "/a b", VodRules.parseWebDavLocation("http://host:5005/a%20b", ""))
        assertEquals("http://host:5005" to "/", VodRules.parseWebDavLocation("http://host:5005/dav", ".."))
        assertNull(VodRules.parseWebDavLocation("", ""))
        assertNull(VodRules.parseWebDavLocation("   ", ""))
        assertNull(VodRules.parseWebDavLocation("http://host:abc", ""))
        assertNull(VodRules.parseWebDavLocation("http://", ""))
        assertNull(VodRules.parseWebDavLocation("http://has space:5005", ""))
        assertNull(VodRules.parseWebDavLocation("http://user:pass@host", ""))
    }

    @Test
    fun buildWebDavServer_rejectsInvalidUrl() {
        val r = VodRules.buildServer("w", NasForm(protocol = NasProtocol.WEBDAV, url = ""))
        assertTrue(r is NasFormResult.Error)
        val r2 = VodRules.buildServer("w", NasForm(protocol = NasProtocol.WEBDAV, url = "http://host:abc"))
        assertTrue(r2 is NasFormResult.Error)
    }

    // ───────────── 播放地址构造 ─────────────

    @Test
    fun smbUri_encodesPathWithoutCredentials() {
        val server = NasServer(
            id = "s1", name = "NAS", protocol = NasProtocol.SMB,
            host = "192.168.1.5", port = 445, share = "video", basePath = "/",
            username = "alice", password = "secret",
        )
        assertEquals("smb://192.168.1.5:445/video", VodRules.smbUri(server, "/"))
        assertEquals(
            "smb://192.168.1.5:445/video/%E7%94%B5%E5%BD%B1/%E7%AC%AC%201%20%E9%9B%86.mp4",
            VodRules.smbUri(server, "/电影/第 1 集.mp4"),
        )
        assertFalse(VodRules.smbUri(server, "/a.mp4").contains("secret"))
        assertFalse(VodRules.smbUri(server, "/a.mp4").contains("alice"))
    }

    @Test
    fun webDavUrl_appendsEncodedPathToOrigin() {
        val server = NasServer(
            id = "w1", name = "云盘", protocol = NasProtocol.WEBDAV, host = "nas",
            url = "http://nas:5005", basePath = "/dav", username = "bob", password = "pw",
        )
        assertEquals("http://nas:5005/dav", VodRules.webDavUrl(server, "/dav"))
        assertEquals("http://nas:5005/dav/%E7%94%B5%E5%BD%B1/a%20b.mkv", VodRules.webDavUrl(server, "/dav/电影/a b.mkv"))
    }
}
