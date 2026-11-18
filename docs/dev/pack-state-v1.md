# 包状态机制 v1（PackState / Lease / Capability）

> 基线：`feature/furigana-llm-assist` @ `f223c6a`（2026-11-17 工作区）。
> 本文只做事实调查与设计，不包含代码改动。行号以该基线为准。
> 目标：日语词典（Kuromoji/ipadic）与伴唱模型（UVR_MDXNET_9482.onnx）改为
> “默认搭载/按需下载 + 可删除”，并把散落的“包在不在”判断收敛到唯一写者。
>
> **v1.1 补充（2026-11-17，按拍板修正）**：新增「振假名管理」子页设计；
> 两个原有开关上移到该页顶部且存储/默认值/逻辑不变；本地词典区参考伴唱模型管理页；
> 不新增在线识别说明区；伴唱管理界面保持不变，只预留 PackManager 接入。

---

## 一、代码事实

### 1. Kuromoji 的使用面与无词典降级

**引擎与主链路**
- `app/src/main/java/com/shiyin/music/data/lyrics/FuriganaTokenizer.kt:26-35` —
  `KuromojiEngine` 是唯一封装 `com.atilika.kuromoji.ipadic.Tokenizer` 的地方；
  `:27` 进程级 `by lazy { Tokenizer() }`，`:24` 注释：冷启动约 0.45s，必须在后台线程首次触发。
- `app/src/main/java/com/shiyin/music/data/lyrics/FuriganaTokenizer.kt:55-57` —
  `FuriganaTokenizer.engine = KuromojiEngine`（单例，无注入点）。
- `app/src/main/java/com/shiyin/music/ui/screens/LyricsScreen.kt:240-245` —
  歌词本 `produceState` 在 `Dispatchers.Default` 调 `vm.furiganaSegmentsFor(ly)`。
- `app/src/main/java/com/shiyin/music/MainViewModel.kt:8676-8707` — `furiganaSegmentsFor`
  逐行调用 `FuriganaTokenizer.toSegments`；`:8693-8696` 元数据行传全 null 词典，
  `:8698-8704` 正常行传 Override/evidence/纠错表/JMdict。
- `app/src/main/java/com/shiyin/music/MainViewModel.kt:9254-9257` —
  UtaTen evidence 落库后重新分词（`ensureFuriganaEvidenceLocked`，IO 线程见 `:9167`）。
- `app/src/main/java/com/shiyin/music/data/furigana/FuriganaLlmAssist.kt:44,110` —
  只复用 `FuriganaTokenizer.isKanji` / `isValidKanaReading`，本身不触发分词。
- 测试：`app/src/test/java/com/shiyin/music/data/lyrics/FuriganaTokenizerTest.kt:28`
  直接 `Tokenizer()`；`FuriganaPipelineTest.kt:39`；`app/src/androidTest/java/com/shiyin/music/FuriganaR8InstrumentedTest.kt:26,44`。

**其它功能并不使用 Kuromoji（重要）**
- 罗马音：`app/src/main/java/com/shiyin/music/data/search/KanaRomaji.kt:18-113` 是纯假名查表；
  唯一调用 `FuzzySearch.kt:310-316`。`KanaRomaji.kt:11-12` 明确“汉字歌名的罗马字查询
  要等读音索引（Kuromoji）接入，本版不做”。
- 搜索：`ui/screens/SearchScreen.kt:76-78`（组合期主线程）与
  `MainViewModel.kt:4791-4794`（Agent `searchTracks`）都走 `FuzzySearch.search`，无词典。
- 音乐库排序：`MainViewModel.kt:3646-3652` 用 `Collator.getInstance(Locale.CHINESE)`
  按 `title` 排序；全仓无 `sortKey`/读音键。
- Agent/对话：`data/ai` 下无 Kuromoji 调用；`AlbumSortSkill.kt:1-19` 走 Tavily+LLM。
- 结论：**Kuromoji 的唯一真实业务用途是“歌词本全屏页的日语振假名”。**
  删除词典不影响排序/搜索/罗马音/Agent；只影响歌词注音与依赖注音的 LLM 缺口层。

**无词典/加载失败时的降级**
- `FuriganaTokenizer.kt:27,29` — `Tokenizer()` 构造虽在 `lazy` 里，但访问发生在
  `try { tokenizer.tokenize(text) }` 内，构造与分词异常都被 `catch (Throwable)` 吞掉并
  返回 null；lazy 失败不缓存，下次会重试。
- `FuriganaTokenizer.kt:84` — `engine.tokenize(line) ?: return listOf(RubySegment(line, null, 0))`，
  整行退化为“无 reading 单段”，不抛异常。
- `FuriganaTokenizer.kt:84` 的早退发生在覆盖/evidence 应用（`:160-182`）之前 ⇒
  词典缺失时外站 evidence 与 Song Override 也不会被应用。
- `FuriganaTokenizer.kt:140,153` — 送假名拆分失败只把该段 reading 置 null。
- `data/furigana/JMdictReadingDictionary.kt:50-82` — assets 读取/解析异常被吞，词典保持 null；
  `:38` `readings()` 返回 null，上游视为“未收录”。
- `MainViewModel.kt:2789-2791` — JMdict 启动时后台加载，失败静默，仍 `bumpFuriganaRevision()`。
- `MainViewModel.kt:8685-8688`、`:8678-8680` — evidence/Override 读库异常转空集合。
- `LyricsScreen.kt:218-220,241` — 无假名（`hasKana=false`）直接 `emptyList()`，根本不分词。
- `app/src/androidTest/java/com/shiyin/music/FuriganaR8InstrumentedTest.kt:13-15` —
  测试已把“tokenize 异常被吞 → 单段无 reading”写成预期行为。

**开关与存储**
- `data/SettingsStore.kt:84-88` — 键 `furigana_default_on`、`furigana_auto_verify`；
  `:177-180,256-257` 默认均为 true；`:356-357` setter；`:579-580` 纳入备份。
- `MainViewModel.kt:761-764` 字段；`:2677-2678` 读取；`:7144-7145` 写回。
- `ui/screens/SettingsScreens.kt:1761-1766` — 设置页两个开关。
- 每曲手动记忆仅内存：`MainViewModel.kt:275-285`，切歌清空 `:6072-6073`；
  `LyricsScreen.kt:232-237` 初始状态、`:1314-1315`「あ」按钮。

**打包、加载与运行期卸载（2026-11-17 实测 + 字节码核验）**
- 依赖：`app/build.gradle.kts:231-234` — `com.atilika.kuromoji:kuromoji-ipadic:0.9.0`，
  纯 Java、无 so/JNI/网络；`app/build.gradle.kts:77-80`、`app/proguard-rules.pro:10,23-27`
  对 `com.atilika.kuromoji.**` 整体 keep（反射/字符串名加载）。
- JAR 实测：`kuromoji-ipadic-0.9.0.jar` 共 33,467,827 B；词典是 8 个 APK 根目录资源
  （`com/atilika/kuromoji/ipadic/*.bin`）：
  - **解压后总计 33,426,790 B（31.88 MiB）**：tokenInfoDictionary 9.41MB、
    tokenInfoFeaturesMap 8.99MB、doubleArrayTrie 5.65MB、tokenInfoTargetMap 5.51MB、
    connectionCosts 3.46MB、characterDefinitions 0.40MB、其余两个 <3KB；
  - **APK 内 Deflate 后总计 13,324,082 B（12.71 MiB）**——需求里的“约 13.2MB”
    对应的是 APK 压缩后占用；**解压到手机上的实际安装大小是 33.4MB**。
- 加载方式（`javap -c` 核验）：`com.atilika.kuromoji.ipadic.Tokenizer.Builder.loadDictionaries()`
  内**硬编码** `new SimpleResourceResolver(getClass().getClassLoader())` 并写入 `resolver` 字段，
  随后用该 resolver 构造 DoubleArrayTrie/ConnectionCosts/TokenInfoDictionary/UnknownDictionary；
  `TokenizerBase.configure()` 通过虚调用执行 `builder.loadDictionaries()`。
  ⇒ 无公开的“词典路径”API；要换数据源只能**继承 Builder 并 override `loadDictionaries()`**
  （字段 protected，可行），或换自定义 ClassLoader。直接 `setResolver` 会在 build 时被覆盖。
