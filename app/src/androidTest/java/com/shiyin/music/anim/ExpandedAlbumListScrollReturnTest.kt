package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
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
import com.shiyin.music.ui.DetailType
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * 2026-12-13 用户复报（第二条，与横向专辑栏同类）：
 *
 *   歌手页「展开全部」的纵向专辑列表，歌手作品多时滚到靠下的专辑再点开，
 *   返回后列表会**重建回顶部**——原来停在下面的那一眼丢了，于是退出专辑时封面
 *   没有落点、只能飞回"顶部重置位"（用户："打开下面的专辑再返回就默认在顶了，
 *   导致没有返回下面的动画，应该停在进入的地方"）。
 *
 * 判据（真断言，样本为 0 也判红）：
 *  1. 必须真的滚起来：目标专辑行在列表里，且首行已被滚出视野（否则测的是没滚的
 *     状态，等于没覆盖）。
 *  2. 从目标行打开专辑 → 返回后列表若回到顶部，目标行的屏幕 y 会显著偏离点击前那一帧
 *     （> [TOL_PX]）⇒ 红。判据只看这一行，避免把"上方其他行高度变化"误算进来。
 *
 * 夹具：往 MediaStore 写 [ALBUM_COUNT] 张**同歌手**、不同专辑名的单曲 MP3
 * （真实 ID3 字节，走原扫描路径，见 [ShelfFixture]）。歌手作品太少在多数真实库里
 * 就是"列表根本不用滚动"，此前的横向专辑栏用例也正是因此无法覆盖。用完即删。
 */
