package com.shiyin.music.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow as boundsInWindowExt
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.formatDuration
import com.shiyin.music.ui.components.DialogAction
import com.shiyin.music.ui.components.DialogActionsRow
import com.shiyin.music.ui.components.KaraokeMicButton
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.RubySegment
import com.shiyin.music.ui.components.RubyText
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.coverPalette
import com.shiyin.music.ui.components.pressFeedback
import com.shiyin.music.ui.components.rememberCoverPalette
import com.shiyin.music.ui.components.shadowMd
import com.shiyin.music.ui.icons.Lucide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlinx.coroutines.withContext

/**
 * v1.3.x 预组合(morph 帧率收尾):interactive=false 时整页零命中测试——所有
 * pointerInput/clickable 条件挂载、LazyColumn userScrollEnabled 关。overlay 可
 * 在预热期以隐形(progress=0 时两层 alpha 本来就是 0)+可穿透状态提前挂载,
 * 把首组合/双窗口测量/预滚/取色/振假名 pipeline 全部搬到静止的播放页完成,
 * 点卡打开时零首组合突发。默认 true = 现有行为不变。
 */

@Composable
fun LyricsScreen(
    vm: MainViewModel,
    interactive: Boolean = true,
    /** morph 进度（1 = 完全展开的稳定态）。传 lambda：在 graphicsLayer 里延迟读，避免每帧重组整页。 */
    morphProgress: () -> Float = { 1f },
    /** Sliders（编辑）按钮在 window 坐标下的矩形：编辑弹窗按它算落点与小三角。 */
    onSlidersBounds: (androidx.compose.ui.geometry.Rect, androidx.compose.ui.graphics.Color) -> Unit = { _, _ -> },
    /**
     * 编辑弹窗挂着的时候为真 —— 顶栏那颗按钮必须**完全不可见**（alpha=0，布局占位保留），
     * 因为遮罩之上已经重画了一份（同一 Composable）。两份同时可见会重影（2026-11-11 真机反馈）。
     * 与"弹窗那份渲染条件"必须是同一个布尔：任何一帧都恰好只有一颗按钮。
     */
    hideSlidersButton: Boolean = false,
) {
    val track = vm.trackById(vm.player.currentId) ?: return
    val ly = vm.currentLyrics ?: return
    // v3.3: adaptive-contrast tint. The extractor returns the cover's main
    // colour as `bg` *and* an `fg` chosen so white-on-dark or dark-on-light
    // whichever keeps ≥4.5:1 — light covers keep their light bg and use dark
    // text instead of being force-darkened. This block:
    //   1. adopts bg/fg from the cover mood, not the old fixed pastel block;
    //   2. renders the active line in `fg`, inactive lines dimmer;
    //   3. falls back to a dark neutral until/unless extraction resolves.
    val raw = rememberCoverPalette(track)
    val fallbackPair = coverPalette(track.paletteIndex)
    val isResolved = raw != fallbackPair
    val lyricsMode = vm.lyricsColorMode
    val artBgRaw = if (isResolved) raw.first else Color(0xFF2A2A2E)
    val artBg = artBgRaw
    // v1.3.x 歌词颜色档修正（用户：选"白色"后**整个页面都跟着变**，背离"只改歌词
    // 颜色"的初衷）。根因：此前 `artFg = LyricText`，而 artFg 不只画歌词——头行、
    // 图标、进度、按钮全部画它，歌词档一变，整页 UI 跟着换色。
    // 现在拆成两条互不干扰的色路：
    //  - artFg / dimC / inactiveC：**UI 控件**色，恒取封面自适应色，与歌词颜色档无关；
    //  - LyricText / lyricInactiveC：**歌词正文与译文**色，跟随歌词颜色档。
    val artFg = if (isResolved) raw.second else Color.White
    val dimC = artFg.copy(alpha = 0.55f)
    val btnBg = artFg.copy(alpha = 0.14f)
    val LyricText = when (lyricsMode) {
        "white" -> Color.White
        "black" -> Color(0xFF1A1A1E)
        else -> artFg
    }
    val lyricInactiveC = LyricText.copy(alpha = 0.34f) // 歌词"非焦点行"降档（控件侧是 inactiveC）
    androidx.compose.runtime.LaunchedEffect(track.id, isResolved) {
        android.util.Log.d("PaletteTrace", "LyricsScreen track=${track.id} albumId=${track.albumId} resolved=$isResolved artBg=$artBg fg=$LyricText")
    }
    val safeBg = artBg // bg colour, named for backward-compat with the button/dialog uses below
    val lines = ly.parsed.lines
    // v22 修补(实测反馈⑥"歌词本还是整轨时长"):拆分模式下读**显示时长**
    // (当前这首的分段时长),不读 vm.player.durationMs(整轨文件总时长)。
    // displayDurationMs() 内部 currentCarry() 为 null(普通曲目)时回退 durationMs,
    // 与旧路径语义一致;拆分单曲时返回该曲的 endMs-startMs,进度条/底栏时长全对。
    val durMs = vm.player.displayDurationMs().takeIf { it > 0 } ?: track.durationMs
    // v1.3.x 跟行滚动卡顿修复(重组风暴根因):positionMs 是组合级读——
    // PlayerController ticker 每 300ms 写一次,整个 LyricsScreen 函数体
    // (头行/按钮/列表容器/渐隐层/底栏/全部可见行)每 300ms 全量重组,
    // 26sp 大字全部重测——滚动/跟行的周期性卡顿源。derivedStateOf 惰性
    // 派生:读点订阅的是派生结果 activeI(只在行推进时变,每 2-5s 一次),
    // 不是 ticker 原始值——300ms 重组风暴消失;行推进时行高亮/跟行滚动
    // 照常更新(本来就要更新)。
    // v1.3.x 跟行/高亮延迟修复(实测反馈⑯:唱到该行还慢半拍才亮):
    // 与"重组风暴"同一类问题——positionMs 是 ticker 每 300ms 刷的状态,派生值
    // 最多滞后一个 tick;再叠 220ms 颜色渐变,感知可到 ~0.5s。
    // 修复:①位置改用 framePositionMs()(ExoPlayer currentPosition 自带时钟插值,
    // 帧级精确);②用一个每帧推进的 frameClock 驱动派生重算——**只在行号真正
    // 变化时才通知下游**(值不变不重组),所以不会退回 300ms 全页重组风暴。
    // 暂停时帧循环不跑,但 positionMs 仍是依赖(seek 等高亮照常更新)。
    val frameClock = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(vm.player.isPlaying, interactive) {
        if (!interactive || !vm.player.isPlaying) return@LaunchedEffect
        while (true) {
            androidx.compose.runtime.withFrameNanos { frameClock.longValue = it }
        }
    }
    val activeI by remember(ly, durMs) {
        androidx.compose.runtime.derivedStateOf {
            // 两个依赖都读:positionMs 兜"暂停时 seek";frameClock 让播放中每帧重算。
            @Suppress("UNUSED_EXPRESSION") vm.player.positionMs
            @Suppress("UNUSED_EXPRESSION") frameClock.longValue
            ly.parsed.activeIndex(vm.player.frameDisplayPositionMs(), durMs, ly.offsetMs)
        }
    }
    // v1.3.x 实测反馈("点时钟锚定后,被点到的那行应该在本行亮起,像被唱到了一样"):
    // 未打轴的歌词 activeIndex 恒为 -1(整列都不亮),而打轴正是逐行点时钟的场景——
    // 所以"刚锚定的那一行"要单独亮起来。记最后一次锚定的行;全部锚定完成后
    // (synced=true)高亮交回 activeIndex。
    var tappedLine by remember(ly.mediaId) { androidx.compose.runtime.mutableIntStateOf(-1) }
    val unsynced = !ly.parsed.synced

    // v1.1.0: 振假名（furigana）。仅对日文歌词生效——以「是否存在平/片假名」
    // 判定（中文无假名，可区分）。开关只影响本全屏页，不影响播放页迷你预览条。
    // 分词在后台线程 eagerly 进行（Kuromoji 冷启动 ~0.5s），开关切换不重复分词，
    // 只切换渲染分支。
    // v1.3.x 歌词本设置:日语歌默认开启(设置·歌词本,默认 true);每首日语歌
    // 进歌词本各自判定(切歌回来不保留上一首的手动开关)。
    // v1.3.x code-review(F6):remember 按 track.id 重置——预组合让 overlay 跨曲
    // 常驻(lyricsOn||prewarm 门),无 key 时 furiganaOn 跨曲保留:歌 A 关掉振假名
    // 后切到日语歌 B 仍 false(B 应默认开却没开)。key track.id 每曲重置回默认。
    val hasKana = remember(lines) {
        lines.any { line -> line.text.any { ch -> ch.code in 0x3040..0x30FF } }
    }
    // 第6轮:翻译按钮只对**外语歌词**显示。当前版本用户语言只有中文(简/繁),
    // 纯中文歌词没有翻译需求——按钮整个不挂载(与「あ」只对日语歌显示同规则)。
    // v1.3.10:改按设置档位判定(never=永不显示 / majority=外文较多时,现状 / any=检测到
    // 外文就显示)——档位是 key,改设置立即重算;自动翻译仍走占比判定(见 vm.isForeignLyrics)。
    // 未来做多语言版本时,这里要跟用户语言走(如日语用户看中文歌也应显示)。
    val foreignLyrics = remember(lines, vm.translateButtonMode) {
        vm.shouldShowTranslateButton(lines.map { it.text })
    }
    // 2026-10-23 用户："展开的歌词本下方按钮需要有记忆 —— 比如一首歌里有两个假名被误
    // 判成日语歌、振假名全开，我关掉之后，下次展开又按设置默认打开了；那就不要再默认
    // 打开，直到我手动打开或切歌为止。" ⇒ 手动选择记在 VM（按 track.id），切歌即清。
    var furiganaOn by remember(track.id) {
        mutableStateOf(
            if (vm.furiganaOverrideTrackId == track.id) vm.furiganaOverrideOn
            else (hasKana && vm.furiganaDefaultOn),
        )
    }
    // 2026-11-18 用户："kuromoji 词典（振假名包）没下载/被删除时，在歌词本点振假名按钮
    // 应该有错误提醒"——没有词典分词就没有读法，开关不能点亮：
    // 震动一下 + 按钮上方浮出一条提示，开关保持关闭（底盘只做一次缩入回退）。
    val kanaPackSnap by vm.kuromojiPack.state.collectAsState()
    val furiganaPackReady =
        kanaPackSnap.state == com.shiyin.music.data.kuromoji.KuromojiPackManager.State.Installed
    var kanaDenied by remember { mutableStateOf(false) }
    LaunchedEffect(kanaDenied) {
        if (kanaDenied) {
            kotlinx.coroutines.delay(2600)
            kanaDenied = false
        }
    }
    val kanaDenyPulse = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    // V1.1: 跑准确率流水线（Song Override>纠错表>JMdict>Kuromoji>No Reading）。
    // key 含 furiganaRevision，保存/删除 Song Override 后 bump 即重算该曲。
    val segmentsByLine by produceState<List<List<RubySegment>>?>(initialValue = null, ly, vm.furiganaRevision) {
        if (!hasKana) { value = emptyList(); return@produceState }
        value = withContext(Dispatchers.Default) {
            vm.furiganaSegmentsFor(ly)
        }
    }
    // v1.3.x: 开启振假名即自动跑三层增强(UtaTen 权威对照 + LLM 缺口兜底)。
    // 每曲每版本只自动跑一次(evidence 表缓存判重);结果经 furiganaRevision 触发上面的
    // produceState 重算,注音自动刷新。失败各自降级并写 furiganaAssistStatus,调整
    // 弹层里可见并可手动重跑。切歌(ly 变)后对新曲再判一次。
    // v1.3.x 歌词本设置:furiganaAutoVerify 开关(默认 true)管自动校验;hasKana
    // 已确保只有日语歌进这里——中英文歌(hasKana=false)振假名开关根本不显示,
    // 也不会触发联网校验(实测反馈中英文歌也被自动获取振假名,根因是旧代码只靠
    // furiganaOn 判定,而 furiganaOn 在中英文歌上默认 false 但用户可能误触开启;
    // 现在双条件 + 开关只对日语歌可见,语义收紧)。
    // v1.3.x code-review(F2):网络/LLM pipeline 限歌词本实际打开才跑。预热期
    // 只跑本地分词 produceState(那才是 RubyText 换装突发的来源,已隐形期处理掉);
    // 预热期烧 UtaTen/LLM 配额与"完全本地"立场冲突,且设置页文案写的是"打开
    // 歌词本时"。加 vm.lyricsOn 门:打开才跑,关着不烧;打开后 evidence 到达
    // 只 bump furiganaRevision 触发 produceState 重算(RubyText 已挂,只更新读法,
    // 不再是 Text→RubyText 换装突发)。
    LaunchedEffect(furiganaOn, ly, vm.lyricsOn) {
        if (furiganaOn && hasKana && vm.furiganaAutoVerify && vm.lyricsOn) vm.ensureFuriganaEvidence()
    }
    // v1.3.x code-review(F7):切歌清上一首的校验状态(单字段不按曲隔离,旧值
    // 残留新歌弹层)。key 用 mediaId 稳定——offset 微调 copy 不触发清。
    LaunchedEffect(ly.mediaId) { vm.clearFuriganaAssistStatus() }
    // v1.3.x 需求6:切歌/换歌词源 → 同步翻译状态。
    // 键含 lyricsHash:换源或改歌词文本后 hash 变,旧译文自然不再适用(与振假名
    // evidence 同键法)。syncLyricsTranslation 内部对"同曲同版本"直接返回——
    // 关掉歌词本再打开不会误杀正在跑的翻译,也不会把用户隐藏的状态重置。
    //
    // ⚠️ 「恢复」与「自动翻译」必须走**同一个**入口顺序执行,不能拆成两个
    // LaunchedEffect 并发跑:恢复要 await 读库,自动翻译只看内存 → 会抢跑翻一遍,
    // 恢复结果再被"进行中"守卫丢掉(实测反馈"译好的退出后又要重新加载")。
    val trLyricsHash = remember(ly.raw) { com.shiyin.music.data.furigana.LyricsHash.of(ly.raw) }
    LaunchedEffect(ly.mediaId, trLyricsHash, vm.translateAutoForeign) {
        vm.enterLyricsTranslation(ly, vm.translateAutoForeign)
    }
    // V1.1: 长按编辑 Song Override 入口（最小可用）
    var pickerLine by remember { mutableStateOf<Int?>(null) }
    // (lineIndex, segment, currentReading)：按出现位置存，同 surface 多次出现可分别设
    var editing by remember { mutableStateOf<Triple<Int, RubySegment, String>?>(null) }

    // v1.3.x morph P1:歌词本旧下拉退出(7ddb048 nestedScroll+exitDrag)删除——
    // morph overlay 架构下:①位移内层 Column 会被容器 clip 裁掉;②松手
    // requestLyricsExit 又触发 morph 收起,同一次拖拽跑两段位移("执行两次"
    // 实机反馈的根源)。拖拽收起手势由 P3 在 overlay 层重建(设计文档 §3.5,
    // 指针闸门+nestedScroll 守卫双层防御)。listState 提前声明保留(P3 守卫
    // 还要用 canScrollBackward)。
    val listState = rememberLazyListState()
    // 当前行的完整高度可能包含振假名和译文；以其中心对齐底部渐隐之上的安全区中心。
    val bottomFadePx = with(LocalDensity.current) { 110.dp.toPx() }
    // 2026-11-11 编辑弹窗：面板打开时**只有歌词列表区域**缩到 0.985（见下方列表 Box），
    // 顶栏/进度条/播放控件/麦克风逐像素不动。
    // **只在 morph 稳定态叠加** —— morph 动画进行中内容层自己已经有一个 graphicsLayer
    // 在做 scale/translationY，此时再叠一层会互相打架；那种情况下这里恒为 1f，不碰 morph。
    val sheetScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (vm.lySheet) 0.985f else 1f,
        animationSpec = androidx.compose.animation.core.tween(
            240,
            easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f),
        ),
        label = "lySheetScale",
    )
    // 2026-11-12：**不做整页模糊**。
    // 上一版把整页 18dp 模糊掉，结果：①面板背后透出来的是平色，面板看上去变成全黑；
    // ②面板外面整页糊掉，"啥都看不清"。与 v1.4.0 的观感完全相反（v1.4.0 面板是
    // Black@0.78 叠在**清晰**的歌词上，所以能看见歌词形状透出来）。
    // 磨砂感改由"半透明面板 + 面板内局部柔和化"承担，页面上其它区域保持清晰。
    Box(Modifier
        .fillMaxSize()
        .background(safeBg)
    ) {
    Column(
        Modifier
            .fillMaxSize()
    ) {
        // Top bar — three-zone layout (back | title/artist centered | settings+close)
        // mirroring the player's top row so the visual hierarchy matches the
        // page behind. The lyric page previously had nothing on the left
        // (only settings+close on the right), which left the top corner feeling
        // empty — re-adding the centered title + artist fixes that without
        // crowding the lyric body.
        // v1.3.x 歌词本头行三轮定稿:top padding 16→8→4→0(贴到状态栏 inset 下缘,
    // 不画进状态栏前提下的极限);左右 padding 22 与下方歌词列同边界。
    // v1.3.x 第二轮排查补充:padding 对齐的是触区 Box 的边缘,但图标在 38dp
    // 触区内【居中】,字形左/右缘还缩进 ~(38-图标宽)/2 ≈ 7.5dp——视觉上仍没
    // 对齐。改图标贴边:返回键 CenterStart(字形左缘贴内容左边界)、编辑键
    // CenterEnd(字形右缘贴内容右边界),触区大小不变(点击面积不减)。
    Box(
            Modifier
                .fillMaxWidth()
                // J9c（2026-10-27）：底留白 8 → **4dp**。用户："顶栏能不能再削矮一点，
                // 只要不超过歌手名位置。" 只收底部留白（标题自身行高不动）⇒ 顶栏整体矮 4dp、
                // 歌词列表上移 4dp；标题与返回键的相对关系（A33 / I5 定的）逐字未动。
                .padding(start = 22.dp, end = 22.dp, top = 0.dp, bottom = 4.dp),
        ) {
            // v1.3.10 需求 A33(第2版,真机实测反馈):**标题居中 + 返回键不挪位**。
            // 第1版在左侧加 38dp 占位让标题居中,却把返回键一并推右了(真机实测:
            // "最左侧的返回按钮被往右边移动了")——根因是占位与返回键是 Row 里两个
            // 独立兄弟,占位占掉了最左的位置。
            // 现在改 Box + **绝对居中**:标题居中于整行(与左右键数量无关),返回键
            // 单独 CenterStart 贴内容左边界(位置与无校对键时完全一致);标题左右各留
            // [titleInset] 对称内边距——对称所以仍严格居中,且长标题不会钻到图标下面。
            val showCalibKey = vm.tapSyncMode == MainViewModel.TapSyncMode.NotStarted &&
                ly.canAdjust && (unsynced || vm.lyricsCalibAlwaysOn)
            // 右侧键总宽(给标题留位);打轴模式右侧是"已锚定 x/y + 退出键",宽度不定→兜底值。
            val rightKeysW = if (vm.tapSyncMode == MainViewModel.TapSyncMode.NotStarted) {
                (if (showCalibKey) 38.dp else 0.dp) + (if (ly.canAdjust) 38.dp else 0.dp)
            } else 132.dp
            // 2026-10-26（用户："歌词本的返回键跟标题几乎合并在一起了"）：留白 4 → **18dp**。
            // 量出来的病根：外层左右各 22dp、返回键触区 38dp、标题绝对居中且左右各留
            // titleInset ⇒ 标题左缘离返回键触区右缘**只剩 4dp**，长歌名必然贴上去。
            // 18dp 之后左缘距离约 18dp —— 仍是对称留白（标题严格居中不变），只是把间隙拉开。
            val titleInset = maxOf(rightKeysW, 38.dp) + 18.dp
            // v1.3.x 虚影终版(用户三轮反馈定调):问题从来不是图标描边/实心风格,
            // 是图标外那层圆形色块背景本身不该存在。去掉 background(含全部半透明/
            // 黑纱/实心变体),Box 只保留尺寸+clip+clickable 当触区;图标还原描边
            // 风格,直接悬浮在歌词背景上。无底色=无叠加=无虚影。
            // v1.3.x 四项体验:①clickable 无 indication——底色已去,涟漪圈成了
            // 唯一残留的"触碰反馈块",一并去掉(用户:"不需要这个触碰反馈")。
            // ③图标调大调粗补偿存在感(ChevronDown 19→23,Sliders 16→19,描边
            // 用 Lucide 里的加粗变体)。④返回改调 requestLyricsExit()——与物理
            // 返回键同一下拉退出动画,不再瞬间消失(动画状态机在 AppRoot 的
            // Dialog 层,按钮原来直接置 lyricsOn=false 跳过了它)。
            // v1.5.0 定稿:「点击效果要做好」——涟漪已被否，改用**缩放+压暗**
            // （无底色按钮的通用做法，见 ui/components/PressFeedback.kt）。
            val exitSrc = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .windowInsetsPadding(
                        androidx.compose.foundation.layout.WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Horizontal,
                        ),
                    )
                    .size(38.dp)
                    .clip(CircleShape)
                    .pressFeedback(exitSrc)
                    .then(if (interactive) Modifier.clickable(
                        interactionSource = exitSrc,
                        indication = null,
                    ) { vm.requestLyricsExit() } else Modifier),
                contentAlignment = Alignment.CenterStart,
            ) { OIcon(Lucide.ChevronDown, 23.dp, artFg) }
            Column(
                // A33 第2版:标题**居中于整行**(不再用 weight(1f)——那样会被左右键宽窄
                // 影响中心);左右对称内边距 = 较宽一侧的键宽,既保持严格居中又避开图标。
                Modifier.align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = titleInset),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    track.title,
                    style = body(15f, FontWeight.ExtraBold, artFg),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    track.artist,
                    style = body(12f, FontWeight.SemiBold, dimC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // v1.3.x 打轴模式:入口在顶栏右侧(与编辑键并排)。打轴进行中时替换为
            // 「进度 + 退出」。
            // v1.3.10 需求 A26(终版):校对入口的显示规则——
            //  · 默认:**只有未同步(无时间戳、需要人工打轴)的歌词**显示;
            //    正常在线抓到的歌词本来就有时间戳,不该摆一个校对入口在那儿;
            //  · 用户开了「始终显示时间轴校对」后:已同步歌词也常显(便于反复微调)。
            // (中途曾一刀切改成"永远显示",真机实测反馈后收敛回这个规则。)
            if (vm.tapSyncMode == MainViewModel.TapSyncMode.NotStarted) {
                if (showCalibKey) {
                    val calibSrc = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Box(
                        Modifier
                            // 右端锚定;若编辑键也在,则左移一个键宽与它并排(offset 不占布局,
                            // 所以标题的 [titleInset] 计算不受影响)。
                            .align(Alignment.CenterEnd)
                            .offset(x = if (ly.canAdjust) (-38).dp else 0.dp)
                            .size(38.dp)
                            .clip(CircleShape)
                            .pressFeedback(calibSrc)
                            .then(if (interactive) Modifier.clickable(
                                interactionSource = calibSrc,
                                indication = null,
                            ) { vm.tapSyncStart() } else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { OIcon(Lucide.Crosshair, 19.dp, artFg) }
                }
                if (ly.canAdjust) {
                    // v1.3.x 虚影终版:同关闭按钮——无背景,图标悬浮,clickable 触区。
                    // 2026-11-11 编辑弹窗改版：展开时按钮必须浮在遮罩**之上**且带一层白 20%
                    // 圆底（180ms 渐变），否则会被遮罩压暗、弹窗与按钮之间没有衔接。
                    // 遮罩是自绘覆盖层（不是 Dialog/Popup），按钮本来就在它上面，无需重画副本。
                    val slidersSrc = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val slidersBgA by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (vm.lySheet) 0.20f else 0f,
                        animationSpec = androidx.compose.animation.core.tween(180),
                        label = "slidersBtnBg",
                    )
                    SlidersGlyph(
                        tint = artFg,
                        bgAlpha = slidersBgA,
                        // 顶栏图标右缘与左侧返回图标左缘对称；弹窗副本仍与圆底同心。
                        contentAlignment = Alignment.CenterEnd,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .windowInsetsPadding(
                                androidx.compose.foundation.layout.WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Horizontal,
                                ),
                            )
                            // 弹窗挂着时整颗按钮透明（保留布局占位 ⇒ 顶栏不重排）。
                            // 与弹窗里那份的渲染条件同源，二者不会同时可见。
                            .graphicsLayer { alpha = if (hideSlidersButton) 0f else 1f }
                            .pressFeedback(slidersSrc)
                            .then(if (interactive) Modifier.clickable(
                                interactionSource = slidersSrc,
                                indication = null,
                            ) { vm.lySheet = !vm.lySheet } else Modifier)
                            // 弹窗面板的落点与小三角都按按钮的**实际**位置算；同时上报图标色，
                            // 供弹窗在遮罩之上重画一份"不压暗"的按钮副本。
                            .onGloballyPositioned {
                                onSlidersBounds(it.boundsInWindowExt(), artFg)
                            },
                    )
                }
            } else {
                // 打轴模式顶栏:进度 + 退出。A33 第2版:Box 父级下这三个子项必须自己
                // 横排 + 靠右锚定(原来的 Row 父级已换成 Box,否则会叠在一起)。
                Row(
                    Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tapped = lines.count { it.timeMs != null }
                    Text(
                        "已锚定 $tapped / ${lines.size}",
                        style = body(13f, FontWeight.Bold, artFg),
                    )
                    Spacer(Modifier.size(10.dp))
                    val exitTapSrc = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .pressFeedback(exitTapSrc)
                            .then(if (interactive) Modifier.clickable(
                                interactionSource = exitTapSrc,
                                indication = null,
                            ) { vm.tapSyncExit() } else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { OIcon(Lucide.Close, 19.dp, artFg) }
                }
            }
        }

        // lyric lines, auto-centered on the active line
        // (listState 已提前声明在 Box 顶部:下拉退出的 nestedScroll 连接子要用)
        // v1.3.0: 切歌立刻回顶——此前 listState 跨曲保留,新歌 activeI 从同值出发时
        // LaunchedEffect(activeI) 不触发,列表停在上首歌滚到的位置,等唱到那行才跳
        // (用户:"切到下一首时歌词还停留在最后的位置,应该是下一首自动更新到最上面")。
        // 换曲瞬间先无动画归零,让跟随从第一行/前奏位置重新开始。
        LaunchedEffect(track.id) {
            // v1.3.x morph P2(§3.4-4 锚行对齐):overlay 架构下首次组合即预滚到
            // 当前播放行(与跟行同公式无动画版)——morph 交叉淡化区间里预览当前行
            // 与列表该行位置对齐,锚行视觉位移 ≤8dp。旧"切歌回顶"语义由 morph
            // 时代替:overlay 每次进入都是新组合,每次都滚到 activeI。
            // v1.3.x 预组合:预热期也跑这条(把双窗口测量+预滚搬到隐形期)。
            // v1.3.x 滚动位置修正:计算 scrollOffset 时减去当前行高度的一半,
            // 让当前行的**中心**（而非顶部）对齐到视口中心,避免"看起来在前1-2行"。
            if (activeI >= 0) {
                val viewport = listState.layoutInfo.viewportSize.height
                val itemHeight = listState.layoutInfo.visibleItemsInfo
                    .find { it.index == activeI }?.size ?: 0
                listState.scrollToItem(activeI, scrollOffset = -(viewport / 2 - 60) + itemHeight / 2)
            } else {
                listState.scrollToItem(0)
            }
        }
        // v1.3.x 预组合:打开瞬间(interactive false→true)补一次无动画归位——
        // 预热期列表停在挂载时的行,用户停几秒后打开时 activeI 可能已推进数行;
        // 在 frame 0(content alpha=0,fracRange(0,.40,.65))做掉,不可见。全新
        // 挂载路径(fallback)与上条 track.id 预滚同目标,第二次 scrollToItem 无
        // 触发位移=无开销。
        // v1.3.x 滚动位置修正:同上,计算时减去当前行高度的一半。
        LaunchedEffect(interactive) {
            if (interactive && activeI >= 0) {
                // v1.5.0 A50:重进歌词本,当前行滚到**视口中间**而不是停在最底。
                // 前两个 LaunchedEffect 跑的时候 layoutInfo 可能还没测量完
                // (viewport=0 → scrollOffset=0,当前行没被居中)。这里**有界重试**等
                // 布局就绪(最多 10 帧)再滚一次;与上两条同目标,无位移时无开销。
                var viewport = 0
                var tries = 0
                while (viewport == 0 && tries < 10) {
                    androidx.compose.runtime.withFrameNanos { }
                    viewport = listState.layoutInfo.viewportSize.height
                    tries++
                }
                if (viewport > 0) {
                    val itemHeight = listState.layoutInfo.visibleItemsInfo
                        .find { it.index == activeI }?.size ?: 0
                    listState.scrollToItem(activeI, scrollOffset = -(viewport / 2 - 60) + itemHeight / 2)
                }
            }
        }
        // v1.3.x 滚动流畅度(实测反馈"逐行切换僵硬、帧率低,想要振假名切换那种
        // 流畅度"):animateScrollToItem 用默认 spring,与全页 240ms FastOutSlowIn
        // 动画语言不一致。可见行(逐行推进的常态)改 animateScrollBy 精确差值,
        // spec 统一 240ms FastOutSlowIn——与行高/振假名动画同节奏;不可见行
        // (seek 大跳)保留 animateScrollToItem。item.offset 即该行顶部当前在
        // 视口中的位置,滚动差 = offset − (视口半高−60),正值向上滚。
        // v1.3.x morph P2(§3.4-5 跟行暂停):morph 进行中(progress<0.95)跳过,
        // 避免动画中途列表自己滚(锚行已由上条预滚对齐)。
        // v1.3.x 预组合:预热期(!interactive)不跟行——隐形滚动白费,打开时由
        // LaunchedEffect(interactive) 补位。
        // v1.3.x 需求6:键里加上"译文是否显示"——译文出现/隐藏会让**每一行变高变矮**,
        // 活动行的屏上偏移随之变化(上方 20 行各长 21dp,活动行就偏了 400+dp)。
        // 复用同一套精确差值滚动重新居中,不另写一份(否则两套滚动逻辑会打架)。
        // 收窄订阅:用 derivedStateOf 只盯这个布尔,避免 byLine 每次变化都全页重组。
        val trVisible by remember { androidx.compose.runtime.derivedStateOf { vm.lyricsTranslation.hasContent } }
        // v1.3.x 打轴模式:当前待锚定行自动滚动到可视区居中——锚定后前进到下一句
        // 时,用户不需要手动找回焦点(实测反馈 Bug A 的交互层修复:打轴模式下
        // 当前行始终在可视区中央,点击屏幕任意位置即可锚定)。
        LaunchedEffect(vm.tapSyncCurrentLine, vm.tapSyncMode) {
            if (vm.tapSyncMode != MainViewModel.TapSyncMode.InProgress) return@LaunchedEffect
            if (!interactive) return@LaunchedEffect
            val info = listState.layoutInfo
            val viewport = info.viewportSize.height
            val target = info.visibleItemsInfo.firstOrNull { it.index == vm.tapSyncCurrentLine }
            if (target != null) {
                val rowCenter = target.offset + target.size / 2f
                val safeBottom = viewport - bottomFadePx
                val d = rowCenter - safeBottom / 2f
                if (kotlin.math.abs(d) > 0.5f) {
                    listState.animateScrollBy(
                        d.toFloat(),
                        // 2026-10-26 跟行流畅度：240ms 在 60Hz 下只有 15 帧、最大单帧位移
                        // 8.18dp（人眼阈值约 4dp）⇒ "一格一格跳"。700ms → 42 帧、单帧约 2.9dp。
                        // 与下面正常跟行那处**保持一致**（打轴模式同样按行居中滚动）。
                        tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    )
                }
            } else {
                listState.animateScrollToItem(vm.tapSyncCurrentLine, scrollOffset = -(viewport / 2 - 60))
            }
        }
        // v1.5.0 单曲循环重启（真机报障）：循环进入下一轮时 track.id 不变
        // （媒体项没换，上面的 LaunchedEffect(track.id) 不会跑），activeI 从末行跳回 -1
        // （前奏无焦点）——旧代码 `if (activeI >= 0)` 直接跳过，列表整段前奏停在上一轮
        // 的末尾，直到第一句唱响才跳回开头。修复：盯住「有焦点→无焦点」这个**边沿**
        // （循环重启 / seek 到首行之前都会走到），无动画回顶。
        // ⚠️ 只在边沿触发：未打轴歌词 activeI 恒 -1 永远不进这个分支；用户手动浏览
        // （activeI 不变，effect 不重跑）也不打扰。
        var prevActiveI by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
        // 2026-10-22 真机报障「唱到下一句时整段歌词要跟行，滑动浏览会停住划不动」：
        // 跟行用 animateScrollBy/animateScrollToItem，用户正在拖动时两者抢手势，
        // 动画会把手指的滚动拽回去。修法：
        //  · 手指一按下拖动（isDragged=true）就把跟行 effect **取消**（isDragged 进 key）；
        //  · 松手后再静默 2.5 秒才恢复自动跟行（用户在看前面几句时不被拽走）。
        val listIsDragged by listState.interactionSource.collectIsDraggedAsState()
        var followPauseUntil by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
        // 2026-10-23（外部复核发现）：静默期必须在**起手与抬手两个边沿**都重置。
        // 只锚在起手的话，一次超过 2.5 秒的长拖动会在抬手时得到一个负数 wait，
        // 跟行动画立刻把列表从用户看的位置拽走（"松手就被抢"）。
        // wasDragged 保证首次组合（listIsDragged 初始 false）不会平白延迟第一次跟行。
        var wasDragged by remember { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(listIsDragged) {
            if (listIsDragged) {
                wasDragged = true
                followPauseUntil = android.os.SystemClock.elapsedRealtime() + 2500L
            } else if (wasDragged) {
                followPauseUntil = android.os.SystemClock.elapsedRealtime() + 2500L
            }
        }
        LaunchedEffect(activeI, trVisible, listIsDragged) {
            if (!interactive) { prevActiveI = activeI; return@LaunchedEffect }
            if (vm.morph.progress.value in 0.001f..0.949f) { prevActiveI = activeI; return@LaunchedEffect }
            if (listIsDragged) { prevActiveI = activeI; return@LaunchedEffect }
            val wait = followPauseUntil - android.os.SystemClock.elapsedRealtime()
            if (wait > 0) kotlinx.coroutines.delay(wait)
            if (activeI >= 0) {
                val info = listState.layoutInfo
                val viewport = info.viewportSize.height
                val target = info.visibleItemsInfo.firstOrNull { it.index == activeI }
                if (target != null) {
                    val rowCenter = target.offset + target.size / 2f
                    val safeBottom = viewport - bottomFadePx
                    val d = rowCenter - safeBottom / 2f
                    if (kotlin.math.abs(d) > 0.5f) {
                        listState.animateScrollBy(
                            d.toFloat(),
                            // 2026-10-26 跟行流畅度（用户："像只有 30 帧，不丝滑"）：
                            // 240ms 在 60Hz 下只有 15 帧、最大单帧位移 8.18dp（人眼阈值约 4dp）
                            // ⇒ "一格一格跳"。700ms → 42 帧、单帧约 2.9dp。
                            // 安全：LaunchedEffect(activeI) 在 activeI 变化时会取消上一个协程，
                            // 长动画只会平滑衔接，不会与下一行堆积。
                            tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                        )
                    }
                } else {
                    // 自动归位(用户用手滑到别处、松手后回到正在唱的地方)。目标行**不在**
                    // 可视区,原来直接 animateScrollToItem —— 它内部是默认 spring,与跟行
                    // 那条 animateScrollBy(tween 700 / FastOutSlowIn) 不是一套语言,长距离
                    // 读作"一顿一顿"(用户反馈)。改成复用跟行同一套:先按可视区平均行高
                    // 外推大致距离,animateScrollBy 走同一条 tween 滚到目标行**附近**;
                    // 落位仍交给原来的 animateScrollToItem(此时只剩不到四分之一屏,
                    // 短距离下 spring/tween 无差别),所以最终位置与旧行为逐像素一致。
                    // 预留 0.25 屏余量:绝不越过终点,避免"冲过去再倒回来"的回弹。
                    val vis = info.visibleItemsInfo
                    val first = vis.firstOrNull()
                    val last = vis.lastOrNull()
                    if (first != null && last != null && last.index > first.index) {
                        val avg = ((last.offset + last.size - first.offset) /
                            (last.index - first.index + 1)).coerceAtLeast(1)
                        val est = (first.offset + (activeI - first.index) * avg - (viewport / 2 - 60)).toFloat()
                        val pre = if (est > 0f) est - viewport * 0.25f else est + viewport * 0.25f
                        if (kotlin.math.abs(pre) > viewport * 0.5f) {
                            listState.animateScrollBy(
                                pre,
                                tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                            )
                        }
                    }
                    listState.animateScrollToItem(activeI, scrollOffset = -(viewport / 2 - 60))
                }
            } else if (prevActiveI >= 0) {
                listState.scrollToItem(0)
            }
            prevActiveI = activeI
        }
        // v1.3.x 渐隐遮罩第三稿(实机打回两轮后定稿):上一稿把 DstIn+drawWithContent
        // 挪到外层 Box 却没带 Offscreen 离屏隔离——DstIn 失去隔离边界后把页面背景
        // 一起挖穿,播放条上方一条带透出 Dialog 窗口背后的播放页(实机:能看到
        // 播放页按钮位置,点击无响应)。弃用 DstIn:滚动内容上方叠一层与页面同色
        // (safeBg)的透明渐变——文字"渐隐入背景色"视觉等价,零混合模式,物理上
        // 不可能挖穿任何层。纯绘制,不拦截触摸(无 clickable 即不参与命中)。
        // v1.3.x morph P3(§3.5):列表区 bounds 上报给 overlay 指针闸门(chrome 区
        // = 列表区外);nestedScroll 守卫(§3.5-2 兜底):指针闸门没截住的"列表在
        // 顶+向下"剩余 delta 全量消费喂 morph 拖拽,不让它冒到播放 sheet 的
        // anchoredDraggable(§1.2 结构性风险:pre 派发 sheet 连接子先看到)。
        androidx.compose.runtime.LaunchedEffect(listState) {
            androidx.compose.runtime.snapshotFlow { !listState.canScrollBackward }
                .collect { vm.lyricsListAtTop = it }
            // （上面这条保留给其他读点；手势闸门改用下面这个**即时**闭包）
        }
        // 2026-10-22：给下拉闸门一个**即时**判定 —— snapshotFlow 是异步写的，
        // 快速滑动/长按拖动时可能拿旧值，导致"不在顶部也能拉下"的误触。
        androidx.compose.runtime.LaunchedEffect(listState) {
            // 2026-10-23（外部复核发现）：这里**不能**带 isScrollInProgress。
            // 本列表自己刚开始被拖动时（正是越过 slop 的那一帧）以及每次跟行动画
            // 运行期间它都是 true —— 而闸门恰好在越过 slop 时回来复查这个值，
            // 于是读成"不在顶部"，本次下拉被静默否决，用户读作"有时能拉有时不能"。
            // 判据只留 canScrollBackward：它表达"内容真的从顶部滚走了"，才是
            // "起手在顶、中途被跟行带走"的真实信号。起手在顶即可拉
            //（定稿 明确要求：滑到顶接着往下滑就应该能拉，不要加稳定期）。
            vm.lyricsAtTopNow = { !listState.canScrollBackward }
        }
        // v1.3.x 第6轮反馈:下拉退出的**唯一起手判据**是"本手势按下那一刻列表是否在顶"。
        // 该判据由 LyricsMorphOverlay 的指针闸门独占实现(它在 awaitFirstDown 时读
        // vm.lyricsListAtTop 做快照,再决定是否 dragging→morph.onDrag),因为那边
        // 能在 Initial pass 抢在播放 sheet 的 anchoredDraggable 之前消费事件。
        //
        // ⚠️ 这里原先还有一份"起手快照 + 喂 morph"的兜底副本,已删除,原因有两条:
        //  1) 它**不生效**:快照是普通局部 var,被 pointerInput(Unit) 冻结成陈旧闭包
        //     (block 只在首个指针事件时取一次,key 不变就不会重跑),而 nestedScroll
        //     每次重组都是新的匿名对象、读的是**新的** Ref —— 写与读指向不同对象,
        //     守卫恒为 false。更糟的是它**非确定性**:两次组合之间若没有重组,两边
        //     恰好共用同一个 Ref,这条路径又活了。
        //  2) 它**冗余**:闸门在 Initial pass 已消费指针,LazyColumn 的 drag 起不来、
        //     也就不会派发 nested-scroll delta,这条路径只可能在"闸门没消费"时触发,
        //     而那正是它不该驱动的状态(会重复喂 morph)。
        // 保留的职责只剩一条:消费中途到顶的向下 delta,不让它冒泡到播放 sheet。
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // 2026-11-11 编辑弹窗：0.985 只加在歌词列表这一层（transformOrigin 默认
                // 即该区域中心）。顶栏、进度条/时间、播放控件、麦克风都不在这层里 ⇒
                // 弹窗开合时它们逐像素不动。morph 进行中恒 1f，不与内容层 scale 叠加。
                .graphicsLayer {
                    val s = if (morphProgress() >= 0.999f) sheetScale else 1f
                    scaleX = s
                    scaleY = s
                }
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInWindowExt()
                    vm.lyricsListTopPx = b.top
                    vm.lyricsListBottomPx = b.bottom
                }
                // v1.3.x 第9项:撤掉"点屏幕任意位置锚定当前行"的全屏点击层。
                // 校准改成"点某一行=选中它、点该行时钟=把当前播放时间绑给它",
                // 全屏点击锚定与新交互冲突,且会让选句丢失上下文。
                .nestedScroll(object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                    override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                        // 只拦"列表在顶+向下+用户拖拽"——其余全放行。
                        // bug⑤ 第2轮:加 source==Drag 过滤——SideEffect(程序滚动,
                        // 跟行 animateScrollBy)在列表恰好在顶时产生的 delta 也流过这里,
                        // 不滤的话唱到下一句 morph 自己动(无用户手势的"自动收起")。
                        if (available.y > 0f && !listState.canScrollBackward &&
                            source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput
                        ) {
                            // 中途到顶的手势:delta 仍消费(防冒泡到播放 sheet 的
                            // anchoredDraggable)但**不喂 morph**——起手不在顶的手势
                            // 永不转收起(用户规则)。想收起请抬手重新起一手。
                            return available
                        }
                        return androidx.compose.ui.geometry.Offset.Zero
                    }
                }),
        ) {
        LazyColumn(
            state = listState,
            // v1.3.x 预组合:预热期(!interactive)关用户滚动——零命中测试(滚动手势
            // 不进列表,触摸穿透到播放页卡片/按钮)。userScrollEnabled=false 时
            // LazyList 不挂 scrollable 修饰符(源码 .then(if(userScrollEnabled))。
            userScrollEnabled = interactive,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 10.dp, bottom = 150.dp),
        ) {
            itemsIndexed(lines) { i, line ->
                // v1.3.x 跟行滚动卡顿修复(疑点4):activeI 的读点从 item lambda 挪到
                // item 内部的 derivedStateOf——行推进时只有 isActive 结果变化的
                // item 重组(真正变色/变化的那一两行),其余可见行完全跳过。
                // 原实现 i <= activeI 直接读在 lambda 里,activeI 一变整个 items
                // 块失效重跑,@Immutable 只帮"参数没变跳过 Composable 调用",
                // 不帮"lambda 本身失效重跑"——行推进仍拖全列表可见行重组。
                val isActive by androidx.compose.runtime.remember(ly) {
                    // 第9项 A:无时间戳歌词**默认整列全亮**——它不是"还没唱到"，
                    // 而是根本没有时间轴可依，所以不参与 i <= activeI 的时间判断。
                    // 同时:key 用 ly——原来 remember 无键，切歌后 item 槽位复用会
                    // 继续持有**上一首**的闭包（activeI 是旧的 State 引用），高亮跟着
                    // 上一首的时间走。
                    androidx.compose.runtime.derivedStateOf {
                        !ly.parsed.synced || i <= activeI
                    }
                }
                // v1.3.x 打轴模式:当前待锚定行高亮——背景色块 + 加粗 + accent 色,
                // 与普通行/已播放行视觉上明确区分。已锚定行左侧加小圆点标记。
                val isTapSyncCurrent = vm.tapSyncMode == MainViewModel.TapSyncMode.InProgress && i == vm.tapSyncCurrentLine
                val isTapped = line.timeMs != null
                // 仅用于抑制涟漪(indication = null);不再挂 Press/Release 诊断收集器。
                val rowClickSrc = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        // v1.3.x 打轴模式:打轴模式下禁用歌词行原有点击行为(防冲突),
                        // 全屏点击由外层 pointerInput 接管(见下方 tapSyncTapBox)。
                        // v1.3.x 第9项:校准模式点某一行 = 把它设为当前校准目标
                        // (与 index 绑定,不依赖列表位置);时钟按钮另有其职(绑定当前播放时间)。
                        // 正常模式保持原有的 seek/长按行为。
                        .then(
                            when {
                                vm.tapSyncMode == MainViewModel.TapSyncMode.InProgress -> Modifier.clickable(
                                    interactionSource = rowClickSrc,
                                    indication = null,
                                ) { vm.calibSelect(i) }
                                interactive && vm.tapSyncMode == MainViewModel.TapSyncMode.NotStarted -> Modifier.combinedClickable(
                                    interactionSource = rowClickSrc,
                                    indication = null,
                                    onClick = {
                                        // v23: target 是**当前曲目内**的毫秒(时间戳/按行数均分),
                                        // 必须走 seekToDisplayMs —— 走 seekToMs 会被当成整轨文件
                                        // 绝对坐标,拆分单曲下 seek 到区间外 → 边界检查切到第一首
                                        // (真机实测:"点歌词行会退出播放,转到专辑的第一首歌")。
                                        val target = line.timeMs?.let { (it - ly.offsetMs).coerceAtLeast(0) }
                                            ?: (i.toLong() * durMs / lines.size.coerceAtLeast(1))
                                        vm.player.seekToDisplayMs(target)
                                    },
                                    onLongClick = {
                                        // V1.1: 长按带振假名的行 → 打开该行注音段选择器（编辑 Song Override）
                                        if (furiganaOn && hasKana && segmentsByLine != null) pickerLine = i
                                    },
                                )
                                else -> Modifier
                            }
                        )
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // v1.3.x 打轴模式:已锚定行左侧小圆点标记(已打轴的行有记号,
                    // 未打轴的行没有——一眼看出哪些已锚定)。
                    if (isTapped && vm.tapSyncMode == MainViewModel.TapSyncMode.InProgress) {
                        Box(
                            Modifier.size(6.dp).clip(CircleShape).background(artFg),
                        )
                        Spacer(Modifier.size(6.dp))
                    }
                    // v1.2.0 #1a: 句间过渡用 animateColorAsState 渐变，不再硬切。
                    // v1.3.x 打轴模式修正(实测反馈"打轴根本没有变亮"):打轴模式下
                    // **只有当前待锚定行亮**,其余行(含已唱过的)全部暗——聚光灯效果,
                    // 跟唱的反转。原实现 isTapSyncCurrent 和 isActive 都是 artFg,
                    // 播放中已唱行也在亮,当前行混在里面完全看不出。
                    val lineColor by androidx.compose.animation.animateColorAsState(
                        when {
                            vm.tapSyncMode == MainViewModel.TapSyncMode.InProgress ->
                                if (isTapSyncCurrent) LyricText else lyricInactiveC
                            // 未打轴时 activeIndex 恒 -1:刚点时钟锚定的那一行单独亮起
                            // (需求要求"像被唱到了一样")。
                            unsynced && i == tappedLine -> LyricText
                            // v1.3.x 歌词颜色档:行色用歌词色路(LyricText/lyricInactiveC),
                            // 不再用 artFg——否则改歌词颜色会连带整页图标/按钮变色。
                            else -> if (isActive) LyricText else lyricInactiveC
                        },
                        animationSpec = tween(220),
                        label = "lineColor",
                    )
                    val rubySegs = segmentsByLine?.getOrElse(i) { null }
                    // v1.3.x 动画重构(实机验证打回后重做):hp/kp 必须在
                    // furiganaOn 分支【外】——此前写在分支内,开启时 RubyText
                    // 首次组合 animateFloatAsState 初始值=目标值(无 0→1 可播),
                    // 关闭时整支卸载动画状态机直接销毁,两个方向都瞬间跳变。
                    // 现在振假名可用的日文行【始终挂载 RubyText】不随开关装卸,
                    // p=0 时渲染与 Text 分支逐字节一致(无槽行高=调用方 36sp),
                    // 开关切换由 hp/kp 连续驱动过渡。
                    val hasRubyLine = hasKana && rubySegs != null
                    // 单进度 hp 同步驱动行高增量+文字下沉("腾出空间"和"文字
                    // 下沉"一个连贯动作),假名淡入+从稍高处下滑归位。
                    // v1.3.x 反馈:关闭也改同 240ms——原"kp 110ms 先淡出、hp 240ms
                    // 再收拢"两段式被用户指认拖沓("一步到位,收纳和调整高度一步进行")。
                    // 现在开/关都是 hp/kp 同 240ms 同步驱动(淡出与收拢同时进行)。
                    val hp by androidx.compose.animation.core.animateFloatAsState(
                        if (furiganaOn && hasRubyLine) 1f else 0f,
                        animationSpec = tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                        label = "rubyHp",
                    )
                    val kp by androidx.compose.animation.core.animateFloatAsState(
                        if (furiganaOn && hasRubyLine) 1f else 0f,
                        animationSpec = tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                        label = "rubyKp",
                    )
                    // v1.3.x 需求6:译文挂在原文下方。weight(1f) 从原文两分支移到外层
                    // Column(原文两分支改 fillMaxWidth),译文另起一行;缺行的行不渲染
                    // 占位文案(宁可缺行不可错行——该行无译文就是真的没译出来)。
                    // v1.3.x 反馈第3轮:【去掉 animateContentSize】——它包着原文+译文
                    // 整列,振假名 Canvas 行高变化也被它二次动画化(位置/高度全被打乱,
                    // 真机实测"比上一版还差、出来的位置都变了")。高度变化交给自然
                    // 重组(即时),淡入淡出+下滑由 trProgress 一条动画驱动(一步到位,
                    // 无第二条赛跑)。
                    Column(Modifier.weight(1f)) {
                        if (hasRubyLine) {
                            RubyText(
                                text = line.text,
                                segments = rubySegs,
                                style = body(26f, FontWeight.ExtraBold, lineColor)
                                    .copy(lineHeight = 36.sp),
                                color = lineColor,
                                modifier = Modifier.fillMaxWidth(),
                                heightProgress = hp,
                                kanaProgress = kp,
                            )
                        } else {
                            Text(
                                line.text,
                                style = body(26f, FontWeight.ExtraBold, lineColor)
                                    .copy(lineHeight = 36.sp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val trText = if (vm.lyricsTranslation.hasContent) {
                            vm.lyricsTranslation.translationFor(i)
                        } else {
                            null
                        }
                        // v1.3.x 需求6 修补:译文弹入/收起**真正一步到位**。
                        // lastTrText 保留退出动画期间的旧值,trProgress 归零前始终渲染。
                        // v1.3.x 反馈①(收起卡顿):条件分支让 Text 在淡出期间占位、归零瞬间
                        // 移除——布局塌陷。改:高度由 trProgress 直接驱动,
                        // 与 alpha/translationY 同一条动画——收字与收高同时进行,无第二条。
                        // trProgress 归零后 displayTr=lastTrText 仍渲染但 height=0+alpha=0,
                        // 零占位零可见,不塌陷。
                        // ⚠️ 必须按曲 key:歌词本是同窗口 overlay,切歌不重建组合,不 key 的话
                        // 上一首的译文会在新歌页面上淡出 240ms(用户会看到"串台")。
                        var lastTrText by remember(ly.mediaId) { mutableStateOf<String?>(null) }
                        if (trText != null) lastTrText = trText
                        val trProgress by androidx.compose.animation.core.animateFloatAsState(
                            if (trText != null) 1f else 0f,
                            animationSpec = tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                            label = "trProgress",
                        )
                        // v1.3.x 反馈⑤:译文颜色与正文**同步渐变**——正文用 animateColorAsState
                        // (220ms),译文此前是 if 瞬间切换(真机实测"正文亮的比翻译慢")。
                        // 同一 animateColorAsState 同一 spec:两者同时开始、同时到达。
                        // v1.3.x 反馈⑩(译文与正文不同时亮起/部分行只有翻译亮):原实现 trColor
                        // 直接读 `i <= activeI`(组合级),而 lineColor 走 derivedStateOf(延迟读)。
                        // 两条路径对 activeI 的快照时机不同,行推进瞬间同一行正文与译文短暂
                        // 不同步。改:trColor 也用 derivedStateOf 派生 isActive,与正文同源。
                        val trActive by androidx.compose.runtime.remember(ly) {
                            // 与正文同源（第9项：正文/翻译必须基于**同一个** active 状态）：
                            // 无时间戳歌词同样是"全亮"，不各算各的。
                            androidx.compose.runtime.derivedStateOf {
                                !ly.parsed.synced || i <= activeI
                            }
                        }
                        val trColor by androidx.compose.animation.animateColorAsState(
                            // 译文是歌词内容的一部分,跟歌词色路(LyricText),不用控件色路。
                            if (trActive) LyricText.copy(alpha = 0.85f) else lyricInactiveC,
                            animationSpec = tween(220),
                            label = "trColor",
                        )
                        val displayTr = trText ?: lastTrText
                        // 译文弹入/收起 = **高度驱动展开**,与振假名(RubyText 的
                        // heightProgress)同一种手感:容器高度随 trProgress 长开、
                        // clipToBounds 把文字按"卷帘"露出。v1.3.x 曾把这里改成
                        // "内容撑开 + 只有 alpha/translationY",展开失去高度维度,
                        // 真机实测"弹出手感不流畅了"——改回高度驱动。
                        //
                        // 与旧版的唯一区别:高度按**实测行数**算(trFullH = 行高 × 行数),
                        // 不再写死单行。因此长译文换行后完整显示(需求:译文不被截断),
                        // 而展开过程依旧是顺滑的卷帘,而不是"瞬间占满再淡入"。
                        // 行高用 21.sp.toDp() 随字号缩放(fontScale 大时不会裁字)。
                        var trFullH by remember(ly.mediaId) { mutableStateOf(0.dp) }
                        val trLineH = with(androidx.compose.ui.platform.LocalDensity.current) { 21.sp.toDp() }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height((5.dp + trFullH) * trProgress)
                                .clipToBounds(),
                        ) {
                            if (displayTr != null && trProgress > 0f) {
                                Text(
                                    displayTr,
                                    style = body(14f, FontWeight.Bold, trColor)
                                        .copy(lineHeight = 21.sp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            alpha = trProgress
                                            translationY = (1f - trProgress) * 6.dp.toPx()
                                        }
                                        .padding(top = 5.dp),
                                    onTextLayout = { r ->
                                        // 首次布局即拿到真实行数;trProgress 从 0 长开的
                                        // 240ms 内完成修正,肉眼不可辨。
                                        trFullH = trLineH * r.lineCount
                                    },
                                )
                            }
                        }
                    }
                    // v1.3.x 第9项 D/E/Q:校准模式下每行右侧是**固定时间区**——
                    // 上=时钟(把当前播放时间绑为本行时间戳),下=时间胶囊(本行已绑定的
                    // 时间戳)。宽高固定,歌词一行还是两行都不影响它的位置(不会跑到文字
                    // 行尾)。**正常模式不显示**(第9项 C:时钟只在校准模式出现;
                    // 原来只在"无时间戳歌词"下常驻,正常阅读时也挂着,已撤)。
                    if (vm.tapSyncMode == MainViewModel.TapSyncMode.InProgress) {
                        CalibTimeArea(
                            timeMs = vm.calibDisplayLines.getOrNull(i)?.timeMs,
                            selected = i == vm.tapSyncCurrentLine,
                            atBoundary = i == vm.tapSyncCurrentLine && vm.calibAtBoundary,
                            fg = LyricText,
                            bg = safeBg,
                            enabled = interactive,
                            onClock = { vm.calibSelect(i); vm.calibBindCurrentTime() },
                        )
                    }
                }
            }
        }
            // 底部渐隐:叠一层 safeBg 透明渐变(压在滚动内容之上)。同 DstIn 旧版
            // 的视觉(文字在底缘渐隐),但无混合模式;宽度和列表对齐(含 22dp 边距外
            // 的整宽,与旧行为一致——旧 DstIn 作用域也是整个列表宽度)。
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(safeBg.copy(alpha = 0f), safeBg))),
            )
            // 2026-10-27（用户："最上面一行歌词只显示一半，比如「金」只剩两个「日」"）：
            // **顶部**对称加一条渐隐。根因不是偶发 bug，是布局必然——跟行要把活动行拉到
            // `视口/2 - 60`，而列表 contentPadding.top 只有 10dp ⇒ 活动行还在列表前 5-6 行时，
            // 得"滚到负位置"才居中，可列表滚不动 ⇒ 该行被顶出视口、上半被 LazyColumn 裁掉。
            // 遮罩让文字**淡出到背景色**：视觉上是自然消失，而不是被刀切。
            // ⚠️ 方向与底部那条**正好相反**：顶部不透明 → 下方透明。
            // 纯绘制、零性能开销、**不动任何布局/滚动逻辑**（文档第二步的"限制滚动"等反馈再定）。
            // J9a/J9b（2026-10-27）——用户装机后三条反馈里的前两条：
            //  ① "第一行不该有渐隐，它不可能往上挤" ⇒ 遮罩**只在列表已滚离顶部时才出现**。
            //     判据读 firstVisibleItemIndex / firstVisibleItemScrollOffset；**在 graphicsLayer
            //     的 lambda 里读**属于绘制期读取 ⇒ 不触发重组（与上面那条"重组风暴"的教训一致）。
            //  ② "渐隐感觉加太多了" ⇒ 高度 90 → **64dp**，并改用 colorStops 让渐变更"陡"
            //     （到 50% 处已全透明 ⇒ 真正的渐变带 ≈32dp，不再铺满整条）。
            // （第三条"顶栏削矮"见上方 header 的 padding。）
            val topFadeVisible by remember {
                androidx.compose.runtime.derivedStateOf {
                    listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
                }
            }
            val topFadeAlpha = androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (topFadeVisible) 1f else 0f,
                animationSpec = tween(180),
                label = "lyricsTopFade",
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.TopCenter)
                    .graphicsLayer { alpha = topFadeAlpha.value }
                    .background(
                        Brush.verticalGradient(
                            0f to safeBg,
                            0.5f to safeBg.copy(alpha = 0f),
                            1f to safeBg.copy(alpha = 0f),
                        )
                    ),
            )
        } // 渐隐遮罩包裹 Box 闭合

        // v1.3.x 打轴模式:底部控制条替换——进行中显示撤销/跳过/微调;预览模式
        // 显示确认/放弃。普通模式保持原播放控制条。
        if (vm.tapSyncMode == MainViewModel.TapSyncMode.InProgress) {
            Column(
                Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 进度条(可拖动,打轴时需要精确定位)
                val dispDurMs = vm.player.displayDurationMs().takeIf { it > 0 } ?: durMs
                val pct = if (interactive && dispDurMs > 0) (vm.player.displayPositionMs().toFloat() / dispDurMs).coerceIn(0f, 1f) else 0f
                var scrubFraction by remember { mutableStateOf<Float?>(null) }
                val shownPct = scrubFraction ?: pct
                val shownPosMs = (scrubFraction?.let { it * dispDurMs } ?: if (interactive) vm.player.displayPositionMs() else 0L).toLong()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .then(if (interactive) Modifier.pointerInput(durMs) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    event.changes.firstOrNull()?.let { change ->
                                        val f = (change.position.x / size.width).coerceIn(0f, 1f)
                                        scrubFraction = f
                                        change.consume()
                                    }
                                } while (event.changes.any { it.pressed })
                                scrubFraction?.let { vm.player.seekToDisplayFraction(it) }
                                scrubFraction = null
                            }
                        } else Modifier),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(btnBg))
                    Box(Modifier.fillMaxWidth(shownPct).height(4.dp).clip(RoundedCornerShape(2.dp)).background(artFg))
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        formatDuration(shownPosMs / 1000),
                        style = body(11.5f, FontWeight.Bold, dimC),
                        modifier = Modifier.width(44.dp),
                    )
                    Text(
                        formatDuration(durMs / 1000),
                        style = body(11.5f, FontWeight.Bold, dimC),
                        modifier = Modifier.width(44.dp),
                        textAlign = TextAlign.End,
                    )
                }
                // 第9项 O/P:当前播放时间是**独立的读数行**（在按钮行上方），
                // 与"每行已绑定的时间戳"是两回事;显示到毫秒（校准需要看这个精度）。
                Text(
                    calibStamp((if (interactive) vm.player.displayPositionMs() else 0L)),
                    style = body(12f, FontWeight.Bold, dimC),
                )
                // 第9项 O:播放/暂停**严格居中**。顺序为 撤销 / -0.5s / -0.1s / ▶ /
                // +0.1s / +0.5s / 跳过——左右两组宽度对称(44+40+40 = 40+40+44),
                // 中间的 ▶ 严格落在控制区正中;撤销/跳过在两侧,±微调贴着 ▶。
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 撤销——打轴模式按钮加大到 44dp,加边框让涟漪反馈在封面取色
                    // 背景下可见(实测反馈"按钮没有反馈":36dp 小按钮 + 无底纹
                    // 涟漪在深色背景上几乎看不见)。
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(btnBg)
                            .border(1.dp, artFg.copy(alpha = 0.2f), CircleShape)
                            .then(if (interactive) Modifier.clickable { vm.tapSyncUndo() } else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { OIcon(Lucide.RotateCcw, 20.dp, artFg) }
                    CalibAdjustButton("-0.5s", -500, interactive, artFg, btnBg, vm)
                    CalibAdjustButton("-0.1s", -100, interactive, artFg, btnBg, vm)
                    // 播放/暂停(打轴时需要反复试听)
                    Box(
                        Modifier.size(52.dp).shadowMd(CircleShape).clip(CircleShape).background(artFg)
                            .then(if (interactive) Modifier.clickable { vm.player.toggle() } else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        OIcon(
                            if (vm.player.isPlaying) Lucide.Pause else Lucide.Play,
                            24.dp, safeBg,
                            modifier = if (vm.player.isPlaying) Modifier else Modifier.padding(start = 3.dp),
                        )
                    }
                    CalibAdjustButton("+0.1s", 100, interactive, artFg, btnBg, vm)
                    CalibAdjustButton("+0.5s", 500, interactive, artFg, btnBg, vm)
                    // 跳过
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(btnBg)
                            .border(1.dp, artFg.copy(alpha = 0.2f), CircleShape)
                            .then(if (interactive) Modifier.clickable { vm.tapSyncSkip() } else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { OIcon(Lucide.SkipForward, 20.dp, artFg) }
                }
            }
        } else if (vm.tapSyncMode == MainViewModel.TapSyncMode.Preview) {
            // 预览模式:确认/放弃
            Column(
                Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "打轴完成,播放预览确认无误后保存",
                    style = body(12.5f, FontWeight.Normal, dimC),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(btnBg)
                            .clickable { vm.tapSyncDiscard() }
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                    ) { Text("放弃", style = body(13.5f, FontWeight.Bold, artFg)) }
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(artFg)
                            .clickable { vm.tapSyncConfirm() }
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                    ) { Text("确认保存", style = body(13.5f, FontWeight.Bold, safeBg)) }
                }
            }
        } else {
        // bottom bar: slim progress + time row + play/pause.
        // Order per v4.3 spec: progress bar on top, time row hugging it just
        // below (not at the very bottom), play/pause centered between the time
        // row and the screen bottom.
        // 提示气泡要浮在**进度条上方**且不占布局（用户 2026-11-18 指定位置）：
        // 整条底栏包一层 Box，气泡对齐 Box 顶边再上移。
        Box(Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 4.dp)) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // v1.3.x code-review(F12,预组合):预热期(!interactive)短路 positionMs 读——
            // 300ms ticker 不再订阅底栏 lambda,隐形期零抖动;打开后才订阅实时进度。
            // 短路语义:interactive=false 时 && 不求值 positionMs → 无状态订阅。
            // v22: 进度环/拖动用**显示坐标**（拆分模式下是当前这首的区间），
            // 而 activeIndex 仍用整轨文件坐标 —— 歌词是按文件绝对时间戳存的，
            // 跨拆分边界继续走反而更自然。两者互不影响。
            val dispDurMs = vm.player.displayDurationMs().takeIf { it > 0 } ?: durMs
            val pct = if (interactive && dispDurMs > 0) (vm.player.displayPositionMs().toFloat() / dispDurMs).coerceIn(0f, 1f) else 0f
            // v5.3: 进度条支持拖动 scrub(与 PlayerScreen 同一逻辑)。原只有
            // detectTapGestures 点按跳转,按住拖动无响应。按下/拖动期间 scrubFraction
            // 覆盖到手指位置,抬手时 commit 一次 seek,期间忽略 ticker 写回。
            var scrubFraction by remember { mutableStateOf<Float?>(null) }
            val shownPct = scrubFraction ?: pct
            // v1.3.x code-review(F12):同上,预热期短路 positionMs(scrubFraction 为 null 时才读)。
            val shownPosMs = (scrubFraction?.let { it * dispDurMs } ?: if (interactive) vm.player.displayPositionMs() else 0L).toLong()
            Box(
                Modifier
                    .fillMaxWidth()
                    // 第6轮:触摸范围=条本身显示范围(4dp)。原 18dp 隐形触区在条上下
                    // 各扩 7dp,滚歌词/点底栏时误触跳转(真机实测)。要拖就拖条本身。
                    .height(4.dp)
                    .then(if (interactive) Modifier.pointerInput(durMs) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                event.changes.firstOrNull()?.let { change ->
                                    val f = (change.position.x / size.width).coerceIn(0f, 1f)
                                    scrubFraction = f
                                    change.consume()
                                }
                            } while (event.changes.any { it.pressed })
                            scrubFraction?.let { vm.player.seekToDisplayFraction(it) }
                            scrubFraction = null
                        }
                    } else Modifier),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(btnBg)
                )
                Box(
                    Modifier
                        .fillMaxWidth(shownPct)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(artFg)
                )
            }
            // v4.3: time numbers hug the progress bar directly beneath it.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    formatDuration(shownPosMs / 1000),
                    style = body(11.5f, FontWeight.Bold, dimC),
                    modifier = Modifier.width(44.dp),
                )
                Text(
                    formatDuration(durMs / 1000),
                    style = body(11.5f, FontWeight.Bold, dimC),
                    modifier = Modifier.width(44.dp),
                    textAlign = TextAlign.End,
                )
            }
            // v1.1.0: 播放键同行左侧放「あ」振假名开关（仅日文歌词显示）。
            // v1.3.x 需求6:右槽由"占位"改为「譯」翻译按钮(所有语种都有翻译需求);
            // 左槽:有「あ」放「あ」,无「あ」补等宽空位——左右各固定 38dp,播放键仍居中。
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // v1.5.0 伴唱麦克风的位置规则（定稿 再修正）：
                //   · 麦克风**恒在播放键左侧最外**；
                //   · **有「あ」时麦克风在「あ」左侧**（即 麦克风 → あ → 播放键）；
                //     定稿 定的是相反顺序，2026-10-12 看过实机后改了回来，
                //     以本条为准——「伴唱在左比较协调」；
                //   · 两个都在左边时留 16dp 间距（六边形激活时顶点略外凸，要留余量）；
                //   · 总开关（设置→歌词本「启用伴唱功能」）关闭时不显示麦克风。
                // 左右固定宽必须相等，播放键才居中——下面按四种组合算出补偿空位。
                // 三个槽位宽度**各自不同**：形状不同却要"看起来一样大"，就得让面积相等——
                // 六边形（盒 40.3dp）1346.6dp² ≈ 圆（⌀41.4dp）1346.1dp²，差 0.04%；
                // 「譯」是不变基准（38dp；其圆角方块态 1340dp²）。
                // 2026-12-14 恢复：几何按歌词本原代码 1:1 保留（默认 mic/kana 左、
                // 译右、播放键居中），设置只改"哪个键在哪个位置"，不改默认尺寸/间距。
                val micSlot = 40.3.dp
                val kanaSlot = 41.4.dp
                val yiSlot = 38.dp
                val karaokeGap = 16.dp
                // 2026-12-14：按钮顺序来自设置（歌词本 · 底栏按钮），播放键固定居中；
                // 不适用的动作按原规则不显示（关闭伴唱/非日语/纯中文）。
                fun applicable(a: com.shiyin.music.ui.LyricsShortcutAction): Boolean = when (a) {
                    com.shiyin.music.ui.LyricsShortcutAction.MIC -> vm.karaokeEnabled
                    com.shiyin.music.ui.LyricsShortcutAction.FURIGANA -> hasKana
                    com.shiyin.music.ui.LyricsShortcutAction.TRANSLATE -> foreignLyrics
                }
                val leftActions = vm.lyricsShortcuts.left.filter { applicable(it) }
                val rightActions = vm.lyricsShortcuts.right.filter { applicable(it) }
                @Composable
                fun LyricsActionUi(a: com.shiyin.music.ui.LyricsShortcutAction) {
                    when (a) {
                        com.shiyin.music.ui.LyricsShortcutAction.MIC -> {
                            KaraokeMicButton(
                                state = vm.karaokeState,
                                lyricForeground = artFg,
                                lyricBackground = safeBg,
                                onClick = { vm.toggleKaraoke() },
                                // 块 4 格式闸门：不是 FLAC/MP3 就置灰（仍可点，点了给原因）
                                dimmed = !vm.karaokeAvailable,
                            )
                        }
                        com.shiyin.music.ui.LyricsShortcutAction.FURIGANA -> {
                    // v1.3.x 虚影终版:同上两个按钮——去掉圆形底色块。未激活态:
                    // 无背景,あ 字原色悬浮;激活态保留 artFg 实心盘(这个是功能
                    // 状态指示,用户验证过满意,保留)。
                    // v1.5.0:涟漪仍否，但**补上缩放压暗反馈**（定稿 要求）。
                    val kanaSrc = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val kanaScope = rememberCoroutineScope()
                    Box(
                        Modifier
                            .size(kanaSlot)
                            .clip(CircleShape)
                            .background(if (furiganaOn) artFg else androidx.compose.ui.graphics.Color.Transparent)
                            .pressFeedback(kanaSrc)
                            .then(if (interactive) Modifier.clickable(
                                interactionSource = kanaSrc,
                                indication = null,
                            ) {
                                // 词典包不在：不点亮开关，震动 + 上方提示；底盘只做一次
                                // 「缩着、半透明、退回」的尝试，绝不铺满（用户 2026-11-18）。
                                if (!furiganaPackReady) {
                                    haptics.performHapticFeedback(HapticFeedbackType.Reject)
                                    kanaDenied = true
                                    kanaScope.launch {
                                        kanaDenyPulse.snapTo(1f)
                                        kanaDenyPulse.animateTo(0f, tween(260))
                                    }
                                } else {
                                    furiganaOn = !furiganaOn
                                    vm.rememberFuriganaChoice(track.id, furiganaOn)
                                }
                            } else Modifier)
                            // 描述挂在**可点节点**上（不是字形上），TalkBack 只念一次。
                            .semantics { contentDescription = "振假名" },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (kanaDenyPulse.value > 0.01f) {
                            Box(
                                Modifier.size(kanaSlot).graphicsLayer {
                                    val p = kanaDenyPulse.value
                                    alpha = 0.45f * p
                                    val sc = 0.85f - 0.30f * p
                                    scaleX = sc; scaleY = sc
                                }.clip(CircleShape).background(artFg),
                            )
                        }
                        // 字形改为自带矢量（Noto Sans CJK JP Black 轮廓，见
                        // res/drawable/ic_furigana_a.xml）。原实现是 Text，而所用字体
                        // Figtree 无 CJK 覆盖 ⇒ 实际由系统 fallback 字体渲染，字面与字重
                        // 随 ROM 变化、不可控。
                        // 视口 100×100 = 圆直径，故 Icon 取圆尺寸即可，**无需任何居中补偿**：
                        // 该矢量的外接框中心与墨迹质心的折中点正落在视口 (50,50)。
                        Icon(
                            painter = painterResource(com.shiyin.music.R.drawable.ic_furigana_a),
                            contentDescription = null,
                            tint = if (furiganaOn) safeBg else artFg,
                            modifier = Modifier.size(kanaSlot),
                        )
                    }
                        }
                        com.shiyin.music.ui.LyricsShortcutAction.TRANSLATE -> {
                val tr = vm.lyricsTranslation
                val spinning = tr.running
                // v1.3.x 第7轮:加载弧。头/尾**各自单调前进**,弧长变化由相对速度差产生——
                // 原实现 startDeg=rotation-sweep,弧长变长时尾巴在**倒退**(相对旋转方向),
                // 实测"尾部一伸一缩"。现规则(与 Material 旋转弧同思路):
                //   · 头:匀速前进,1568ms/圈,永不停;
                //   · 目标弧长:10°↔290°,ease-in-out 1333ms 半程往返(与 1568 不同步);
                //   · 尾:**只前进不倒退**——要变长时尾巴钉住、头继续跑把弧拉长;
                //     要收缩时尾巴前追。尾部永无反向运动,无伸缩闪回。
                val headDeg = remember { mutableFloatStateOf(0f) }
                val tailDeg = remember { mutableFloatStateOf(0f) }
                LaunchedEffect(spinning) {
                    if (!spinning) return@LaunchedEffect
                    headDeg.floatValue = 0f
                    tailDeg.floatValue = 0f
                    val t0 = withFrameNanos { it }
                    var last = t0
                    while (true) {
                        withFrameNanos { now ->
                            val dtMs = (now - last) / 1_000_000f
                            last = now
                            headDeg.floatValue += dtMs * 360f / 1568f
                            val elapsedMs = (now - t0) / 1_000_000f
                            val half = (elapsedMs % 2666f) / 1333f           // 0→1→2
                            val u = if (half <= 1f) half else 2f - half      // 0→1→0
                            val eased = androidx.compose.animation.core.FastOutSlowInEasing.transform(u)
                            val sweepTarget = 10f + eased * 280f
                            val targetTail = headDeg.floatValue - sweepTarget
                            if (targetTail > tailDeg.floatValue) tailDeg.floatValue = targetTail
                        }
                    }
                }
                // 圆圈→方块过渡:角半径动画(圆=19dp 全径→方=11dp)。加载中=纯圆,
                // 加载完成后才从圆形向四周扩散变成圆角方块(240ms)。
                val cornerR by androidx.compose.animation.core.animateDpAsState(
                    if (spinning || (!tr.hasContent)) 19.dp else 11.dp,
                    animationSpec = tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    label = "trCorner",
                )
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(cornerR))
                        .background(
                            if (spinning || tr.hasContent) artFg
                            else androidx.compose.ui.graphics.Color.Transparent
                        )
                        .then(
                            // 加载弧:drawBehind 画在外圈,读动画值(draw 期读,只重绘不重组)。
                            // 「譯」字在 Box 内容层,进度环在 drawBehind——文字始终可见。
                            if (spinning) Modifier.drawBehind {
                                val sw = 2.dp.toPx()
                                val inset = sw / 2f
                                val arcSize = Size(size.width - sw, size.height - sw)
                                val topLeft = Offset(inset, inset)
                                drawArc(
                                    color = safeBg.copy(alpha = 0.25f),
                                    startAngle = 0f, sweepAngle = 360f, useCenter = false,
                                    topLeft = topLeft, size = arcSize,
                                    style = Stroke(sw),
                                )
                                drawArc(
                                    color = safeBg,
                                    startAngle = tailDeg.floatValue,
                                    sweepAngle = (headDeg.floatValue - tailDeg.floatValue).coerceIn(0f, 360f),
                                    useCenter = false,
                                    topLeft = topLeft, size = arcSize,
                                    style = Stroke(width = sw, cap = StrokeCap.Round),
                                )
                            } else Modifier
                        )
                        .then(if (interactive) Modifier.clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                        ) {
                            when {
                                // 进行中再点 = **真取消**（中止 LLM 调用）；切歌走的是
                                // clearLyricsTranslation（只复位显示，让任务跑完落库，不白花 token）。
                                tr.running -> vm.cancelLyricsTranslation()
                                tr.hasContent -> vm.hideLyricsTranslation()
                                tr.hasData -> vm.showLyricsTranslation()
                                else -> if (!vm.translateLyricsWithAi()) {
                                    // A36: 起步即失败的提示同样受「翻译失败时提示」开关门控
                                    if (vm.translateErrorToast) {
                                        vm.showToast(vm.lyricsTranslation.error ?: "无法翻译")
                                    }
                                }
                            }
                        } else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    // v1.3.x 反馈:加载中「譯」字保留,进度环(drawBehind)叠加在外圈。
                    // 第6轮:AI/本地角标改为**锚定譯字本身**(内层 Box 包住文字,
                    // 角标对齐文字的 TopEnd 再微偏出)——原实现对齐 38dp 外盒角落,
                    // 与居中的字形天然隔着一圈空白,怎么调 padding 都贴不近。
                    Box {
                        Text(
                            "譯",
                            // CJK 单字垂直居中要 Trim.Both(同「あ」,v1.2.0 #1b)。
                            style = body(18f, FontWeight.ExtraBold, if (spinning || tr.hasContent) safeBg else artFg).copy(
                                lineHeight = 18.sp,
                                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                                ),
                            ),
                        )
                        // 已译:右上角**纯文字**来源角标,贴着「譯」字右上角但不压字形。
                        // 角标内容跟着**实际来源**走而不是写死 "AI"——离线档(ML Kit)接线后
                        // 同一按钮会承载两种译文,写死就会撒谎。
                        if (!spinning && tr.hasContent) {
                            Text(
                                if (tr.source == "offline") "本地" else "AI",
                                style = body(7f, FontWeight.ExtraBold, safeBg),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    // 内层 Box 紧贴字形(Trim.Both 剥掉行高余量):
                                    // 右移 5dp 出字形右缘,上移 4dp 出字形顶缘——贴近不重叠。
                                    .offset(x = 5.dp, y = (-4).dp),
                            )
                        }
                    }
                }
                        }
                    }
                }
                fun slotW(a: com.shiyin.music.ui.LyricsShortcutAction) =
                    when (a) {
                        com.shiyin.music.ui.LyricsShortcutAction.MIC -> micSlot
                        com.shiyin.music.ui.LyricsShortcutAction.FURIGANA -> kanaSlot
                        com.shiyin.music.ui.LyricsShortcutAction.TRANSLATE -> yiSlot
                    }
                val leftW = leftActions.fold(0.dp) { acc, a -> acc + slotW(a) } +
                    karaokeGap * (leftActions.size - 1).coerceAtLeast(0)
                val rightW = rightActions.fold(0.dp) { acc, a -> acc + slotW(a) } +
                    karaokeGap * (rightActions.size - 1).coerceAtLeast(0)
                // 与原实现同一条居中补偿：两侧非权重量差用 padL/padR 抵消，播放键恒居中。
                val padL = (rightW - leftW).coerceAtLeast(0.dp)
                val padR = (leftW - rightW).coerceAtLeast(0.dp)
                Spacer(Modifier.width(padL))
                leftActions.forEachIndexed { i, a ->
                    if (i > 0) Spacer(Modifier.size(karaokeGap))
                    LyricsActionUi(a)
                }
                Spacer(Modifier.weight(1f))
                // play/pause centered between the time row and the screen bottom.
                Box(
                    Modifier
                        .size(58.dp)
                        .shadowMd(CircleShape)
                        .clip(CircleShape)
                        .background(artFg)
                        .then(if (interactive) Modifier.clickable { vm.player.toggle() } else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    OIcon(
                        if (vm.player.isPlaying) Lucide.Pause else Lucide.Play,
                        22.dp, safeBg,
                        modifier = if (vm.player.isPlaying) Modifier else Modifier.padding(start = 3.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(padR))
                rightActions.forEachIndexed { i, a ->
                    if (i > 0) Spacer(Modifier.size(karaokeGap))
                    LyricsActionUi(a)
                }
            }
            // breathing room so the play button sits above the bottom edge.
            Spacer(Modifier.height(4.dp))
        }
            // 提示气泡：进度条上方、不占布局、2.6s 自动收起。
            androidx.compose.animation.AnimatedVisibility(
                visible = kanaDenied,
                modifier = Modifier.align(Alignment.TopCenter).offset(y = (-34).dp),
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(200)),
            ) {
                Text(
                    "需在【设置-歌词本-振假名管理】中下载安装后开启",
                    style = body(11f, FontWeight.SemiBold, safeBg),
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(artFg.copy(alpha = 0.94f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        }
    }
    // 2026-11-11：编辑弹窗已**上提**到 LyricsMorphOverlay 的外层满窗口 Box 里渲染。
    // 原因：本函数的整棵子树被宿主包在 `.statusBarsPadding().navigationBarsPadding()`
    // 之内，任何 `fillMaxSize()` 的遮罩都只能铺到内缩框里 —— 状态栏/导航栏永远露出
    // 一圈亮边。上提后遮罩天然铺满整个窗口，且按钮在主窗口里、不被压暗（无需重画副本）。
    // 面板本身仍是下面的 LyricsAdjustSheet（本文件内，internal）。
    // V1.1: 长按编辑 Song Override —— 行注音段选择器
    // 对话框用与歌词页同源的暗色 colorScheme（封面取色 safeBg/artFg），避免 Material3
    // 默认亮色方案在暗色歌词页上"亮得刺眼"。
    val dialogScheme = androidx.compose.material3.darkColorScheme(
        surface = safeBg, background = safeBg,
        surfaceContainer = safeBg, surfaceContainerHigh = safeBg,
        onSurface = artFg, onBackground = artFg,
        onSurfaceVariant = dimC, surfaceVariant = btnBg,
        primary = artFg, onPrimary = safeBg, outline = btnBg,
    )
    pickerLine?.let { idx ->
        val segs = segmentsByLine?.getOrNull(idx) ?: emptyList()
        val editable = segs.filter { it.surface.any { ch -> ch.code in 0x4E00..0x9FFF || ch.code in 0x3400..0x4DBF || ch.code in 0xF900..0xFAFF } }
        androidx.compose.material3.MaterialTheme(colorScheme = dialogScheme) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pickerLine = null },
                title = { Text("选择要修正的词", style = body(14f, FontWeight.ExtraBold, artFg)) },
                text = {
                    if (editable.isEmpty()) {
                        Text("这行没有可注音的汉字。", style = body(12f, FontWeight.Normal, dimC))
                    } else {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            editable.forEach { seg ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        editing = Triple(idx, seg, seg.reading ?: "")
                                        pickerLine = null
                                    }.padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(seg.surface, style = body(15f, FontWeight.ExtraBold, artFg))
                                    Text(
                                        seg.reading?.ifEmpty { null } ?: "无注音",
                                        style = body(12f, FontWeight.Normal, if (seg.reading.isNullOrEmpty()) dimC else artFg),
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    // 暗色弹窗:secondary 用前景色(取色 fg)——主题灰在深底上不可读。
                    DialogActionsRow(listOf(DialogAction("取消") { pickerLine = null }), secondaryColor = artFg)
                },
            )
        }
    }
    // V1.1: 编辑器 —— 原文 + 读音输入 + 保存/删除（仅当前曲生效，换源/改文本自动失效）
    // editing = (lineIndex, segment, currentReading)：按"出现位置"存，同一 surface 多次
    // 出现可分别设不同读法（解决「何」在歌里有的なに有的なん、不能归一的问题）。
    editing?.let { (lineIdx, seg, current) ->
        val surface = seg.surface
        val charStart = seg.startOffset
        var input by remember(surface, current) { mutableStateOf(current) }
        // v1.2.0: 收集本曲该 surface 全部出现位置 + 当前出现的不同读法（含别处刚改好的，
        // bump 后 segmentsByLine 已重算进来），供「同字速选」chip 与「批量应用」开关用。
        val (occurrences, quickReadings) = remember(surface, segmentsByLine) {
            val occs = ArrayList<Pair<Int, Int>>()
            val reads = LinkedHashSet<String>()
            segmentsByLine?.forEachIndexed { li, segs ->
                segs.forEach { s ->
                    if (s.surface == surface) {
                        occs.add(li to s.startOffset)
                        s.reading?.let { r -> if (r.isNotEmpty()) reads.add(r) }
                    }
                }
            }
            occs to reads.toList()
        }
        var batch by remember(surface) { mutableStateOf(false) }
        androidx.compose.material3.MaterialTheme(colorScheme = dialogScheme) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { editing = null },
                title = { Text("修正读法", style = body(14f, FontWeight.ExtraBold, artFg)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("原文：$surface", style = body(13f, FontWeight.Bold, dimC))
                        androidx.compose.material3.OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            label = { Text("读音（平假名，留空清除）") },
                            singleLine = true,
                            textStyle = body(15f, FontWeight.Normal, artFg),
                        )
                        // v1.2.0: 同字速选——本曲该字当前出现的不同读法，点一下填入输入框，
                        // 免得每次手输；含别处刚改好的读法（bump 后已重算进来）。
                        if (quickReadings.isNotEmpty()) {
                            Text("同字读法速选：", style = body(11f, FontWeight.Bold, dimC))
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                for (r in quickReadings) {
                                    Box(
                                        Modifier.clip(RoundedCornerShape(999.dp))
                                            .background(btnBg)
                                            .clickable { input = r }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) { Text(r, style = body(13f, FontWeight.Normal, artFg)) }
                                }
                            }
                        }
                        // v1.2.0: 批量——同时把本曲该 surface 全部出现位置改成输入读法。
                        if (occurrences.size > 1) {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    .clickable { batch = !batch }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                androidx.compose.material3.Checkbox(
                                    checked = batch,
                                    onCheckedChange = { batch = it },
                                )
                                Text(
                                    "同时应用本曲全部「$surface」（共 ${occurrences.size} 处）",
                                    style = body(12f, FontWeight.Normal, artFg),
                                )
                            }
                        }
                        Text(
                            if (batch && occurrences.size > 1)
                                "批量：本曲该字全部 ${occurrences.size} 处改为输入读法（换歌词源/改文本自动失效）。"
                            else
                                "仅对当前这首歌的此处生效（第${lineIdx + 1}行），换歌词源/改文本自动失效。",
                            style = body(10.5f, FontWeight.Normal, dimC).copy(lineHeight = 14.sp),
                        )
                    }
                },
                confirmButton = {
                    // 暗色弹窗:主操作用前景色、取消用 dim——与 dialogScheme 同源。
                    DialogActionsRow(
                        listOf(
                            DialogAction("取消") { editing = null },
                            DialogAction("保存", emphasized = true) {
                                if (batch && occurrences.size > 1) {
                                    vm.saveReadingOverrideBatch(occurrences, surface, input)
                                } else {
                                    vm.saveReadingOverrideAt(lineIdx, charStart, surface, input)
                                }
                                editing = null
                            },
                        ),
                        emphasizedColor = artFg,
                        secondaryColor = dimC,
                    )
                },
            )
        }
    }
    // v3.0: lyrics import dialog moved to AppRoot (LyricsImportDialog) so it is
    // reachable from the player menu as well as the fullscreen lyrics view —
    // previously the menu set lyricsImportDialog=true but only LyricsScreen
    // rendered the dialog, so clicking "导入歌词文本" from the player did
    // nothing until the user manually opened LyricsScreen first.
    }
}

