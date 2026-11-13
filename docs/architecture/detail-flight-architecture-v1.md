# 拾音 · 详情转场子系统架构方案 v1.1

> 性质：**目标设计 + 迁移计划**，不是现状描述。
> 代码是唯一事实来源：本文与代码冲突时以代码为准，先向用户报告冲突，不要按本文硬改。
> 基线：`anim/home @ c792fa2`（本地 tag `arch-baseline-2026-11-13`）。
> **v1.1（2026-11-13，Phase 0 收尾修订）**：并入 Phase 0 的入口审计结论、基线归类结果
> 与 Phase R 调研结论；Phase 2/3 验收门槛按实测基线修正（E11 已绿，退出作门槛的是
> BUG-2..6）；Phase 3 增补播放页入口并入统一引擎。v1 原稿存于 `E:\破解音乐\detail-flight-architecture-v1.md`。

---

## 1. 目标与范围

**要消灭的四类反复出现的缺陷**

| 类 | 表现（用户已报告） | 本质 |
|---|---|---|
| A 多写者状态 | 封面落地后消失、白块残留 | 同一状态有多个写入点，清除时机各自维护 |
| B 角色换手重建 | 歌手页返回回顶部、写真重播打开飞行 | 同一页面在"页内/底层/前台"多个调用点渲染，换角色即销毁重建 |
| C 双转场机制 | 目的地多画一份封面、白底占位、封面变形 | 统一飞行层与 SharedTransitionScope 同时存在，第二条绘制路径会绕过隐藏 |
| D 检测器与模型脱节 | 假红、漏报、"已知基线红"被长期忽略 | 探针口径随模型改动而不同步 |

**范围**：专辑 / 歌手 / 歌单详情页的导航状态、渲染、封面与文字飞行。
**不在范围**：设置页、Agent、歌词、播放页自身动画、底栏切换（已稳定）。
**非目标**：不改任何视觉效果、时长、缓动、功能。

---

## 2. 现状事实（c792fa2 实测，来自只读调查；入口结论来自 Phase 0 运行时审计）

- `MainViewModel.kt` 9036 行（单个 class 8951 行）；`AppRoot.kt` 5892 行，其中 `DetailOverlayHost` 1534 行；`LibraryScreen.kt` 3521 行，其中 `AlbumDetail` 858 / `ArtistDetail` 642 / `PlaylistDetail` 388 行。
- 详情/飞行状态 22 个 `var` 在 VM 内，写入点分散在 MainViewModel、AppRoot、各 Screen 约 20 处；其中 **8 个状态有 ≥2 个写入点**：`openedDetail`、`detailBusy`、`detailReturnTo`、`detailBehind`、`detailStackBelow`、`detailPromoteBehind`、`detailCoverHiddenKey`、`detailFlightKey`。`detailCoverHiddenKey` 由 AppRoot 的 `SideEffect` 反向写回 VM。
- 详情 Composable 调用点：`AlbumDetail` 3 处、`PlaylistDetail` 3 处、`ArtistDetail` 4 处（页内 / 底层 / 前台）。
- 转场机制并存：统一飞行层（手写 Canvas）+ `TextFlyer` + `sharedElementWithCallerManagedVisibility` ×8 + `sharedBounds` ×2 + `renderInSharedTransitionScopeOverlay` ×9；`AnimatedContent` ×22、`AnimatedVisibility` ×28、手写 `Animatable` ×24、`animate*AsState` ×50。
- 11 个详情入口几乎都同时走"统一飞行层 + TextFlyer + sharedElement 两端"。
- `AppRoot` ↔ `LibraryScreen` 存在循环依赖（`LibraryScreen` import `drawCounted`）。
- 验证资产已存在：`MatrixTest` 37 例（`mainClock.autoAdvance=false`，16ms/帧，确定性）、E3/E5/注入自检/长名截图等用例；**MatrixTest 同进程全量会崩溃**（原因与分批方案见 `baseline-2026-11-13.md` §2）。
- **（v1.1，入口审计结论，`entry-audit.md`）**：
  - 音乐库歌手行实际走 `MixedListRow:823 → openLibraryArtistDetail`（统一覆盖层）；
    `LibraryScreen:709` 的 `vm.openArtist(e.key)` 是**页内路由的另一条路径**，对歌手行的
    chip=artists 视图**不可达**——旧文档里"LibraryScreen:707 与 openLibraryArtistDetail 矛盾"
    的答案是：两者都在，但渲染到屏幕上的歌手行走覆盖层入口。
  - 搜索歌手入口实测走 `SearchScreen:178 → openSearchArtistDetail`；
    `SearchScreen:509` 的 `openArtist` 属另一套表面（页内路由）。**Phase 2 必须先核实它是否
    仍可达（运行时证据为准）；不可达则删除，可达则并入 `open(...)` 统一入口。**
  - 播放页→专辑/标题走**手写 `Animatable` 飞行**且退出 `noSource`（整页淡出），是唯一
    未进统一飞行层的入口族（并入 Phase 3，见 §6）。