@RunWith(AndroidJUnit4::class)
class ExpandedAlbumListScrollReturnTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext

    companion object {
        const val ARTIST = ShelfFixture.ARTIST
        const val ALBUM_COUNT = 14
        const val TOL_PX = 8f
    }

    private fun boot(): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        rule.runOnUiThread { v.libSortAz = false }
        return v
    }

    @After
    fun cleanup() {
        ShelfFixture.delete(ctx)
    }

    private fun artistRow(name: String) =
        rule.onAllNodesWithText(name).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(name)[it] }
            .firstOrNull {
                val b = it.fetchSemanticsNode().boundsInRoot
                b.width > 24f && b.height > 12f && b.top >= 0f && b.bottom <= 1600f
            }

    private fun rowTopPx(tag: String): Float? =
        runCatching {
            rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top
        }.getOrNull()

    @Test
    fun expandedArtistAlbumListReturnsToScrolledPosition() {
        val v = boot()
        ShelfFixture.seed(ctx, ALBUM_COUNT)
        rule.runOnUiThread { v.rescanSilently() }
        rule.waitUntil(60_000) {
            v.tracksRaw.count { it.artist == ARTIST } >= ALBUM_COUNT
        }
        rule.runOnUiThread { v.libChip = "artists"; v.tab = Tab.Library }
        rule.waitForIdle()

        val row = artistRow(ARTIST)
        check(row != null) { "#(展开列表) 红：音乐库找不到歌手行 $ARTIST（样本=0）" }
        row!!.performClick()
        // 用户路径：音乐库 → 歌手 →（页内）展开全部。这条页内分支 `overlay == null`，
        // 不能靠"持续写快照"的 watcher 兜底——必须在**点击专辑那一刻**写快照。
        // 等页内歌手页真正起来（artistKey 置位）。
        rule.waitUntil(30_000) {
            (v.openedDetail?.type == DetailType.Artist || v.artistKey == ARTIST) && !v.detailBusy
        }
        rule.waitForIdle()

        // 打开「展开全部」。
        runCatching {
            rule.onNodeWithTag("artist_detail_list")
                .performScrollToNode(hasTestTag("artist_album_rail"))
        }
        runCatching {
            rule.onAllNodesWithText("展开全部").fetchSemanticsNodes()
            rule.onAllNodesWithText("展开全部")[0].performClick()
        }
        rule.waitUntil(15_000) {
            runCatching { rule.onNodeWithTag("artist_album_full_list").fetchSemanticsNode() }.isSuccess
        }

        // 选靠下的目标（名字最大的那张），滚到它并记录点击前那一帧的 y。
        val albums = v.albumsMap().filterValues { tracks ->
            tracks.first().artist == ARTIST
        }
        check(albums.size >= ALBUM_COUNT) {
            "#(展开列表) 红：夹具歌手名下专辑只有 ${albums.size} 张（应 ≥$ALBUM_COUNT，样本不足）"
        }
        val target = albums.entries.maxByOrNull { it.value.first().album }!!
        val targetTag = "artist_album_full_row_${target.key}"

        val scrolled = runCatching {
            rule.onNodeWithTag("artist_album_full_list")
                .performScrollToNode(hasTestTag(targetTag))
            true
        }.getOrDefault(false)
        check(scrolled) { "#(展开列表) 红：滚不到目标专辑行 $targetTag（样本=0）" }

        // 覆盖自检：必须真的滚动了——首张专辑那行不应还贴在列表顶部（否则测的是没滚的状态）。
        val firstTag = "artist_album_full_row_" +
            albums.entries.minByOrNull { it.value.first().album }!!.key
        val firstTop = rowTopPx(firstTag)
        val targetTopBefore = rowTopPx(targetTag)
        check(targetTopBefore != null) { "#(展开列表) 红：目标行取不到屏幕位置（样本=0）" }
        check(firstTop == null || firstTop < 0f) {
            "#(展开列表) 红：列表并未真正滚动（首行仍在屏内 top=$firstTop），该用例没覆盖到目标状态"
        }

        // 从列表行打开专辑。用户要求的正是这一步：**点开那一刻就要把专辑栏页的
        // 滚动位置写进快照**（与横向专辑栏点卡同一条做法），否则歌手页被提升/重建时
        // 读到的快照还是 0/0，列表在转场第一帧就跳回顶部。
        rule.onNodeWithTag(targetTag).performClick()
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        rule.waitForIdle()

        val snapshotAtOpen = v.artistUiState(ARTIST)
        check(snapshotAtOpen.albumListFirstIndex > 0 || snapshotAtOpen.albumListFirstOffset > 0) {
            "#(展开列表) 红：点开专辑时没有记住专辑栏页位置（快照 albumList=" +
                "${snapshotAtOpen.albumListFirstIndex}/${snapshotAtOpen.albumListFirstOffset}，" +
                "应为滚动后那一屏；重建后会跳回顶部）。"
        }

        // 返回歌手页（列表应恢复）。
        rule.runOnUiThread { v.requestCloseDetail() }
        rule.waitUntil(30_000) {
            (v.openedDetail?.type == DetailType.Artist || v.artistKey == ARTIST) && !v.detailBusy
        }
        rule.waitForIdle()

        val targetTopAfter = rowTopPx(targetTag)
        val listPresent = runCatching { rule.onNodeWithTag("artist_album_full_list").fetchSemanticsNode() }.isSuccess
        val saved = v.artistUiState(ARTIST)
        val evidence = "目标=${target.value.first().album} 点击前 y=$targetTopBefore 返回后 y=$targetTopAfter " +
            "首行前 y=$firstTop 列表在树=$listPresent albumListOpen=${v.artistAlbumListOpen} " +
            "快照(albumList=${saved.albumListFirstIndex}/${saved.albumListFirstOffset} rail=${saved.albumRailScrollPx})"
        println("EXPLIST $evidence")
        check(targetTopAfter != null) {
            "#(展开列表) 红：返回后目标专辑行不在列表里（列表被重建/滚动被重置）。$evidence"
        }
        check(abs(targetTopAfter!! - targetTopBefore!!) <= TOL_PX) {
            "#(展开列表) 红：返回后列表没回到进入时那一屏（目标行 y 偏移 %.0fpx > %.0fpx，重建回顶部）"
                .format(abs(targetTopAfter - targetTopBefore), TOL_PX, evidence)
        }
    }
}
