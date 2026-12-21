package com.xinghe.livetv.vod

import com.xinghe.livetv.data.vod.WebDavProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** WebDAV 协议纯逻辑单元测试：PROPFIND 请求、207 响应解析、href 归一化、Basic 鉴权、HTTP 日期。 */
class WebDavProtocolTest {

    @Test
    fun propfindRequest_asksForNeededPropsWithDepthOne() {
        val body = WebDavProtocol.PROPFIND_BODY
        assertEquals("1", WebDavProtocol.DEPTH)
        assertTrue(body.contains("propfind"))
        assertTrue(body.contains("DAV:"))
        assertTrue(body.contains("displayname"))
        assertTrue(body.contains("resourcetype"))
        assertTrue(body.contains("getcontentlength"))
        assertTrue(body.contains("getlastmodified"))
        assertTrue(body.contains("prop>"))
    }

    @Test
    fun basicAuthHeader_encodesUtf8CredentialsAndSkipsAnonymous() {
        assertEquals("Basic dXNlcjpwYXNz", WebDavProtocol.basicAuthHeader("user", "pass"))
        assertEquals("Basic YWRtaW46UDRzc3cwcmQh", WebDavProtocol.basicAuthHeader("admin", "P4ssw0rd!"))
        assertNull(WebDavProtocol.basicAuthHeader("", ""))
        // 用户名存在但密码为空仍需要发送鉴权头
        assertEquals("Basic dXNlcjo=", WebDavProtocol.basicAuthHeader("user", ""))
        // 含中文的密码按 UTF-8 编码
        assertEquals("Basic dXNlcjrlr4bnoIE=", WebDavProtocol.basicAuthHeader("user", "密码"))
    }