- 基线红归类（v1.1，`baseline-2026-11-13.md` §7）：BUG-1（离屏源退出夹边块，6 例，→Phase 3）、
  BUG-2（退出后与进入前不一致，A9 4.16–14.05%，8 例，→Phase 2）、BUG-3（E12 鬼影盲区）、
  BUG-4（D5 无样本）、BUG-5（D4 非参与元素消失）、BUG-6（进入闪烁尖峰，间歇）。
  **v1 里写的"E11 exit 2.932% 吻合用户录屏现象"在 Phase 0 已证伪**：那是记录窗口在落地前
  结束的检测器误差（`extra` 25→40 后 E11 双绿）；用户录屏现象的复现责任移交回归 (a)
  （落地后观察窗 ≥1.5s，`Phase0RegressionTest#artistReturnSettledZeroChange`）。

---

## 3. 根因（对应四类缺陷）

- **R1（A）** 导航语义被拆成 `behind / below / promote / returnTo / openedDetail` 五六个变量，它们都在编码同一件事："栈里除栈顶之外还有什么"。
- **R2（B）** 同一详情页按角色放在不同调用点。角色一变，Compose 视为不同节点，实例销毁重建，页面内部状态（滚动、折叠）丢失，于是长出 `savedUi / artistUiStates / restoreScroll / restoreSnapshot / artistEnterRestoreScroll` 一堆补丁，补丁之间还有时序依赖。
- **R3（C）** 运动中的封面本应只由飞行层绘制，但目的地页面仍通过 SharedTransitionScope 的 overlay 参与绘制；各页面各自实现"飞行期间隐藏"，专辑修了、歌单漏了。`DetailRef.startRadiusDp` 有默认值 28f（歌手头像参数），歌单漏传就变成圆形。
- **R4（D）** 探针口径与模型各自演化；红测试被归为"已知基线"后不再有人负责。

---

## 4. 不变量（每条必须有唯一的强制点 + 至少一个测试）

| # | 不变量 | 强制点 |
|---|---|---|
| I1 | **单一事实来源**：`DetailState`（栈 + 转场态）是详情导航唯一状态；busy、hiddenAnchors、flightKey 等全部派生，禁止独立写入 | `DetailController` |
| I2 | **单写者**：状态只能经 `DetailController` 的命令修改；UI 层不得直接赋值，只能上报事件（如 `onFlightSettled`） | `DetailController`（纯 Kotlin，状态只读暴露） |
| I3 | **一个 entry 一个实例**：每个 `DetailEntry` 只被组合一次，`key(entry.id)`；角色变化只改变 `isTop` 参数，不改变实例 | `DetailHost` |
| I4 | **单一转场机制**：封面/标题的运动只由 `FlightEngine` 绘制；飞行期间目的地与源的锚点**不绘制任何东西**（含背景、阴影、占位字母） | `FlightAnchor` 组件 |
| I5 | **刚体卡片**：封面飞行宽高恒相等、同一进度驱动位置/宽/高/圆角；位图映射不变；无过冲；圆角按屏幕像素插值 | `FlightSpec`（纯函数，JVM 单测） |
| I6 | **起点显式**：`FlightOrigin` 是 sealed 类型，各入口必须显式构造，**没有几何默认值** | 类型系统（漏传编译不过） |
| I7 | **页面内部状态随实例保存**：滚动/折叠由 `rememberLazyListState` 等随实例存在；不再有快照、一次性标志 | I3 的结果 |
| I8 | **检测器与模型同源**：探针由引擎统一输出；红测试只能是"登记在册的预期红"，不允许"已知基线" | `expected-red` 棘轮（见 §7） |
| I9 | **导航逻辑可 JVM 单测**：`DetailController` 不依赖 Compose | 目录与依赖约束 |

---

## 5. 目标架构

### 5.1 目录

