package com.xinghe.livetv.data

/**
 * 应用内置的公共频道。
 *
 * - 「央视频道」「卫视频道」：从 GitHub 公开 IPTV 项目（vbskycn/iptv、suxuang/myIPTV、iptv-org 等）的
 *   公开列表里收集候选地址，再在小米平板（Android 16）上逐频道实际播放验证后只保留可用的源；
 * - 「新闻资讯」「综合娱乐」：各广播机构面向公众提供的免费公开直播流；
 * - 「演示测试」：公开技术测试流。
 *
 * 仅通过公开地址播放，不做任何转发或缓存；直播源由第三方提供，可用性可能随源站调整而变化。
 * 更多频道可通过「添加源」导入自己的 M3U 播放列表。
 */
object BuiltInChannels {

    val list: List<Channel> = listOf(
        // ───────────── 央视频道 ─────────────
        // 以下国内频道均经过真机逐频道实测（小米平板 Android 16 / Media3 1.8）筛选：
        // 只保留实际能流畅出画、且台标/节目内容与频道名一致的源；实测黑屏、卡死、错台或长期不可达的源已移除。
        Channel(
            id = "builtin_cctv4",
            name = "CCTV-4 中文国际",
            group = "央视频道",
            url = "https://cdnbarinas.tvzamora.com/cctv/index.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_cctv4k",
            name = "CCTV-4K 超高清",
            group = "央视频道",
            url = "http://vip1.xinketongxun.fun:8082/tsfile/live/1026_1.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_cctv13",
            name = "CCTV-13 新闻",
            group = "央视频道",
            url = "http://ali-m-l.cztv.com/channels/lantian/channel21/1080p.m3u8",
            builtIn = true,
        ),

        // ───────────── 卫视频道 ─────────────
        Channel(
            id = "builtin_hunan",
            name = "湖南卫视",
            group = "卫视频道",
            url = "http://hlsal-ldvt.qing.mgtv.com/nn_live/nn_x64/Y2RuZXhfaWQ9YWxfaGxzX2xkdnQmZT02OTE0NjA0JnY9MSZpZD1ITldTWkdTVCZzPTcwN2RiYTc2YzJjNmJmMTQ4MmUyZGYzOWU2NWM3YWFi/HNWSZGST.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_zhejiang",
            name = "浙江卫视",
            group = "卫视频道",
            url = "http://ali-m-l.cztv.com/channels/lantian/channel01/1080p.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_dongfang",
            name = "东方卫视",
            group = "卫视频道",
            url = "http://bp-resource-dfl.bestv.cn/148/3/video.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_heilongjiang",
            name = "黑龙江卫视",
            group = "卫视频道",
            url = "https://idclive.hljtv.com:4430/live/hljws_own.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_jilin",
            name = "吉林卫视",
            group = "卫视频道",
            url = "http://221.7.175.154:8445/tsfile/live/1014_1.m3u8?key=txiptv&playlive=1&authid=0",
            builtIn = true,
        ),
        Channel(
            id = "builtin_hebei",
            name = "河北卫视",
            group = "卫视频道",
            url = "http://event.pull.hebtv.com/jishi/weishi_tingyun.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_gansu",
            name = "甘肃卫视",
            group = "卫视频道",
            url = "http://218.13.170.98:9901/tsfile/live/0141_1.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_jiangsu",
            name = "江苏卫视",
            group = "卫视频道",
            url = "http://8.138.7.223/tv/jsws4k.php",
            builtIn = true,
        ),

        // ───────────── 新闻资讯 ─────────────
        Channel(
            id = "builtin_aje",
            name = "半岛电视台（英语）",
            group = "新闻资讯",
            url = "https://live-hls-apps-aje-fa.getaj.net/AJE/index.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_aja",
            name = "半岛电视台（阿拉伯语）",
            group = "新闻资讯",
            url = "https://live-hls-apps-aja-fa.getaj.net/AJA/01.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_cgtn",
            name = "CGTN",
            group = "新闻资讯",
            url = "https://amg00405-rakutentv-cgtn-rakuten-i9tar.amagi.tv/master.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_cctvplus",
            name = "CCTV+ 国际",
            group = "新闻资讯",
            url = "https://cd-live-stream.news.cctvplus.com/live/smil:CHANNEL1.smil/playlist.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_nhk",
            name = "NHK WORLD-JAPAN",
            group = "新闻资讯",
            url = "https://cdn.pishow.tv/ott/live/455/master.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_abcau",
            name = "ABC News（澳大利亚）",
            group = "新闻资讯",
            url = "https://abc-news-dmd-streams-1.akamaized.net/out/v1/701126012d044971b3fa89406a440133/index.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_rthk31",
            name = "香港电台 RTHK 31",
            group = "新闻资讯",
            url = "https://rthktv31-live.akamaized.net/hls/live/2036818/RTHKTV31/master.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_livenow",
            name = "LiveNOW from FOX",
            group = "新闻资讯",
            url = "https://aka-live1050.delivery.roku.com/eaf7d889-16e0-4c14-a299-a2932df9f467/t2-origin/out/v1/live.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_foxweather",
            name = "Fox Weather",
            group = "新闻资讯",
            url = "https://aka-live1050.delivery.roku.com/2ff50939-341e-4fa8-becf-718769322f14/t2-origin/out/v1/live.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_newsmax",
            name = "Newsmax TV",
            group = "新闻资讯",
            url = "https://nmx1ota.akamaized.net/hls/live/2107010/Live_1/index.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_dw_es",
            name = "德国之声 DW（西语）",
            group = "新闻资讯",
            url = "https://dwamdstream104.akamaized.net/hls/live/2015530/dwstream104/master.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_dw_ru",
            name = "德国之声 DW（俄语）",
            group = "新闻资讯",
            url = "https://dwamdstream110.akamaized.net/hls/live/2017971/dwstream110/master.m3u8",
            builtIn = true,
        ),

        // ───────────── 综合娱乐 ─────────────
        Channel(
            id = "builtin_courttv",
            name = "Court TV 法庭频道",
            group = "综合娱乐",
            url = "https://cdn-uw2-prod.tsv2.amagi.tv/linear/amg01438-ewscrippscompan-courttv-tablo/playlist.m3u8",
            builtIn = true,
        ),

        // ───────────── 演示测试 ─────────────
        Channel(
            id = "builtin_demo_bbb",
            name = "Big Buck Bunny（演示）",
            group = "演示测试",
            url = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_demo_bipbop",
            name = "Apple BipBop（演示）",
            group = "演示测试",
            url = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
            builtIn = true,
        ),
        Channel(
            id = "builtin_demo_tos",
            name = "Tears of Steel（演示）",
            group = "演示测试",
            url = "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8",
            builtIn = true,
        ),
    )
}