/**
 * v1.3.x 第9项 D/E/Q:校准模式下每一行右侧的**固定时间区**。
 *
 * 上=时钟(把当前播放时间绑为本行时间戳),下=时间胶囊(本行已绑定的时间戳)。
 * 宽高固定、位置在右侧——歌词一行还是两行都不影响它的位置,时间不会跟着文字换行漂。
 *
 * 配色走**中性黑白对比**(第9项 E):颜色取自歌词本的前景色(歌词正文色,明暗随
 * 专辑封面),不依赖红/黄——背景是专辑取色,红黄可能与背景撞色。选中行用"反转"
 * (实心 + 反色文字);顶到相邻边界时再提高一档对比并出现一个极小的关联符号
 * (第9项 I/M),不把歌词正文染色。
 */
@Composable
private fun CalibTimeArea(
    timeMs: Long?,
    selected: Boolean,
    atBoundary: Boolean,
    fg: Color,
    bg: Color,
    enabled: Boolean,
    onClock: () -> Unit,
) {
    Column(
        Modifier.width(58.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // 时钟 = 「把当前播放时间绑到这一句」(第9项 Q)。它不负责进出校准模式。
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (selected) fg else fg.copy(alpha = 0.14f))
                .then(if (enabled) Modifier.clickable { onClock() } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            OIcon(Lucide.Clock, 15.dp, if (selected) bg else fg)
        }
        // 时间胶囊:本行**已绑定**的时间戳(与底部"当前播放时间"是两回事)。
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(
                    when {
                        selected -> fg                       // 选中:反转,高对比
                        atBoundary -> fg.copy(alpha = 0.28f) // 顶到边界:再提高一档
                        else -> fg.copy(alpha = 0.12f)
                    },
                )
                .padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            if (atBoundary) {
                // 极小的"关联/向后传播"提示(第9项 I/M):不用警告三角、不用红黄。
                OIcon(Lucide.ListQueue, 9.dp, if (selected) bg else fg)
            }
            Text(
                text = timeMs?.let { calibStamp(it) } ?: "--:--",
                style = body(9.5f, FontWeight.Bold, if (selected || atBoundary) bg else fg),
                maxLines = 1,
            )
        }
    }
}