```
ui/detail/
  state/    DetailState.kt  DetailController.kt   // 纯 Kotlin，无 Compose 依赖
  host/     DetailHost.kt   DetailLayer.kt
  flight/   FlightSpec.kt  FlightClock.kt(迁入)  FlightLayer.kt
            TextFlyer.kt   AnchorRegistry.kt     FlightAnchor.kt
  screens/  AlbumDetail.kt  ArtistDetail.kt  PlaylistDetail.kt (+各自子组件)
ui/util/    drawCounted 等跨包工具（消除 AppRoot↔LibraryScreen 循环依赖）
```

### 5.2 数据模型（示意；字段以现有 `DetailRef` 为准，迁移时逐字段核对）

```kotlin
@JvmInline value class EntryId(val v: Long)

sealed interface DetailTarget {
    data class Album(val albumKey: String) : DetailTarget
    data class Artist(val artistKey: String) : DetailTarget
    data class Playlist(val id: Long) : DetailTarget
}

sealed interface FlightOrigin {            // 无几何默认值（I6）
    data class Card(val anchor: AnchorKey, val cornerDp: Float, val title: TitleFlight?) : FlightOrigin
    data class PlayerCover(val trackId: Long /* … */) : FlightOrigin
    data object None : FlightOrigin
}

data class DetailEntry(val id: EntryId, val target: DetailTarget, val tab: Tab, val origin: FlightOrigin)

sealed interface Transition {
    data object Idle : Transition
    data class Entering(val entryId: EntryId) : Transition
    data class Exiting(val entryId: EntryId /* + 退出时捕获的起止矩形 */) : Transition
}

data class DetailState(val stack: List<DetailEntry> = emptyList(), val transition: Transition = Transition.Idle)
```

### 5.3 命令与规则

命令：`open(target, origin)`、`closeTop()`、`switchTab(tab)`、`onFlightSettled(entryId)`。

规则**沿用当前行为，不重新设计**：Phase 1 先写"特征测试"把现有行为（busy 期间忽略、深度上限、"点来时那张等于返回"、切 tab 丢弃详情不播退出动画等）固化为 reducer 单测，再实现 controller。

派生：
- `busy = transition !is Idle`
- `hiddenAnchors(state)`：单一函数，由 `Entering/Exiting` 的 entry 算出源锚点与目的地锚点集合；`AnchorRegistry.isHidden(key)` 只读它。
- 返回键 → `closeTop()`。

### 5.4 渲染

```kotlin
@Composable fun DetailHost(state: DetailState, ...) {
    Box {
        state.stack.forEachIndexed { i, e ->
            key(e.id) { DetailLayer(e, isTop = i == state.stack.lastIndex) }
        }
        FlightLayer(state.transition)   // 唯一绘制运动封面/文字的地方
    }
}
```

- 库页内的 `alb:/art:/pl:` 路由与所有入口统一改为 `open(...)` 压栈，删除页内调用点。
- 页面内部状态用 `rememberLazyListState()`，随实例常驻，不再有快照机制。

### 5.5 飞行引擎

- `FlightSpec`：纯函数 `sample(progress) -> FlightFrame(rect, radiusPx)`；封面 `rigid = true`（宽高相等、无过冲、单一进度）。JVM 单测覆盖 I5。
- `FlightClock`：沿用现有确定性时钟。
- `AnchorRegistry` + `FlightAnchor(key) { content }`：源卡片与目的地封面都通过它登记；**隐藏规则只在这一处实现**——隐藏时不组合内容、背景透明、无阴影、无占位。首页卡片、库行、歌手页专辑卡、三种详情封面共用，不再各自实现。
- `TextFlyer`：布局抽成纯函数（前缀/尾部切分），可 JVM 单测。
- SharedTransitionScope：详情转场相关的 `sharedElement ×8 / sharedBounds ×2 / renderInOverlay ×9` 在 Phase 3 逐入口族删除；非详情转场（播放页形变、歌词等）不动。

### 5.6 旧 → 新映射

| 旧 | 新 |
|---|---|
| `openedDetail` | `stack.last()`（沿用 per-tab 语义，Phase 1 核实） |
| `detailBehind / detailStackBelow / detailPromoteBehind / detailReturnTo` | 栈中位置 + `closeTop()` 语义；删除 |
| `detailBusy` | 派生 |
| `detailFlightKey` | `entry.id` / `transition` |
| `detailCoverHiddenKey`（SideEffect 写回） | `hiddenAnchors(state)` 派生；删除写回 |
| `flightSrcRects` | `AnchorRegistry`（`DisposableEffect` 登记/注销） |
| `flightExitFrom/To` | `Exiting` 内捕获 |
| `artistUiStates / savedUi / restoreScroll / restoreSnapshot / artistEnterRestoreScroll` | 删除（实例常驻） |
| `DetailRef.startRadiusDp = 28f` 默认值 | `FlightOrigin` 必填 |
| `detailManualFlyerKey / detailFastScrim` | 核实后并入 `Transition` 或 `FlightLayer` 局部 |

