# 模块边界（目标）

> 目标：**用最少的硬边界换取最大的可维护性**。不是模块越多越好；每条边界必须解决一个真实依赖问题，并能被工具强制。
> 参考：NIA 的 30 模块 / api-impl 分离收益真实，但成本（构建、Gradle 配置、跨模块改动的摩擦）对单人 + AI 协作团队过高。

## 1. 结论先行

| 边界 | 形式 | 何时 |
|---|---|---|
| 导航状态机 | `core/navigation`（纯 Kotlin，Gradle 模块） | 阶段 1 |
| 播放会话契约 | `core/playback-api`（纯 Kotlin，Gradle 模块） | 阶段 2 |
| 数据模型 | `core/model`（纯 Kotlin，Gradle 模块） | 阶段 2 |
| 设计系统 | `core/designsystem`（Compose，Gradle 模块） | 阶段 4（可选） |
| 其余（data/ui/ai/karaoke/…） | **package 级**，先用 lint 规则约束 | 阶段 0 起 |
| 每个 feature 的 api/impl 双模块 | **暂不采用** | 见 §5 |

理由：本方案共 4 个纯 Kotlin 模块（`core:model`/`core:navigation`/`core:playback-api` 阶段 1–2，`core:transition` 随阶段 4）；它们都是"纯 Kotlin、零 Android 依赖、可 JVM 单测"，抽出即可获得编译期依赖方向保障与测试加速；而 data/UI 层的拆分目前只会增加搬运成本（`MainViewModel` 10731 行要拆，但是**拆成什么**比**拆成几个 Gradle 模块**重要得多）。

## 2. 目标目录

```
pickupmusic/
├─ app/                                  # 唯一 Android 应用模块（含 Activity、DI 装配、资源）
│  └─ src/main/java/com/shiyin/music/
│     ├─ AppRoot.kt                      # 仅组装：NavHost + OverlayHost + PlayerOverlay + BackDispatcher
│     ├─ di/                             # 手写 DI（现有风格，不引入 Hilt 除非收益明确）
│     ├─ feature/
│     │  ├─ home/       { HomeScreen.kt, HomeViewModel.kt, HomeUiState.kt }
│     │  ├─ search/     { ... }
│     │  ├─ library/    { LibraryScreen.kt, LibraryViewModel.kt, ArtistPage.kt, AlbumPage.kt }
│     │  ├─ player/     { PlayerScreen.kt, MiniPlayer.kt, PlayerViewModel.kt, PlayerUiState.kt }
│     │  ├─ lyrics/     { LyricsScreen.kt, LyricsViewModel.kt }
│     │  ├─ agent/      { AgentScreen.kt, AgentViewModel.kt }
│     │  └─ settings/   { SettingsScreens.kt 拆分后的各页 }
│     ├─ data/
│     │  ├─ repository/  { TrackRepository, AlbumRepository, ArtistRepository,
│     │  │                 PlaylistRepository, LyricsRepository, SettingsRepository, AiRepository }
│     │  ├─ db/          # 现有 AppDatabase/DAO（保留）
│     │  ├─ scanner/     # MediaScanner（保留）
│     │  ├─ image/ lyrics/ karaoke/ ai/ backup/ stats/ ...（现有包保留）
│     │  └─ mapper/      # Entity <-> core/model 转换（新增）
│     └─ ui/
│        ├─ components/  # 通用组件（现有 Components.kt 拆分）
│        ├─ theme/ icons/（保留）
│        └─ transition/  # 只放 Compose layer 实现，geometry 在 core:transition
├─ core/
│  ├─ model/            # 纯 Kotlin：Track/Album/Artist/Playlist/QueueItem（无 Room/无 Compose）
│  ├─ navigation/       # NavKey/NavState/Navigator/NavEffect/BackDispatcher
│  ├─ playback-api/     # PlaybackSession/PlaybackSnapshot/QueueSnapshot/QueuePolicy
│  └─ transition/       # TransitionCoordinator/FlightHandle/geometry（纯函数）
└─ build-logic/         # convention plugins（阶段 4 起，用于强制依赖规则）
```

## 3. 依赖方向（唯一合法方向，箭头 = 依赖）

```
app ──► core:playback-api ──► core:model
 │            ▲
 │            │ (实现)
 │      app/data/service (Media3 适配)
 ├────► core:navigation ──► core:model
 ├────► core:transition ──► core:model
 └────► core:designsystem ──► core:model

禁止：
core:* ──► app（任何形式）
core:model ──► 任何其它模块
core:navigation ──► core:playback-api（导航不认识播放器）
feature/* ──► 另一个 feature/*（跨 feature 只能经 repository 或导航事件）
app/data/* ──► app/feature/*（数据层不得引用 UI）
```

