# 星河直播（XingheLive）

一款基于 Kotlin + Jetpack Compose + Media3（ExoPlayer）的安卓电视直播应用，界面与文案均为中文，适配手机竖屏、平板/电视横屏，并支持画中画、国内直播频道、「实时翻译」中文字幕、可切换主题与 DLNA 投屏。v1.3 起新增「本地视频」与「NAS 影视」两大点播栏目：可扫描本机媒体库 / 通过系统文件选择器添加视频（带缩略图封面），也可添加 SMB 或 WebDAV 协议的 NAS 影视库在线浏览、播放；点播支持进度条、倍速、断点续播与可开关的「自动连播下一集」。v1.4 新增可自定义的「设置」面板与栏目显示开关（直播 / 本地视频 / NAS 影视可各自隐藏或展示），顶栏改为跟随主题、沉浸适配的窄栏。v1.4.1 彻底修复 SMB 中文 / 外接存储共享的子目录路径问题，并在真实飞牛 fnOS NAS 上完成电影目录浏览、起播、进度跳转与重启续播实测。

- 包名：`com.xinghe.livetv`
- 版本：1.4.1（versionCode 10）
- minSdk 26 / targetSdk 36（Android 16），已按最新 Android 系统编译
- 安装包：`XingheLive-v1.4.1.apk`（发布密钥签名，与之前版本同签名可覆盖安装）；已随 GitHub 仓库发布在 `releases/XingheLive-v1.4.1.apk`，可直接下载

## v1.4.1 更新内容

1. **彻底修复 SMB 子目录 / 文件名路径错误（v1.4.0 只修好了共享连接，问题由真实 NAS 外接盘实测暴露）**
   - 现象：连接共享后能列出条目，但子目录名会多出父目录前缀（如「视频电影/」）、子项 URL 丢了一层（`smb://host/电影/` 而非 `smb://host/共享/视频/电影/`），进入子目录或播放文件失败；
   - 根因：jcifs-ng 2.1.10 的 `SmbFile(parent, name)` 在 parent 的 URL 不以 `/` 结尾时会被当成「非目录」解析；而 `SmbFile.name` 对目录本身带尾斜杠；
   - 修复：`SmbConnection.resolve(path, asDirectory)` 统一逐级构造——根 `smb://host:port/` → `共享名/` → `目录/…/`；浏览目录时每级都带尾斜杠，读取文件时最后一段文件名不带尾斜杠；`SmbBrowser.list` 对 `name` 做 `trimEnd('/')`；`SmbDataSource.open` 传 `asDirectory = false`。`VodRules.childPath` 与进度键不变；
   - 独立 jcifs-ng 探测对比：`new SmbFile(root, "共享/")`、`new SmbFile(share, "视频/")`、`new SmbFile(video, "电影/")` 均正确；不带尾斜杠时子项 URL 错位。修复后真机可正确列出、进入「外接存储-TOSHIBA MQ04UBB400/视频/电影」的 119 个条目（中文、空格、`[www.btsj6.com]` 等文件名原样显示）。
2. **「正在缓冲…」不再与中央的暂停 / 播放按钮重叠**
   - `BufferingIndicator` 由中央竖排大胶囊（30dp 转圈 + 文字）改为**画面右上角第二行的横向小胶囊**（14dp 转圈 + 11sp 文字，黑底 62% 半透明），直播与点播两个调用点统一；
   - 位置避开：左侧的点播标题 / 来源、右上角的「NAS 点播」角标、正中央的上一集 / 播放暂停 / 下一集按钮、底部进度条；也适用于竖屏的小播放器。
3. **飞牛 fnOS 实测（2026-12-28，192.168.1.42，账号 2440663745，管理员）**
   - NAS 端设置：系统设置 → 文件共享协议 → SMB → 「设置可见文件夹范围」→ 外接存储（原为「无」）→ 勾选 `sda/TOSHIBA MQ04UBB400` → 确定；SMB 共享列表随即变为 3 个：「权限」、「外接存储-TOSHIBA MQ04UBB400」、IPC$（jcifs-ng 枚举与 Python ftplib 验证）；
   - 应用内：NAS 影视 → 添加 NAS 服务器（SMB）：显示名称「飞牛影视」、服务器地址 192.168.1.42、端口 445、共享名「外接存储-TOSHIBA MQ04UBB400」、起始目录「/视频/电影」、用户名 2440663745、密码（用户提供，未入库）→「测试并保存」成功 → 进入目录 `/视频/电影`（119 项：文件夹与 MP4/MKV 视频，含《Barbie 4K》《阿凡达》《星际迷航3》《铃芽之旅》等）；
   - 播放：点击「Z犬八公.无水印.2023.HD1080P.AAC.H264.CHS-ENG.BT世界网.[www.btsj6.com].mp4」（6.23 GB）→ 成功起播（片头 iQIYI → 出品字幕 → 正片），进度 00:20 → 00:37 → 00:56 持续推进，左上角标题与「NAS 影视 · 飞牛影视 · /视频/电影」、右上「NAS 点播」角标、底部进度条 / 当前时间 / 倍速 / 静音 / 画中画 / 全屏均正常；
   - 进度跳转：点击进度条约 50% 位置（总长 2:05:05）→ 时间跳到 1:02:15，数秒后 1:02:23 → 1:02:27 继续播放并显示正片中段画面；
   - 断点续播：`am force-stop` 结束应用后重启 → NAS 服务器配置与密码仍保留 → 进入「飞牛影视」→ 再次点击同一部影片 → 直接从 1:02:41 继续（而非从头开始）；
   - 已知观察：右侧视频行的状态标签在起播 / 跳转的缓冲瞬间可能短暂显示「已暂停」，随后恢复「播放中」，不影响实际播放；自动连播关闭时播完停在结尾（本片未播完，到此逻辑沿用 v1.3.1 验证）。
