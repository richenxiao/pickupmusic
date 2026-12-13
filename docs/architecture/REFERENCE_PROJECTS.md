# 参考项目源码研究记录

> 方法：浅克隆（`git clone --depth 1`）到 `E:\Software\AndroidPhone\arch-research\`，只读源码；未构建、未运行。每项目均记录 commit SHA 与文件路径/行号。
> 研究局限统一说明：① 只精读与拾音问题相关的子集，不覆盖全仓库；② 未执行测试/构建，代码行为结论来自阅读；③ 行号对应下列 commit。

| 项目 | 仓库 | 研究时 commit | 研究深度 |
|---|---|---|---|
| Now in Android | https://github.com/android/nowinandroid | `2982e63cb691ad49cd009aab43dc206fee6699c2`（2026-10-20） | 模块清单、Nav3 导航、feature api/impl、VM/UiState、导航与 VM 测试、convention 插件 |
| Navigation 3 Recipes | https://github.com/android/nav3-recipes | `c6e82bacaab748cefb1f50af0adacff9d8a73a4c`（2026-11-25） | 多栈、转场 metadata、Scene（list-detail）、生命周期、共享 VM、retain、saveable |
| PixelPlayerOSS | https://github.com/PixelPlayerHQ/PixelPlayerOSS | `1664e8e636b57655a4f47dc9f3325b081cb02fc9`（2026-11-21） | 单模块分层、MusicService、PlaybackStateHolder、QueueStateHolder、PlayerViewModel/PlayerUiState |
| hdemirbassmusic | https://github.com/hdemirbass/hdemirbassmusic | `1811c2a064aa5dc82431265403bd359c5fda1e59`（2026-12-07） | 模块结构、可移植播放契约、PlayerConnection、PlayerMorphGeometry、NavHost 转场、CompositionLocal |
| Jetpack Compose Samples | https://github.com/android/compose-samples | `924e1b5587f54f1a8b48c39aee0f30c2f503f97d`（2026-12-04） | JetNews（Nav3+SharedTransitionLayout）、Jetcaster（NavHost+作用域下传）、Jetsnack（sharedBounds） |

---

## A. Now in Android

**URL**：https://github.com/android/nowinandroid ｜ **Commit**：`2982e63cb691ad49cd009aab43dc206fee6699c2`

### 实际研究的文件

- `settings.gradle.kts:47-91`
- `build-logic/convention/src/main/kotlin/AndroidFeatureApiConventionPlugin.kt:22-32`
- `build-logic/convention/src/main/kotlin/AndroidFeatureImplConventionPlugin.kt:26-50`
- `core/navigation/src/main/kotlin/.../core/navigation/Navigator.kt:26-89`
- `core/navigation/src/main/kotlin/.../core/navigation/NavigationState.kt:43-113`
- `core/navigation/src/test/kotlin/.../core/navigation/NavigatorTest.kt:37-148`
- `feature/foryou/api/src/main/kotlin/.../api/navigation/ForYouNavKey.kt:22-25`
- `feature/foryou/impl/src/main/kotlin/.../impl/navigation/ForYouEntryProvider.kt:28-35`
- `feature/foryou/impl/src/main/kotlin/.../impl/ForYouViewModel.kt:47-159`
- `feature/foryou/impl/src/main/kotlin/.../impl/OnboardingUiState.kt:24-50`
- `feature/foryou/impl/src/test/kotlin/.../impl/ForYouViewModelTest.kt:57-77`
- `app/src/main/kotlin/.../ui/NiaApp.kt:224-273`、`app/src/main/kotlin/.../ui/NiaAppState.kt:42-113`
- `feature/foryou/api/build.gradle.kts`、`feature/foryou/impl/build.gradle.kts`、`core/navigation/build.gradle.kts`

### 关键类/函数与真实调用关系

```
NiaApp (app)
 └─ rememberNiaAppState(networkMonitor, userNewsResourceRepository, timeZoneMonitor, deepLinkKey)
     └─ rememberNavigationState(startKey=ForYouNavKey(), topLevelKeys=TOP_LEVEL_NAV_ITEMS.keys, deepLinkKey)
         ├─ topLevelStack = rememberNavBackStack(startKey)
         └─ subStacks = topLevelKeys.associateWith { rememberNavBackStack(it) }
 └─ NavDisplay(entries = navigationState.toEntries(entryProvider), sceneStrategies=[listDetail], onBack = navigator.goBack())
     └─ NavigationState.toEntries -> 每条 subStack 套 SaveableStateHolder + ViewModelStore decorator
     └─ entryProvider { forYouEntry(navigator); bookmarksEntry(...); ... }
         └─ EntryProviderScope<NavKey>.forYouEntry(navigator) { entry<ForYouNavKey> { key -> ForYouScreen(..., hiltViewModel<ForYouViewModel, Factory> { it.create(key) }) } }
