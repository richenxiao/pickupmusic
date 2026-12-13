# 渐进式迁移路线

> 原则：**先修稳定性（状态错乱/返回异常），再拆分（可扩展性）**；每阶段独立可合并、可回滚、有测试门槛。
> 依据：`ARCHITECTURE_AUDIT.md` 的 F1–F11；目标见 `TARGET_ARCHITECTURE.md`。
> 约束：不改 `PlayerScreen` 封面渲染、不改 `PaletteExtractor`；不 push/不打 tag；每阶段独立 commit/PR（`CLAUDE.md` 分支规范）。

## 总览

| 阶段 | 主题 | 解决 | 风险 | 可独立合并 |
|---|---|---|---|---|
| 0 | 护栏与证据（无行为变化） | 为后续提供红/绿基线 | 极低 | ✅ |
| 1 | 导航协议修复（P0） | F1/F2/F3 | 中 | ✅ |
| 2 | 导航单一真相（删三份状态） | F1/F4/F11（结构） | 高 | ✅（分 3 小步） |
| 3 | 播放器会话/显示解耦 | F6/F10 | 中 | ✅ |
| 4 | 转场协调层（每 flight 时钟 + 纯几何） | F4/F5 | 高（视觉回归） | ✅（按入口分批） |
| 5 | 页面系统统一 + 多 Tab 历史 | F7/F11 | 高 | ✅（开关控制） |
| 6 | 数据 Repository + 可选模块化 | F8/F9 | 中 | ✅（按 feature） |

---

## 阶段 0：护栏与证据（1 周，不改行为）

**目标**：让"改坏了"能被自动发现；建立后续每阶段的红/绿基线。

**涉及**
- 新增 `core/navigation/`（空壳 + `NavKey/NavState/Navigator` 纯 Kotlin 骨架，暂不接线）。
- 新增 `app/src/test/.../navigation/ScenarioATest.kt`…`G`（先只测 `Navigator` 纯函数，锁定"期望行为"而非现状）。
- 新增 `docs/architecture/` 本套文档 + `AI_DEVELOPMENT_RULES.md`。
- 新增架构测试（依赖方向/禁止直写/文件预算，见 `AI_DEVELOPMENT_RULES.md` §8）。

**当前问题**：现有 `DetailControllerCharacterizationTest` 锁定的是**现状行为**（含 `maxOccurrences=2`），不能作为目标规格。

**预期改变**：不改变 App 行为；新增测试可能"红"（规格 vs 现状），用 `@Ignore`/独立 source set 标注，避免 CI 挂。

**影响功能**：无。

**必须通过**：`./gradlew :app:testDebugUnitTest`；`./gradlew :app:assembleDebug`。

**回滚**：删除新增文件即可（不改生产代码）。

---

## 阶段 1：导航协议修复（P0，1–2 周）

**目标**：消除"静默拒绝后照样改状态"和"返回被吞"，不改变架构形态。

**涉及文件/函数**
- `MainViewModel.kt:1583-1689` `openDetailInternal`
- `MainViewModel.kt:1946-1995` `requestCloseDetail`
- `MainViewModel.kt:10469-10485` `promoteBehind`
- `ui/AppRoot.kt:1178-1265` `RootBackHandler`
- 测试：`ui/detail/state/DetailControllerCharacterizationTest.kt`、`androidTest/nav/PlayerDetailNavRegressionTest.kt`

**当前问题**：F1（`open` 返回值丢弃 + `openedDetail` 无条件写）、F2（返回非原子）、F3（busy 吞返回）。

**预期改变**
1. `openDetailInternal`：`if (!detailNav.open(ref, originKey)) { traceNav("openRejected"); return }`；`openedDetail = ref` 只在成功后执行（或改为 `detailByTab` 由 controller 派生）。
2. `requestCloseDetail`：一次性完成"弹栈 + 计算 below + 置 promote 标志"，`closeTop()` 返回 false 时立即 return；`promoteBehind` 去掉 `detailBusy` 早退（改为由调用方保证，或返回 `Result`）。
3. `RootBackHandler`：`vm.detailBusy -> Unit` 改为 `Deferred`（记录 pendingBack，Idle 后执行一次）或直接 `requestCloseDetail()` 让转场层反向。

**影响功能**：详情打开/返回、播放页→详情、快速连点。

