# 拾音架构审计：问题、证据与风险

> 基线：`anim/home` @ `1dc34b85`，工作区含其他会话未提交改动。行号按当前工作区核对。
> 每条结论标注证据等级：**[已证]** 直接读到代码/测试；**[推断]** 由代码路径推出但未真机复现；**[待验证]** 无法在当前只读条件下确认。

## 0. 结论摘要

| # | 问题 | 严重度 | 类型 | 证据等级 |
|---|---|---|---|---|
| F1 | 导航状态有三份真相源，且 VM 忽略 `DetailController.open/closeTop` 的返回值后无条件写 `openedDetail` | P0 | 稳定性 | 已证 |
| F2 | `requestCloseDetail` 的"弹栈 → 读栈顶 → 提升"不是原子事务，任一步被 busy 拒绝就错位 | P0 | 稳定性 | 已证（路径）+ 推断（触发概率） |
| F3 | 返回键在 `detailBusy` 时被消费但不做事（`Unit`） | P1 | 交互 | 已证 |
| F4 | 导航相位由 `DetailOverlayHost` 的 `remember` 持有，与 controller/master 状态可同时成立 | P0 | 稳定性 | 已证 |
| F5 | 全 App 共用一个 `Flight` 时钟，任何两个转场重叠就互相抢时钟 | P1 | 稳定性 | 已证 |
| F6 | 播放页显示状态有三条关闭路径 + `playerOpen` 在 VM 里，且与播放会话状态分离但无状态机 | P1 | 稳定性 | 已证 |
| F7 | 详情与"页内下钻"是两套页面系统，同一 `ArtistDetail` 组件按参数走两条返回逻辑 | P1 | 可扩展性 | 已证 |
| F8 | 无 Repository；`MainViewModel` 直接持 DAO 并把 30+ 表镜像成 249 个 state；数据/UI 边界不存在 | P1 | 可扩展性 | 已证 |
| F9 | 巨型 UI：`AppRoot` 6816 行、`DetailOverlayHost` 单函数 2326 行、`PlayerScreen` 780 行单函数 | P1 | 可维护性 | 已证 |
| F10 | 转场兜底靠 1500ms 定时器清旗标，而不是状态机终态 | P2 | 稳定性 | 已证 |
| F11 | 多 Tab 导航历史被主动丢弃（`discardOtherDetails`），与"多 Tab 历史"产品预期冲突 | P2 | 产品/架构 | 已证（行为）+ 待产品确认 |

## 1. F1 导航三份真相源 + 忽略返回值

**代码**

```
MainViewModel.kt:1251  var detailByTab by mutableStateOf<Map<Tab, DetailRef?>>(emptyMap())
MainViewModel.kt:1252  var openedDetail get() = detailByTab[tab] set(value){ detailByTab = detailByTab + (tab to value) }
MainViewModel.kt:1377  private val detailNavState = mutableStateOf<DetailController.State?>(null)
MainViewModel.kt:1380  private val detailNav = DetailController(initialTab = Tab.Home, onChange = { detailNavState.value = it })
MainViewModel.kt:1684  detailNav.open(ref, originKey = flightKey)      // 返回值丢弃
MainViewModel.kt:1685  openedDetail = ref                              // 无条件写
DetailController.kt:150  fun open(...): Boolean   // busy 或"栈顶同 key"时返回 false，且不改变栈
```

**后果**：当 `detailBusy` 为真、或用户双击同一张卡片（栈顶 `flightKey` 相同）时，controller 栈不变，但 `detailByTab` 被改成新 ref。于是：

- `AppRoot.kt:4052` `val open = vm.detailFor(tab)` 拿到"新页面"，宿主进入 Entering 相位；
- 再次返回时 `requestCloseDetail` 弹的是**旧栈顶**，与界面显示的页面不是同一个；
- 之后任意一次 `promoteBehind` 会把旧栈的"下面一页"提升上来，表现为"返回跳过了刚打开的页面"或"返回后还在原页"。