4. 版本号升级为 1.4.1（versionCode 10），安装包 `releases/XingheLive-v1.4.1.apk` 随仓库发布（13,386,042 字节，SHA-256 `dde48be94a116290e01e0ef7fd0406ead0f70253faebd55334324255651c55d4`），与之前版本同签名（证书 SHA-256 `2f24a0ee…cad3b54d`）可覆盖安装。

## v1.4.0 更新内容

1. **新增「设置」面板（顶栏右侧齿轮按钮）**
   - 外观主题：五个主题色块（星河蓝 / 樱花粉 / 薄荷糖 / 梦幻紫 / 蜜桃橙）点击即实时预览并自动保存（与顶栏调色板按钮同一份设置）；
   - 栏目显示：分别隐藏 / 展示「直播模块」「本地视频」「NAS 影视」三个栏目（见下条）；
   - 播放：自动连播下一集开关（与本地视频 / NAS 目录页的开关同步，选择保存到本机）；
   - 内容与 NAS：「NAS 管理」一键前往 NAS 栏目查看 / 添加服务器；「重新扫描本机视频」刷新媒体库（未授权时提示先到本地视频页授权）；「清除缩略图缓存」释放封面内存缓存；
   - 关于：应用图标、版本号（读取 PackageInfo）、支持的功能与源码仓库地址。
2. **栏目可隐藏 / 展示（设置 → 栏目显示）**
   - 直播模块、本地视频、NAS 影视三项均有开关：直播模块默认开启，本地视频与 NAS 影视默认展示（与前版本一致），用户可自由隐藏或重新展示任一栏目；
   - 至少保留一个栏目可见：若某次关闭会导致三项全部隐藏，该操作被拒绝并提示「至少需要保留一个栏目，无法全部隐藏」；
   - 隐藏的栏目不再出现在栏目切换条中（竖屏底部 / 横屏右侧面板底部；只剩一个栏目时该栏目的胶囊占满切换条）；若隐藏的正是当前浏览中的栏目，自动切到下一个可见栏目（优先直播 → 本地视频 → NAS 影视）；正在播放的直播 / 点播视频不受任何影响；
   - 选择保存在本机 SharedPreferences（`tab_visible_live_v1` / `tab_visible_local_v1` / `tab_visible_nas_v1`，默认均为 true），下次启动仍然生效；若读取到损坏的全 false 配置，自动强制开启直播模块；
   - 规则抽为纯函数 `VodRules.applyTabVisibility`，`VodRulesTest` 新增 2 项（共 55 项），覆盖隐藏 / 重新展示 / 当前栏目回退 / 至少保留一个。
3. **顶栏改版：全宽、收窄、跟随主题沉浸适配**
   - 顶栏从右侧面板内移到整屏最上方、横跨全宽（竖屏与横屏一致），与下方内容区仍以 1dp 细分隔线分开；
   - 配色跟随当前主题（`LocalXinghePalette`）：背景为 `inkDeep → inkTop` 竖向渐变，文字 / 图标使用 `textPrimary` / `textSecondary` / `textTertiary`，Logo 与主操作胶囊使用主题 `AccentGradient` + `onAccent`，分隔线使用主题 `stroke`；系统状态栏图标随主题明暗切换（深色主题浅色图标、樱花粉等浅色主题深色图标）；
   - 收窄：顶栏内容行高由 56dp 收窄到 46dp，Logo 26dp、标题 16sp、副标题 9sp、图标按钮 34dp、主操作胶囊更紧凑；
   - 排布：左侧为 Logo +「星河直播」标题与副标题；右侧依次为 主题切换（调色板）、搜索（仅直播栏目）、主操作胶囊（+ 添加源 / 添加视频 / 添加 NAS）、设置（齿轮，最右端）。
4. **修复 SMB 中文共享名无法访问的 bug（初步；子目录 / 文件路径问题见 v1.4.1 第 1 条，以 v1.4.1 为准）**
   - 根因：jcifs-ng 2.1.10 的 `SmbFile(String url)` 不会解码 URL 里的百分号编码——旧版 `SmbConnection` 用 `percentEncodeSegment(share)` 拼成 `smb://host/%E6%9D%83%E9%99%90/`，飞牛 fnOS 的 SMB 服务端返回「The network name cannot be found」；
   - 修复：`SmbConnection` 改为以主机根 `SmbFile("smb://host:port/")` 为起点，共享名与之后每一级目录 / 文件名都用「父 SmbFile + 原始名称」逐段构造（`SmbFile(cur, segment)`），由 jcifs-ng 按 SMB URL 规范处理中文、空格、#、& 等字符；`resolve()` 对目录浏览与 `SmbDataSource` 读取文件共用同一路径解析；
   - 用 jcifs-ng 独立探测程序对比了五种构造方式：原始中文 URL 与「父对象 + 名称」均成功列出共享「权限」，百分号编码 URL 失败；修复后在平板应用内端到端成功添加并进入该共享（见下方验证记录）。
