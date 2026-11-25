package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.NO_ALBUM
import com.shiyin.music.ui.AnimProbe
import com.shiyin.music.ui.DetailType
import com.shiyin.music.ui.components.ArtCache
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 播放页默认封面必须和专辑页使用同一生成封面，并参与跨窗口飞行。 */
@RunWith(AndroidJUnit4::class)
class NoCoverPlayerFlightTest {
    @get:Rule(order = 0)
    val permission = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)
    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun generatedCoverRegistersGeometryAndFlies() {
        val vm = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            vm.finishScan()
            if (!vm.hasMediaPermission) vm.onPermissionGranted()
        }
        rule.waitUntil(60_000) { vm.tracksRaw.isNotEmpty() }
        val track = vm.tracksRaw.filter { it.albumId > 0 && it.album != NO_ALBUM }
            .firstOrNull { kotlinx.coroutines.runBlocking { ArtCache.load(ctx, it, 384) } == null }
            ?: throw AssertionError("没有无封面专辑，样本数为 0")
        rule.runOnUiThread { vm.play(track.id); vm.playerOpen = true }
        rule.waitForIdle()
        rule.waitUntil(15_000) {
            rule.onAllNodesWithTag("player_cover").fetchSemanticsNodes().isNotEmpty()
        }
        assertNotNull("默认封面没有登记屏幕矩形", vm.playerCoverRectScreen)

        val rec = MotionRecorder(rule, tag = "NCP", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        rule.onAllNodesWithTag("player_cover")[0].performClick()
        var n = 0
        while (n < 120 && (vm.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rec.step(1); n++
        }
        rec.step(8)
        rec.end()
        assertTrue("没有进入专辑页", vm.openedDetail?.type == DetailType.Album)
        assertTrue("默认封面未绘制占位飞行", rec.series("manual").isNotEmpty())
        assertTrue(
            "飞行内容不是专辑同款生成封面",
            rec.series("manual:placeholder").any { it.values["palette"] == track.paletteIndex.toFloat() },
        )
    }
}
