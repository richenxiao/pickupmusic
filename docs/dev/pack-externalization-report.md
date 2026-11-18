# Kuromoji 词典 / UVR 伴唱模型外置化 —— 开发报告

- 工作目录：`E:\Software\AndroidPhone\pickupmusic-main`
- 分支 / 基线：`anim/home`（HEAD `9452138`，工作区改动未提交）
- 关联设计文档：`docs/dev/pack-state-v1.md`（代码事实与冲突记录；与代码冲突处以代码为准）

---

## 1. 修改文件

### 新增

| 文件 | 作用 |
| --- | --- |
| `data/pack/PackFiles.kt` | sha256、目录字节统计、递归删除、验证后目录原子替换（失败回滚） |
| `data/pack/PackFetcher.kt` | 通用外置包下载：多源重试、Range 探测、4 段并发、段内续传、整包 sha256 |
| `data/kuromoji/KuromojiPackManager.kt` | Kuromoji 包唯一状态写者（状态机 / 持久化 / 启动对账 / 下载 / 删除） |
| `data/kuromoji/KuromojiPackEngine.kt` | 外置词典 Tokenizer 持有与加载、请求闸门、在途等待、release |
| `app/src/test/.../JvmKuromojiEngine.kt` | JVM 单测专用引擎（test classpath 上仍有 jar，允许直接 `Tokenizer()`） |

### 修改

| 文件 | 改动 |
| --- | --- |
| `app/build.gradle.kts` | 移除 `.karaoke/bundled` assets；APK 排除 `com/atilika/kuromoji/ipadic/*.bin` |
| `data/lyrics/FuriganaTokenizer.kt` | 不再默认构造 `Tokenizer()`；统一走 provider；无词典时几何分段后仍套 evidence/Override |
| `data/karaoke/MdxModel.kt` | 9482 `bundled=false`（字段保留为兼容，不再用于可用性判断） |
| `data/karaoke/KaraokeModelStore.kt` | 新增 `.verified` 标记、`isVerified`；`ensure` 只接受尺寸+sha256 通过；删除标记 |
| `spike/karaoke/KaraokeStemRunner.kt` | 只从安装目录取已验证模型；缺模型时给人话错误 |
| `spike/karaoke/KaraokeCacheJob.kt` | 分离结束/缓存命中路径关闭 ORT Session |
| `MainViewModel.kt` | 新增 `FilesView.FuriganaManage`、`kuromojiPack`；伴唱模型完整性后台校验；未安装时入口提示 |
| `ui/screens/SettingsScreens.kt` | 歌词本两个开关合并为「振假名管理」入口；新增 `FuriganaManageScreen` |
| `ui/screens/LibraryScreen.kt` | 附：歌手页主播放键起播曲改为热度最高（`heatCountFor` 最大） |
| `androidTest/FuriganaR8InstrumentedTest.kt` | 适配外置词典：先确保安装，再断言分词；新增无词典降级断言 |
| `test/FuriganaTokenizerTest.kt`、`FuriganaPipelineTest.kt` | 显式注入 JVM 引擎；新增 4 条“无引擎仍走 evidence/Override”回归 |

---

## 2. Kuromoji 架构与生命周期

- 词典来源：官方 Maven `kuromoji-ipadic-0.9.0.jar`（13,343,016 B，sha256 `24909f…e0b6`）。
- 安装目录：`filesDir/kuromoji-ipadic/`，只含 8 个 `.bin`（合计 33,426,790 B）。
- 暂存：`filesDir/kuromoji-ipadic.staging/`；下载分片：`filesDir/pack-downloads/kuromoji/`。
- 状态：`Absent / Downloading / Verifying / Installed / Failed / Damaged / Deleting`，写 SharedPreferences `kuromoji_pack`。
- 启动对账：Downloading→Failed（可重试）；Verifying→重新校验；Deleting→续删；Installed→逐文件尺寸+sha256；未知但目录存在→校验。
- 加载：`KuromojiPackEngine` 内使用自定义 `Tokenizer.Builder.loadDictionaries()`，资源来自安装目录；所有打开的流在 `finally` 关闭。
- 可用闸门：`withTokenizer` 仅在 `canLoad()`（= 状态 Installed 且目录存在）且未被 `blockNewRequests` 时进入；在途数用 `AtomicInteger` 计数。
- 删除顺序：取消并等待下载 → 互斥锁 → `Deleting` → 阻止新请求 → 等在途分词（5s 上限）→ 释放 Tokenizer 引用 → 删除安装/暂存/分片目录 → `Absent` → 恢复请求（无词典自动降级）。
- 资源释放：上游 `Tokenizer` 无 `close()`；文件句柄由 resolver 统一关闭，词表内存靠丢弃引用后 GC 回收。