5. 版本号升级为 1.4.0（versionCode 9），安装包 `releases/XingheLive-v1.4.0.apk` 随仓库发布（13,369,658 字节，SHA-256 `5684391dace77c540b0d5e46620de1d692c65959c38bbcd7580c65192c7f009e`），与之前版本同签名（证书 SHA-256 `2f24a0ee…cad3b54d`）可覆盖安装。

## v1.3.1 更新内容

1. **「自动连播下一集」改为可开关，默认关闭**
   - 本地视频 / NAS 视频播完后默认停在结尾，不再自动播放下一个视频；控制层提示「已播放完毕 · 可点下一集继续，或重新播放」，播放键可从头重播当前视频；
   - 「本地视频」页顶部卡片下方与 NAS 目录浏览页顶部各有一个「自动连播下一集」开关：关闭时明确提示“播完当前视频后停止”，打开后播完当前视频才会自动播放列表里的下一个视频；
   - 选择保存在本机，下次启动仍然生效；手动点「下一集 / 上一个视频」始终可用，不受开关影响。
2. **本地视频列表显示缩略图封面**
   - 本地视频（媒体库扫描到的与手动添加的）每行左侧显示 16:9 圆角缩略图封面，右下角叠加时长角标；行内的时长、大小、来源文字保留；
   - 缩略图在 IO 线程异步解码：Android 10+ 优先用系统 `ContentResolver.loadThumbnail`（已处理视频旋转方向），失败或 Android 8.x 退回 `MediaMetadataRetriever` 取帧；生成中或无法生成时显示蓝紫渐变 + 电影图标占位，不影响点击播放；
   - 缩略图以 16MB LRU 内存缓存复用，列表滚动不重复解码；解码失败的视频本次会话不再重复尝试。
3. 版本号升级为 1.3.1（versionCode 8），安装包 `releases/XingheLive-v1.3.1.apk` 随仓库发布（13,352,390 字节，SHA-256 `f675c811b6f4eba548fca599ac2b992f546fe63ddbc5fa15893b56c7da8a4bbc`）。

## v1.3.0 更新内容

1. **新增「本地视频」栏目**
   - 栏目切换：竖屏主页底部、横屏右侧面板底部新增「直播 / 本地视频 / NAS 影视」切换条；切换栏目只换浏览区域，不打断正在播放的内容（直播与点播共用左侧 / 上方播放器）；
   - 扫描本机视频：请求 `READ_MEDIA_VIDEO`（Android 13+）或 `READ_EXTERNAL_STORAGE`（Android 12 及以下），用 MediaStore 列出平板上的视频（按最近修改排序，显示时长、大小与来源）；首次进入时若尚未授权只显示引导卡，不主动弹权限窗；
   - 添加视频：通过系统文件选择器多选视频（SAF，无需存储权限），申请持久读取授权，加入「已添加的视频」并记住，重启仍保留；可从列表移除（只移除列表项和授权，不删除平板里的原文件）；
   - 列表行高亮当前播放视频，并显示「播放中 / 已暂停 / 已播完」标签与音频柱动画。
2. **新增「NAS 影视」栏目：支持 SMB 与 WebDAV**
   - 添加 NAS 服务器：协议切换 SMB / WebDAV；SMB 填服务器地址、端口（默认 445）、共享名、起始目录、用户名、密码、域名（可选）；WebDAV 填地址（`http://` / `https://`，可省略协议自动补 `http://`，地址可自带子路径）、起始目录、用户名、密码；
   - 「测试并保存」：保存前真实连接并列出起始目录，成功才保存；认证失败、找不到共享名、目录不存在、端口/地址错误、连接超时等均有中文错误提示；
   - 服务器列表：显示名称、协议标签、地址、账号与起始目录；可删除（二次确认，删除会清除本机保存的地址与账号密码；若正在播放该 NAS 的视频则停止点播并恢复直播）；
   - 目录浏览：只显示子文件夹与可播放的视频（MP4 / MKV / WebM / TS / MOV / M4V / FLV / 3GP / 3G2 / MPG / MPEG / WMV / ASF / OGV 等，过滤隐藏文件与 `@eaDir`、`#recycle`、`$RECYCLE.BIN` 等系统目录）；文件夹优先、按名称排序；点击文件夹进入，点击视频即播（播放队列 = 当前目录下的全部视频）；顶部显示当前路径与刷新按钮；系统返回键先回上一级目录，在起始目录时返回服务器列表；
   - SMB：基于 jcifs-ng 2.1.10（SMB2 / SMB3，兼容 SMB1 协商），支持账号密码与域名、自定义端口、匿名 / guest（用户名密码留空）；视频通过自定义 `SmbDataSource`（`SmbRandomAccessFile` 随机读取）直接交给 ExoPlayer，拖动进度条时从目标位置继续读；
   - WebDAV：PROPFIND（Depth: 1）列目录、解析 207 Multi-Status（兼容绝对 URL href、百分号编码的中文 / 空格 / `+`、多 propstat、默认命名空间）；视频用 HTTP GET 带 Basic 鉴权与 Range 请求直接播放。
