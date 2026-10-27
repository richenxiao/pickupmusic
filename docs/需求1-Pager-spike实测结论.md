# 需求 1（底部导航 HorizontalPager）spike 实测结论

> 日期：2026-10-27
> 分支：`ui/lyrics-buttons`，基线 `e167691`
> 设备：模拟器 `pickupmusic_test`（x86_64 / API 36，skiagl 软件渲染）
> 结论：**不做。** 三个风险点中两个实锤失败，一个是既有缺陷（与 Pager 无关但会让需求 6 的共享元素链失效）。

## 一、怎么验的（可复现）

1. 模拟器启动：`emulator -avd pickupmusic_test -no-snapshot-load -no-boot-anim`
2. **注意 ABI**：`app/build.gradle.kts` 硬编码 `abiFilters += listOf("arm64-v8a")`，
   模拟器是 x86_64 ⇒ 直接装会 `INSTALL_FAILED_NO_MATCHING_ABIS`。
   验证时临时改成 `listOf("arm64-v8a", "x86_64")`，**验完必须还原**（已还原）。
3. **注意截图**：该模拟器 `screencap` 与 `screenrecord` 都只能拿到全黑/0 字节
   （skiagl 软件渲染 + GPU 合成层）。**不能靠截图判断**，必须用
   `adb shell uiautomator dump` 读界面树 + `adb logcat` 读日志。
4. spike 实现：只替换 `AppRoot.kt` 的 tab 段为 `HorizontalPager`（`userScrollEnabled = false`，
   `LaunchedEffect(vm.tab)` 驱动 `animateScrollToPage`），其余路由一律不动。

## 二、三个风险点的实测结果

### 风险 1：LibraryScreen 内嵌 AnimatedContent 与 Pager 手势冲突 —— ✅ 通过
- 点专辑行成功进入详情（界面树出现「Blue Album / Test Artist / 播放」）
- `keyevent 4` 返回成功回到列表
- 结论：`userScrollEnabled = false` 下 Pager 不与内层 AnimatedContent 抢手势。

### 风险 2：HomeScreen 的 LaunchedEffect 预构建提前跑 —— ❌ 失败（实锤）
- 基线（`AnimatedContent`）：停在**搜索页**时，封面/取色日志 **0 条**
- Pager 版：停在**搜索页**时，出现 **3 条** `PaletteTrace: ensureColors ...`
- 原因：`HorizontalPager` 会预组合相邻页（默认 `beyondViewportPageCount` 行为），
  首页被提前组合 ⇒ `LaunchedEffect(coldStarting, recentEntries...)` 提前跑封面预载。
- 影响：白耗流量/内存（首页在曲库大时预载 8 张封面），且与「首页冷启动一次成型」的
  既有优化逻辑产生额外的重复调度。
- 缓解手段存在（`beyondViewportPageCount = 0` 可减少预组合），但那会牺牲滑动时的
  「平面连续」观感——而观感正是需求 1 的全部目的，等于自相矛盾。

### 风险 3：pendingLibraryReveal 一次性标志是否失效 —— ❌ 失败（实锤，且是既有缺陷）
探针日志（`RevealProbe`）实测，从首页点专辑：

```
LibraryScreen compose subKey=alb:aid:8993807975439778436 pending=true tab=Library
```

- `LibraryScreen` **首次组合**时 `subKey` 已经是 `alb:…` ⇒ 内部 `AnimatedContent` 的
  `initialState == targetState` ⇒ **根本没有转场** ⇒ 共享元素无从播放。
- `pending=true` 说明标志确实置位了，但**全项目没有任何读取方**：
  `git grep pendingLibraryReveal` 只有 1 处声明 + 3 处置位（+ 我为需求 6 加的 2 处清位），
  **没有任何 `if` 消费它**。
- 追溯 `2148391`：该提交**只改了 `MainViewModel.kt` 21 行**，提交说明里描述的
  「LibraryScreen 首帧先停在 root、下一帧再放开」**从未实现**。
- ⚠️ 这**不是 Pager 引入的**，是 `2148391` 的既有缺陷。但它意味着：**需求 6
  「首页 → 专辑页」的共享元素链现在也是死的**——目前生效的只是 `e167691` 做的
  两段式（卡片淡出 + 专辑页缩放淡入），不是共享元素。

## 三、结论与后续

**需求 1 不做**：风险 2 与风险 3 都实锤失败，且风险 2 的缓解手段与需求 1 的目的
（平面连续观感）直接冲突。按用户「任一条验证失败就停下来报告，不要硬绕」的指令，停。

若将来要做，前置条件是：
1. 先给 `HomeScreen` 加「是否可见」门（如 `LocalLifecycleOwner` + 可见性判断），
   让预载只在真正可见时跑；
2. 先把 `pendingLibraryReveal` 的消费方补上（LibraryScreen 首帧停 root、次帧放开），
   否则需求 6 的共享元素永远不播；
3. 在**真机**上验证观感（模拟器软件渲染无法判断流畅度，也无法录屏）。

## 四、本轮遗留

- `git stash@{0}`（`spike-pager-and-probe`）保存了 spike 与探针改动，未提交。
  确认不需要后可 `git stash drop stash@{0}`。
- 模拟器 `pickupmusic_test` 仍在运行，可 `adb emu kill` 关闭。
