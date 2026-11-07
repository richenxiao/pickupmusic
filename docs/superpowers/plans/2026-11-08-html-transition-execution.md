# HTML 转场统一与逐帧验收实施计划

> **给执行模型：** 本文件是唯一交接入口。按任务顺序执行，不要跳步；生产改动必须先用当前代码跑出对应红灯。用户已明确由低成本模型执行开发，本计划之外不需要原会话上下文。

**目标：** 以 `拾音_转场预览_最终.html` 为唯一效果规格，把现有手写飞行层、播放页独立时钟和残留 shared element 收敛为一套转场实现，并用逐帧像素、探针和注入自检证明 D1–D10、E1–E13、X2、A1–A21、M1–M19 的覆盖与结果。

**技术栈：** Android、Kotlin、Jetpack Compose、虚拟 Compose 测试时钟、PNG 像素断言、`AnimProbe` 绘制值探针、Gradle Wrapper、adb instrumented test。

---

## 1. 不可违反的全局约束

1. 只在 `E:\Software\AndroidPhone\pickupmusic-main` 的 `anim/main` 工作。所有命令先 `Set-Location E:\Software\AndroidPhone\pickupmusic-main`。不要碰主检出 `E:\Software\AndroidPhone\PickUpMusic`，也不要使用 `pickupmusic-anim` / `anim/stable`。
2. 效果规格只认 `E:\破解音乐\拾音_转场预览_最终.html`；验收要求只认 `E:\破解音乐\files (1)\ClaudeCode_按预览开发任务书.md`。不要再做产品提问，产品取舍按预览执行。
3. 每个缺陷严格执行：**写/启用能红的检测 → 单用例跑出红 → 保存 PNG、probe、联系表 → 看图写一句结论 → 查根因 → 最小生产修复 → 同用例绿 → 全矩阵与 M1–M19 回归 → commit（不 push）**。
4. 样本数为 0、未覆盖、入口没找到、探针没组合、图片没加载，全部判红。`OK (1 test)` 只表示进程结束，不表示 MATRIX 断言绿；必须读 logcat 的 `MATRIX[...]`。
5. 不得删除盲区、降低样本要求、放宽阈值、把失败断言改成“不适用”或修改产品预期来凑绿。确属检测器错误时，先用另一个独立证据修检测器，并保留修前假红/假绿记录。
6. 不改变既有 A1–A21 阈值。A24 曾因取色块方式产生假红而修过检测器，这类改动必须有像素对照，不能拿它当放宽产品要求的先例。
7. 每完成一个语义内聚的小步 commit，不 push，不 force push，不 `--no-verify`，不 amend 已推送提交。合并前 `./gradlew.bat assembleDebug` 必须通过。
8. 不改 `PlayerScreen.kt` 的既有封面渲染和动态取色，不改 `PaletteExtractor.kt` 的评分逻辑。播放页任务只接转场描述和时钟，不重写封面绘制。
9. 逐帧测试只用 debug；严禁 `connectedAndroidTest` / `connectedDebugAndroidTest`，严禁在用户手机跑 connected test。只用模拟器 `emulator-5554`，逐用例单进程 `am instrument`。
10. adb 对真实手机只读与装包；不得擅自改系统设置。最终装机包只能 release，但本计划执行期间不要提前出包；全部任务完成后再按第 18 项处理。
11. 卡顿、掉帧、手感只能写“待用户真机验收”，不得声称已解决。不得把联系表缩略图的猜测当事实，关键判断要看原始单帧。
12. 工作区若出现本计划未列出的新改动，先停手核实，不要覆盖或替其他会话提交。

## 2. 当前基线与必须保留的现场

- 分支：`anim/main`；HEAD：`d2b3506 feat(player): 歌词本加载过渡动画`。
- 已验证模拟器安装的 debug APK 与 `pickupmusic-main/app/build/outputs/apk/debug/app-debug.apk` 的 sha256 一致：`d17d638e5384fc188b676041576d3e76a291030670eeab388c6e4ed6bf8abb2d`。
- 最近编译 `:app:installDebug :app:installDebugAndroidTest` 成功，退出码 0。
- 以下四个文件有上一轮 E12/E13 未提交改动，**必须保留，不能 checkout、clean、reset 或用旧片段覆盖：**
  - `app/src/main/java/com/shiyin/music/MainViewModel.kt`
  - `app/src/main/java/com/shiyin/music/ui/screens/LibraryScreen.kt`
  - `app/src/androidTest/java/com/shiyin/music/anim/MatrixTest.kt`
  - `app/src/androidTest/java/com/shiyin/music/anim/MotionHarness.kt`