3. **点播播放体验（本地与 NAS 共用同一个 ExoPlayer）**
   - 点播控制层：顶部标题 / 来源 / 角标，中间上一集 / 播放暂停 / 下一集，底部可拖动、可点击的进度条 + 当前时间 / 总时长 + 倍速（0.5x → 0.75x → 1.0x → 1.25x → 1.5x → 2.0x 循环）、静音、画中画、全屏；播放中 4.2 秒无操作自动隐藏控制条；
   - 竖屏点播时，「正在播放」条切换为点播信息条（标题、来源标签、进度时间、状态 / 倍速、上一集 / 下一集 / 全屏）；
   - 断点续播：每个视频独立记录播放位置（≥5 秒才记录，播放中每 5 秒以及暂停 / 切换 / 退出 / 切后台时保存）；距离结尾不足 10 秒或进度超过 97% 视为看完，不续播并清除进度；再次播放自动跳到上次位置并 Snackbar 提示“已从 mm:ss 继续播放”；播完自动清除进度；
   - 点播与直播互不干扰：播放器事件按当前模式分发，直播列表的“正在播放”状态在点播时不会被误标；点播时自动关闭直播的实时翻译；若正在 DLNA 投屏，开始点播会先停止电视端播放；点播支持全屏、画中画（按 Home 自动进入 PiP 同样适用于点播）与静音；
   - 点播出错时有中文说明（认证失败、文件不存在 / 被移动、格式不支持、解码失败、网络超时等），可「重试」或「下一集」。
4. 权限与依赖：AndroidManifest 新增 `READ_MEDIA_VIDEO`、`READ_EXTERNAL_STORAGE`（maxSdkVersion 32）；新增依赖 `eu.agno3.jcifs:jcifs-ng:2.1.10`（SMB 客户端）；新增矢量图标 `ic_video_library`、`ic_server`、`ic_movie`。
5. 数据保存：NAS 服务器配置（含账号密码）、已添加的本地视频、续播进度、自动连播开关保存在应用私有 SharedPreferences（`xinghe_vod_prefs`），不会上传到任何服务器。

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

**本地视频 / NAS 影视（v1.3 新增）**
- 栏目切换条（直播 / 本地视频 / NAS 影视）：竖屏底部、横屏右侧面板底部；不打断正在播放的内容
- 栏目显示（v1.4，设置 → 栏目显示）：直播模块默认开启；本地视频、NAS 影视可自由隐藏 / 展示，至少保留一个可见；隐藏的栏目不出现在切换条中，选择自动保存
- 设置面板（v1.4，顶栏最右端齿轮）：外观主题、栏目显示、自动连播开关、NAS 管理、重新扫描本机视频、清除缩略图缓存、关于版本
- 本地视频：媒体库扫描 + 文件选择器多选添加；缩略图封面 + 时长角标；行内显示时长 / 大小 / 来源与播放状态
- NAS：SMB（SMB2/3、自定义端口、域名、匿名或账号密码）与 WebDAV（Basic 鉴权、PROPFIND 浏览、HTTP Range 播放）；测试连接后保存；目录浏览与返回键逐级返回；删除服务器二次确认
- 点播控制层：进度条拖动 / 点击跳转、当前 / 总时长、上一集 / 下一集、倍速 0.5x–2x、静音、画中画、全屏；竖屏点播信息条；4.2 秒自动隐藏
- 断点续播：每视频独立记录、看完自动清除、续播时提示上次位置
- 自动连播下一集开关：默认关闭（播完当前视频即停止）；开启后播完自动播放列表中的下一个；选择保存在本机

**实时翻译**
- 字幕层：译文 18sp 加粗白字（最多 3 行）+ 原文 12sp + 状态行（「实时翻译 · 正在聆听…」等），黑底半透明圆角底；播放出错 / 画中画时不显示
- 识别过程中先对中间结果节流翻译（至少 10 个字符、间隔 ≥1.6 秒），句末再对最终结果翻译一次；识别循环自动重启，持续出字幕
- 应用退到后台（非画中画）暂停识别，回到前台自动恢复；切换识别语言立即重启识别
- 连续出错自动退避重试并重建识别器；未授权麦克风 / 没有可用识别服务时给出中文错误提示

**界面**
- 深色主题（墨蓝底 + 蓝青渐变），标题栏、16:9 播放卡片、正在播放条、分类胶囊、频道列表
- **可切换主题**：星河蓝 / 樱花粉 / 薄荷糖 / 梦幻紫 / 蜜桃橙，顶栏调色板按钮或「设置 → 外观主题」实时预览并自动保存；樱花粉为淡粉浅色主题，猫爪 + 草莓背景图案点缀，右侧频道面板 15% 不透明度；顶栏（全宽、46dp 窄栏）颜色跟随主题沉浸适配，以 1dp 主题色细分隔线与下方内容区分开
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

