# Phase 1.1 / 1.2：特征测试与纯 Kotlin DetailController

> 基准：`anim/home @ 80d8ba5`（Phase 0 收尾后）。生产行为**零变化**（MainViewModel 未改）。
> 特征测试：`app/src/androidTest/.../anim/DetailNavCharacterizationTest.kt`（仪器，7 例，全绿）
> 单测：`app/src/test/.../ui/detail/state/DetailControllerCharacterizationTest.kt`（JVM，7 例，全绿）
> 实现：`app/src/main/java/com/shiyin/music/ui/detail/state/DetailController.kt`（未接入 VM）

## 1. 命令 → 结果状态（实测，1.1 与 1.2 逐条一致）

记号：A=音乐库专辑 / B=歌手页专辑卡 / NAME=歌手页 / PL=歌单；`六元组 = opened, behind, below, promote, returnTo, busy`。
"（飞行中）"= busy=true 的瞬时状态，用泵帧采样（裸轮询不泵帧，见 §4 教训 2）。

| # | 命令 | 六元组结果 |
|---|---|---|
| 1 | 音乐库/首页/搜索 → 专辑、歌单、歌手 | `目标, -, -, false, -, false` |
| 2 | 对上述任一详情 requestCloseDetail | 全空 |
| 3 | 专辑页→歌手（goAlbumArtistOf） | `Artist[album-artist-*], Album[A], Album[A], false, Album[A], true→false` |
| 4 | 歌手→返回专辑（提升） | （飞行中）`-, Album[A], -, true, -, true` → （落地）`Album[A], -, -, false, -, false` |
| 5 | 歌手页→专辑（压栈） | （飞行中）`Album[artist-album-*], Artist, Artist, false, Artist, true` → 落地 below=- |
| 6 | 专辑→返回歌手（提升） | （飞行中）`-, Artist, -, true, -, true` → （落地）`Artist, -, -, false, -, false` |
| 7 | 已开着同一目标再开 | 拒绝，状态不变（opened 非空且非压栈） |
| 8 | 专辑上再点"来时那张" | 拒绝（behind != opened ⇒ 非压栈） |
| 9 | 提升回来后点"来时那张" | **新开一层**（不是"当返回"）：`Album[artist-album-*], Artist, -, false, Artist, false` |
| 10 | busy 中打开/返回 | 一律忽略（返回 false / 状态不变） |
| 11 | 切 tab（含飞行中） | 目标页之外的详情当场丢弃、不播退出动画；飞行中的详情作废、busy 解除 |
| 12 | 切回原 tab | 列表（详情不再出现）；再开同一目标正常 |
| 13 | 播放页点封面 → 专辑 | `Album[player-cover-*], -, -, false, -, false`（manualCover=true） |
| 14 | 播放页再点同一封面（详情已开） | 沿用已有详情**不重建**；`playerReturnToExistingDetail` 是瞬时标志（消费后 false） |
| 15 | 播放页点歌手名（空底层 / 专辑页底层） | `Artist[player-artist-*], -, -, …` / `…, Album[A], -, false, -, false` |
| 16 | 专辑→歌手→第二张专辑 | behind/returnTo 被覆盖为歌手 ⇒ **A 不可达**（单槽返回） |
| 17 | 无源直开 D（专辑→歌手后 openAlbumDetailDirect） | `Album[direct-*], -, -, false, Album[A], false`（returnTo 残留） |
| 18 | 关闭 D（returnTo 残留） | **把 A 重新打开一遍**：`Album[lib-album:A], -, -, false, -, false` |
| 19 | 深度 | 无上限：提升回来后继续压栈可以无限长；但每层只记一个返回目标 |

（19 行，覆盖 1.1 要求的全部场景。）

## 2. 发现的可疑行为（只列出，未修）

1. **returnTo 残留 + 无源直开 ⇒ 返回时"重开上一层"**（第 17/18 行）。`openAlbumDetailDirect`
   /`openArtistDetailDirect` 不清 `detailReturnTo`，随后一次返回会把那一层重新打开
   （画面与"返回没反应"极像）。Phase 1.3 需要用户拍板：清掉，还是保留为"返回到来处"。