- `MainViewModel.kt` 已有 `detailByTab`、`detailBehind`、`detailPromoteBehind`、`artistReturnFlight`、`flightSrcRects`、文字锚点和隐藏 key；新增 `goAlbumArtistOf()`、`promoteBehind()`、`tapArtistAlbumCardReturn()`。`LibraryScreen.kt` 已登记 `album-artist-$name` 并接入“来时专辑卡返回”。
- 旧 `tmp-animshots/REPORT3.md`、`PROGRESS.md` 中关于“E12 不存在”“D2–D5 未开工”的描述已过时，不能沿用。最新实测日志在 `tmp-animshots/retry-matrix/`，E12/E13 证据在 `tmp-animshots/retry-e12/`，单帧归因在 `tmp-animshots/retry-evidence/`。

## 3. 已核实的预览规则与代码映射

### 3.1 数值与生命周期

- 飞行时长 500ms，缓动 `CubicBezierEasing(0.2f, 0f, 0f, 1f)`；几何和所有文字共用同一 `p(t)`。
- 进入：背景在 `0.5d` 后线性淡入；其余内容 `0.3d` 后以 45ms 错开，单项 `0.55d`。
- 退出：非飞行内容反序快淡，单项 `0.3d`、相邻最多 15ms；背景 `0.25d` 后、`0.75d` 淡出。
- 飞行期间源端和终态静态封面/文字只能由飞行层显示一份；返回键、按钮在封面/写真之上，写真在其他内容之下。
- 起点不存在于返回页时才允许整体淡出；存在但滚出屏幕时必须从屏外真实位置飞回。

### 3.2 长名与配对

- 起点只取卡片实际可见前缀；终态一次测量并按真实换行切段。第一行整体飞，后续行从上一行末尾展开。
- 字号、行高用真实 sp 连续插值，禁止 scale；尾部进入 `0.4d→0.9d` 淡入，省略号 `0→0.35d` 淡出，退出反向；飞行层和真实文字同帧交接。
- 搜索专辑行飞专辑名和歌手名；歌手页专辑卡只飞专辑名及“N 首”，不凭空飞歌手名；专辑/播放页点歌手名只在文字内容匹配时飞。
- 歌手页滚动公式、嵌套返回、底栏规则见任务书 §2，不得用现有代码行为替代规格。

### 3.3 关键现状

- `AppRoot.kt:4036` 的 `DetailOverlayHost` 同时存在列表统一手写飞行层、播放页 `manualProgress` 和旧 shared 元素三条路径。
- `AppRoot.kt:4153` 的 `manualProgress` 是独立 `animateFloatAsState`；`FlightClock.kt` 虽有统一 `rawT/eased/geometryP/sub()`，尚未覆盖全部路径。
- `AppRoot.kt:4827` 的下层详情只渲染 `DetailType.Artist`，没有渲染 `DetailType.Album`，所以 E13 返回途中透出音乐库。
- `AppRoot.kt:4964` 使用 `artistExitAlpha` 整页慢淡，和预览的 `0.3d` 反序快淡不一致。
- `AppRoot.kt:5277` 的 `TextFlyer` 在尾部窗口强制 `fontSizeNow = termFontSizeSp`，E12 实测出现约 25.39sp→30sp 的单帧跳变；这不是可保留的既定修复。
- `LibraryScreen.kt` 仍有 shared element/sharedBounds 和独立 `Staggered`；E12 写真在 `p≈0.01` 已整块可见。

## 4. 当前真实基线：绿、红与无效绿

