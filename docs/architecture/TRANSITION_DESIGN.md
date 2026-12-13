# 转场系统设计（目标）

> 目标：**转场是导航的观察者，不是导航的一部分**；每个转场有独立时钟、可中断、可反向；封面/文字/播放页 morph 三类动画各自独立，但共享同一套锚点与协调协议。
> 现状见 `CURRENT_ARCHITECTURE.md` §5，问题见 `ARCHITECTURE_AUDIT.md` F4、F5。

## 1. 现状的三个耦合点

| 耦合 | 证据 |
|---|---|
| 导航相位由 UI `remember` 持有 | `AppRoot.kt:4053-4057` `shown/phase/promotedRef`；组合期 `4180-4227`/`4516-4576` 直接改相位 |
| 转场参数塞进业务对象 | `DetailRef` 带 `flightKey/startWidthPx/startRadiusDp/manualCover/artistFlies/manualNoSheet/fastScrim`（`DetailTransition.kt:58-91`） |
| 全局单例时钟 | `object Flight`（`FlightClock.kt`）`key/reverse/rawT` 全 app 一份，两个转场重叠即互相覆盖 |

## 2. 分层与职责

```
core/transition/
  TransitionCoordinator.kt     唯一 owner：flight 集合、生命周期、与 NavState 对齐
  FlightHandle.kt              单次转场：id/kind/rawT/reverse/phase（替代 object Flight）
  AnchorRegistry.kt            AnchorKey -> Rect / TextAnchor（onGloballyPositioned 写入）
  TransitionSpec.kt            声明式参数（时长、曲线、分阶段阈值），按 kind 查表
  geometry/                    纯 Kotlin，无 Compose：CoverFlightGeometry / TextFlyerGeometry /
                               PlayerMorphGeometry / ScrimGeometry
  layers/                      Compose 渲染层：CoverFlightLayer / TextFlyerLayer /
                               PlayerMorphLayer / PageFadeLayer
```

```kotlin
enum class FlightKind { PagePush, PagePop, CoverToDetail, CoverFromDetail, CoverToPlayer,
                        CoverFromPlayer, TitleFlyer, ArtistNameFlyer, PlayerMorph, Scrim }

class TransitionCoordinator {
    val flights: SnapshotStateList<FlightHandle>
    fun start(kind: FlightKind, request: TransitionRequest): FlightHandle
    fun cancel(id: FlightId)                       // 立即结束并 settle 到 from 侧
    fun reverse(id: FlightId)                      // 从当前 t 反向（返回时用）
    fun handleFor(anchor: AnchorKey): FlightHandle?
}
```

- **每个 flight 一个时钟**：`FlightHandle.rawT` 由自己的 `withFrameNanos` 循环推进（沿用现状 `Flight.play` 的逐帧实现，它避免了 `Animatable` 首帧 `playTime=0` 的额外一帧）。
- `FlightHandle` 提供 `FiniteAnimationSpec<Rect>`（现 `ClockSpec` 按 handle 而非 object Flight 取值），因此 `Modifier.sharedElement` 的 `boundsTransform` 能绑定到**具体某次**转场，而不是"当前全局那次"。
- 协调器同时最多允许 **一个同 kind 的 flight**：新请求到来时，若同 kind 在跑，`reverse` 走同一 handle；不同 kind（如切 Tab 时打开详情）互不抢占。

## 3. 与导航解耦

导航只发出"意图"，不持有动画进度：

```kotlin
sealed interface NavEffect {
    data class Push(val entry: NavEntry, val transition: TransitionRequest) : NavEffect
    data class Pop(val entry: NavEntry, val transition: TransitionRequest) : NavEffect
}
data class TransitionRequest(
    val kind: FlightKind,
    val sourceAnchors: AnchorSnapshot,   // 点击帧快照（不可变），源页销毁也不丢
    val targetAnchors: AnchorKey,        // 目标页注册后回填
    val cover: CoverSpec?,               // 仅封面飞行用
)
```

- `Navigator` 返回 `NavState` + `List<NavEffect>`；`TransitionCoordinator` 消费 effect 起飞行；**页面组件不再决定"何时进入/退出"**。
- `TransitionRequest` 由**点击点**构造（`onClick` 处 `vm.captureAnchors(key)`），替代现状 `flightSrcRects/flightEntryRects` 两套 map 与 `openDetailInternal` 的 12 个动画参数。
- 页面退出时，`OverlayHost` 只渲染 `current`/`previous` 两个 entry，视觉参数来自 `flight.geometryP` 的纯派生（现状 `pageAlphaCalc/scrimNow/heroScrimNow` 可原样搬进 `geometry/`）。