1. 从 GitHub 仓库的 [`releases/XingheLive-v1.3.1.apk`](releases/XingheLive-v1.3.1.apk) 下载安装包（或使用本地同名文件），传到安卓手机 / 电视 / 平板（或直接用数据线 `adb install XingheLive-v1.3.1.apk`）。
2. 在设备上点击 APK 安装；如系统提示「未知来源应用」，请允许对应文件管理器或浏览器安装未知应用。
3. 打开「星河直播」即可观看内置频道，或点右上角「添加源」导入自己的直播源。
4. 首次开启实时翻译时请允许麦克风权限。

> 说明：内置国内频道均为从公开 IPTV 列表收集并在真机实测筛选出的第三方公开地址，仅通过公开地址播放，不做任何转发或缓存；其可用性、内容与版权由来源方负责，源站调整后可能失效。

## 项目结构

```
XingheLive/
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── gradlew / gradlew.bat / gradle/wrapper/        # Gradle 8.14.3 Wrapper
├── keystore/xinghe-release.jks                    # 发布签名（口令见 app/build.gradle.kts）
├── releases/XingheLive-v1.3.1.apk                 # 正式发布安装包（随仓库提供，供直接下载）
└── app/
    ├── build.gradle.kts                           # compileSdk 36 / targetSdk 36 / minSdk 26，versionCode 8 / versionName 1.3.1
    └── src/
        ├── main/AndroidManifest.xml               # RECORD_AUDIO、READ_MEDIA_VIDEO、READ_EXTERNAL_STORAGE(≤32)、<queries> RecognitionService
        ├── main/res/                              # 图标、自适应启动图标、TV 横幅、主题、矢量图标（v1.3 新增 ic_video_library / ic_server / ic_movie）
        ├── main/java/com/xinghe/livetv/
        │   ├── MainActivity.kt                    # 入口、全屏 / 画中画（直播与点播）/ 生命周期处理
        │   ├── LiveApp.kt                         # 根 Composable：筛选、弹窗、本地/NAS 入口、竖屏 / 横屏 / 全屏 / PiP 分支
        │   ├── LiveViewModel.kt                   # 直播 ExoPlayer 封装、断流重连、频道管理、本地视频与 NAS 状态管理
        │   ├── VodStates.kt                       # VodState / LocalUiState / NasUiState
        │   ├── VodPlaybackController.kt           # 点播控制器：播放队列、续播进度、倍速、自动连播判断、各类 MediaSource 构造
        │   ├── data/
        │   │   ├── Channel.kt / AspectMode.kt
        │   │   ├── BuiltInChannels.kt             # 内置直播频道
        │   │   ├── TranslateLanguage.kt / M3UParser.kt / ChannelRepository.kt
        │   │   └── vod/
        │   │       ├── VodModels.kt               # VodItem / NasServer / NasEntry / NasForm 等模型
        │   │       ├── VodRules.kt                # 纯规则：续播判定、自动连播、排序过滤、路径/URL 编解码、NAS 表单校验
        │   │       ├── VodRepository.kt           # 点播持久化：NAS 配置、手动添加的视频、进度、自动连播开关
        │   │       ├── LocalVideoRepository.kt    # MediaStore 扫描、SAF 导入与元数据读取
        │   │       ├── NasBrowser.kt              # NasBrowser 接口、WebDavBrowser、中文错误翻译
        │   │       ├── WebDavProtocol.kt          # WebDAV PROPFIND 请求体与 207 响应解析（纯 JVM 可测）
        │   │       └── SmbBrowser.kt              # SmbConnection（jcifs-ng 会话）与 SMB 目录浏览
        │   ├── player/
        │   │   └── SmbDataSource.kt               # ExoPlayer 的 SMB 随机读取 DataSource（SmbRandomAccessFile）
        │   ├── translate/                         # 实时翻译（BingTranslator / DirectRecognitionClient / LiveTranslateController）
        │   ├── cast/                              # DLNA 投屏（CastDevice / DlnaProtocol / SsdpDiscovery / DlnaClient）
        │   └── ui/
        │       ├── theme/Theme.kt                 # 5 套主题调色板 + CompositionLocal 动态配色
        │       ├── CommonUi.kt                    # 通用组件（按钮、渐变胶囊、标签、头像、均衡器动画等）
        │       ├── PlayerStage.kt                 # 播放器画面与浮层：直播控制层 + 点播控制层（进度条/倍速/切集）+ 字幕/投屏遮罩
        │       ├── HomeScreens.kt                 # 竖屏 / 横屏主页、直播频道列表、栏目切换入口
        │       ├── VodScreens.kt                  # 栏目切换条、点播信息条、自动连播开关、本地视频页、NAS 服务器/目录页
        │       ├── VodThumbnails.kt               # 本地视频缩略图加载（loadThumbnail / MediaMetadataRetriever + LRU 缓存）
        │       ├── AddNasSheet.kt                 # 添加 NAS 服务器底部弹窗（SMB / WebDAV 表单 + 测试连接）
        │       ├── SettingsSheet.kt                # 设置面板（v1.4：外观主题、栏目显示、自动连播、NAS 管理、重新扫描、清除缓存、关于）
        │       ├── TranslateDialog.kt / ThemeDialog.kt / CastDialog.kt
        │       └── AddSourceSheet.kt              # 添加直播源底部弹窗、删除确认
        └── test/java/com/xinghe/livetv/
            ├── data/M3UParserTest.kt              # M3U 解析单元测试（5 项）
            ├── data/BuiltInChannelsTest.kt        # 内置频道清单 / 语言映射单元测试（4 项）
            ├── cast/DlnaProtocolTest.kt           # DLNA 协议 / 设备描述解析单元测试（10 项）
            ├── vod/VodRulesTest.kt                # 点播规则单元测试（26 项：格式化、续播/自动连播、栏目显示、路径与 URL、表单校验）
            └── vod/WebDavProtocolTest.kt          # WebDAV 协议解析单元测试（10 项）
```

