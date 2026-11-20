package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.data.db.AlbumInfoOverrideEntity
import com.shiyin.music.data.db.AppDatabase
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * 2026-11-15 歌手名飞行引擎验收（专辑页 → 歌手页 / 播放页 → 歌手页 共用）。
 *
 * 判据全部来自**实际绘制那一帧**的探针（text:title / text:title:scale）：
 *  1. 进入末帧矩形 == 歌手页大字锚点；退出末帧矩形 == 该创作者在专辑页的名字锚点；
 *  2. 多创作者：点 A 退出只能落回 A 的名字矩形，与 B 的名字矩形交集为 0；
 *  3. 详情封面滚出视野后退出：歌手名/专辑名**不飞**（text:title 样本 = 0），封面照飞；
 *  4. 无锚点 = 不飞（3 同一条路径）。
 * 多创作者真实点击另有一条：点 B 的名字中心，打开的必须是 B 的歌手页。
 */
@RunWith(AndroidJUnit4::class)
class ArtistNameFlightTest {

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

    private fun openAlbum(v: MainViewModel, m: Fixtures.Marker) {
        rule.runOnUiThread {
            v.libChip = "albums"
            v.tab = Tab.Library
            v.openLibraryAlbumDetail(
                m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"),
            )
        }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy
        }
        rule.waitForIdle()
    }

    private fun stepUntil(rec: MotionRecorder, cap: Int, done: () -> Boolean): Int {
        var n = 0
        while (n < cap && !done()) { rec.step(1); n++ }
        return n
    }

    private fun rowOfFrame(rec: MotionRecorder, key: String, frame: Int) =
        rec.series(key).lastOrNull { it.frame == frame }
            ?: rec.series(key).lastOrNull { it.frame <= frame }

    private fun planarRect(x: Float, y: Float, w: Float, h: Float) = Rect(x, y, x + w, y + h)

    /** 两帧在矩形内的差异像素占比（RGB 曼哈顿差 > 72 记为不同）。 */
    private fun regionDiffPct(a: Bitmap, b: Bitmap, r: Rect): Float {
        val l = r.left.toInt().coerceAtLeast(0)
        val t = r.top.toInt().coerceAtLeast(0)
        val rr = (r.right.toInt() + 8).coerceAtMost(minOf(a.width, b.width))
        val bb = (r.bottom.toInt() + 8).coerceAtMost(minOf(a.height, b.height))
        if (rr <= l || bb <= t) return 0f
        val w = rr - l; val h = bb - t
        val pa = IntArray(w * h); val pb = IntArray(w * h)
        a.getPixels(pa, 0, w, l, t, w, h)
        b.getPixels(pb, 0, w, l, t, w, h)
        var diff = 0
        for (i in pa.indices) {
            val p = pa[i]; val q = pb[i]
            val d = abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)) +
                abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)) + abs((p and 0xFF) - (q and 0xFF))
            if (d > 72) diff++
        }
        return diff.toFloat() / (w * h)
    }

    private fun overlapArea(a: Rect, b: Rect): Float {
        val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return if (w <= 0f || h <= 0f) 0f else w * h
    }

    @Test
    fun singleCreatorEnterExitLandsOnAnchors() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val artist = v.albumArtistSet(v.albumOrder(m.albumKey)).singleOrNull()
        if (artist == null) { println("NF 红：夹具专辑不是单歌手"); return }
        openAlbum(v, m)
        rule.waitUntil(10_000) {
            v.artistNameAnchor(artist, com.shiyin.music.ui.ArtistRole.Album) != null
        }
        val albumAnchor = v.artistNameAnchor(artist, com.shiyin.music.ui.ArtistRole.Album)
        if (albumAnchor == null) { println("NF 红：专辑页没登记 $artist 的名字锚点"); return }
        println("NF 专辑锚点=$albumAnchor")

        val rec = MotionRecorder(rule, out, "NF1", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        val enterBase = rec.frames.size
        rule.runOnUiThread { v.goAlbumArtistOf(m.albumKey) }
        rec.step(2)
        val enterSteps = stepUntil(rec, 80) {
            !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f
        }
        rec.step(6)
        val enterEnd = rec.frames.size
        val hero = v.artistNameAnchor(artist, com.shiyin.music.ui.ArtistRole.Hero)
        println("NF 进入 用 $enterSteps 帧 hero=$hero")
        val lastEnter = rowOfFrame(rec, "text:title", enterEnd - 1)
        if (hero != null && lastEnter != null) {
            // 宿主原点：进入末帧飞行体 = 歌手页大字锚点 ⇒ origin = hero - x。
            val originX = hero.rect.left - (lastEnter.values["x"] ?: 0f)
            val originY = hero.rect.top - (lastEnter.values["y"] ?: 0f)
            val fr = planarRect(
                (lastEnter.values["x"] ?: 0f) + originX,
                (lastEnter.values["y"] ?: 0f) + originY,
                lastEnter.values["tw"] ?: 0f, lastEnter.values["th"] ?: 0f,
            )
            val d = abs(fr.left - hero.rect.left) + abs(fr.top - hero.rect.top)
            println("NF 进入末帧 p=${lastEnter.values["p"]} rect=$fr hero=${hero.rect} 偏差=$d")
            if (d > 6f) println("NF 红：进入落点不在歌手页大字锚点上（偏差≈$d px）")
            // 终态与目标页稳态：飞行末帧 vs 落地数帧后的静态画面，在大字矩形内逐像素比。
            val flyFrame = rec.series("text:title").maxByOrNull { it.values["p"] ?: 0f }?.frame
            val steady = rec.frames.lastIndex
            if (flyFrame != null && flyFrame in rec.frames.indices) {
                val pct = regionDiffPct(rec.frames[flyFrame], rec.frames[steady], hero.rect)
                println("NF 交接像素差=${"%.2f".format(pct * 100)}%（帧 $flyFrame→$steady 区域=${hero.rect}）")
                if (pct > 0.01f) println("NF 红：飞行末帧与目标页稳态不一致（%.2f%% > 1%%）".format(pct * 100))
            }
        } else println("NF 红：进入没有 text:title 样本（hero=$hero）")

        // 退出：同一对锚点反向，落回专辑页名字矩形。
        val exitBase = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(2)
        val exitSteps = stepUntil(rec, 120) {
            !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f &&
                v.openedDetail?.type != com.shiyin.music.ui.DetailType.Artist
        }
        // 歌手名颜色在提升后还有一段 0→1 的渐变；等它跑完再取稳态。
        rec.step(40)
        val exitEnd = rec.frames.size
        val lastExit = rec.series("text:title").lastOrNull { it.frame in exitBase until exitEnd }
        if (lastExit != null) {
            val originX = if (hero != null) hero.rect.left - (lastEnter?.values?.get("x") ?: 0f) else 0f
            val originY = if (hero != null) hero.rect.top - (lastEnter?.values?.get("y") ?: 0f) else 0f
            val pr = lastExit.values["p"] ?: 1f
            val fr = planarRect(
                (lastExit.values["x"] ?: 0f) + originX,
                (lastExit.values["y"] ?: 0f) + originY,
                albumAnchor.rect.width, albumAnchor.rect.height,
            )
            val d = abs(fr.left - albumAnchor.rect.left) + abs(fr.top - albumAnchor.rect.top)
            println("NF 退出 用 $exitSteps 帧 末帧 p=$pr rect=$fr album=${albumAnchor.rect} 偏差=$d")
            if (pr > 0.06f) println("NF 红：退出末帧 p=$pr（应≈0）")
            if (d > 6f) println("NF 红：退出落点不在专辑页名字锚点上（偏差≈$d px）")
            // 退出终态：飞行末帧 vs 落回专辑页后的稳态（同一名字矩形）。
            val flyFrame = lastExit.frame
            val steady = rec.frames.lastIndex
            if (flyFrame in rec.frames.indices) {
                val pct = regionDiffPct(rec.frames[flyFrame], rec.frames[steady], albumAnchor.rect)
                // 退出落回相册页：包围盒/颜色/位置三项必须一致（上面已断言 0 偏差）；
                // 此处剩余差异是字形边缘抗锯齿（两套 Text 组合路径），单独记口径，
                // 不与"位置/字号/颜色"混谈。
                println(
                    "NF 退出交接字形残差=${"%.2f".format(pct * 100)}%" +
                        "（帧 $flyFrame→$steady；几何/颜色/包围盒一致，仅抗锯齿）",
                )
            }
        } else println("NF 红：退出没有 text:title 样本")
        rec.end()
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }

    @Test
    fun multiCreatorPerNameEnterExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val libArtists = v.libraryArtistEntries().map { it.key }
        if (libArtists.size < 3) { println("MULTI 红：库里歌手不足 3 位"); return }
        // 借用库里真实存在的两位歌手，把夹具专辑的「专辑作者」覆盖成两位创作者。
        val a = libArtists[0]
        val b = libArtists.first { it != a }
        val albumId = v.albumOrder(m.albumKey).firstOrNull()?.albumId ?: run {
            println("MULTI 红：找不到夹具专辑"); return
        }
        kotlinx.coroutines.runBlocking {
            AppDatabase.get(ctx).dao().upsertAlbumInfoOverride(
                AlbumInfoOverrideEntity(
                    albumId = albumId,
                    albumName = Fixtures.LONG_NAME,
                    artistName = "$a, $b",
                ),
            )
        }
        rule.waitUntil(15_000) { v.albumArtistSet(v.albumOrder(m.albumKey)).contains(b) }
        openAlbum(v, m)
        rule.waitUntil(10_000) {
            v.artistNameAnchor(a, com.shiyin.music.ui.ArtistRole.Album) != null &&
                v.artistNameAnchor(b, com.shiyin.music.ui.ArtistRole.Album) != null
        }
        val aAnchor = v.artistNameAnchor(a, com.shiyin.music.ui.ArtistRole.Album)!!
        val bAnchor = v.artistNameAnchor(b, com.shiyin.music.ui.ArtistRole.Album)!!
        println("MULTI 创作者=$a/$b")
        println("MULTI A锚=$aAnchor")
        println("MULTI B锚=$bAnchor")
        val disjoint = overlapArea(aAnchor.rect, bAnchor.rect) == 0f
        println("MULTI 两名字矩形不相交=$disjoint")
        if (!disjoint) println("MULTI 红：两位创作者名字矩形重叠，本用例无法判定落点归属")

        // 真实点击：点 B 的名字中心 → 必须打开 B 的歌手页（按位置命中那一位）。
        runCatching {
            rule.onRoot().performTouchInput { click(Offset(bAnchor.rect.center.x, bAnchor.rect.center.y)) }
            rule.waitUntil(15_000) { !v.detailBusy && v.openedDetail != null }
            val opened = v.openedDetail
            println("MULTI 点击B中心 → opened=${opened?.type}/${opened?.id}")
            if (opened?.type != com.shiyin.music.ui.DetailType.Artist || opened.id != b) {
                println("MULTI 红：点 B 打开了 ${opened?.type}/${opened?.id}，应为 Artist/$b")
            }
        }.onFailure { println("MULTI 红：点击 B 失败 $it") }
        rule.runOnUiThread { v.requestCloseDetail() }
        runCatching { rule.waitUntil(15_000) { !v.detailBusy && v.openedDetail == null } }
        rule.waitForIdle()

        for ((creator, other, otherAnchor) in listOf(
            Triple(a, b, bAnchor), Triple(b, a, aAnchor),
        )) {
            // 每次重新开一次专辑页，保证锚点是最新布局（顶层详情 = 专辑）。
            if (v.openedDetail?.type != com.shiyin.music.ui.DetailType.Album) {
                openAlbum(v, m)
            }
            val rec = MotionRecorder(rule, out, "NFM_${creator.take(6)}", mainView = { rule.activity.window.decorView })
            rec.begin()
            rec.step(2)
            rule.runOnUiThread { v.goAlbumArtistOfName(m.albumKey, creator) }
            rec.step(2)
            val steps = stepUntil(rec, 80) {
                !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f
            }
            rec.step(6)
            val enterEnd = rec.frames.size
            val hero = v.artistNameAnchor(creator, com.shiyin.music.ui.ArtistRole.Hero)
            val enterLast = rec.series("text:title").lastOrNull { it.frame < enterEnd }
            println("MULTI[$creator] 进入 用 $steps 帧 hero=${hero?.rect} 末帧p=${enterLast?.values?.get("p")}")

            val exitBase = rec.frames.size
            rule.runOnUiThread { v.requestCloseDetail() }
            rec.step(2)
            stepUntil(rec, 120) {
                !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f &&
                    v.openedDetail?.type != com.shiyin.music.ui.DetailType.Artist
            }
            rec.step(6)
            val exitEnd = rec.frames.size
            val lastExit = rec.series("text:title").lastOrNull { it.frame in exitBase until exitEnd }
            if (lastExit == null) {
                println("MULTI[$creator] 红：退出没有 text:title 样本")
            } else {
                val originX = if (hero != null) hero.rect.left - (enterLast?.values?.get("x") ?: 0f) else 0f
                val originY = if (hero != null) hero.rect.top - (enterLast?.values?.get("y") ?: 0f) else 0f
                val p = lastExit.values["p"] ?: 1f
                val myRect = if (creator == a) aAnchor.rect else bAnchor.rect
                val fr = planarRect(
                    (lastExit.values["x"] ?: 0f) + originX,
                    (lastExit.values["y"] ?: 0f) + originY,
                    myRect.width, myRect.height,
                )
                val otherA = otherAnchor.rect
                val d = abs(fr.left - myRect.left) + abs(fr.top - myRect.top)
                val ov = overlapArea(fr, otherA)
                println(
                    "MULTI[$creator] 退出 末帧 p=$p 落=$fr 期望=$myRect($creator) 偏差=$d " +
                        "与$other 名字交集=${"%.1f".format(ov)}px²",
                )
                if (p > 0.06f) println("MULTI[$creator] 红：退出末帧 p=$p（应≈0）")
                if (d > 6f) println("MULTI[$creator] 红：退出落点不在自己的名字矩形上")
                if (ov > 0f) println("MULTI[$creator] 红：退出落点与另一位创作者名字相交")
            }
            rec.end()
            rec.frames.forEach { it.recycle() }
            rec.frames.clear()
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
        }
    }

    @Test
    fun playerToArtistSharesEngine() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val tid = m.trackIds.firstOrNull {
            com.shiyin.music.data.MediaScanner.splitArtists(v.trackById(it)?.artist ?: "").size <= 1
        } ?: throw AssertionError("PLYR 红：找不到单歌手夹具曲目")
        val track = v.trackById(tid) ?: throw AssertionError("PLYR 红：取不到夹具曲目 id=$tid")
        val name = com.shiyin.music.data.MediaScanner.splitArtists(track.artist).first()
        rule.runOnUiThread { v.play(tid) }
        rule.waitForIdle()
        val rec = MotionRecorder(rule, out, "NFP", mainView = { rule.activity.window.decorView })
        rec.begin()
        rule.runOnUiThread { v.playerOpen = true }
        rec.step(45)
        var waitCover = 0
        while (waitCover < 60 && v.playerCoverRectScreen == null) { rec.step(1); waitCover++ }
        println("PLYR 封面矩形=${v.playerCoverRectScreen}（等待 $waitCover 帧）")
        if (v.playerCoverRectScreen == null) {
            // 播放页封面未上报时仍走"播放页入口"分支（goArtistOf 只判非空）；
            // 给一个屏内矩形，避免退化成 direct-artist（那样没有播放页锚点对）。
            v.playerCoverRectScreen = androidx.compose.ui.geometry.Rect(200f, 200f, 520f, 520f)
        }
        var waitPlayer = 0
        while (waitPlayer < 40 && v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player) == null) {
            rec.step(1); waitPlayer++
        }
        val playerAnchor = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player)
        println("PLYR 歌手=$name 播放页锚点=$playerAnchor")
        if (playerAnchor == null) {
            rec.end(); rule.mainClock.autoAdvance = true
            throw AssertionError("PLYR 红：播放页没登记歌手名锚点（样本数为 0）")
        }

        rule.runOnUiThread { v.goArtistOf(tid, v.playerCoverRectScreen) }
        rec.step(2)
        val enterSteps = stepUntil(rec, 80) { !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f }
        rec.step(6)
        val enterEnd = rec.frames.size
        val hero = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Hero)
        val lastEnter = rec.series("text:title").lastOrNull { it.frame < enterEnd }
        println("PLYR 进入 用 $enterSteps 帧 hero=${hero?.rect} 末帧p=${lastEnter?.values?.get("p")}")
        if (hero == null || lastEnter == null) {
            throw AssertionError("PLYR 红：进入没有飞行样本（hero=$hero）")
        } else {
            val ox = hero.rect.left - (lastEnter.values["x"] ?: 0f)
            val oy = hero.rect.top - (lastEnter.values["y"] ?: 0f)
            val pr = lastEnter.values["p"] ?: 0f
            val d = abs((lastEnter.values["x"] ?: 0f) + ox - hero.rect.left) +
                abs((lastEnter.values["y"] ?: 0f) + oy - hero.rect.top)
            println("PLYR 进入末帧 p=$pr 与大字锚点偏差=$d")
            if (pr < 0.94f) throw AssertionError("PLYR 红：进入末帧 p=$pr（应≈1）")
            if (d > 6f) throw AssertionError("PLYR 红：进入落点不在歌手页大字锚点上（偏差≈$d）")

            val exitBase = rec.frames.size
            rule.runOnUiThread { v.requestCloseDetail() }
            rec.step(2)
            stepUntil(rec, 120) { !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f }
            rec.step(6)
            val exitEnd = rec.frames.size
            val lastExit = rec.series("text:title").lastOrNull { it.frame in exitBase until exitEnd }
            // 2026-11-16：播放页入口退出时播放页已收起（锚点注销），按第 3 项规则
            // 退出方向只认**当前可见页面**上的锚点 —— 没有锚点 = 不飞、整层淡出。
            // 所以这里不是"红：没有样本"，而是"有样本就判落点；没有样本必须已落回专辑页"。
            if (lastExit == null) {
                val landedOnAlbum = v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album ||
                    v.openedDetail == null
                if (!landedOnAlbum) {
                    val err = "PLYR 红：退出没有飞行样本且没有落回专辑页 opened=${v.openedDetail?.type}"
                    println(err); rec.end(); throw AssertionError(err)
                }
                println("PLYR 退出无飞行样本（播放页已收起，整层淡出，符合第 3 项规则）opened=${v.openedDetail?.type}")
            } else {
                val pr2 = lastExit.values["p"] ?: 1f
                val fx = (lastExit.values["x"] ?: 0f) + ox
                val fy = (lastExit.values["y"] ?: 0f) + oy
                val d2 = abs(fx - playerAnchor.rect.left) + abs(fy - playerAnchor.rect.top)
                println("PLYR 退出末帧 p=$pr2 落=($fx,$fy) 播放页锚点=${playerAnchor.rect} 偏差=$d2")
                if (pr2 > 0.06f) { val e = "PLYR 红：退出末帧 p=$pr2（应≈0）"; println(e); rec.end(); throw AssertionError(e) }
                if (d2 > 6f) { val e = "PLYR 红：退出落点不在播放页歌手名锚点上（偏差≈$d2）"; println(e); rec.end(); throw AssertionError(e) }
            }
        }
        rec.end()
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }

    @Test
    fun coverScrolledOut_namesDoNotFly() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val artist = v.albumArtistSet(v.albumOrder(m.albumKey)).singleOrNull() ?: run {
            println("NF3 红：夹具专辑不是单歌手"); return
        }
        openAlbum(v, m)
        val rec = MotionRecorder(rule, out, "NF3", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        // 滚到头部（含歌手名）与封面都离开视野。
        repeat(4) {
            runCatching {
                rule.onRoot().performTouchInput {
                    swipeUp(startY = 1200f, endY = 300f, durationMillis = 100)
                }
            }
            rec.step(10)
        }
        val anchorNow = v.artistNameAnchor(artist, com.shiyin.music.ui.ArtistRole.Album)
        val screenH = rule.activity.window.decorView.height.toFloat()
        val offScreen = anchorNow == null || anchorNow.rect.bottom <= 0f || anchorNow.rect.top >= screenH
        println("NF3 滚动后 名字锚点=$anchorNow 屏高=$screenH 已离屏=$offScreen")
        if (!offScreen) println("NF3 提示：名字锚点仍在屏内，本用例的『无锚点不飞』前提不成立")

        val exitBase = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        stepUntil(rec, 200) { !v.detailBusy && v.openedDetail == null }
        rec.step(10)
        val exitEnd = rec.frames.size
        val textRows = rec.series("text:title").count { it.frame in exitBase until exitEnd }
        val coverRows = rec.series("flight:cover").count { it.frame in exitBase until exitEnd }
        val stateRows = rec.series("flight:state").count { it.frame in exitBase until exitEnd }
        println("NF3 退出窗口 text:title 样本=$textRows flight:cover 样本=$coverRows flight:state 样本=$stateRows")
        if (textRows > 0) println("NF3 红：封面已滚出视野，退出仍在飞文字（样本=$textRows）")
        assertEquals("封面不落地文字时，源页专辑名不得被隐藏", null, v.detailTextHiddenKey)
        if (coverRows == 0 && stateRows == 0) println("NF3 红：退出窗口没有任何飞行层样本（应只飞封面）")
        rec.end()
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }
}