package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.data.albumKeyOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2026-11-16 真机反馈："首页更名了显示的还是旧名字，点进去是新的，音乐库是新的"。
 *
 * 首页卡片标题取自 `vm.trackById(...).album`，而 libById 原来只是普通 var（非
 * snapshot state）——改名只让 lib()/libById 重建，但不通知已组合的卡片失效。
 * 判据：改名后首页卡片文字必须变成新名，且旧名在整屏语义里消失。
 */
@RunWith(AndroidJUnit4::class)
class AlbumRenameHomeTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun count(text: String): Int =
        runCatching { rule.onAllNodesWithText(text).fetchSemanticsNodes().size }.getOrDefault(-1)

    @Test
    fun renamedAlbumShowsNewNameOnHome() {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }

        val t = v.tracksRaw.first { it.albumId > 0 && it.album.isNotBlank() }
        val oldName = t.album
        val albumKey = albumKeyOf(t.album, t.artist, t.albumId)
        rule.runOnUiThread { v.play(t.id); v.tab = Tab.Home; v.refreshHomeRecentOrder() }
        rule.waitUntil(20_000) {
            runCatching {
                rule.onAllNodesWithText(oldName).fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
        val oldBefore = count(oldName)

        val newName = "更名回归测试专辑"
        val type = v.albumTypeFor(t.albumId)
        rule.runOnUiThread { v.saveAlbumInfo(t.albumId, newName, "", type) }
        try {
            rule.waitUntil(10_000) { count(newName) > 0 }
            rule.waitForIdle()
            val oldAfter = count(oldName)
            println("ARH 专辑=${t.albumId} key=$albumKey oldBefore=$oldBefore oldAfter=$oldAfter newHits=${count(newName)}")
            assertTrue("ARH 红：首页仍是旧名（oldAfter=$oldAfter）", oldAfter < oldBefore)
            assertTrue("ARH 红：首页没有出现新名", count(newName) > 0)
        } finally {
            // 把覆盖清回原值，避免污染同进程的其它用例（不删行，只把名字写回原名）。
            rule.runOnUiThread { v.saveAlbumInfo(t.albumId, oldName, "", type) }
            rule.waitUntil(10_000) { count(oldName) > 0 }
        }
    }
}
