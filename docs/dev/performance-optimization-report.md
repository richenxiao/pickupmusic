# 性能优化报告（2026-11-18）

- 工作目录：`E:\Software\AndroidPhone\pickupmusic-main`
- 分支 / 基线：`anim/home`（HEAD `9452138`，全部改动**未提交**，留人工 review）
- 范围：UI 流畅度（首页 / 列表 / 歌手 / 专辑 / 歌词 / 设置）、运行时（DB / 解码 / 缓存 / 播放）、APK 体积、启动
- 验收口径：所有"是否更快/更小"的论断均来自**实测**（gfxinfo / `am start -W` / APK zipfile 分析），区分"实测"与"理论"

> ⚠️ **模拟器测量基准声明**：本机为 x86_64 模拟器（SwiftShader 软渲 GPU）。
> 任何 dump 采集都注入 30–40ms/帧的开销，所以"应用帧耗时"指标被环境**主导**，
> 只能看**相对变化**，不能看绝对值。真机数据须以用户验收为准。

---

## 1. 总览

本轮只做**确定性、低风险、可回退**的优化，不重写成熟模块、不动播放/歌词同步/取色算法/图片库。

| 类别 | 改动 | 状态 |
| --- | --- | --- |
| 主线程 CPU | `libSignature()` 由"每次排序全部 override map"改为版本计数器 | ✅ 实测编译+单测+设备 |
| 主线程 CPU | `sortedSongs()` 加缓存；库列表钉选排序 `remember` | ✅ 实测设备排序切换正常 |
| 图片解码 | `rememberCandidateArt` 内存命中即返回，不再重复解码 | ✅ 单测+设备 |
| 网络 | 候选图/写真下载复用共享 `OkHttpClient`（原每次新建） | ✅ 编译+单测 |
| 内存 | `memCandidates` 由条目数上限（24，无界字节）改为字节上限（32MB） | ✅ 编译+单测 |
| 磁盘 I/O | `CoverDiskCache.trimIfNeeded` 改为按估算容量惰性触发（原每次写都全目录扫描） | ✅ 编译+单测 |
| 耗电/后台 | 相邻曲封面预热加 `playerOpen` 闸门（原每次切歌都解 4 张图） | ✅ 设备验证播放不受影响 |
| 协程 | `rememberCoverPalette` 去掉 50ms×30 轮询，改 `paletteRevision` 版本驱动 | ✅ 设备验证颜色正常 |
| APK 体积 | `pickupmusic.png`（1254² 全彩 logo）降至 512² | ✅ 实测 -1.88MB |

**单元测试**：`./gradlew :app:testDebugUnitTest` → **1357 通过 / 9 跳过 / 0 失败**（与改动前一致，无回归）。

---

## 2. UI FPS 优化

### 2.1 库列表签名校验去排序（`MainViewModel.libSignature()`）— P0

- **机制**：`lib()` / `albumsMap()` / `artistsMap()` / `sortedSongs()` 是全部列表页的公共数据入口，每次调用先算 `libSignature()` 决定是否命中缓存。旧实现对 `ignored`/`trashIds`/`aliases`/`albumOverrides`/`albumInfoOverrides`/`trackInfoOverrides`/`trackAlbumMoves`/拆分方案 **每次都 `sorted()`+`hashCode()`**，千级曲库下是毫秒级主线程开销，且这些调用在重组链路上每帧可能跑几十次。
- **修复**：为每个派生输入加一个 `libVer*` 修订号，赋值点（Flow 收集 + 乐观写）各 `+1`；`libSignature()` 只拼这些 Int 与 `tracksRaw.size/firstId`。
- **文件**：`MainViewModel.kt`（`libSignature()`、各 Flow 收集器、`adoptScanResult`、迁移/覆盖/别名/忽略/删除等全部赋值点）。
- **影响**：签名计算从 O(n log n)×8 降到 O(1)。
- **验证**：编译通过；单测全绿；设备上冷启动进库列表正常、A-Z 排序切换正常、封面正常。维护约束（漏 bump = 缓存不失效）已在代码注释里写明。

### 2.2 歌曲列表排序缓存 — P1

