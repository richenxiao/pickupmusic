package com.shiyin.music.anim

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * 2026-12-11：解码 10× 慢放录到的「专辑页退出回专辑栏」mp4，按时间均匀抽帧存盘。
 *
 * 目的：验证"退出时专辑名与封面一起飞回专辑栏、落地无重影"的中间帧观感。
 * 软件 screencap 在真机上单帧 ~1s，抓不到 5s 慢放里的细帧；MediaMetadataRetriever
 * 按时间戳取帧是唯一可行的逐帧口径。
 */
@RunWith(AndroidJUnit4::class)
class DecodeSlowExitTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun decode() {
        for (tag in listOf("cv1")) decodeOne(tag)
    }

    private fun decodeOne(tag: String) {
        val mp4 = File(ctx.getExternalFilesDir(null), "$tag.mp4")
        println("DSE $tag exists=${mp4.exists()} size=${mp4.length()}")
        if (!mp4.exists()) return
        val out = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }
        val r = android.media.MediaMetadataRetriever()
        r.setDataSource(mp4.absolutePath)
        val durMs = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L
        println("DSE duration=${durMs}ms")
        var lastHash = -1
        var n = 0
        var t = 0L
        val stepUs = 20_000L
        while (t < durMs * 1000) {
            val b = r.getFrameAtTime(t, android.media.MediaMetadataRetriever.OPTION_CLOSEST)
            if (b == null) {
                t += stepUs
                continue
            }
            val hash = run {
                var h = b.width * 131 + b.height
                var yy = 0
                while (yy < b.height) {
                    var xx = 0
                    while (xx < b.width) { h = h * 31 + b.getPixel(xx, yy); xx += 23 }
                    yy += 23
                }
                h
            }
            if (hash != lastHash) {
                lastHash = hash
                FileOutputStream(File(out, tag + "_%05d.png".format(t / 1000))).use {
                    b.compress(Bitmap.CompressFormat.PNG, 90, it)
                }
                n++
                println("DSE $tag keep t=${t / 1000}ms #$n")
            }
            b.recycle()
            t += stepUs
        }
        r.release()
        println("DSE $tag done frames=$n")
    }
}