## 4. 模块内部分层与可见性

每个 feature 包内：

```kotlin
// HomeScreen.kt —— 只读 UiState，只发 intent
@Composable fun HomeScreen(state: HomeUiState, onOpenAlbum: (AlbumKey) -> Unit)

// HomeViewModel.kt —— 持有 UiState，调 repository，不碰 NavController / 不碰 PlayerController 内部
class HomeViewModel(private val repo: AlbumRepository) : ViewModel() {
    val state: StateFlow<HomeUiState>
    fun refresh()
}
```

- `internal` 修饰符用于"package 内可见"的辅助类（Kotlin 的 `internal` 是模块级，因此**这正是需要 Gradle 模块的地方**：`core:navigation` 的 `NavState` 只暴露只读视图，写入只能经 `Navigator`）。
- 跨 feature 通信只允许：①导航事件；②共享 repository 的 StateFlow；③`AppIntents`。**禁止**直接读另一个 feature 的 ViewModel。

## 5. 为什么暂不采用 NIA 式 feature api/impl

| 维度 | NIA | 拾音 |
|---|---|---|
| 团队 | Google 示例，多模块并行编译收益大 | 单人 + AI Agent，构建时间不是瓶颈 |
| feature 数量 | 6+ 且需被 app 与 catalog 同时复用 | 7 个，只被 `:app` 使用 |
| 动画耦合 | 官方 shared element，声明式 | 手驱封面飞行，跨 feature 的 layer 必须共享锚点，api/impl 会切断 |
| AI 协作 | 模块边界已由 lint 强制 | 先靠"文档 + import 规则 + code review 清单"约束，等稳定后再升级 |

结论：**先 package 级边界 + 4 个 core 纯模块（阶段 1–2 先落 3 个）**；当出现"两个 feature 争抢同一状态"或"编译时间 > 3 分钟"时，再升级为 api/impl。

## 6. 边界如何被强制（而不是靠自觉）

1. **纯模块无 Android 依赖**：`core:*` 的 `build.gradle.kts` 只 `kotlin("jvm")`，误引 Android 会编译失败——最硬的约束。
2. **import 规则**（阶段 4 加 `build-logic` 或 detekt 自定义规则）：
   - `app/feature/**` 禁止 import `androidx.media3.*`；
   - `app/data/**` 禁止 import `androidx.compose.*`；
   - `app/**` 禁止 import `com.shiyin.music.core.navigation.internal.*`。
3. **公开 API 检查**：`core:navigation` 只导出 `Navigator/NavState(只读)/NavKey/NavEvent/NavEffect`；`NavState.stacks` 用 `ImmutableList` 暴露。
4. **测试门槛**：改 `core:navigation` 必须过 `NavigatorTest`；改 `core:playback-api` 必须过 `QueuePolicyTest`；改 `core:transition` 必须过 geometry 测试。

## 7. 新增功能的固定接入表

| 新功能 | 放哪 | 允许改 | 禁止改 |
|---|---|---|---|
| 新页面（如"年度报告"） | `feature/report/` + `ReportKey` | `core:navigation` 加 key；`NavHost` 注册 entry | 改 `AppRoot` 的其它逻辑、改播放器 |
| 详情页新类型 | `feature/library/` + `XxxKey` | `PresentationPolicy`、`NavHost` | 复制一套 overlay 逻辑 |
| 播放器新能力（歌词/EQ） | `feature/player/` 或 `feature/lyrics/` | `PlaybackSession` 接口 + 实现 | 在 `PlayerController` 加 `mutableStateOf` |
| 数据源（新 API） | `data/repository/` | 新 repository + `core:model` | 在 `MainViewModel` 加字段 |
| 转场 | `core:transition/geometry` + `ui/transition/layers` | 注册 `FlightKind` | 改 `Navigator` 或其它 layer |
| AI 工具 | `data/ai/tools` | 注册工具 + schema | 直接改 UI 状态 |

## 8. 迁移顺序提示

包级拆分（阶段 0–1）可以先做：`feature/*` 建包并把现有 screen 文件移入（**纯移动，不改逻辑**，且必须独立 commit 以便回滚）。Gradle 模块化（阶段 2）只抽 `core:model`/`core:navigation`/`core:playback-api` 三个纯模块，`core:transition` 在阶段 4 随几何外提再抽。真正的边界收益来自 `core:navigation` 与 `core:playback-api`，其余目录结构是"可读性"而非"约束"。
