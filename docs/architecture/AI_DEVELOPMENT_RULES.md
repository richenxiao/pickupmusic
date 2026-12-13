# AI Agent 开发规范（拾音）

> 适用对象：Claude Code、DeepSeek Harness 等在本仓库工作的 Agent。
> 目标：让"改一个功能不影响其它功能"成为**可检查的规则**，而不是口头约定。
> 与 `CLAUDE.md` 的关系：本文件补充架构边界；`CLAUDE.md` 的分支/提交/动画红线继续有效，冲突时以用户当次指令为准。

## 1. 开工前必读（按顺序，最多 10 分钟）

1. `docs/architecture/CURRENT_ARCHITECTURE.md`（知道状态在哪）
2. `docs/architecture/STATE_OWNERSHIP.md`（知道该谁写）
3. 与任务相关的分册：导航 → `NAVIGATION_DESIGN.md`；播放器 → `PLAYER_ARCHITECTURE.md`；转场 → `TRANSITION_DESIGN.md`；数据/模块 → `MODULE_BOUNDARIES.md`
4. `git status` + `git log --oneline -5`：确认分支、HEAD、**其他 Agent 的未提交改动**
5. 任务涉及的现有测试文件（见 §6）

**禁止**：只读 README/目录结构就下结论；凭文件名推断职责；把"推测"写进报告而不标注。

## 2. 任务 → 允许修改的文件（边界表）