2. **单槽返回**：专辑→歌手→第二张专辑 之后 A 不可达（第 16 行）。与"无限压栈"不对称。
3. **`playerReturnToExistingDetail` 是瞬时标志**（第 14 行）：设计上被消费一次，
   但任何"读它做判据"的测试/代码在落定后都会读到 false——这也是之前 E10 类判据易错的地方。
4. **切 tab 不清 behind/returnTo/promote**（`discardOtherDetails` 只清 detailByTab 与 surface）。
   当前没有可达路径把它变成可见缺陷（切回是列表），但状态残留与"单写者"目标冲突。
5. busy 置位有**一帧空窗**（进入/退出两侧）：`openedDetail` 已变、`detailBusy` 还是 false。
   任何"等 `opened && !busy` 判落定"的用例都会提前命中——本轮 3 个用例踩过。

## 3. DetailController 公开 API（≤15 行）

```kotlin
class DetailController(initialTab: Tab = Tab.Home) {
    data class State(val tab: Tab, val detailByTab: Map<Tab, DetailRef?>,
                     val behind: DetailRef?, val below: DetailRef?, val promote: Boolean,
                     val returnTo: DetailRef?, val transition: Transition,
                     val exitingKey: String? = null) {
        val opened: DetailRef?; val busy: Boolean   // 派生，禁止独立写入
    }
    enum class Transition { Idle, Entering, Exiting }
    val state: State; val openedDetail: DetailRef?; val busy: Boolean
    fun detailFor(t: Tab): DetailRef?
    fun open(target: DetailRef, behind: DetailRef? = null,
             returnTo: DetailRef? = null, direct: Boolean = false): Boolean
    fun closeTop(): Boolean
    fun switchTab(tab: Tab)
    fun onFlightSettled()
    fun hiddenAnchors(): Set<String>   // 派生：本帧不许绘制的锚点
}

sealed interface FlightOrigin {           // I6：无几何默认值
    data class Card(flightKey, startWidthPx, startRadiusDp, titleFlies, artistFlies)
    data class PlayerWindow(flightKey, trackId: Long?, manualNoSheet)
    data object None
}
fun originOf(ref: DetailRef): FlightOrigin   // 旧→新单点映射（player-* / direct-* / 卡片）
```

## 4. 与现有行为的对照结果

- 1.1 的 19 行在 1.2 的 JVM 单测里**逐条一致**（同一批命令、同一六元组字符串）。
- 开发过程中单测抓出 controller 两处与 App 不一致，均已按 App 修正：
  ① `closeTop` 的 returnTo 分支必须先清当前 opened 再重开（App 里就是 `openedDetail=null`）；
  ② 无源直开（`openAlbumDetailDirect`）需要 `direct` 参数镜像"先清当前再开"。
- **刻意保留的唯一分歧**：controller 在**命令受理的同一次状态更新**里置位/解除 busy；
  现有实现由 AppRoot 的 LaunchedEffect 在下一帧才置位（§2 第 5 条的"空窗"）。
  Phase 1.3 接入时由用户拍板是否消除该空窗（消除 = 行为变化，但只影响"点击后立即返回"
  这一毫秒级竞态）。

## 5. 过程教训（已写进用例注释，避免复发）

1. **不泵帧就看不到飞行**：Compose 测试时钟只在 `waitUntil`/`waitForIdle` 时推进；裸
   `Thread.sleep` 轮询会让进入/退出协程卡在 `withFrameNanos`，`detailBusy` 永远不置位。
   `midFlight` 改为 `mainClock.autoAdvance=false` + 手动 `advanceTimeByFrame()` 采样。
2. **一帧空窗**：点击帧 `openedDetail` 已变而 `detailBusy` 未置位，必须先等 busy=true。
3. **runner 编码**：见 `baseline-2026-11-13.md` §10 末尾（真红被判绿的静默失效）。