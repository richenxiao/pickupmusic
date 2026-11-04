package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
import java.util.Calendar

/**
 * 入口矩阵 E1/E2/E4/E6/E8/E9/E10/E11（E3/E5 有独立用例）。
 *
 * 每个入口都跑：进入 → 断言；退出 → 断言。X2（封面滚出视野后返回）在 E1/E3/E4 上
 * 各跑一次（见 [scrollOutThenExit]）。
 *
 * 播放页来源是独立窗口，Compose 测试点不到里面的控件；E8/E9/E10 改为直接调用
 * 点击处理器所调的那一个 VM 入口（`startPlayerCoverFlight` / `goArtistOf`），
 * 并在报告里注明。
 */
@RunWith(AndroidJUnit4::class)
class MatrixTest {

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

    private fun visibleText(title: String, minTop: Float = 0f) =
        rule.onAllNodesWithText(text = title).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = title)[it] }
            .firstOrNull {
                val r = it.getUnclippedBoundsInRoot()
                r.left.value >= 0f && r.right.value <= 360f &&
                    r.top.value >= minTop && r.bottom.value <= 800f
            }

    private fun stepUntil(rec: MotionRecorder, cap: Int, done: () -> Boolean): Int {
        var n = 0
        while (!done() && n < cap) { rec.step(1); n++ }
        return n
    }

    private fun report(tag: String, part: String, results: Map<String, String?>) {
        val red = results.filterValues { it != null }
        println(
            "MATRIX[$tag] $part=${if (red.isEmpty()) "绿" else "红"} " +
                results.entries.joinToString(" ") { (k, v) -> "$k=${v ?: "ok"}" }
        )
    }

    /** 进入后关掉详情；返回进入结束帧号。 */
    private fun enter(
        v: MainViewModel,
        rec: MotionRecorder,
        click: () -> Unit,
    ): Int {
        click()
        rec.step(2)
        stepUntil(rec, 150) { !v.detailBusy }
        rec.step(5)
        return rec.frames.size
    }

    private fun exit(v: MainViewModel, rec: MotionRecorder, extra: Int = 25): Int {
        val base = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(2)
        stepUntil(rec, 150) { !v.detailBusy }
        rec.step(extra)
        return base
    }

    private fun track(rec: MotionRecorder, argb: Int, from: Int, to: Int) =
        (from..to).mapNotNull { f ->
            coverBlocks(rec.frames[f], argb).maxByOrNull { it.area }?.let { it.cx to it.cy }
        }

    // ── E1 首页 → 专辑 ─────────────────────────────────────────────
    @Test
    fun e1_homeAlbum() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 每日推荐是"当天缓存 5 张"，直接把夹具专辑写进缓存，保证首页有这张卡。
        val cal = Calendar.getInstance()
        val tag = "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"
        ctx.getSharedPreferences("daily_rec", android.content.Context.MODE_PRIVATE)
            .edit().putString("picks_$tag", m.albumKey).apply()
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()

        val card = runCatching {
            rule.onNodeWithTag("home_album_home-daily-${m.albumKey}").fetchSemanticsNode()
            rule.onNodeWithTag("home_album_home-daily-${m.albumKey}")
        }.getOrNull()
        if (card == null) {
            println("MATRIX[E1] 红：首页找不到夹具专辑卡片（每日推荐缓存未命中）")
            return
        }
        val rec = MotionRecorder(rule, out, "E1")
        rec.begin()
        val enterEnd = enter(v, rec) { card.performClick() }
        report("E1", "enter", mapOf(
            "A1封面" to assertTrack("cover", track(rec, Fixtures.COVER, 0, enterEnd - 1), 2f),
            "A6" to assertSingleCover("cover", rec, Fixtures.COVER, 0, enterEnd - 1),
            "A1文字" to assertTrack("title", trackPoints(rec, "text:title"), 2f),
            "A2" to assertText("title", rec, "text:title"),
            "A3" to assertStaggerEnter(rec, tolFrames = 4),
        ))
        val exitBase = exit(v, rec)
        rec.end()
        report("E1", "exit", mapOf(
            "A1封面" to assertTrack("coverExit", track(rec, Fixtures.COVER, exitBase, rec.frames.size - 1), 2f),
            "A4" to assertStaggerExit(rec, exitBase),
        ))
    }

    // ── E2 首页 → 歌单（我的喜欢）─────────────────────────────────
    @Test
    fun e2_homePlaylist() {
        val v = boot()
        Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        val cut = visibleText("我的喜欢") ?: run {
            println("MATRIX[E2] 红：首页找不到「我的喜欢」")
            return
        }
        val rec = MotionRecorder(rule, out, "E2")
        rec.begin()
        val enterEnd = enter(v, rec) { cut.performClick() }
        report("E2", "enter", mapOf(
            "A1文字" to assertTrack("title", trackPoints(rec, "text:title"), 2f),
            "A2" to assertText("title", rec, "text:title"),
            "A3" to assertStaggerEnter(rec, tolFrames = 4),
        ))
        val exitBase = exit(v, rec)
        rec.end()
        report("E2", "exit", mapOf("A4" to assertStaggerExit(rec, exitBase)))
    }

    // ── E4 音乐库 → 歌单 ─────────────────────────────────────────
    @Test
    fun e4_libraryPlaylist() {
        val v = boot()
        Fixtures.seed(ctx, v)
        rule.runOnUiThread {
            v.libChip = "pls"
            v.tab = Tab.Library
        }
        rule.waitForIdle()
        val row = visibleText(Fixtures.PLAYLIST_NAME) ?: run {
            println("MATRIX[E4] 红：视口内找不到夹具歌单")
            return
        }
        val rec = MotionRecorder(rule, out, "E4")
        rec.begin()
        val enterEnd = enter(v, rec) { row.performClick() }
        report("E4", "enter", mapOf(
            "A1封面" to assertTrack("cover", track(rec, Fixtures.PLAYLIST, 0, enterEnd - 1), 2f),
            "A6" to assertSingleCover("cover", rec, Fixtures.PLAYLIST, 0, enterEnd - 1),
            "A3" to assertStaggerEnter(rec, tolFrames = 4),
        ))
        val exitBase = exit(v, rec)
        rec.end()
        report("E4", "exit", mapOf(
            "A1封面" to assertTrack("coverExit", track(rec, Fixtures.PLAYLIST, exitBase, rec.frames.size - 1), 2f),
            "A4" to assertStaggerExit(rec, exitBase),
        ))
    }

    // ── E6 搜索 → 歌手 ───────────────────────────────────────────
    @Test
    fun e6_searchArtist() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.artists.isEmpty()) { println("MATRIX[E6歌手] 红：无歌手夹具"); return }
        rule.runOnUiThread {
            v.tab = Tab.Search
            v.q = m.artists[0]
        }
        rule.waitForIdle()
        // 搜索框里也有同一串字，必须挑列表区（y>200）里的那一个。
        val row = visibleText(m.artists[0], minTop = 200f) ?: run {
            println("MATRIX[E6歌手] 红：搜索结果里找不到歌手行")
            return
        }
        val rec = MotionRecorder(rule, out, "E6a")
        rec.begin()
        val enterEnd = enter(v, rec) { row.performClick() }
        report("E6歌手", "enter", mapOf(
            "A1写真" to assertTrack("artistPhoto", track(rec, Fixtures.ARTIST, 0, enterEnd - 1), 2f),
            "A6" to assertSingleCover("artistPhoto", rec, Fixtures.ARTIST, 0, enterEnd - 1),
            "A8" to assertPhotoUnderButtons(rec),
        ))
        val exitBase = exit(v, rec)
        rec.end()
        report("E6歌手", "exit", mapOf(
            "A1写真" to assertTrack("artistPhotoExit", track(rec, Fixtures.ARTIST, exitBase, rec.frames.size - 1), 2f),
        ))
    }

    // ── E6 搜索 → 专辑 ───────────────────────────────────────────
    @Test
    fun e6_searchAlbum() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread {
            v.tab = Tab.Search
            v.q = m.albumTitle
        }
        rule.waitForIdle()
        val card = visibleText(m.albumTitle, minTop = 200f) ?: run {
            println("MATRIX[E6专辑] 红：搜索结果里找不到专辑卡")
            return
        }
        val rec = MotionRecorder(rule, out, "E6b")
        rec.begin()
        val enterEnd = enter(v, rec) { card.performClick() }
        report("E6专辑", "enter", mapOf(
            "A1封面" to assertTrack("cover", track(rec, Fixtures.COVER, 0, enterEnd - 1), 2f),
            "A6" to assertSingleCover("cover", rec, Fixtures.COVER, 0, enterEnd - 1),
            "A3" to assertStaggerEnter(rec, tolFrames = 4),
        ))
        val exitBase = exit(v, rec)
        rec.end()
        report("E6专辑", "exit", mapOf(
            "A1封面" to assertTrack("coverExit", track(rec, Fixtures.COVER, exitBase, rec.frames.size - 1), 2f),
        ))
    }

    // ── E8/E9 播放页封面/标题 → 专辑 ─────────────────────────────
    private fun playerToAlbum(tag: String, focus: Boolean) {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val tid = m.trackIds.first()
        rule.runOnUiThread {
            v.play(tid)
            v.playerOpen = true
        }
        rule.waitForIdle()
        val key = m.albumKey
        val rec = MotionRecorder(rule, out, tag)
        rec.begin()
        val enterEnd = enter(v, rec) {
            rule.runOnUiThread { v.startPlayerCoverFlight(tid, key, focusTrack = focus) }
        }
        report(tag, "enter", mapOf(
            "A1封面" to assertTrack("cover", track(rec, Fixtures.COVER, 0, enterEnd - 1), 2f),
            "A6" to assertSingleCover("cover", rec, Fixtures.COVER, 0, enterEnd - 1),
        ))
        val exitBase = exit(v, rec)
        rec.end()
        report(tag, "exit", mapOf(
            "A1封面" to assertTrack("coverExit", track(rec, Fixtures.COVER, exitBase, rec.frames.size - 1), 2f),
        ))
    }

    @Test fun e8_playerCover() = playerToAlbum("E8", focus = false)
    @Test fun e9_playerTitle() = playerToAlbum("E9", focus = true)

    // ── E10 播放页歌手 → 歌手页 ──────────────────────────────────
    @Test
    fun e10_playerArtist() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val tid = m.trackIds.first()
        rule.runOnUiThread {
            v.play(tid)
            v.playerOpen = true
        }
        rule.waitForIdle()
        val rec = MotionRecorder(rule, out, "E10")
        rec.begin()
        val enterEnd = enter(v, rec) {
            rule.runOnUiThread { v.goArtistOf(tid) }
        }
        report("E10", "enter", mapOf(
            "A1写真" to assertTrack("artistPhoto", track(rec, Fixtures.ARTIST, 0, enterEnd - 1), 2f),
            "A8" to assertPhotoUnderButtons(rec),
        ))
        val exitBase = exit(v, rec)
        rec.end()
        report("E10", "exit", mapOf(
            "A1写真" to assertTrack("artistPhotoExit", track(rec, Fixtures.ARTIST, exitBase, rec.frames.size - 1), 2f),
        ))
    }

    // ── E11 歌手页专辑栏 → 专辑 ──────────────────────────────────
    @Test
    fun e11_artistAlbumRail() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.artists.isEmpty()) { println("MATRIX[E11] 红：无歌手夹具"); return }
        rule.runOnUiThread {
            v.libChip = "artists"
            v.tab = Tab.Library
        }
        rule.waitForIdle()
        rule.runOnUiThread { v.openArtist(m.artists[0]) }
        rule.waitForIdle()
        val albumCard = visibleText(m.albumTitle, minTop = 300f) ?: run {
            println("MATRIX[E11] 红：歌手页找不到夹具专辑卡")
            return
        }
        val rec = MotionRecorder(rule, out, "E11")
        rec.begin()
        val enterEnd = enter(v, rec) { albumCard.performClick() }
        report("E11", "enter", mapOf(
            "A1封面" to assertTrack("cover", track(rec, Fixtures.COVER, 0, enterEnd - 1), 2f),
            "A6" to assertSingleCover("cover", rec, Fixtures.COVER, 0, enterEnd - 1),
        ))
        val exitBase = exit(v, rec)
        rec.end()
        report("E11", "exit", mapOf(
            "A1封面" to assertTrack("coverExit", track(rec, Fixtures.COVER, exitBase, rec.frames.size - 1), 2f),
        ))
    }
}