```

- `Navigator.navigate(key)` 三分支：`key == currentTopLevelKey` → 清子栈；`key in topLevelKeys` → 切顶层；否则 `remove(key); add(key)`（**栈内去重、移到栈顶**）。
- `Navigator.goBack()`：不在顶层根 → 弹子栈；在 start 顶层根 → `error("You cannot go back from the start route")`；否则弹顶层栈。
- `ForYouViewModel`：`@HiltViewModel(assistedFactory=Factory)` + `@AssistedInject`，注入 `SavedStateHandle`、仓库、`GetFollowableTopicsUseCase`、`@Assisted key: ForYouNavKey`；输出 4 个 `StateFlow`（`deepLinkedNewsResource/isSyncing/feedState/onboardingUiState`），UI 只读 + 调 intent。
- `OnboardingUiState`：sealed interface 的 `Loading/LoadFailed/NotShown/Shown(topics)`，`Shown.isDismissable` 派生。
- `NavigatorTest` 用 `NavBackStack<NavKey>` 直接构造 `NavigationState`，在 JVM 上断言 `testNavigateSingleTop`（重复 navigate 不新增）与 `testMultiStack`（切顶层后子栈保留）。
- `ForYouViewModelTest`：`MainDispatcherRule` + Test repositories + `SavedStateHandle()`，纯 JVM。

### 解决了什么问题

1. **多返回栈**：每个顶层 Tab 一条 `NavBackStack`，切 Tab 不丢子栈；`isAtTopLevel` 派生控制 UI（仅顶层显示 app bar）。
2. **页面实例与业务 key**：`@Serializable NavKey`（含参数）作为唯一身份；VM 由 key 驱动，`SavedStateHandle` 保存深链状态。
3. **恢复**：`rememberNavBackStack` + `rememberSaveableStateHolderNavEntryDecorator` + `rememberViewModelStoreNavEntryDecorator`，config/process death 可恢复；nav3-recipes 的同一机制在 `basicsaveable` 用例中对照演示。
4. **模块约束**：`AndroidFeatureApiConventionPlugin` 强制 api 模块 `api(:core:navigation)`；impl 强制 core:ui/designsystem/lifecycle/nav3，且 `testOptions.animationsDisabled = true`。

### 代价与局限

- 模块数量 ~30：Gradle 配置、跨模块改动、构建时间是真实成本；单模块项目照搬会"为了边界付双倍成本"。
- 每个 feature 两个模块（api/impl）在只有 `:app` 一个消费者时收益很低。
- Hilt + assisted factory 增加了 VM 构造的样板；拾音目前是手写 DI，引入 Hilt 需要一次性迁移所有 VM（现有只有 1 个 VM，成本反而低，但收益也低）。
- NIA 没有拾音这种"手驱可中断封面飞行 + 覆盖层 + 播放页 morph"的转场；`NavDisplay` 的 transitionSpec 不能直接表达中途反向。

### 值得拾音借鉴

1. `NavKey` + `NavBackStack` + 每 Tab 独立栈 + `isAtTopLevel` 派生（`core/navigation` 的设计可以直接借鉴，即使不引入 Nav3 库）。
2. entry 级 ViewModel/SaveableState 装饰器 → 拾音 `NavEntry.instanceId` + 页面 VM 的形态。
3. "VM 只输出 StateFlow + intent 函数"（`ForYouViewModel`）→ 拾音 `HomeViewModel/LibraryViewModel` 模板。
4. 纯 JVM 测 `Navigator` 与 VM（`NavigatorTest`/`ForYouViewModelTest`）→ 拾音 `core:navigation` 的测试写法。
5. convention plugin 强制依赖（等到拾音真拆模块时再用）。

### 不适合拾音

- 30 模块 + api/impl：见 `MODULE_BOUNDARIES.md` §5。
- Hilt：拾音只有一个 ViewModel，引入 DI 框架的收益 < 迁移成本（当前 `ShiyinApp` 懒加载已足够）。
- 官方 shared element 全量替换自研飞行：`phase-r-research.md` 与本次审计都表明"手驱 + 两种绘制路径并存"会出第二份封面；保留自研。

---

## B. Navigation 3 Recipes

**URL**：https://github.com/android/nav3-recipes ｜ **Commit**：`c6e82bacaab748cefb1f50af0adacff9d8a73a4c`

### 实际研究的文件

- `app/src/main/java/com/example/nav3recipes/multiplestacks/NavigationState.kt:38-121`
- `app/src/main/java/com/example/nav3recipes/multiplestacks/Navigator.kt:26-54`
- `app/src/main/java/com/example/nav3recipes/animations/AnimatedActivity.kt:49-110`
- `app/src/main/java/com/example/nav3recipes/scenes/listdetail/ListDetailScene.kt:46-130`
- `app/src/main/java/com/example/nav3recipes/scenes/listdetail/ListDetailActivity.kt:72-116`
- `app/src/main/java/com/example/nav3recipes/lifecycleowner/LifecycleOwnerActivity.kt:72-90`
- `app/src/main/java/com/example/nav3recipes/sharedviewmodel/SharedViewModelActivity.kt:60-95`
- `app/src/main/java/com/example/nav3recipes/sharedviewmodel/SharedViewModelStoreNavEntryDecorator.kt:45-90`
- `app/src/main/java/com/example/nav3recipes/retain/RetainActivity.kt:38-104`
- `app/src/main/java/com/example/nav3recipes/basicsaveable/BasicSaveableActivity.kt:40-75`、`basic/BasicActivity.kt:43-70`

### 关键类/函数与真实调用关系

```
rememberNavigationState(startRoute, topLevelRoutes)
 ├─ topLevelRoute = rememberNavKey(startRoute)
 ├─ backStacks = topLevelRoutes.associateWith { rememberNavBackStack(it) }
 └─ NavigationState(startRoute, topLevelRoute, backStacks)
     └─ toDecoratedEntries(entryProvider):
          backStacks.mapValues { (_, stack) ->
             listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator())
             rememberDecoratedNavEntries(stack, decorators, entryProvider)
          } -> 只返回"在用"的顶层栈（最多两条，exit through home）
