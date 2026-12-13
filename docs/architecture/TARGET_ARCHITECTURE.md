# 拾音目标架构（总纲）

> 本文是整个设计的入口。分册：`NAVIGATION_DESIGN.md`、`PLAYER_ARCHITECTURE.md`、`TRANSITION_DESIGN.md`、`STATE_OWNERSHIP.md`、`MODULE_BOUNDARIES.md`、`MIGRATION_ROADMAP.md`、`AI_DEVELOPMENT_RULES.md`。
> 依据：`CURRENT_ARCHITECTURE.md` + `ARCHITECTURE_AUDIT.md`（证据）+ `REFERENCE_PROJECTS.md`/`ARCHITECTURE_COMPARISON.md`（对标）。

## 1. 一句话

把"**页面导航、播放会话、转场进度**"三件事各自收敛到一个可测试的唯一 owner，UI 只做渲染与意图转发；在此基础上用 package 边界（少量纯 Kotlin 模块）约束 AI 与人工改动的落点。

## 2. 分层

```
┌─────────────────────────────────────────────────────────────┐
│ UI 层（Compose）                                             │
│  feature/* Screen + ViewModel（只读 UiState，发 intent）      │
│  ui/components、ui/theme、ui/transition/layers               │
└───────────────▲───────────────────────────▲─────────────────┘
                │ UiState / Intent           │ FlightHandle（只读）
┌───────────────┴──────────────┐  ┌─────────┴─────────────────┐
│ 应用编排层（单例，非 UI）      │  │ 转场层                     │
│  Navigator（导航唯一写者）     │  │  TransitionCoordinator     │
│  PlayerOverlayState（显示）    │  │  AnchorRegistry            │
│  AppIntentHandler（串行化）    │  │  geometry/*（纯函数）       │
│  BackDispatcher（优先级）      │  └───────────────────────────┘
└───────────────▲──────────────┘
                │ 命令 / 快照
┌───────────────┴──────────────────────────────────────────────┐
│ 会话层（纯 Kotlin，可 JVM 测）                                 │
│  core:playback-api：PlaybackSession / PlaybackSnapshot / QueuePolicy │
│  core:navigation：NavKey / NavState / NavEvent                  │
└───────────────▲──────────────────────────────────────────────┘
                │ 实现
┌───────────────┴──────────────────────────────────────────────┐
│ 数据与服务层                                                  │
│  data/repository/*（唯一读写入口）  data/db（Room，现有）      │
│  playback/service（Media3 MediaSessionService）                │
└──────────────────────────────────────────────────────────────┘
```

## 3. 六条核心决策

| # | 决策 | 理由（对应问题） |
|---|---|---|
| D1 | 导航状态唯一 owner = `Navigator`；`NavState` 不可变；唯一写入口 `dispatch(NavEvent)` | 消除现状三份真相（`detailByTab` map、`DetailController` 栈、四个单槽）与 UI 直写（`AppRoot.kt:4651/4856/4857`）→ F1/F2 |
| D2 | 页面身份 = `NavKey`（业务）+ `NavInstanceId`（实例）；动画锚点 = `AnchorKey(instanceId, role)` | 现状 `flightKey` 一个字符串兼三职（实例 ID、动画源、去重键）→ F1/F4 |
| D3 | 详情页是栈条目，`Presentation{Route,Overlay}` 只决定渲染宿主；删除页内下钻第二套导航 | 现状 `LibraryScreen.subKey` + `ArtistDetail` 双返回分支 → F7 |
| D4 | 播放会话（`PlaybackSession`，app 级单例）≠ 播放页显示（`PlayerOverlayState`，状态机）；进度只有唯一 ticker | 现状 3 条关闭路径 + 11 处直写 `playerOpen` + 多个 `LaunchedEffect` 轮询 → F6 |
| D5 | 转场是导航的观察者：`NavEffect` 驱动 `TransitionCoordinator`，每次转场一个 `FlightHandle`，几何是纯函数 | 现状相位在 UI `remember`、全局 `object Flight` 单例 → F4/F5 |
| D6 | 数据只经 `Repository`；`MainViewModel` 的 30+ 张表镜像逐步退出 | 现状 0 Repository、VM 直接持有 DB/DAO/SettingsStore → F8 |

## 4. 状态归属速查

| 状态 | 归属 | 消费者 |
|---|---|---|
| 页面栈 / 当前页 / 页面实例 / 每 Tab 栈 | `Navigator` | `NavHost`、`BackDispatcher` |
| 播放会话（队列/当前曲/进度/模式/错误） | `PlaybackSession` | `PlayerUiState`（投影）、通知、widget |
| 播放页显示（Closed/Opening/Open/Closing） | `PlayerOverlayState` | `AppRoot`、`MiniPlayer`、morph layer |
| 转场进度 / 锚点 | `TransitionCoordinator` | 各 `layers/*` |
| 弹窗/菜单/批量选择 | 各自 feature 的 `ViewModel` 或局部 `remember` | 对应 Screen |
| 数据库镜像（现在在 VM） | `Repository`（`StateFlow`） | 各 feature VM |
| 滚动位置 | `NavEntry` 的 saveable state | 页面自身 |

