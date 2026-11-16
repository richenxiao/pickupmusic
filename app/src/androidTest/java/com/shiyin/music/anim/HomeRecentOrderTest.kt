package com.shiyin.music.anim

import android.Manifest
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2026-11-16 用户反馈③：首页「最近播放」在用户停留首页期间实时重排，退出专辑页时
 * 封面飞行体飞向新位置，观感扭曲。
 *
 * 契约：停留首页期间的播放只更新 [MainViewModel.recentIds]（真源），不改 [MainViewModel.homeRecentIds]
 * （展示顺序快照）；只有用户主动点「首页」标签调 [MainViewModel.refreshHomeRecentOrder] 才重排。
 */
@RunWith(AndroidJUnit4::class)
class HomeRecentOrderTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun homeOrderFrozenUntilTabClick() {
        Thread.sleep(1000)
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val m = Fixtures.seed(ctx, v)
        val t1 = m.trackIds.first()
        val t2 = v.tracksRaw.firstOrNull { it.albumId > 0 && it.albumId != tracksAlbumId(v, t1) }
            ?: v.tracksRaw.firstOrNull { it.id != t1 }
        if (t2 == null) {
            println("HRO 红：库里只有一首曲目，无法构造时序")
            return
        }
        rule.runOnUiThread { v.play(t1) }
        rule.waitUntil(20_000) { v.recentIds.firstOrNull() == t1 }
        rule.waitForIdle()
        // 第一首时快照为空 → 接收一次（冷启动/首个播放必须有内容）。
        rule.waitUntil(20_000) { v.homeRecentIds.contains(t1) }
        println("HRO after t1: recent=${v.recentIds.take(3)} home=${v.homeRecentIds.take(3)}")
        // 冻结点：此后只允许用户点「首页」标签才变。
        val frozen = v.homeRecentIds

        rule.runOnUiThread { v.play(t2.id) }
        rule.waitUntil(20_000) { v.recentIds.firstOrNull() == t2.id }
        rule.waitForIdle()
        println("HRO after t2: recent=${v.recentIds.take(3)} home=${v.homeRecentIds.take(3)}")

        // 不能拿 first()==t2 判：设备上 t2 本来就可能已在快照首位（播放历史跨进程残留），
        // 那样"冻结"与"重排"不可区分。判据 = 快照与冻结点逐项相等。
        assertEquals(
            "HRO 红：停留首页期间「最近播放」被实时重排 frozen=$frozen now=${v.homeRecentIds}",
            frozen, v.homeRecentIds,
        )

        // 用户主动点「首页」标签 → 重排一次。
        rule.runOnUiThread { v.refreshHomeRecentOrder() }
        rule.waitForIdle()
        println("HRO after refresh: home=${v.homeRecentIds.take(3)}")
        assertEquals(v.recentIds, v.homeRecentIds)
    }

    private fun tracksAlbumId(v: MainViewModel, id: Long): Long =
        v.tracksRaw.firstOrNull { it.id == id }?.albumId ?: -1L
}