这是全项目最值得优先修的一条：**不是重构问题，是一个 3 行的协议问题**（`if (!detailNav.open(...)) return` 或让 controller 返回新状态由 VM 派生）。

**为什么容易发生**：28 个入口都走 `openDetailInternal`，而 busy 的判定用的是 `detailBusy = flightBusy || (busyOnAccept && transition != Idle)`（`MainViewModel.kt:1308`），其中 `flightBusy` 由 UI 的 `setFlightBusy` 控制（`AppRoot.kt:4081/4663-4868`）——即**UI 决定 VM 是否接受导航**。

## 2. F2 返回不是原子操作

```
requestCloseDetail()            MainViewModel.kt:1946
  if (detailBusy) return                                  // ①
  preparePlayerArtistExitAnchor()                         // ② 修改锚点/旗标
  detailNav.closeTop()                                    // ③ 弹栈（返回值丢弃）
  below = detailNavState.value?.opened                    // ④ 读栈顶
  below != null -> detailBehind = ...; promoteBehind()    // ⑤
promoteBehind()                 :10469
  if (detailBehind == null || detailBusy) return          // ⑥ 可在这里退出
  detailPromoteBehind = true; openedDetail = null         // ⑦
```

②③④⑤⑥⑦ 跨越多个状态、没有事务边界。若 ⑥ 因 busy 返回，则栈已经弹了（③），但 `openedDetail` 未清、`detailPromoteBehind` 未置位；UI 的退出流程（`AppRoot.kt:4663` 退出分支）在动画结束后才写回提升目标（`4854-4866`），中间任何一次组合/重组读到的是"栈已退、地图未退"。

**观察到的旁证**（不是证明）：`AppRoot.kt:4480-4485` 用 `manualProgress >= 0.999` 判断落定，`AppRoot.kt:222-234` 用 1500ms 定时器清播放旗标——这些兜底的存在本身说明"终态不可靠"。

**结论**：需要把 `closeTop` 做成"返回一次 = 一个纯函数事务"，由 controller 一次性算出 `newState + promotedEntry + exitFlightKey`，VM 只应用结果，UI 只消费。

## 3. F3 返回键被吞

```
AppRoot.kt:1178  RootBackHandler(vm)
    ... when {
      vm.playerOpen            -> vm.requestPlayerExit()
      vm.detailBusy            -> Unit                    // ★ 消费但不处理
      vm.openedDetail != null  -> vm.requestCloseDetail()
    }
```

注释写着"飞行中忽略"，意图是防止动画期间重复打开/关闭。但 `BackHandler` 返回 `Unit` 意味着事件已被消费，系统不会把这次返回交给上层（Activity/finish）。用户快速连按三次返回：第 1 次可能落在 busy 窗口被吞，第 2 次才生效——表现为"返回键偶尔没反应"，正是用户报障里"返回异常"的一个可解释来源。

**正确做法**：busy 时不注册/禁用该 handler（让事件下沉到上一优先级），或把返回请求排队（`pendingBack` 在 Idle 后执行一次），而不是静默消费。

## 4. F4 导航相位在 UI 里

`DetailOverlayHost` 内 `shown`/`phase`/`promotedRef`（`AppRoot.kt:4053-4056`）是 `remember` 出来的，而 `open` 来自 VM。两者在组合期被同步（`4180-4227` 进入、`4516-4576` 退出），属于"组合期副作用"：

- `tab` 变化时 `key(detailTab)` 销毁整个宿主（`AppRoot.kt:510-534`），`shown/phase` 全部丢失，但 controller 栈里该 tab 的条目可能还在；
- 宿主被销毁时靠 `DisposableEffect onDispose { setFlightBusy(false); ... }`（`AppRoot.kt:4081`）归还全局 busy；
- 退出流程里 `shown=null; phase=Idle` 与 `setFlightKey(null)` 分多行写（`4844-4852`），中间任何异常/取消会留下半状态。