技术栈：Kotlin 2.2.0 · Jetpack Compose（BOM 2025.06.01，Material 3）· Media3 ExoPlayer 1.8.0（hls / dash / rtsp / ui / common）· AndroidX Activity / Lifecycle / Core-KTX · Coroutines · AGP 8.13.2 · Gradle 8.14.3。投屏基于标准 Java Socket / HttpURLConnection / DOM 解析；NAS 的 WebDAV 也只用 JDK HttpURLConnection + DOM；v1.3 仅新增一个第三方依赖 `eu.agno3.jcifs:jcifs-ng:2.1.10`（SMB2/3 客户端，传递依赖 slf4j-api、bcprov-jdk18on）。

## 自行构建

环境要求：JDK 17、Android SDK（Platform 36、Build-Tools 36.0.0），Gradle 由 Wrapper 自动下载。

```bash
# Linux / macOS
cd XingheLive
./gradlew :app:assembleRelease
# Windows
gradlew.bat :app:assembleRelease
```

产物位于 `app/build/outputs/apk/release/app-release.apk`，已通过 `signingConfigs.release` 自动签名。低内存机器可在 `gradle.properties` 中把 `org.gradle.jvmargs` 调低到 `-Xmx1792m`，并不要执行 lint。

运行单元测试：`./gradlew :app:testReleaseUnitTest`（M3U 解析 5 项 + 内置频道 / 语言映射 4 项 + DLNA 协议解析 10 项 + 点播规则 26 项 + WebDAV 协议解析 10 项，共 55 项）。

发布签名信息（仅用于本应用自签名分发）：keystore `keystore/xinghe-release.jks`，别名 `xinghe`，storePassword / keyPassword 均为 `xinghelive2026`，RSA 2048，有效期 10000 天，证书主题 `CN=Xinghe Live, OU=Mobile, O=Xinghe, L=Xian, ST=Shaanxi, C=CN`。

## 实机验证情况与已知限制

- 发布 APK 已通过 Gradle 编译、`apksigner verify`（APK Signature Scheme v2）校验、`aapt2 dump badging` 核对版本（versionCode 3 / versionName 1.1.0）；单元测试 9 项全部通过。
- 真机：Xiaomi Pad 6S Pro 12.4（Android 16 / SDK 36，arm64-v8a）。
  - 实时翻译：在未修改系统「默认语音识别服务」设置（`voice_recognition_service` 为空）的状态下，通过 `DirectRecognitionClient` 成功驱动小米小爱语音引擎识别，播放 CGTN 英文新闻时识别出英文原文并翻译成中文叠加显示（例如原文 “ENTIRELY OF THE EYES FROM THE SO FAR RIVER” → 译文 “完全由远河的眼睛组成”）；原文+译文+状态行字幕样式正常。麦克风权限此前已授予，未授权时的首次授权弹窗流程未重新覆盖。
  - 国内频道：在应用内实际播放检查，CCTV-13、湖南卫视、浙江卫视、东方卫视 能出画且台标/内容与频道名一致（CCTV-13 播放约一分钟后可能断流，v1.1.0 已加入自动重连）；CCTV-4、CCTV-4K 在早期版本中实测可播，最终版首轮复测首帧较慢（12 秒内画面无明显变化），属于起播较慢的源；黑龙江卫视、吉林卫视、河北卫视、甘肃卫视、江苏卫视 5 个源在平板端网络探测中返回 200/206 且可下载到切片，但在应用内的逐频道长时验证因故中断，未全部完成，若某个源在您的网络下无法播放，可在「添加源」中替换。其余候选源（CCTV-3、CCTV-5、CCTV-5+、内蒙古/宁夏/延边/农林/海南/东南等）实测黑屏、卡死、错台或失效，已从内置清单移除。
