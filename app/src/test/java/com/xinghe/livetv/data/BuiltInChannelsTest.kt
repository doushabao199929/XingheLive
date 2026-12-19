package com.xinghe.livetv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInChannelsTest {

    @Test
    fun idsAndUrlsAreUnique() {
        val list = BuiltInChannels.list
        assertTrue(list.isNotEmpty())
        assertEquals(list.size, list.map { it.id }.distinct().size)
        assertEquals(list.size, list.map { it.url }.distinct().size)
    }

    @Test
    fun everyChannelHasHttpUrlAndGroup() {
        for (ch in BuiltInChannels.list) {
            assertTrue("bad url: ${ch.url}", ch.url.startsWith("http://") || ch.url.startsWith("https://"))
            assertTrue("empty group: ${ch.id}", ch.group.isNotBlank())
            assertTrue("not builtIn: ${ch.id}", ch.builtIn)
        }
    }

    @Test
    fun domesticGroupsArePopulated() {
        val cctv = BuiltInChannels.list.filter { it.group == "央视频道" }
        val sat = BuiltInChannels.list.filter { it.group == "卫视频道" }
        assertEquals(3, cctv.size)
        assertEquals(8, sat.size)
        assertTrue(cctv.any { it.name == "CCTV-13 新闻" })
        assertTrue(cctv.any { it.name == "CCTV-4K 超高清" })
        assertTrue(sat.any { it.name == "湖南卫视" })
        assertTrue(sat.any { it.name == "浙江卫视" })
        assertTrue(sat.any { it.name == "江苏卫视" })
    }

    @Test
    fun translateLanguageMapping() {
        assertEquals("en-US", TranslateLanguage.DEFAULT.bcp47)
        assertEquals("en", TranslateLanguage.DEFAULT.bingCode)
        assertEquals(TranslateLanguage.JA, TranslateLanguage.fromBcp47("ja-JP"))
        assertEquals(TranslateLanguage.EN, TranslateLanguage.fromBcp47("xx-XX"))
        assertEquals(9, TranslateLanguage.entries.size)
    }
}