**结论**：可见相位必须是导航状态的一部分（例如 `NavEntry.presentation: Visible|Entering|Exiting`），由导航层驱动，Composable 只渲染。

## 5. F5 单一时钟

`ui/FlightClock.kt` 的 `object Flight` 只有一个 `key/rawT/reverse`。以下任意两者重叠都会抢时钟：

1. 切 Tab（`TabPager` 动画）期间打开详情；
2. 播放页关闭（`PlayerMiniOverlay` 的 slide + `Flight` 共享时钟的 sheetFade，见 `PlayerMiniTransition.kt:520-560`）期间打开详情；
3. 详情退出（Exiting）期间点歌手名进入"名字飞行"（`ArtistNameFlight.kt` 也读 `Flight`）；
4. 提升（promote）时 `Flight.arm(closing.flightKey, exiting=true)` 与进入页面的 `Flight.play(target.flightKey)` 竞争（`AppRoot.kt:4580-4656` vs `4663`）。

另外 `Flight.key` 是全局可读的，页面渲染用 `Flight.key != null` 判断"是否有飞行"，例如 `PlayerMiniTransition.kt` 的 `sheetOnFlightClock`——**一个不相关页面的转场会让播放页以为自己在飞行**。

## 6. F6 播放页显示状态

| 事实 | 位置 |
|---|---|
| `playerOpen` 在 VM，不在 PlayerController | `MainViewModel.kt:1164` |
| 关闭路径 1：动画 | `requestPlayerExit()` :1233 → `playerExitRequest` |
| 关闭路径 2：立即 | `playerCloseRitual`（`PlayerMiniTransition.kt:574-576` 注册 `closePlayerNow()`） |
| 关闭路径 3：直接赋值 | VM 7 处 + AppRoot 3 处 + PlayerMiniTransition 1 处（见 CURRENT_ARCHITECTURE §4） |
| 关闭仪式回调本身是 `mutableStateOf<(() -> Unit)?>` | `MainViewModel.kt:1225` |

三条路径各自清不同的旗标集：

- `closePlayerNow()`：`playerOpen=false; sleepMenu=false; playerFlightFading=false; playerCoverHidden=false; anchorsFrozen=false; slide.snapTo(1f)`；
- `requestPlayerExit()` 默认分支：只 `playerOpen=false; sleepMenu=false`；
- 直接赋值：什么都不清。

于是"从播放页点歌手"（`goArtistOf` → `closeOverlays()` → `ritual()`）与"系统返回关播放页"（`requestPlayerExit`）走不同清理，残留旗标只能靠 `AppRoot.kt:222-234` 的 1500ms 定时器兜底。

## 7. F7 两套页面系统

| 维度 | 覆盖层详情（DetailController） | 页内下钻（albumKey/artistKey/plId） |
|---|---|---|
| 状态 | `detailNav` 栈 + `detailByTab` + 四单槽 | 三个 `String?`（`MainViewModel.kt` 内，`openAlbum`/`openArtist`） |
| 渲染 | `DetailOverlayHost` 覆盖在 TabPager 上 | `LibraryScreen.kt:363-368` `AnimatedContent(subKey)` |
| 返回 | `requestCloseDetail()` | 各页面 `onBack` 直接写 `albumKey=null` 等（`LibraryScreen.kt:2568/3515`） |
| 同一组件 | `ArtistDetail` 在 `LibraryScreen.kt:2966-2970` 按 `overlay != null` 决定走哪条返回 | 同左 |

后果：
- 从 Home 打开歌手（覆盖层）与从 Library 下钻歌手（页内）是两份历史，互相不可见；
- 返回逻辑成对出现，任何一侧改动都要同步另一侧；
- `restoreTabIfDrillFullyClosed()`（:10320）是"页内路由关完回原 Tab"的补丁，与覆盖层的 `detailReturnTo` 语义重叠。