- 运行期卸载：`TokenizerBase` **没有 `close()`**，也没有释放字典的方法；
  当前 `KuromojiEngine` 是 Kotlin `object` + `by lazy` 单例，构造后无法重置。
  “卸载”只能做成“丢掉 tokenizer 引用 + GC”：需要改成可置空的持有器（见 §2.10），
  且必须先拒绝新的分词请求、等在用任务结束后再置空；类定义本身仍在内存（数据可回收）。
- 结论：**当前形态无法通过运行期状态真正删除 APK 里的 13.3MB**；
  可以做到“删除解压副本 + 禁用 + 内存实例回收”。要真正省包体，必须把 8 个 `.bin`
  从 classpath 移出，改为 asset/下载包（见 §2.10 与 §四 C1/C11）。
- JMdict 是独立资产 `app/src/main/assets/furigana/jmdict_furigana_derived.json`
  （实测 784,839 B，约 768KB）；`JMdictReadingDictionary.kt:54` 用 `assets.open(...)` 读取。
  代码注释称“~200KB gzip”与实际不符；CC BY-SA 许可文件在 `tools/jmdict-build/LICENSE-derivative.md`，
  不在 assets 目录，与 `JMdictReadingDictionary.kt:27-28` 注释所述位置不一致。

### 2. “网站获取振假名”（UtaTen）链路与失败处理

- 触发：`LyricsScreen.kt:261-263` — 条件 `furiganaOn && hasKana && vm.furiganaAutoVerify && vm.lyricsOn`
  调 `vm.ensureFuriganaEvidence()`。
- 调度：`MainViewModel.kt:9151-9174` — in-flight 去重（`:9159`），
  `viewModelScope.launch(Dispatchers.IO)`（`:9167`）；`force` 手动重跑见 `LyricsMorphOverlay.kt:402`。
- 主体：`MainViewModel.kt:9176-9234` — 先读 evidence（`:9185-9187`），未完成则
  `UtaTenProvider().resolve(title, artist, localLines)`（`:9196-9197`）；元数据行剔除
  （`:9200`）；构造 `ExternalReadingEvidenceEntity`（`:9201-9207`）；`upsertEvidenceRetry`（`:9209`）。
- 网络：`data/furigana/external/UtaTenProvider.kt:33-80`；搜索 URL `:106-117`
  （`utaten.com/search/...`，取第一个 `/lyric/<id>`）；HTTP `:119-141`，
  `HttpURLConnection`，10s connect/10s read（`:129-130`），UA+Referer，重定向跟随。
- 重试：`UtaTenProvider.kt:88-103` — 每阶段失败（异常或返回 null）间隔 800ms 再试一次；
  `CancellationException` 原样上抛。
- 解析/对齐：`UtaTenParser.kt:21-61` 只抓 `class="hiragana"` 的 rb/rt；
  `LyricAligner.kt:6-15,32-` 逐行归一化编辑距离，阈值 0.25。
- 落库：`data/db/AppDatabase.kt:397-413` — 表 `external_reading_evidence`，
  主键 `mediaId,lyricsHash,lineIndex,charStart`；应用在 `FuriganaTokenizer.kt:160-182`。
- 失败：`MainViewModel.kt:9214-9233` — 负缓存 TTL：NO_MATCH 7 天、
  NO_FURIGANA `Long.MAX_VALUE/4`、其余 6 小时；`Reason.NETWORK` 见 `UtaTenProvider.kt:47,56,58`。
- 无歌词/未收录：`MainViewModel.kt:9152` 无 `currentLyrics` 直接 return；
  `UtaTenProvider.kt:49` NO_MATCH、`:62` NO_FURIGANA。
- LLM 兜底层：`MainViewModel.kt:9236-9342`（prompt `:9278`，`LlmClient.call(callSec=45, retries=0)`
  `:9283-9286`，写库失败提示 `:9334-9336`）。
- 刷新：`MainViewModel.kt:9344-9351` 更新 `furiganaAssistStatus` 并 `bumpFuriganaRevision()`，
  触发 `LyricsScreen.kt:240` 的 `produceState` 重算；清缓存 `MainViewModel.kt:9124-9135`。
- 合规：`UtaTenProvider.kt:19-20` 注明 UtaTen 利用规约通常禁止自动抓取。

### 3. UVR 模型的使用面、ORT 会话与分离缓存

**入口**
- 歌词页麦克风：`LyricsScreen.kt:1292` → `MainViewModel.toggleKaraoke()`（`:7088-7096`）
  → `selectKaraokeMix(2)`（`:644-685`）→ `startKaraokeSeparation`（`:688-728`）
  → `KaraokeCacheJob.start`（`spike/karaoke/KaraokeCacheJob.kt:42-124`）。
- 播放页「伴唱」面板：`AppRoot.kt:3855,3872` 两处都调 `vm.selectKaraokeMix(it)`。
- 模型选择：`MainViewModel.kt:702` 取设置项 `MdxModel.byId(karaokeModelId)`；`:689`
  只挡正式路径重入。
- 调试指令：`MainViewModel.kt:2532-2544` `sep`（硬编码 `M9482`，走 `KaraokeStemRunner.run`），
  `:2578-2590` `kplay`，`:2594-2631` `seed`（不跑模型）。
- Agent 工具：`data/ai` 全目录无 karaoke/UVR/Mdx 调用，Agent 不触发模型。
- 批处理：仓库内唯一“批量灌缓存”实现是 `KaraokeCacheJob`，唯一业务调用点是
  `MainViewModel.kt:698`；全仓无 WorkManager（注释见 `MainViewModel.kt:8401`）。
- 导出分轨：`spike/karaoke/KaraokeStemRunner.kt:64-200`；仅 `DebugExport.ENABLED` 时把
  整首 WAV 写外部 `Download/PickUpMusic-debug`（`:112-125`，开关 `DebugExport.kt:75`）。

**模型文件路径与判据**
- `KaraokeStemRunner.kt:216-224` — `ensureModelFile` → `KaraokeModelStore.ensure`；
  失败抛 `IllegalStateException`（给用户的人话）。
- `data/karaoke/KaraokeModelStore.kt:34` — `filesDir/karaoke-models/<assetName>`（不是 cacheDir）。
- `KaraokeCacheJob.kt:67` — 模型路径同样经 `ensureModelFile`。

**ORT 会话加载/释放**
- `KaraokeCacheJob.kt:68-71` — `OrtEnvironment.getEnvironment()` + `SessionOptions` +
  `env.createSession(path, opts)`；**该文件内没有任何 `session.close()`**，会话随任务协程结束
  继续存活到进程退出（`Handle` 只存 `key/dir/job`，见 `:35`）。
- `KaraokeStemRunner.kt:85,105,190` — 可空持有 session，`finally { runCatching { session?.close() } }`，
  取消/异常路径也会关；这是目前唯一正确的生命周期。
- `spike/karaoke/KaraokeP0Probe.kt:59-60,125` — 创建会话，只在成功尾部关闭（非 finally，
  创建后异常会泄漏）；仅 androidTest 调用（`OrtDeviceProbeTest.kt:25`），main 无调用者。
- `data/karaoke/MdxSeparator.kt:24-27,151`、`SeparationJob.kt:22-27` — 只注入 `env/session`，
  不持有所有权；每次推理 `OnnxTensor.use`、`session.run().use`。
- 全仓无长生命周期 session 单例；`OrtEnvironment` 是进程级单例，全仓无 close。
- 取消路径：`MainViewModel.kt:7107-7121` `stopKaraoke` 只 `karaokeJob?.job?.cancel()`；
  `KaraokeCacheJob` 无 finally ⇒ 取消不释放会话，也不能安全删模型文件。
- 并发：`MainViewModel.kt:2541` 调试 `sep` 不检查 `karaokeJob`，可与正式分离同时存在。

**分离结果缓存**
- 根目录：`data/karaoke/StemCache.kt:57-58` — `filesDir/pickup/accompaniment-cache`（内部存储）。
- 目录层级：`StemCache.kt:109-127` — `<指纹-r采样率-c声道-n帧数>/<modelId>/<modelVersion>-e<engineVersion>`；
  键 `SourceKey(fingerprint, sampleRate, channels, totalFrames)`。