Navigator.navigate(route): 顶层 -> topLevelRoute=route；否则 backStacks[topLevel].add(route)
Navigator.goBack(): 当前栈根==顶层 -> 回 startRoute；否则 removeLastOrNull()
```

- **转场**：`NavDisplay(backStack, onBack = { removeLastOrNull() }, entryProvider = ..., transitionSpec = slideInHorizontally togetherWith slideOutHorizontally, popTransitionSpec = ..., predictivePopTransitionSpec = ...)`；单个 entry 可 `metadata = metadata { put(NavDisplay.TransitionKey){...}; put(NavDisplay.PopTransitionKey){...}; put(NavDisplay.PredictivePopTransitionKey){...} }`（`AnimatedActivity.kt:67-94`）。
- **Scene**：`ListDetailScene` 实现 `Scene<T>`（`key/previousEntries/entries/content`），按窗口宽度与 metadata（`listPane()/detailPane()`）决定 40/60 双栏；`ListDetailActivity.kt:109-116` `private fun NavBackStack<NavKey>.addDetail(detailRoute) { removeIf { it is ConversationDetail }; add(detailRoute) }`——**同一实体详情只保留一个实例**。
- **共享 VM**：`entryDecorators = listOf(SaveableStateHolder..., SharedViewModelStore...)`；child entry `metadata = SharedViewModelStoreNavEntryDecorator.parent(ParentScreen.toContentKey())`；decorator `onPop = { viewModelStoreProvider.clearKey(key) }`（VM 随 entry 出栈销毁）。
- **retain**：`rememberRetainedValuesStoreNavEntryDecorator()` + `retain { ... }`，进程死亡重置。
- **saveable 对照**：`rememberNavBackStack` + `@Serializable NavKey` 可恢复（BasicSaveable）；`mutableStateListOf<Any>`（Basic）不可恢复。

### 解决了什么问题

1. 把"返回栈"变成**可组合原语**（`NavBackStack` 是 `SnapshotStateList`），可序列化 key 支持进程恢复。
2. 每个 entry 自带 SaveableState/ViewModel 作用域，"页面状态随页面实例走"有了官方机制。
3. Scene 策略让"同一份栈在不同窗口尺寸下呈现不同布局"（list-detail 双栏）成为纯策略，而非页面内 if。
4. entry/全局两级转场 metadata，使"哪种跳转用哪种动效"集中声明。

### 代价与局限

- 只是**原语**：实体去重、业务身份、返回语义仍需应用自己实现（`removeIf` 就是业务代码）。
- `SceneStrategy` 与 `metadata` 增加概念负担；拾音只有一个手机形态，没有 list-detail 需求。
- `NavDisplay` 的 `transitionSpec` 是 `AnimatedContent` 语义：enter/exit 声明式，**不能表达"手驱进度、中途反向、跨层封面飞行"**；Nav3 目前与 `SharedTransitionLayout` 的集成只在 JetNews sample 有（`rememberSceneState(sharedTransitionScope = this)`）。
- 生态仍年轻（alpha/接口变更），对"长期稳定"目标而言，依赖其 internals 有风险。

### 值得拾音借鉴

1. `NavState = 顶层 key + Map<topLevel, BackStack>` 的形状（直接用于拾音 `core:navigation`）。
2. 每个 entry 一个 saveable/VM 作用域（拾音用 `instanceId` 实现同样语义）。
3. `addDetail` 这种"显式去重"写法，比拾音现在的 `maxOccurrences=2` 隐式截断可读。
4. 转场 metadata 声明"哪种 pop 用哪种动效"→ 拾音 `TransitionSpecRegistry` 的参考。

### 不适合拾音

- 整个 `NavDisplay` 替换：见 `NAVIGATION_DESIGN.md` §9（决策 B：先自研状态机，阶段 5 可选接入宿主）。
- Scene 策略：拾音无平板双栏需求，YAGNI。
- `rememberNavBackStack` 的 `@Serializable` 约束会限制 key 里的类型（拾音需要小心 `flightKey` 这种表现参数，目标架构已把它们移出导航态）。

---

## C. PixelPlayerOSS

**URL**：https://github.com/PixelPlayerHQ/PixelPlayerOSS ｜ **Commit**：`1664e8e636b57655a4f47dc9f3325b081cb02fc9`

### 实际研究的文件

- `app/src/main/java/com/lostf1sh/pixelplayeross/data/media/MediaControllerFactory.kt:10-20`
- `app/.../data/service/MusicService.kt`（2574 行，读头部与职责）
- `app/.../presentation/viewmodel/PlaybackStateHolder.kt:37-200+`（1125 行）
- `app/.../presentation/viewmodel/QueueStateHolder.kt:16-68`
- `app/.../presentation/viewmodel/PlayerUiState.kt:16-61`
- `app/.../presentation/viewmodel/PlayerViewModel.kt`（5292 行，读头部与依赖）
- `app/.../presentation/viewmodel/MainViewModel.kt:19-98`
- `settings.gradle.kts`（仅 `:app`）、`app/build.gradle.kts`

### 关键类/函数与真实调用关系

```
MusicService (MediaSessionService, 2574 行)
 ├─ ExoPlayer + DualPlayerEngine/FadingPlayer/MappingPlayer/PreviousButtonPlayer/TransitionController
 ├─ MediaSession + 自定义命令 + 通知 + Glance widget + EqualizerManager + 主题色