/** 时间戳格式 `mm:ss.mmm`(如 00:30.500)——时间胶囊的读数。 */
private fun calibStamp(ms: Long): String =
    "%02d:%02d.%03d".format(ms / 60_000, (ms % 60_000) / 1000, ms % 1000)

/**
 * v1.3.x 第9项 H/I/J:校准的 ±微调按钮。
 *
 *  - **单击**：只调当前选中行一步（[MainViewModel.tapSyncAdjust]，带相邻边界钳制）。
 *  - **长按**（>400ms 起连续步进，每 90ms 一步）：顶到下一句的时间戳就**停**
 *    （第一次到达边界=拦截，不偷偷把后面一起挪）。
 *  - **第二次同向长按**：进入涟漪平移（[MainViewModel.calibRippleStep]），选中句
 *    与后面所有已有时间戳的行整体平移同一 offset，松手一次性提交。
 */
@Composable
private fun CalibAdjustButton(
    label: String,
    deltaMs: Long,
    enabled: Boolean,
    fg: Color,
    bg: Color,
    vm: MainViewModel,
) {
    val scope = rememberCoroutineScope()
    var holdJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (enabled) bg else bg.copy(alpha = 0.4f))
            .border(1.dp, fg.copy(alpha = 0.2f), CircleShape)
            .then(
                if (enabled) Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var didHold = false
                        holdJob = scope.launch {
                            kotlinx.coroutines.delay(400)
                            didHold = true
                            while (true) {
                                val blocked = vm.calibHoldStep(deltaMs)
                                if (blocked) break   // 顶到边界 = 这次长按到此为止
                                kotlinx.coroutines.delay(90)
                            }
                        }
                        waitForUpOrCancellation()
                        val wasHolding = didHold
                        holdJob?.cancel()
                        holdJob = null
                        if (wasHolding) vm.calibHoldRelease() else vm.tapSyncAdjust(deltaMs)
                    }
                } else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = body(10.5f, FontWeight.Bold, fg)) }
}