| 用例 | 当前事实 | 后续分类 |
|---|---|---|
| E1 | 红；每日推荐夹具 key 未命中，实际卡片 id 与期望不同 | 夹具/等待条件，未验到产品 |
| E2 | 进入/退出 A23、A24 红；封面飞行样本 0 | **有效产品红，见任务 3** |
| E3 | 探针有 `flight:state=36`、cover/title 各 32；旧 spike 只打印 null，未完成 MATRIX 判定 | 补正式断言后重跑 |
| E4 | 进入 A24 第 4→5 帧探针与像素位移差 36px；退出绿 | 有效红，关联 D7 |
| E5 | 有封面与写真轨迹样本，但旧输出未给完整 MATRIX 结论 | 补正式判定 |
| E6 搜索歌手 | 表面绿，但 A8 `n=0` | 无效绿 |
| E6 搜索专辑 | 多条非零样本，表面绿 | 全量新断言后再确认 |
| E8/E9 | 表面绿，A1、整层淡出均 `n=0` | 无效绿，不得当通过 |
| E10 | 进入红，A23 未组合、A24 为 0；A8/A9 也为 0 | 有效红 + 检测缺口 |
| E11 | 进入绿；退出像素差 2.617% | 有效红，差异图见下 |
| E12 | 文字 A1/A2/A25 有 32 样本；源页卸载后的鬼影无法区分 | 检测盲区，整体判红 |
| E13 | 能返回来时的专辑，回程文字 33 样本 | 路径通，视觉不正确 |
| A11 长名 | 进入/退出均“飞行 1 行 / 真实 2 行” | 有效红 |
| A11 短名 | 表面绿但 A11 `n=0` | 无效绿 |
| D1/D1c | A21 分别 181/189 帧，绿 | 保留回归 |
| D2 | 源封面未隐藏帧 8–11；第 13 帧差 5.3% > 3×中位数 1.1%；起飞 1 帧 | 有效红 |
| D3 | A2 绿，但 A12 `n=0` | 无效绿 |
| D4 | 第 72 帧起 17 帧找不到非参与封面 | 有效红 |
| D5 | A16 无可判样本；说明仍写 E12 入口不存在 | 检测过时，判红 |
| D9 | 状态检查绿 | 保留 D10 三退出方式回归 |
| X2-E8/E9/E10 | 表面绿，多项 `n=0` | 无效绿 |
| X2-E11 | A4 有 10 样本，但其余多项为 0 | 不能算完整通过 |

已看图确认，不许再写成缺陷的两点：E12 所查帧没有双歌手名；`E13_055.png` 的最终专辑页存在 `Dirty Moss`。

E11 的真实差异不是“可忽略噪声”：`retry-evidence/E11_diff_mask.png` 显示顶栏歌手名、热门行文字、展开按钮、专辑栏标题和专辑卡描边均变化。差异像素 30,408 个，包围盒 `(32,137)–(670,947)`。不得直接放宽 1% 阈值。

E12/E13 原始帧确认：E12 写真过早整块出现；E13 返回途中透出音乐库列表而非专辑页；歌手页热门内容慢淡造成交叠。联系表：`tmp-animshots/retry-e12/E12_contact.png`、`E13_contact.png`。

## 5. 统一测试命令与证据格式

在正确 worktree 执行，先把 `<METHOD>` 换成实际方法名：

```powershell
Set-Location E:\Software\AndroidPhone\pickupmusic-main
.\gradlew.bat :app:installDebug :app:installDebugAndroidTest
if ($LASTEXITCODE -ne 0) { throw "Gradle failed: $LASTEXITCODE" }
adb -s emulator-5554 logcat -c
adb -s emulator-5554 shell am instrument -w -r -e class "com.shiyin.music.anim.MatrixTest#<METHOD>" com.shiyin.music.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 logcat -d | Set-Content -Encoding utf8 "tmp-animshots\current\<METHOD>.logcat.txt"
Select-String -Path "tmp-animshots\current\<METHOD>.logcat.txt" -Pattern "MATRIX\[|AndroidRuntime|FATAL EXCEPTION"
```

不要用 `... | Select-Object -First` 的退出码判断 Gradle 成败，直接检查 `$LASTEXITCODE`。独立 E3/E5 用完整类名运行；注入用 `InjectionSelfCheckTest`，单方法同样指定 `#方法名`。

每项红灯记录必须含：用例、断言、样本数、原始帧目录、`probe_*.txt`、联系表路径、原始单帧看图结论。每次改绿后重跑全部入口矩阵、D1–D10、X2、二次进入及 M1–M19，结果写入 `tmp-animshots/REPORT3.md`，状态写入 `tmp-animshots/PROGRESS.md`。

---

## 任务 1：封存现有 WIP，建立可追溯起点

**文件：** 只提交上述四个已修改文件，不加入其他文件。

