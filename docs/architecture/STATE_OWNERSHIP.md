# 状态所有权规范（目标）

> 本文定义拾音改造后的状态归属与更新路径。现状见 `CURRENT_ARCHITECTURE.md`，问题见 `ARCHITECTURE_AUDIT.md`。
> 判断一个状态属于谁，只问三个问题：**它的生命周期跟谁走？谁能改它？它坏了谁负责？**

## 1. 四类状态

| 类别 | 生命周期 | 所有者 | 载体 |
|---|---|---|---|
| 业务会话态 | 应用/进程 | 应用级控制器（`PlaybackSession`、`LibraryRepository`） | `StateFlow<ImmutableSnapshot>` |
| 导航态 | 应用（进程内），可序列化恢复 | `NavigationState`（唯一） | 不可变 `State` + `mutableStateOf` 单写者 |
| 页面态 | 页面实体（NavEntry） | 该 Entry 的 `ViewModel` / `SavedStateHandle` | `StateFlow<XxxUiState>` |
| 全局 UI 态 | 应用（仅 UI 存活期） | `AppUiState`（issuer）+ 各 Overlay 控制器 | `mutableStateOf`，仅 owner 可写 |

**硬规则：`mutableStateOf` 只能出现在它的 owner 内部。** 其它模块只能调用 owner 的命令或读快照。

## 2. 现状 → 目标映射

| 状态 | 现在声明位置 | 现在谁写 | 目标所有者 | 目标形态 |
|---|---|---|---|---|
| 当前 Tab | `MainViewModel.kt:1011` `tab` | VM、`openAlbum/openArtist`、LibraryScreen | `NavigationState.topLevelKey` | 不可变 State 字段，经 `Navigator.selectTopLevel()` |
| 详情栈 | `DetailController`（藏在 VM 后） | controller 命令 + VM 忽略返回值 | **`NavigationState.detailStack`（唯一）** | 同 \`Navigator.push/pop\` |
| `openedDetail` | `MainViewModel.kt:1252` | VM 27 处 | **删除** | `NavigationState` 的派生值 |
| `detailByTab` | `MainViewModel.kt:1251` | VM | **删除** | 由 `NavigationState` 派生 |
| `detailBehind` | `:1286` | VM + `AppRoot.kt:4857` | **删除** | `stack.getOrNull(last-1)` |
| `detailStackBelow` | `:1301` | VM + `AppRoot.kt:4651` | **删除** | 转场锚点注册表，不是导航态 |
| `detailPromoteBehind` | `:1303` | VM + `AppRoot.kt:4856` | **删除** | `NavEvent.Pop(promote=true)` 携带 |
| `detailReturnTo` | `:1836` | VM | **删除** | 用栈表达（`popUpTo`/重写栈） |
| `detailSurfaceByTab` | `:1399` | VM + UI | `NavigationState` 的 presentation 派生 | `entry.presentation == Overlay` |
| `flightBusy` | `DetailController.State` + UI `setFlightBusy` | UI 写 | **`TransitionCoordinator`** | `activeFlights: Set<FlightId>` |
| `detailReentryTick` | `:1216` | VM 自增，UI 读 | **`TransitionCoordinator.requests`** | `SharedFlow<FlightRequest>` |
| `playerOpen` | `:1164` | VM + 3 类路径 | `PlayerOverlayState`（AppRoot 级，单 owner） | `sealed OverlayPhase { Closed, Opening, Open, Closing }` |
| `playerCloseRitual` | `:1225` | UI 注册、VM 调用 | **删除** | `PlayerOverlayState.requestClose()` |
| `playerExitRequest` | `:1218` | UI 注册 | **删除** | 同上 |
| `playerCoverHidden/playerFlightFading/artistReturnFlight/playerReturnToExistingDetail` | `:1542-1555` | VM + UI | `TransitionCoordinator` 的 flight 状态 | 按 flightKey 查询 `flight.status` |
| 播放会话 | `PlayerController` 的 `mutableStateOf` | controller 内部 + UI 直读 | `PlaybackSession`（应用级） | `StateFlow<PlaybackSnapshot>` |
| 播放队列 | `PlayerController.manualQueue` 等 | controller | `QueueController`（`PlaybackSession` 子接口） | `StateFlow<QueueSnapshot>` |
| 数据库镜像 | VM 30+ `mutableStateOf` | VM | `*Repository` | `Flow<List<Track>>` → `stateIn` 在消费端 |
| 详情页滚动位置 | `DetailController.Entry.scroll` + `DetailRef.restoreScroll` | UI 写 entry，VM 写 ref 布尔 | **`NavEntry.savedState`** | `rememberSaveable` per entry |
| 歌词/音效/设备 | `PlayerController` / `PlaybackService` | 混写 | `LyricsController` / `AudioSettingsController` / `DeviceRouter` | 各自 `StateFlow` |

## 3. 导航态的形状（目标）

```kotlin
// core/navigation/NavState.kt —— 纯 Kotlin，无 Compose 依赖，可 JVM 单测
@Immutable
data class NavState(
    val topLevelKey: TopLevelKey,                    // Home / Search / Library
    val stacks: Map<TopLevelKey, List<NavEntry>>,     // 每 Tab 独立栈
    val overlay: DetailOverlay?,                     // 详情覆盖层（当前最多一层）
    val presentation: Map<NavInstanceId, Presentation>, // Route / Overlay
) {
    val stack: List<NavEntry> get() = stacks[topLevelKey].orEmpty()
    val current: NavEntry? get() = stack.lastOrNull()
    val previous: NavEntry? get() = stack.getOrNull(stack.lastIndex - 1)
}