PlayerViewModel (@HiltViewModel, 5292 行)
 ├─ 注入 MusicRepository/UserPreferences/ThemePreferences/DualPlayerEngine/SyncManager/DispatcherProvider
 ├─ 直接 import androidx.compose.runtime.mutableStateOf / snapshotFlow / Animatable
 └─ 输出 PlayerUiState（40 字段 @Immutable data class）+ 多个 StateFlow
PlaybackStateHolder (@Singleton, 1125 行)
 ├─ mediaController: MediaController? + mediaControllerStack
 ├─ _stablePlayerState: MutableStateFlow<StablePlayerState>
 ├─ _currentPosition: MutableStateFlow<Long>
 ├─ initialize(scope)  // owners.push(scope)，进程级
 └─ tick 常量：SLIDER 250ms / MINI 1000ms / BACKGROUND 1000ms
QueueStateHolder (@Singleton, 69 行)   // 只存洗牌前顺序 + 洗牌计算
MainViewModel (99 行)                  // 只暴露 sync/isSetup/isLibraryEmpty
```

### 解决了什么问题

1. **多 controller 生命周期**：`mediaControllerStack` + `setMediaController/clearMediaController` 处理 Activity 重建与多客户端（`PlaybackStateHolder.kt:179-198`）。
2. **位置抖动治理**：`pausedPositionOverride`、`coldStartSnapshot`、`shuffleToggleJob` + 冷却常量（400ms/4000ms/1500ms），把"Media3 回调抖动"收在 holder 内。
3. **队列逻辑可独立**：`QueueStateHolder` 只有 69 行，纯 Kotlin、可单测（`prepareShuffledQueueSuspending` 在 Default 调度器算洗牌）。
4. **主 VM 保持薄**：`MainViewModel` 99 行，播放全部在 PlayerViewModel/StateHolder——证明"按职责拆 VM"可行。

### 代价与局限

- **厚 service（2574 行）**：播放 + 通知 + widget + 主题 + EQ 全在服务里，服务难以单测，改动面大。拾音的 520 行薄壳明显更健康。
- **PlayerViewModel 5292 行**：拆了 MainViewModel，却把复杂度灌进 PlayerViewModel；`PlayerUiState` 40 字段，是另一个"巨型状态"。
- **VM 里持 Compose 状态（`mutableStateOf/Animatable`）**：播放状态与 UI 动画混在 VM，无法在 JVM 上测，也不符合"UI 只渲染"。
- 仍是传统 Navigation Compose（`AppNavigation.kt` 819 行 + `Transitions.kt` + `PlayerSheetBackCoordinator`），播放页 sheet 的返回逻辑靠 coordinator 协调。

### 值得拾音借鉴

1. `QueueStateHolder` 的"只抽一块、纯 Kotlin、可测"——拾音可先抽 `QueuePolicy`/`ShuffleOrder`（已有 `ShuffleOrder.kt` 38 行）。
2. `PlaybackStateHolder` 的"单一 ticker + 分档 tick + 抖动覆盖"思路（拾音 `PlayerController` 已有 ticker，需保留但收口）。
3. 薄 `MainViewModel`：证明 VM 可以按 feature 拆。
4. `MediaControllerFactory` 这类薄工厂：把 Media3 依赖限制在一处。

### 不适合拾音

- 厚 service：拾音服务应保持 `MediaSession` + 音频管线 + 自定义命令执行，不做 UI/主题/widget。
- 5292 行 PlayerViewModel + 40 字段 UiState：拾音应走"会话快照 + 小投影"，而不是再造一个巨型 VM。
- VM 内 Compose 动画状态：禁止。

---

## D. hdemirbassmusic

**URL**：https://github.com/hdemirbass/hdemirbassmusic ｜ **Commit**：`1811c2a064aa5dc82431265403bd359c5fda1e59`

### 实际研究的文件

- `settings.gradle.kts`（feature 按 `feature/<name>/{domain,data,presentation}`、KMP、显式 projectDir 重映射）
- `feature/playback/domain/src/commonMain/kotlin/com/hdemirbass/music/playback/PlaybackController.kt:1-51`
- `.../PlaybackSnapshot.kt:1-91`
- `.../PlaybackQueueController.kt:1-77`
- `feature/playback/presentation/src/commonMain/kotlin/.../PlayerMorphGeometry.kt:1-193` 与 `commonTest/.../PlayerMorphGeometryTest.kt:1-84`
- `app/src/main/kotlin/com/hdemirbass/music/playback/PlayerConnection.kt:1-150`（897 行）
- `app/src/main/kotlin/com/hdemirbass/music/playback/PlaybackServiceConnector.kt:60-72`
- `app/src/main/kotlin/com/hdemirbass/music/AppCompositionLocals.kt:28-70`
- `app/src/main/kotlin/com/hdemirbass/music/AppNavHost.kt:31-102`
- `app/src/main/kotlin/com/hdemirbass/music/AppRootContent.kt:764/938`

### 关键类/函数与真实调用关系

```
feature/playback/domain (纯 Kotlin/KMP)
 ├─ interface PlaybackController : PlaybackQueueController
 │    val playbackSnapshot: StateFlow<PlaybackSnapshot>
 │    togglePlayPause/play/pause/seekTo/requestSkip/setRepeatMode/setShuffleEnabled
 │    updateQueue/appendQueue/playQueue/playTrack
 ├─ data PlaybackSnapshot(track, phase, playWhenReady, isPlaying, positionMs, durationMs,
 │                        mediaItemIndex, mediaItemCount, repeatMode, shuffleEnabled,
 │                        canSkipPrevious, canSkipNext, errorMessage, audioOutput)
 ├─ interface PlaybackQueueController { queueSnapshot; playQueueItem; moveQueueItem; removeQueueItem; ... }
 └─ object PlaybackQueuePolicy { nextIndex(...) } + fun moveQueueIndices(indices, from, to)