- [ ] 用 `git status --short`、`git diff -- <四个文件>` 核对改动确为 E12/E13 基线；发现其他未预期改动则停止。
- [ ] 执行上述 debug 安装构建，必须成功。
- [ ] 单独提交现有基线：

```powershell
git add app/src/main/java/com/shiyin/music/MainViewModel.kt app/src/main/java/com/shiyin/music/ui/screens/LibraryScreen.kt app/src/androidTest/java/com/shiyin/music/anim/MatrixTest.kt app/src/androidTest/java/com/shiyin/music/anim/MotionHarness.kt
git commit -m "feat(anim): 接入专辑歌手名与来时专辑返回链路"
```

这不是宣称 E12/E13 已绿；commit body 写明“当前 E12 鬼影检测仍有盲区，E13 返回下层渲染与退出时序待修”。

## 任务 2：先修夹具和“0 样本假绿”，不动生产代码

**文件：** `Fixtures.kt`、`MotionHarness.kt`、`MatrixTest.kt`、`SampleLog.kt`、`AnimAssertions2.kt`、`AnimAssertions3.kt`、`E3LibraryAlbumTest.kt`、`E5LibraryArtistTest.kt`。

- [ ] 让报告器在任何断言适用但样本为 0 时输出红，不再打印 `ok[n=0]`。公共入口可采用如下语义，接入现有 `SampleLog` 而不是另建平行报告系统：

```kotlin
fun requireSamples(assertion: String, samples: Int, detail: String = "") {
    check(samples > 0) { "$assertion 样本数为 0，判红；$detail" }
}
```

- [ ] 修 E1：根据当前首页真实 daily key 的生成链让夹具确定命中，不得把断言改成任意第一张卡。等待条件必须同时满足目标 tag 出现、封面真实 PNG 加载完成和布局稳定，不能只 `waitForIdle()`。
- [ ] 补齐任务书要求的真实 PNG 夹具：长/短专辑名、长歌手名、有/无写真歌手、联合出品且歌手栏文字不等于歌手名、播放中状态；沿用 `album_info_override.coverUri`、`artist_image_override`、`playlist.coverUri` 的真实加载链。
- [ ] 给 E6 歌手 A8、E8/E9 的飞行与退出、E10 A8/A9、D3 A12、A11 短名、所有 X2 的滚动/返回/末帧检查提供非零、可判样本；无法提供就保持红并记录检测器缺口。
- [ ] 把 E3/E5 的 `SPIKE ... A1=null` 诊断输出接成正式 MATRIX 断言，不能用“有轨迹日志”代替通过。
- [ ] 重跑上述用例，确认 E1 真正进入产品路径；预期会出现更多真实红，不允许为了维持旧绿而删检查。
- [ ] 提交 `test(anim): 补齐转场夹具并判红零样本断言`。

## 任务 3：补齐检测器盲区与 M13–M19 注入

**文件：** `AnimProbe.kt`、`AnimAssertions2.kt`、`AnimAssertions3.kt`、`MatrixTest.kt`、`MotionHarness.kt`、`InjectionSelfCheckTest.kt`。

- [ ] 落实 A12–A21：同步、闪烁、抖动、尾部、页面稳定、文字配对、非参与像素、按压反馈、空白帧、二次进入、长名交接；每条输出样本数。
- [ ] 增加 M13 提前显示二次进入静态封面→A21；M14 无配对歌手名也飞→A17；M15 无关封面 alpha=0 五帧→A18；M16 整页隐藏一帧→A20；M17 文字晚三帧→A12；M18 点击阴影条→A19；M19 退出顶栏标题消失十帧→A16。
- [ ] M1–M10 继续逐一注入并确认被对应断言抓住；M11/M12/M20 也不能回退。每行报告“注入开启红、注入关闭绿、样本数”。
- [ ] 把 D5 的“E12 入口不存在”改为实际走 `e12_albumArtistName`。鬼影检查必须记录**源端截图/可见性和飞行层**，不能只靠卸载源页后的总像素猜；没有区分能力时先补探针或保留可辨源端，不改生产代码。
- [ ] 给 E12 写真淡入、E13 下层页面 id、非飞行内容 alpha/时序增加探针和像素断言，使当前三张已看图问题都能自动变红：写真 `p≈0.01` 整块出现、返回透出音乐库、歌手页内容慢淡。
- [ ] 给 D6/D7/D8/D10 建独立可红用例；D10 同一路径分别顶部返回、系统返回、点当前底栏标签，样本数分别报告。
- [ ] 运行全部注入自检和缺陷用例，保存修前红证据，提交 `test(anim): 补齐时序配对与嵌套返回检测`。