- **机制**：`LibraryScreen` 歌曲页每次重组都跑 `vm.sortedSongs()`（全库 collator 排序）**再** `sortedBy { pinnedRank }`（再排一遍）。滚动/播放状态/无关 mutableState 变化都会白跑两遍。
- **修复**：`MainViewModel.sortedSongs()` 按 `"$libSig|$libSortAz"` 键缓存；`LibraryScreen` 钉选排序用 `remember(songsBase, vm.pinnedLibItems)` 复用。
- **文件**：`MainViewModel.kt`、`ui/screens/LibraryScreen.kt`。
- **验证**：设备实测「最近添加 ↔ A-Z」切换立即生效、顺序正确、钉选区不动。

### 2.3 取色轮询改版本驱动（`rememberCoverPalette`）— P1

- **机制**：旧实现每次进入播放页/歌词本都 `produceState { ArtCache.load(384) + 30 次 delay(50) 轮询 colorFor }`——每首歌切换都白跑一个协程循环，且多解一张 384px 位图。
- **修复**：新增 `ArtCache.paletteRevision`（`ensureColors`/`primeColors` 写缓存后 `+1`），`rememberCoverPalette` 把它作为 `produceState` 的 key：颜色就绪即触发重组读新值，去掉轮询。`albumId<=0`（无稳定键，永远不会取色）直接跳过加载。
- **文件**：`ui/components/Components.kt`。
- **红线说明**：**未触碰** `PaletteExtractor` 评分算法，只在缓存写入后加了一个计数器。
- **验证**：设备实测播放页背景仍按封面取色（暖米色），歌词本同色系；logcat `PaletteTrace` 显示 `primeColors loaded=7`、`ensureColors SKIP inCache=true`（无重复提取、无轮询）。

### 2.4 未覆盖到的 UI 项（诚实记录）

- **动画专项**（`LyricsMorphOverlay` 逐帧）：属第八节动画任务范畴，不在本轮改动。
- **搜索页 / 歌手页 / 专辑页滚动**：与库列表共用 `lib()` 链路，2.1/2.2 的缓存收益**理论上**传导（实测仅覆盖库列表，其余页面**待真机验收**）。

---

## 3. 运行时性能优化

### 3.1 候选图内存命中即返回（`rememberCandidateArt`）— P0

- **机制**：写真/候选图滚动重组时，旧实现即使 `peekCandidate` 命中也照常跑 `loadCandidateBitmap`（= 再读一次磁盘缓存 + 再解码一遍位图），纯浪费。
- **修复**：`produceState` 内先判 `cached != null` 直接返回。
- **文件**：`ui/components/Components.kt`。
- **验证**：单测全绿；写真/头像显示无回归（设备截图核对）。

### 3.2 共享 OkHttpClient（`ArtCache.downloadBitmap`）— P1

- **机制**：旧实现**每次下载都 `OkHttpClient.Builder().build()`**——每个实例独立连接池 + dispatcher 线程，写真墙/列表滚动时每次联网都付一次完整 TLS 握手 + 线程开销。
- **修复**：改为 `ArtCache` 内一个 `by lazy` 共享 `candidateHttpClient`（连接池/keep-alive 复用，与 `LlmClient` 既有做法一致）。
- **文件**：`ui/components/Components.kt`。

### 3.3 候选图内存缓存改字节上限 — P1

- **机制**：`memCandidates` 原是 `LruCache(24)` **按条目数**限容，但存的是多 MB 位图（最大按 1024px 解 ≈4MB），极端下能堆 ~100MB。
- **修复**：改为字节上限 32MB（`sizeOf = byteCount`），与主 `cache`（64MB）同口径。
- **文件**：`ui/components/Components.kt`。

### 3.4 封面磁盘缓存惰性清理（`CoverDiskCache.trimIfNeeded`）— P1

- **机制**：`write`/`writeKey` 是高频路径（每张封面/写真落盘都调），旧实现每次都 `listFiles + sumOf` 全目录（几百文件 × stat）。
- **修复**：加 `estBytes` 累计估算——明确未到 100MB 上限就跳过扫描；临近/超限才真扫真清。首次写必然全量校准一次，之后随写递增、随清校准。
- **文件**：`ui/components/CoverDiskCache.kt`。
- **验证**：单测全绿；磁盘缓存读/写/删/清理逻辑未改，行为不变。

### 3.5 相邻曲封面预热加播放页闸门 — P1（省电/省内存）

