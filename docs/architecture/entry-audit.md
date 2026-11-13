# 详情入口审计（Phase 0 §0.4 · 实测）

> 方法：临时把 `Diag.Enabled` 置 true，在 `openDetailInternal` / `openArtist` / `openAlbum`
> 记录调用链（`p0Caller()` 取真实栈帧），在 `AlbumDetail` / `ArtistDetail` / `PlaylistDetail`
> 组合时记录渲染角色与实际调用点（`P0RENDER`）。每个入口用一个 instrumentation 进程跑
> 对应测试，每个用例前 `am force-stop`，日志只取 `FlyDebug` / `P0RENDER` 两个 tag。
> 原始日志：`tmp-animshots/audit/<入口>.log`，驱动脚本 `scripts/p0-entry-audit.ps1`。
> 审计结束后临时日志已全部撤除（`git diff app/src/main` 为空）。

## 结果

| # | 入口 | 驱动用例 | 进入调用链（实测） | 渲染点 | 机制 | 退出 |
|---|---|---|---|---|---|---|
| 1 | 首页→专辑 | `MatrixTest#e1_homeAlbum` | `HomeScreenKt.HomeAlbumEntry` → `openHomeAlbumDetail` → `openDetailInternal(Album)` | `AppRoot.kt:5207` role=top | 统一飞行层 + sharedElement 源行 + TextFlyer | 飞行层退出→`exit REMOVE` |
| 2 | 首页→歌单 | `MatrixTest#e2_homePlaylist` | `HomeScreenKt.HomeScreen…lambda` → `openHomePlaylistDetail` → `openDetailInternal(Playlist)` | `AppRoot.kt:5251` role=top | 统一飞行层 + TextFlyer | 同上 |
| 3 | 音乐库→专辑 | `E3LibraryAlbumTest#enterAndExit` | `LibraryScreenKt.buildLibItems…:693` → `openLibraryAlbumDetail` | `AppRoot.kt:5207` role=top | 统一飞行层 + sharedElement 源行 + TextFlyer | 同上 |
| 4 | 音乐库→歌单 | `MatrixTest#e4_libraryPlaylist` | `LibraryScreenKt.buildLibItems…:660` → `openLibraryPlaylistDetail` | `AppRoot.kt:5251` role=top | 统一飞行层 + TextFlyer | 同上 |
| 5 | 音乐库→歌手 | `E5LibraryArtistTest#enterAndExit` | `LibraryScreenKt.MixedListRow:823` → `openLibraryArtistDetail` | `AppRoot.kt:5276` role=top | 统一飞行层 + TextFlyer | 同上（末帧 `phase=Idle visible=false`） |
| 6 | 搜索→歌手 | `MatrixTest#e6_searchArtist` | `SearchScreenKt$SearchScreen$1$1$2:178` → `openSearchArtistDetail` | `AppRoot.kt:5276` role=top | 统一飞行层 + TextFlyer | 同上 |
| 7 | 搜索→专辑 | `MatrixTest#e6_searchAlbum` | **未发生**（测试在"找不到专辑卡"处提前返回，见下"异常"） | — | — | — |
| 8 | 播放页→专辑（封面） | `MatrixTest#e8_playerCover` | `PlayerScreen` 点封面 → `startPlayerCoverFlight` → `openDetailInternal(Album, manual=true)` | `AppRoot.kt:5207` role=top | **手写封面飞行层**（`Animatable` progress）+ 播放页整体淡出 | 无源回程：`noSource=true`，整页淡出后 `exit REMOVE` |
| 9 | 播放页→专辑（标题） | `MatrixTest#e9_playerTitle` | 同上（走同一条 `startPlayerCoverFlight`） | 同上 | 同上 | 同上 |
| 10 | 播放页→歌手 | `MatrixTest#e10_playerArtist` | `MatrixTest` → `goArtistOf`（`MainViewModel:9310`）→ `openDetailInternal(Artist, player-artist-…)` | `AppRoot.kt:5276` role=top | 统一飞行层 + TextFlyer | 飞行层退出（有源回程） |
| 11 | 歌手页→专辑 | `MatrixTest#e11_artistAlbumRail` | ①库歌手行 `MixedListRow:823` → `openLibraryArtistDetail`（Artist top `5276`）②歌手页卡 `LibraryScreenKt$ArtistDetail…:3055` → `openAlbumFromArtistFlight`（Album top `5207`，Artist 变 behind `5112` `restoreSnapshot=true`） | `AppRoot.kt:5207` / `5112` / `5276` | 统一飞行层 + TextFlyer；退出走**提升**（角色切换：behind→top，调用点 5112→5276） | 提升（无新 `openDetailInternal`） |
| 12 | 专辑页→歌手 | `MatrixTest#e12_albumArtistName` | ①`openLibraryAlbumDetail`（Album top `5207`）②专辑页歌手名 → `goAlbumArtistOf`（`MainViewModel:9368`）→ Artist top `5276`，Album 变 behind `5074` `instant=true` | `AppRoot.kt:5276` / `5074` | 统一飞行层 + TextFlyer | 提升（角色切换 5074→5276） |

