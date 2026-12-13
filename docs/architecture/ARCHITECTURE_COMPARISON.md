# 横向架构对比

> 对比对象：拾音现状（`anim/home` @ `1dc34b85`）vs 本轮精读的 5 个项目（commit 见 `REFERENCE_PROJECTS.md`）。
> 原则：**不因成熟项目用了就要求拾音照搬**；每条建议必须说明"拾音现有功能/规模/动画复杂度下是否成立"。

## 1. 主表

| 研究问题 | 拾音现状 | 成熟项目实现 | 主要差距 | 建议 |
|---|---|---|---|---|
| **页面实例管理** | `DetailRef.flightKey` 一个字符串兼作实例 ID、动画锚点、去重键（`DetailTransition.kt:58-91`）；`detailByTab` + controller 栈 + 四单槽三份状态 | NIA/nav3-recipes/JetNews：`@Serializable NavKey` 作业务身份，实例由栈位置/entry 标识；去重显式（single-top、`popUpTo`、`removeIf`） | 拾音没有"实例"概念，只有"动画 key"；同一实体不同入口无法区分 | 引入 `NavKey + NavInstanceId + AnchorKey`；`flightKey` 降级为纯动画锚点（见 `NAVIGATION_DESIGN.md` §2） |
| **页面返回机制** | `requestCloseDetail` 弹栈→读栈顶→提升，非原子（`MainViewModel.kt:1946-1995`）；busy 时 BackHandler `Unit` 吞事件（`AppRoot.kt:1178`） | NIA `goBack` 三分支纯函数；nav3-recipes `goBack` 同理；JetNews `popUpTo` + single-top；JetNews `NavigationBackHandler` 按 scene 层数循环 pop | 拾音的"返回"混合了导航、动画、提升三种职责；失败静默 | `Navigator.pop()` 纯函数返回 `NavState + NavEffect`；`BackDispatcher` 不吞事件（Deferred 或反向转场） |
| **多 Tab 导航** | 切 Tab **清空所有栈**（`MainViewModel.kt:1265-1279` `discardOtherDetails`→`switchTab`），回原 Tab 是列表根页 | NIA：每 Tab 独立 `NavBackStack`，切 Tab 保留；nav3-recipes 同；JetNews 每顶层栈保留 | 拾音为了绕开状态污染而牺牲历史；结构上无法增量恢复 | 保留 `stacks: Map<TopLevelKey, List<NavEntry>>`；迁移期 `retainTabStacks=false` 维持现状，阶段 5 打开 |
| **播放器状态管理** | 会话（`PlayerController`，含 Compose state）与显示（`playerOpen`）分属两层；3 条关闭路径、11 处直写 | PixelPlayer：`PlaybackStateHolder`（StateFlow）+ `QueueStateHolder`（纯逻辑）；hdemirbass：`PlaybackController` 接口 + `PlaybackSnapshot`（无 Media3 类型） | 拾音缺"快照"边界：UI 直接读 `PlayerController` 字段；显示与关闭无状态机 | `PlaybackSession(StateFlow<PlaybackSnapshot>)` + `PlayerOverlayState(Closed/Opening/Open/Closing)`；一条 ticker；服务保持薄 |
| **转场状态管理** | 相位在 `DetailOverlayHost` 的 `remember`；全局 `object Flight` 单时钟；参数塞进 `DetailRef` | hdemirbass：`PlayerMorphGeometry` 纯函数 + 单测；JetNews：转场交给 `NavDisplay`/`sceneState`；samples：`sharedElement` 由 `SharedTransitionLayout` 驱动 | 拾音把"导航决策/相位/几何/时钟"混在一个 2326 行宿主里，且全局单例 | `TransitionCoordinator` + 每 flight 一个 `FlightHandle` + `geometry/*` 纯函数；**保留自研封面/文字/morph**，不换官方 API |
| **UI 状态所有权** | 249 个 `mutableStateOf` 在 `MainViewModel`；`AppRoot.kt:4651/4856/4857` UI 直写 VM；页面直接收 `vm` | NIA：Screen 收 `UiState + lambdas`；VM 只出 `StateFlow`；PixelPlayer 也拆 VM（但 PlayerViewModel 5292 行是反例） | 拾音没有"页面态/业务态/导航态"分层；UI 能写业务状态 | feature 包 + 每页 VM + `UiState`；UI 只能 `Navigator.dispatch`/session 命令/VM intent（见 `STATE_OWNERSHIP.md`） |
| **模块依赖关系** | 单 `:app`，30+ 包，0 Repository；`MainViewModel` 直连 DAO/Store/HTTP | NIA 30 模块 + api/impl + convention 插件；hdemirbass feature×{domain,data,presentation}；PixelPlayer 单模块但 repository 接口+Impl 分工清晰 | 拾音缺"可被编译期强制的纯核心"；数据访问无边界 | 先抽纯 Kotlin 模块（阶段 1–2：`core:model/navigation/playback-api`；阶段 4 加 `core:transition`）+ package 边界；**不照搬 30 模块** |
| **自动化测试** | 176 个 JVM 测试 + 80 个 androidTest；核心导航/播放器 UI 状态无 JVM 测试；动画靠 12 入口矩阵 | NIA：`NavigatorTest`、`ForYouViewModelTest` + Roborazzi 截图；nav3-recipes：repo 内所有 recipe 可运行；hdemirbass：domain/presentation 都有 commonTest；PixelPlayer：状态 holder 有测试（部分） | 拾音纯逻辑测试强，**状态机/协议**测试弱 | 新核心（Navigator/PlaybackSession/PlayerOverlayState/geometry）先写 JVM 测试；导航协议加场景 A–G 回归；动画保留入口矩阵 |