**必须通过**
- 新增场景 A–G 用例（阶段 0 的规格）：连续 `open` 被拒后 `openedDetail` 不变；连续两次返回只弹一层；busy 期间返回最终生效一次。
- 现有 `DetailControllerCharacterizationTest`（19 条）全绿。
- `PlayerDetailNavRegressionTest`（androidTest）全绿。
- `assembleDebug`。

**独立合并**：是。**回滚**：revert 该 PR（3 个文件 + 测试），无数据结构变更。

---

## 阶段 2：导航单一真相（2–3 周，分 3 步）

**目标**：删除 `detailByTab` 与四个单槽，`DetailController` 成为唯一栈；UI 相位从状态派生。解决 F1/F4，并为 F11 铺路。

**步骤**
- 2a：`openedDetail` 改为 `detailNavState.value?.opened` 派生；`detailByTab` 删除，`detailFor(tab)` 读 `DetailController.state.stacks[tab]?.lastOrNull()`。
- 2b：`detailBehind/detailReturnTo/detailStackBelow/detailPromoteBehind` 删除；`AppRoot.kt:4498/4580/4651/4854-4866` 改读 `NavState` 的派生值；`detailPromoteBehind` 改由 `NavEffect.Pop(promote=true)` 表达。
- 2c：`DetailOverlayHost` 的 `shown/phase/promotedRef` 改为 `remember(open?.instanceId)` + 从 `DetailController.State.transition` 派生的只读视图；删除组合期写相位（`4180-4227/4516-4576`），改由 `TransitionCoordinator` 的 effect 驱动（先保留当前动画实现，只换触发源）。

**涉及**：`MainViewModel.kt` 详情段（约 1240-1700、1940-2030、10460-10490）、`ui/AppRoot.kt` 4042-4900、`ui/DetailTransition.kt`。

**当前问题**：三份真相、UI 直写、相位在 UI。

**预期改变**：所有读取同一栈；UI 不再有导航写权限；`detailInstantCloseTabs` 等补丁逐个删除。

**影响功能**：所有详情入口、切换 Tab、播放页互切。

**必须通过**：阶段 1 的全部 + 12 入口矩阵（进入/退出/提升）+ 多 Tab 用例（切走再回来行为与开关一致）。

**独立合并**：是（2a/2b/2c 各自 PR）。**回滚**：按步骤 revert；2a 可单独回滚。

---

## 阶段 3：播放器会话与显示解耦（2 周）

**目标**：F6/F10——会话一个快照、显示一个状态机。

**涉及**
- 新增 `playback/session/PlaybackSession.kt`、`PlaybackSnapshot.kt`、`Media3PlaybackSession.kt`（包装现有 `PlayerController` 逻辑，不重写音频管线）。
- 新增 `playback/ui/PlayerOverlayState.kt`；替换 `MainViewModel.playerOpen/playerExitRequest/playerCloseRitual` 与 11 处直写。
- `ui/PlayerMiniTransition.kt:490-604`、`ui/AppRoot.kt:542-550`、`MainViewModel.kt:1164/1218/1225/1233/1542-1555`。

**当前问题**：3 条关闭路径、旗标组合、1500ms 兜底。

**预期改变**：`requestOpen/requestClose` 幂等；`Closing` 由 settle 回调结束；`albumAfterPlayerExit/playerReturnToExistingDetail/artistReturnFlight` 由 `AppIntentHandler` 串行替代。

**影响功能**：播放页打开/关闭、迷你条、播放页→专辑/歌手、切歌。

**必须通过**：`PlayerOverlayStateTest`（open/close/连续开关/Closing 中关闭）、`PlayerUiStateTest` 投影、`PlayerDetailNavRegressionTest`、播放入口矩阵。

**独立合并**：是。**回滚**：保留旧字段一个版本（双写）再切读，出问题切回读旧字段。

---

## 阶段 4：转场协调层（3 周，按入口分批）

**目标**：F4/F5——每 flight 一个时钟、几何纯函数、导航与动画解耦；**视觉不变**。

**涉及**
- `ui/FlightClock.kt` → `core/transition/FlightHandle.kt`（`object Flight` 删除；`ClockSpec` 按 handle）。
- `ui/DetailTransition.kt` → `TransitionSpec` + `AnchorKey`/`AnchorRegistry`。
- 新 `core/transition/geometry/`：`CoverFlightGeometry`、`TextFlyerGeometry`、`PlayerMorphGeometry`（从 `PlayerMiniTransition.kt` 抽）。
- `ui/AppRoot.kt:4042-6367` 拆成 `OverlayHost` + `CoverFlightLayer` + `TextFlyerLayer` + `PageFadeLayer`。