---

## 6. 迁移计划

每阶段结束打 tag `arch-phaseN-done`；回退点 = 上一个 tag。每步单独提交、提交信息带阶段号。

### Phase 0 · 安全网（只动测试与脚本，**零生产代码**）— 已完成，tag `arch-phase0-done`
1. 备份：`git bundle` 到仓库外路径；提交脏的 2 个测试文件。
2. 查清 MatrixTest 同进程崩溃原因；写分批 runner（每方法独立进程，汇总成一张表）。
3. 在基线 tag 上全量跑一遍，生成 `baseline` 表：每个红必须归类为 `BUG-xx → 由 Phase N 修` 或 `DETECTOR-WRONG → 修检测器`，**不允许"已知基线"**。
4. 入口审计：11 个入口 × 进入/退出，用临时日志记录**实际**调用链与渲染点；结束后撤掉日志。
5. 补 3 条用户可见缺陷的回归用例：**基线上实测全绿**（tag 已含 11-11～13 的修复）——
   回归 (a) 的观察窗按用户录屏场景扩到落地后 ≥1.5s（v2）；检测器有效性由正控与
   合成自检保证（`baseline §6/§9`）。
6. 建立 `expected-red` 棘轮文件（见 §7）。

**验收**：一条命令跑完全部用例并出汇总；所有红均已归类；runner 支持断点续跑（`-Resume`）。

### Phase 1 · 状态单写者
1. 特征测试：把当前导航行为写成测试（在现有代码上先全绿）。
2. 实现纯 Kotlin `DetailController`，单测与特征测试逐条一致；不一致处列清单由用户裁决。
3. VM 中的旧变量改为**由 controller 派生的只读属性**（适配层，UI 暂不动），按顺序替换写者：`detailCoverHiddenKey`（删除 SideEffect 写回）→ `detailBusy` → `detailFlightKey` → `behind/below/promote/returnTo` → `openedDetail`。每替换一个就跑相关批次。

**验收**：8 个多写者状态各只剩 controller 一个写入点；既有绿的保持绿，红不增加。
**本阶段单独有价值**：即使后面回退，也保留状态层成果。

### Phase 2 · 渲染单实例（风险最高，用户可见）
顺序：**歌手 → 专辑 → 歌单**，每个单独提交。

**产品决定（2026-11-13，用户拍板）**：专辑A → 点歌手名进歌手页 → 点歌手页里另一张专辑B，
连续返回必须是 **返回歌手页 → 再返回专辑A**（完整栈 3 层）。当前实现的单槽返回
（`detailBehind/returnTo` 只记一层）不满足，Phase 2 的栈模型按"完整栈"设计。
- 每个详情页只剩 1 个调用点（`DetailHost` 内）；库页内路由、`artistKey` 页内 UI 路径删除；入口统一 `open(...)`。
  - **入口审计落点**：先核实 `SearchScreen:509 openArtist` 是否仍可达，不可达即删。
- 删除 `savedUi / artistUiStates / restoreScroll / restoreSnapshot / artistEnterRestoreScroll`。

**验收（v1.1，按实测基线修正）**：BUG-2（A9，8 例：d10a/b/c、e10 exit、x2_e2/e8/e9/e10）
红→绿；BUG-3（e12）、BUG-4（d5）、BUG-5（d4）、BUG-6（d2/d2b，间歇）红→绿。
E11 已绿，**不再作门槛**；回归 (a) 若为红则一并转绿。其余绿不变；**用户真机录屏门**（见 §7）。

### Phase 3 · 飞行单机制
1. `FlightAnchor` + `AnchorRegistry`，迁移全部入口的源与目的地；隐藏规则唯一化。回归 (b) 红→绿（若基线即绿则作为防回归保持）。
2. `FlightSpec` 刚体化 + 单测；`FlightOrigin` 必填，删除 28f 默认。回归 (c) 红→绿（同上）。
3. 逐入口族删除详情转场的 `sharedElement / sharedBounds / renderInOverlay`（先首页→专辑，再库→专辑，再歌手/歌单/搜索/播放页）。每族单独提交与验证。
4. `TextFlyer` 布局纯函数化，补长名单测。
5. **（v1.1 增补）播放页入口族并入统一引擎**：播放页→专辑/标题目前是手写 `Animatable`
   飞行、退出 `noSource`（整页淡出）——与统一飞行层是第二条绘制路径。并入
   `FlightOrigin.PlayerCover`，退出语义（无源整层淡出）作为 `FlightOrigin.None` 的
   显式退出策略由引擎承担，不再页内手写。