## 8. F8 无 Repository

证据：全项目 0 个 Repository 类型；`MainViewModel` 直接 `AppDatabase.get(app).dao()` 并在 `init` 里对 30+ 表起 `collect` 写成 `mutableStateOf`。

后果：
- 任何页面想读数据，只能拿 `vm`（因为 `vm.tracksRaw` 等是唯一入口），无法为单页写 ViewModel；
- 写数据库的路径散在 VM、`PlaybackService.onCustomCommand`（直接写 `playlist_track`，见 `PlaybackService.kt` 的 TOGGLE_FAV 分支）、AI 工具（`data/ai/tools`）三处，缺少事务/一致性边界；
- 单测只能测纯函数，测不到"读取 → 投影 → 写回"的用例。

## 9. F9 巨型 UI

- `AppRoot.kt:4042-6367` `DetailOverlayHost` 2326 行；`AppRoot.kt` 全文 53 个 `mutableStateOf`，宿主内至少 28 个 `remember` 状态（4053–4275，清单见 CURRENT_ARCHITECTURE §3.4）。
- `PlayerScreen.kt:169-945` 近 780 行单函数，直接读 `vm.player.*`（`player` 是 `PlayerController`）。
- `MainViewModel.kt` 249 个 state，10731 行。

这不是"风格问题"：AI Agent 修改其中任一行为时，必须在 2326 行里定位数十个局部状态的相互作用，回归面不可控。

## 10. F10 定时器兜底

```
AppRoot.kt:222-234
LaunchedEffect(vm.playerOpen) {
    if (!vm.playerOpen) { delay(1500); vm.playerFlightFading = false; vm.playerCoverHidden = false }
}
```
注释自己写明原因："这两个'飞行中'信号依赖组合存活，切页/关详情/进程重建会停在 true → 底栏永不回来"。这是把生命周期问题交给了时间，属于已知设计债。

## 11. F11 多 Tab 历史

```
AppRoot.kt:494-506  TabPager onSettled -> detailTab = vm.tab; vm.discardOtherDetails(vm.tab)
MainViewModel.kt:1265-1279  discardOtherDetails(keep):
    detailNav.switchTab(keep)          // 内部清空所有 tab 的 stacks
    清四个单槽、删其它 tab 的 detailByTab 条目、清 detailSurfaceByTab
```
注释给出了理由：切 Tab 直接丢弃其它页详情、不飞回，因为"全局一次性旗标会被下一次打开消费掉（D9 回归）"。这是**为了绕开 F1/F4 的状态污染而做的产品性让步**，不是导航设计本身的必然。是否恢复多 Tab 历史属于产品决策，但架构上应先把状态收敛，再决定要不要恢复（见 `NAVIGATION_DESIGN.md`）。

## 12. 场景 A–G 追踪

> 记号：✅ 正常路径可工作；⚠️ 正常路径可工作但有可观察副作用/依赖兜底；❌ 存在状态分叉或丢失。所有"可工作"结论均为**代码路径推断**，未在本次任务中真机执行（只读约束）。