// SheetPill 已并入 PanelBtn（2026-11-11：弹窗按钮统一成"白 14% 底 / 按下 24%"一套）。

/**
 * 歌词设置面板的背景遮罩：中性黑 45%（**唯一真源**，不要再在别处另写一份）。
 * 2026-11-16 用户拍板：原来的紫黑径向渐变（#1C0A28/#160620）观感偏紫且深浅不均，
 * 改为统一的中性黑压暗。
 */
private val LyricsSheetScrim = Color.Black.copy(alpha = 0.45f)

/**
 * 面板顶部凸起样式（两套方案，用户拍板前由这一个常量切换）。
 *  · RoundedTriangle：以按钮为中心的**左右对称**圆角三角形（预告方案 A）
 *  · None：去掉突起，统一圆角面板（方案 B）
 *
 * 2026-11-16 实测问题：原三角先夹 `left/right` 再夹 `cx`，靠近按钮贴边时会被
 * 挤成歪斜的"∩"。方案 A 改为只夹中心，左右肩共用同一条曲线的镜像，
 * 按钮在哪一侧都不改变三角的对称性。
 */
private enum class SheetBump { RoundedTriangle, None }

private val LyricsSheetBump = SheetBump.RoundedTriangle

/**
 * 歌词页右上角「编辑」弹窗（2026-11-11 按预览重做）。
 *
 * 由 `LyricsMorphOverlay` 在**最外层满窗口** Box 里调用 —— 不在歌词页的
 * `statusBarsPadding()/navigationBarsPadding()` 内缩框内。旧版留在状态栏/导航栏
 * 上的那圈亮边就是那个内缩框造成的；上提之后遮罩天然铺满整个窗口。
 *
 * 视觉参数取自预览（360dp 基准，dp/ms 直接用）：中性黑遮罩（LyricsSheetScrim）、
 * 面板 26dp 圆角、指向按钮的圆角三角（SheetBump 两套方案）、进出 240/180ms 两条曲线、
 * 逐行 53+i×40ms 错开。
 */
