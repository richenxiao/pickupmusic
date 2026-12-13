# 拾音（PickUpMusic）当前架构全貌

> 研究基线：分支 `anim/home`，HEAD `1dc34b85`（"feat(settings): 本地/云端备份历史统一列表组件"）。
> 工作区有 86 项其他会话的未提交改动（含 `MainViewModel.kt`、`AppRoot.kt` 之外的若干文件），本文所有行号均按**工作区当前内容**核对；若 Claude Code 继续修改，行号可能漂移，结论以类名/函数名为准。
> 本文只描述"现在是什么"，价值判断见 `ARCHITECTURE_AUDIT.md`。

## 1. 工程形态

```
settings.gradle.kts   -> include(":app")     // 单 Gradle 模块
app/build.gradle.kts  -> Android Gradle 8.13, Kotlin + Compose
```

依赖（`gradle/libs.versions.toml` 与 `app/build.gradle.kts`）：Media3 1.7.1（exoplayer/session/common）、Room 2.7.1、DataStore 1.1.6、OkHttp 4.12、Gson、palette-ktx、JTransforms、onnxruntime-android、kuromoji-ipadic。

代码全部在 `app/src/main/java/com/shiyin/music/`，30+ 个包：

| 包 | 文件数 | 职责（按实际代码） |
|---|---|---|
| `data/ai` `data/ai/skills` | 25 / 15 | LLM 客户端、工具调用、技能注册 |
| `ui/screens` | 21 | 各页面 Composable |
| `ui/components` | 20 | 通用 UI 组件 |
| `data`, `data/db` | 14 / 6 | Room 实体/DAO、SettingsStore、扫描器 |
| `data/karaoke`, `spike/karaoke` | 12 / 4 | 卡拉OK 音轨分离/渲染实验 |
| `data/lyrics` | 11 | 歌词抓取、解析、振假名 |
| `playback` | 11 | 播放服务、PlayerController、设备路由、变速/升降调 |
| `ui`, `ui/detail/state` | 12 / 2 | AppRoot、转场、DetailController |

**单文件体量（`Get-Content | .Count`，主源）**

| 文件 | 行数 | 备注 |
|---|---|---|
| `MainViewModel.kt` | 10731 | **249 处 `mutableStateOf`/`mutableXxxStateOf`** |
| `ui/AppRoot.kt` | 6816 | `DetailOverlayHost` 单函数 2326 行（4042–6367） |
| `ui/screens/SettingsScreens.kt` | 5239 | |
| `ui/screens/LibraryScreen.kt` | 3951 | 同时承载"页内下钻"第二套导航 |
| `ui/screens/AgentScreen.kt` | 3046 | |
| `ui/screens/LyricsScreen.kt` | 2424 | |
| `playback/PlayerController.kt` | 1640 | 应用级单例，持 Compose 状态 |
| `playback/PlaybackService.kt` | 520 | `MediaSessionService` 薄壳 |
| `ui/screens/PlayerScreen.kt` | 1255 | 无独立 ViewModel |
| `ui/PlayerMiniTransition.kt` | 714 | 播放页 morph + 锚点 + 手势 |
| `ui/DetailTransition.kt` | 336 | `DetailRef`、`flightKey`、Overlay Spec |
| `ui/detail/state/DetailController.kt` | 261 | 纯 Kotlin 栈模型 |
| `ui/FlightClock.kt` | 191 | **全局单例动画时钟** |

## 2. 运行时结构（真实调用关系）

```
MainActivity
 └─ ShiyinApp : Application
     └─ val player: PlayerController by lazy { PlayerController(this, appScope) }   ShiyinApp.kt:25
 └─ setContent { AppRoot(vm) }        // vm = MainViewModel，全 App 唯一一个
     AppRoot(...)                                              ui/AppRoot.kt:185
      ├─ RootBackHandler(vm)                                    :210 / :1178
      ├─ TabPager(vm, ...)                                      :3946
      │   ├─ HomeScreen / SearchScreen / LibraryScreen          // 三页常驻组合
      │   └─ onSettled(fromIdx) -> vm.discardOtherDetails(vm.tab)
      ├─ key(detailTab) { DetailOverlayHost(vm, sharedScope, detailTab) }   :510-534
      ├─ if (vm.playerOpen) PlayerMiniOverlay(vm, playerMiniTransition)     :542
      └─ if (vm.playerOpen && !vm.playerCoverHidden && !vm.playerFlightFading)
             PlayerMiniTransitionOverlay(vm, ...)                            :546
```

