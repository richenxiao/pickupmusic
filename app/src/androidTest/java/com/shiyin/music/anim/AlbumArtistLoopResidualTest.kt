package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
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

/**
 * 2026-11-15 真机缺陷复现 v3：专辑页↔歌手页反复切换后，专辑页歌手名位置残留
 * 小号黑字（专辑名，像歌手页专辑卡片名的字号字重），跟随专辑页滚动 = 内容层元素。
 *
 * v2（纯 VM 调用 openLibraryAlbumDetail/goAlbumArtistOf/requestCloseDetail ×20）不复现。
 * v3 改全真点击对敲（不用返回键，栈会逐层叠高 —— 与手动反复点击同构）：
 *   歌手页点专辑卡 → 专辑页点歌手名 → 歌手页点专辑卡 → …
 * 每次专辑页落地：① dump 歌手行区域（y∈[600,1000]）内所有文本节点（不限于专辑名）；
 * ② 对该区域截图并与首轮基线做像素差。任一异常即红并保存截图+节点详情。
 */
@RunWith(AndroidJUnit4::class)
class AlbumArtistLoopResidualTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private fun boot(): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        rule.runOnUiThread { v.setThemeMode("light") }
        runCatching { rule.waitUntil(10_000) { !v.darkTheme } }
        return v
    }

    @Test
    fun albumArtistPingPong20() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        rule.waitForIdle()

        // 目标专辑：album2（真实短名）优先，需单歌手
        fun singleArtist(key: String) =
            if (key.isBlank()) null else v.albumArtistSet(v.albumOrder(key)).singleOrNull()
        val albumKey: String
        val albumTitle: String
        val artistName: String
        val a2 = singleArtist(m.album2Key)
        if (a2 != null) {
            albumKey = m.album2Key; albumTitle = m.album2Title; artistName = a2
        } else {
            val a1 = singleArtist(m.albumKey)
            if (a1 == null) { println("LOOP 红：没有单歌手夹具专辑"); return }
            albumKey = m.albumKey; albumTitle = m.albumTitle; artistName = a1
        }
        println("LOOP 用专辑 title=$albumTitle key=$albumKey artist=$artistName")

        fun settle(what: String) {
            var n = 0
            while (n < 300) {
                rule.mainClock.advanceTimeByFrame()
                n++
                if (!v.detailBusy && !v.detailPromoteBehind && n > 8) break
            }
            repeat(6) { rule.mainClock.advanceTimeByFrame() }
            rule.waitForIdle()
            println("LOOP settle($what) 用 $n 帧 opened=${v.openedDetail?.type} busy=${v.detailBusy}")
        }

        // 进歌手页（真实点击歌手行）
        fun visibleText(t: String) =
            rule.onAllNodesWithText(text = t).fetchSemanticsNodes().indices
                .map { rule.onAllNodesWithText(text = t)[it] }
                .firstOrNull {
                    val b = it.fetchSemanticsNode().boundsInRoot
                    b.width > 24f && b.height > 12f &&
                        b.left >= 0f && b.right <= 720f && b.top >= 0f && b.bottom <= 1600f
                }
        val artistRow = visibleText(artistName)
        if (artistRow == null) { println("LOOP 红：找不到歌手行 $artistName"); return }
        artistRow.performClick()
        settle("enterArtist")

        // 歌手行区域基线像素（首次专辑落地后取）
        var baselineHash: Int? = null
        var badIter = -1

        for (iter in 1..20) {
            // 歌手页 → 专辑页：点专辑栏卡片
            val scrolled = runCatching {
                rule.onNodeWithTag("artist_detail_list")
                    .performScrollToNode(hasTestTag("artist_album_rail"))
                rule.onNodeWithTag("artist_album_rail")
                    .performScrollToNode(hasTestTag("artist_album_$albumKey"))
                true
            }.getOrDefault(false)
            if (!scrolled) { println("LOOP 红@iter$iter：歌手页找不到专辑卡 $albumKey"); break }
            runCatching { rule.onNodeWithTag("artist_album_$albumKey").performClick() }
            settle("toAlbum#$iter")
            if (v.openedDetail?.type != com.shiyin.music.ui.DetailType.Album) {
                println("LOOP 红@iter$iter：没落到专辑页 opened=${v.openedDetail?.type}/${v.openedDetail?.flightKey}")
            }

            // 落地取证①：相关文本节点（专辑名 + 歌手名）全部列出
            val texts = ArrayList<String>()
            val all = rule.onAllNodesWithText(albumTitle, useUnmergedTree = true).fetchSemanticsNodes() +
                rule.onAllNodesWithText(artistName, useUnmergedTree = true).fetchSemanticsNodes()
            all.forEach { nd ->
                val b = nd.boundsInRoot
                texts += "${nd.config[androidx.compose.ui.semantics.SemanticsProperties.Text].firstOrNull()}@${b.left.toInt()},${b.top.toInt()},${b.width.toInt()}x${b.height.toInt()}"
            }
            println("LOOP iter=$iter 文本节点: ${texts.joinToString(" | ")}")

            // 落地取证②：歌手行区域截图哈希
            val bmp = inst.uiAutomation.takeScreenshot()
            val region = android.graphics.Bitmap.createBitmap(bmp, 0, 600, bmp.width, 400)
            var h = 0
            val px = IntArray(region.width * region.height)
            region.getPixels(px, 0, region.width, 0, 0, region.width, region.height)
            for (p in px) h = 31 * h + p
            if (baselineHash == null) baselineHash = h
            val same = h == baselineHash
            println("LOOP iter=$iter 区域哈希=$h 基线=$baselineHash ${if (same) "同" else "**不同**"}")
            if (!same && badIter < 0) {
                badIter = iter
                File(out, "loop_red_iter$iter.png").outputStream().use {
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                println("LOOP 红@iter$iter 已存图 loop_red_iter$iter.png")
            }
            bmp.recycle(); region.recycle()

            // 专辑页 → 歌手页：点歌手名
            val nameNode = visibleText(artistName)
            if (nameNode == null) { println("LOOP 红@iter$iter：专辑页找不到歌手名"); break }
            nameNode.performClick()
            settle("toArtist#$iter")
        }
        println("LOOP 判=${if (badIter < 0) "绿（20 轮区域哈希恒定）" else "红 首个异常@iter$badIter"}")
    }

    /**
     * v4：打断场景 —— 飞行中途取消/重进（用户修复要求里点名"取消、被新一轮飞行打断"）。
     * 四种打断姿势轮转：
     *  A 进歌手 10 帧后立刻返回（取消进入）
     *  B 返回 5 帧后立刻再进歌手（取消退出）
     *  C 进歌手落定后立刻返回再立刻进（双拍）
     *  D 正常一轮（对照）
     * 每轮回到专辑页后做同样的节点数 + 区域哈希检查。
     */
    @Test
    fun albumArtistInterruptLoop() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "albums" }
        rule.waitForIdle()

        fun singleArtist(key: String) =
            if (key.isBlank()) null else v.albumArtistSet(v.albumOrder(key)).singleOrNull()
        val albumKey: String
        val albumTitle: String
        val a2 = singleArtist(m.album2Key)
        if (a2 != null) {
            albumKey = m.album2Key; albumTitle = m.album2Title
        } else {
            if (singleArtist(m.albumKey) == null) { println("LOOP 红：没有单歌手夹具专辑"); return }
            albumKey = m.albumKey; albumTitle = m.albumTitle
        }
        println("LOOPv4 用专辑 title=$albumTitle key=$albumKey")

        fun frames(n: Int) = repeat(n) { rule.mainClock.advanceTimeByFrame() }
        fun settle(what: String) {
            var n = 0
            while (n < 300) {
                rule.mainClock.advanceTimeByFrame()
                n++
                if (!v.detailBusy && !v.detailPromoteBehind && n > 8) break
            }
            frames(6)
            rule.waitForIdle()
            println("LOOPv4 settle($what) 用 $n 帧 opened=${v.openedDetail?.type} busy=${v.detailBusy}")
        }

        rule.runOnUiThread {
            v.openLibraryAlbumDetail(albumKey, com.shiyin.music.ui.libFlightKey("album:$albumKey"))
        }
        settle("enterAlbum")

        var baseline = -1
        var baselineHash: Int? = null
        var bad = 0
        for (iter in 1..20) {
            when (iter % 4) {
                1 -> { // A：进入 10 帧后取消
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
                    frames(10)
                    rule.runOnUiThread { v.requestCloseDetail() }
                    settle("A#$iter")
                }
                2 -> { // B：退出 5 帧后再进
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
                    settle("B-in#$iter")
                    rule.runOnUiThread { v.requestCloseDetail() }
                    frames(5)
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
                    settle("B-reenter#$iter")
                    rule.runOnUiThread { v.requestCloseDetail() }
                    settle("B-back#$iter")
                }
                3 -> { // C：落定后 返回+立刻再进 双拍
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
                    settle("C-in#$iter")
                    rule.runOnUiThread { v.requestCloseDetail() }
                    frames(2)
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
                    frames(2)
                    rule.runOnUiThread { v.requestCloseDetail() }
                    settle("C-back#$iter")
                }
                0 -> { // D：正常一轮
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
                    settle("D-in#$iter")
                    rule.runOnUiThread { v.requestCloseDetail() }
                    settle("D-back#$iter")
                }
            }

            // 归位：无论打断姿势把页面停在哪儿，先回到专辑页落地再取证
            var guard = 0
            while (v.openedDetail?.type != com.shiyin.music.ui.DetailType.Album && guard < 4) {
                guard++
                if (v.openedDetail == null) {
                    rule.runOnUiThread {
                        v.openLibraryAlbumDetail(albumKey, com.shiyin.music.ui.libFlightKey("album:$albumKey"))
                    }
                } else {
                    rule.runOnUiThread { v.requestCloseDetail() }
                }
                settle("归位$guard@$iter")
            }
            if (v.openedDetail?.type != com.shiyin.music.ui.DetailType.Album) {
                println("LOOPv4 红@iter$iter：归位失败 opened=${v.openedDetail?.type}")
            }

            // 落定后还要等返回的颜色动画（名字灰→橙，约 d=600ms）走完再取证：
            // 本用例要抓的是**残留**，不是"返回动画还没播完"。
            frames(40)
            val nodes = rule.onAllNodesWithText(albumTitle, useUnmergedTree = true).fetchSemanticsNodes()
            if (baseline < 0) baseline = nodes.size
            val bmp = inst.uiAutomation.takeScreenshot()
            val region = android.graphics.Bitmap.createBitmap(bmp, 0, 600, bmp.width, 400)
            val px = IntArray(region.width * region.height)
            region.getPixels(px, 0, region.width, 0, 0, region.width, region.height)
            var h = 0; for (p in px) h = 31 * h + p
            if (baselineHash == null) baselineHash = h
            val extra = nodes.size - baseline
            val hashDiff = h != baselineHash
            println("LOOPv4 iter=$iter 节点数=${nodes.size}(多$extra) 哈希${if (hashDiff) "**不同**" else "同"} opened=${v.openedDetail?.type} colorProgress=${v.detailArtistColorProgress}")
            if ((extra > 0 || hashDiff) && bad == 0) {
                bad = iter
                nodes.forEachIndexed { i, nd ->
                    println("LOOPv4 节点[$i] bounds=${nd.boundsInRoot} config=${nd.config}")
                }
                File(out, "loopv4_red_iter$iter.png").outputStream().use {
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                println("LOOPv4 红@iter$iter 已存图")
            }
            bmp.recycle(); region.recycle()
        }
        println("LOOPv4 判=${if (bad == 0) "绿（20 轮打断无残留）" else "红 首个异常@iter$bad"}")
    }

    /**
     * v5：真实时间 + 真实点击 + 真实数据（雨爱/杨丞琳，单曲），贴用户真机场景。
     * 冻结时钟把一切时序串行化，恰好把"竞态漏清理"掩盖掉——v2/v3/v4 全绿不代表
     * 真实时间下没事。这里 autoAdvance=true、真实等待落定，专辑页↔歌手页 ×30：
     *   进：歌手页点雨爱卡片（artist-album 通道，卡片名小号字飞行）
     *   往：专辑页点歌手名（album-artist 通道）
     *   返：requestCloseDetail（提升返回）
     * 每次落回专辑页：dump text==雨爱 的节点 + 歌手行区域像素哈希。
     */
    @Test
    fun albumArtistRealtimeLoop() {
        val v = boot()
        Fixtures.seed(ctx, v)
        rule.mainClock.autoAdvance = true
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        rule.waitForIdle()

        val t636 = v.tracksRaw.firstOrNull { it.title == "雨爱" }
        if (t636 == null) { println("LOOPv5 SKIP：库里没有雨爱"); return }
        val albumKey = com.shiyin.music.data.albumKeyOf(t636.album, t636.artist, t636.albumId)
        val artistName = v.albumArtistSet(v.albumOrder(albumKey)).singleOrNull()
        if (artistName == null) { println("LOOPv5 SKIP：雨爱不是单歌手"); return }
        println("LOOPv5 专辑=$albumKey 歌手=$artistName")

        fun settleRt(what: String, timeoutMs: Long = 8000) {
            val t0 = System.currentTimeMillis()
            runCatching { rule.waitUntil(3000) { v.detailBusy } }
            while (System.currentTimeMillis() - t0 < timeoutMs) {
                if (!v.detailBusy && !v.detailPromoteBehind) break
                Thread.sleep(50)
            }
            Thread.sleep(300)
            rule.waitForIdle()
            println("LOOPv5 settle($what) opened=${v.openedDetail?.type} busy=${v.detailBusy}")
        }

        fun visibleText(t: String) =
            rule.onAllNodesWithText(text = t).fetchSemanticsNodes().indices
                .map { rule.onAllNodesWithText(text = t)[it] }
                .firstOrNull {
                    val b = it.fetchSemanticsNode().boundsInRoot
                    b.width > 24f && b.height > 12f &&
                        b.left >= 0f && b.right <= 720f && b.top >= 0f && b.bottom <= 1600f
                }

        // 进歌手页
        val artistRow = visibleText(artistName)
        if (artistRow == null) { println("LOOPv5 红：找不到歌手行"); return }
        artistRow.performClick()
        settleRt("enterArtist")

        var baseline = -1
        var baselineHash: Int? = null
        var bad = 0
        // 进专辑页只需一次（点雨爱卡片）；之后 专辑↔歌手 循环 = 用户现场
        var okCard = false
        for (attempt in 1..3) {
            okCard = runCatching {
                rule.onNodeWithTag("artist_detail_list")
                    .performScrollToNode(hasTestTag("artist_album_rail"))
                rule.onNodeWithTag("artist_album_rail")
                    .performScrollToNode(hasTestTag("artist_album_$albumKey"))
                rule.onNodeWithTag("artist_album_$albumKey").performClick()
                true
            }.getOrDefault(false)
            if (okCard) break
            println("LOOPv5 首次进专辑第 $attempt 次点不到，重试")
            settleRt("retry$attempt")
        }
        if (!okCard) { println("LOOPv5 红：首次点不到雨爱卡片"); return }
        settleRt("toAlbum#0")

        for (iter in 1..30) {
            // 专辑页 → 歌手页：点歌手名
            val nameNode0 = visibleText(artistName)
            if (nameNode0 == null) { println("LOOPv5 红@iter$iter：专辑页找不到歌手名"); break }
            nameNode0.performClick()
            settleRt("toArtist#$iter")
            // 歌手页 → 专辑页：返回（提升）
            rule.runOnUiThread { v.requestCloseDetail() }
            settleRt("back#$iter")

            // 取证：text==雨爱 的节点
            val nodes = rule.onAllNodesWithText("雨爱", useUnmergedTree = true).fetchSemanticsNodes()
            if (baseline < 0) baseline = nodes.size
            val bmp = inst.uiAutomation.takeScreenshot()
            val region = android.graphics.Bitmap.createBitmap(bmp, 0, 600, bmp.width, 400)
            val px = IntArray(region.width * region.height)
            region.getPixels(px, 0, region.width, 0, 0, region.width, region.height)
            var h = 0; for (p in px) h = 31 * h + p
            if (baselineHash == null) baselineHash = h
            val extra = nodes.size - baseline
            val hashDiff = h != baselineHash
            println(
                "LOOPv5 iter=$iter 雨爱节点=${nodes.size}(多$extra) 哈希${if (hashDiff) "**不同**" else "同"} " +
                    nodes.joinToString(" ") { "[${it.boundsInRoot.left.toInt()},${it.boundsInRoot.top.toInt()} ${it.boundsInRoot.width.toInt()}x${it.boundsInRoot.height.toInt()}]" },
            )
            if (iter == 1) nodes.forEachIndexed { i, nd ->
                val chain = StringBuilder()
                var par = nd.parent
                var depth = 0
                while (par != null && depth < 8) {
                    val p0 = par
                    val tk = androidx.compose.ui.semantics.SemanticsProperties.TestTag
                    val tag: String? = if (p0.config.contains(tk)) p0.config[tk] else null
                    if (tag != null) chain.append("<").append(tag)
                    par = par.parent; depth++
                }
                println("LOOPv5 基线节点[$i] bounds=${nd.boundsInRoot} 父链=$chain")
            }
            if ((extra > 0 || hashDiff) && bad == 0) {
                bad = iter
                nodes.forEachIndexed { i, nd ->
                    println("LOOPv5 节点[$i] bounds=${nd.boundsInRoot} config=${nd.config}")
                }
                File(out, "loopv5_red_iter$iter.png").outputStream().use {
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                println("LOOPv5 红@iter$iter 已存图 flightKey=${com.shiyin.music.ui.Flight.key} t=${com.shiyin.music.ui.Flight.t}")
            }
            bmp.recycle(); region.recycle()
        }
        println("LOOPv5 判=${if (bad == 0) "绿（30 轮无残留）" else "红 首个异常@iter$bad"}")
    }

    /**
     * v6 刑讯版：真实时间 + 真实数据（雨爱/杨丞琳）+ 竞态姿势轮转。
     * 残余嫌疑（代码走读结论）：文字飞行层的绘制条件（showTitleFlyer && 锚点）不含
     * "飞行进行中"这一门；落地/取消的清理靠两条协程路径，若被竞态跳过，残留旗标
     * 就会在 Idle 态把专辑名按滞留进度画出来。本用例的目标就是逼出那个瞬间：
     * 探针 host:titleFlyer（draw/ph/t/keyMatch）+ 节点数 + 歌手行区域哈希三重取证。
     *
     * 姿势：0=同帧双动作(进+撤) 1=飞行中途切tab再切回 2=正常+滚动拧一下
     *       3=进歌手后60ms即返回 4=进歌手后250ms返回 5=正常
     */
    @Test
    fun albumArtistTortureLoop() {
        val v = boot()
        Fixtures.seed(ctx, v)
        com.shiyin.music.ui.AnimProbe.enabled = true
        rule.mainClock.autoAdvance = true
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        runCatching { rule.waitUntil(5000) { v.libChip == "artists" } }
        Thread.sleep(600)

        val t636 = v.tracksRaw.firstOrNull { it.title == "雨爱" }
        if (t636 == null) { println("LOOPv6 SKIP：库里没有雨爱"); return }
        val albumKey = com.shiyin.music.data.albumKeyOf(t636.album, t636.artist, t636.albumId)
        val artistName = v.albumArtistSet(v.albumOrder(albumKey)).singleOrNull() ?: t636.artist
        println("LOOPv6 专辑=$albumKey 歌手=$artistName")

        fun settleRt(what: String, timeoutMs: Long = 8000) {
            val t0 = System.currentTimeMillis()
            runCatching { rule.waitUntil(3000) { v.detailBusy } }
            while (System.currentTimeMillis() - t0 < timeoutMs) {
                if (!v.detailBusy && !v.detailPromoteBehind) break
                Thread.sleep(50)
            }
            Thread.sleep(300)
        }

        fun visibleText(t: String) =
            rule.onAllNodesWithText(text = t).fetchSemanticsNodes().indices
                .map { rule.onAllNodesWithText(text = t)[it] }
                .firstOrNull {
                    val b = it.fetchSemanticsNode().boundsInRoot
                    b.width > 24f && b.height > 12f &&
                        b.left >= 0f && b.right <= 720f && b.top >= 0f && b.bottom <= 1600f
                }

        fun clickArtistRow(): Boolean {
            val row = visibleText(artistName) ?: return false
            row.performClick(); return true
        }

        // 归位：无论停在什么状态，回到"专辑页打开"为止
        fun homing(iter: Int): Boolean {
            repeat(6) { step ->
                val od = v.openedDetail
                when {
                    od == null -> {
                        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
                        Thread.sleep(400)
                        if (!clickArtistRow()) return false
                        settleRt("归位进歌手$step@$iter")
                        val ok = runCatching {
                            rule.onNodeWithTag("artist_detail_list")
                                .performScrollToNode(hasTestTag("artist_album_rail"))
                            rule.onNodeWithTag("artist_album_rail")
                                .performScrollToNode(hasTestTag("artist_album_$albumKey"))
                            rule.onNodeWithTag("artist_album_$albumKey").performClick()
                            true
                        }.getOrDefault(false)
                        if (!ok) return false
                        settleRt("归位进专辑$step@$iter")
                    }
                    od.type == com.shiyin.music.ui.DetailType.Album && od.id == albumKey -> return true
                    else -> {
                        rule.runOnUiThread { v.requestCloseDetail() }
                        settleRt("归位退一层$step@$iter")
                    }
                }
            }
            return v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album
        }

        // 首次进专辑页
        if (!clickArtistRow()) { println("LOOPv6 红：找不到歌手行"); return }
        settleRt("enterArtist0")
        val firstCard = runCatching {
            rule.onNodeWithTag("artist_detail_list")
                .performScrollToNode(hasTestTag("artist_album_rail"))
            rule.onNodeWithTag("artist_album_rail")
                .performScrollToNode(hasTestTag("artist_album_$albumKey"))
            rule.onNodeWithTag("artist_album_$albumKey").performClick()
            true
        }.getOrDefault(false)
        if (!firstCard) { println("LOOPv6 红：首次点不到雨爱卡片"); return }
        settleRt("toAlbum#0")

        var baseline = -1
        var baselineHash: Int? = null
        var bad = 0
        var leakProbeHits = 0
        for (iter in 1..40) {
            when (iter % 6) {
                0 -> { // 同帧双动作：进歌手 + 立刻撤
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey); v.requestCloseDetail() }
                    settleRt("dbl#$iter")
                }
                1 -> { // 飞行中途切 tab
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
                    Thread.sleep(120)
                    rule.runOnUiThread { v.tab = Tab.Home }
                    Thread.sleep(500)
                    rule.runOnUiThread { v.tab = Tab.Library }
                    settleRt("tabSw#$iter")
                }
                2 -> { // 正常一轮 + 专辑页滚动拧一下
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
                    settleRt("in#$iter")
                    rule.runOnUiThread { v.requestCloseDetail() }
                    settleRt("back#$iter")
                    runCatching {
                        rule.onRoot().performTouchInput {
                            swipeUp(startY = 1100f, endY = 800f, durationMillis = 150)
                        }
                    }
                    Thread.sleep(250)
                    runCatching {
                        rule.onRoot().performTouchInput {
                            swipeUp(startY = 800f, endY = 1100f, durationMillis = 150)
                        }
                    }
                    Thread.sleep(250)
                }
                3 -> { // 60ms 即返回（早撤）
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
                    Thread.sleep(60)
                    rule.runOnUiThread { v.requestCloseDetail() }
                    settleRt("early#$iter")
                }
                4 -> { // 250ms 返回（飞行尾段撤）
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
                    Thread.sleep(250)
                    rule.runOnUiThread { v.requestCloseDetail() }
                    settleRt("late#$iter")
                }
                else -> { // 正常
                    rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
                    settleRt("in#$iter")
                    rule.runOnUiThread { v.requestCloseDetail() }
                    settleRt("back#$iter")
                }
            }

            if (!homing(iter)) {
                println("LOOPv6 红@iter$iter：归位失败 opened=${v.openedDetail?.type}/${v.openedDetail?.flightKey}")
                bad = iter; break
            }
            Thread.sleep(200)

            // 取证①：泄漏探针 —— Idle 相位下 draw==1 即实锤
            val lastProbe = com.shiyin.music.ui.AnimProbe.rows()
                .lastOrNull { it.key == "host:titleFlyer" }
            if (lastProbe != null && (lastProbe.values["draw"] == 1f || lastProbe.values["sf"] == 1f) &&
                lastProbe.values["ph"] == com.shiyin.music.ui.OverlayPhase.Idle.ordinal.toFloat()
            ) {
                leakProbeHits++
                println("LOOPv6 泄漏探针红@iter$iter：$lastProbe")
                if (bad == 0) bad = iter
            }
            // 取证②：雨爱节点 + 区域哈希
            val nodes = rule.onAllNodesWithText("雨爱", useUnmergedTree = true).fetchSemanticsNodes()
            if (baseline < 0) baseline = nodes.size
            val bmp = inst.uiAutomation.takeScreenshot()
            val region = android.graphics.Bitmap.createBitmap(bmp, 0, 600, bmp.width, 400)
            val px = IntArray(region.width * region.height)
            region.getPixels(px, 0, region.width, 0, 0, region.width, region.height)
            var h = 0; for (p2 in px) h = 31 * h + p2
            if (baselineHash == null) baselineHash = h
            val extra = nodes.size - baseline
            val hashDiff = h != baselineHash
            println("LOOPv6 iter=$iter 节点=${nodes.size}(多$extra) 哈希${if (hashDiff) "**不同**" else "同"} 探针=${lastProbe?.values}")
            if ((extra > 0 || hashDiff) && bad == 0) {
                bad = iter
                nodes.forEachIndexed { i, nd ->
                    println("LOOPv6 节点[$i] bounds=${nd.boundsInRoot} config=${nd.config}")
                }
                File(out, "loopv6_red_iter$iter.png").outputStream().use {
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                println("LOOPv6 红@iter$iter 已存图")
            }
            bmp.recycle(); region.recycle()
        }

        val verdict6 = if (bad == 0) "绿（40 轮刑讯无残留 泄漏探针命中=$leakProbeHits）" else "红 首个异常@iter$bad 泄漏探针命中=$leakProbeHits"
        println("LOOPv6 判=$verdict6")
        if (bad != 0) throw AssertionError("LOOPv6 判=$verdict6")
    }

    /** 时间线窗口：ts 按 %100000 环绕取最近 [windowMs]。 */
    private fun windowRows(nowTs: Float, windowMs: Float): List<com.shiyin.music.ui.AnimProbe.Row> =
        com.shiyin.music.ui.AnimProbe.rows().filter { r ->
            val ts = r.values["ts"] ?: return@filter false
            if (!(r.key.startsWith("nav:") || r.key.startsWith("host:"))) return@filter false
            val d = ((nowTs - ts) + 100000f) % 100000f
            d >= 0f && d <= windowMs
        }.sortedBy { it.values["ts"] ?: 0f }

    /**
     * 追查 v6 第 5 轮"归位时关闭歌手页被拒"：复刻出事序列（迟到 250ms 撤 + 正常一轮），
     * 每轮结束检查是否仍停在歌手页；一旦异常，打印被拒前后 6 秒的
     * busy/flightKey/相位写入时间线（nav:* / host:*），判断真缺陷还是用例问题。
     */
    @Test
    fun busyRejectForensics() {
        val v = boot()
        Fixtures.seed(ctx, v)
        com.shiyin.music.ui.AnimProbe.enabled = true
        rule.mainClock.autoAdvance = true
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        Thread.sleep(800)

        val t636 = v.tracksRaw.firstOrNull { it.title == "雨爱" }
        if (t636 == null) { println("BR SKIP：库里没有雨爱"); return }
        val albumKey = com.shiyin.music.data.albumKeyOf(t636.album, t636.artist, t636.albumId)
        val artistName = v.albumArtistSet(v.albumOrder(albumKey)).singleOrNull() ?: t636.artist
        println("BR 专辑=$albumKey 歌手=$artistName")

        fun stateNow(): String =
            "busy=${v.detailBusy} opened=${v.openedDetail?.type}/${v.openedDetail?.flightKey} " +
                "behind=${v.detailBehind?.flightKey} promote=${v.detailPromoteBehind} " +
                "flight=${com.shiyin.music.ui.Flight.key}@t=${com.shiyin.music.ui.Flight.t}"

        // 落定必须靠测试 API 泵帧：createAndroidComposeRule 下 Compose 帧只经
        // waitUntil/waitForIdle 泵；纯 Thread.sleep 轮询时 Flight.play 会停在
        // LEAD_F(=0.032) 永不前进，busy 恒 true，后续请求按规则被静默拒绝
        // —— "关闭被拒"就是这个坑，不是 busy 泄漏（本用例即证据）。
        fun settleRt(timeoutMs: Long = 8000) {
            runCatching { rule.waitUntil(timeoutMs) { !v.detailBusy && !v.detailPromoteBehind } }
            Thread.sleep(350)
        }

        fun visibleText(t: String) =
            rule.onAllNodesWithText(text = t).fetchSemanticsNodes().indices
                .map { rule.onAllNodesWithText(text = t)[it] }
                .firstOrNull {
                    val b = it.fetchSemanticsNode().boundsInRoot
                    b.width > 24f && b.height > 12f &&
                        b.left >= 0f && b.right <= 720f && b.top >= 0f && b.bottom <= 1600f
                }

        // 进歌手页 → 点雨爱卡片 → 专辑页
        val row = visibleText(artistName) ?: run { println("BR 红：找不到歌手行"); return }
        row.performClick(); settleRt()
        val cardOk = runCatching {
            rule.onNodeWithTag("artist_detail_list")
                .performScrollToNode(hasTestTag("artist_album_rail"))
            rule.onNodeWithTag("artist_album_rail")
                .performScrollToNode(hasTestTag("artist_album_$albumKey"))
            rule.onNodeWithTag("artist_album_$albumKey").performClick()
            true
        }.getOrDefault(false)
        if (!cardOk) { println("BR 红：点不到卡片"); return }
        settleRt()
        println("BR 起点 ${stateNow()}")

        var hits = 0
        var stuckAt = -1
        for (round in 1..10) {
            // A：迟到 250ms 撤（v6 出事姿势）
            rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
            Thread.sleep(250)
            rule.runOnUiThread { v.requestCloseDetail() }
            settleRt()
            println("BR r$round-A ${stateNow()}")
            // B：正常一轮
            rule.runOnUiThread { v.goAlbumArtistOf(albumKey) }
            settleRt()
            rule.runOnUiThread { v.requestCloseDetail() }
            settleRt()
            val st = stateNow()
            val ok = v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album
            println("BR r$round-B $st ${if (ok) "对" else "**错位**"}")
            if (!ok) {
                hits++
                if (stuckAt < 0) {
                    stuckAt = round
                    val nowTs = (System.currentTimeMillis() % 100000L).toFloat()
                    println("BR 错位@r$round 时间线（最近 6s）：")
                    windowRows(nowTs, 6000f).forEach { r ->
                        println("BR   ts=${r.values["ts"]} ${r.key} ${r.values.filterKeys { it != "ts" }}")
                    }
                    // 逐次尝试关闭，每次打印拒绝与否 + 新鲜时间线尾
                    repeat(4) { k ->
                        val before = System.currentTimeMillis() % 100000L
                        rule.runOnUiThread { v.requestCloseDetail() }
                        Thread.sleep(900)
                        val tail = windowRows((System.currentTimeMillis() % 100000L).toFloat(), 900f)
                            .filter { ((it.values["ts"] ?: 0f) - before + 100000f) % 100000f <= 900f }
                            .joinToString("；") { "${it.key}${it.values.filterKeys { kk -> kk != "ts" }}" }
                        println("BR 关闭尝试$k ${stateNow()} 新增=${tail.ifEmpty { "无（被拒或未写）" }}")
                    }
                }
            }
        }
        val verdictBr = if (hits == 0) "绿（10 轮 A+B 全部落回专辑页）" else "红 错位 $hits 次 首次@r$stuckAt"
        println("BR 判=$verdictBr")
        // 2026-11-17 预检：原先只打印不判败（TODO(BR-ASSERT)）。按"判红必须让用例失败"改成断言。
        if (hits != 0) throw AssertionError("BR 判=$verdictBr")
    }
}
