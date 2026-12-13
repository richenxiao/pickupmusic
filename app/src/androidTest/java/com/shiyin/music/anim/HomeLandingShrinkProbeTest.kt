package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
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
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 2026-12-07 冷/热启动落地帧探测（滑块启动画面取证）。
 *
 * 用户报的"闪白"要在真实启动过程里看。本用例只负责**尽早拿到合成屏**：
 * 一进入 activity 就开拍，记录每帧的平均亮度/近白像素占比，并逐帧落盘。
 */
@RunWith(AndroidJUnit4::class)
class HomeLandingShrinkProbeTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    @Test
    fun coldStartFrames() {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread { v.finishScan(); if (!v.hasMediaPermission) v.onPermissionGranted() }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val dir = File(out, "startup").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val rows = ArrayList<Triple<Int, Float, Float>>()
        val t = Thread {
            for (i in 0 until 40) {
                val b = runCatching { inst.uiAutomation.takeScreenshot() }.getOrNull() ?: continue
                val w = b.width; val h = b.height
                val px = IntArray(w * h)
                b.getPixels(px, 0, w, 0, 0, w, h)
                var lum = 0.0; var white = 0; var total = 0
                var cream = 0
                var y = 0
                while (y < h) {
                    var x = 0
                    while (x < w) {
                        val p = px[y * w + x]
                        val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val bl = p and 0xFF
                        lum += (r * 299 + g * 587 + bl * 114) / 1000.0
                        if (r > 245 && g > 245 && bl > 245) white++
                        if (kotlin.math.abs(r - 245) <= 12 && kotlin.math.abs(g - 234) <= 12 &&
                            kotlin.math.abs(bl - 216) <= 12) cream++
                        total++
                        x += 4
                    }
                    y += 4
                }
                rows += Triple(i, (lum / total).toFloat(), white.toFloat() / total)
                FileOutputStream(File(dir, "start_%02d.png".format(i))).use {
                    b.compress(Bitmap.CompressFormat.PNG, 70, it)
                }
                b.recycle()
            }
        }
        t.start(); t.join(60_000)
        for ((i, lum, white) in rows) println("STARTUP f=%02d lum=%.1f white=%.3f".format(i, lum, white))
    }
}