关键点：**只有一个 ViewModel**，所有页面/覆盖层/播放页/返回处理都拿同一个 `vm`。没有 per-screen ViewModel，也没有 Repository。

## 3. 导航现状：一个功能，三份状态

### 3.1 三份状态

| 状态 | 声明 | 类型 | 谁写 |
|---|---|---|---|
| ① 按 Tab 的"当前详情" | `MainViewModel.kt:1251-1254` `detailByTab` / `openedDetail` | `Map<Tab, DetailRef?>` | VM 与 `openDetailInternal` 共 27 处 `openedDetail=` |
| ② 每 Tab 的页面栈 | `MainViewModel.kt:1377-1382` `detailNavState` + `detailNav: DetailController` | `Map<Tab, List<Entry>>` | 只经 `DetailController` 命令 |
| ③ 四个"单槽" | `detailBehind` :1286、`detailStackBelow` :1301、`detailPromoteBehind` :1303、`detailReturnTo` :1836 | 单个 `DetailRef?`/Boolean | VM、`requestCloseDetail`、**UI 直写 3 处** |

UI 直写证据（跨层写状态，非回调）：
- `ui/AppRoot.kt:4651` `vm.detailStackBelow = null`
- `ui/AppRoot.kt:4856` `vm.detailPromoteBehind = false`
- `ui/AppRoot.kt:4857` `vm.detailBehind = null`

`DetailController` 自己也提供 `behind/below/promote/returnTo` 的**派生只读**视图（`DetailController.kt:110-125`），所以这四个名字同时存在于"派生视图"和"可写单槽"两种含义中。

### 3.2 打开一条详情

```
UI 卡片点击
 -> vm.openXxxDetail(...)                        // 约 28 个入口，见 3.5
 -> vm.openDetailInternal(...)                   MainViewModel.kt:1583
      :1603  stacking = behind != null && openedDetail?.flightKey == behind.flightKey
      :1604  if (detailBusy || (openedDetail != null && !stacking)) return   // 拒绝
      :1616  reentryStackTop = openedDetail?.flightKey == flightKey
      :1621  reentry -> detailNav.replaceTopOrigin(Entry(old.ref, originKey=flightKey)); detailReentryTick++
      :1634  flightSrcRects[flightKey] -> flightEntryRects[flightKey]        // 点击帧快照
      :1643  if (!reentryStackTop) detailBehind = behind
      :1645  detailStackBelow = if (stacking) behind else null
      :1646  detailPromoteBehind = false
      :1669  setFlightKey(flightKey)
      :1683  detailNav.setTab(tab)
      :1684  detailNav.open(ref, originKey=flightKey)      // ★ 返回值被丢弃
      :1685  openedDetail = ref                            // ★ 无条件写
```

`DetailController.open`（`DetailController.kt:150-186`）三条规则：
1. 栈顶 `flightKey` 相同 → 返回 `false`（防双击）；
2. 同 `flightKey` 已出现 `>= MAX_OCCURRENCES(2)` 次 → 截断到该层，返回 `true`；
3. 压栈，超过 `MAX_DEPTH(20)` 丢最底层。

"同一实体"的判据实际是 `DetailRef.flightKey`，**不是** `type + id`。

### 3.3 返回一条详情

```
RootBackHandler (ui/AppRoot.kt:1178)  ->  when 优先级（节选）
   ... 播放页 > 详情 > 页面
   vm.playerOpen           -> vm.requestPlayerExit()
   vm.detailBusy           -> Unit        // ★ 动画期间吞掉返回键
   vm.openedDetail != null -> vm.requestCloseDetail()

vm.requestCloseDetail()                   MainViewModel.kt:1946-1995
   :1948 if (detailBusy) return
   :1950 preparePlayerArtistExitAnchor()
   :1955 detailNav.closeTop()             // ★ 返回值被丢弃
   :1961 below = detailNavState.value?.opened
   :1962 below != null -> detailBehind = below(.copy(restoreScroll=true)); detailReturnTo=null; promoteBehind(); return
   :1974 detailBehind != null -> promoteBehind(); return
   :1978 detailReturnTo != null -> openedDetail=null; openDetailInternal(back...); return
   :1990 closing=openedDetail; openedDetail=null

vm.promoteBehind()                        MainViewModel.kt:10469-10485
   if (detailBehind==null || detailBusy) return          // ★ 可提前退出
   detailPromoteBehind = true; artistReturnFlight=false
   openedDetail = null; detailReturnTo = null
```

