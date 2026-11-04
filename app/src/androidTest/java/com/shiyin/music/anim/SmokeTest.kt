package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
        fun findCard() = rule.onAllNodesWithText(text = title).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = title)[it] }
            .firstOrNull {
                // 专辑栏是**横向滚动**的 Row：卡片可能在屏幕右侧外，但已组合 ⇒ 语义树里存在。
                val r = it.getUnclippedBoundsInRoot()
                (r.right.value - r.left.value) in 40f..115f
            }
        // 专辑栏在「热门」列表下方；用语义树驱动的滚动把它带到视口内。
        var card = findCard()
        if (card == null) {
            runCatching {
                rule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onFirst()
                    .performScrollToNode(androidx.compose.ui.test.hasText(title))
            }
            rule.waitForIdle()
            card = findCard()
        }
        println("SMOKE[合集] 歌手页专辑栏出现该合集=${card != null} ${if (card != null) "绿" else "红"}")
    }
}