- 版本：`StemCache.kt:55` `ENGINE_VERSION = 4`；`KaraokeCacheJob.kt:33` `MODEL_VERSION = "1"`。
- 内容：`StemCache.kt:16-19,129-131` — 原始 int16 交错立体声 PCM，一块一文件 `c%05d.pcm`，
  `.tmp` 原子 rename；大小 = 帧数 × 4 字节（`:199`），无 WAV/M4A 封装。
- manifest：`StemCache.kt:243-285`，字段含 complete/genSize/totalChunks/srcRate/srcFrames/lastAccess。
- 命中：`StemCache.kt:161-165` — manifest 可解析且 `complete && totalChunks > 0`；
  块完成状态只按文件存在判断（`:167`）。
- 淘汰：`StemCache.kt:287-290` 目录 mtime 作 LRU；`StemRetention.kt:66-87`
  曲目数与总 MB 双上限；真正接线在 `MainViewModel.kt:514-535`（`:722` 产出后）。
- 清理：`StemCache.kt:308-315` 全清、`:329-346` 旧引擎版本、`:387-395` `.tmp`。
- 会话级快路径：`KaraokeReadyCache.kt:22-56`，读点 `MainViewModel.kt:664`；
  取消/回原曲有意保留（`:7112`），换曲才清。
- `KaraokeCacheJob.kt:52` 解码临时文件 `cacheDir/karaoke_src.pcm` **未见删除**
  （对比 `KaraokeStemRunner.kt:191` 有 `tmp.delete()`）。

### 4. 现有“包是否存在”判断的散点

- `data/karaoke/MdxModel.kt:19` — 静态字段 `bundled`（是否进 APK），`:50/:64/:80`
  分别 true/false/false；`:125` `default()` 恒为 M9482；`:127` `byId` 非法值回落默认。
- `data/karaoke/KaraokeModelStore.kt:37-40` — `isInstalled = 文件在 && 长度 == sizeBytes`（**只看尺寸**）。
- `KaraokeModelStore.kt:43-46` — `isBroken = 文件在 && 长度 != sizeBytes`。
- `KaraokeModelStore.kt:48-53` — `installedBytes()` 无任何调用者。
- `KaraokeModelStore.kt:56-70` — `installBundled` 只做 assets 拷贝 + 尺寸检查，**不校验 sha256**；
  `:76-80` `ensure` = 已装返回 / 内置解包再判。
- `KaraokeModelStore.kt:89-92` — `delete` 只删文件、幂等。
- `MainViewModel.kt:445-447` — VM 持有唯一 `karaokeModelStore` 实例；
  `:450-453` 两套并行状态字段 `karaokeModelsInstalled` / `karaokeModelsBroken`；
  `:493-497` 页面刷新时重新投影；`:598` 删除时另读 `bundled` 决定回退默认模型。
- `ui/screens/SettingsScreens.kt:2012-2013` 读两个 Set；`:2024-2033` 状态文案优先级
  downloading > broken > installed > 未下载；`:2073-2083` 按钮显隐。
- `KaraokeStemRunner.kt:216-224` — 第二套可用性判据（ensure，失败抛异常，不返回状态）。
- `KaraokeP0Probe.kt:46-49` — 第三套判据：`context.assets.list("")` 里是否有该 asset。
- `MainViewModel.kt:7072-7079` — 伴唱可用性闸门 `karaokeGate` **只看音频格式**，不查模型。
- 全仓不存在 `isDownloaded` / `modelReady` / `hasModel` / `modelsDir` / `ensureModel` 命名的字段或函数。
- 结论：至少 5 套口径（MdxModel.bundled、Store.isInstalled/isBroken、VM 两个 Set、
  StemRunner.ensureModelFile、P0Probe assets 检查），且彼此不一致（尺寸 vs asset vs 异常）。

### 5. 已有下载/断点续传/校验代码（可复用）

- `data/karaoke/KaraokeModelStore.kt:102-141` — 唯一模型下载实现：多源顺序尝试、
  每源临时文件、sha256 通过后 rename；`:109` 在 `Dispatchers.IO`。
- `KaraokeModelStore.kt:159-210` — 4 段并发下载（`:288` `SEGMENTS = 4`），每段独立 `.part<i>`，
  拼装后按 `sizeBytes` 校验；`:213-226` `Range: bytes=0-0` 探测 206；`:232-279` 段内续传
  （按 `part.length()` 续写，回 200 则从头；20s/60s 超时；`Accept-Encoding: identity`）。
- `KaraokeModelStore.kt:122-126,130-133` — sha256/rename 失败删临时文件并换源；
  `:136-139` 全源失败保留 `.part*` 供下次续传。
- `KaraokeModelStore.kt:291-303` — `verifySha256(file, expected)`（十六进制、大小写不敏感）。
- 取消保留断点：`MainViewModel.kt:580-589`。
- 全仓无 `DownloadManager`、无 `If-Range`/ETag/Last-Modified；无通用模型下载器。
- 其它 `HttpURLConnection`：`UtaTenProvider.kt:121-146`（无续传/校验）、
  `data/update/UpdateChecker.kt:66`（只查版本）；APK 更新只 `ACTION_VIEW` 外链
  （`MainViewModel.kt:950-960`）。
- 结论：**下载/分段/续传/sha256 可直接抽成 PackManager 的网络适配层**；
  缺的是“状态机 + 租约 + 启动对账 + 单一判据”。

### 6. 本轮六项核验结论（按当前代码）

1. **Kuromoji 如何加载、能否运行期卸载**：`ipadic.Tokenizer.Builder.loadDictionaries()`
   硬编码 `SimpleResourceResolver` 读 APK 根目录 8 个 `.bin`；无 `close()`。当前 `object+lazy`
   单例不可重置。**实例可卸载**（改可置空持有器 + GC），**APK 体积不可运行期删除**。
2. **词典资产如何变成可删文件**：把 8 个 `.bin` 从 classpath 排除，改为 asset zip/下载包；
   用 `Tokenizer.Builder` 子类 override `loadDictionaries()` + 自定义 `ResourceResolver`
   （zip 条目流）。删除时先释放 tokenizer/ZipFile，再删包。
3. **无 Kuromoji 时在线链路能否正常**：网络/解析/对齐/落库本身可运行，但当前 `toSegments`
   在 `:84` 早退，导致 evidence 无法应用 ⇒ **产品语义上“不能”**，必须按 §2.13 重排。
4. **执行顺序**：现状 `tokenize → base（纠错/JMdict/CONFLICT/Kuromoji）→ external evidence
   (:160-182) → Song Override (:174-182)`；LLM 是独立层，写 evidence 后触发重分词
   (`MainViewModel.kt:9254-9257`)。无词典时改为 `几何分段 → base（跳过 Kuromoji）→
   evidence → Override`，在线策略不变。
5. **两个开关的存储/默认值/读取点**：`SettingsStore.kt:85,87`（键）、`:256-257`（默认 true）、
   `:579-580`（备份）；`MainViewModel.kt:762,764`（字段）、`:2677-2678`（加载）、
   `:7144-7145`（setter）；`LyricsScreen.kt:235,262`（读取）；`SettingsScreens.kt:1762,1765`（UI）。
   **只搬 UI，不动键/默认值/逻辑。**
6. **设置导航结构**：`FilesView` 枚举 `MainViewModel.kt:53`；前进/后退
   `:1044,1055`；子页分发 `SettingsScreens.kt:119`；歌词本入口 `:1069-1074`；
   `LyricsBookScreen` `:1714-1766`。新页应加 `FilesView.FuriganaManage` + 分发 + 入口行。

---

## 二、设计：PackManager / PackState / Lease / Capability

### 2.1 分层与唯一写者

```
UI / 业务入口
   │ 只读 Capability（StateFlow）
   ▼
PackManager（唯一写者，单线程串行化）
   ├─ PackState：持久状态（每包一份，journal + 磁盘对账）
   ├─ LeaseRegistry：谁正在用（引用计数 / 独占租约）
   └─ Capability：纯函数派生（不落盘、不缓存为字段）
适配层（可注入）：PackDisk / PackNetwork / PackClock / PackJournal
```

**单一写者边界**：只有 PackManager 可以改 `PackState`、发/收 `PackLease`、删/写包目录下的文件。
业务侧不得再出现“查文件是否存在”“读 `bundled` 判断可用”“自己拼路径 ensure”。