---

## 3. UVR 伴唱模型外置

- APK 不再打包 `UVR_MDXNET_9482.onnx`；`assets.srcDir("../.karaoke/bundled")` 已移除。
- 安装位置仍是 `filesDir/karaoke-models/`；下载仍走原有 4 段并发 + 断点续传 + 官方 sha256。
- 新增 `.verified` 标记（内容=官方 sha256）：下载成功或首次校验通过后写入；失败/删除时移除。
- `ensure()` 只返回“尺寸 + sha256 都通过”的文件；加载前必校验，不让半截/损坏模型进 ORT。
- 未安装时：
  - 歌词页麦克风入口 → toast「伴唱模型未安装（9482）—— 到「设置 · 播放 · 伴唱」下载后再用」；
  - 分离协程兜底抛同一句人话，UI 显示该文案。
- 分离任务结束（含缓存已完整命中路径）关闭 ORT Session，避免句柄/内存滞留。
- Kuromoji 与 UVR 共用 `PackFiles` / `PackFetcher`，但状态、目录、校验清单、生命周期彼此独立。

---

## 4. 下载 / 校验 / 安装 / 删除流程

1. 探测 Range（206 才分段），失败则单连接。
2. 分段写 `<id>.part0..3`，按已有字节续传；换源保留分片。
3. 拼成 `<id>.download`，长度 + sha256 校验；
4. Kuromoji：从 jar 解压 8 个条目到 staging，逐个校验尺寸+sha256，再校验总字节；
5. `replaceDir`：旧目录改名 `.old` → staging 改名正式目录 → 失败回滚 → 删除 `.old`；
6. 标记 `Installed`（UVR 写 `.verified`）；下载包删除；
7. 删除：状态置 `Deleting` 后先卸运行时，再删目录；失败置 `Failed(deleteFailed)`，UI 给「重试删除」。
8. 取消：立即恢复下载前状态，再取消协程；已写分片保留供续传，不会标记 Installed。

---

## 5. 分词顺序

`几何分段 / 词典 base` → `外部 evidence` → `Song Override`。

- 无词典或分词失败：按汉字/非汉字边界做几何分段（surface/offset 完整、reading 全空），**继续**套 evidence 与 Override，不再 early-return。
- 有词典：原有 JMdict/纠错/Kuromoji 流水线产出 base 段后，同样统一进入 `finishSegments`。
- 最终守卫：所有段 surface 拼接必须等于原行，否则整行退化为无注音单段（宁缺勿错）。

---

## 6. UI 变更

- 设置 → 歌词本：原两行开关替换为入口「振假名管理」（图标 `BookText`，与开关行「あ」区分）。
- 新页 `FuriganaManageScreen`：
  - 顶部保留原两个开关：`日语歌默认开振假名`（`furiganaDefaultOn`）、`日语歌自动校验振假名`（`furiganaAutoVerify`）；key/默认值/业务逻辑不动；两行间分割线按反馈去掉。
  - 下方词典卡片：名称、状态（未安装/下载中 n%/校验中/已安装/下载失败/文件损坏/正在删除）、`安装占用 33.4 MB` 或 `下载包 13.3 MB · 安装后 33.4 MB`、阶段+主机、确定性进度条、错误原因。
  - 操作按状态：下载 / 取消 / 重试 / 重新下载 / 删除（红色二次确认）/ 重试删除。
  - 删除确认文案说明：改为在线获取；无网络显示原文。
- 伴唱界面未改；仅补充模型缺失提示与已验证加载。

---

## 7. 测试与结果

### 单元测试（JVM）

- `./gradlew :app:testDebugUnitTest`：**1357 通过 / 9 跳过 / 0 失败**。
- 新增 4 条外置词典回归：无词典几何拼接；无词典 evidence 生效；Override 覆盖 evidence；Override 不被 early-return 绕过。
- 原有 Kuromoji 真实分词/优先级用例改为显式注入 JVM 引擎，断言口径不变。

### 仪器测试（模拟器 x86_64）

- `am instrument` 运行 `FuriganaR8InstrumentedTest`：**4/4 通过**（含外置词典加载出「音楽」读法、混合行、无词典降级、Gson）。
- 未使用 connected test（防止卸包清数据）。

