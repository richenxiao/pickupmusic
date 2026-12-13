# 导航系统设计（目标）

> 目标：**一份导航状态、一条写路径、一个返回优先级表**；页面实例可标识、可恢复、可测试；播放器覆盖层与详情导航正交。
> 现状与问题见 `CURRENT_ARCHITECTURE.md` §3 / `ARCHITECTURE_AUDIT.md` F1–F4、F7、F11。

## 1. 唯一所有者

```
core/navigation/
  NavKey.kt          @Serializable 业务 key（ArtistKey/AlbumKey/PlaylistKey/HomeKey/SearchKey/LibraryKey）
  NavEntry.kt        key + instanceId + presentation + savedStateRef
  NavState.kt        topLevelKey + stacks: Map<TopLevelKey, List<NavEntry>> + overlay
  Navigator.kt       dispatch(NavEvent) -> 新 NavState（纯函数）
  NavHost.kt         Compose 渲染层（唯一读 NavState 的地方）
  BackDispatcher.kt  返回优先级表
  DuplicatePolicy.kt Push / SingleTop / ReuseExisting
```

- `Navigator` 内部是一个 `mutableStateOf<NavState>` 单写者，`state` 只读暴露。
- 对外只有 `dispatch(NavEvent)`；`NavEvent` 是唯一写入口。
- `Navigator` **不依赖 Compose**（只有 `mutableStateOf` 一个 runtime 依赖，可替换为纯 `MutableStateFlow` 以便 JVM 测试；推荐直接 `MutableStateFlow<NavState>`，Compose 用 `collectAsState`）。
- `NavState` 只含可序列化数据；**动画参数（`flightKey/startWidthPx/startRadiusDp/manualCover/...`）不得进入 NavState**，它们在 `TransitionSpec` 里由 `TransitionCoordinator` 按 `NavKey` 查表得到。

## 2. 页面实例如何标识

两个身份必须分开，这是现状最大的概念混淆（`flightKey` 同时当实例 ID 和动画锚点 ID）：

| 身份 | 类型 | 用途 | 生成 |
|---|---|---|---|
| 业务身份 | `NavKey`（`ArtistKey(id)`） | 判等、去重、深链、恢复 | 由页面参数构造 |
| 实例身份 | `NavInstanceId`（`Long`/`String`） | ViewModel 作用域、SaveableState、转场锚点、`key()` | `Navigator` 压栈时分配 |

```kotlin
@Serializable data class ArtistKey(val id: String) : NavKey
@Serializable data class AlbumKey(val id: String) : NavKey

data class NavEntry(val key: NavKey, val instanceId: NavInstanceId, ...)
```

动画锚点用 `AnchorKey(instanceId, role)`（`role = Cover | Title | ArtistName | Back`），不再用 `"home-artist-A"` 这种把入口、实体、槽位拼进字符串的 key。

## 3. 重复页面策略（替代 `maxOccurrences=2`）

现状：`DetailController.open` 规则 2 在"同 flightKey 已出现 2 次"时截断栈（`DetailController.kt:163-172`），导致 A→B→A 的行为随出现次数变化（审计场景 B）。

目标：把策略显式化，按 key 类型声明，**没有隐式截断**：

```kotlin
enum class DuplicatePolicy {
    Push,           // 允许同 key 多实例（详情页默认）：A→B→A → [A,B,A]，返回回 B
    SingleTop,      // 栈顶同 key 不重复压栈（防双击）
    ReuseExisting,  // 栈中已有则弹到该实例并复用（用于"回到专辑"这类显式跳转，如 JetNews 的 popUpTo）
}
```

决策：

- **详情页（Artist/Album/Playlist）默认 `Push` + 栈顶判等 `SingleTop`**。理由：同一歌手从播放页、专辑页、搜索页进入时，滚动位置和返回目的地不同，复用同一实例会丢上下文；用户预期是"返回回到上一页"（场景 B）。
- **显式"回到某页"用 `ReuseExisting`**（例如从专辑页进入歌手，返回应回专辑：直接 `Pop`，不需要 `detailReturnTo`）。
- 不再有 `MAX_OCCURRENCES`；深度上限保留（`MAX_DEPTH=20`），超限时丢最底层**并记录诊断事件**（现状静默丢弃）。
- 双击：由 `SingleTop` 在 `Navigator` 内判等，返回 `Rejected(reason=AlreadyTop)`，UI 可选择"滚动到顶"（对齐 nav3-recipes 的 `onReselect`）。