    @Test
    fun parseMultistatus_standardResponse() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <D:multistatus xmlns:D="DAV:">
              <D:response>
                <D:href>/dav/</D:href>
                <D:propstat>
                  <D:prop><D:displayname>dav</D:displayname><D:resourcetype><D:collection/></D:resourcetype></D:prop>
                  <D:status>HTTP/1.1 200 OK</D:status>
                </D:propstat>
              </D:response>
              <D:response>
                <D:href>/dav/%E7%94%B5%E5%BD%B1/</D:href>
                <D:propstat>
                  <D:prop><D:displayname>电影</D:displayname><D:resourcetype><D:collection/></D:resourcetype></D:prop>
                  <D:status>HTTP/1.1 200 OK</D:status>
                </D:propstat>
              </D:response>
              <D:response>
                <D:href>/dav/%E7%94%B5%E5%BD%B1%20%E9%A6%86/</D:href>
                <D:propstat>
                  <D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop>
                  <D:status>HTTP/1.1 200 OK</D:status>
                </D:propstat>
              </D:response>
              <D:response>
                <D:href>/dav/%E7%94%B5%E5%BD%B1/Interstellar%202014.mkv</D:href>
                <D:propstat>
                  <D:prop>
                    <D:displayname>Interstellar 2014.mkv</D:displayname>
                    <D:resourcetype/>
                    <D:getcontentlength>8589934592</D:getcontentlength>
                    <D:getlastmodified>Mon, 21 Dec 2026 10:00:00 GMT</D:getlastmodified>
                  </D:prop>
                  <D:status>HTTP/1.1 200 OK</D:status>
                </D:propstat>
              </D:response>
            </D:multistatus>
        """.trimIndent()
        val list = WebDavProtocol.parseMultistatus(xml, "/dav")
        assertEquals(3, list.size)

        val dir = list[0]
        assertEquals("/dav/电影", dir.path)
        assertEquals("电影", dir.name)
        assertTrue(dir.isDirectory)
        assertEquals(-1L, dir.sizeBytes)

        // displayname 缺失 → 用解码后的路径末段（包含 %20 空格）
        val dir2 = list[1]
        assertEquals("/dav/电影 馆", dir2.path)
        assertEquals("电影 馆", dir2.name)
        assertTrue(dir2.isDirectory)

        val file = list[2]
        assertEquals("/dav/电影/Interstellar 2014.mkv", file.path)
        assertEquals("Interstellar 2014.mkv", file.name)
        assertFalse(file.isDirectory)
        assertEquals(8_589_934_592L, file.sizeBytes)
        assertEquals(Instant.parse("2026-12-21T10:00:00Z").toEpochMilli(), file.lastModified)
    }

    @Test
    fun parseMultistatus_absoluteUrlHrefsAndPlusSign() {
        val xml = """
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>http://192.168.1.5:5005/dav/</d:href>
                <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
              </d:response>
              <d:response>
                <d:href>http://192.168.1.5:5005/dav/C%2B%2B%20%E6%95%99%E7%A8%8B.mp4</d:href>
                <d:propstat><d:prop><d:displayname>C++ 教程.mp4</d:displayname><d:resourcetype/><d:getcontentlength>123456</d:getcontentlength></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/a+b%20c.mkv</d:href>
                <d:propstat><d:prop><d:resourcetype/><d:getcontentlength>10</d:getcontentlength></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()
        val list = WebDavProtocol.parseMultistatus(xml, "/dav")
        assertEquals(2, list.size)
        assertEquals("/dav/C++ 教程.mp4", list[0].path)
        assertEquals("C++ 教程.mp4", list[0].name)
        assertEquals(123456L, list[0].sizeBytes)
        // '+' 在路径中是普通字符，不是空格
        assertEquals("/dav/a+b c.mkv", list[1].path)
        assertEquals("a+b c.mkv", list[1].name)
    }

    @Test
    fun parseMultistatus_defaultNamespaceAndMultiplePropstats() {
        val xml = """
            <?xml version="1.0"?>
            <multistatus xmlns="DAV:">
              <response>
                <href>/dav/</href>
                <propstat><prop><resourcetype><collection/></resourcetype></prop><status>HTTP/1.1 200 OK</status></propstat>
              </response>
              <response>
                <href>/dav/Movie%20%26%20Show.MP4</href>
                <propstat>
                  <prop><displayname>Movie</displayname></prop>
                  <status>HTTP/1.1 404 Not Found</status>
                </propstat>
                <propstat>
                  <prop>
                    <displayname>Movie &amp; Show.MP4</displayname>
                    <resourcetype/>
                    <getcontentlength>2048</getcontentlength>
                  </prop>
                  <status>HTTP/1.1 200 OK</status>
                </propstat>
              </response>
              <response>
                <href>/dav/Movie%20%26%20Show.MP4</href>
                <propstat><prop><resourcetype/><getcontentlength>2048</getcontentlength></prop><status>HTTP/1.1 200 OK</status></propstat>
              </response>
            </multistatus>
        """.trimIndent()
        val list = WebDavProtocol.parseMultistatus(xml, "/dav")
        assertEquals(2, list.size)
        // 取 200 propstat 的 displayname，XML 实体被解码
        assertEquals("Movie & Show.MP4", list[0].name)
        assertEquals("/dav/Movie & Show.MP4", list[0].path)
        assertEquals(2048L, list[0].sizeBytes)
        // displayname 为空时回退到路径末段
        assertEquals("Movie & Show.MP4", list[1].name)
    }

    @Test
    fun parseMultistatus_skipsSelfAndParentAndHandlesEmpty() {
        val xml = """
            <d:multistatus xmlns:d="DAV:">
              <d:response><d:href>/dav/电影/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
              <d:response><d:href>/dav/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
              <d:response><d:href>/dav/电影/子目录/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
            </d:multistatus>
        """.trimIndent()
        val list = WebDavProtocol.parseMultistatus(xml, "/dav/电影")
        assertEquals(1, list.size)
        assertEquals("/dav/电影/子目录", list[0].path)
        assertEquals("子目录", list[0].name)

        val empty = WebDavProtocol.parseMultistatus("""<d:multistatus xmlns:d="DAV:"></d:multistatus>""", "/dav")
        assertTrue(empty.isEmpty())
    }

    @Test
    fun parseMultistatus_rootBaseNormalization() {
        val xml = """
            <d:multistatus xmlns:d="DAV:">
              <d:response><d:href>/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
              <d:response><d:href>/video.mp4</d:href><d:propstat><d:prop><d:resourcetype/><d:getcontentlength>100</d:getcontentlength></d:prop></d:propstat></d:response>
            </d:multistatus>
        """.trimIndent()
        val list = WebDavProtocol.parseMultistatus(xml, "/")
        assertEquals(1, list.size)
        assertEquals("/video.mp4", list[0].path)
        assertEquals("video.mp4", list[0].name)
        assertEquals(100L, list[0].sizeBytes)
    }

    @Test
    fun parseMultistatus_malformedXmlThrows() {
        var threw = false
        try {
            WebDavProtocol.parseMultistatus("<d:multistatus><d:response>", "/")
        } catch (e: Exception) {
            threw = true
        }
        assertTrue("malformed XML should throw so the caller can show an error", threw)
    }

    @Test
    fun hrefToPath_variants() {
        assertEquals("/dav", WebDavProtocol.hrefToPath("/dav/"))
        assertEquals("/dav/a b", WebDavProtocol.hrefToPath("/dav/a%20b/"))
        assertEquals("/dav/电影", WebDavProtocol.hrefToPath("http://host:5005/dav/%E7%94%B5%E5%BD%B1/"))
        assertEquals("/dav/a+b", WebDavProtocol.hrefToPath("/dav/a+b"))
        assertEquals("/dav/x", WebDavProtocol.hrefToPath("/dav/x?foo=1"))
        assertEquals("/", WebDavProtocol.hrefToPath("/"))
        assertNull(WebDavProtocol.hrefToPath(""))
        assertNull(WebDavProtocol.hrefToPath("relative/path"))
    }

    @Test
    fun parseHttpDate_variants() {
        val expected = Instant.parse("2026-12-21T10:00:00Z").toEpochMilli()
        assertEquals(expected, WebDavProtocol.parseHttpDate("Mon, 21 Dec 2026 10:00:00 GMT"))
        assertEquals(expected, WebDavProtocol.parseHttpDate("Mon, 21 Dec 2026 10:00:00 +0000"))
        assertEquals(0L, WebDavProtocol.parseHttpDate(""))
        assertEquals(0L, WebDavProtocol.parseHttpDate("not a date"))
    }
}
