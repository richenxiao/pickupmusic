# 播放器系统设计（目标）

> 目标：**会话与 UI 解耦、状态只读快照、命令单一入口、显示状态独立状态机**。
> 现状见 `CURRENT_ARCHITECTURE.md` §4，问题见 `ARCHITECTURE_AUDIT.md` F6。

## 1. 分层

```
playback/
  session/            ← 纯 Kotlin（无 Media3、无 Compose、无 Android）
    PlaybackSession.kt      接口：snapshot + 命令
    PlaybackSnapshot.kt     不可变快照
    QueueSnapshot.kt        队列快照（items + currentIndex + origin）
    QueuePolicy.kt          下一首/上一首/洗牌/移动（纯函数，已有 ShuffleOrder 可迁入）
  service/            ← Android + Media3
    PlaybackService.kt      MediaSessionService（保持薄）
    Media3PlaybackSession.kt  MediaController ↔ PlaybackSession 适配器
    SplitSeekHandler.kt     拆分音轨段内跳转（现 onPlayerCommandRequest 逻辑）
  ui/                 ← Compose
    PlayerOverlayState.kt   显示状态机（Closed/Opening/Open/Closing）
    PlayerUiState.kt        快照 → UI 投影（进度、标题、按钮可用性）
    PlayerScreen.kt / MiniPlayer.kt / PlayerMorphLayer.kt
```

依赖方向：`ui → session ← service`；`session` 不依赖任何一侧；`service` 依赖 Media3 与 Room，但**不依赖 ui**。

## 2. 会话状态：一个快照，多个消费者

```kotlin
@Immutable
data class PlaybackSnapshot(
    val track: TrackRef?,
    val phase: Phase,                 // Idle/Buffering/Ready/Ended
    val playWhenReady: Boolean,
    val positionMs: Long,             // 由唯一的 ticker 推进
    val durationMs: Long?,
    val queue: QueueSnapshot,
    val repeatMode: RepeatMode,
    val shuffle: Boolean,
    val speed: Float,
    val error: PlaybackError?,
)

interface PlaybackSession {
    val snapshot: StateFlow<PlaybackSnapshot>
    val commands: PlaybackCommands        // 或直接方法
    fun playQueue(tracks: List<TrackRef>, startIndex: Int)
    fun toggle() ; fun seekTo(positionMs: Long)
    fun next() ; fun previous()
    fun setRepeat(mode: RepeatMode) ; fun setShuffle(enabled: Boolean)
    fun addNext(track: TrackRef) ; fun removeFromQueue(itemId: QueueItemId)
    fun moveInQueue(from: Int, to: Int)
}
```

- **进度 ticker 只有一个**，在 `Media3PlaybackSession`（对齐 PixelPlayerOSS 的 `PlaybackStateHolder` 分档 tick：播放页 250ms、迷你条 1000ms、后台 1000ms）。UI 不得各自 `LaunchedEffect` 轮询 `positionMs`。
- 收藏/音效/设备路由这类"旁路"命令也走 session（`setFavorite`、`setEqualizer`、`routeToDevice`），不允许 UI 直接发 `SessionCommand`。
- `SplitCarry`/`KeyShift`/`KeyStallWatch`/`PlaySessionTracker` 保留原实现，作为 session 内部协作对象。

## 3. 服务职责（保持现状的薄壳）

| 归服务 | 不归服务 |
|---|---|
| ExoPlayer 生命周期、音频焦点、耳机拔出、WakeMode | 歌词、封面取色、队列 UI |
| `MediaSession`、系统媒体通知/锁屏、媒体按键 | 页面导航、播放页开关 |
| 自定义命令的**执行**（收藏写库、EQ、设备路由） | 决定"什么时候显示播放页" |
| `onTaskRemoved`/前台服务策略 | 资料库扫描、AI 工具 |

现状 `PlaybackService.kt`（520 行）基本符合；唯一越界是 `onCustomCommand` 里**直接写 Room**（`playlist_track` p3）。目标：服务只发 `PlaybackEffect.FavoriteToggled(trackId)`，由 `FavoriteRepository` 落库，保证"同一写路径"。这条可独立成一个小 PR（阶段 3 的可选项）。

## 4. 播放页显示状态：独立状态机

现状 `playerOpen` 在 `MainViewModel.kt:1164`，有 3 条关闭路径（审计 F6）。目标：