### 2.2 类型定义（纯 Kotlin，无 Android import）

```kotlin
enum class PackId { KUROMOJI_IPADIC, JMDICT_DERIVED, UVR_9482, UVR_INST_HQ_3, UVR_VOC_FT }

enum class PackSource { NONE, BUNDLED_ASSET, DOWNLOADED }

enum class PackPhase { ABSENT, INSTALLING, READY, CORRUPT, DELETING }

data class PackState(
    val id: PackId,
    val phase: PackPhase,
    val source: PackSource = PackSource.NONE,
    val installedBytes: Long = 0,
    /** 用户显式删除了内置包：即使内置 asset 仍在，也不再视为可用。 */
    val tombstoned: Boolean = false,
    /** 已受理删除、等待租约归零。 */
    val deletePending: Boolean = false,
    val lastError: PackError? = null,
    /** 每次状态变化 +1；Capability 与 UI 据此失效。 */
    val revision: Long = 0,
)

sealed interface PackError {
    data object Network : PackError
    data object HashMismatch : PackError
    data object SizeMismatch : PackError
    data object DiskFull : PackError
    data object AssetMissing : PackError
    data class Other(val message: String) : PackError
}

/** 不可变快照：所有读路径只拿这个。 */
data class PackSnapshot(val states: Map<PackId, PackState>) {
    fun state(id: PackId): PackState = states.getValue(id)
}

/** 租约只能由 PackManager 发放；release 幂等。 */
data class PackLease internal constructor(val packId: PackId, val token: Long)

data class PackProgress(val receivedBytes: Long, val totalBytes: Long, val host: String?)

sealed interface EnsureResult {
    data class Ready(val lease: PackLease) : EnsureResult
    /** 未安装：给 UI 一个下载入口（大包不得静默自动下载）。 */
    data class NeedsDownload(
        val id: PackId,
        val bytes: Long,
        val resumableBytes: Long,
        val bundledAvailable: Boolean,
    ) : EnsureResult
    data class Installing(val progress: kotlinx.coroutines.flow.StateFlow<PackProgress>) : EnsureResult
    data class Unavailable(val humanReason: String, val canReinstall: Boolean) : EnsureResult
}
```

**Capability（第三层）**：

```kotlin
enum class Feature { FURIGANA, KARAOKE, STEM_DEBUG_EXPORT }

enum class CapabilityReason {
    READY, NOT_INSTALLED, DELETED_BY_USER, INSTALLING, CORRUPT, BUSY_IN_USE, ASSET_MISSING
}

data class Capability(
    val feature: Feature,
    val available: Boolean,
    val reason: CapabilityReason,
    val required: Set<PackId>,
    val missingBytes: Long,
)

// 纯函数：不读磁盘、不读时钟，只吃快照。
fun deriveCapability(
    feature: Feature,
    snapshot: PackSnapshot,
    selectedUvr: PackId? = null, // KARAOKE/STEM 用
): Capability
```

需求映射（唯一表）：

| Feature | 必需包 | 可选增强 |
|---|---|---|
| `FURIGANA` | `KUROMOJI_IPADIC` | `JMDICT_DERIVED`（缺则“仅 Kuromoji”降级） |
| `KARAOKE` | 当前选中的 UVR 模型（`selectedUvr`） | 无 |
| `STEM_DEBUG_EXPORT` | `UVR_9482` | 无 |

Capability 规则：
- 必需包全部 `READY` 且未被 tombstone ⇒ `available=true`。
- 任一必需包 `INSTALLING`/`DELETING` ⇒ `available=false`，`reason=INSTALLING/BUSY_IN_USE`。
- 包 `CORRUPT` ⇒ `reason=CORRUPT`，`missingBytes` 为完整大小。
- `ABSENT` 且 `tombstoned` ⇒ `reason=DELETED_BY_USER`，`canReinstall=true`。
- Capability 只用于展示与门控；**不落盘、不作为第二套状态字段**。

### 2.3 转换表（唯一合法迁移）

| 当前 | 事件 | 前置条件 | 下一状态 | 副作用（先 journal 后磁盘） |
|---|---|---|---|---|
| `ABSENT` | `ensure(readyToUse)` | 文件已存在且尺寸匹配 | `READY` | 记 source，清 `.part` |
| `ABSENT` | `ensure()` | 有内置 asset/zip 且 `!tombstoned` | `READY`（`BUNDLED_ASSET`） | 内置解包（如适用） |
| `ABSENT` | `ensure()` | 无内置、无文件 | `ABSENT` | 返回 `NeedsDownload` |
| `ABSENT` | `install()` | 用户同意（大包） | `INSTALLING` | journal 记 intent、保留断点元数据 |
| `INSTALLING` | 下载/解包成功 | 尺寸+sha256 通过 | `READY` | `.tmp`→正式名原子 rename，删 `.part` |
| `INSTALLING` | 失败/取消 | — | `ABSENT` | 保留 `.part`/`.tmp`；记 `lastError` |
| `INSTALLING` | 进程重启 | `.part` 完整 | `INSTALLING`（续传） | 启动对账后继续/校验 |
| `READY` | 尺寸或哈希失配 | — | `CORRUPT` | 记 `lastError`，文件保留待重下 |
| `CORRUPT` | `install()` | 用户同意 | `INSTALLING` | 清理损坏文件/保留断点 |
| `READY/CORRUPT` | `delete()` | `leases==0` | `DELETING`→`ABSENT` | 先写 tombstone/deletePending，再删文件 |
| `READY` | `delete()` | `leases>0` | `READY`（`deletePending=true`） | 通知调用方“使用中”；租约归零后自动继续 |
| `DELETING` | 进程重启 | — | `DELETING`→`ABSENT` | 对账时续做删除 |
| `ABSENT` | 用户重新安装 | `tombstoned=true` | `INSTALLING`/`READY` | 先清墓碑 |

约束：
- `BUNDLED_ASSET`（Kuromoji 迁移后为 APK 内的词典 zip/asset）只能进/出 `READY`/`ABSENT`；
  当前 classpath JAR 形态不属于本状态机，迁移完成前的旧安装按“无包”处理（见 §四 C1）。
- 从未安装（`ABSENT` 且无任何字节）不得直接变 `READY`。

### 2.4 不变量（实现与测试都必须守住）

- **I1 单一写者**：`PackState` 的变更只发生在 PackManager 的串行区（Mutex/单线程 dispatcher）；
  业务侧无 setter、无直接文件操作。
- **I2 READY 的真实性**：`READY ⇒ 正式文件存在且长度 == manifest.sizeBytes`；
  sha256 至少在该安装代次内校验过一次（内置 asset/zip 包以 APK 签名/版本为信任根）。
- **I3 原子可见**：正式文件名只在下载/解包 + 校验通过后由 `.tmp` rename 出现；
  `.part*`/`.tmp` 永远不参与命中。
- **I4 租约先于删除**：`DELETING` 前必须先持久化墓碑/删除意图；实际删文件只在
  该包租约计数为 0 时执行。
- **I5 Capability 纯派生**：Capability 不落盘、不缓存为可变字段；任意时刻可由
  `PackSnapshot + selectedUvr` 重算得到相同结果。
- **I6 内置不外泄**：`tombstoned=true` 的包，任何 `ensure` 都不得自动从 asset/zip 恢复可用。
- **I7 崩溃可恢复**：每个副作用前先写 journal（intent-first）；启动对账只依据
  “journal 的意图 + 磁盘的事实”收敛到合法状态。
- **I8 可注入**：核心包不 import `android.*`；磁盘、网络、时钟、journal 全部接口注入；
  JVM 单测可覆盖全部转换。

### 2.5 启动对账规则（App 启动首个 ensure 之前完成，后台线程）