## 4. 栈与多 Tab

```
stacks: Map<TopLevelKey, List<NavEntry>>
```

- 每个顶层 Tab 一条独立栈（对齐 NIA `NavigationState.subStacks`、nav3-recipes `backStacks`）。
- 切 Tab **只改 `topLevelKey`，不动任何栈**；每 Tab 的滚动位置与页面实例由 `SaveableStateHolder` 按 `instanceId` 保存。
- 迁移期保留一个开关 `AppConfig.retainTabStacks`：`false` 时切 Tab 清其它栈，等价现状 `discardOtherDetails`（`MainViewModel.kt:1265-1279`），保证阶段 1–4 行为不回退；阶段 5 打开。
- `TabPager` 仍可保留三页常驻 + `pagerOffset`（`AppRoot.kt:3946-4031`），因为它是**渲染**优化；但它不再写 `detailTab`、不再调 `discardOtherDetails`。

## 5. 详情 = 栈条目，不再是第二套页面系统

现状两套（审计 F7）：覆盖层走 `DetailController`，音乐库页内下钻走 `albumKey/artistKey/plId` + `LibraryScreen` 的 `AnimatedContent`。

目标：**所有详情页都是 `stacks[Library]` 或 `stacks[Home]` 里的条目**，区别只在 `presentation`：

```kotlin
enum class Presentation { Route, Overlay }
```

| 来源 | presentation | 渲染位置 |
|---|---|---|
| Home / Search 点卡片 | `Overlay` | `OverlayHost`，覆盖在 `TabPager` 之上，底层 Tab 可见 |
| Library 列表下钻 | `Route` | Library 的舞台内整页渲染，仍盖住列表 |
| 播放页点歌手 | `Overlay` | 先关播放页，再在 OverlayHost 进入 |

- `presentation` 在 `push` 时由 `PresentationPolicy` 决定（依据 `originTopLevel` + `key` 类型），存进 entry。
- `NavHost` 只渲染 `current`（presentation 对应宿主）；退出时渲染 `previous` 作为底层，这正是现状 `DetailOverlayHost` 已在做的"below 页可见"。
- 收益：`LibraryScreen.subKey`（`:363-368`）与 `ArtistDetail` 的双返回分支（`:2966-2970`）删除；`restoreTabIfDrillFullyClosed` 与 `detailReturnTo` 都不再需要。

## 6. 播放器覆盖层与详情导航

播放器**不是**栈条目，是独立的覆盖层（它的"打开"不改变页面历史，符合"关闭播放页回到原页面"）：

```
NavState.stacks          页面历史
PlayerOverlayState        Closed | Opening | Open | Closing（唯一 owner，见 PLAYER_ARCHITECTURE.md）
```

两者用**意图**协作，不用旗标：

```kotlin
// AppIntents.kt
sealed interface AppIntent {
    data class OpenArtistFromPlayer(val artistId: ArtistId, val anchor: AnchorKey) : AppIntent
    data class ClosePlayerThen(val next: AppIntent) : AppIntent
}

// AppIntentHandler（唯一协调者）
suspend fun handle(intent: AppIntent) {
    when (intent) {
        is ClosePlayerThen -> { playerOverlay.closeAndAwait(); handle(intent.next) }
        is OpenArtistFromPlayer -> {
            // 1) 记录锚点快照（点击帧）  2) 关播放页（等 Closing 完成）
            playerOverlay.closeAndAwait()
            navigator.dispatch(NavEvent.Push(ArtistKey(intent.artistId), DuplicatePolicy.Push))
        }
    }
}
```

- 现有 `albumAfterPlayerExit`（`:1237`）+ `AppRoot.kt:212-220` 的 `LaunchedEffect` 延迟补偿、`playerReturnToExistingDetail`（`:1549`）、`artistReturnFlight`（`:1305`）全部删除，改由 `closeAndAwait()` 的顺序保证。
- 播放页的返回优先级仍高于详情（对齐现状 `RootBackHandler` 注释）：`BackDispatcher` 里 player 排在 detail 前。

## 7. 返回：优先级表 + 不吞事件