```kotlin
// playback/ui/PlayerOverlayState.kt —— AppRoot 级单例，唯一 owner
class PlayerOverlayState(private val transitions: TransitionCoordinator) {
    var phase by mutableStateOf<Phase>(Phase.Closed); private set
    sealed interface Phase { object Closed; object Opening; object Open; data class Closing(val reason: CloseReason) }

    fun requestOpen(anchor: AnchorKey) { if (phase is Closed) { phase = Opening; transitions.launch(PlayerFlight.Open(anchor)) } }
    fun requestClose(reason: CloseReason = UserBack): Boolean   // 幂等：Closing/Closed 时返回 false
    suspend fun closeAndAwait()                                  // 供 AppIntentHandler 串行化
    fun onFlightSettled(id: FlightId)                            // 唯一能写 Open/Closed 的地方
}
```

规则：
- **只允许 `requestOpen/requestClose/onFlightSettled` 改 `phase`**；删除 `playerCloseRitual`、`playerExitRequest`、以及 11 处直接 `playerOpen=false`（清单见 CURRENT_ARCHITECTURE §4）。
- `Closing` 必须由转场结束回调驱动，不用 `delay(1500)`（替代 `AppRoot.kt:222-234`）。
- 关闭原因显式化：`UserBack`/`NavigateAway`/`TrackUnavailable`/`AppBackground`，UI 行为（是否播退出动画）由 reason 决定，不再看旗标组合。

## 5. 四个 UI 入口共享同一份状态

| 入口 | 现在 | 目标 |
|---|---|---|
| `PlayerScreen` | 直接读 `vm.player.*`（780 行单函数） | 读 `PlayerUiState`（由 `snapshot` map 出），只发出命令 |
| `MiniPlayer`（`AppRoot.kt:1292`） | 读 `vm.player.*` + `vm.playerCoverHidden` | 读同一 `PlayerUiState` + `PlayerOverlayState.phase` |
| 播放页 morph 层（`PlayerMiniTransitionOverlay`） | 读 `vm.player*` 旗标 + 全局 `Flight` | 只读 `PlayerOverlayState` + 自己的 `FlightHandle` |
| 通知/锁屏/widget | 服务内 `MediaSession` | 不变（系统侧） |

`PlayerUiState` 是**投影**，不是第二份真相：

```kotlin
@Immutable data class PlayerUiState(
    val title: String, val artist: String, val artwork: String?,
    val isPlaying: Boolean, val positionMs: Long, val durationMs: Long?,
    val canNext: Boolean, val canPrev: Boolean,
    val repeat: RepeatMode, val shuffle: Boolean,
)
fun PlaybackSnapshot.toUiState(): PlayerUiState = ...
```

## 6. 新功能如何接入

| 新功能 | 接入点 | 不允许 |
|---|---|---|
| 歌词（滚动/逐字/翻译） | 新建 `LyricsController`（`StateFlow<LyricsState>`），订阅 `snapshot.track`；UI 只读 | 在 `PlayerScreen` 里再起 `LaunchedEffect` 拉歌词；往 `PlayerController` 塞字段 |
| 播放列表编辑 | `QueueController` 命令（move/remove/addNext）+ `QueueSheet` 只读 `queue` | UI 直接改 `manualQueue` |
| 音效/EQ | `AudioSettingsController` → session 命令 → service | UI 直接发 `SessionCommand` |
| 设备切换 | `DeviceRouter`（已有 `playback/DeviceRouter.kt` 353 行）+ session 命令 | 在页面里拿 `MediaController` |
| 播放速度/升降调 | session 命令（现有 `SpeedMath.kt`/`KeyShift.kt` 纯逻辑） | 在 `PlayerController` 加新 `mutableStateOf` |

## 7. 测试门槛

| 层 | 测试 |
|---|---|
| `QueuePolicy`/`ShuffleOrder` | 纯 JVM（已有测试，迁移保留） |
| `Media3PlaybackSession` | 用 fake `Player` 接口测"回调 → snapshot"折叠（新增） |
| `PlayerOverlayState` | 纯 JVM 状态机测试：open/close 幂等、Closing 中再 close、连续 open-close-open |
| `PlayerUiState` 投影 | 纯 JVM：暂停/缓冲/无队列/错误态的字段映射 |
| UI | 现有 androidTest 探针迁移为"入口矩阵"（播放页/迷你条/通知三入口状态一致） |

## 8. 明确不改

- `PlayerScreen.kt` 的封面渲染代码、`PaletteExtractor.kt` 的取色评分逻辑（项目约定不可触碰区），本次只改它们**读状态的入口**，不改渲染实现。