@Composable
internal fun LyricsAdjustSheet(
    /** 是否应展开（= vm.lySheet）。收起后本层仍留在组合里播完退出动画，由调用方卸载。 */
    visible: Boolean,
    /** Sliders 按钮在 window 坐标下的矩形：面板落点与小三角都按它算，不写死。 */
    anchor: androidx.compose.ui.geometry.Rect?,
    /** Sliders 图标色：遮罩之上重画的按钮副本沿用同一颜色。 */
    btnTint: androidx.compose.ui.graphics.Color = Color.White,
    ly: com.shiyin.music.LoadedLyrics,
    onDismiss: () -> Unit,
    onBumpOffset: (Long) -> Unit,
    onOpenSourcePicker: () -> Unit,
    onRefetchFurigana: () -> Unit,
    furiganaAssistStatus: String?,
    // v1.3.x code-review(F5):振假名校验行只对日语歌(hasKana)显示——中英文歌
    // 点重新校验会把汉字段当空缺喂 LLM(烧 token 写无效 evidence 行)。
    showFuriganaVerify: Boolean,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    // v1.3.x 需求6:两个缓存清理入口(紧接「保存在本地」下一行)。
    onDeleteFuriganaCache: () -> Unit,
    onDeleteTranslationCache: () -> Unit,
    /** 磨砂玻璃：歌词页内容录成的图层（由 LyricsMorphOverlay 每帧录制）。 */
    backdrop: androidx.compose.ui.graphics.layer.GraphicsLayer? = null,
    /** 该图层在窗口坐标系里的原点（面板绘制时平移回去）。 */
    backdropOrigin: androidx.compose.ui.geometry.Offset = androidx.compose.ui.geometry.Offset.Zero,
) {
    // ── 配色：恢复到本轮需求之前的原始设计 ──
    // 出处：`git show HEAD:app/.../LyricsScreen.kt` 的 LyricsAdjustSheet（v5.2 #76 定稿）
    //   panelFg    = Color.White
    //   panelDim   = Color.White @ 0.55
    //   panelBtnBg = Color.White @ 0.14
    //   面板底色   = Color.Black @ 0.78（深色半透明）
    // 即：固定黑白高对比体系，不依赖封面取色（取色失败时 artFg 会掉到深灰、在深底上
    // 看不见，所以 v5.2 起就固定了），也不再使用本轮临时写死的紫色 #2A1538。
    val panelFg = Color.White
    val panelDim = Color.White.copy(alpha = 0.55f)
    // 普通按钮底色沿用原值 White @ 0.14（见 PanelBtn 的 bgAlpha 默认值）。
    // 毛玻璃 = 半透明面板本身（和 v1.4.0 一致的那套）。0.76 与原值 0.78 基本持平：
    // 面板底下是**清晰**的歌词，能看见形状透上来，不是一块实心黑。
    val panelBg = Color.Black.copy(alpha = 0.78f)
    val panelCorner = 26.dp
    val panelSide = 14.dp
    val density = androidx.compose.ui.platform.LocalDensity.current

    // 面板顶边 = 按钮底边 + 16dp；小三角水平中心 = 按钮水平中心（都按按钮实际位置算）。
    val anchorCx = anchor?.center?.x ?: with(density) { 300.dp.toPx() }
    val tipY = (anchor?.bottom ?: with(density) { 92.dp.toPx() }) + with(density) { 16.dp.toPx() }
    val sidePx = with(density) { panelSide.toPx() }
    // 小三角：底边半宽 11dp、露出 7dp，尖端用二次贝塞尔收一点圆角（全是"柔和"语言）。
    val triHalf = with(density) { 11.dp.toPx() }
    val triProtrude = with(density) { 7.dp.toPx() }
    val triCxInPanel = anchorCx - sidePx
    // 磨砂取样用：面板自己在 root 里的位置。录下来的歌词页图层是按 root 坐标画的，
    // 画进面板时必须把它平移回原位（只减 backdropOrigin 会把屏幕顶部糊进面板 ⇒ 全黑）。
    var panelOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }

    // 三段时间线（预览参数）：遮罩 240/180、面板 240（带回弹）/180、面板透明度 132/180。
    val scrimA by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (visible)
            androidx.compose.animation.core.tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing)
        else androidx.compose.animation.core.tween(180, easing = androidx.compose.animation.core.FastOutLinearInEasing),
        label = "sheetScrim",
    )
    val panelT by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (visible)
            androidx.compose.animation.core.tween(
                240,
                easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.95f, 0.25f, 1.12f),
            )
        else androidx.compose.animation.core.tween(
            180,
            easing = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0f, 1f, 1f),
        ),
        label = "sheetPanel",
    )
    val panelA by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            (if (visible) 132 else 180),
            easing = androidx.compose.animation.core.LinearEasing,
        ),
        label = "sheetPanelAlpha",
    )

    // 删除走"先收起、等退出动画跑完再删"：deleteLyrics 会让 canAdjust 变假，
    // 若当场删，调用方会把子树直接摘掉，退出动画根本不会跑（用户要求单独说明，见汇报）。
    var pendingDelete by remember { mutableStateOf(false) }
    if (pendingDelete) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(190)
            onDelete()
            pendingDelete = false
        }
    }

    // 系统返回键也要能关（原先没有 BackHandler，返回键直接退出歌词页）。
    androidx.activity.compose.BackHandler(enabled = visible) { onDismiss() }

    // ── 导航栏遮罩（2026-11-11）────────────────────────────────────────────
    // 根因（模拟器实测）：歌词页跑在 ModalBottomSheet 的**对话框窗口**里，该窗口的
    // isNavigationBarContrastEnforced 默认为 true → 系统在三键导航栏区域画一层
    // 白 90%（#E6FFFFFF）的对比度纱罩。它画在本窗口内容**之上**，自绘遮罩永远盖不住，
    // 所以底部一直留亮边；状态栏没有这层纱罩，因此只有底部没被压暗。
    // 修法：本层挂载期间把它关掉，并在最底部自绘一层同色同高的复刻（见下），
    // 卸载时恢复原值 ⇒ 弹窗关着时外观与改前逐像素一致。
    val navBandPx = androidx.compose.foundation.layout.WindowInsets.navigationBars.getBottom(density)
    val hostView = androidx.compose.ui.platform.LocalView.current
    val dialogWindow = remember(hostView) { findHostDialogWindow(hostView) }
    androidx.compose.runtime.DisposableEffect(dialogWindow) {
        val w = dialogWindow
        val prev = w?.isNavigationBarContrastEnforced
        if (w != null) w.isNavigationBarContrastEnforced = false
        onDispose { if (w != null && prev != null) w.isNavigationBarContrastEnforced = prev }
    }

    Box(Modifier.fillMaxSize()) {
        // 系统导航栏纱罩的复刻层（白 90%）：只在本次挂载期间存在，保证关闭态外观不变。
        // 透明度随遮罩淡入同步退场 —— 遮罩铺满时这一层必须完全消失，否则导航栏区域的
        // 底色仍是白纱（压完比屏幕其他区域亮一截，"没有一样被压暗"）。
        if (navBandPx > 0) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(with(density) { navBandPx.toDp() })
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = 1f - scrimA }
                    .background(Color.White.copy(alpha = 0xE6 / 255f)),
            )
        }

        // ── 遮罩：中性黑压暗整窗（含状态栏/导航栏）──
        // 原先是紫色径向椭圆渐变；2026-11-16 改为单色常量 LyricsSheetScrim（黑 45%）。
        // 不做背景虚化（Compose 无现成实现，用户明确不要）。
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrimA }
                .drawBehind { drawRect(LyricsSheetScrim) }
                .clickable(onClick = onDismiss),
        )

        // ── 编辑按钮「浮起副本」──
        // 真按钮在歌词页里，会被遮罩压暗（实测遮罩 alpha≈0.42 打在上面），且与这份
        // 会重影，所以展开期间顶栏那颗 alpha=0（见 hideSlidersButton），只留这一份。
        // 用**同一个** SlidersGlyph（同尺寸 40dp、同对齐）⇒ 两份逐像素重合。
        if (anchor != null) {
            val copyBgA by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (visible) 0.20f else 0f,
                animationSpec = androidx.compose.animation.core.tween(180),
                label = "slidersCopyBg",
            )
            SlidersGlyph(
                tint = btnTint,
                bgAlpha = copyBgA,
                modifier = Modifier
                    .offset {
                        androidx.compose.ui.unit.IntOffset(
                            anchor.left.roundToInt(),
                            anchor.top.roundToInt(),
                        )
                    },
            )
        }

        // ── 面板 ──
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = panelSide)
                .offset { androidx.compose.ui.unit.IntOffset(0, tipY.roundToInt()) }
                .onGloballyPositioned { panelOrigin = it.positionInRoot() }
                .graphicsLayer {
                    // 动画原点 = 按钮水平中心 / 面板顶边上方 6dp（小三角尖端）
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                        (triCxInPanel / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f),
                        -6.dp.toPx() / size.height.coerceAtLeast(1f),
                    )
                    val t = panelT
                    val s = 0.6f + 0.4f * t
                    scaleX = s
                    scaleY = s
                    translationY = (1f - t) * 10.dp.toPx()
                    alpha = panelA
                }
                .drawBehind {
                    // ── 轮廓：面板圆角矩形 ∪ 顶部小三角，合成**一条路径**一次填充 ──
                    // 为什么必须并成一条：面板是半透明的（毛玻璃），分两次画的话三角与面板
                    // 重叠处会叠两层 alpha ⇒ 接缝明显更深；并成一条路径就只有一个 alpha。
                    val r = panelCorner.toPx()
                    val w = size.width
                    val h = size.height
                    val outline = androidx.compose.ui.graphics.Path().apply {
                        when (LyricsSheetBump) {
                            SheetBump.RoundedTriangle -> {
                                // 凸起中心必须对准按钮：只夹"脚不出面板"，不再要求整只三角
                                // 落在圆角外的直边上——按钮离右边缘本来就比 11dp 近，
                                // 硬夹的话凸起会永远左偏（实测偏 14dp）。
                                val lo = r + triHalf + 2.dp.toPx()
                                val hi = (w - triHalf - 2.dp.toPx()).coerceAtLeast(lo)
                                val cx = triCxInPanel.coerceIn(lo, hi)
                                val footL = cx - triHalf
                                val footR = cx + triHalf
                                val arcRight = androidx.compose.ui.geometry.Rect(w - 2 * r, 0f, w, 2 * r)
                                val straightEnd = w - r
                                moveTo(r, 0f)
                                lineTo(footL, 0f)
                                // 圆角三角：左右肩各一段三次贝塞尔，尖端平滑不过分尖锐。
                                cubicTo(
                                    cx - triHalf * 0.55f, -triProtrude * 0.55f,
                                    cx - triHalf * 0.30f, -triProtrude,
                                    cx, -triProtrude,
                                )
                                if (footR <= straightEnd) {
                                    cubicTo(
                                        cx + triHalf * 0.30f, -triProtrude,
                                        cx + triHalf * 0.55f, -triProtrude * 0.55f,
                                        footR, 0f,
                                    )
                                    lineTo(straightEnd, 0f)
                                    arcTo(arcRight, -90f, 90f, false)
                                } else {
                                    // 右肩越过直边 ⇒ 直接收进右上圆角，沿圆弧走完剩余部分，
                                    // 保证仍是一条闭合路径（半透明只叠一层）。
                                    val dx = (footR - straightEnd).coerceAtMost(r * 0.999f)
                                    val phiDeg = Math.toDegrees(
                                        kotlin.math.asin((dx / r).toDouble()),
                                    ).toFloat()
                                    val ey = r - kotlin.math.sqrt((r * r - dx * dx).coerceAtLeast(0f))
                                    cubicTo(
                                        cx + triHalf * 0.30f, -triProtrude,
                                        cx + triHalf * 0.55f, -triProtrude * 0.55f,
                                        footR, ey,
                                    )
                                    arcTo(arcRight, -90f + phiDeg, 90f - phiDeg, false)
                                }
                            }
                            SheetBump.None -> {
                                // 方案 B：无突起，统一圆角面板。
                                moveTo(r, 0f)
                                lineTo(w - r, 0f)
                                arcTo(androidx.compose.ui.geometry.Rect(w - 2 * r, 0f, w, 2 * r), -90f, 90f, false)
                            }
                        }
                        lineTo(w, h - r)
                        arcTo(androidx.compose.ui.geometry.Rect(w - 2 * r, h - 2 * r, w, h), 0f, 90f, false)
                        lineTo(r, h)
                        arcTo(androidx.compose.ui.geometry.Rect(0f, h - 2 * r, 2 * r, h), 90f, 90f, false)
                        lineTo(0f, r)
                        arcTo(androidx.compose.ui.geometry.Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
                        close()
                    }

                    // ── 悬浮阴影：真·模糊（setShadowLayer），两层克制叠出浮起感 ──
                    // ⚠️ 不用 Modifier.shadow：实测在本页（ModalBottomSheet 的对话框窗口）
                    // 里它画不出可见阴影（面板外侧亮度是平的）。自绘实测有效。
                    // ⚠️ paint 必须用阴影色**实心填充**：全透明 paint + setShadowLayer 画不出东西。
                    listOf(
                        Triple(14.dp.toPx(), 5.dp.toPx(), 0.34f),
                        Triple(44.dp.toPx(), 18.dp.toPx(), 0.26f),
                    ).forEach { (blur, dy, a) ->
                        drawIntoCanvas { c ->
                            val sc = android.graphics.Color.argb((a * 255f).toInt(), 0x00, 0x00, 0x00)
                            val p = android.graphics.Paint().apply {
                                isAntiAlias = true
                                color = sc
                                setShadowLayer(blur, 0f, dy, sc)
                            }
                            c.nativeCanvas.drawPath(outline.asAndroidPath(), p)
                        }
                    }

                    // ── 本体：磨砂玻璃（面板背后真模糊）+ 细腻边缘高光 ──
                    // 2026-11-12 曾判定"面板内局部模糊做不出来"（录层后只糊到上半截）；
                    // 2026-11-16 按预览重做：LyricsMorphOverlay 把歌词页录进 GraphicsLayer，
                    // 这里把它模糊后**裁剪进面板轮廓**再叠面板底色 —— 面板内磨砂、面板外清晰。
                    // API<31 没有 BlurEffect ⇒ 退化为半透明面板（预览注明的降级行为）。
                    if (backdrop != null && android.os.Build.VERSION.SDK_INT >= 31) {
                        val radius = 20.dp.toPx()
                        backdrop.renderEffect = androidx.compose.ui.graphics.BlurEffect(
                            radius, radius, androidx.compose.ui.graphics.TileMode.Clamp,
                        )
                        clipPath(outline) {
                            translate(
                                left = backdropOrigin.x - panelOrigin.x,
                                top = backdropOrigin.y - panelOrigin.y,
                            ) {
                                drawLayer(backdrop)
                            }
                        }
                    }
                    drawPath(outline, if (backdrop != null && android.os.Build.VERSION.SDK_INT >= 31)
                        Color.Black.copy(alpha = 0.55f) else panelBg)
                    drawPath(
                        outline,
                        Color.White.copy(alpha = 0.12f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
                    )
                },
        ) {
            Column(
                Modifier
                    // 圆角裁剪只作用在内容上；背景/阴影/小三角由上面的 drawBehind 画，
                    // 所以小三角不会被圆角裁掉。
                    .clip(RoundedCornerShape(panelCorner))
                    // 内边距：上/左/右/下各 16dp。最后一行下面不再补行间距（spacedBy 只作用于行之间），
// 所以"最后一行按钮底边 → 面板底边"正好 16dp。
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)
                    .clickable(enabled = false) { /* 吞掉点击，别穿透到遮罩把面板关掉 */ },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 逐行错开：打开 53ms + 行序号×40ms；关闭 108ms 一起淡出、不延迟（见 SheetRow）。
                var rowI = 0
                SheetRow(rowI++, visible) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("时间微调", style = body(13f, FontWeight.Bold, panelFg))
                        // 2026-11-12：加减键 + 数值作为**一个紧凑整体**贴在右侧成组
                        // （内部 6dp、按钮 32dp 高/11dp 圆角、近似方形），不再被均匀
                        // 摊成"左右分散"的三段。
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PanelBtn(
                                "−0.5s", height = 32.dp, hPad = 10.dp, radius = 11.dp,
                                fontSize = 12f, fontWeight = FontWeight.Bold,
                            ) { onBumpOffset(-500) }
                            val off = ly.offsetMs / 1000.0
                            Text(
                                (if (off > 0) "+" else "") + "%.1f 秒".format(off),
                                style = body(13f, FontWeight.Bold, panelFg),
                                modifier = Modifier.width(52.dp),
                                textAlign = TextAlign.Center,
                            )
                            PanelBtn(
                                "+0.5s", height = 32.dp, hPad = 10.dp, radius = 11.dp,
                                fontSize = 12f, fontWeight = FontWeight.Bold,
                            ) { onBumpOffset(500) }
                        }
                    }
                }
                // 歌词来源：标签 → 来源值（次要色、可省略号）→ 操作，三段一条基线对齐，
                // 长来源名不会把「切换来源」推来推去。
                SheetRow(rowI++, visible) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("歌词来源", style = body(13f, FontWeight.Bold, panelFg))
                        Text(
                            "· ${ly.source}",
                            style = body(13f, FontWeight.Normal, panelDim),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        PanelBtn(
                            "切换来源", height = 32.dp, hPad = 14.dp,
                            fontSize = 12f, fontWeight = FontWeight.Bold,
                        ) { onOpenSourcePicker() }
                    }
                }
                // v1.3.x: 旧"AI 补全"行已下线(DeepSeekService 直连无联网、依赖的 deepseek-chat
                // 模型名已停用)——联网搜歌词并入歌词来源菜单的"agent websearch"项,进度在
                // 播放页预览卡实时显示、可取消。
                // v1.3.x: 振假名三层校验(UtaTen 权威对照 + LLM 缺口兜底)——开启「あ」时
                // 已自动跑过一次;这里显示结果状态 + 手动"重新校验"(force,逐层重跑,
                // UtaTen 失败换网络窗口/LLM 失败换 Key 后用得上)。旧"外部假名校验(实验)"
                // 单层按钮由本入口取代(同一 evidence 表,旧缓存数据继续有效)。
                // v1.3.x code-review(F5):仅日语歌(showFuriganaVerify=hasKana)显示——
                // 中英文歌点重新校验会把汉字段当空缺喂 LLM 烧 token 写无效行。
                // 注：预览里没有这一行（它是有条件出现的功能行），这里保留、按同一套样式走。
                if (showFuriganaVerify) SheetRow(rowI++, visible) {
                    val status = furiganaAssistStatus
                    val running = status == ""
                    val label = when {
                        running -> "振假名校验中…"
                        status.isNullOrBlank() -> "振假名校验(开启时已自动跑)"
                        else -> "校验:$status"
                    }
                    PanelBtn(label, modifier = Modifier.fillMaxWidth(), enabled = !running) { onRefetchFurigana() }
                }
                // 主操作 = 保存（白底高亮，原有设计）；删除是破坏性操作，降权成低对比
                // 无边框按钮 —— 位置/尺寸不变（仍一眼能找到），但不与保存抢注意力。
                SheetRow(rowI++, visible) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        PanelBtn(
                            if (ly.saved) "已保存到本地 ✓" else "确认并保存到本地",
                            modifier = Modifier.weight(1f),
                            height = 44.dp,
                            fontSize = 14f,
                            fontWeight = FontWeight.Bold,
                            bgAlpha = 1f,
                            pressedAlpha = 0.85f,
                            bg = Color.White,
                            fg = if (ly.saved) Color(0xFF2A1536) else Color.Black,
                        ) { onSave() }
                        // 删除**不**当场执行：先收起面板，等退出动画跑完再由 pendingDelete 触发。
                        PanelBtn(
                            "删除歌词",
                            modifier = Modifier.weight(0.55f),
                            height = 44.dp,
                            radius = 12.dp,
                            fontSize = 14f,
                            fontWeight = FontWeight.Bold,
                            bgAlpha = 0.07f,
                            pressedAlpha = 0.16f,
                            fg = Color.White.copy(alpha = 0.76f),
                        ) { pendingDelete = true; onDismiss() }
                    }
                }
                // v1.3.x 需求6:缓存清理行——紧接「保存在本地」下一行,一行两个。
                // 「删除振假名缓存」只清**外部 evidence**(UtaTen 等抓来的注音缓存),
                // 不动用户手改的 Song Override(那是用户数据不是缓存);
                // 「删除翻译缓存」清本曲本版本的已保存译文。两者都按
                // (mediaId + lyricsHash) 精确定位,不牵连其它歌、也不牵连换源前的旧版本。
                // 2026-11-12：归为**次级操作层**——更矮(36dp)、更小圆角(10dp)、
                // 更低对比(白 7% 底 / 白 72% 字)，不和保存键抢视线。
                SheetRow(rowI++, visible) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        PanelBtn(
                            "删除振假名缓存",
                            modifier = Modifier.weight(1f),
                            height = 36.dp,
                            radius = 10.dp,
                            fontSize = 12f,
                            fontWeight = FontWeight.Bold,
                            bgAlpha = 0.07f,
                            pressedAlpha = 0.16f,
                            fg = Color.White.copy(alpha = 0.72f),
                        ) { onDeleteFuriganaCache() }
                        PanelBtn(
                            "删除翻译缓存",
                            modifier = Modifier.weight(1f),
                            height = 36.dp,
                            radius = 10.dp,
                            fontSize = 12f,
                            fontWeight = FontWeight.Bold,
                            bgAlpha = 0.07f,
                            pressedAlpha = 0.16f,
                            fg = Color.White.copy(alpha = 0.72f),
                        ) { onDeleteTranslationCache() }
                    }
                }
            }
        }
    }
}

