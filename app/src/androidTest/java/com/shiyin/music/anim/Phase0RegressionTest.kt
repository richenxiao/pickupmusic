package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * Phase 0 §0.5 新增回归用例（预期红登记到 expected-red.txt）。
 *
 *  (a) artistReturnSettledZeroChange —— 歌手页从专辑返回、提升为前台后，落稳后零变化。
 *  (b) coldCacheDestinationInvisible —— 冷缓存下飞行期间目的地锚点无任何可见像素
 *      （白底/占位/第二份封面）。覆盖 首页→专辑、音乐库→专辑、音乐库→歌单。
 *  (c) rigidCoverFlight —— 封面刚体：每帧 w==h、不超目标、不小于源、单调。
 *      断言函数带**合成数据自检**（w≠h / 过冲 / 缩水 必须判红），保证检测器本身有效。
 *
 * 全部为固定帧推进（MotionRecorder，冻结时钟），确定性。
 */
@RunWith(AndroidJUnit4::class)
class Phase0RegressionTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private fun boot(): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        return v
    }

    private fun visibleText(title: String) =
        rule.onAllNodesWithText(text = title).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = title)[it] }
            .firstOrNull {
                val r = it.getUnclippedBoundsInRoot()
                r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f
            }

    private fun rawClick(x: Float, y: Float) {
        val down = android.view.MotionEvent.obtain(0L, 0L, android.view.MotionEvent.ACTION_DOWN, x, y, 0)
        val up = android.view.MotionEvent.obtain(0L, 1L, android.view.MotionEvent.ACTION_UP, x, y, 0)
        rule.runOnUiThread {
            rule.activity.window.decorView.dispatchTouchEvent(down)
            rule.activity.window.decorView.dispatchTouchEvent(up)
        }
        down.recycle(); up.recycle()
    }

    // ── (a) 歌手页返回落稳后零变化 ─────────────────────────────────────
    // 用户 2026-11-13 录屏场景：歌手页已滚到「专辑」栏（顶部写真已折叠），点专辑卡，
    // 封面落回卡片约 0.2s 后，一张写真从落地的卡片位置连续放大飞到页顶（约 0.6s）后消失。
    //
    // 对照差异（v1 → v2）：
    //  · 旧版只在 detailBusy 解除后录 20 帧（0.32s），且 waitUntil/waitForIdle 在
    //    真实时钟下等，落地与开录之间还有空档 —— 0.2s 后才开始的 0.6s 重播整个漏掉。
    //  · v2 从 requestCloseDetail 前就开始录（冻结时钟，无空档），落地后再观察
    //    ≥1.5s（100 帧 × 16ms = 1.6s），判定只看落地帧之后的窗口。
    @Test
    fun artistReturnSettledZeroChange() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        closeLingeringDetail(v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        // Espresso 偶发 "performMeasureAndLayout called during measure layout"（宿主高负载时
        // 布局在绘制中被触发）——它不是断言失败，别让它把整例打死。
        runCatching { rule.waitForIdle() }
        val artistName = m.artists.firstOrNull() ?: "Dirty Moss"
        // 切到 artists 筛选后列表要一帧才重组出来：直接找会偶发"找不到歌手行"
        // （2026-11-13 全量跑实测）。waitUntil 会泵帧，等到行真的上屏。
        runCatching { rule.waitUntil(10_000) { visibleText(artistName) != null } }
        val artistRow = visibleText(artistName) ?: run {
            println("P0A 红: 找不到歌手行（候选=${m.artists}）"); return
        }
        artistRow.performClick()
        // 进入侧同样有"点击帧 busy 还没置位"的空窗：先等 busy=true 再等落定。
        runCatching { rule.waitUntil(15_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }
        runCatching { rule.waitForIdle() }

        // 歌手页里点一张专辑卡（专辑叠在歌手页上）：与 SmokeTest 同一交互路径。
        val scrolled = runCatching {
            rule.onNodeWithTag("artist_detail_list")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("artist_album_rail"))
            rule.onNodeWithTag("artist_album_rail")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("artist_album_${m.albumKey}"))
            true
        }.getOrDefault(false)
        val albumCard = if (scrolled) runCatching {
            rule.onNodeWithTag("artist_album_${m.albumKey}")
        }.getOrNull() else null
        if (albumCard == null) { println("P0A 红: 歌手页里找不到专辑卡"); return }
        albumCard.performClick()
        // 点击帧 busy 还是 false（AppRoot 的 LaunchedEffect 下一帧才置位）——直接等
        // `Album && !busy` 会命中这一帧空窗，把"还没开始飞"当成"已落定"。
        // 先等 busy=true（进入真正开始），再等落定。
        runCatching { rule.waitUntil(15_000) { v.detailBusy } }
        rule.waitUntil(15_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy
        }
        // 返回：专辑退出 → 歌手页提升为前台。从关闭动作前就开始录（冻结时钟，无空档）。
        val rec = MotionRecorder(rule, out, "P0A", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)
        println(
            "P0A 诊断[关闭前] opened=${v.openedDetail?.let { "${it.type}:${it.flightKey}" }} busy=${v.detailBusy} " +
                "behind=${v.detailBehind?.flightKey} below=${v.detailStackBelow?.flightKey} " +
                "promote=${v.detailPromoteBehind} returnTo=${v.detailReturnTo?.flightKey} " +
                "instantTabs=${v.detailInstantCloseTabs} surface=${v.detailSurfaceByTab} " +
                "flightKey=${com.shiyin.music.ui.Flight.key} flightT=${com.shiyin.music.ui.Flight.t} " +
                "flightRev=${com.shiyin.music.ui.Flight.reverse}"
        )
        rule.runOnUiThread { v.requestCloseDetail() }
        // busy 在退出侧同样**不是**当场置位：AppRoot 要先撤占位、再等两帧让源页列表
        // 组合出来，之后才 `detailBusy = true`。所以分两段等：① 退出被受理
        // （promote=true 或 busy=true）；② 落地（歌手页回到前台且 busy 解除）。
        var toAccept = 0
        while (!v.detailBusy && !v.detailPromoteBehind && toAccept < 200) { rec.step(1); toAccept++ }
        var toSettle = 0
        while ((v.detailBusy || v.openedDetail?.type != com.shiyin.music.ui.DetailType.Artist) && toSettle < 300) {
            rec.step(1); toSettle++
        }
        val settle = rec.frames.size
        println(
            "P0A 诊断[落地] busy=${v.detailBusy} 受理帧=$toAccept 落地帧=$toSettle settle=$settle " +
                "opened=${v.openedDetail?.let { "${it.type}:${it.flightKey}" }} " +
                "behind=${v.detailBehind?.flightKey} below=${v.detailStackBelow?.flightKey} " +
                "promote=${v.detailPromoteBehind} returnTo=${v.detailReturnTo?.flightKey} " +
                "instantTabs=${v.detailInstantCloseTabs} flightKey=${com.shiyin.music.ui.Flight.key} " +
                "flightT=${com.shiyin.music.ui.Flight.t} flightRev=${com.shiyin.music.ui.Flight.reverse}"
        )
        if (v.openedDetail?.type != com.shiyin.music.ui.DetailType.Artist) {
            println("P0A 红: 退出后不是歌手页 opened=${v.openedDetail?.type}")
            rec.end()
            return
        }
        rec.step(100)         // 落地后观察窗：100 帧 × 16ms = 1.6s
        rec.end()

        val frames = rec.frames
        val window = frames.size - settle
        if (settle < 2 || window < 90) { println("P0A 红: 观察窗不足 落地帧=$settle 窗口=$window（应≥90）"); return }
        val w = frames[0].width
        val h = frames[0].height
        val bottom = (h - 260).coerceAtMost(h)   // 排除底栏与迷你条（播放进度可能在动）
        var worst = 0f
        var worstFrame = -1
        for (i in settle + 1 until frames.size) {
            val d = regionDiffFrac(frames[settle], frames[i], 0, 0, w, bottom)
            if (d > worst) { worst = d; worstFrame = i }
        }
        println("P0A 落地帧=$settle 观察窗=${window}帧（1.6s） 最大变化=%.3f%%（落地帧→%d）".format(worst * 100, worstFrame))
        println(
            "P0A ${if (worst > 0.001f) "红: 歌手页落地后 ${worstFrame - settle} 帧内仍有变化（%.2f%%）".format(worst * 100) else "绿"}"
        )
    }

    // ── (b) 冷缓存：飞行期间目的地无任何可见像素 ────────────────────────
    // 三个入口拆成三个 @Test：runner 让每个方法独立 instrumentation 进程，
    // 同一进程里连跑会互相污染（上一例的详情层/详情栈状态）。
    @Test
    fun coldCacheHomeToAlbum() {
        coldCase("首页→专辑", Fixtures.COVER2, homeDaily = true)
    }

    @Test
    fun coldCacheLibraryToAlbum() {
        coldCase("音乐库→专辑", Fixtures.COVER, libChip = "albums")
    }

    @Test
    fun coldCacheLibraryToPlaylist() {
        coldCase("音乐库→歌单", Fixtures.PLAYLIST, libChip = "pls", text = Fixtures.PLAYLIST_NAME)
    }

    /**
     * 正控（检测器有效性）：注入 INJ_DOUBLE_COVER 后，同一入口跑一遍——
     * 整屏「飞出体之外的封面色像素」必须显著高于无注入时的水平（实测无注入 ≈0.4%，
     * 注入块 120dp² ≈ 5% 屏占比）。注入块画在详情层根部 BottomStart(120dp)，
     * 不落在目的地矩形里，所以正控用**整屏**口径；取不到 = 检测器盲区，
     * 与"用例绿"是两回事。
     */
    @Test
    fun coldCachePositiveControl() {
        com.shiyin.music.ui.AnimProbe.injection = com.shiyin.music.ui.AnimProbe.INJ_DOUBLE_COVER
        com.shiyin.music.ui.AnimProbe.injectColor = Fixtures.COVER
        try {
            val r = coldCase("[正控]音乐库→专辑", Fixtures.COVER, libChip = "albums", fullScan = true)
            println("P0B[正控] 整屏飞出体之外的同色=%.2f%%".format(r.secondFull * 100))
            println("P0B[正控] ${if (r.secondFull > 0.03f) "绿" else "红: 检测器盲区（注入的同色方块未被计入）"}")
        } finally {
            com.shiyin.music.ui.AnimProbe.injection = 0
            com.shiyin.music.ui.AnimProbe.injectColor = 0
        }
    }

    private data class ColdResult(
        val label: String,
        val flying: Int,
        val white: Float,
        val second: Float,      // 目的地矩形内、飞出体之外的同色像素占比
        val secondFull: Float,  // 整屏、飞出体之外的同色像素占比（正控用）
    ) {
        val red get() = white > 0.005f || second > 0.08f
    }

    /** 关闭上一例子留下的详情层（同一 test 方法里连续跑多个入口时必须先清）。 */
    private fun closeLingeringDetail(v: MainViewModel) {
        if (v.openedDetail == null) return
        rule.runOnUiThread { v.requestCloseDetail() }
        runCatching { rule.waitUntil(15_000) { v.openedDetail == null && !v.detailBusy } }
        rule.waitForIdle()
    }

    /**
     * 飞行期间（flight:state t1<0.999）目的地矩形内：
     *  · near-white 像素 > 0.5% ⇒ 红（白底/白占位）
     *  · 目的地封面色像素（飞出飞行体矩形之外）> 8% ⇒ 红（第二份封面提前绘制）
     */
    private fun coldCase(
        label: String,
        destColor: Int,
        homeDaily: Boolean = false,
        libChip: String? = null,
        text: String? = null,
        fullScan: Boolean = false,
    ): ColdResult {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        com.shiyin.music.ui.components.ArtCache.clearAll(ctx)
        closeLingeringDetail(v)
        rule.runOnUiThread {
            if (libChip != null) { v.tab = Tab.Library; v.libChip = libChip }
            else { v.tab = Tab.Home }
        }
        rule.waitForIdle()

        val rec = MotionRecorder(rule, out, "P0B", mainView = { rule.activity.window.decorView })
        rec.begin()
        var started = false
        if (homeDaily) {
            val cal = java.util.Calendar.getInstance()
            val tag = "${cal.get(java.util.Calendar.YEAR)}_${cal.get(java.util.Calendar.DAY_OF_YEAR)}"
            ctx.getSharedPreferences("daily_rec", android.content.Context.MODE_PRIVATE)
                .edit().putString("picks_$tag", m.album2Key).commit()
            rule.runOnUiThread { v.tab = Tab.Search }
            rule.waitForIdle()
            rule.runOnUiThread { v.tab = Tab.Home }
            rule.waitForIdle()
            val cardTag = "home_album_home-daily-${m.album2Key}"
            runCatching { rule.waitUntil(10_000) { runCatching { rule.onNodeWithTag(cardTag).fetchSemanticsNode() }.isSuccess } }
            val pt = runCatching { rule.onNodeWithTag(cardTag).fetchSemanticsNode().boundsInWindow.center }.getOrNull()
            if (pt != null) { rawClick(pt.x, pt.y); started = true }
        } else if (text != null) {
            val row = visibleText(text)
            if (row != null) { row.performClick(); started = true }
        } else {
            val row = visibleText(m.albumTitle)
            if (row != null) { row.performClick(); started = true }
        }
        if (!started) {
            rec.end(); println("P0B[$label] 红: 入口未命中（诊断: openedDetail=${v.openedDetail} chip=${libChip ?: "home"}）")
            return ColdResult(label, 0, 0f, 0f, 0f)
        }
        rec.step(2)
        var n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(10)
        rec.end()

        val pos = rec.series("detail:coverPos").lastOrNull()
        if (pos == null) {
            println("P0B[$label] 红: 无 detail:coverPos（诊断: openedDetail=${v.openedDetail} busy=${v.detailBusy} 帧=${rec.frames.size}）")
            return ColdResult(label, 0, 0f, 0f, 0f)
        }
        val L = (pos.values["left"] ?: 0f).toInt()
        val T = (pos.values["top"] ?: 0f).toInt()
        val R = (pos.values["right"] ?: 0f).toInt()
        val B = (pos.values["bottom"] ?: 0f).toInt()

        // 逐帧：飞行中的帧（t1<0.999），飞行体矩形之外的封面色 / 整个目的地矩形的近白。
        val flying = rec.series("flight:state").filter { (it.values["t1"] ?: 1f) < 0.999f }.map { it.frame }.toHashSet()
        val flyers = rec.series("flight:cover").associate { it.frame to it.values }
        var worstWhite = 0f
        var worstSecond = 0f
        var worstSecondFull = 0f
        for (f in rec.frames.indices) {
            if (f !in flying) continue
            val bmp = rec.frames[f]
            val l = L.coerceAtLeast(0); val t = T.coerceAtLeast(0)
            val r = R.coerceAtMost(bmp.width); val b = B.coerceAtMost(bmp.height)
            if (r <= l || b <= t) continue
            val fl = flyers[f]
            val fx0 = (fl?.get("l") ?: -1e4f).toInt(); val fy0 = (fl?.get("t") ?: -1e4f).toInt()
            val fx1 = (fl?.get("r") ?: -1e4f).toInt(); val fy1 = (fl?.get("b") ?: -1e4f).toInt()
            val px = IntArray((r - l) * (b - t))
            bmp.getPixels(px, 0, r - l, l, t, r - l, b - t)
            var white = 0; var second = 0
            for (yy in 0 until (b - t)) for (xx in 0 until (r - l)) {
                val p = px[yy * (r - l) + xx]
                if (colorNear(p, -0x101010, 235)) white++
                val ax = l + xx; val ay = t + yy
                val inFlyer = ax >= fx0 && ax < fx1 && ay >= fy0 && ay < fy1
                if (!inFlyer && colorNearColor(p, destColor)) second++
            }
            val total = px.size.toFloat()
            worstWhite = maxOf(worstWhite, white / total)
            worstSecond = maxOf(worstSecond, second / total)
            if (fullScan) {
                val all = IntArray(bmp.width * bmp.height)
                bmp.getPixels(all, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                var full = 0
                for (ay in 0 until bmp.height) for (ax in 0 until bmp.width) {
                    val inFlyer = ax >= fx0 && ax < fx1 && ay >= fy0 && ay < fy1
                    if (!inFlyer && colorNearColor(all[ay * bmp.width + ax], destColor)) full++
                }
                worstSecondFull = maxOf(worstSecondFull, full / all.size.toFloat())
            }
        }
        println("P0B[$label] 飞行帧数=${flying.size} white=%.2f%% destColor(飞出体)=%.2f%%"
            .format(worstWhite * 100, worstSecond * 100))
        // 第二份封面的阈值取 8%：列表页本身在同一颜色值下**可见于目的地矩形背后**
        // （源行 112px ≈ 目的地矩形的 5%，冷缓存时 scrim 还半透明），5% 阈值会误报；
        // 真实的"目的地提前绘制"是接近整块的（旧缺陷实测 ≈100%）。
        val res = ColdResult(label, flying.size, worstWhite, worstSecond, worstSecondFull)
        println("P0B[$label] ${if (res.red) "红: 目的地飞行期间有可见绘制" else "绿"}")
        return res
    }

    private fun colorNear(p: Int, _unused: Int, threshold: Int): Boolean {
        val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val b = p and 0xFF
        return r > threshold && g > threshold && b > threshold
    }

    private fun colorNearColor(p: Int, c: Int): Boolean {
        val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val b = p and 0xFF
        val cr = c shr 16 and 0xFF; val cg = c shr 8 and 0xFF; val cb = c and 0xFF
        return abs(r - cr) <= 24 && abs(g - cg) <= 24 && abs(b - cb) <= 24
    }

    // ── (c) 封面刚体 ─────────────────────────────────────────────────
    @Test
    fun rigidCoverFlight() {
        // 自检：合成数据必须判红（保证检测器本身有效）。
        val bad = listOf(
            "w≠h" to Triple(100f, 90f, 0.5f),
            "过冲" to Triple(600f, 600f, 0.5f),
            "小于源" to Triple(50f, 50f, 0.5f),
        )
        for ((name, b) in bad) {
            val verdict = rigidVerdict(listOf(b), srcW = 112f, dstW = 480f)
            println("P0C 自检[$name] ${if (verdict != null) "ok(判红): $verdict" else "**盲区: 合成缺陷未判红**"}")
        }

        val v = boot()
        val m = Fixtures.seed(ctx, v)
        closeLingeringDetail(v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "albums" }
        rule.waitForIdle()
        val row = visibleText(m.albumTitle) ?: run { println("P0C 红: 找不到专辑行"); return }
        val rec = MotionRecorder(rule, out, "P0C", mainView = { rule.activity.window.decorView })
        rec.begin()
        row.performClick()
        rec.step(2)
        var n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(5)
        rec.end()

        val rows = rec.series("flight:cover")
        if (rows.size < 4) { println("P0C 红: 飞行探针样本不足 (${rows.size})"); return }
        val frames = rows.map { Triple(it.values["w"] ?: 0f, it.values["h"] ?: 0f, it.values["q"] ?: 0f) }
        val verdict = rigidVerdict(frames, srcW = frames.first().first, dstW = frames.last().first)
        println("P0C 帧数=${frames.size} srcW=${frames.first().first} dstW=${frames.last().first}")
        println("P0C ${if (verdict == null) "绿" else "红: $verdict"}")
    }

    /** w==h、尺寸在 [src,dst] 内、进入方向单调不减。返回 null = 绿。
     *
     *  裁切区域：专辑/歌单路径是 `drawImage(dst = 飞行矩形)`，源裁切**恒为整张位图**，
     *  所以「裁切区域不变」等价于「矩形是方的」（w==h，这里已断言）+ 位图本身是方的
     *  （夹具是纯色方图）。歌手写真路径有独立的 `flight:img` 探针，见
     *  [rigidArtistHeroFlight]。 */
    private fun rigidVerdict(frames: List<Triple<Float, Float, Float>>, srcW: Float, dstW: Float): String? {
        var prev = -1f
        for ((i, f) in frames.withIndex()) {
            val (w, h, _) = f
            if (abs(w - h) > 0.5f) return "第${i}帧 w!=h (%.1f vs %.1f)".format(w, h)
            if (w > dstW + 0.5f) return "第${i}帧 过冲 (%.1f > %.1f)".format(w, dstW)
            if (w < srcW - 0.5f) return "第${i}帧 小于源 (%.1f < %.1f)".format(w, srcW)
            if (prev > 0f && w < prev - 0.5f) return "第${i}帧 回缩 (%.1f < %.1f)".format(w, prev)
            prev = w
        }
        return null
    }

    // ── (c') 歌手写真：等比填充、只放大不拉伸（flight:img 探针）────────────
    @Test
    fun rigidArtistHeroFlight() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        closeLingeringDetail(v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        rule.waitForIdle()
        val name = m.artists.firstOrNull() ?: run { println("P0C[歌手] 红: 无歌手夹具"); return }
        val row = visibleText(name) ?: run { println("P0C[歌手] 红: 找不到歌手行"); return }
        val rec = MotionRecorder(rule, out, "P0C2", mainView = { rule.activity.window.decorView })
        rec.begin()
        row.performClick()
        rec.step(2)
        var n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(5)
        rec.end()

        val rows = rec.series("flight:img")
        if (rows.size < 4) { println("P0C[歌手] 红: flight:img 样本不足 (${rows.size})"); return }
        var bad = ""
        var maxW = 0f
        for ((i, r) in rows.withIndex()) {
            val w = r.values["w"] ?: continue
            val h = r.values["h"] ?: continue
            val winW = (r.values["winR"] ?: 0f) - (r.values["winL"] ?: 0f)
            val winH = (r.values["winB"] ?: 0f) - (r.values["winT"] ?: 0f)
            // 裁切区域不变：srcSize 恒为整张位图（AppRoot 的 drawImage 写死），所以
            // 「等比」⇔ 绘制宽高比 == 原图宽高比；夹具是方图 ⇒ w==h。
            if (abs(w - h) > maxOf(1f, w * 0.01f)) {
                bad = "第${i}帧 写真被拉伸 (%.1fx%.1f)".format(w, h); break
            }
            if (w + 0.5f < winW || h + 0.5f < winH) {
                bad = "第${i}帧 未铺满窗口 (%.1fx%.1f < %.1fx%.1f)".format(w, h, winW, winH); break
            }
            maxW = maxOf(maxW, w)
        }
        val lastWin = (rows.last().values["winR"] ?: 0f) - (rows.last().values["winL"] ?: 0f)
        println("P0C[歌手] 帧数=${rows.size} 最大绘制=%.1f 终态窗口=%.1f".format(maxW, lastWin))
        println("P0C[歌手] ${if (bad.isEmpty()) "绿" else "红: $bad"}")
    }

    // ── 像素差（0..1）：两帧在矩形内的差异占比 ─────────────────────────
    private fun regionDiffFrac(a: Bitmap, b: Bitmap, l: Int, t: Int, r: Int, bt: Int): Float {
        val w = (r - l).coerceAtMost(minOf(a.width, b.width) - l)
        val h = (bt - t).coerceAtMost(minOf(a.height, b.height) - t)
        if (w <= 0 || h <= 0) return 0f
        val pa = IntArray(w * h); val pb = IntArray(w * h)
        a.getPixels(pa, 0, w, l, t, w, h)
        b.getPixels(pb, 0, w, l, t, w, h)
        var diff = 0
        for (i in pa.indices) {
            val x = pa[i]; val y = pb[i]
            val d = abs((x shr 16 and 0xFF) - (y shr 16 and 0xFF)) +
                abs((x shr 8 and 0xFF) - (y shr 8 and 0xFF)) +
                abs((x and 0xFF) - (y and 0xFF))
            if (d > 72) diff++
        }
        return diff.toFloat() / pa.size
    }
}