1. 读 journal；未知 `PackId` 原样保留并忽略（前向兼容）。
2. 对每个包：**journal 决定用户意图（墓碑/待删），磁盘决定字节事实**。
3. `deletePending || tombstoned` ⇒ 删除正式文件 + `.part*` + `.tmp` ⇒ `ABSENT(tombstoned)`。
4. 正式文件存在且长度 == manifest ⇒ `READY`（source 按 journal；无记录则按“有 asset 则 asset，否则 downloaded”）。
5. 正式文件存在但长度不符 ⇒ `CORRUPT`，不猜“可能只是没下完”。
6. 只有 `.part*`/`.tmp`，无正式文件 ⇒ `ABSENT`，但保留续传元数据；`ensure` 报 `NeedsDownload(resumableBytes=已有字节)`。
7. 无正式文件、无断点、有内置 asset/zip、`!tombstoned` ⇒ `READY(source=BUNDLED_ASSET)`。
8. 无正式文件、无断点、无内置 ⇒ `ABSENT`。
9. 包目录内的孤儿文件/目录（不在 manifest）先移入 quarantine；超过 TTL 才删；
   **绝不碰包目录之外的任何文件**。
10. journal 版本升级：无法迁移则把所有包降为 `ABSENT`（保留字节，等待重新校验/下载），
    不允许凭文件名猜 READY。
11. 对账过程中不得触发网络；下载续传只在下一次显式 `install/ensure` 时发生。

### 2.6 纯 Kotlin 与可注入接口

```kotlin
interface PackDisk {
    fun exists(p: PackPath): Boolean
    fun length(p: PackPath): Long
    fun openRead(p: PackPath): InputStream
    fun openWrite(p: PackPath, append: Boolean): OutputStream
    fun rename(from: PackPath, to: PackPath): Boolean
    fun delete(p: PackPath): Boolean
    fun list(dir: PackPath): List<String>
    fun freeBytes(dir: PackPath): Long
    /** 内置资产：不存在返回 null。 */
    fun bundled(id: PackId): BundledHandle?
}

interface PackNetwork {
    /** 支持 Range；实现可把 KaraokeModelStore 的 4 段下载搬进来。 */
    suspend fun fetch(
        urls: List<String>,
        expectedBytes: Long,
        resume: ResumeState,
        onProgress: (PackProgress) -> Unit,
    ): FetchOutcome
}

interface PackClock { fun nowMs(): Long }

interface PackJournal {
    fun load(): Map<PackId, PersistedState>
    fun save(states: Map<PackId, PersistedState>)
}
```

- 核心类 `PackManager` 构造参数只有上述接口 + 包清单（manifest）。
- Android 适配器：`AndroidPackDisk(Context)`、`HttpPackNetwork()`、`SystemPackClock()`、
  `FilePackJournal(File)`；`KaraokeModelStore` 的下载/分段/校验逻辑迁入 `HttpPackNetwork` 实现。
- 现有 JVM 测试可直接用 fake 三件套跑表驱动用例（见 §2.7）。

### 2.7 表驱动测试用例清单（纯 JVM，不依赖 Android）

| # | 初始 | 动作 | 期望 |
|---|---|---|---|
| T01 | ABSENT、无内置 | `ensure` | `NeedsDownload(bytes)`，状态不变 |
| T02 | ABSENT、有内置、未墓碑 | `ensure` | READY(`BUNDLED_ASSET`)，不发网络 |
| T03 | READY(bundled) | `delete`（无租约） | DELETING→ABSENT，tombstoned=true |
| T04 | ABSENT(tombstoned)、asset 仍在 | `ensure` | 仍 `Unavailable/DELETED`，不自动恢复 |
| T05 | ABSENT(tombstoned) | 用户 `install` | 清墓碑→INSTALLING→READY |
| T06 | ABSENT | `install` + 网络中断 | ABSENT，`.part` 保留，resumableBytes>0 |
| T07 | 续传中 | 再次 `install` | 从已有字节继续，进度单调不倒退 |
| T08 | 下载完整 | sha256 错 | 不落正式名；ABSENT + HashMismatch；换源重试 |
| T09 | 下载完整 | size 错 | 不落正式名；SizeMismatch |
| T10 | READY | 文件被截断后重启 | 对账→CORRUPT；可用性 false |
| T11 | READY | `delete` 且 leases=1 | 保持 READY + deletePending；不删文件 |
| T12 | READY、deletePending | 最后一个租约 release | 自动 DELETING→ABSENT |
| T13 | READY | 两个租约、并发 delete×2 | 只删一次；两个调用都返回成功/幂等 |
| T14 | DELETING 中崩溃 | 重启对账 | 完成删除→ABSENT(tombstoned) |
| T15 | INSTALLING 中崩溃 | 重启对账 | 保留断点→ABSENT(resumable)；不误判 READY |
| T16 | READY | 并发 `ensure`×N | N 个租约；无重复 IO；状态不变 |
| T17 | 需求含两个包，一个 ABSENT | `deriveCapability` | available=false，required/missingBytes 正确 |
| T18 | KARAOKE，selectedUvr=INST_HQ_3 未装 | `deriveCapability` | false + NeedsDownload（9482 已装不影响） |
| T19 | FURIGANA，Kuromoji READY、JMdict ABSENT | `deriveCapability` | available=true（可选包缺失=降级） |
| T20 | 磁盘满 | `install` | ABSENT + DiskFull；`.part` 可保留 |
| T21 | 下载与删除并发 | `install` 进行中 `delete` | 先取消安装→清理→ABSENT；最终态确定 |
| T22 | 包目录有孤儿文件 | 启动对账 | 移入 quarantine，不删用户目录外文件 |
| T23 | journal 版本不识别 | 启动对账 | 全部降 ABSENT，保留字节 |
| T24 | tombstoned 包，用户重启 App | 对账+ensure | 仍为 DELETED，不因 asset 存在而复活 |

### 2.8 各入口接入方式（统一 ensure）

业务侧只有两种调用形态：

```kotlin
// 1) 只读展示：能力快照
val cap: Capability = packManager.capability(Feature.KARAOKE, selectedUvr)

// 2) 真正使用：ensure 返回租约，finally release
val r = packManager.ensure(packId, allowBundled = true)
if (r is EnsureResult.Ready) {
    try { doWork(r.lease) } finally { packManager.release(r.lease) }
}
```

| 入口 | 接入方式 |
|---|---|
| 歌词本振假名 `LyricsScreen.kt:240-245` | 本地词典能力**只决定本地分词**：不可用时走几何分段并继续应用 evidence/Override；`ensure` + 租约覆盖整次 `furiganaSegmentsFor`；不弹窗、不关闭功能。 |
| UtaTen/LLM 校验 `LyricsScreen.kt:261-263` | **不以词典能力为前置**（纠正 v1.0 设计）：无词典时仍按现有策略在线获取；evidence 通过 §2.13 的几何分段应用。 |
| 伴唱 `MainViewModel.kt:644-728` | `selectKaraokeMix` 先 `capability(KARAOKE, selectedUvr)`；未安装 ⇒ 面板给下载入口（不静默下载 30–67MB）；`ensure` 成功后租约覆盖整个 `KaraokeCacheJob` 生命周期。 |
| 调试 `sep/kplay` `MainViewModel.kt:2532-2590` | 同伴唱：`ensure(UVR_9482)` + 租约；不可用返回人话。 |
| 设置页 `SettingsScreens.kt:1962-2200` | 只读 `PackSnapshot`/`Capability` 展示状态与大小；下载/删除只调 PackManager（不再读 `installed/broken` Set）。 |
| Agent | 当前无模型入口；未来若接入，必须在工具实现内 `ensure`，失败返回“模型未安装”的人话，不暴露包 id/路径。 |
| 批处理/预生成 | 当前无 WorkManager；若做，租约需在批处理整个期间持有，删除请求排队而不是中途失败。 |

### 2.9 使用中删除的释放顺序（必须按序）

1. `PackManager.delete(id)`：先写 `deletePending=true`（大包同时写 tombstone），
   Capability 立即变为不可用；新的 `ensure` 直接返回 `BUSY_IN_USE/DELETING`。
2. 取消生产者协程：`karaokeJob.cancelAndJoin()`（不能只 `cancel()`），
   下载协程同时取消；分词任务为短任务，全部 join。
3. 关闭 ORT 会话：`session.close()` 放在 `finally`（修复 `KaraokeCacheJob` 当前无 close
   的问题）；随后释放 `OnnxTensor`。`OrtEnvironment` 是进程级单例，**不关闭**。
   词典包额外一步：取消/等待歌词识别任务后 `KuromojiPackEngine.release()`（关闭 `ZipFile`、
   tokenizer 置空），再进入删除。