| 场景 | 代码路径 | 结论 | 关键风险 |
|---|---|---|---|
| **A** 歌手A → 播放器 → 点歌手A → 返回 | `goArtistOf`(`MainViewModel.kt:10368`) → `closeOverlays()`(:10335，立即 `playerOpen=false`) → `openDetailInternal(Artist, "player-artist-A", behind=openedDetail)` → `stacking=true` 放行(:1603) → 压入**新 flightKey** `player-artist-A`（同实体第 2 实例） → 返回 `closeTop` → `below`=原 A → `promoteBehind` → UI `4854-4866` 写回 | ⚠️ | ① 播放页无退出动画（`closeOverlays` 直接 ritual）；② 若打开瞬间 `detailBusy`，`closeOverlays` 已关播放页而 `openDetailInternal` 在 :1604 拒绝 → 用户停在原地、播放页消失；③ 返回时 A 会重播"进入"飞行 |
| **B** A → B → A → 返回 | 第二次 A 的 `flightKey` 与栈中 A 相同；`DetailController.open` 规则 2：`occurrences(1) < MAX_OCCURRENCES(2)` → **再压一层** → 栈 `[A,B,A]`；返回 → 弹到 B | ⚠️ | 行为随出现次数变化：第 3 次 A 时 `occurrences=2` → 截断到该层，返回**直接离开**而不是回 B。用户无法预测"返回去哪" |
| **C** A→B→C 多次返回 | 每次 `requestCloseDetail`：`closeTop` + 读 below + `promoteBehind`；每次都是完整 Exiting 飞行 + 下一层的 Entering 飞行 | ⚠️ | ① 3 层需要 3 轮完整动画，返回手感与"页面栈深度"耦合；② busy 窗口内返回被吞（F3）；③ 任一步 `promoteBehind` 因 busy 提前返回 → F2 错位 |
| **D** A → 播放器 → 关闭 → 返回 A | 关闭播放页走 `requestPlayerExit`（或 ritual），不动 `detailNav`；返回 `requestCloseDetail` 正常弹 A | ✅ | 关闭路径不同导致旗标残留不同（F6）；1500ms 兜底（F10） |
| **E** 播放器打开期间底层详情变化 | 有专门补偿：`playerReturnToExistingDetail`(`MainViewModel.kt:1549`)、`albumAfterPlayerExit`(:1237) + `AppRoot.kt:212-220` "关完再开"；`PlayerMiniTransition.kt` 的 `sheetOnFlightClock` 排除这两种旗标 | ⚠️ | 用"旗标 + 延迟补偿"表达"播放页与详情页互斥"，任意一个旗标漏清就退化成"底栏不回来/封面卡住"；新增一种"播放页里进详情"必须再补一个旗标 |
| **F** 快速开关、动画中返回 | `openDetailInternal` :1604 拒绝但 :1685 仍写 `openedDetail`（F1）；`requestCloseDetail` :1948 直接 return；BackHandler `detailBusy -> Unit`（F3） | ❌ | 状态分叉 + 返回被吞；这是"连续快速操作后返回错页"的最可能来源 |
| **G** 多 Tab 切换后恢复原历史 | `discardOtherDetails` 清空其它 tab 的 controller 栈（:1265-1279）；`key(detailTab)` 销毁宿主 remember（`AppRoot.kt:510-534`） | ❌（按"恢复历史"预期） | 切走再回来 = 列表根页；当前是**有意为之**，但一旦产品要"每 Tab 独立历史"，现状无法增量支持 |

## 13. 证据缺口（明确未验证）

1. **未真机复现**：A–G 的 ⚠️/❌ 判定基于代码路径；没有在 `anim/home` 构建上执行 `PlayerDetailNavRegressionTest` / `DetailNavCharacterizationTest`，也未用 `AnimProbe` 抓 `traceNav` 日志。
2. **未读完全部 28 个入口**：只逐行核了 `openDetailInternal`、`requestCloseDetail`、`promoteBehind`、`goArtistOf`、`goAlbumArtistOfName`、`openAlbum/Artist/Playlist`；其余入口（`openHomePlaylistDetail` 等）只统计了调用点。
3. **工作区有其他 Agent 改动**：`AppRoot.kt`/`MainViewModel.kt` 本次未在 `git status` 的已修改列表中（列表见交接文档），但不能排除会话期间被改写；若行号对不上，以函数名为准。
4. **`detail-flight-architecture-v1.md`（20037 字节）尚未逐行读**：其中可能已有更细的转场矩阵；本报告与其结论不冲突，但未做交叉引用。
5. **性能未测**：未测 249 个 state 的重组范围、`Flight` 全局读导致的整页重组（`FlightClock.kt` 注释已自述"runningState 布尔镜像"是为了避免每帧重组）。