app/playback/PlayerConnection.kt (Android 适配, 897 行)
  class PlayerConnection(context, binder: MusicBinder, database, scope)
      : Player.Listener, PlaybackController
  ├─ service = binder.service; getPlayerOrThrow() -> ExoPlayer
  ├─ playbackState: MutableStateFlow<Int>; playWhenReady; isPlaying = combine(...)
  └─ mediaMetadata: MutableStateFlow
AppCompositionLocals.kt:30  val LocalPlayerConnection = staticCompositionLocalOf<PlayerConnection?> { error(...) }
AppRootContent.kt:764        LocalPlayerConnection provides playerConnection
AppNavHost.kt:50-89          NavHost(enterTransition = if (isMorphRoute(target)) Motion.artwork() else Motion.push(),
                                     exitTransition = if (isMorphRoute(target)) fadeOut(0.7f) else slideOut+parallax,
                                     popEnterTransition/popExitTransition 对称)
```

### 解决了什么问题

1. **可移植播放契约**：`PlaybackSnapshot` 不含 Media3/Android/DB 类型（注释原文"Read-only playback state without Media3, Android, or database types"），Android/desktop 各自适配 → 拾音可以做同样的 `PlaybackSession`，把 Media3 关在 `service` 包。
2. **队列纯函数**：`nextIndex/moveQueueIndices` 有 commonTest，测试不依赖 Android。
3. **转场几何纯对象**：`PlayerMorphGeometry`（193 行）把所有阈值/插值/手势判定变成纯函数，`PlayerMorphGeometryTest`（84 行）断言端点/NaN/分阶段淡出——这是拾音 `PlayerMiniTransition.kt`（714 行，无纯函数）最直接的改进参照。
4. **导航与转场分工**：`AppNavHost` 统一 push/pop 动效，`isMorphRoute(target)` 决定"这次跳转是 morph 还是普通 push"——转场类型由路由声明，不由页面内部判断。

### 代价与局限

- 30+ Gradle 模块 + KMP（commonMain/desktopTest）：构建与配置成本高；拾音只有 Android，KMP 收益为零。
- `PlayerConnection` 897 行仍是"胖适配器"，且用 `staticCompositionLocalOf` 把几乎所有东西（DB、下载、同步、播放器）全局化——可读性/可测性有代价。
- `getPlayerOrThrow()` 在服务未就绪时抛异常（代码注释也承认 race），说明"服务绑定与 UI 初始化"的时序仍是难点，拾音用 `MediaController` 异步 connect 也有同类问题，需要显式 `Idle/Connecting/Ready` 状态。
- 仍是 Navigation Compose：多栈/恢复能力不如 Nav3（`NavHost` 单栈 + 各 Tab 内部 pager）。

### 值得拾音借鉴

1. `PlaybackController/PlaybackSnapshot/PlaybackQueueController` 的接口形状（直接作为 `core:playback-api` 的设计蓝本）。
2. `PlayerMorphGeometry` 的"几何纯函数 + 常量 + JVM 测试"——拾音应把 `PlayerMiniTransition.kt` 的几何与阈值抽成 `PlayerMorphGeometry`，动画层只读它。
3. `AppNavHost` 的 `isMorphRoute(target)`：转场类型由**目的路由**决定，集中一处。
4. `PublishAmbientBackgroundColor` 的生命周期处理（`ON_RESUME` 才发布、dispose 不清别人的色）——拾音做全局主题色时可直接参考。

### 不适合拾音

- KMP/30 模块：见 `MODULE_BOUNDARIES.md`。
- 全局 CompositionLocal 塞一切：拾音应只在 `AppRoot` 提供少数几个（`Navigator`、`PlaybackSession`、`PlayerOverlayState`、`TransitionCoordinator`），其余经 VM 构造注入。
- Navigation Compose 单栈：拾音需要多 Tab 独立栈（借鉴 Nav3/NIA，而非本项目的单 NavHost）。

---

## E. Jetpack Compose Samples

**URL**：https://github.com/android/compose-samples ｜ **Commit**：`924e1b5587f54f1a8b48c39aee0f30c2f503f97d`

### 实际研究的文件

- `JetNews/app/src/main/java/com/example/jetnews/ui/JetnewsNavDisplay.kt:48-131`
- `JetNews/app/src/main/java/com/example/jetnews/ui/navigation/Navigator.kt:22-62`
- `Jetcaster/mobile/src/main/java/com/example/jetcaster/ui/JetcasterApp.kt:42-103`
- `Jetcaster/mobile/src/main/java/com/example/jetcaster/ui/player/PlayerScreen.kt:385`（`Modifier.sharedElement`）
- `Jetsnack/app/src/main/java/com/example/jetsnack/ui/JetsnackApp.kt:65`、`ui/components/Snacks.kt:496`、`ui/home/Feed.kt:77`、`ui/snackdetail/SnackDetail.kt:164-497`、`ui/components/Filters.kt:77`、`ui/home/FilterScreen.kt:112`

### 关键类/函数与真实调用关系

```
JetNews (Nav3 + SharedTransitionLayout)
 JetnewsNavDisplay:
   entryProvider { homeEntry(... navigateToPost = { navigator.navigate(PostKey(it), popUpTo = PopUpTo(HomeKey)) }); postEntry(onBack = navigator::goUp); ... }
   navEntries = navigationState.toDecoratedEntries(entryProvider)
   SharedTransitionLayout {
     sceneState = rememberSceneState(entries = navEntries, sceneStrategies = [listDetailStrategy],
                                     sharedTransitionScope = this, onBack = onBack)
     NavigationBackHandler(state = rememberNavigationEventState(SceneInfo(scene), previousScenes),
                           onBackCompleted = { repeat(navEntries.size - scene.previousEntries.size) { onBack() } })
     NavDisplay(sceneState, navigationEventState,
                predictivePopTransitionSpec = { unveilIn() togetherWith scaleOut(0.8f, origin by edge) })
   }
 Navigator.navigate(key, popUpTo): top-level -> topLevelKey；单顶判等；popUpTo 清栈；再 add