@Immutable
data class NavEntry(
    val key: NavKey,                 // 业务身份：ArtistKey(id) / AlbumKey(id)
    val instanceId: NavInstanceId,   // 实例身份：同一实体可有多个实例（由策略决定）
    val presentation: Presentation,
    val savedState: SavedStateRef,   // 滚动/选中项，由 NavEntry 的 SaveableStateHolder 管
)

sealed interface NavEvent {           // 唯一对外的事件流
    data class Push(val key: NavKey, val policy: DuplicatePolicy) : NavEvent
    data class Pop(val promote: Boolean) : NavEvent
    data class SelectTopLevel(val key: TopLevelKey) : NavEvent
    data class CloseOverlay(val dismissPlayer: Boolean) : NavEvent
}
```

写路径只有一条：

```
UI/系统返回 -> Navigator.dispatch(event) -> NavState 新值 -> NavDisplayHost 渲染
                                 \-> TransitionCoordinator.onNavEvent(event)
```

**没有第二个写入口。** 页面 Composable 不允许持有 `phase`、不允许 `Flight.arm(...)`、不允许写 `vm.xxx`。

## 4. 页面态的形状（目标）

每个 NavEntry 一个 `ViewModel`，通过 `viewModel(key = entry.instanceId)` 或 Nav3 的 `rememberViewModelStoreNavEntryDecorator` 绑定到 Entry 生命周期（参考 NIA/nav3-recipes）。页面态包括：滚动位置、展开的菜单、输入框草稿、页内 Tab、筛选项。**不包括**：导航目标、播放状态、数据库列表。

```kotlin
// feature/artist/ArtistViewModel.kt
class ArtistViewModel(
    private val artistId: ArtistId,
    private val repo: ArtistRepository,
    private val player: PlaybackSession,   // 只发命令，不读 Media3
    savedState: SavedStateHandle,
) : ViewModel() {
    val uiState: StateFlow<ArtistUiState> = combine(
        repo.artistFlow(artistId), repo.albumsFlow(artistId), savedState.getStateFlow("tab", 0)
    ) { artist, albums, tab -> ArtistUiState(artist, albums, tab) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArtistUiState.Loading)

    fun onPlayAll() = player.playQueue(uiState.value.tracks, 0)
}
```

## 5. 业务态的形状（目标）

```kotlin
// playback/session/PlaybackSnapshot.kt —— 无 Media3 / 无 Compose / 无 Android 类型
@Immutable
data class PlaybackSnapshot(
    val track: TrackRef?,
    val phase: Phase,                 // Idle / Buffering / Ready / Ended
    val playWhenReady: Boolean,
    val positionMs: Long,
    val durationMs: Long?,
    val queue: QueueSnapshot,
    val repeatMode: RepeatMode,
    val shuffle: Boolean,
    val error: PlaybackError?,
)

interface PlaybackSession {           // 唯一对外接口
    val snapshot: StateFlow<PlaybackSnapshot>
    fun play(tracks: List<TrackRef>, startIndex: Int)
    fun toggle() ; fun seekTo(ms: Long) ; fun next() ; fun previous()
    fun setRepeat(mode: RepeatMode) ; fun setShuffle(on: Boolean)
    fun addToQueueNext(track: TrackRef) ; fun removeFromQueue(id: QueueItemId)
}
```

UI 只读 `snapshot` + 发命令；Android 适配器（`Media3PlaybackSession`）把 `MediaController` 的回调折叠成 snapshot；服务只负责 `MediaSession` 与音频管线。**UI 代码里不允许出现 `MediaController`/`ExoPlayer`/`MediaItem`**（由架构测试 grep 保证）。

## 6. 更新路径规则

1. **单向**：UI → 命令（`Navigator`/`PlaybackSession`/VM intent）→ owner 计算新状态 → 状态流 → 渲染。UI 不得直接改 owner 的字段。
2. **单写者**：每个状态字段只有一个类里的一个函数能写（`private set` + 命令函数），跨模块只能读。
3. **快照不可变**：对外暴露 `StateFlow<Immutable>` 或 `@Immutable data class`；列表用 `ImmutableList`/`List` 的只读视图，禁止把 `MutableState` 传给别的模块。
4. **事件不落状态**：一次性事件（"打开播放器后要滚动到某专辑"）用 `Channel/SharedFlow`，不要塞进布尔旗标再由定时器清理（现状 `albumAfterPlayerExit` + 1500ms 就是反例）。
5. **可序列化**：导航态只允许 `@Serializable` 的 key + 基础类型；`DetailRef` 里的 `flightKey/startRadiusDp/manualCover` 这类**表现参数不得进入导航态**，它们属于 `TransitionSpec`。

## 7. 反例清单（评审时直接拒绝）

| 反例 | 现状例子 | 替代 |
|---|---|---|
| UI 直写业务/导航状态 | `AppRoot.kt:4651/4856/4857` | 发 `NavEvent` |
| 忽略命令返回值后照样改状态 | `MainViewModel.kt:1684-1685` | 命令返回 `Result`，失败不改 |
| 用定时器清旗标 | `AppRoot.kt:222-234` | flight 状态机终态回调 |
| 一个布尔表达三种含义 | `playerCoverHidden` | `OverlayPhase` 枚举 |
| 同一实体用"动画 key"判等 | `DetailController` 用 `flightKey` 去重 | `NavKey` 的业务等值 |
| ViewModel 里 `mutableStateOf` 做动画 | `PlayerController`（Compose 状态在非 UI 层） | `StateFlow<Snapshot>` + UI 层动画 |
| 全局单例时钟 | `FlightClock.kt: object Flight` | 每 flight 一个 `FlightHandle` |