4. 关闭/停止读取方：`PcmFileReader`、`StemCacheAccompaniment`、WAV/流句柄；
   播放侧先回原曲（`stopKaraoke`），保证没有读模型/缓存文件的线程。
5. 释放租约：`release(lease)`；PackManager 等待该包租约计数归零。
6. 删除正式文件 + `.part*` + `.tmp`；journal 写 `ABSENT(tombstoned)`。
7. 重算 Capability，UI 显示“已删除，需重新下载”；分离产出缓存**不随模型删除**
   （它已是独立音频数据，删除模型不要求删缓存；如要回收空间，走“清空伴奏缓存”单独入口）。

### 2.10 词典包运行期加载与卸载机制

**目标包形态**（二选一，需拍板，见 §四 C11）：
- **zip 包**：`assets/kuromoji-ipadic.zip`（8 个 `.bin`，APK 内约 13.3MB）或下载到
  `filesDir/packs/kuromoji-ipadic/pack.zip`；运行时用 `ZipFile` 按条目读流。
  安装大小显示 13.3MB，最接近需求里的估值。
- **解包目录**：首次把 8 个 `.bin` 解到 `filesDir/packs/kuromoji-ipadic/`（33.4MB）；
  安装大小显示 33.4MB，读取简单（`FileInputStream`）。

**构建侧**：
- 从 classpath 移除词典负载：`packagingOptions`/`excludes += "com/atilika/kuromoji/ipadic/*.bin"`
  （只保留 Kuromoji 的 class，约几百 KB；词典数据改由 assets zip 或下载包提供）。
  若不移除，APK 里会同时存在两份数据，且删除永远无法反映到包体。
- 排除后 `com.atilika.kuromoji.ipadic.Tokenizer()` 的默认构造将失效（找不到资源）；
  所有调用必须走 `KuromojiPackEngine`。现有直连 `Tokenizer()` 的测试
  （`FuriganaTokenizerTest.kt:28`、`FuriganaPipelineTest.kt:39`、`FuriganaR8InstrumentedTest.kt:26,44`）
  需改为 pack loader，或在 JVM 测试中单独保留词典资源依赖。
- `noCompress` 保持现状；zip 包本身已是压缩格式，不要再二次压缩。

**运行期加载**（核验结果见 §1.1）：
- `ipadic.Tokenizer.Builder.loadDictionaries()` 硬编码 `SimpleResourceResolver`，
  因此新增 `PackTokenizerBuilder : com.atilika.kuromoji.ipadic.Tokenizer.Builder()`，
  **override `loadDictionaries()`**：把 `resolver` 设为读取包文件的实现，
  再按原顺序构造 `DoubleArrayTrie/ConnectionCosts/TokenInfoDictionary/UnknownDictionary`。
  该方法在 `TokenizerBase.configure()` 里虚调用，override 生效（javap 已确认）。
- `ResourceResolver` 只是一个 `InputStream resolve(String)` 接口；zip 实现按固定资源名
  （`com/atilika/kuromoji/ipadic/*.bin`）返回条目流即可。
- 词典加载耗时沿用现状（约 0.45s），必须在后台线程（现有 `Dispatchers.Default`）执行。

**运行期卸载**：
- 当前 `KuromojiEngine` 是 `object` + `by lazy`，不可重置；改为持有器：

```kotlin
object KuromojiPackEngine {
    private val lock = Any()
    @Volatile private var current: Instance? = null // Instance = Tokenizer + ZipFile?
    fun acquire(): Instance?   // 包非 READY 返回 null；双检锁只构造一次
    fun release()              // 关闭 ZipFile、tokenizer=null；等在用任务退出后调用
}
```
- 卸载顺序：PackManager 置 `DELETING`（新 acquire 立即返回 null）→ 取消/等待歌词识别任务
  → `release()` 关闭 `ZipFile` 并置空 tokenizer → 删除包文件 → `ABSENT`。
- 卸载后类定义仍在内存（数据数组可被 GC），再次安装后下一次 `acquire()` 重新构造，
  **无需重启 App** 即恢复离线识别。
- 若选解包目录形态，`release()` 无文件句柄可关，只置空 tokenizer。

### 2.11 「振假名管理」页面结构与设置导航

**现有导航事实**
- `MainViewModel.kt:53` — `enum class FilesView { …, LyricsBook, LyricsSources, … }`。
- `MainViewModel.kt:1044,1055` — `navFilesTo(view)` push / `navFilesBack()` pop（有返回栈）。
- `SettingsScreens.kt:119` — `FilesView.LyricsBook -> LyricsBookScreen(...)` 分发。
- `SettingsScreens.kt:1069-1074` — 设置首页「歌词本」入口行。
- `SettingsScreens.kt:1714-1766` — `LyricsBookScreen`，两个振假名开关在 `:1761-1766`。

**改动后结构**
- 新增 `FilesView.FuriganaManage`；`SettingsScreens.kt:119` 增加分发；
  `LyricsBookScreen` 内**原两个开关的位置**换成一行「振假名管理」入口（chevron），
  点击 `vm.navFilesTo(FilesView.FuriganaManage)`。
- 新页面 `FuriganaManageScreen(vm, scrollStates)`：
  1. `SubPageHeader("振假名管理") { vm.navFilesBack() }`
  2. **顶部卡片：两个原有开关**，逐行保持原样式/文案/默认值/回调：
     - `SettingRowGlyph(glyph = "あ", "日语歌默认开振假名")` + `OrganicSwitch(vm.furiganaDefaultOn)`
     - `SettingRow(Lucide.BadgeCheck, "日语歌自动校验振假名")` + `OrganicSwitch(vm.furiganaAutoVerify)`
  3. **本地词典卡片**（参考伴唱模型管理页 `SettingsScreens.kt:1954-2200`）：
     - 标题：`Kuromoji 日语形态分析词典`
     - 大小：显示 `PackState.installedBytes`（实际值；13.3MB/33.4MB 的取舍见 C11）
     - 状态行：按 §2.12 文案
     - 下载中：确定态进度条 + 「阶段 · 源主机」（与伴唱页同款，`:2041-2068`）
     - 操作按钮：下载 / 取消 / 重试 / 删除（删除二次确认，同 `:2147-2173`）
- **不新增**：在线识别说明区、识别方式选择、额外偏好卡片；页面只有上述两块。
- 歌词本页其余项（自动匹配歌词/歌词源管理/歌词颜色/翻译/伴唱入口）位置不动。

### 2.12 状态与界面映射（词典包）

| 状态 | 状态文案 | 可执行操作 | 禁用规则 | 本地识别 |
|---|---|---|---|---|
| `Absent` | 未安装 | 下载 | 无 | 关（在线链路仍跑） |
| `Downloading` | 下载中 N% · 阶段 · 源 | 取消 | 下载/删除/重试全部禁用；新 ensure 拒绝 | 关 |
| `Verifying` | 校验中… | 无（或仅取消，二选一，默认不可取消） | 全部禁用；新 ensure 拒绝 | 关 |
| `Installed` | 已安装 · 实际大小 | 删除（二次确认） | 下载/重试禁用 | 开 |
| `Failed` | 下载失败：<人话原因> | 重试 / 删除（清理半截） | 下载按钮改为重试；删除可用 | 关 |
| `Damaged` | 文件损坏 | 重新下载 / 删除 | 同 Failed | 关 |
| `Deleting` | 正在删除… | 无 | 全部禁用；新 ensure 拒绝；任务取消/等待中 | 关 |

- 任一时刻只允许一个下载/删除/校验任务；按钮可用性一律由 `PackState` 派生，不另存布尔。
- `Failed/Damaged` 的“半截文件”保留 `.part`/`.tmp` 供续传；删除操作才清理。
- 删除完成必须落到 `Absent`；重复点击删除/下载不得产生第二个任务（幂等）。

### 2.13 删除词典后的完整功能降级规则

1. **不关闭振假名功能**：两个开关的值与功能逻辑不变；歌词页 `furiganaOn` 照旧。
2. **有网继续在线取音**：`ensureFuriganaEvidence` 链路、UtaTen 负缓存、LLM 兜底全部保留，
   策略与失败 TTL 不改。
3. **无网**：歌词原文正常渲染，只是没有新注音；不得出现错误注音、不得改写原歌词。
4. **在线失败**：不产生错误读音；`external_reading_evidence` 与 Song Override 仍可应用。
5. **重装恢复**：词典重新安装后，下一次分词自动重新 acquire，无需重启；
   触发 `bumpFuriganaRevision()` 让当前曲立即刷新。