**验收**：BUG-1（离屏源退出夹边块，6 例）红→绿；用户真机录屏门。

### Phase 4 · 纯搬迁与拆分
- 剩余的 `DetailOverlayHost` 内容按职责搬进 `host/` 与 `flight/`；`LibraryScreen / AppRoot` 按屏段拆；消除循环依赖；文件 ≤ 600 行。
- **每个提交只搬代码，零逻辑修改**；搬迁前后探针数值逐位一致。

---

## 7. 验证体系

- **确定性**：沿用固定帧推进；冷缓存变体（`whiteBlockColdCache` 同类）覆盖首页/库/歌单入口。
- **JVM 单测**：reducer、`FlightSpec` 不变量、`TextFlyer` 布局。
- **棘轮**：`androidTest/expected-red.txt`，每行 `用例名 | BUG-id | 预期在 Phase N 变绿`。
  规则：未登记的红 → 立即停下；登记的红变绿 → 同一提交里从列表删除；新增登记需用户批准。
- **真机录屏门**（Phase 2、3 结束各一次）：用户对 11 个入口各录一段进入+退出，重点看：落稳后是否还有变化、目的地有无白块、封面是否整张等比。
- **注入自检**：`InjectionSelfCheckTest` 随模型更新，保证检测器能抓到故意注入的缺陷。
- **Phase R 结论（v1.1）**：保留自研飞行引擎。依据：官方 SharedTransitionLayout / Navigation 3 /
  Orbital 在 R2（真实 origin/滚动）、R3（标题/歌手名同步、长名不跳）、R8（确定性逐帧测试）
  **均无可用证据**（官方文档访问受阻，仓库内证据只能证明 R7 的 overlay 属第二绘制路径）；
  且迁移意味着全部 11 个入口的锚点/时钟/文字切分协议重写，与 Phase 3 的"删除第二条绘制
  路径"目标直接冲突。可借鉴：OverlayClip 圆角插值、栈即状态、anchor API 形状
  （`phase-r-research.md`）。**注**：历史上两次"官方方案缺陷"事故来自**两套引擎同时绘制**，
  不是官方机制本身不可用——Phase 3 删除第二条路径后不排除局部再评估。

---

## 8. 风险与最坏情况

| 风险 | 说明 | 缓解 / 回退 |
|---|---|---|
| Phase 2 回归 | 渲染结构变更波及全部详情入口，最可能出现用户可见回归 | 歌手→专辑→歌单逐个提交；回退到 `arch-phase1-done` |
| Phase 3 删除 sharedElement | 若它承担了未发现的量测/返回职责，会出现新问题。探针曾显示其通道"惰性"，但未覆盖所有入口 | 先审计再删；逐入口族提交 |
| 真机独有问题 | 冷缓存、GPU、帧率差异，模拟器无法完全复现 | 真机录屏门；冷缓存用例 |
| 工期 | 限流（429）与长时间思考使进度不稳 | 每步控制在可独立提交验证的体量 |
| 最坏情况 | Phase 2 后出现无法定位的真机问题 | 回到 `arch-phase1-done`，保留状态层成果，再决定是否重来 |

预估（Claude Code 工作量，含验证）：P0 约 0.5–1 天；P1 约 1 天；P2 约 1.5–2 天；P3 约 1–1.5 天；P4 约 1–2 天。合计约 5–7 个工作日，验证占大头。

---

## 9. 工作规则（给 Claude Code）

1. 每个阶段开工前先读代码核实本文假设；与代码不符先报告。
2. 一次只做一个子步骤，单独提交，提交信息带阶段号。
3. 搬迁类提交不含逻辑修改；功能类提交不混搬迁。
4. 每步后跑相关批次测试并贴摘要；红的处理遵循棘轮。
5. 不顺手修无关问题；发现的记到 backlog，不改。
6. **代码质量**
   - 文件 ≤ 600 行，函数 ≤ 100 行（Composable ≤ 150）。
   - 禁止"一次性读后清除"的标志位；禁止 UI 层写 VM 状态；禁止为几何参数提供默认值。
   - 对外暴露只读状态（`StateFlow` / `val`），修改只走命令。
   - 每条不变量在代码里有一处强制点，并有对应测试；强制点处用 KDoc 写明不变量编号。
7. 汇报格式：不超过 10 行；含提交号、跑过的批次与结果、红/绿变化、遇到的与本文不符之处。
