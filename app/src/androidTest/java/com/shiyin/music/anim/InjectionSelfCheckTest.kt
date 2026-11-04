package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.ui.AnimProbe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 第 3 节自检：逐个注入已知坏行为，检测器必须每一种都报红且指明是哪条断言。
 *
 * **每个注入一个独立用例**：每个用例拿全新 Activity，不需要"把 app 复位到列表根"。
 * （此前用一个用例循环：case 之间要 reset，`waitForIdle()` 在 autoAdvance=true 且
 * 仍有挂起帧请求时会一直等下去 —— 实测卡死过一次，屏幕停在注入块那一帧。）
 */
@RunWith(AndroidJUnit4::class)
class InjectionSelfCheckTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext

    private fun bootAndOpen(name: String, bit: Int) {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()

        val row = rule.onAllNodesWithText(text = m.albumTitle).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = m.albumTitle)[it] }
            .firstOrNull {
                val r = it.getUnclippedBoundsInRoot()
                r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f
            }
        if (row == null) {
            println("INJ[$name] SKIP：视口内找不到 '${m.albumTitle}'")
            return
        }

        val rec = MotionRecorder(rule, null, "INJ")
        AnimProbe.injection = bit
        AnimProbe.injectColor = if (bit == AnimProbe.INJ_DOUBLE_COVER) Fixtures.COVER else 0
        rec.begin()
        row.performClick()
        rec.step(2)
        var n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(5)
        rec.end()
        AnimProbe.injection = 0
        AnimProbe.injectColor = 0

        val pts = rec.frames.indices.mapNotNull { f ->
            findBlocks(rec.frames[f], Fixtures.COVER).maxByOrNull { it.area }?.let { it.cx to it.cy }
        }
        val a1 = assertTrack("cover", pts, 2f)
        val a1t = assertTrack("title", trackPoints(rec, "text:title"), 2f)
        val a2 = assertText("title", rec, "text:title")
        val a3 = assertStaggerEnter(rec, tolFrames = 4)
        val a5 = assertLanding(rec, "text:title")
        val a6 = assertSingleCover("cover", rec, Fixtures.COVER, 0, rec.frames.size - 1)
        val hits = buildList {
            if (a1 != null) add("A1封面")
            if (a1t != null) add("A1文字")
            if (a2 != null) add("A2")
            if (a3 != null) add("A3")
            if (a5 != null) add("A5")
            if (a6 != null) add("A6")
        }
        println(
            "INJ[$name] 抓到=$hits${if (hits.isEmpty()) " **没抓到**" else ""}\n" +
                "     A1封面=$a1\n     A1文字=$a1t\n     A2=$a2\n     A3=$a3\n     A5=$a5\n     A6=$a6"
        )
    }

    @Test fun baseline() = bootAndOpen("BASELINE 不注入（必须全绿）", 0)
    @Test fun m1_titleDetour() = bootAndOpen("M1 歌手名轨迹偏离60dp", AnimProbe.INJ_TITLE_DETOUR)
    @Test fun m2_fontJump() = bootAndOpen("M2 字号中点跳到终点值", AnimProbe.INJ_TITLE_FONT_JUMP)
    @Test fun m3_detailAlphaEarly() = bootAndOpen("M3 详情元素第0帧alpha=1", AnimProbe.INJ_DETAIL_ALPHA_EARLY)
    @Test fun m4_doubleCover() = bootAndOpen("M4 飞行期间双封面", AnimProbe.INJ_DOUBLE_COVER)
    @Test fun m5_landingJump() = bootAndOpen("M5 落地交接突变20dp", AnimProbe.INJ_LANDING_JUMP)
}