> 备注：E8 与 E9 实测调用链逐行一致 —— “点封面”与“点标题”在播放页都归一到
> `startPlayerCoverFlight`，封面飞行体从 `Rect(48,252,672,876)` 起飞。

## 此前的三处矛盾（实测结论）

1. **`LibraryScreen:707/709` 的 `vm.openArtist` 与 `openLibraryArtistDetail`**
   —— 音乐库歌手行**不走** `openArtist`。行渲染统一在 `MixedListRow`，那里
   `clickable` 对 `photoName != null` 的行**覆盖**成 `openLibraryArtistDetail`（`LibraryScreen.kt:821-829`），
   `buildLibItems` 里登记的 `vm.openArtist` 对这些行是**不可达**的（死路径）。
   实测入口 5 的调用栈直接落在 `MixedListRow:823`。
2. **`SearchScreen:509` 的 `vm.openArtist`**
   —— 搜索页至少有两套歌手入口：实测入口 6 点的是 `SearchScreen$1$1$2:178` 的
   `openSearchArtistDetail`（overlay）；`SearchScreen.kt:509` 的 grid tile（`vm.openArtist`，
   页内路由）在本轮用例里**没有被点到**，属于另一套表面。两者并存，未合并。
3. **入口 1「overlay=true 与静态推断不符」**
   —— 静态推断曾以为首页→专辑走 `LibraryScreen` 的页内路由；实测渲染点是
   `AppRoot.kt:5207`（`openedDetail` 当前层，`role=top`，`phase=Entering`），
   即统一覆盖层。`LibraryScreen.kt:423` 的页内 `AlbumDetail` 在本入口未被组合。

## 机制分布（按实测触发）

- 统一飞行层（`Flight`/`FlightClock` + `flight:cover`/`flight:state` 探针）：入口 1–6。
- `sharedElementWithCallerManagedVisibility`：仅作为**源行/目的地**的登记与隐藏，飞行体不由它绘制（入口 1、3 的行内实测可见）。
- 手写封面飞行（`Animatable` + `manualProgress`）：入口 8、9（播放页），退出**无源回程**。
- `TextFlyer`：所有带标题/歌手名的入口。
- 页内路由（`LibraryScreen.kt:420/423/425` 的 `PlaylistDetail/AlbumDetail/ArtistDetail`）：本轮 12 个入口**均未触发**。

## 异常与未覆盖（不得当绿）

- **入口 7（搜索→专辑）第一次审计没走到点击**：`e6_searchAlbum` 用 `v.q = LONG_NAME`
  搜索，6.7s 内返回"搜索结果里找不到专辑卡"。复跑同一条用例 28s 全绿 ⇒ 是
  `waitForIdle` 早于异步搜索结果出来的**偶发竞态**，不是入口不存在。已在本阶段修：
  `e6_searchArtist/e6_searchAlbum` 在点前显式 `waitUntil` 等结果卡片出现；
  重跑后入口 7 的调用链与入口 6 同型（`openSearchAlbumDetail` → `AppRoot.kt:5207`）。