6. **不反复弹窗**：词典缺失/在线失败不弹窗、不逐曲 toast；沿用现有
   `furiganaAssistStatus` 单行状态与负缓存。

**必须重排的分词顺序（现有缺陷）**
- 现状：`FuriganaTokenizer.toSegments` 在 `:84` `engine.tokenize(line) ?: return 单段`
  ⇒ 词典缺失时直接返回，`:160-182` 的 evidence 与 Override 完全不执行。
- 新顺序：
  1. `engine.acquire()`；**空则跳过本地分词，但继续**；
  2. 生成“几何分段”：按汉字/非汉字连续段切分（或按 evidence/override 边界切分），
     只保留 `surface + startOffset`，reading 全 null；保证 `join(surface) == line`；
  3. 有引擎：按现有优先级跑 base（纠错表/JMdict/CONFLICT/Kuromoji）；
     无引擎：跳过 Kuromoji 单 token fallback；纠错表/JMdict 若有数据仍可作用于几何段；
  4. **无条件**应用 external evidence（`:160-182` 的逻辑）；
  5. **无条件**应用 Song Override（`:174-182`）；
  6. 最终 `join(surface) == line` 校验失败才退回整行无 reading。
- LLM 缺口收集（`FuriganaLlmAssist.kt:44`）使用同一套几何分段，保证无词典时仍能收集汉字缺口。
- UtaTen/LLM 的请求条件、负缓存 TTL、写库逻辑**一律不改**。

### 2.14 在线获取失败的反馈策略

- 失败只写现有 `furiganaAssistStatus`（歌词本调整弹层内可见）与负缓存；
  **不新增对话框/toast**，不在设置页展示在线错误。
- 设置页的 Failed/Damaged 只描述**词典包**下载/校验错误，与在线获取错误分开。
- 无网络时不显示错误（歌词正常显示）；有网但无匹配时按现有 `NO_MATCH` 负缓存 7 天，
  同一曲同一歌词版本不重复请求。
- “稍后自动重试”沿用现有文案（`MainViewModel.kt:9233`）。

### 2.15 原有偏好设置的兼容方案

- 存储键、默认值、读写点全部不变：
  - `SettingsStore.kt:85,87` 键名；`:256-257` 默认 true；`:579-580` 备份白名单；
  - `MainViewModel.kt:762,764` 字段；`:2677-2678` 加载；`:7144-7145` setter；
  - `LyricsScreen.kt:235,262` 读取；`SettingsScreens.kt:1762,1765` 原 UI（迁移到新页）。
- 只改 UI 所在页面，不改 DataStore 键、不改默认值、不改联动逻辑。
- 删除词典只改 `PackState`，**不得写这两个偏好**；备份/恢复后行为一致。

### 2.16 单元测试与界面测试清单

**纯 JVM（无 Android）**
| # | 用例 | 期望 |
|---|---|---|
| U01 | 无引擎时几何分段 | surface 拼接 == 原行；offset 正确；reading 全 null |
| U02 | 无引擎 + external evidence（单 run/多 run 铺满/越界） | 分别应用/跳过；不越界错位 |
| U03 | 无引擎 + Song Override | Override 覆盖 evidence |
| U04 | 有引擎 + 原有流水线 | 与现状金样一致（回归） |
| U05 | 无引擎 + 无任何词典数据 | 全部无 reading，不抛异常 |
| U06 | LLM 缺口收集（无引擎） | 仍能列出汉字段及位置 |
| U07 | 自定义 resolver 读 zip：条目齐全/缺一个 | 齐全可 build；缺失返回 null/降级 |
| U08 | acquire/release：Deleting 中 acquire、release 后重装 | 拒绝新请求；无句柄泄漏；可重建 |
| U09 | 词典包状态机 | 覆盖 §2.7 的 T01–T24 子集（下载/校验/删除/续传/损坏） |
| U10 | 设置默认值与备份 | 键名/true 默认不变；备份包含两项 |

**Compose/仪器化**
| # | 用例 | 期望 |
|---|---|---|
| I01 | 设置→歌词本→「振假名管理」 | 进入子页，返回逐级 |
| I02 | 子页顶部两个开关 | 样式/默认值/切换持久化与现状一致 |
| I03 | 七种状态渲染 | 文案、按钮、禁用矩阵符合 §2.12 |
| I04 | 下载中取消 | 回到 Absent；无残留进度；`.part` 可用于续传 |
| I05 | 删除二次确认 | Deleting→Absent；两个开关值不变 |
| I06 | 无词典时打开歌词本 | 歌词正常；在线链路仍触发；evidence 到达后注音生效 |
| I07 | 无网/在线失败 | 无弹窗；原歌词不变；无错误注音 |
| I08 | 重装词典 | 当前曲无需重启即恢复本地注音 |
| I09 | 同曲重复进入 | 负缓存生效，不重复请求、不重复提示 |

### 2.17 需要修改的文件清单及职责

| 文件 | 职责 |
|---|---|
| `data/lyrics/FuriganaTokenizer.kt` | 引擎可注入；无引擎几何分段；evidence/Override 改为无条件应用；保持 `join==line` 防线 |
| 新增 `data/lyrics/KuromojiPackEngine.kt` | tokenizer 持有器、`acquire/release`、自定义 `ResourceResolver`、`Builder` 子类 |
| `MainViewModel.kt` | 新增 `FilesView.FuriganaManage`；词典包状态只读镜像；分词前 ensure/lease；不改编排外的在线策略 |
| `ui/screens/SettingsScreens.kt` | 两个开关移到新子页顶部；`LyricsBookScreen` 加一行入口；新增 `FuriganaManageScreen` 与分发（`FilesView` case）；伴唱页不动 |
| `ui/screens/LyricsScreen.kt` | 仅按词典能力决定本地注音；在线校验条件不变；不加新弹窗 |
| `data/furigana/FuriganaLlmAssist.kt` | 缺口收集复用几何分段（无引擎可用） |
| `data/SettingsStore.kt` | **不改**（仅回归确认键名/默认值/备份） |
| `app/build.gradle.kts` / `app/proguard-rules.pro` | 从 classpath 排除 `ipadic/*.bin`；加入词典 zip asset（若选内置）；keep 规则保持 |
| `app/src/test/…`、`app/src/androidTest/…` | 增加 §2.16 的 U/I 用例 |
| `data/karaoke/*`、`SettingsScreens.kt` 伴唱区 | **本期不改**；后续只接 PackManager 状态，界面保持原样 |

---

## 三、现有代码中需要改成“只读推导”的地方

