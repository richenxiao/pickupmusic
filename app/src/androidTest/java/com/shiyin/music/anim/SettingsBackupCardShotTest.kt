package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * 2026-12-07 设置页「标题/内容隔断细线」取证：打开本地备份页，展开「备份内容」卡片，
 * 落盘整屏图；同时逐行统计卡片内横向"整行近乎同一条浅灰线"的候选行（1dp 分隔线特征）。
 */
@RunWith(AndroidJUnit4::class)
class SettingsBackupCardShotTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext

    private fun boot(): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        rule.runOnUiThread { v.setThemeMode("light") }
        runCatching { rule.waitUntil(10_000) { !v.darkTheme } }
        return v
    }

    private fun shot(tag: String) {
        val dv = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(dv.width, dv.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { dv.draw(android.graphics.Canvas(bmp)) }
        val dir = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }
        FileOutputStream(File(dir, "set_$tag.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
        // 1dp 分隔线检测：卡片内容底色是 surface（导航栏 c.surface=#ebddc5，即截图里
        // 连续成片的那一档）；分隔线是 c.divider（更暗一档）且**只占 1 行**。
        // 判据：某一行有 ≥260 个像素恰好比"上一行同列"暗 6~60 个等级（同色系），
        // 且该行本身横向连续（≥260/320 采样点满足）。
        val hits = ArrayList<Int>()
        for (y in 1 until bmp.height) {
            var line = 0; var sampled = 0
            for (x in 40 until bmp.width - 40) {
                val a = bmp.getPixel(x, y); val b = bmp.getPixel(x, y - 1)
                val ar = a shr 16 and 0xFF; val ag = a shr 8 and 0xFF; val ab = a and 0xFF
                val br = b shr 16 and 0xFF; val bg = b shr 8 and 0xFF; val bb = b and 0xFF
                val dr = br - ar
                val dg = bg - ag
                val db = bb - ab
                if (dr in 6..60 && dg in 6..60 && db in 6..60) line++
                sampled++
            }
            if (sampled > 0 && line > sampled * 4 / 5) hits.add(y)
        }
        println("SET $tag size=${bmp.width}x${bmp.height} 连续灰线行=${hits}")
        bmp.recycle()
    }

    @Test
    fun localBackupCardExpanded() {
        val v = boot()
        rule.runOnUiThread {
            v.settingsOpen = true
            v.navFilesTo(com.shiyin.music.FilesView.LocalBackup)
        }
        runCatching { rule.waitForIdle() }
        rule.mainClock.autoAdvance = false
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        shot("collapsed")
        // 展开所有 BackupSectionCard（点每张卡片标题）
        runCatching {
            val nodes = rule.onAllNodesWithText("备份内容", substring = true)
            repeat(nodes.fetchSemanticsNodes().size) { i -> nodes[i].performClick() }
        }
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        shot("expanded")
        println("SET collapsed/expanded 已落盘，目录=${ctx.getExternalFilesDir(null)}/animshots")
    }
}