- **机制**：切歌后旧实现无条件后台预取相邻两首的 1024px + 160px 封面（最多 4 次解码）——平时只听不看（迷你条）也每次切歌都解 4 张图，纯耗电/耗内存。
- **修复**：`snapshotFlow { currentId to playerOpen }`，只在播放页打开时预热。迷你条 160 桶命不中时有现成异步解码路径兜底，不需要提前铺。
- **文件**：`MainViewModel.kt`。
- **验证**：设备实测播放页打开后切歌、封面、播放均正常；迷你条封面正常。

### 3.6 播放链路（核查后不改）

- `PlaybackService.kt:328` 的 `runBlocking(Dispatchers.IO)` 查"我的喜欢"：**有注释说明**（onPostConnect/切歌低频、毫秒级 EXISTS、换协程要处理时序覆盖），保留不改。
- `setAudioAttributes` / `setWakeMode(WAKE_MODE_LOCAL)` / `setHandleAudioBecomingNoisy(true)` 已正确配置，焦点策略有防重复申请保护，不动。
- 未改任何播放/队列/gapless/歌词同步代码。

---

## 4. APK 体积优化

### 4.1 启动 logo 降采样 — P2

- **机制**：`res/drawable/pickupmusic.png` 是 1254×1254 全彩 PNG（**2,388,368 B**），仅作 logo 用于启动页（`OnboardingScreen`）与设置关于页（96dp 圆）+ adaptive-icon 前景——显示尺寸远小于 512px。
- **修复**：LANCZOS 降采样到 512×512（**351,456 B**，质量在显示尺寸下无可见损失，见下方截图核对）。保留 PNG 不换 WebP（被 `ic_launcher_foreground.xml` 自适应图标引用，位图更稳）。
- **文件**：`app/src/main/res/drawable/pickupmusic.png`（二进制替换）。
- **实测**：见 §8 体积对比。

### 4.2 未动的体积大头（诚实记录）

- **`lib/arm64-v8a/libonnxruntime.so`（34.2MB，解压占 APK 65%）**：伴唱推理库，删除=破坏伴唱功能，**不动**。
- **Kuromoji IPADIC 词典 / UVR 9482 模型**：已在上一轮外置化（见 `docs/dev/pack-externalization-report.md`），APK 已不再携带，不重复处理。
- **dex（13.4MB）**：来自 OkHttp/ExoMedia3/Room/Compose 等，无安全的强制裁剪项，不动。

---

## 5. 启动优化

- 冷启动路径核查：`ShiyinApp.onCreate` 只做轻量初始化（AnimPerf / 通知渠道 / crash handler），无阻塞 I/O；`MainViewModel` 的 `primeColors`、JMDict 加载、全局注音覆盖等均在 `viewModelScope.launch(Dispatchers.IO)` 后台执行，**已无明显主线程阻塞点**。
- 本轮**未对启动做额外改动**（避免引入风险）。`libSignature` 提速对冷启动进首屏后的首次列表组装**理论上**有轻微正向作用。
- 实测（x86_64 模拟器，含模拟器自身开销，**仅供相对参考**）：改动后 `am start -W` 三次 TotalTime 9420 / 7560 / 7151ms。与基线（首次 15.9s / 之后 ~6.9s）同量级，差异在模拟器噪声范围内，**未得出"启动变快"的结论**——启动优化非本轮重点，留待真机。

---

## 6. 测试与验证

### 单元测试（JVM）
```
./gradlew :app:testDebugUnitTest
suites=150  tests=1357  failures+errors=0  skipped=9
```
与改动前基线一致，无回归。

### 编译
- `:app:compileDebugKotlin` ✅ / `:app:compileReleaseKotlin` ✅ / `:app:assembleDebug` ✅ / `:app:assembleRelease` ✅

### 模拟器实测（debug 包，x86_64）
| 场景 | 结果 |
| --- | --- |
| 冷启动进首页 | 正常，启动 logo（降采样后）渲染清晰 |
| 库列表滚动 | 顺序/封面/钉选区正常，无白屏无错位 |
| 排序切换（最近添加↔A-Z） | 立即生效、顺序正确（缓存键含 `libSortAz`） |
| 专辑页取色 | 背景按封面暖米色渲染正常 |
| 播放（点歌→迷你条→全屏） | 播放/进度条推进/封面/背景取色正常 |
| 取色链路 | logcat：`primeColors loaded=7`、`ensureColors SKIP inCache=true`，无轮询、无重复提取 |