- 实时翻译依赖必应翻译网页公开接口与系统语音识别服务，二者均非本应用可控：接口调整、系统识别服务不支持所选语言或网络受限时可能暂时无法使用；语音识别通过麦克风拾取外放声音，环境嘈杂或电视音量过小时识别率会下降。
- 未集成节目单（EPG）、录制等功能。
- `isMinifyEnabled=false`：未开启代码压缩与混淆，1.3.1 的 APK 体积约 13.4 MB（体积增长主要来自 jcifs-ng / BouncyCastle 依赖）。
- 投屏依赖电视端的 DLNA 兼容性：部分电视仅支持有限的 MIME 类型，或无法自行访问某些需要特定请求头 / 防盗链的直播源，此时会提示投屏失败并回退本机播放。应用无法发现不支持 DLNA 的投放协议（如 Google Cast / AirPlay / Miracast）。
- v1.3.0 / v1.3.1 验证记录（Xiaomi Pad 6S Pro 12.4，Android 16 / SDK 36）：
  - 构建与静态校验：1.3.1（versionCode 8）经 Gradle 编译打包成功，`apksigner verify` 确认 APK Signature Scheme v2 有效且证书与此前版本一致（SHA-256 `2f24a0ee…cad3b54d`），`aapt2 dump badging` 核对版本、minSdk 26 / targetSdk 36 与 `READ_MEDIA_VIDEO`、`READ_EXTERNAL_STORAGE(maxSdkVersion=32)` 权限；单元测试 53 项全部通过（新增 34 项）；已核对 APK 的 dex 中包含 `VideoThumbnailLoader`、`AutoPlayNextToggle`、`auto_play_next_v1`、`SmbDataSource` 与 jcifs-ng 的 SMB 类。
  - 真机安装：1.3.0（versionCode 7）与 1.3.1（versionCode 8）均同签名覆盖安装成功，启动无崩溃。
  - 真机 · 本地视频：用「扫描本机视频」触发系统媒体权限并授权后，媒体库正确列出平板上的 153 个视频（时长、大小、来源、按最近修改排序）；在应用内先后点播 `suidao.ts`、`kuosan.mp4`、`lizi.ts`、`mmexport1783167827659.mp4` 等多个本地视频均正常出画；点播控制层显示标题、来源、「本地播放」角标、进度条与当前时间 / 总时长（如 00:03 / 00:07）、倍速 1.0x 及静音 / 画中画 / 全屏按钮，竖屏视频按原比例显示（左右留黑边不裁剪）；直播与点播切换、横向列表「播放中」高亮与音频柱正常。1.3.1 重新启动后，本地视频页已看到「自动连播下一集 · 已关闭」开关（默认关闭）以及每个视频的缩略图封面与时长角标（`loadThumbnail` 在平板上成功生成封面）。
  - 真机 · 自动连播行为（播完是否停在结尾 / 开启后是否自动下一个）与 NAS 目录浏览、视频播放尚未完成真机逐项验证：测试过程中收到「中止测试」要求，随即停止；该部分仅通过代码走查、纯规则单元测试（`nextIndexOnEnded` 覆盖关闭 / 开启 / 尾项 / 越界）与编译验证。**后续：用户已在平板上实际测试并确认 1.3.1 正常（含自动连播开关与本地视频缩略图封面）。**
  - NAS 的 WebDAV 服务端：用本机 Python 编写的临时 WebDAV 测试服务器（Only for 验证，非项目交付物）经 curl 验证了 207 Multi-Status、无凭据 / 错密码返回 401、正确凭据 GET 200、Range 请求返回 206 与 Content-Range、中文及空格路径的百分号编码、子目录与 404；应用内已实际打开「添加 NAS 服务器」表单、SMB 与 WebDAV 表单切换、字段与密码遮罩界面；但 NAS 的完整添加保存、目录浏览、视频播放未在真机上完成（中止测试；测试环境局域网内也没有在线的真实 NAS）。
  - SMB：SMB2/3 客户端（jcifs-ng）与自定义 SmbDataSource 已编译进 APK 并通过代码走查，**尚未连接真实 NAS 或 SMB 服务器做端到端播放验证**；不同品牌 NAS 的 SMB 共享配置、权限与兼容性（如只允许 SMB1、只允许 SMB3 加密、需要域名等）可能需要按实际环境调整，遇到问题请把提示信息反馈。
  - WebDAV 使用 https 自签名证书的 NAS 可能因系统不信任证书而失败（未实现自定义证书信任）；SMB / WebDAV 的视频能否播放最终取决于 ExoPlayer 是否支持该文件的容器与编码（AVI、RMVB 等不支持）。