/**
 * 编辑（Sliders）按钮本体：40dp 圆底 + 图标。顶栏可让字形贴右，与左侧返回键对称；
 * 弹窗副本默认居中，与圆底同心。
 *
 * 顶栏与弹窗共用同一 40dp 盒子；顶栏传 CenterEnd 对齐左右安全边距，
 * 弹窗副本默认 Center，与圆底同心。
 */
@Composable
private fun SlidersGlyph(
    tint: Color,
    bgAlpha: Float,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.Center,
) {
    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = bgAlpha)),
        contentAlignment = contentAlignment,
    ) { OIcon(Lucide.SlidersBold, 19.dp, tint) }
}

/** 面板内一行：打开时按 53ms + 行序号×40ms 错开淡入 + 上移 8dp；关闭时 108ms 一起淡出。 */
@Composable
private fun SheetRow(index: Int, visible: Boolean, content: @Composable () -> Unit) {
    val p by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (visible)
            androidx.compose.animation.core.tween(
                240,
                delayMillis = 53 + index * 40,
                easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f),
            )
        else androidx.compose.animation.core.tween(108, easing = androidx.compose.animation.core.LinearEasing),
        label = "sheetRow$index",
    )
    Box(
        Modifier.graphicsLayer {
            alpha = p
            translationY = (1f - p) * 8.dp.toPx()
        },
    ) { content() }
}

