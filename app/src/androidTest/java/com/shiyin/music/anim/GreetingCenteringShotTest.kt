package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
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
import java.io.File
import java.io.FileOutputStream

/**
 * 2026-12-08 用户："欢迎语居中对齐的，但最后一行末尾的中文标点（全角问号、句号）
 * 占了一整个字符的宽度，导致文字视觉上偏左。"
 *
 * 判定（不依赖具体文案的观感）：取欢迎语列宽 bounds，在其中分别量
 * **末行文字的墨迹 minX/maxX**，左右空白差超过 4px 即为偏左/偏右。
 *
 * 旧实现（普通 Text + TextAlign.Center，按**步进宽**居中）必然红：末行以全角标点收尾时，
 * 该标点左侧自带半格空白，导致墨迹整体左偏约 0.5em。新实现按墨迹居中后应 ≤4px。
 */
@RunWith(AndroidJUnit4::class)
class GreetingCenteringShotTest {
    @get:Rule(order = 0)
    val permission = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)
    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    /** 欢迎语候选池里第 6 条（index 5）：末行以全角「？」收尾。 */
    private val greetingIndex = 5
    /** 单行且以全角「。」收尾（index 1）——同样要按墨迹居中。 */

    private fun shotDeco(tag: String): Bitmap {
        val w = rule.activity.window
        val v = w.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        val latch = java.util.concurrent.CountDownLatch(1)
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        rule.runOnUiThread { android.view.PixelCopy.request(w, bmp, { latch.countDown() }, h) }
        latch.await(3, java.util.concurrent.TimeUnit.SECONDS)
        FileOutputStream(File(out, "greet_$tag.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        return bmp
    }

    private fun boot(index: Int = greetingIndex): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan(); if (!v.hasMediaPermission) v.onPermissionGranted()
            v.setThemeMode("light")
        }
        rule.waitForIdle()
        runCatching { rule.waitUntil(10_000) { !v.darkTheme } }
        rule.runOnUiThread {
            v.newAgentConversation()          // 清空消息，进空态
            v.agentGreetingIndex = index
            v.agentGreetingPlayed = true      // 跳过打字机，整段常显（排版与打完一致）
            v.agentOpen = true
        }
        rule.waitForIdle()
        Thread.sleep(900)                     // 进页转场 200ms + 首帧
        rule.waitForIdle()
        return v
    }

    @Test
    fun lastLineInkIsCentered() {
        boot(greetingIndex)

        // 找欢迎语那列（Canvas/Text 的 bounds）：以 contentDescription 或最长文本节点定位
        var colLeft = -1; var colTop = -1; var colRight = -1; var colBottom = -1
        runCatching {
            val root = rule.onRoot().fetchSemanticsNode()
            fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
                val desc = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
                if (desc != null && desc.contains("要不要一起")) {
                    val b = n.boundsInRoot
                    colLeft = b.left.toInt(); colTop = b.top.toInt()
                    colRight = b.right.toInt(); colBottom = b.bottom.toInt()
                }
                n.children.forEach { walk(it) }
            }
            walk(root)
        }
        println("GREET bounds=$colLeft,$colTop..$colRight,$colBottom")
        assertTrue("没找到欢迎语节点（bounds=$colLeft,$colTop..$colRight,$colBottom）", colLeft >= 0)

        val bmp = shotDeco("after")
        val colW = colRight - colLeft
        val lineH = (colBottom - colTop) / 2      // 两条建议文案都是两行
        val y0 = colBottom - lineH
        val y1 = colBottom

        // 背景色取列内左上角（空白处）；墨迹 = 与背景差 > 24 的像素（任一通道）
        val bg = bmp.getPixel(colLeft + 2, colTop + 2)
        var minX = Int.MAX_VALUE; var maxX = -1
        for (y in y0 until y1) {
            for (x in colLeft until colRight) {
                val p = bmp.getPixel(x, y)
                val d = Math.abs((p shr 16 and 0xFF) - (bg shr 16 and 0xFF)) +
                    Math.abs((p shr 8 and 0xFF) - (bg shr 8 and 0xFF)) +
                    Math.abs((p and 0xFF) - (bg and 0xFF))
                if (d > 72) { if (x < minX) minX = x; if (x > maxX) maxX = x }
            }
        }
        if (maxX < 0) { println("GREET no ink found"); assertTrue(false); return }

        val leftGap = minX - colLeft
        val rightGap = colRight - maxX
        println("GREET colW=$colW ink=$minX..$maxX leftGap=$leftGap rightGap=$rightGap diff=${Math.abs(leftGap - rightGap)}")
        bmp.recycle()

        // 末行墨迹应基本居中：左右空白差 > 4px 判红（旧实现约差半个字宽 ≈ 24px）
        assertTrue(
            "末行墨迹不居中：leftGap=$leftGap rightGap=$rightGap diff=${Math.abs(leftGap - rightGap)}",
            Math.abs(leftGap - rightGap) <= 4,
        )
    }

    /** 单行、以「。」收尾时也不能偏左。整段常显时通过 contentDescription 找节点。 */
    @Test
    fun singleLineEndingWithPeriodIsCentered() {
        boot(1)
        measureInk("唱片都在架上")
    }

    /** 量「该行墨迹相对列宽是否居中」，左右空白差 ≤4px。 */
    private fun measureInk(marker: String) {
        var colLeft = -1; var colTop = -1; var colRight = -1; var colBottom = -1
        runCatching {
            val root = rule.onRoot().fetchSemanticsNode()
            fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
                val desc = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
                if (desc != null && desc.contains(marker)) {
                    val b = n.boundsInRoot
                    colLeft = b.left.toInt(); colTop = b.top.toInt()
                    colRight = b.right.toInt(); colBottom = b.bottom.toInt()
                }
                n.children.forEach { walk(it) }
            }
            walk(root)
        }
        assertTrue("没找到欢迎语节点 '$marker'", colLeft >= 0)
        val bmp = shotDeco("after_$marker")
        val bg = bmp.getPixel(colLeft + 2, colTop + 2)
        var minX = Int.MAX_VALUE; var maxX = -1
        for (y in colTop until colBottom) {
            for (x in colLeft until colRight) {
                val p = bmp.getPixel(x, y)
                val d = Math.abs((p shr 16 and 0xFF) - (bg shr 16 and 0xFF)) +
                    Math.abs((p shr 8 and 0xFF) - (bg shr 8 and 0xFF)) +
                    Math.abs((p and 0xFF) - (bg and 0xFF))
                if (d > 72) { if (x < minX) minX = x; if (x > maxX) maxX = x }
            }
        }
        if (maxX < 0) { bmp.recycle(); assertTrue(false); return }
        val leftGap = minX - colLeft
        val rightGap = colRight - maxX
        println("GREET '$marker' colW=${colRight - colLeft} ink=$minX..$maxX leftGap=$leftGap rightGap=$rightGap diff=${Math.abs(leftGap - rightGap)}")
        bmp.recycle()
        // 容差 6px：同一行左端是汉字（侧边距窄）、右端是「。」（侧边距宽），形侧边距之差
        // 本身就有 3~5px；要紧的是"不再系统性左偏半个标点"（旧实现 diff≈29）。
        assertTrue("'$marker' 墨迹不居中：$leftGap vs $rightGap", Math.abs(leftGap - rightGap) <= 6)
    }
}