### 3.4 导航相位其实在 UI 里

`DetailOverlayHost` 用 Compose `remember` 持有一份自己的导航相位：

| 状态 | 行 | 含义 |
|---|---|---|
| `shown: DetailRef?` | 4053 | 当前正在渲染的详情（可与 `vm.openedDetail` 不同） |
| `phase: OverlayPhase` | 4054 | `Entering/Idle/Exiting` |
| `promotedRef` | 4055 | 提升目标 |
| `manualActive/manualStart/manualE0` | 4228-4235 | 播放器无源封面飞行的手动时间轴 |
| `wholeExitAlpha/artistExitAlpha` | 4260/4271 | 整层/歌手退场透明度 |

- 进入：组合期直接判定（`4180-4227`）：`open != null && shown?.flightKey != open.flightKey` → `shown=open; phase=Entering; Flight.arm(...)`。
- 退出：组合期直接判定（`4516-4576`）：`open == null && shown != null && phase != Exiting` → `phase=Exiting; Flight.arm(closing.flightKey, exiting=true)`。
- 提升写回：`4854-4866` 直接读 `vm.detailBehind`、写 `vm.detailPromoteBehind=false`、`vm.detailBehind=null`、`shown=behind`。

所以 `detailNavState.transition` 只在 `closeTop`/`open` 时被置位，真正的可见相位由 UI 的 `phase` 决定，两者没有单一所有者。

### 3.5 入口与两套页面系统

覆盖层入口调用计数（grep）：`MainViewModel.kt` 28 处，`LibraryScreen.kt` 3、`HomeScreen.kt` 2、`AppRoot.kt` 2、`RecentPlaysScreen.kt` 1、`SearchScreen.kt` 3、`YourUpdatesScreen.kt` 1。

另一套（音乐库页内下钻，不走 DetailController）：

```
vm.albumKey / vm.artistKey / vm.plId           // 三个字符串状态 = 页内路由
LibraryScreen.kt:363-368  subKey = "pl:.." / "alb:.." / "art:.." / "root"  -> AnimatedContent
vm.openAlbum(key)   MainViewModel.kt:10291->  albumKey=key; tab=Library
vm.openArtist(name) MainViewModel.kt:10300->  artistKey=name; tab=Library
vm.restoreTabIfDrillFullyClosed()             :10320-10328
LibraryScreen.kt:2966-2970  同一 ArtistDetail 组件按 overlay 参数决定走 requestCloseDetail() 还是 artistKey=null
```

## 4. 播放器现状

- **会话**：`ShiyinApp.kt:25` 应用级单例 `PlayerController(context, appScope)`；`MainViewModel.kt:115` 只转发。
- **服务**：`playback/PlaybackService.kt`（`MediaSessionService`）建 ExoPlayer + `MediaSession`，`onCustomCommand` 处理收藏/音效/设备路由，`onPlayerCommandRequest` 接管切歌以支持"拆分音轨"段内跳转；不碰歌词/元数据/队列 UI。
- **状态**：`PlayerController` 内部 `var currentId/isPlaying/positionMs/durationMs/repeatMode/shuffleFlag/queueKey/sleep... by mutableStateOf`，并持 `MediaController`、`manualQueue`、`ShuffleOrder`、`KeyStallWatch`、`PlaySessionTracker`。
- **UI**：`PlayerScreen.kt:169-945` 一个近 780 行的 Composable 直接读 `vm.player.*`；无 `PlayerUiState`，无播放页 ViewModel。
- **显示状态**：`playerOpen` 在 `MainViewModel.kt:1164`（不在 PlayerController）。关闭有三条路径：
  1. `vm.requestPlayerExit()`（:1233）→ `playerExitRequest` 动画关闭；
  2. `vm.playerCloseRitual`（PlayerMiniTransition.kt:574-576 注册 `closePlayerNow()`）立即收尾；
  3. 直接写 `playerOpen=false`：`MainViewModel.kt:3984/3996/4008/6841/7668/7747/10340`，`AppRoot.kt:1315/1491/1555`，`PlayerMiniTransition.kt:491`。

