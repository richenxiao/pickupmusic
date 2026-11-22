package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 播放页编辑菜单：子页接入时根菜单要短暂保留并淡出，不能瞬间整块替换。 */
@RunWith(AndroidJUnit4::class)
class PlayerMenuTransitionTest {
    @get:Rule(order = 0)
    val permission = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)
    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun outgoingRootParticipatesInSubpageTransition() = checkMenu(injectInstant = false)

    @Test
    fun detectorRejectsInstantMenuSwitch() {
        val thrown = runCatching { checkMenu(injectInstant = true) }.exceptionOrNull()
        assertTrue("注入旧瞬切后检测器没有抓到缺失的旧页交接", thrown is AssertionError)
        println("PMT 自检红=${thrown?.message}")
    }

    private fun checkMenu(injectInstant: Boolean) {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val track = v.tracksRaw.first()
        rule.runOnUiThread { v.play(track.id); v.playerOpen = true; v.pMenuView = "root" }
        rule.mainClock.autoAdvance = false
        com.shiyin.music.ui.AnimProbe.enabled = true
        com.shiyin.music.ui.AnimProbe.injection =
            if (injectInstant) com.shiyin.music.ui.AnimProbe.INJ_MENU_INSTANT else 0
        repeat(45) { rule.mainClock.advanceTimeByFrame() }
        println("PMT 前 pMenu=${v.pMenuView} playerOpen=${v.playerOpen}")
        rule.runOnUiThread { v.pMenuView = "speed" }
        repeat(4) { rule.mainClock.advanceTimeByFrame() }
        println("PMT 后 pMenu=${v.pMenuView} playerOpen=${v.playerOpen} roots=${rule.onAllNodesWithText("睡眠定时", useUnmergedTree = true).fetchSemanticsNodes().size}")
        val oldCount = rule.onAllNodesWithText("睡眠定时", useUnmergedTree = true).fetchSemanticsNodes().size
        val newCount = rule.onAllNodesWithText("现代模式", useUnmergedTree = true).fetchSemanticsNodes().size
        println("PMT 交接早期帧 旧根菜单=$oldCount 播放速度节点=$newCount")
        assertTrue("进入子页后根菜单瞬间消失，没有前后页交接", oldCount > 0 && newCount > 1)
        repeat(25) { rule.mainClock.advanceTimeByFrame() }
        assertTrue("转场结束后旧根菜单仍留在语义树", rule.onAllNodesWithText("睡眠定时", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rule.runOnUiThread { v.pMenuView = "root" }
        repeat(4) { rule.mainClock.advanceTimeByFrame() }
        val backOld = rule.onAllNodesWithText("现代模式", useUnmergedTree = true).fetchSemanticsNodes().size
        val backNew = rule.onAllNodesWithText("睡眠定时", useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue("返回根菜单时旧子页瞬间消失，没有反向交接", backOld > 0 && backNew > 0)
        repeat(25) { rule.mainClock.advanceTimeByFrame() }
        assertTrue("返回结束后旧子页仍留在语义树", rule.onAllNodesWithText("现代模式", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        com.shiyin.music.ui.AnimProbe.injection = 0
        com.shiyin.music.ui.AnimProbe.enabled = false
        rule.mainClock.autoAdvance = true
        rule.runOnUiThread { v.pMenuView = null; v.playerOpen = false; if (v.player.isPlaying) v.player.toggle() }
    }
}