| 任务类型 | 允许改 | 禁止改 |
|---|---|---|
| 页面 UI/交互（不改导航语义） | `feature/<name>/*` 的 Screen/UiState、`ui/components/*` | `Navigator`、`PlaybackSession`、`TransitionCoordinator`、其它 feature |
| 新增页面 | `core/navigation/NavKey.kt`（只加 key）、`NavHost` 注册、`feature/<new>/` | 复制一套覆盖层/返回逻辑；改 `AppRoot` 其它分支 |
| 新增详情类型 | 同上 + `PresentationPolicy` | 新开第二套"页内下钻" |
| 播放器能力（歌词/EQ/设备） | `feature/player|lyrics/`、`playback/session` 的**命令接口** | UI 直接 `MediaController`/`ExoPlayer`；往 `PlayerController` 加 `mutableStateOf` |
| 播放状态字段 | `PlaybackSnapshot` + 适配器折叠 + 投影 | 让 UI 读 `PlayerController` 内部字段 |
| 导航行为 | `core/navigation/*` + 场景测试 | 在 `MainViewModel` 里加新单槽字段/新 busy 旗标 |
| 转场视觉 | `core/transition/geometry/*` + `ui/transition/layers/*` + 注册 `FlightKind` | 改 `Navigator`；在页面里 `Flight.arm`；动其它 layer |
| 数据源/表 | `data/repository/*` + `data/db/*` + mapper | 在 `MainViewModel` 加表镜像字段；UI 直接查 DAO |
| AI 工具 | `data/ai/tools|`skills` | 直接改导航/播放器 UI 状态 |
| 修复动画缺陷 | 对应 `layers`/`geometry` + 测试 | 改 `PlayerScreen` 封面渲染、`PaletteExtractor` 评分 |

**跨边界改动**：必须先在 `docs/architecture/` 写"变更提案"（问题、方案、影响、回滚），再实施。

## 3. 状态所有权速查（违反即拒）

| 状态 | 唯一 owner | 允许的写入口 |
|---|---|---|
| 页面栈/当前页/实例 | `Navigator` | `dispatch(NavEvent)` |
| 播放会话 | `PlaybackSession` | 接口命令 |
| 播放页显示 | `PlayerOverlayState` | `requestOpen/requestClose/onFlightSettled` |
| 转场进度/锚点 | `TransitionCoordinator` | `start/cancel/reverse`、`AnchorRegistry.register` |
| 页面滚动/筛选/草稿 | Entry 的 ViewModel/SaveableState | 页面自身 |
| 数据库读模型 | `Repository` 的 Flow | 只读；写经 repository 命令 |

**禁止**（来自现状反例）：

- 在 `AppRoot`/`MainViewModel` 新增 `mutableStateOf`（现状 53/249 已经是债，不能加）。
- UI 直写业务状态（反例 `AppRoot.kt:4651/4856/4857`）。
- 忽略命令返回值后照样改状态（反例 `MainViewModel.kt:1684-1685`）。
- 用 `delay(...)`/`1500ms` 清旗标（反例 `AppRoot.kt:222-234`）。
- 在 ViewModel 里做 Compose 动画（反例 `PlayerController` 的 `mutableStateOf`）。
- 用 `flightKey` 当业务身份/去重键（反例 `DetailController.kt` 用 `occurrences`）。
- 新增"全局布尔/一次性旗标"表达页面关系（反例 `albumAfterPlayerExit`、`artistReturnFlight`）。

## 4. 需要先读再改的"高危文件"

| 文件 | 为什么 |
|---|---|
| `app/src/main/java/com/shiyin/music/MainViewModel.kt` | 10731 行、249 state；只允许"搬出"不允许"加字段" |
| `ui/AppRoot.kt`（尤其 4042-6367） | 2326 行宿主；改一处需跑入口矩阵 |
| `ui/FlightClock.kt` | 全局时钟；改它会影响所有转场 |
| `playback/PlayerController.kt` | 播放/队列/睡眠定时器/升降调全在一起 |
| `ui/PlayerMiniTransition.kt` | 播放页 morph + 手势 + 关闭仪式 |
| `ui/screens/LibraryScreen.kt` | 同时承载页内下钻与覆盖层占位（阶段 5 前别改） |

## 5. 修改核心系统的测试门槛

| 改动 | 必须通过（命令以仓库为准） |
|---|---|
| 任何生产代码 | `./gradlew :app:assembleDebug`（合并前） |
| `core/navigation`/导航协议 | `./gradlew :app:testDebugUnitTest --tests '*Navigator*' --tests '*DetailControllerCharacterization*'` + 场景 A–G 用例（阶段 0 新建） |
| 播放器会话/显示状态 | `PlayerOverlayState` 状态机单测 + `PlayerDetailNavRegressionTest`（androidTest）+ 播放入口矩阵 |
| 转场 | `geometry` 单测 + 12 入口矩阵（`docs/architecture/entry-audit.md`）+ 现有 `DetailNavCharacterizationTest` 全绿 |
| 数据层 | 对应 repository 单测 + `BackupArchiveTest` 等既有 db 测试 |
| 仅文案/样式 | 编译 + 相关截图/语义测试 |

**红灯先行**：修缺陷必须先写会变红的测试（或探针），记录红的结果与命令；改绿后重跑全部相关入口。不允许"看代码觉得对"就报完成。

## 6. 报告格式（Agent 交付时必须包含）

1. **结论**：改了什么、没改什么、影响面。
2. **证据**：每个结论附 `文件:行号`（或 `类名.函数名`）+ 关键代码片段；测试附命令与结果（绿/红、数量）。
3. **未验证**：明确列出"未真机/未跑到的入口/其他 Agent 可能改动"。
4. **回滚**：本次改动如何回滚（commit/revert 范围）。
5. **架构影响**：是否触碰六个 owner 的边界；若是，引用本文件与对应分册。

禁止：把"设计如此/代码里已处理"当证据；把未跑过的测试写成"应该通过"；用"重构了/更清晰"替代可验证结论。

## 7. 提交纪律

- 一次 commit 只做一件语义内聚的事；结构移动（package/Gradle）与逻辑修改分开 commit，便于回滚。
- 不 `git push`、不打 tag、不 `git reset --hard`、不覆盖其他 Agent 的未提交改动（`CLAUDE.md` + 本任务约束）。
- 改动核心系统时在 commit body 写：问题编号（F1/F5...）、验证命令、影响入口。
- 不提交 `tmp-*`/`build/`/`*.log` 等临时产物（已在 `.gitignore` 的除外）。

## 8. 要新增的"架构测试"（阶段 0 落地）

用纯 JVM + 源码扫描（不引入新框架），把规则变成 CI 红灯：

1. **依赖方向**：grep `app/src/main/java/**/feature/**` 是否 import `androidx.media3`；`app/data/**` 是否 import `androidx.compose`。
2. **状态所有权**：grep `AppRoot.kt`/`MainViewModel.kt` 新增 `mutableStateOf` 数量不得超过基线（249/53），只降不升。
3. **禁止直写**：grep `vm.openedDetail\s*=`、`vm.detailBehind\s*=`、`vm.playerOpen\s*=` 在 `ui/` 下应为 0（迁移后）。
4. **导航协议**：`open/pop` 返回值必须被检查（可用简单 AST 或 grep + 白名单）。
5. **文件预算**：单文件 > 2000 行时 CI 警告；> 2500 行需在 PR 说明（给 AI 的可读性上限）。

## 9. 已知陷阱（本仓库特有）

- **其他 Agent 正在改**：工作区常有未提交改动（本次 94 项），读代码前先 `git status`；不要 `git checkout .`。
- **红线文件**：`PlayerScreen.kt` 封面渲染、`PaletteExtractor.kt` 评分逻辑，除非任务明确要求否则不动。
- **动画任务纪律**：`CLAUDE.md` §八（红灯先行、进度数值 p(t)、不问问题、每小步 commit）继续适用于动画专项。
- **模拟器/构建**：仅 `adb install -r`，禁止 uninstall/clear；构建参数见 `docs/internal/handoff-2026-12-08-remaining.md`（本地文件，gitignore）。
- **行号会漂移**：引用代码时同时写类名/函数名；不要只给行号。

## 10. 新功能接入清单（复制到 PR 描述）

```
[ ] 新页面/详情类型：NavKey 已加、NavHost 已注册、Presentation 已声明
[ ] 没有新增 mutableStateOf 到 AppRoot/MainViewModel
[ ] 状态 owner 正确（导航/会话/显示/转场/页面）
[ ] 没有 UI 直写业务状态
[ ] 单测：状态机/纯函数（JVM）
[ ] 场景测试：返回/重复进入/中断（若涉及导航）
[ ] 入口矩阵：12 入口（若涉及转场）
[ ] 文档：更新 ARCHITECTURE_* 中受影响的表
[ ] 回滚方案
```