```kotlin
interface BackHandler { fun handleBack(): BackResult }   // Handled | Unhandled | Deferred
object BackDispatcher {
    // 顺序即优先级；每个 handler 必须返回 Unhandled 让事件继续下沉
    private val handlers = listOf(
        modalHandler,        // 弹窗/菜单/批量操作（现状 25+ 分支）
        lyricsHandler,
        playerOverlayHandler,
        detailStackHandler,
        tabRootHandler,
        // 落到系统：finish / 桌面
    )
    fun dispatch(): Boolean = handlers.firstOrNull { it.handleBack() != Unhandled }?.let { true } ?: false
}
```

- **禁止** `detailBusy -> Unit`（`AppRoot.kt` 现状）。转场期间返回两种合法选择：
  - `Deferred`：记录 `pendingBack=1`，`TransitionCoordinator` 到 `Settled` 后执行一次；
  - 或让 `Navigator` 立即 `Pop`，转场层负责"从当前进度反向"（推荐，见 `TRANSITION_DESIGN.md` §5）。
- 现状 `RootBackHandler` 的 25+ 个 `when` 分支应拆成各 owner 的 handler，但**优先级表集中一处**，便于测试"某个弹窗打开时返回关谁"。

## 8. 状态保存与恢复

| 级别 | 机制 |
|---|---|
| 配置变更 | `rememberSaveable` per `instanceId`；`NavState` 本身在 `remember` 中存活 |
| 进程死亡 | `NavKey` 全 `@Serializable`；`NavState` 序列化进 `SavedStateHandle`；恢复时重建 `instanceId` |
| 页面态 | Entry 级 `ViewModel` + `SavedStateHandle`；VM 随 entry 出栈销毁（对齐 nav3-recipes `rememberViewModelStoreNavEntryDecorator`） |
| 非恢复项 | 播放器覆盖层开关、动效进度、当前锚点：进程死亡后重置为 Closed |

## 9. Navigation 3：三种方案评估

| 方案 | 收益 | 风险 | 改造成本 | 对现有动画影响 |
|---|---|---|---|---|
| **A. 保留现状，吸收思想** | 零框架风险；可先只做"单一真相 + 返回表"；动画完全不动 | 自己维护栈/恢复代码（约 300–500 行）；Nav3 的 entry 生命周期/Scene 需自己实现 | 低（阶段 1–2） | 无 |
| **B. 渐进引入 Nav3**（推荐） | 用 `NavBackStack<NavKey>`/`NavDisplay`/`entryDecorators` 拿恢复、entry VM、预测性返回；转场用 `NavDisplay.TransitionKey` metadata，自研飞行用 `SharedTransitionLayout` 外的自有 layer 保留 | 两套导航并存期边界要严；Nav3 的 `transitionSpec` 是 `AnimatedContent` 语义，**不能直接表达"手驱进度 + 中途反向"**，自研封面飞行必须留在自有 layer | 中（阶段 1 先收敛状态，阶段 5 再接 `NavDisplay`） | 中：正片转场可映射到 `transitionSpec`；封面/文字飞行保持自有 |
| **C. 完整迁移 Nav3** | 长期最贴官方方向；多栈/Scene/预测返回开箱即用 | 所有页面（含 2326 行 `DetailOverlayHost` 的自定义相位）需重写；动画参数体系要重做；一次改坏面大 | 高（跨 3–4 个大版本） | 高：现有 `Flight` 单例时钟与 `sharedElement` bounds 的耦合必须拆掉 |

**决策：B。** 理由：
1. 拾音的核心体验是**手驱/中断式封面飞行**（`Flight.play` 逐帧、中途可反向），Nav3 的 transitionSpec 是"enter/exit 声明式"，不能替代；
2. Nav3 真正解决的是"key 化栈 + entry 级状态 + 多栈保留 + 恢复"，这些可以先用自己的 `NavState`/`Navigator` 实现（方案 A 的部分），等状态收敛、测试就位后，再把 `NavHost` 换成 `NavDisplay`（方案 B）；
3. 直接 C 会把"修状态"和"换框架"两个风险叠加，不符合本项目的渐进原则。

迁移路径见 `MIGRATION_ROADMAP.md` 阶段 1（状态收敛）与阶段 5（宿主替换，可选）。