/**
 * 面板普通按钮：白 14% 底、按下 24%、胶囊圆角、加粗白字（预览参数）。
 * [bg]/[bgAlpha]/[pressedAlpha]/[fg] 可覆盖 —— 「已保存到本地」是白底深色字。
 *
 * ⚠️ 底色与文字色必须分开：[fg] 只当文字色。2026-11-11 之前这里把 `fg` 同时当底色用，
 * 于是「已保存到本地」传 `fg = Black` 就画成了一整块**纯黑**（黑底黑字，文字还看不见）。
 */
@Composable
private fun PanelBtn(
    text: String,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp? = null,
    hPad: androidx.compose.ui.unit.Dp = 13.dp,
    vPad: androidx.compose.ui.unit.Dp = 7.dp,
    fontSize: Float = 12f,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    bg: Color? = null,
    bgAlpha: Float = 0.14f,
    pressedAlpha: Float = 0.24f,
    fg: Color = Color.White,
    // 2026-11-12：胶囊(999dp) → 柔和圆角矩形。文字按钮 12dp、紧凑小按钮 11dp，
    // 全面板统一这套圆角语言（不再出现"一头胶囊一头方"）。
    radius: androidx.compose.ui.unit.Dp = 12.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val m = if (height != null) modifier.height(height) else modifier
    val bgColor = bg ?: fg
    Box(
        m.clip(RoundedCornerShape(radius))
            .background(bgColor.copy(alpha = if (pressed) pressedAlpha else bgAlpha))
            .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = hPad, vertical = vPad),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = body(fontSize, fontWeight, fg), maxLines = 1)
    }
}

/**
 * 找承载本 Composable 的**对话框窗口**（歌词页在 ModalBottomSheet 的独立窗口里）。
 * material3 的 ModalBottomSheetDialogLayout 实现了 DialogWindowProvider，沿 View 父链
 * 向上找即可拿到。找不到返回 null —— 调用方按"没有窗口可改"处理，不崩。
 */
private fun findHostDialogWindow(v: android.view.View): android.view.Window? {
    var p: android.view.ViewParent? = v.parent
    var depth = 0
    while (p != null && depth++ < 12) {
        if (p is androidx.compose.ui.window.DialogWindowProvider) return p.window
        p = (p as? android.view.View)?.parent
    }
    return null
}

// ── v3.3 note ───────────────────────────────────────────────────────────────
// Contrast is guaranteed inside `PaletteExtractor` (it returns an fg that
// clears WCAG 4.5:1 against its bg, adapting to dark-on-light or light-on-dark
// as the cover demands). The old per-screen `ensureContrast`/luminance helpers
// here were removed with v3.3 — the page now just trusts (bg, fg) from the
// extractor and paints with them directly.