## 2. 四个关键差异的展开

### 2.1 拾音的"页面实例"缺失，不是"模块不够"

现状证据：`DetailController.open` 的去重按 `flightKey` 计数（`DetailController.kt:187-197`），而 `flightKey` 由入口拼接（`home-$slot-$albumKey`、`lib-$itemKey`、`player-artist-$name`、`album-artist-$name`）。同一个歌手页从三个入口进入会有三个不同 key，于是：

- 栈里可以出现同一实体的多个"实例"，但**没有实例身份**，滚动位置只能存在 `Entry.scroll` 一个 int 上；
- 转场锚点表 `flightSrcRects/flightEntryRects` 也按这个 key 归档，入口不同 → 锚点不同 → 复用页面时飞行落点错。

对比：NIA 的 `ForYouNavKey(linkedNewsResourceId)` 是纯业务参数；nav3-recipes 的 `ConversationDetail(id, colorId)`；JetNews 的 `PostKey(postId)`。它们都不把"动画源"放进 key。

**建议**：实例身份独立分配；动画锚点用 `AnchorKey(instanceId, role)`。这是本报告里"改一处、收益最大"的设计。

### 2.2 返回语义：拾音是"命令 + 副作用"，成熟项目是"纯函数"

`MainViewModel.requestCloseDetail` 同时做：检查 busy、准备播放页锚点、弹栈、读栈顶、写单槽、触发提升。NIA/nav3-recipes/JetNews 的 `goBack` 只做一件事：算出新栈。动画由宿主/scene 观察栈变化后播放。

**建议**：`Navigator.pop()` 返回 `NavState + NavEffect`，副作用（锚点、动画）由消费方执行。这样 `requestCloseDetail` 可以缩成 3 行，且能 JVM 测"连续 pop 三次"。

### 2.3 播放器：拾音"状态在 controller 里、显示在 VM 里"，两者都没有状态机

- PixelPlayer 的 `PlaybackStateHolder` 至少有 `_stablePlayerState/_currentPosition` 两个 flow、多 controller 栈、抖动覆盖；
- hdemirbass 的 `PlaybackController` 接口 + `PlaybackSnapshot` 是"UI 可读、平台可实现"的契约；
- 拾音 `PlayerController` 用 `mutableStateOf`（Compose）持有 10+ 字段，UI 直接读；`playerOpen` 在 VM 且 3 条关闭路径。

**建议**：先做 `PlaybackSession` 的**包装**（不重写播放逻辑），把 `PlayerController` 的公开字段折叠成 `StateFlow<PlaybackSnapshot>`；再做 `PlayerOverlayState` 收口关闭路径。播放管线本身不动。