**当前问题**：全局单时钟、2326 行宿主、几何不可测。

**预期改变**：同 kind 转场复用 handle（中途反向）；异 kind 并行；几何可单测；新增转场只加 layer。

**影响功能**：全部 12 入口的进入/退出/中断；播放页 morph。

**必须通过**：geometry 单测（端点/NaN/阶段阈值，对齐 hdemirbass 的测试）、`DetailNavCharacterizationTest` 全绿、12 入口矩阵（按项目动画纪律记录 p(t) 与帧数）。

**独立合并**：按入口分批（列表入口 → 压栈入口 → 播放页入口），每批独立 PR。**回滚**：保留旧 `FlightClock` 一个版本，开关切换。

---

## 阶段 5：页面系统统一 + 多 Tab 历史（2 周）

**目标**：F7/F11——详情=栈条目（`Presentation{Route,Overlay}`），音乐库页内下钻并入同一栈；`retainTabStacks` 打开。

**涉及**
- `ui/screens/LibraryScreen.kt:356-368`（`subKey/AnimatedContent`）、`:2966-2970`（双返回分支）、`MainViewModel.openAlbum/openArtist/openPlaylist`（`:10282-10312`）、`restoreTabIfDrillFullyClosed`（`:10320`）。
- `MainViewModel.discardOtherDetails`（`:1265-1279`）改为开关控制。
- `ui/AppRoot.kt:494-506/510-534` 渲染改为 `NavHost` 按 `Presentation` 选择宿主。

**当前问题**：两套页面系统、双返回逻辑、切 Tab 丢历史。

**预期改变**：一套栈、一个返回；切 Tab 回原详情（可用 `AppConfig.retainTabStacks` 灰度）。

**影响功能**：音乐库下钻、所有详情入口、多 Tab。

**必须通过**：12 入口矩阵 + 多 Tab 用例 + `SmokeTest` 系列；用户验收（转场/返回手感）。

**独立合并**：是（开关默认关）。**回滚**：开关关闭即回现状；代码保留两版直到验收。

---

## 阶段 6：数据 Repository 与可选模块化（持续）

**目标**：F8/F9——数据边界；按需拆 Gradle 模块。

**步骤**
- 6a：逐 feature 引入 repository（`TrackRepository/AlbumRepository/ArtistRepository/PlaylistRepository/LyricsRepository/SettingsRepository`），VM 从 repository 取 Flow，删除对应 `MainViewModel` 表镜像字段与直接 DAO 调用。
- 6b：抽 `core:model`/`core:playback-api`/`core:navigation` 为 Gradle 模块（纯 Kotlin），加 convention 依赖规则。
- 6c（可选）：抽 `core:designsystem`；评估是否值得 feature api/impl（见 `MODULE_BOUNDARIES.md` §5）。

**当前问题**：0 Repository、VM 直连 DB、单模块。

**预期改变**：数据读写收敛；`MainViewModel` 降到 < 3000 行；核心可 JVM 测。

**影响功能**：所有读库页面；不改播放管线与动画。

**必须通过**：对应 repository 单测、`BackupArchiveTest` 等 db 测试、全量 `testDebugUnitTest`、入口矩阵（回归）。

**独立合并**：按 feature 分批。**回滚**：repository 是新增层，旧路径保留一版，出问题切回。

---

## 风险与回滚策略总表

| 风险 | 阶段 | 缓解 |
|---|---|---|
| 转场视觉回归 | 2/4 | 12 入口矩阵 + 现有动画套件；每批小 PR；保留旧实现开关 |
| 播放页/详情互切异常 | 1/3 | `PlayerDetailNavRegressionTest` + 场景 A/E 用例 |
| 多 Tab 行为变化 | 2/5 | `retainTabStacks` 灰度；先关后开 |
| 数据迁移错误 | 6 | repository 只读先行；写路径逐步替换；备份测试 |
| 与其他 Agent 冲突 | 全部 | 每阶段独立分支/PR；开工前 `git status`；不碰他人未提交文件 |

## 完成定义（每阶段）

1. 目标测试全绿（列出命令与数量）；
2. 无新增 `mutableStateOf` 到 `AppRoot/MainViewModel`（架构测试守住）；
3. 受影响入口矩阵有记录（p(t)/帧数/绿红）；
4. 文档更新（`CURRENT_ARCHITECTURE` 的状态表、对应设计分册）；
5. 回滚说明写进 PR。