### 模拟器实机链路（debug）

| 场景 | 结果 |
| --- | --- |
| 未安装启动 + 歌词页 | 正常显示；无读音、无崩溃 |
| 下载 13.3 MB | 进度/阶段真实递增 → 已安装；8 文件共 33.4 MB，下载目录清空 |
| 已安装歌词 | 音楽→おんがく、聴→き、君→きみ 等正常显示 |
| 删除 | 立即 未安装；目录删除；歌词显示原文、无错读 |
| 重新下载 | 已安装；读音恢复 |
| 人为清空 1 个 `.bin` 后重启 | 文件损坏 +「词典文件损坏，请重新下载」+ 重新下载/删除 |
| 重新下载修复 | 已安装，文件恢复正确长度（2586 B） |
| 下载 0.6s 后取消 | 未安装、无安装目录；再次下载成功 |
| 应用重启（已安装） | 对账后仍 已安装 |
| UVR 未安装点麦克风 | toast 提示下载入口 |
| UVR 9482 下载 | 29,704,436 B + `.verified`，状态已下载 |
| 分离运行 | 46/46 块，`manifest.json` `complete:true` |
| APK 检查 | 无 `atilika/kuromoji/ipadic/*.bin`，无 `UVR_MDXNET*.onnx` |

### 附带修复验证

- 歌手页主播放键：种子 51 次播放的「距离」成为热门第一，按钮起播即为「距离」（修复前为列表第一首）。
- 同一验证也确认热门行 `playArtistHot` 未被改动。

---

## 8. 最终 APK

- 路径：`app/build/outputs/apk/release/app-release.apk`
- 大小：**51,691,734 B（约 49.3 MiB）**
- sha256：`dff8f62668269cb68bbddc265212c4d3e509b1e23cbfef4aea0a609288e5ece0`
- ABI：仅 `arm64-v8a`
- 签名：`CN=PickUpMusic`，证书 SHA-256 `9249a0fd2ad2d48dc8528129f70e4c8b971212c2f9b9776ccff2aaf212b801c3`
- 内容证据：`atilika/kuromoji/ipadic` 条目 0；`UVR_MDXNET` 条目 0；`libonnxruntime.so` 仍在（推理库，不是模型）。
- 构建命令：`./gradlew :app:assembleRelease --no-daemon -Dorg.gradle.jvmargs="-Xmx4096m" -Pkotlin.daemon.jvmargs=-Xmx3072m`（本机默认 1.5G/1G 会 GC thrash）。
- 提交号/工作目录见文首；改动未提交。

---

## 9. 未解决风险

1. **网络失败/断网场景未在设备上注入**：取消路径已实测；真实断网失败（保留分片、重试）仅代码审查。未改飞行模式以遵守设备系统设置纪律。
2. **删除与在途识别并发**仅有代码级保护（5s 等待）；未构造“删词典时正好在分词”的设备用例。
3. **Kuromoji 内存释放依赖 GC**：上游无 close API；句柄已关，词表内存回收时机不可控（通常删除后一次 GC 内释放）。
4. **下载源只有 Maven Central 两个域名**；国内可达性依赖用户网络，未加镜像（未使用腾讯系源）。
5. `MdxModel.bundled` 保留为兼容字段，设置页仍有不可达的「已内置」分支，属遗留死分支。
6. 本机 Gradle 默认内存不足，需命令行抬高 Kotlin daemon 堆；尚未改仓库默认值。
7. release 仅 arm64，x86_64 模拟器只能用 debug 验证；签名包未在模拟器安装。

---

## 10. 真机人工检查项

1. 安装 release 包，确认升级后原有开关状态（默认开/自动校验）不变。
2. 设置 → 歌词本 →「振假名管理」：入口图标、页面布局、无多余说明区。
3. 弱网/断网下载词典：观察阶段文字、进度、失败提示；断网重试是否续传；取消后能否再下。
4. 下载完成后播放日语歌：读音正确；删除后无网络时只显示原文，联网时在线链路仍可补读音。
5. 下载过程中退出页面/锁屏/杀进程，重进页面状态是否如实恢复。
6. 删除词典后立刻进歌词页，确认无崩溃、无短暂错读；重新下载后读音恢复。
7. 伴唱：未下载时点麦克风提示是否正确；下载 9482 后首次分离能否出伴奏；删除模型后再点是否再次提示。
8. 边下载模型边播放/切歌，确认播放与歌词页不受影响。