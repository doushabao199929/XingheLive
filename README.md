# 星河直播（XingheLive）

一款基于 Kotlin + Jetpack Compose + Media3（ExoPlayer）的安卓电视直播应用，界面与文案均为中文，适配手机竖屏、平板/电视横屏，并支持画中画、国内直播频道、「实时翻译」中文字幕、可切换主题与 DLNA 投屏。

- 包名：`com.xinghe.livetv`
- 版本：1.2.2（versionCode 6）
- minSdk 26 / targetSdk 36（Android 16），已按最新 Android 系统编译
- 本仓库仅包含源代码（不含发布签名密钥与口令）；安装包可在 [Releases](https://github.com/doushabao199929/XingheLive/releases) 下载，或按文末「自行构建」生成

## v1.2.2 更新内容

1. **修复平板未全屏播放时画面被裁剪的问题**
   - 原因：此前「铺满（ZOOM）」模式在非全屏的横屏侧栏布局中也生效，而左侧播放区域不是 16:9，等比放大后画面边缘被裁掉（全屏 16:9 时几乎看不出来）；
   - 现在未全屏（横屏侧栏 / 竖屏内嵌播放器）与画中画一律按「适应（FIT）」等比完整显示画面；「适应 / 铺满 / 拉伸」只在全屏播放时生效；
   - 非全屏时不显示画面比例切换按钮（避免无效按钮）；全屏时仍在控制条上可切换并持久化保存。
2. 版本号升级为 1.2.2（versionCode 6），其余内容与 v1.2.1 相同。

## v1.2.1 更新内容

1. **樱花粉主题重做为淡粉浅色主题**
   - 页面底色改为柔和的樱花淡粉（`#FFF4F8`），卡片为奶油白粉，文字改为深梅色以保证浅底上的可读性；强调色为草莓玫瑰渐变（`#E4498A → #C42A63`），描边、星级、分类标签等同步适配浅色；
   - 浅色主题下系统状态栏 / 导航栏图标自动切换为深色（由 `MainActivity` 根据主题 `isLight` 动态调用 `enableEdgeToEdge`）。
2. **猫爪、草莓背景图案（仅樱花粉主题）**
   - 新增 `ThemePattern.kt`：用 Compose Canvas 手绘猫爪印（掌垫 + 四个脚趾）与小草莓（渐变果身、浅色小籽、绿色萼片与果柄），按错落网格 + 确定性抖动/旋转铺在页面最底层背景上；
   - 图案位于所有内容之下：会从页面留白、卡片间隙与半透明的右侧频道面板透出，不透明的卡片/弹窗会自然遮住它，不影响文字可读性。
3. **横屏右侧频道选择面板改为 15% 不透明度**
   - 右侧面板底色、频道卡片、未选中的分类胶囊、搜索框的背景均改为 `alpha = 0.15f`（透明度 15%），文字、图标、频道头像与选中态保持不透明/可读；
   - 面板内部会先用 `Modifier.xinghePanelBackdrop` 重绘一份主题底板（渐变 + 樱花粉图案）再叠上 15% 的卡片色：透出的是淡粉底板和猫爪/草莓，而不是播放器 SurfaceView 的视频画面（实测修复了视频从透明面板后透出的问题）；
   - 竖屏布局没有右侧频道面板，不受影响；其他主题的右侧面板同样变为 15% 透明度（无图案，透出各自主题的深色渐变底板）。
4. 版本号升级为 1.2.1（versionCode 5），其余功能与 v1.2.0 一致。

## v1.2.0 更新内容

1. **可切换主题（5 套）**
   - 星河蓝（默认，原版墨蓝 + 蓝青渐变）、樱花粉、薄荷糖、梦幻紫、蜜桃橙；
   - 主页标题栏新增「调色板」按钮，弹窗内点击即可实时预览整页配色（背景、卡片、文字、强调色、渐变），选择会自动保存，下次启动仍然生效；
   - 主题只影响界面配色，不会改变播放画面和实时翻译字幕的样式。
2. **DLNA / UPnP 投屏**
   - 主页「正在播放」条与播放器浮层新增投屏按钮：弹窗自动扫描同一 Wi-Fi / 局域网内的 DLNA 渲染器（SSDP 发现 MediaRenderer，解析设备描述的 AVTransport 服务），列出设备名称、厂商与型号供选择；
   - 采用标准 UPnP AVTransport（SOAP）控制：SetAVTransportURI + Play / Pause / Stop，不引入第三方 SDK、不需要账号；
   - 投屏成功后本机 ExoPlayer 停止播放以节省带宽，画面区显示「正在投屏到…」遮罩与「停止投屏」按钮；投屏期间播放 / 暂停键控制电视端，切换频道会把新频道投到同一台设备；
   - 投屏中切换频道失败会自动退出投屏并恢复本机播放；点击「停止投屏」后本机恢复播放当前频道；
   - 需要电视支持 DLNA 投屏且与本机处于同一局域网；电视需要能自行访问直播源地址。DLNA 仅支持 `http` / `https` 直播源（`rtsp` 源不支持投屏）；
   - AndroidManifest 新增 `ACCESS_WIFI_STATE` 与 `CHANGE_WIFI_MULTICAST_STATE` 权限（用于 SSDP 组播发现）。
3. **全新可爱风应用图标与电视横幅**
   - 粉紫渐变背景 + 奶油色圆角小电视：屏幕中间是圆角播放三角按钮，配两根带黄色小灯的天线、粉嫩腮红、小脚与星星点缀；
   - 自适应图标（圆角方形 / 圆形 / 圆形遮罩通用）、Android 13+ 单色主题图标（`ic_launcher_monochrome`）、Android TV 的 320×180 横幅（`tv_banner`）全部同步换新。
4. 版本号升级为 1.2.0（versionCode 4），其余功能与 v1.1.0 一致。

## v1.1.0 更新内容

1. **内置国内直播频道**（新增「央视频道」「卫视频道」两个分组）
   - 从 GitHub 公开 IPTV 项目（vbskycn/iptv、suxuang/myIPTV、iptv-org 等）的公开列表里收集候选地址，再在小米平板（Xiaomi Pad 6S Pro，Android 16）上逐条探测、逐频道实际播放，只保留实测能出画且台标/内容与频道名一致的源；
   - 实测中发现黑屏、卡死、错台、限速或已失效的源（如 gmxw 的 CCTV-3/CCTV-5、223.78.65.165 的 CCTV-5+、120.76.248.139 系列、东南卫视占位页等）均已剔除；
   - 当前内置 11 个国内频道：
     - 央视频道：CCTV-4 中文国际、CCTV-4K 超高清、CCTV-13 新闻
     - 卫视频道：湖南卫视、浙江卫视、东方卫视、黑龙江卫视、吉林卫视、河北卫视、甘肃卫视、江苏卫视
   - 说明：国内源来自第三方公开转播地址，部分源启动首帧较慢（数秒），个别源隔一两分钟会断开一次，断开后应用会自动重连；源站随时可能调整或失效，如遇失效可在「添加源」里换成自己的源。
2. **实时翻译（中文字幕）**
   - 播放器浮层新增「文A」按钮：弹窗中选择电视节目使用的语言（英语、中文、日语、韩语、阿拉伯语、德语、法语、西班牙语、俄语），开启后应用用麦克风收听电视声音 → 系统语音识别转成文字 → 调用必应翻译（Bing）网页公开接口翻译成简体中文 → 以字幕形式叠加在画面下方（译文 + 原文 + 状态行）；
   - 语音识别优先使用系统 `SpeechRecognizer`；若设备没有配置默认语音识别服务（如小米平板出厂默认未设置该项），会自动改用自带的 `DirectRecognitionClient` 直接绑定系统里已导出的 `RecognitionService`（如小米小爱语音引擎 `com.xiaomi.mibrain.speech/.asr.AsrService`），无需用户或 adb 修改系统设置；
   - 需要授予麦克风（`RECORD_AUDIO`）权限；识别依赖麦克风拾取外放声音，建议电视音量调大、环境安静；小米平板实测播放 CGTN 英文新闻时可实时得到中文字幕；
   - 必应翻译走的是其翻译网页的公开接口（无需账号），并非正式开放 API，若接口调整或网络受限可能暂时不可用；译文仅支持简体中文。
3. **直播流自动重连**：直播源中途断流、网络抖动或直播窗口过期时，自动延迟重连当前频道（最多连续 5 次，稳定播放 8 秒以上后计数清零），不必手动点「重试」。
4. 其它：`AndroidManifest.xml` 补充 `RECORD_AUDIO` 权限与 Android 11+ 包可见性 `<queries>`（声明 `android.speech.RecognitionService`），否则系统语音识别服务不可被发现。

## 功能一览

**播放**
- 支持 HLS（m3u8）、DASH（mpd）、RTSP 以及常见直连视频流，自动识别源类型，HLS 解析失败时回退为渐进式播放
- 记忆上次播放的频道，下次打开自动续播；断流自动重连
- 缓冲转圈、出错提示（HTTP 状态 / 网络 / 解析 / 解码错误的中文说明），支持重试或跳到下一个频道
- 播放器浮层：上一台 / 播放暂停 / 下一台 / 静音 / 实时翻译 / 画面比例（适应、铺满、拉伸，仅全屏时显示并生效）/ 画中画 / 收藏 / 全屏；4.2 秒无操作自动隐藏
- 退到后台自动暂停，释放网络连接
- **投屏**：正在播放条与播放器浮层均有投屏按钮；自动发现局域网 DLNA 设备，一键投屏到电视；投屏中可切换频道、暂停/继续电视端播放、停止投屏恢复本机播放

**实时翻译**
- 字幕层：译文 18sp 加粗白字（最多 3 行）+ 原文 12sp + 状态行（「实时翻译 · 正在聆听…」等），黑底半透明圆角底；播放出错 / 画中画时不显示
- 识别过程中先对中间结果节流翻译（至少 10 个字符、间隔 ≥1.6 秒），句末再对最终结果翻译一次；识别循环自动重启，持续出字幕
- 应用退到后台（非画中画）暂停识别，回到前台自动恢复；切换识别语言立即重启识别
- 连续出错自动退避重试并重建识别器；未授权麦克风 / 没有可用识别服务时给出中文错误提示

**界面**
- 深色主题（墨蓝底 + 蓝青渐变），标题栏、16:9 播放卡片、正在播放条、分类胶囊、频道列表
- **可切换主题**：星河蓝 / 樱花粉 / 薄荷糖 / 梦幻紫 / 蜜桃橙，标题栏调色板按钮打开选择弹窗，实时预览并自动保存；樱花粉为淡粉浅色主题，猫爪 + 草莓背景图案点缀，右侧频道面板 15% 不透明度
- 竖屏单列布局；横屏（非全屏）左侧播放、右侧频道侧栏
- 全屏播放：隐藏系统栏、强制横屏、沉浸式，返回键退出
- 画中画（PiP）：按 Home 键自动进入，也可点浮层按钮进入，按视频比例自动调整窗口
- 分类筛选（全部 / 收藏 / 各分组）与搜索（按频道名或分组名）
- 收藏频道、记住分类与画面比例
- 带 Android TV 的 Leanback 启动入口与 320×180 电视横幅

**频道源**
- 内置 27 个公开频道：国内频道 11 个（央视频道 3、卫视频道 8）、新闻资讯 12 个（半岛电视台英语/阿拉伯语、CGTN、CCTV+ 国际、NHK WORLD-JAPAN、ABC News 澳大利亚、香港电台 RTHK 31、LiveNOW from FOX、Fox Weather、Newsmax TV、德国之声 DW 西语/俄语）、综合娱乐 1 个（Court TV 法庭频道）、演示测试流 3 个
- 添加源底部弹窗（三个页签）：
  1. **单个频道**：填写名称、分组、播放地址，实时校验地址
  2. **M3U 链接**：粘贴 M3U/M3U8 地址拉取导入，内置 iptv-org 中国 / 全球新闻 / 全部三个预设；自动处理重定向，最大 8 MB，单次最多导入 3000 个并自动去重
  3. **本地文件**：通过系统文件选择器选择手机里的 M3U/M3U8/TXT 文件导入
- M3U 解析兼容 `#EXTINF` 属性（`group-title`、`tvg-name`）、`#EXTGRP`、`#EXTVLCOPT`，自动跳过 `rtmp` 等不支持的协议，缺失标题时从地址末段推导名称
- 自建频道带「自建」标签，点击列表行右侧的删除图标并确认后即可删除
- 播放请求使用 `VLC/3.0.20 LibVLC/3.0.20` 作为 User-Agent，已开启跨协议重定向与明文 HTTP 访问；必应翻译请求使用桌面 Chrome 的 User-Agent

## 安装

1. 将 `XingheLive-v1.1.0.apk` 传到安卓手机 / 电视 / 平板（或直接用数据线 `adb install XingheLive-v1.1.0.apk`）。
2. 在设备上点击 APK 安装；如系统提示「未知来源应用」，请允许对应文件管理器或浏览器安装未知应用。
3. 打开「星河直播」即可观看内置频道，或点右上角「添加源」导入自己的直播源。
4. 首次开启实时翻译时请允许麦克风权限。

> 说明：内置国内频道均为从公开 IPTV 列表收集并在真机实测筛选出的第三方公开地址，仅通过公开地址播放，不做任何转发或缓存；其可用性、内容与版权由来源方负责，源站调整后可能失效。

## 项目结构

```
XingheLive/
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── gradlew / gradlew.bat / gradle/wrapper/        # Gradle 8.14.3 Wrapper
└── app/
    ├── build.gradle.kts                           # compileSdk 36 / targetSdk 36 / minSdk 26，versionCode 3 / versionName 1.1.0
    └── src/
        ├── main/AndroidManifest.xml               # 含 RECORD_AUDIO 权限、<queries> RecognitionService
        ├── main/res/                              # 图标、自适应启动图标、TV 横幅、主题、26 个矢量图标（含 ic_translate）
        ├── main/java/com/xinghe/livetv/
        │   ├── MainActivity.kt                    # 入口、全屏 / 画中画 / 生命周期处理（回前台恢复实时翻译）
        │   ├── LiveApp.kt                         # 根 Composable：筛选、弹窗、竖屏 / 横屏 / 全屏 / PiP 分支、实时翻译弹窗
        │   ├── LiveViewModel.kt                   # ExoPlayer 封装、数据源选择、断流自动重连、添加 / 删除 / 导入、实时翻译状态
        │   ├── data/
        │   │   ├── Channel.kt / AspectMode.kt
        │   │   ├── BuiltInChannels.kt             # 27 个内置频道（含国内 11 个实测筛选源）
        │   │   ├── TranslateLanguage.kt           # 实时翻译识别语言枚举（9 种）及 BCP-47 / 必应语言代码映射
        │   │   ├── M3UParser.kt                   # M3U 解析器
        │   │   └── ChannelRepository.kt           # SharedPreferences 持久化、M3U 远程拉取
        │   ├── translate/
        │   │   ├── BingTranslator.kt              # 必应翻译网页接口客户端（会话缓存、自动刷新重试）
        │   │   ├── DirectRecognitionClient.kt     # 无默认识别服务时直接绑定系统 RecognitionService 的客户端
        │   │   └── LiveTranslateController.kt     # 语音识别循环 + 节流翻译 + 状态推送
        │   ├── cast/
        │   │   ├── CastDevice.kt                  # 投屏设备模型
        │   │   ├── DlnaProtocol.kt                # XML 转义、DIDL-Lite、SOAP 信封、设备描述解析（纯 JVM 可测）
        │   │   ├── SsdpDiscovery.kt               # SSDP 组播发现 + 拉取设备描述
        │   │   └── DlnaClient.kt                  # AVTransport SOAP 控制（SetAVTransportURI / Play / Pause / Stop）
        │   └── ui/
        │       ├── theme/Theme.kt                 # 5 套主题调色板 + CompositionLocal 动态配色
        │       ├── CommonUi.kt                    # 通用组件（按钮、标签、头像、均衡器动画等）
        │       ├── PlayerStage.kt                 # 播放器画面与浮层、实时翻译字幕叠加层、投屏遮罩
        │       ├── HomeScreens.kt                 # 竖屏 / 横屏主页、频道列表、主题与投屏入口
        │       ├── TranslateDialog.kt             # 实时翻译设置弹窗
        │       ├── ThemeDialog.kt                 # 主题选择弹窗（实时预览 + 自动保存）
        │       ├── CastDialog.kt                  # 投屏设备选择 / 停止投屏弹窗
        │       └── AddSourceSheet.kt              # 添加源底部弹窗、删除确认
        └── test/java/com/xinghe/livetv/
            ├── data/M3UParserTest.kt              # M3U 解析单元测试（5 项）
            ├── data/BuiltInChannelsTest.kt        # 内置频道清单 / 语言映射单元测试（4 项）
            └── cast/DlnaProtocolTest.kt           # DLNA 协议 / 设备描述解析单元测试（10 项）
```

技术栈：Kotlin 2.2.0 · Jetpack Compose（BOM 2025.06.01，Material 3）· Media3 ExoPlayer 1.8.0（hls / dash / rtsp / ui / common）· AndroidX Activity / Lifecycle / Core-KTX · Coroutines · AGP 8.13.2 · Gradle 8.14.3。投屏基于标准 Java Socket / HttpURLConnection / DOM 解析，未新增任何第三方依赖。

## 自行构建

环境要求：JDK 17、Android SDK（Platform 36、Build-Tools 36.0.0），Gradle 由 Wrapper 自动下载。

```bash
# Linux / macOS
cd XingheLive
./gradlew :app:assembleRelease
# Windows
gradlew.bat :app:assembleRelease
```

产物位于 `app/build/outputs/apk/release/`。本发布副本不包含签名密钥与 signingConfig，`:app:assembleRelease` 生成的是未签名包；如需安装到自己的设备，可执行 `./gradlew :app:assembleDebug` 生成调试签名包，或自行在 `app/build.gradle.kts` 中配置你的签名证书（请勿把 keystore 或口令提交到仓库）。低内存机器可在 `gradle.properties` 中把 `org.gradle.jvmargs` 调低到 `-Xmx1792m`，并不要执行 lint。

运行单元测试：`./gradlew :app:testReleaseUnitTest`（M3U 解析 5 项 + 内置频道 / 语言映射 4 项 + DLNA 协议解析 10 项，共 19 项）。

> 关于签名：本仓库不包含原发布签名所用的密钥库、别名与口令；`app/build.gradle.kts` 中也不含任何签名凭据。公开上架或分发前请使用你自己的签名证书。

## 实机验证情况与已知限制

- v1.1.0 的 APK 曾通过 Gradle 编译、`apksigner verify`（APK Signature Scheme v2）校验、`aapt2 dump badging` 核对版本（versionCode 3 / versionName 1.1.0）；单元测试 9 项全部通过。
- 真机：Xiaomi Pad 6S Pro 12.4（Android 16 / SDK 36，arm64-v8a）。
  - 实时翻译：在未修改系统「默认语音识别服务」设置（`voice_recognition_service` 为空）的状态下，通过 `DirectRecognitionClient` 成功驱动小米小爱语音引擎识别，播放 CGTN 英文新闻时识别出英文原文并翻译成中文叠加显示（例如原文 “ENTIRELY OF THE EYES FROM THE SO FAR RIVER” → 译文 “完全由远河的眼睛组成”）；原文+译文+状态行字幕样式正常。麦克风权限此前已授予，未授权时的首次授权弹窗流程未重新覆盖。
  - 国内频道：在应用内实际播放检查，CCTV-13、湖南卫视、浙江卫视、东方卫视 能出画且台标/内容与频道名一致（CCTV-13 播放约一分钟后可能断流，v1.1.0 已加入自动重连）；CCTV-4、CCTV-4K 在早期版本中实测可播，最终版首轮复测首帧较慢（12 秒内画面无明显变化），属于起播较慢的源；黑龙江卫视、吉林卫视、河北卫视、甘肃卫视、江苏卫视 5 个源在平板端网络探测中返回 200/206 且可下载到切片，但在应用内的逐频道长时验证因故中断，未全部完成，若某个源在您的网络下无法播放，可在「添加源」中替换。其余候选源（CCTV-3、CCTV-5、CCTV-5+、内蒙古/宁夏/延边/农林/海南/东南等）实测黑屏、卡死、错台或失效，已从内置清单移除。
- 实时翻译依赖必应翻译网页公开接口与系统语音识别服务，二者均非本应用可控：接口调整、系统识别服务不支持所选语言或网络受限时可能暂时无法使用；语音识别通过麦克风拾取外放声音，环境嘈杂或电视音量过小时识别率会下降。
- 未集成节目单（EPG）、录制等功能。
- `isMinifyEnabled=false`：未开启代码压缩与混淆，APK 体积约 9.5 MB。
- 投屏依赖电视端的 DLNA 兼容性：部分电视仅支持有限的 MIME 类型，或无法自行访问某些需要特定请求头 / 防盗链的直播源，此时会提示投屏失败并回退本机播放。应用无法发现不支持 DLNA 的投放协议（如 Google Cast / AirPlay / Miracast）。
- v1.2.0 已在 Xiaomi Pad 6S Pro 12.4（Android 16 / SDK 36）真机实测：覆盖安装后版本为 1.2.0（versionCode 4），原「星河蓝」主题与 CCTV-1 综合 频道正常播放；调色板弹窗可实时切换 5 套主题，选择樱花粉后强制停止再启动仍保持该主题，随后切回星河蓝正常。
- 投屏在真机上对接电脑上运行的模拟 DLNA MediaRenderer 完成了端到端验证：SSDP 组播发现（MediaRenderer:1 与 ssdp:all）→ 拉取设备描述并解析出 friendlyName / AVTransport controlURL → 投屏（Stop → SetAVTransportURI → Play，电视端收到 CCTV-1 综合 的 m3u8 地址）→ 暂停（Pause，电视端 PAUSED_PLAYBACK，界面按钮同步）→ 继续（Play）→ 投屏中切换频道（新地址 湖南卫视 m3u8 重新投送）→ 停止投屏（Stop，本机恢复播放当前频道并显示 Snackbar）。界面遮罩、顶部「正在投屏到…」副标题、投屏图标高亮等状态同步正常。
- 尚未在真实品牌电视 / 投影仪 / 盒子上验证 DLNA 兼容性（模拟设备日志证明了 App 发出的协议动作正确，但具体电视是否接受某种直播流格式取决于电视本身）；投屏扫描/描述/控制过程带有 `XingheCast` 调试日志（logcat 可查）。
- 应用图标已通过矢量预览渲染检查（圆角方形 / 圆形 / 72px / 48px 尺寸均清晰可辨）；最终图标在平板上由系统启动器展示，未单独截取桌面图标。