## 任务 4：E2 首页「我的喜欢」固定爱心接入统一飞行

**这是用户明确纠正过的判断：固定爱心就是用户可见的真实封面源。旧注释“没有封面级源元素”是错的，不能修改测试为不飞。**

**文件：** `HomeScreen.kt`、`MainViewModel.kt`、`AppRoot.kt`；测试用 `MatrixTest.kt` 的 `e2_homePlaylist`。

- [ ] 先跑 `e2_homePlaylist`，保留当前 A23/A24 进入和退出均红的日志与联系表。
- [ ] 以 `home-shortcut-p3` 为业务 id，统一用现有 `homeCoverKey()` 生成 key。给 `HomeScreen.kt:294` 的 52dp `Box` 无条件登记 `boundsInRoot()` 到 `flightSrcRects`；点击帧就要存在，不能只在点击后临时记录。
- [ ] 爱心视觉块在 `detailCoverHiddenKey == homeCoverKey("home-shortcut-p3")` 时隐藏静态源，文字仍用现有 `srcTitleAnchors/detailTextHiddenKey` 协议；飞行结束后同帧恢复，不能留下空块。
- [ ] 把爱心块绘制提取为源端与 AppRoot 飞行层共用的 composable，保持 52dp 方块、圆角/背景、`Caprasimo` 爱心字形及颜色完全一致。不要用 emoji/另一套字体重画，也不要截屏位图代替可组合绘制。

```kotlin
@Composable
fun FavoriteShortcutArtwork(modifier: Modifier = Modifier) {
    // 直接迁移 HomeScreen 现有 52dp Box + Caprasimo "♥" 绘制；
    // 调用方只负责尺寸插值，函数内部不得另开动画。
}
```

- [ ] `openHomePlaylistDetail("p3")` 提供与首页专辑相同的 flightKey、源 rect 和封面类型；AppRoot 根据这个固定封面描述绘制飞行层，不为 E2 写独立时钟。我的喜欢属于固定爱心封面，源端与详情头图使用同一视觉，不在中途换成另一张图。
- [ ] 退出时在当前首页重新解析同 id 源 rect；源存在就飞回，滚出屏幕使用真实屏外 rect，源不存在才走规格允许的整页淡出。
- [ ] 同用例进入、退出、X2、二次进入全绿；A17 确认只飞实际配对文字，A21 任意帧同 id 爱心块最多一份。
- [ ] 全矩阵与注入回归后提交 `fix(anim): 我的喜欢固定爱心接入统一封面飞行`。

## 任务 5：D2 首页起飞闪回与双封面

**文件：** `AppRoot.kt`、`HomeScreen.kt`、`LibraryScreen.kt` 中仍参与同一路径的 shared modifier；测试 `d2_enterNoFlashNoStall`。

- [ ] 使用 `retry-evidence/D2_contact.png` 和重新录制的原始帧定位 frame 8–11 源端未隐藏、frame 13 尖峰分别来自哪一层；同时打印源静态 alpha、飞行层 rect、终态静态 alpha。
- [ ] 最小修复为同一帧的源隐藏→飞行接管→终态隐藏，不再新增延迟或第二动画。若仍是 shared overlay 绕过 `graphicsLayer.alpha`，按首页已验证结论移除该入口旧 shared modifier，而不是再叠一层遮罩。
- [ ] 保持点击到起飞 ≤2 帧，A13 无尖峰、A20 无空白、A21 无叠影；修后连续二次进入不回退。
- [ ] 全量回归后提交 `fix(anim): 首页起飞同帧交接封面消除闪回`。

## 任务 6：D4 非参与封面与文字保持像素恒定

**文件：** 实际根因所在的 `HomeScreen.kt` / `LibraryScreen.kt` / `AppRoot.kt`，图片加载调用只改转场状态影响，不改封面渲染算法；测试 `d4_exitOtherCoverStatic`、A18、M15。

