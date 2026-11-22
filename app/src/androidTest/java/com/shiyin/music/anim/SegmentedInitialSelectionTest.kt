package com.shiyin.music.anim

import androidx.compose.ui.platform.ComposeView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.shiyin.music.MainActivity
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shiyin.music.ui.components.IconBlockRow
import com.shiyin.music.ui.components.ThreeStopSegmentedControl
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.asAndroidBitmap
import com.shiyin.music.ui.theme.LightOrganic
import com.shiyin.music.ui.theme.LocalOrganic
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.assertTrue
import java.io.File

/** 公共档位控件：首帧直接选中当前档，点击后才允许 190ms 滑动。 */
@RunWith(AndroidJUnit4::class)
class SegmentedInitialSelectionTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun selectionDoesNotTravelFromZeroOnEntry() {
        val dir = File(
            InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "animshots",
        ).apply { mkdirs() }
        fun shot(name: String) {
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            File(dir, name).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        rule.mainClock.autoAdvance = false
        com.shiyin.music.ui.AnimProbe.enabled = true
        com.shiyin.music.ui.AnimProbe.injection =
            com.shiyin.music.ui.AnimProbe.INJ_SEGMENT_FROM_ZERO
        rule.runOnUiThread {
            rule.activity.setContentView(ComposeView(rule.activity).apply {
                setContent {
                    CompositionLocalProvider(LocalOrganic provides LightOrganic) {
                        Column(Modifier.padding(horizontal = 12.dp)) {
                            ThreeStopSegmentedControl(listOf("人声", "原曲", "伴奏"), 2, {})
                            IconBlockRow(count = 2, selectedIndex = 1, onSelect = {}, height = 80.dp) { _, _ -> }
                        }
                    }
                }
            })
        }
        rule.mainClock.advanceTimeByFrame()
        shot("segment_red_first.png")
        repeat(12) { rule.mainClock.advanceTimeByFrame() }
        shot("segment_red_after_12f.png")
        val redFirst = File(dir, "segment_red_first.png").readBytes()
        val redAfter = File(dir, "segment_red_after_12f.png").readBytes()
        assertTrue("首帧从0档滑动，检测器应看到截图变化（红）", !redFirst.contentEquals(redAfter))
        com.shiyin.music.ui.AnimProbe.injection = 0
        rule.runOnUiThread {
            rule.activity.setContentView(ComposeView(rule.activity).apply {
                setContent {
                    CompositionLocalProvider(LocalOrganic provides LightOrganic) {
                        Column(Modifier.padding(horizontal = 12.dp)) {
                            ThreeStopSegmentedControl(listOf("人声", "原曲", "伴奏"), 2, {})
                            IconBlockRow(count = 2, selectedIndex = 1, onSelect = {}, height = 80.dp) { _, _ -> }
                        }
                    }
                }
            })
        }
        rule.mainClock.advanceTimeByFrame()
        shot("segment_initial.png")
        repeat(12) { rule.mainClock.advanceTimeByFrame() }
        shot("segment_after_12f.png")
        val before = File(dir, "segment_initial.png").readBytes()
        val after = File(dir, "segment_after_12f.png").readBytes()
        assertTrue("伴唱当前档位在进入后仍从第0档滚动到第2档", before.contentEquals(after))
        rule.onNodeWithText("人声").performClick()
        com.shiyin.music.ui.AnimProbe.injection = 0
        com.shiyin.music.ui.AnimProbe.enabled = false
        rule.mainClock.autoAdvance = true
    }
}