## 5. 转场现状

- `ui/FlightClock.kt:191` 行，`object Flight`：**全 App 一个** `rawT/key/reverse/runningState`，`arm(key, exiting)` / `play(key, exiting, scale)`（逐帧 `withFrameNanos` 累加）/ `settle()`；`ClockSpec` 把 `Flight.eased` 塞进 `FiniteAnimationSpec<Rect>` 驱动 sharedElement bounds。
- 详情转场参数是**按业务页面建的具体类**：`DetailTransition.kt` 的 `ArtistOverlaySpec`/`PlaylistOverlaySpec`/`AlbumOverlaySpec`（各 20+ 字段，含 `coverKey/titleFly/artistFly/scrimAlpha/phase...`），页面组件必须组装这些 Spec。
- 播放页转场：`ui/PlayerMiniTransition.kt` 的 `PlayerMiniTransition`（`slide: Animatable<Float>` + 6 组锚点 Rect + 4 个 `TextAnchor`）、`Modifier.playerMiniAnchor`、`SharedRect(...)`、`PlayerSettleSpring/PlayerEnterTween/PlayerExitTween` 常量。
- 兜底：`AppRoot.kt:222-234` 在 `playerOpen` 变 false 后 `delay(1500)` 强清 `playerFlightFading/playerCoverHidden`（注释说明这些旗标"依赖组合存活"）。

## 6. 数据层现状

- **0 个 Repository**：全项目 grep `class|interface|object .*Repository` 无命中。
- `MainViewModel` 直接持 `db = AppDatabase.get(app)`、`dao = db.dao()`、`settingsStore = SettingsStore(app)`、`backupManager = BackupManager(db, settingsStore)`、`trackCache`、`sharedHttpClient`，并把 30+ 张表镜像成 `mutableStateOf` 字段（`tracksRaw/aliases/ignored/orders/playlists/playlistTracks/savedLyricsMap/artistEntities/artistImages/playCounts/...`）。
- 纯逻辑抽出得很彻底：`data/AlbumOrderRules.kt`(20)、`ArtistWritePlanner.kt`(43)、`ReindexPlanner.kt`(73)、`PinnedOrder.kt`(53)、`TitleResolver.kt`(37)、`JsonExtraction.kt`(46)。

## 7. 测试现状

- `app/src/test`：**176** 个 JVM 测试文件（data/*、data/ai/*、data/karaoke/*、data/lyrics/*、playback/*、ui/components/*、`ui/detail/state/DetailControllerCharacterizationTest.kt`）。
- `app/src/androidTest`：**80** 个文件（含 `nav/PlayerDetailNavRegressionTest.kt`、`anim/DetailNavCharacterizationTest.kt` 及大量动画探针）。
- 缺口：导航相位、转场取消/中断、播放器 UI 状态没有 JVM 级测试；现有导航测试是"特征测试"（锁定当前行为），不是"规格测试"。

## 8. 已经合理、应保留的设计（审计结论前置）

1. `DetailController` 是纯 Kotlin、无 Compose 依赖、有 19 条特征测试的**单写者栈模型**——方向和位置都对，问题在于没被真正立为唯一真相。
2. `PlaybackService` 是薄壳（520 行），播放业务在 `PlayerController`，服务不承载 UI/资料库逻辑——比 PixelPlayerOSS 的 2574 行厚服务健康。
3. `Track`/`ShuffleOrder`/`KeyStallWatch`/`PlaySessionTracker` 等纯逻辑与 JVM 测试的传统已经存在，迁移可以复用这套测试基建。
4. `flightEntryRects` 在点击帧快照源矩形（`MainViewModel.kt:1634`），解决了"源页在飞行中销毁导致锚点丢失"——这个思路值得保留进新转场层。
5. `detailInstantCloseTabs` 按 tab 作用域记录"立即关闭"，是 D9 回归后的正确修法（`MainViewModel.kt:1421-1431`）。
