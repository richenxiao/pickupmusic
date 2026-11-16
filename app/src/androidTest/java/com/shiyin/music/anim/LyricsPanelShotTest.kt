package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/**
 * 2026-11-16 歌词设置面板观感取证（不改行为，只截图）：
 *  · 遮罩改为中性黑 45%（原来是紫黑径向渐变）；
 *  · 顶部突起两套方案各截一张，交用户拍板（LyricsSheetBump 常量切换后重跑本用例）。
 *
 * 截图落盘：/sdcard/Android/data/com.shiyin.music/files/animshots/lyrics_panel.png
 */
@RunWith(AndroidJUnit4::class)
class LyricsPanelShotTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private val lrc = (1..10).joinToString("\n") {
        "[00:%02d.00]PANEL 第 %02d 行歌词".format((it - 1) * 2, it)
    }

    private fun pump(n: Int) = repeat(n) { rule.mainClock.advanceTimeByFrame() }

    @Test
    fun capturePanel() {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val track = v.tracksRaw.firstOrNull { it.albumId > 0 } ?: v.tracksRaw.first()
        rule.runOnUiThread {
            v.setThemeMode("light")
            v.play(track.id)
            v.deleteLyrics()
            v.playerOpen = true
        }
        rule.mainClock.autoAdvance = false
        pump(40)
        rule.runOnUiThread { v.importLrcContent("panel_shot.lrc", lrc, track.id) }
        pump(12)
        rule.runOnUiThread { v.lyricsOn = true }
        pump(100)
        rule.runOnUiThread { v.lySheet = true }
        pump(50)
        pump(50)
        val f = File(out, "lyrics_panel.png")
        var ok = false
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
            ok = f.exists()
        }
        println("LPS lyricsOn=${v.lyricsOn} lySheet=${v.lySheet} ly=${v.currentLyrics?.parsed?.lines?.size} 截图=$ok ${f.absolutePath}")
        // 另截一张"没有面板"的歌词页：用户要看左上角返回键样式。
        rule.runOnUiThread { v.lySheet = false }
        pump(30)
        val f2 = File(out, "lyrics_page.png")
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            f2.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
        println("LPS 歌词页截图=${f2.absolutePath}")
        rule.mainClock.autoAdvance = true
    }
}