- v1.4.0 验证记录（2026-12-28，Xiaomi Pad 6S Pro 12.4，Android 16 / SDK 36）：
  - 构建与静态校验：1.4.0（versionCode 9）Gradle 编译打包成功；`apksigner verify` 确认 v2 签名有效、证书 SHA-256 与此前版本一致；`aapt2 dump badging` 核对 versionCode 9 / versionName 1.4.0；单元测试 55 项全部通过（新增栏目显示 2 项）。
  - 真机安装：同签名覆盖安装成功，启动无崩溃。
  - 顶栏与设置：横屏实机确认顶栏为全宽 46dp 窄栏，樱花粉主题下为粉色渐变、状态栏深色图标；切到星河蓝后顶栏变为深蓝渐变、标题 / 图标 / 状态栏变浅色，切回樱花粉正常；右侧依次为调色板、搜索、粉色渐变「+ 添加源」胶囊与最右端齿轮；点击齿轮弹出设置面板（外观主题 / 栏目显示 / 播放 / 内容与 NAS / 关于），其中「重新扫描本机视频」显示当前 149 个视频，自动连播显示已关闭。
  - 栏目显示：在设置中关闭「本地视频」「NAS 影视」后，底部切换条只剩「直播」一个胶囊；重新打开后恢复三个栏目；隐藏 / 展示状态保存到本机，重启后保持；三个开关默认全部开启（直播模块默认开启）。
  - NAS 实测（真实飞牛 fnOS NAS，局域网 192.168.1.42，开放 SMB 445 / FTP 21 / Web 5666 / MiniDLNA 8200）：用用户提供的账号通过 jcifs-ng 登录成功并枚举共享（仅「权限」与 IPC$）；修复 SMB 中文共享名后，在平板应用内「NAS 影视 → 添加 NAS 服务器」选择 SMB，显示名称「飞牛NAS」、地址 192.168.1.42、端口 445、共享名「权限」、用户账号与密码（由用户在平板上输入，未写入仓库），点击「测试并保存」成功保存并进入目录浏览页（标题「飞牛 NAS」、路径 `/`、刷新按钮、自动连播下一集开关）。该共享中实际只有一份 CSV（飞牛文件权限导出），应用正确过滤后显示「这个目录里没有视频」——认证、保存与目录列举已在真机端到端验证。
  - （历史记录：v1.4.0 当时该账号可见的共享「权限」中没有视频，WebDAV 端口未开放，所以视频播放尚未验证。后续已在 NAS 上把外接盘 `外接存储-TOSHIBA MQ04UBB400` 设为 SMB 可见，并在 v1.4.1 完成电影目录浏览、起播、跳转与重启续播实测——见 v1.4.1 更新内容第 3 条。）
- v1.4.1 验证记录（2026-12-28，Xiaomi Pad 6S Pro 12.4，Android 16 / SDK 36）：
  - 构建与静态校验：1.4.1（versionCode 10）经 Gradle 编译打包成功；`apksigner verify` 确认 v2 签名有效、证书一致；`aapt2 dump badging` 核对 versionCode 10 / versionName 1.4.1；单元测试 55 项全部通过；最终 APK 13,386,042 字节，SHA-256 `dde48be9…51c55d4`。
  - 真机安装：同签名覆盖安装成功（保留已保存的 NAS 配置与续播进度），启动无崩溃。
  - SMB 子目录修复：在应用内实际列出并进入外接盘共享的 119 个电影条目，目录名、中文 / 空格 / 方括号视频名显示正确；点击 6.23 GB 的 1080P H.264 MP4 成功出画并持续播放；进度条中段跳转（1:02:15）后继续播放；force-stop 重启后再次播放同一视频从 1:02:41 续播。
  - 缓冲提示位置：`BufferingIndicator` 两个调用点改为右上角第二行的横向小胶囊（14dp 转圈 + 11sp「正在缓冲…」），不再与中央按钮重叠；该位置调整为代码走查与编译验证（未单独截取到缓冲瞬间截图）。
  - 未测项：4K HEVC / HDR（含 DV）大文件（15–27 GB）的长时间顺畅播放与具体起播耗时未逐一验证（本次只完整测了 1080P MP4 一部）；WebDAV 仍只有模拟服务器协议测试；FTP 尚未在应用内支持（后续版本）。
- v1.2.0 已在 Xiaomi Pad 6S Pro 12.4（Android 16 / SDK 36）真机实测：同签名覆盖安装后版本为 1.2.0（versionCode 4），原「星河蓝」主题与 CCTV-1 综合 频道正常播放；调色板弹窗可实时切换 5 套主题，选择樱花粉后强制停止再启动仍保持该主题，随后切回星河蓝正常。
- 投屏在真机上对接电脑上运行的模拟 DLNA MediaRenderer 完成了端到端验证：SSDP 组播发现（MediaRenderer:1 与 ssdp:all）→ 拉取设备描述并解析出 friendlyName / AVTransport controlURL → 投屏（Stop → SetAVTransportURI → Play，电视端收到 CCTV-1 综合 的 m3u8 地址）→ 暂停（Pause，电视端 PAUSED_PLAYBACK，界面按钮同步）→ 继续（Play）→ 投屏中切换频道（新地址 湖南卫视 m3u8 重新投送）→ 停止投屏（Stop，本机恢复播放当前频道并显示 Snackbar）。界面遮罩、顶部「正在投屏到…」副标题、投屏图标高亮等状态同步正常。
- 尚未在真实品牌电视 / 投影仪 / 盒子上验证 DLNA 兼容性（模拟设备日志证明了 App 发出的协议动作正确，但具体电视是否接受某种直播流格式取决于电视本身）；投屏扫描/描述/控制过程带有 `XingheCast` 调试日志（logcat 可查）。
- 应用图标已通过矢量预览渲染检查（圆角方形 / 圆形 / 72px / 48px 尺寸均清晰可辨）；最终图标在平板上由系统启动器展示，未单独截取桌面图标。
