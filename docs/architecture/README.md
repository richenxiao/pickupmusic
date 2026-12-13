# 拾音架构调研与目标架构（目录）

> 调研时间：2026-12-08 ～ 2026-12-09。
> 代码基线：分支 `anim/home`，HEAD `1dc34b85`；只读审计，**未修改任何生产代码、配置、Gradle、测试或既有文档**。
> 本目录除本文件与 12 份新文档外，另有团队此前的 6 份基线/专项文档（未改动）。

## 1. 文档索引

| 文档 | 回答什么 | 证据等级 |
|---|---|---|
| `CURRENT_ARCHITECTURE.md` | 现在是什么：模块/文件体量、运行时结构、导航三份状态、播放器、转场、数据层、测试 | 代码逐行核对 |
| `ARCHITECTURE_AUDIT.md` | 哪里坏了：F1–F11、场景 A–G、证据缺口 | 已证 + 标注推断 |
| `REFERENCE_PROJECTS.md` | 5 个项目的真实源码研究：commit/文件/类/调用链/代价/借鉴 | 源码阅读（未构建） |
| `ARCHITECTURE_COMPARISON.md` | 拾音 vs 成熟项目：8 个问题、4 个关键差异、值得/不值得 | 对比分析 |
| `TARGET_ARCHITECTURE.md` | 目标架构总纲：分层、六条决策、调用链、保留/不做 | 设计 |
| `NAVIGATION_DESIGN.md` | 导航：唯一 owner、实例身份、重复策略、多 Tab、覆盖层、返回表、Nav3 三方案 | 设计 |
| `PLAYER_ARCHITECTURE.md` | 播放器：会话/服务/UI 解耦、快照、显示状态机、新功能接入 | 设计 |
| `TRANSITION_DESIGN.md` | 转场：协调器、每 flight 时钟、几何纯函数、中断/反向、新增接入 | 设计 |
| `STATE_OWNERSHIP.md` | 状态归属：现状→目标逐字段映射、更新路径规则、反例清单 | 设计 |
| `MODULE_BOUNDARIES.md` | 模块：目录、依赖方向、为什么只抽 4 个纯模块（阶段 1–2 先落 3 个）、如何强制 | 设计 |
| `MIGRATION_ROADMAP.md` | 迁移：阶段 0–6、文件、测试、独立合并、回滚 | 计划 |
| `AI_DEVELOPMENT_RULES.md` | Agent 规范：边界表、禁止清单、测试门槛、报告格式、架构测试 | 规范 |

（既有文档：`baseline-2026-11-13.md`、`baseline-2026-11-17.md`、`detail-flight-architecture-v1.md`、`entry-audit.md`、`phase-r-research.md`、`phase1-characterization.md`，本次未改。）

## 2. 九个验收问题 → 文档

| # | 问题 | 回答位置 |
|---|---|---|
| 1 | 现状架构是什么？关键状态/调用链在哪 | `CURRENT_ARCHITECTURE.md` §2–§6 |
| 2 | 哪些设计合理、应保留 | `CURRENT_ARCHITECTURE.md` §8、`TARGET_ARCHITECTURE.md` §6 |
| 3 | 哪些真问题、证据是什么 | `ARCHITECTURE_AUDIT.md` F1–F11 + 场景 A–G |
| 4 | 成熟项目如何解决（具体代码） | `REFERENCE_PROJECTS.md` A–E |
| 5 | 哪些值得借鉴、哪些不值得 | `ARCHITECTURE_COMPARISON.md` §3 |
| 6 | 最终架构是什么、为什么 | `TARGET_ARCHITECTURE.md` |
| 7 | 先改什么、后改什么 | `MIGRATION_ROADMAP.md` |
| 8 | 如何不破坏播放/转场 | `MIGRATION_ROADMAP.md` 风险表 + `TRANSITION_DESIGN.md` §7、`PLAYER_ARCHITECTURE.md` §7 |
| 9 | 如何让 Agent 持续遵守 | `AI_DEVELOPMENT_RULES.md` |

## 3. 调研方法（可复核）

```powershell
# 仓库状态（只读）
git -C E:\Software\AndroidPhone\pickupmusic-main status --porcelain
git -C E:\Software\AndroidPhone\pickupmusic-main rev-parse --short HEAD

# 关键事实核对
Select-String -Path app/src/main/java/com/shiyin/music/MainViewModel.kt -Pattern 'detailNav|detailBehind|playerOpen'
(Get-ChildItem -Recurse app/src/test -Filter *.kt).Count      # 176
(Get-ChildItem -Recurse app/src/androidTest -Filter *.kt).Count # 80

# 参考项目（浅克隆，未构建）
git clone --depth 1 https://github.com/android/nowinandroid
git clone --depth 1 https://github.com/android/nav3-recipes
git clone --depth 1 https://github.com/PixelPlayerHQ/PixelPlayerOSS
git clone --depth 1 https://github.com/hdemirbass/hdemirbassmusic
git clone --depth 1 https://github.com/android/compose-samples
```

参考项目 commit：NIA `2982e63c`、nav3-recipes `c6e82bac`、PixelPlayerOSS `1664e8e6`、hdemirbassmusic `1811c2a0`、compose-samples `924e1b55`（详见 `REFERENCE_PROJECTS.md`）。

## 4. 证据缺口（明确未验证）

1. **未真机/未跑测试**：本次是只读调研，未执行 `assembleDebug`、`testDebugUnitTest` 或 androidTest；场景 A–G 的 ⚠️/❌ 是代码路径推断，已在审计文档逐条标注。
2. **未读完全部 28 个详情入口**：只逐行核了 `openDetailInternal`、`requestCloseDetail`、`promoteBehind`、`goArtistOf`、`goAlbumArtistOfName`、`openAlbum/Artist/Playlist` 等 6 条主链。
3. **其他 Agent 并行修改**：调研期间工作区有 94 项未提交改动（含 `app/src/main` 10 项），行号可能漂移；结论尽量同时给类名/函数名。
4. **既有 `detail-flight-architecture-v1.md`（20KB）未逐行读**：可能与本文转场细节有重叠；本文结论以其源码证据为准，未做冲突裁决。
5. **性能未测**：`MainViewModel` 249 个 state、`AppRoot`（`DetailOverlayHost` 2326 行）状态带来的重组范围，以及全局 `Flight` 读取的每帧成本，均未实测。

## 5. 非目标（本报告不做）

- 不修改任何代码/配置/测试/既有文档；不提交、不切分支。
- 不输出"完整目标代码"（只给设计、签名、目录与边界；实现留给迁移阶段的小 PR）。
- 不评价 UI 视觉细节与取色算法（`PlayerScreen` 封面渲染、`PaletteExtractor` 为项目红线）。

## 6. 建议的下一步（给人类）

1. 先读 `ARCHITECTURE_AUDIT.md` §0 与场景 A–G 表，确认问题优先级。
2. 拍板 `NAVIGATION_DESIGN.md` 的三个产品决策：①重复页面策略（Push+SingleTop vs ReuseExisting）；②多 Tab 是否恢复历史；③阶段 5 是否接 Nav3（决策 B 的后续）。
3. 按 `MIGRATION_ROADMAP.md` 阶段 0–1 开工：先建护栏与协议修复（P0），再动架构。
