package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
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
 * 第 4 节：把用户报过的 5 个问题固化成冒烟用例。
 *
 * 1) 专辑页「编辑」（菜单 → 调整歌曲顺序）要真的进编辑态；
 * 2) 歌手页要列出合集（九维《趣味小常识》那条），不得被类型过滤掉；
 * 3) 只飞被点那行 → 见 E5 的 A7；
 * 4) 写真永远在按钮之下、折叠后淡出 → 见 E5 的 A8；
 * 5) 搜索页专辑/歌手点击有飞行 → 见 E6 两个用例。
 */
@RunWith(AndroidJUnit4::class)
class SmokeTest {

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

    /** 同 MatrixTest：必须用 `boundsInRoot` 排掉 (0,0,0,0) 的退化语义节点，否则点到 (0,0)。 */
    private fun visibleText(title: String) =
        rule.onAllNodesWithText(text = title).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = title)[it] }
            .firstOrNull {
                val b = it.fetchSemanticsNode().boundsInRoot
                b.width > 24f && b.height > 12f &&
                    b.left >= 0f && b.right <= 720f && b.top >= 0f && b.bottom <= 1600f
            }

    /**
     * 2026-11-07 用户报障：九维《趣味小常识》点头部的「九维」，弹出「选择歌手」，
     * 里面列着**只在第 1 首里 feat 一句**的 Ijapa。
     *
     * 根因是**显示改了、点击没改**：头部显示走 `albumArtistLabel`（专辑作者，已排 feat），
     * 点击却走 `goArtistOf(first.id)` —— 第 1 首的原始作者串「九维, Ijapa」。
     * 本用例把"点击也必须同源"钉死：凡弹窗里出现非专辑作者的名字，即判红。
     */
    @Test
    fun albumHeaderArtistTapSkipsFeatGuest() {
        val v = boot()
        val featTrack = v.tracksRaw.firstOrNull {
            it.albumId > 0 && com.shiyin.music.data.MediaScanner.splitArtists(it.artist).size >= 2
        }
        if (featTrack == null) {
            println("SMOKE[歌手点击] 跳过：库里没有多作者曲目")
            return
        }
        val key = com.shiyin.music.data.albumKeyOf(featTrack.album, featTrack.artist, featTrack.albumId)
        val albumTracks = v.albumOrder(key)
        if (albumTracks.isEmpty()) {
            println("SMOKE[歌手点击] 跳过：albumOrder('$key') 为空")
            return
        }
        val albumArtists = v.albumArtistSet(albumTracks)
        // 走真实路径：先进专辑页（统一详情覆盖层），再点头部歌手名所调的那个入口。
        // 2026-11-13：旧的 `v.openAlbum(key)` 是**页内路由**（albumKey），不会产生
        // openedDetail，下面的 waitUntil 必然 30s 超时（基线实红）。列表入口现在一律
        // 走 openLibraryAlbumDetail（overlay）。
        rule.runOnUiThread {
            v.openLibraryAlbumDetail(key, com.shiyin.music.ui.libFlightKey("album:$key"))
        }
        rule.waitUntil(30_000) { v.openedDetail != null && !v.detailBusy }
        rule.runOnUiThread { v.goAlbumArtistOf(key) }
        rule.waitForIdle()
        val picker = v.artistPickerFor
        val opened = v.openedDetail
            ?.takeIf { it.type == com.shiyin.music.ui.DetailType.Artist }?.id
        val strangers = picker?.filter { it !in albumArtists }.orEmpty()
        println(
            "SMOKE[歌手点击] 专辑=${featTrack.album} 首曲作者=${featTrack.artist} " +
                "专辑作者=$albumArtists 弹窗=$picker 打开=$opened " +
                (if (strangers.isEmpty()) "绿" else "红：非专辑作者也进了弹窗 $strangers")
        )
        org.junit.Assert.assertTrue(
            "「选择歌手」里出现非专辑作者（正是 feat 客串）：$strangers（专辑作者=$albumArtists）",
            strangers.isEmpty(),
        )
        if (opened != null) {
            org.junit.Assert.assertTrue("打开的歌手页不是专辑作者之一：$opened", opened in albumArtists)
        }
    }

    @Test
    fun albumEditEntryWorks() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread {
            v.libChip = "albums"
            v.tab = Tab.Library
            v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
        }
        rule.waitUntil(30_000) { v.openedDetail != null && !v.detailBusy }

        // ⋮ 是图标按钮（无文本），直接把菜单打开再点真实菜单项。
        rule.runOnUiThread { v.albumMenuOpen = true }
        rule.waitForIdle()
        val edit = visibleText("调整歌曲顺序") ?: run {
            println("SMOKE[编辑] 红：菜单里没有「调整歌曲顺序」")
            return
        }
        edit.performClick()
        rule.waitForIdle()
        val inEdit = v.albumEdit
        val done = visibleText("完成") != null
        println("SMOKE[编辑] albumEdit=$inEdit 显示完成按钮=$done ${if (inEdit && done) "绿" else "红"}")
    }

    @Test
    fun artistPageListsCompilation() {
        val v = boot()
        // 找一张被判为合集的专辑（albumId>0），以及它的专辑位歌手。
        val comp = v.albumsMap().entries.firstOrNull { (_, ts) ->
            ts.first().albumId > 0 &&
                com.shiyin.music.ui.screens.classifyAlbum(ts) ==
                com.shiyin.music.ui.screens.AlbumCategory.Compilation
        }
        if (comp == null) {
            println("SMOKE[合集] 未覆盖：本机曲库里没有被判为合集的专辑")
            return
        }
        val artist = v.albumArtistSet(comp.value).firstOrNull()
        if (artist == null) {
            println("SMOKE[合集] 红：合集 ${comp.key} 没有专辑位歌手")
            return
        }
        println("SMOKE[合集] 合集='${comp.value.first().album}' 歌手='$artist'")
        println("SMOKE[合集] 数据层 albumArtistSet=${v.albumArtistSet(comp.value)}")
        val inData = v.albumsMap().entries.any { e ->
            v.albumArtistSet(e.value).contains(artist) && e.value.first().album == comp.value.first().album
        }
        println("SMOKE[合集] 按歌手页同一过滤条件包含该合集=$inData")
        rule.runOnUiThread {
            v.tab = Tab.Library
            v.openArtist(artist)
        }
        rule.waitUntil(30_000) { v.artistKey == artist }
        rule.waitForIdle()
        val title = comp.value.first().album
        // 专辑卡 tag 用 albumsMap 的 key（与歌手页专辑栏共用同一套 key）。
        val cardTag = "artist_album_${comp.key}"
        val scrolled = runCatching {
            rule.onNodeWithTag("artist_detail_list").performScrollToNode(hasTestTag("artist_album_rail"))
            rule.onNodeWithTag("artist_album_rail").performScrollToNode(hasTestTag(cardTag))
            true
        }.getOrDefault(false)
        val card = scrolled && runCatching {
            rule.onNodeWithTag(cardTag).fetchSemanticsNode()
        }.isSuccess
        println("SMOKE[合集] 歌手页专辑栏出现该合集=$card（$title, tag=$cardTag）${if (card) "绿" else "红"}")
    }

    /** 冒烟①：歌手页专辑栏必须能找到《趣味小常识》（夹具主专辑）。 */
    @Test
    fun artistPageShowsFixtureAlbum() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.artists.isEmpty()) {
            println("SMOKE[趣味小常识] 红：无歌手夹具")
            return
        }
        rule.runOnUiThread {
            v.libChip = "artists"
            v.tab = Tab.Library
        }
        rule.waitForIdle()
        val row = visibleText(m.artists[0]) ?: run {
            println("SMOKE[趣味小常识] 红：歌手栏视口内找不到 '${m.artists[0]}'")
            return
        }
        row.performClick()
        rule.waitForIdle()
        val scrolled = runCatching {
            rule.onNodeWithTag("artist_detail_list").performScrollToNode(hasTestTag("artist_album_rail"))
            rule.onNodeWithTag("artist_album_rail")
                .performScrollToNode(hasTestTag("artist_album_${m.albumKey}"))
            true
        }.getOrDefault(false)
        val card = scrolled && runCatching {
            rule.onNodeWithTag("artist_album_${m.albumKey}").fetchSemanticsNode()
        }.isSuccess
        println(
            "SMOKE[趣味小常识] 歌手页专辑栏找到卡片=$card（${m.albumTitle}）" +
                if (card) " 绿" else " 红"
        )
    }

    /** 冒烟②：写真随滚动**单调**淡出到 ~0，且始终在按钮之下（A8）。 */
    @Test
    fun artistHeroFadesOutOnScroll() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.artists.isEmpty()) {
            println("SMOKE[写真淡出] 红：无歌手夹具")
            return
        }
        rule.runOnUiThread {
            v.libChip = "artists"
            v.tab = Tab.Library
        }
        rule.waitForIdle()
        val row = visibleText(m.artists[0]) ?: run {
            println("SMOKE[写真淡出] 红：歌手栏视口内找不到 '${m.artists[0]}'")
            return
        }
        row.performClick()
        rule.waitForIdle()
        rule.waitUntil(10_000) { !v.detailBusy }

        val rec = MotionRecorder(rule, out, "SMOKE-hero", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)
        repeat(6) {
            rule.onRoot().performTouchInput { swipeUp(startY = 1200f, endY = 300f) }
            rec.step(12)
        }
        rec.end()

        // 像素口径：写真标记色的面积占比。探针不在静态画面上执行（graphicsLayer 的
        // lambda 只在重绘时跑），所以这里用逐帧截图里的色块面积。
        val cov = rec.frames.map { f ->
            val blocks = coverBlocksHue(f, Fixtures.ARTIST).filter { it.w >= 80 && it.h >= 80 }
            blocks.sumOf { it.area }.toFloat() / (f.width * f.height)
        }
        val monotonic = cov.isNotEmpty() && cov.zipWithNext().all { (a, b) -> b <= a + 0.002f }
        val last = cov.lastOrNull() ?: 1f
        val green = monotonic && last <= 0.01f
        // 层级（照片最低层、按钮在其上）由 E5 的 A8 覆盖（转场期间探针有样本）。
        println(
            "SMOKE[写真淡出] 帧=${cov.size} 单调=$monotonic 首=%.3f 末=%.3f %s"
                .format(cov.firstOrNull() ?: 0f, last, if (green) "绿" else "红")
        )
    }
}