### 2.4 转场：拾音的自研是资产，但缺少"纯几何 + 协调器"

- 资产：`Flight.play` 逐帧推进（避免 Animatable 首帧 0）、点击帧锚点快照、文字前缀切分、morph 分阶段曲线——这些 samples/NIA 都没有等价实现。
- 缺陷：这些逻辑与 `DetailRef`、`AppRoot` 的 53 个 state、全局 `Flight` 绑在一起，无法单测、无法并发。
- 对比 hdemirbass：同样的 morph 被抽成 193 行纯对象 + 84 行测试，动画层只读。

**建议**：不改视觉参数，只做"几何外提 + 每 flight 时钟 + 协调器"；用 12 入口矩阵做视觉回归。

## 3. 值得借鉴 vs 不值得

| 成熟设计 | 是否值得 | 理由（拾音约束） |
|---|---|---|
| `NavKey` + 每 Tab `NavBackStack` | ✅ 值得 | 直接解决多 Tab/实例/恢复；可先自研，不必引入库 |
| single-top + `popUpTo` | ✅ 值得 | 替代不可预测的 `maxOccurrences=2`；语义可测 |
| entry 级 ViewModel/SaveableState | ✅ 值得 | 页面滚动/筛选/草稿跟随实例；解决 `restoreScroll` 布尔补丁 |
| `PlaybackController/PlaybackSnapshot` 接口 | ✅ 值得 | 把 Media3 关进 service；UI 可 JVM 测投影 |
| `PlayerMorphGeometry` 纯函数 + 测试 | ✅ 值得 | 拾音 morph 已成型，只缺外提；不动视觉 |
| `QueueStateHolder` 式单点抽取 | ✅ 值得 | 拾音 `ShuffleOrder`/`QueuePolicy` 已有基础 |
| NIA 30 模块 + api/impl | ❌ 不照搬 | 单消费者、单人 + AI；成本 > 收益（`MODULE_BOUNDARIES.md` §5） |
| Hilt/assisted inject | ❌ 暂不 | 目前 1 个 VM；先拆 VM 再谈 DI |
| `NavDisplay` 整体替换 | ⏳ 阶段 5 再评估 | 手驱转场无法用 `transitionSpec` 表达；先收敛状态（决策 B） |
| PixelPlayer 厚 service / 5292 行 PlayerViewModel | ❌ 不照搬 | 正是拾音要避免的形态 |
| Jetcaster 播放器=nav 目的地 | ❌ 不照搬 | 拾音播放器是覆盖层；作为目的地会污染返回栈 |
| 官方 `sharedElement` 替换自研 | ❌ 不 | 仓库实测 overlay 第二份封面/measure 死循环；`phase-r-research.md` 已裁决 |

## 4. Navigation 3 三方案评分（与 `NAVIGATION_DESIGN.md` §9 一致）

| 维度（1–5，越高越好/越低越省） | A 保留+吸收 | B 渐进引入 | C 完整迁移 |
|---|---|---|---|
| 解决实例/多栈/恢复 | 3 | 5 | 5 |
| 对现有手驱转场的影响（5=无影响） | 5 | 3 | 1 |
| 改造成本（5=最低） | 5 | 3 | 1 |
| 风险（5=最低） | 4 | 3 | 1 |
| 与"AI 分阶段可验证"契合 | 5 | 4 | 2 |
| **结论** | 阶段 0–1 采用 | **推荐路径** | 不推荐 |

## 5. 对比的边界

- NIA/nav3-recipes 的转场能力只在"声明式 shared element"范围被验证；拾音需要的"中途反向、跨层封面、播放页 morph"没有对照组，因此本报告不声称"官方方案更优/更差"，只说明**当前证据不足以替换**。
- PixelPlayer/hdemirbass 都是"在线音乐/YouTube"形态，曲库规模/元数据来源与拾音（本地 MediaStore + 拆分音轨 + 卡拉OK）不同；其 repository 分层可借鉴，"在线 provider/sync"部分不适用于拾音。
