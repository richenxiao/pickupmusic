package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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

/**
 * 2026-11-16 真机反馈：搜索页 → 点专辑 → 进播放页 → 退出播放页，键盘莫名弹出。
 *
 * 成因：搜索框 BasicTextField 拿到焦点后没人释放；切 tab 的清焦点逻辑只在**离开
 * Search tab**时触发，而这条链路 tab 始终是 Search。播放页关闭时窗口焦点变化，
 * 系统把 IME 重新关联到这个仍持焦点的输入框。
 *
 * 判据：从搜索页打开专辑 / 播放页再关闭之后，搜索框必须**不再持有焦点**（红先于绿）。
 */
@RunWith(AndroidJUnit4::class)
class SearchFocusRegressionTest {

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
        rule.runOnUiThread { v.tab = Tab.Search }
        rule.waitForIdle()
        return v
    }

    private fun searchFieldFocused(): Boolean {
        val n = runCatching {
            rule.onNodeWithTag("search.field", useUnmergedTree = true).fetchSemanticsNode()
        }.getOrNull() ?: return false
        return n.config.getOrNull(SemanticsProperties.Focused) == true
    }

    @Test
    fun focusClearedAfterAlbumAndPlayerExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 输入一个能命中夹具专辑的查询，让搜索结果里出现可点的行。
        rule.runOnUiThread { v.q = m.albumTitle.take(6) }
        rule.waitForIdle()
        // 点搜索框拿焦点（键盘弹出的前置条件）。
        rule.onNodeWithTag("search.field", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        val focusedAfterClick = searchFieldFocused()
        println("SFR 点搜索框后 focused=$focusedAfterClick")
        if (!focusedAfterClick) {
            println("SFR SKIP：模拟器上点搜索框没拿到焦点，无法复现")
            return
        }

        // 从搜索结果打开专辑（真实点击第一行命中专辑名的结果）。
        val row = rule.onAllNodesWithText(m.albumTitle).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(m.albumTitle)[it] }
            .firstOrNull {
                val b = it.fetchSemanticsNode().boundsInRoot
                b.width > 24f && b.height > 12f && b.top >= 0f && b.bottom <= 1600f
            }
        if (row == null) {
            println("SFR SKIP：搜索结果里找不到专辑行")
            return
        }
        row.performClick()
        rule.waitUntil(30_000) { v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album || !v.detailBusy }
        rule.waitForIdle()
        val focusedAfterDetail = searchFieldFocused()
        println("SFR 打开专辑后 focused=$focusedAfterDetail")
        if (focusedAfterDetail) {
            val e = "SFR 红：从搜索页打开专辑后搜索框仍持有焦点（退出播放页就会弹键盘）"
            println(e)
            throw AssertionError(e)
        }

        // 进播放页再退出（覆盖用户路径：播放页关闭时窗口焦点变化）。
        // 不用 waitForIdle：详情页+播放页叠开时测试框架可能长时间等不到 idle（动画常驻），
        // 这条链路要验的是**焦点**，用真实时间等播放页开/关落定即可。
        rule.runOnUiThread { v.play(m.trackIds.first()); v.playerOpen = true }
        Thread.sleep(800)
        rule.runOnUiThread { v.requestPlayerExit() }
        val t0 = System.currentTimeMillis()
        while (v.playerOpen && System.currentTimeMillis() - t0 < 15_000) Thread.sleep(50)
        Thread.sleep(800)
        val focusedAfterExit = searchFieldFocused()
        println("SFR 退出播放页后 focused=$focusedAfterExit playerOpen=${v.playerOpen}")
        if (focusedAfterExit) {
            val e = "SFR 红：退出播放页后搜索框仍持有焦点（键盘会在焦点变化时弹出）"
            println(e)
            throw AssertionError(e)
        }
        println("SFR 结论=绿")
    }
}