- [ ] 从 frame 72 起逐帧记录非参与封面 composable 是否 disposal、图片 request key 是否改变、alpha/visibility 是否被错误共用。联系表 `retry-evidence/D4_contact.png` 可见相邻品红封面在返回段重新淡入。
- [ ] 只修转场状态错误波及的节点：非参与卡保持同一 composition、同一图片请求和 alpha=1；禁止用延迟隐藏、预载全部封面或关闭真实异步加载链规避。
- [ ] A18 全程非参与区域像素恒定，M15 注入必须红；E1/E2/E3/E4/E11 退出与 X2 不得回退。
- [ ] 提交 `fix(anim): 退出转场不再重载非参与封面`。

## 任务 7：D3/D6 长名连续插值与同帧交接

**文件：** `AppRoot.kt` 的 `TextFlyer`、`LibraryScreen.kt` 的真实标题样式与测量；测试 `a11_longNameFlight`、`a11_shortNameFlight`、`d3_titleFontNoJump`、A11/A12/A14/A15。

- [ ] 先用现有 E12 字号探针复现约 25.39sp→30sp 的单帧突变，并加入“任意相邻帧字号差与参考插值差 ≤0.3sp”的红断言；长名短名都必须有非零交接样本。
- [ ] 终态标题用与真实 Text 完全相同的 `TextStyle`、宽度约束和换行参数只测一次；从该测量得到行段、尾部与省略号，不在飞行中改约束。
- [ ] 删除尾部窗口内强制终态字号的跳变逻辑，但不能只删代码：用连续 sp 插值 + 同一测量结果解决接缝，首尾帧像素交接满足 A11。不要用 scale 补偿。
- [ ] 封面与所有文字首运动帧差 ≤1、逐帧进度差 ≤0.02；尾部位置全程不变，省略号和尾部按 R5 窗口反向对称。
- [ ] 长短名进入/退出、E12 歌手名和全部文字配对用例绿后，提交 `fix(anim): 长名飞行按真实排版连续插值交接`。

## 任务 8：E12/E13 嵌套页面保真与退出编排

**文件：** `MainViewModel.kt`、`AppRoot.kt`、`LibraryScreen.kt`；测试 `e12_albumArtistName`、D5、E13、A16。

- [ ] 先跑任务 3 新断言，确认写真早现、透出音乐库、内容慢淡三项自动红；保留 `retry-e12` 对照，不重复误判双名或最终缺少 Dirty Moss。
- [ ] 扩展 `AppRoot.kt:4827` 的下层详情渲染，使 `DetailType.Album` 与 Artist 一样按 `detailBehind` 渲染真实 AlbumDetail，保留下层页面与滚动状态；不要在返回时临时构造一张静态截图。
- [ ] E12 进入只让匹配的专辑歌手名飞行；写真及其余歌手页元素按预览窗口淡入，不得 `p≈0.01` 整块出现。E13 返回歌手名飞回专辑歌手名，底层始终是来时专辑。
- [ ] 用 `FlightClock.sub()` 的进入/退出窗口替换 `artistExitAlpha` 整页慢淡：非飞行元素反序 `0.3d` 快淡、背景按规定延迟淡出。`Staggered` 的独立 `Animatable` 必须接收统一进度或被统一编排替代，不能再自开时钟。
- [ ] `tapArtistAlbumCardReturn()` 仅对来时同 id 专辑返回，点其他专辑不动作；返回后来时专辑页内容、滚动位置与进入前一致。
- [ ] 顶部返回、系统返回、来时专辑卡三种路径都验证；A16 顶栏标题不闪灭，D5 无晚到鬼影。
- [ ] 全量回归后提交 `fix(anim): 嵌套歌手专辑返回保留下层页面并统一时序`。

## 任务 9：E4/D7 歌单退出复用专辑路径

**文件：** `AppRoot.kt`、`LibraryScreen.kt`、`MainViewModel.kt` 的歌单描述与关闭路径；测试 `e4_libraryPlaylist`、D7、X2-E4。

- [ ] 对进入第 4→5 帧 36px 差先核对探针坐标系、像素 bbox 和真实飞行 rect，保留像素证据；若确为第二绘制层/坐标不一致，修根因，不改 20px 判据。
- [ ] 把歌单与专辑的差异收敛为数据描述（终点布局、圆角、内容），关闭时复用专辑已验证路径；不要恢复 `visible=true` 常驻，也不要新建歌单专用时钟。
- [ ] 验证进入、顶部/系统/底栏退出、X2 屏外起点、二次进入；首帧不得 480→112 瞬缩。
- [ ] 提交 `fix(anim): 歌单详情复用统一专辑飞行动线`。