### 列表滚动帧数据（环境声明见文首）
- 改动前基线（前次采集）：143 帧，59.44% janky，p50 48ms / p90 85ms / p99 200ms。
- 改动后（同机同路径）：98–286 帧，janky 62–69%，p50 48–57ms / p90 81–101ms / p99 121–150ms。
- **结论**：p99 有收窄趋势，但 p50/janky 比被模拟器 dump 开销主导，**无法据此宣称"列表更流畅"**。CPU 减负（排序/解码/IO）是真实的，但帧率改善幅度**待真机 gfxinfo 验收**。

---

## 7. 风险与待办

1. **`libSignature` 版本计数器靠"每个赋值点 +1"维护**——新增/修改库派生输入时漏 bump 会导致缓存不失效（界面不刷新）。已在 `MainViewModel.kt` 该字段块写醒目注释；这是本轮**最需要人工 review** 的一处。
2. **相邻曲预热闸门**改变了"只听不看"时的缓存预填行为——迷你条 160 桶有现成异步兜底，理论上无感，但**极端快速连切**的封面首帧待真机确认。
3. **`rememberCoverPalette` 去轮询**依赖 `paletteRevision` 在颜色写入后 +1——若未来新增第三条写 `colorCache` 的路径而漏 bump，颜色会停在兜底色。当前两条写入路径（`ensureColors`/`primeColors`）都已覆盖。
4. **共享 OkHttpClient** 生命周期随 `ArtCache`（常驻单例），连接池一直存活——与原"每次新建"相比多占一个空闲连接池的内存，换取免去重复握手，取舍合理。
5. 所有"流畅度/启动是否变快"的最终结论**待真机验收**（模拟器数据仅作相对参考）。
6. 本轮**未做**（按红线/范围）：动画专项、成熟模块重写、图片库更换、StateFlow 全面改造、歌词刷新率/图片质量下调、onnxruntime 移除。

---

## 8. Git 与产物

### 改动文件（全部未提交，留人工 review）
```
M  app/src/main/java/com/shiyin/music/MainViewModel.kt        (libSignature 版本计数 + sortedSongs 缓存 + 预热闸门)
M  app/src/main/java/com/shiyin/music/ui/screens/LibraryScreen.kt (钉选排序 remember)
M  app/src/main/java/com/shiyin/music/ui/components/Components.kt (候选图命中/共享client/字节上限/取色去轮询)
M  app/src/main/java/com/shiyin/music/ui/components/CoverDiskCache.kt (惰性 trim)
M  app/src/main/res/drawable/pickupmusic.png                   (1254²→512²)
```
（注：工作区还包含上一阶段"外置化"的未提交改动，本轮未触碰、未提交、未回退。）

### 最终 Release APK（arm64-v8a，与基线同口径）
- 路径：`app/build/outputs/apk/release/app-release.apk`
- 大小：**49,830,946 B（约 47.5 MiB）**
- sha256：`e9b712e861da5ed06337063294fc43992a779d235c712d2857dfef6b354dc8e6`
- 构建：`./gradlew :app:assembleRelease --no-daemon -Dorg.gradle.jvmargs="-Xmx4096m" -Pkotlin.daemon.jvmargs=-Xmx3072m`（构建前临时摘除 `local.properties` 的 `EXTRA_ABI=x86_64` 以匹配基线口径，构建后已恢复）

### 体积对比（实测 zipfile）
| 项 | 基线 | 本轮 | 差值 |
| --- | --- | --- | --- |
| 总 APK | 51,708,118 B | 49,830,946 B | **−1,877,172 B（−3.6%）** |
| `res/` 未压缩 | ~3.2MB | 1,381,935 B | logo 降采样为主 |

> 体积下降主要来自 logo（−2.04MB 原始），被代码改动带来的极小 dex 增量部分抵消，净 −1.88MB。

### 提交号 / 工作目录
- HEAD：`9452138`（分支 `anim/home`），本轮改动**未提交**。
- 工作目录：`E:\Software\AndroidPhone\pickupmusic-main`
