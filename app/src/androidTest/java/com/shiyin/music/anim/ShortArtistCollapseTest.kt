package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.ui.AnimProbe
import com.shiyin.music.ui.ArtistRole
import com.shiyin.music.ui.DetailType
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 短歌手页必须能滚到完整折叠位；读的是实际绘制值，不重算页面公式。 */
@RunWith(AndroidJUnit4::class)
class ShortArtistCollapseTest {
    @get:Rule(order = 0)
    val permission = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun boot(): MainViewModel {
        val vm = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            vm.finishScan()
            if (!vm.hasMediaPermission) vm.onPermissionGranted()
        }
        rule.waitUntil(60_000) { vm.tracksRaw.isNotEmpty() }
        Fixtures.seed(ctx, vm)
        return vm
    }

    @Test
    fun shortArtistCanReachCollapsedTitle() {
        val vm = boot()
        val short = vm.artistsMap().filterValues { it.size in 1..2 }.minByOrNull { it.value.size }
            ?: throw AssertionError("库里没有一至两首的歌手，样本=0")
        rule.runOnUiThread {
            vm.openArtistDetailDirect(short.key)
        }
        rule.waitUntil(30_000) {
            vm.openedDetail?.type == DetailType.Artist && !vm.detailBusy &&
                vm.artistNameAnchor(short.key, ArtistRole.Hero) != null
        }
        rule.waitForIdle()
        AnimProbe.clear()
        AnimProbe.enabled = true
        rule.waitForIdle()
        val before = AnimProbe.rowsOf("artist:photo").lastOrNull()?.values?.get("collapse")
        val expandedY = vm.artistNameAnchor(short.key, ArtistRole.Hero)?.rect?.top
        repeat(8) {
            rule.onNodeWithTag("artist_detail_list").performTouchInput {
                swipeUp(startY = height - 120f, endY = 120f, durationMillis = 140)
            }
            repeat(45) {
                AnimProbe.frame++
                rule.mainClock.advanceTimeByFrame()
            }
        }
        val collapse = AnimProbe.rowsOf("artist:photo").lastOrNull()?.values?.get("collapse")
        val collapsedY = vm.artistNameAnchor(short.key, ArtistRole.Hero)?.rect?.top
        val collapsed = vm.artistNameAnchor(short.key, ArtistRole.Hero)
        val centerError = collapsed?.let { kotlin.math.abs(it.rect.center.x - rule.activity.window.decorView.width / 2f) }
        AnimProbe.enabled = false
        println("SHORT_ARTIST ${short.key} tracks=${short.value.size} before=$before after=$collapse y=$expandedY→$collapsedY")
        assertTrue("名字已到顶部但没有居中，偏移=$centerError", (centerError ?: Float.MAX_VALUE) <= 2f)
        assertNotNull(collapsedY)
        assertTrue("歌手名没有移到顶部", (collapsedY ?: Float.MAX_VALUE) < 130f)
    }
}