## 任务 10：E8/E9/E10 播放页接入同一 FlightClock

**文件：** `AppRoot.kt`、`MainViewModel.kt`、播放页仅用于锚点登记的参数传递；测试 E8/E9/E10（无专辑在下与有专辑在下）、对应 X2。

- [ ] 先让任务 2 的非零检测在 `manualProgress` 独立时钟与封面飞行路径上变红，保存样本数。
- [ ] 把 `manualStart/manualProgress` 改为统一 `FlightClock` 的相位和 `p(t)`；播放页只提供封面/歌名/歌手名起点描述，不保留独立 `animateFloatAsState`。
- [ ] E8 封面、E9 歌名进专辑并定位；E10 只飞匹配的歌手名，不伪造封面。返回时下层有专辑且文字匹配则飞回，否则按规格整体淡出。
- [ ] 不改 `PlayerScreen.kt` 的封面渲染和 PaletteExtractor；滚动出视野后用真实屏外起点，不能因元素回收就错误判为“不存在”。
- [ ] 每条断言非零样本，X2 不再用全 `n=0` 的绿通过；提交 `refactor(anim): 播放页转场接入统一时钟与起点描述`。

## 任务 11：文字配对、歌手页滚动与特殊夹具

**文件：** `LibraryScreen.kt`、`AppRoot.kt`、`MainViewModel.kt`、相关歌手页 composable；测试 A7/A8/A17、E5/E6/E10/E12。

- [ ] 为“联合出品”写红：起点文字与歌手名不同则不飞，不能按 id 强飞；为搜索专辑写红：两个匹配文字必须同帧飞；为歌手页专辑卡写红：不多飞歌手名。
- [ ] 无写真与有写真共用同一 ArtistDetail，只缺图片数据，不建立另一套转场实现。
- [ ] 按任务书公式实现滚动 p=滚动距离/200 的写真、名字、顶栏、按钮和返回键联动；用固定滚动距离逐帧断言 p 和 alpha，不用观感描述。
- [ ] 合集《趣味小常识》在九维歌手页可见，并验证 E11 专辑栏进入退出。
- [ ] 提交 `feat(anim): 补齐歌手页滚动联动与文字配对规则`。

## 任务 12：D8 按压反馈与 D9/D10 底栏/返回方式

**文件：** 卡片 clickable 所在 `HomeScreen.kt`、`LibraryScreen.kt`、搜索/歌手页卡片及 `AppRoot.kt`；测试 D8/D9/D10、A19。

- [ ] 先让 M18 和真实点击前三帧变红；只移除专辑/歌单/歌手卡片名字和歌手区域的灰色按压阴影条，保留轨迹列表行反馈。
- [ ] 验证底栏切页时详情随页面平移，结束后在屏外重置；三页切换不经过中间页，点当前页标签=返回。
- [ ] D10 三种退出方式逐一跑 E1–E13 适用入口，不只测状态值；像素与探针都检查无残留。
- [ ] 提交 `fix(anim): 统一卡片按压与详情退出行为`。

## 任务 13：清除残余第二转场引擎

**文件：** `AppRoot.kt`、`LibraryScreen.kt`、`HomeScreen.kt`、搜索结果相关 composable、`FlightClock.kt`。

- [ ] 搜索 `sharedElementWithCallerManagedVisibility`、`sharedBounds`、`animateFloatAsState`、`Animatable`、`withFrameNanos`，逐项分类。转场进度只能来自 FlightClock；非转场 UI 动画不属于本任务，不要扩大重构。
- [ ] 每移除一条旧路径，先有其导致叠影/独立时序的红证据，再跑对应入口。删除“保留到三类入口迁移完成”的临时 shared 代码，不保留不可达兼容分支。
- [ ] 输出统一引擎审计表：E1–E13、X2、二次进入的起点描述、时钟、绘制层、源/终点隐藏 key；任何入口仍有独立时钟都记未完成。
- [ ] 提交 `refactor(anim): 移除已迁移入口的旧共享元素转场`。

## 任务 14：E11 返回页原样恢复

**文件：** 由逐像素与探针定位到的真实状态源，预计涉及 `LibraryScreen.kt` / `AppRoot.kt`；测试 `e11_artistAlbumRail`、X2-E11。