完整映射见 `STATE_OWNERSHIP.md`。

## 5. 关键调用链（目标形态）

### 打开专辑详情（来自首页卡片）

```
HomeScreen.onOpenAlbum(AlbumKey("x"), anchor = AnchorKey(cellInstance, Cover))
  → HomeViewModel.openAlbum(key)                        // 或直接回调给宿主
  → Navigator.dispatch(Push(AlbumKey("x"), DuplicatePolicy.Push))
      → NavState.stacks[Home] += NavEntry(key, instanceId=new, presentation=Overlay)
      → 返回 NavEffect.Push(entry, TransitionRequest(kind=CoverToDetail, sourceAnchors=快照))
  → TransitionCoordinator.start(...)                     // CoverFlightLayer 起飞
  → NavHost 渲染 previous(Home) + current(AlbumPage)，几何读 flight.geometryP
```

### 返回（详情 → 上一页）

```
BackDispatcher.dispatch() → detailStackHandler.handleBack()
  → Navigator.dispatch(Pop)
      → NavState.stacks[Home] 去掉栈顶
      → NavEffect.Pop(entry, TransitionRequest(kind=CoverFromDetail, ...))
  → TransitionCoordinator.start(...)
```

### 播放页点歌手（现状最脆的场景 A/E）

```
PlayerScreen.onClickArtist(id, anchor)
  → AppIntentHandler.handle(ClosePlayerThen(OpenArtistFromPlayer(id, anchor)))
      → PlayerOverlayState.closeAndAwait()               // 等 Closing 转场真正结束
      → Navigator.dispatch(Push(ArtistKey(id), Push))
  → 关闭动画与进入动画由 coordinator 串行，不存在 albumAfterPlayerExit 补偿
```

## 6. 与现状的对照：保留什么

| 保留 | 原因 |
|---|---|
| `DetailController` 的"栈 + 派生只读视图 + JVM 可测"思路 | 方向正确，只是没成为唯一真相；直接演进为 `Navigator` |
| 纯函数 + JVM 单测传统（176 个测试文件） | 拾音最强的工程资产；新架构延续该模式（`core:navigation`/`playback-api`/`geometry` 全部纯 Kotlin） |
| `MediaSessionService` 薄壳、`SplitCarry`/`KeyShift`/`KeyStallWatch`/`PlaySessionTracker` | 已被现网验证；只做接口收口 |
| 自研封面飞行动画、文字飞行、播放页 morph、`PaletteExtractor` | 体验资产，不动实现，只把状态入口改到 `FlightHandle` |
| `AnimatedContent` 整页转场（agent/settings/tabs） | 简单有效，保留；只需从 `routeDepth` 取方向 |
| 手写 DI（`ShiyinApp` 懒加载单例） | 规模可控；Hilt 只有在模块化真到 10+ 模块时才值得 |

## 7. 明确不做（防止"为架构而架构"）

- 不引入 Clean Architecture 的 `UseCase` 层：拾音的读路径是"查库 + 组合"，没有复杂业务规则；`UseCase` 只会增加跳转。
- 不按 NIA 拆 30 个 Gradle 模块（见 `MODULE_BOUNDARIES.md` §5）。
- 不整体迁移 Navigation 3（见 `NAVIGATION_DESIGN.md` §9，决策 B）。
- 不重写 Compose 页面为 MVI 框架：UiState + intent 函数已足够。
- 不改 `PlayerScreen` 封面渲染与 `PaletteExtractor`。

## 8. 质量属性如何被满足

| 目标 | 机制 | 可验证 |
|---|---|---|
| 稳定性（返回错乱/动画残留） | 单一导航状态 + 反向转场 + `Closing` 由 settle 驱动 | `NavigatorTest` + 12 入口矩阵 |
| 可扩展性 | feature 包 + 新增接入表 | 边界检查清单 |
| 职责清晰 | 六个 owner，每个有唯一写入口 | 代码 review + lint 规则 |
| AI 可开发 | 明确"改哪里/不许改哪里" + 文档 | `AI_DEVELOPMENT_RULES.md` |
| 可测试 | 纯 Kotlin 核心 + fake repository | JVM 测试数从 176 增长，且核心系统 100% 覆盖状态机 |

## 9. 阅读顺序

1. `CURRENT_ARCHITECTURE.md`（现在是什么）
2. `ARCHITECTURE_AUDIT.md`（哪里坏了，证据）
3. `TARGET_ARCHITECTURE.md`（本文）
4. `NAVIGATION_DESIGN.md` → `PLAYER_ARCHITECTURE.md` → `TRANSITION_DESIGN.md`
5. `STATE_OWNERSHIP.md` → `MODULE_BOUNDARIES.md`
6. `MIGRATION_ROADMAP.md` → `AI_DEVELOPMENT_RULES.md`