## 4. 三类动画各自独立

| 动画 | owner | 是否保留自研 |
|---|---|---|
| 封面飞入/飞出（详情、播放页） | `CoverFlightLayer` + `CoverFlightGeometry` | **保留**。现状 `PlayerCoverFlightPlan.kt`（642B）与 `DetailOverlayHost` 的 manual 分支行为要逐帧对齐 |
| 标题/歌手名文字飞行（前缀切分） | `TextFlyerLayer` + `TextFlyerGeometry` | 保留。现状 `TextFlyState(prefixLen, tailAlpha)` + `flyerPrefixLen`（`AppRoot.kt:6367`）抽象成纯函数 |
| 播放页 ↔ 迷你条 morph | `PlayerMorphLayer` + `PlayerMorphGeometry` | 保留。参照 hdemirbassmusic 的 `PlayerMorphGeometry` 把阈值/插值抽成纯对象 + 单测 |
| 整页 push/pop 滑动 | `PageFadeLayer` | 可交给 `NavDisplay.transitionSpec`（阶段 5） |

关键：**一个 `SharedTransitionLayout` 只服务"官方 shared element"能表达的部分**（同 layout、由 AnimatedVisibility 驱动）。手驱的部分（拖拽、中途反向、封面在两页之外飞行）留在自有 layer，两者通过 `AnchorKey` 对齐矩形，不共享时钟。

## 5. 中断、反向与清理

| 事件 | 行为 |
|---|---|
| 飞行中再次返回 | `coordinator.reverse(handle)`：从当前 `rawT` 按 `1-eased` 继续，不 reset。若导航已 `Pop` 则 `handle.target = previous` 后反向 |
| 飞行中打开新页 | 同 kind 复用 handle 反向；异 kind 并行（各自 layer 独立） |
| 源页在飞行中被销毁 | 锚点已快照进 `TransitionRequest`，不受影响（现状靠 `flightEntryRects` 做同样的事） |
| 目标页迟迟未就绪 | `TransitionRequest.awaitTarget(maxMs=150)`（现状 `AppRoot.kt:4580-4656` 的 150ms 上限 + 12 帧 M22 等待），超时**以占位矩形起飞**而不是丢弃转场 |
| 进程/Activity 重建 | 所有 flight 丢弃，页面直接呈现终态（不重播）；替代现状 1500ms 超时兜底（`AppRoot.kt:222-234`） |
| 连续快速开关 | `PlayerOverlayState`/`Navigator` 的幂等入口拦截；flight 层面最多一个同 kind |

禁止：用 `delay(...)` 猜动画结束；以 `flightBusy` 阻塞用户返回（返回应反向，不是吞掉）。

## 6. 新增一种转场的接入步骤

1. 在 `FlightKind` 加枚举；
2. 在 `geometry/` 写纯函数（输入 `p: Float` + 锚点，输出 Rect/alpha），配 JVM 单测；
3. 在 `layers/` 写一个 Composable，只读 `FlightHandle`；
4. 在 `TransitionSpec` 注册时长/曲线/分阶段阈值；
5. 触发点用 `NavEffect.Push/Pop(transition = ...)` 或 `coordinator.start(...)`。

**不需要改**：`Navigator`、`AppRoot`、被跳转的页面组件、其它动画的 layer。这是检验"转场是否解耦"的验收标准。

## 7. 测试

| 层 | 测试 |
|---|---|
| `geometry/*` | 纯 JVM：端点值、NaN/负值钳制、分阶段阈值（对齐 hdemirbassmusic `PlayerMorphGeometryTest` 的写法） |
| `TransitionCoordinator` | 纯 JVM：start/reverse/cancel 的 `rawT` 连续性、同 kind 抢占、`awaitTarget` 超时 |
| 入口矩阵 | 现有 12 入口（`docs/architecture/entry-audit.md`）逐条：进入/返回/动画中断，按项目既有"红灯先行 + 进度数值 p(t)"纪律记录 |
| 回归 | 保留 `androidTest/.../anim/DetailNavCharacterizationTest.kt`（408 行）作为行为基线，迁移后同一断言必须仍绿 |

## 8. 明确不改

- `PlayerScreen.kt` 封面渲染、`PaletteExtractor.kt` 评分逻辑：本次只改"动画进度从哪里读"，不改渲染与取色实现。