- [ ] 以 `retry-evidence/E11_diff_mask.png` 为基线，分别测量顶栏标题、热门文字、展开按钮、专辑栏标题、专辑卡描边的颜色/alpha/字号/布局，找出进入前与退出后的状态差；不得统一加容差。
- [ ] 若是转场 alpha、局部样式或滚动状态未恢复，修复对应状态复位；若是异步图片二次解码，沿用真实加载链修缓存/请求稳定性，不能用 Compose 色块替代。
- [ ] 修复后进入前与退出末帧差 ≤原 1% 阈值，A16/A18 全程满足，原 E11 进入绿不回退。
- [ ] 提交 `fix(anim): 专辑返回后完整恢复歌手页视觉状态`。

## 任务 15：真实曲库与全入口最终回归

**文件：** 只更新测试和证据；若发现新产品缺陷，返回对应任务按红灯流程修，不在这里捆绑无测试修复。

- [ ] 在模拟器真实曲库跑歌手页→专辑进入退出并保存联系表；夹具缺失不等于入口不存在。E7 若应用确实不存在，给代码位置证据；存在则必须测。
- [ ] 跑 E1–E13 的进入、退出、X2、二次进入，D1–D10，A1–A21，M1–M19。每条 MATRIX 行带样本数，0 样本不能进入“通过”列。
- [ ] 生成“入口×文字配对预期 vs 实际”表，特别覆盖 E2 爱心、E6 搜索、E11 专辑栏、E12 联合出品和 E10 两种下层状态。
- [ ] 全部已完成项重复跑一次，排除只靠顺序/缓存通过的假绿；发现回退就回到缺陷任务，不继续出包。

## 任务 16：报告、构建与提交收尾

**文件：** `tmp-animshots/REPORT3.md`、`tmp-animshots/PROGRESS.md`。

- [ ] REPORT3 只按任务书三样写：D1–D10 红灯先行表；M1–M19 与全入口/配对全量重跑；统一引擎审计、提交号、剩余红点、未完成项。
- [ ] 写明与 HTML 的每一处差异及理由；卡顿、掉帧、手感统一“待用户真机验收”。
- [ ] 执行：

```powershell
.\gradlew.bat assembleDebug
if ($LASTEXITCODE -ne 0) { throw "assembleDebug failed: $LASTEXITCODE" }
git status --short
```

- [ ] 检查没有 build 产物、临时 PNG、日志或 node_modules 被暂存；按语义提交剩余代码与测试，不 push。

## 任务 17：最终 release 验收包（仅全部绿后）

只有全部计划项完成且用户需要验收包时执行。不要用 debug 冒充装机包。

```powershell
.\gradlew.bat assembleRelease
if ($LASTEXITCODE -ne 0) { throw "assembleRelease failed: $LASTEXITCODE" }
$apk = "app\build\outputs\apk\release\app-release.apk"
$out = "PickUpMusic-v1.5.0-main5.apk"
Copy-Item $apk $out -Force
Get-FileHash $out -Algorithm SHA256
git rev-parse HEAD
```

- [ ] 在模拟器卸载重装 release、授予 `READ_MEDIA_AUDIO`、等待“扫描完成”，再抽测 E2 固定爱心、E11、E12/E13、播放页和二次进入。不要在用户手机执行 connected test。
- [ ] 汇报绝对 APK 路径、字节数、sha256、提交号、工作目录；设备包哈希必须与本地一致。
- [ ] 未经用户明确发布确认，不打 tag、不建 GitHub Release、不 push。

## 18. 执行完成判定

只有同时满足以下条件才可写“完成”：

- 所有适用入口和断言有非零样本，红绿可由注入反向证明；不存在用“设计如此”代替逐帧数据。
- E1–E13、X2、D1–D10、A1–A21、M1–M19 全部有最终结果；不适用项有代码证据而不是夹具缺失。
- 所有入口只剩一个 FlightClock 和一个飞行绘制层，源/终点同帧交接，二次进入无残留。
- 全量回归无回退，debug 构建绿；最终 release 与设备哈希核对完成。
- 报告如实保留未解决项，卡顿/手感没有越权宣称。

若某阶段被确凿技术原因卡死，停止并写清最小复现、完整栈、已排除假设和最后一份红证据；不要硬编绿，也不要连续叠加多个未验证修复。