| 位置 | 现状 | 收敛后 |
|---|---|---|
| `MainViewModel.kt:450-453` | `karaokeModelsInstalled/Broken` 两个可变 Set | 删除；UI 读 `PackSnapshot` 派生的 capability |
| `MainViewModel.kt:456-474` | 下载进度/阶段/主机/渠道等多个可变字段 | 只读镜像 `PackProgress`；唯一写入仍是 PackManager |
| `MainViewModel.kt:493-497` | 刷新时重新投影 installed/broken | 删除投影；订阅 `PackSnapshot` |
| `MainViewModel.kt:598` | 删除后按 `bundled` 回退默认模型 | 由 PackManager 的“选中模型可用性”派生 |
| `MdxModel.kt:19,125-127` | `bundled` 静态布尔；`default()` 无条件返回 M9482 | Manifest 元数据；默认选择以 capability 为准 |
| `KaraokeModelStore.kt:37-53` | `isInstalled/isBroken/installedBytes` 公开判据 | 改为 PackManager 内部对账逻辑；对外只读 `PackState` |
| `KaraokeModelStore.kt:56-80` | `installBundled/ensure` 第二套 ensure | 并入 PackManager（asset 解包走 `PackDisk.bundled`） |
| `KaraokeStemRunner.kt:216-224` | `ensureModelFile` 抛异常式判据 | `PackManager.ensure` + 租约；失败给 `EnsureResult` 原因 |
| `KaraokeP0Probe.kt:46-49` | `assets.list("")` 第三套判据 | 改用 PackManager 的测试/诊断 API |
| `KaraokeCacheJob.kt:67-71` | 直接取模型文件并建会话（无 close） | 租约绑定生命周期；`finally` 关闭 session |
| `MainViewModel.kt:664` | ready-dir 快路径不查模型 | 快路径前加 `Capability(KARAOKE)` 门 |
| `MainViewModel.kt:7072-7079` | `karaokeGate` 只看音频格式 | 格式 + capability 两段式（原因分开显示） |
| `SettingsScreens.kt:2012-2033,2073-2083` | 读 installed/broken Set 排序文案 | 读 `PackState/Capability` |
| `FuriganaTokenizer.kt:26-35,55-57` | `KuromojiEngine` 是 object + lazy 单例，无可用性/卸载概念 | 改为 `KuromojiPackEngine` 持有器；`acquire()` 可返回 null；`release()` 可卸载 |
| `FuriganaTokenizer.kt:84` | 分词失败直接 `return` 单段，evidence/Override 全跳过 | 改为几何分段后**继续**应用 evidence/Override（§2.13） |
| `MainViewModel.kt:8676-8707` | 分词入口，不感知词典状态 | 分词前 ensure/lease；无词典仍调用同一流水线；在线链路不改 |
| `MainViewModel.kt:53,1044-1055` | `FilesView` 无振假名管理页 | 新增 `FuriganaManage` 枚举与导航分发 |
| `SettingsScreens.kt:1761-1766` | 两个开关嵌在歌词本页 | 移到 `FuriganaManageScreen` 顶部；样式/回调/存储不变；原位置换入口行 |
| `LyricsScreen.kt:261-263` | 在线校验条件与词典无关（现状正确） | 保持；不要新增“词典缺失就跳过在线”的门 |
| `KaraokeModelStore.kt:291-303` | sha256 工具函数 | 迁入网络适配层复用，不另写 |
| `KaraokeModelStore.kt:102-210` | 下载/续传实现 | 原样搬进 `HttpPackNetwork`，PackManager 只认 `FetchOutcome` |

---

## 四、代码事实与设计的冲突点（按“不改设计”原则标出）

- **C1（最重）Kuromoji 词典目前是 classpath 资源，运行期删不掉 APK 体积。**
  `app/build.gradle.kts:231-234` 依赖 `kuromoji-ipadic`，`FuriganaTokenizer.kt:27` 的
  `Tokenizer()` 通过 `SimpleResourceResolver(getClass().getClassLoader())` 读 APK 根目录的
  8 个 `.bin`（解压 33.4MB / APK 内 13.3MB）。字节码核验显示：`loadDictionaries()` 可被子类
  override（`configure()` 虚调用），因此“换数据源 + 运行期卸载实例”可行；但**只要词典仍打进
  APK，删除就无法减少包体**。真正省体积必须：从 classpath 排除 `ipadic/*.bin`，
  把同样 8 个文件改为 asset zip 或下载包，并接受首次/重装后的构建耗时。
  **建议**：把“包体是否真的变小”作为独立验收项，不与状态机实现混在一起。

- **C2 UVR 9482 现在同时是 APK asset 与 filesDir 副本。**
  `build.gradle.kts:47` 把 `.karaoke/bundled` 打进 APK；`KaraokeModelStore.kt:76-80`
  在每次 `ensure` 时从 asset 解包；`MainViewModel.kt:601` UI 也明说“下次用伴唱会自动恢复”。
  这与“按需下载、可删除”直接冲突。要满足设计：`M9482` 必须改为 `bundled=false` 并从
  `assets.srcDir` 移除；否则“删除”只能是临时删副本，下次 ensure 又回来。
  新增的 `tombstoned` 可挡住自动恢复，但 APK 里那 29.7MB 仍在（体积目标达不到）。

- **C3 默认模型与可用性解耦。**
  `MdxModel.default()` 恒返回 M9482（`MdxModel.kt:125`），`byId` 非法值也回默认（`:127`）。
  设计里 KARAOKE 的必需包取决于“当前选中模型”；若选中模型被删，必须由 capability 决定
  回退或提示，而不是无条件回默认。

- **C4 ORT 会话没有统一释放点。**
  `KaraokeCacheJob.kt:68-71` 创建 session 后全程不关闭；`stopKaraoke`（`MainViewModel.kt:7107-7121`）
  只 cancel 协程。设计要求的“删模型前先关会话”在当前代码上无法保证，必须先补
  `finally { session.close() }`（`KaraokeStemRunner` 已是正确范例）。这属于“接入前必须修”的
  前置缺陷，不是 PackManager 能单独兜住的。

- **C5 现有判据只看尺寸，且内置解包不校验 sha256。**
  `KaraokeModelStore.kt:37-40` 的 `isInstalled` 仅比较 `length()`；`installBundled`
  （`:56-70`）不校验哈希。设计 I2 要求 READY 至少有一次哈希校验。需拍板：
  asset 包以 APK 签名/版本为信任根（启动只查尺寸），下载包才做 sha256；否则每次启动
  对 30–67MB 文件做哈希会有可感知 IO。

- **C6 词典缺失目前是“静默无注音”，且会连带丢掉 evidence/Override。**
  `FuriganaTokenizer.kt:29,84` 吞异常并直接返回无 reading 段；`:84` 的早退发生在
  `:160-182` 之前，导致在线 evidence 与 Song Override 也无法应用。按本次拍板：
  **不新增“词典未启用”弹窗/提示**（只在振假名管理页展示状态），但分词顺序必须重排
  （§2.13），否则“无词典仍用在线识别”在产品上不成立。

- **C7 JMdict 与 Kuromoji 的包边界未定。**
  JMdict 是独立 asset（784,839 B，`app/src/main/assets/furigana/jmdict_furigana_derived.json`），
  缺失时静默降级（`JMdictReadingDictionary.kt:38,50-82`；`MainViewModel.kt:2789-2791`）。
  设计把它列为 FURIGANA 的**可选增强包**；若用户希望“删除后仍保留基础注音”，这是正确边界；
  若希望“整套词典一起删”，则两者应合并为一个包。另外注释里的“~200KB gzip”与实际大小不符，
  合规声明位置也与注释不一致（许可文件在 `tools/jmdict-build/LICENSE-derivative.md`）。

- **C8 UtaTen 链路与包状态耦合。**
  词典不可用时，`toSegments` 在 `:84` 早退，外站 evidence 即使已落库也无法应用；
  `LyricsScreen.kt:261-263` 仍会触发联网。设计规定以 `Capability(FURIGANA)` 前置跳过，
  避免白跑网络与 LLM 配额。

- **C9 现有下载器缺少 ETag/If-Range 与续传元数据。**
  `KaraokeModelStore.kt:159-279` 只按 `.part` 长度续写，源切换后若文件版本变了没有校验依据；
  设计 I7 要求 journal 记录“源指纹/期望大小/sha256”，把 `FetchOutcome` 作为唯一出口。
  现有实现可复用，但需要补“下载代次”字段。

- **C10 `.karaoke/bundled` 是不入库、机器相关的构建输入。**
  `build.gradle.kts:42-47` + `.gitignore:90`：不同机器构建出的 APK 内容不同。
  PackManager 的 manifest 不得假设 asset 一定存在；`ABSENT + AssetMissing` 必须是合法态。

- **C11「约 13.2MB」与“实际安装大小”口径冲突。**
  APK 内 8 个 `.bin` 的 Deflate 总长是 13,324,082 B（12.71 MiB），但解压后是
  33,426,790 B（31.88 MiB）。若词典以 zip 形式落盘并按条目流式读取，设备占用约 13.3MB；
  若解包成目录，设备占用 33.4MB。**需拍板**：页面显示/占用按 zip（13.3MB）还是解包（33.4MB）；
  两者实现复杂度、启动 CPU、删除时句柄处理不同。

- **C12「默认搭载」与「删除能省包体」不可同时成立。**
  若 Kuromoji 词典 zip 继续打进 APK，则删除只能清掉解压副本并禁用，APK 的 13.3MB 仍在；
  若要求删除后包体真的变小，则词典必须**不内置**（首次使用下载）。
  **需拍板**：A) 内置 zip、删除=禁用（无包体收益）；B) 不内置、按需下载（真省 13.3MB，
  首次使用需联网）；C) 双轨（内置可删 + 提供更大模型下载，复杂度最高）。