Jetcaster (NavHost)
 SharedTransitionLayout { CompositionLocalProvider(LocalSharedTransitionScope provides this) {
   NavHost(navController=appState.navController, popExitTransition={scaleOut(0.9f)}, popEnterTransition={None}) {
     composable(Home) { CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) { MainScreen(...) } }
     composable(Player) { ... PlayerScreen(onBackPress=appState::navigateBack) }
   } } }
```

### 解决了什么问题

1. **shared element 与导航集成**：JetNews 把 `SharedTransitionLayout` 的 scope 交给 `rememberSceneState`，`NavDisplay` 内部用 scene 计算前后景，转场由 navigation event 驱动（含 predictive back 的 `unveilIn/scaleOut`）。
2. **同一 key 的实例语义**：`Navigator.navigate` 的 single-top + `popUpTo` 表达"不要重复实例 / 回到某页"，比"按出现次数截断"可读。
3. **作用域下传**：Jetcaster 用两个 CompositionLocal（`LocalSharedTransitionScope`/`LocalAnimatedVisibilityScope`）让深层页面能声明 `sharedElement`，不必层层传参。
4. **状态提升**：samples 的 Screen 都接收 `UiState + lambda`，不持业务状态（`JetcasterAppState`/`JetNews NavigationState` 持导航）。

### 代价与局限

- samples 体量小、无持久化/深链/多栈历史复杂度；JetNews 的 Navigator 只有 62 行，不代表生产规模。
- 官方 shared element 要求两端在**同一** `SharedTransitionLayout` 且由 `AnimatedVisibility/contentKey` 驱动；拾音的"覆盖层 + 手驱 + 播放页跨窗口"不满足该前提（`docs/architecture/phase-r-research.md` 已记录仓库实测：overlay 预绘制=第二份封面；源行与目的地同 key=measure 死循环）。
- samples 未覆盖"中途反向/连续快速开关"的转场正确性测试。

### 值得拾音借鉴

1. `popUpTo` + single-top 的显式返回语义（替代 `maxOccurrences`）。
2. JetNews 的 `NavigationBackHandler` + `previousScenes`：返回时按"实际要弹的层数"循环 `onBack()`——拾音 Scene/覆盖层退回可借鉴。
3. Screen 的 `(UiState, lambdas)` 形状（拾音 `HomeScreen(vm)` 直接拿 VM 是反例）。
4. 转场 scope 由宿主提供、页面只声明（拾音的 `DetailOverlaySpec` 让页面组装 20+ 字段，是反例）。

### 不适合拾音

- 直接套用官方 `sharedElement` 替代自研封面飞行：见 `phase-r-research.md` 与 `TRANSITION_DESIGN.md` §4。
- Jetcaster 的"播放器=nav 目的地"：拾音播放器是覆盖层，关闭后要回到原页面且不产生历史；作为目的地会污染返回栈（除非用 `popUpTo` 清理，反而更绕）。

---

## 交叉观察（五个项目的共性）

1. **都有"key → 页面"的显式身份**：NIA `NavKey`、nav3-recipes `NavKey`、JetNews `NavKey`、hdemirbass `route String`、PixelPlayer `Screen` sealed。拾音是唯一用 `flightKey` 字符串兼作身份的。
2. **播放器状态都从 UI 中抽出**（NIA 无播放器；PixelPlayer `PlaybackStateHolder`；hdemirbass `PlaybackController`）。拾音的 `PlayerController` 方向对，但把 Compose 状态与业务混在一起。
3. **转场纯函数化是共同趋势**：hdemirbass 的 `PlayerMorphGeometry`、JetNews 的 transitionSpec metadata、nav3-recipes 的 metadata——拾音的几何散在 2326 行宿主里。
4. **没有项目用"按出现次数截断栈"**：它们用 single-top / popUpTo / removeIf。拾音的 `maxOccurrences=2` 是独特且不可预测的设计。
5. **没有项目把导航相位放在 UI 的 `remember` 里**：均由导航状态/Scene 派生。这是拾音最需要改的一点。
