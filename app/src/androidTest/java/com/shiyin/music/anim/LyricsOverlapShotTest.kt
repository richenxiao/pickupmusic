package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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
 * 2026-11-16 真机反馈取证（真实点击链路）：歌手页点歌 → 播放页 → 点歌词卡片进歌词本。
 * VM 直开不经过封面飞行；这版全部走 performClick，并在结束态截图。
 *
 * 落盘：ov3_artist / ov3_player / ov3_end
 */
@RunWith(AndroidJUnit4::class)
class LyricsOverlapShotTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private fun pump(n: Int) = repeat(n) { rule.mainClock.advanceTimeByFrame() }

    private val lrc = buildString {
        append("[00:00.00]作词：Wonderful\n")
        append("[00:01.00]作曲：金大洲\n")
        append("[00:02.00]编曲：黄宣铭\n")
        append("[00:03.00]杨丞琳\n")
        append("[00:04.00]制作人：薛忠铭\n")
        append("[00:05.00]窗外的天气\n")
        append("[00:07.00]就像是 你多变的表情\n")
        append("[00:09.00]下雨了 雨陪我哭泣\n")
        append("[00:11.00]看不清 我也不想看清\n")
        append("[00:13.00]离开你 我安静的抽离\n")
        append("[00:15.00]不忍揭晓的剧情\n")
    }

    private fun shot(name: String) {
        val f = File(out, name)
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
        println("OV3 截图 $name")
    }

    private fun tap(x: Float, y: Float) {
        rule.onRoot().performTouchInput { click(Offset(x, y)) }
    }

    @Test
    fun realClickArtistToLyrics() {
        Thread.sleep(1000)
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val track = v.tracksRaw.firstOrNull { it.albumId > 0 } ?: v.tracksRaw.first()
        rule.mainClock.autoAdvance = false

        // ① 专辑页（真实打开）。歌词先备好，进播放页时卡片直接有内容。
        rule.runOnUiThread {
            v.openAlbum("aid:${track.albumId}")
            v.importLrcContent("overlap_shot.lrc", lrc, track.id)
        }
        pump(80)
        shot("ov3_artist.png")
        println("OV3 artist opened=${v.openedDetail?.type}/${v.openedDetail?.id}")

        // ② 真实点击歌手页里的曲目行（走封面飞行）。
        val row = runCatching {
            rule.onAllNodesWithText(track.title)[0]
        }.getOrNull()
        val rowNode = row?.fetchSemanticsNode()
        if (rowNode == null) {
            println("OV3 红：歌手页找不到曲目行 '${track.title}'")
            rule.mainClock.autoAdvance = true
            return
        }
        val rc = rowNode.boundsInWindow.center
        println("OV3 点曲目 ${track.title} @(${rc.x},${rc.y})")
        tap(rc.x, rc.y)
        pump(80)
        println("OV3 点完曲目 playerOpen=${v.playerOpen} 迷你播放器应已出现")
        // 歌手页点歌只播放、不开播放页（迷你播放器在底部）——再点迷你播放器进播放页。
        if (!v.playerOpen) {
            val miniY = rule.activity.window.decorView.height - 294f
            println("OV3 点迷你播放器 @(360,$miniY)")
            tap(360f, miniY)
            pump(90)
        }
        shot("ov3_player.png")
        println("OV3 playerOpen=${v.playerOpen} flightT=${com.shiyin.music.ui.Flight.t} " +
            "opened=${v.openedDetail?.type}/${v.openedDetail?.id}")

        // ③ 点歌词卡片（bounds 由播放页上报）。
        val card = v.lyricsCardBounds
        println("OV3 歌词卡片 bounds=$card")
        if (card != null && card.width > 10f) {
            tap(card.center.x, card.center.y)
            pump(8); shot("ov3_mid.png"); println("OV3 mid pp=${v.morph.progress.value}")
            pump(60); shot("ov3_end.png")
            println("OV3 end pp=${v.morph.progress.value} lyricsOn=${v.lyricsOn} " +
                "opened=${v.openedDetail?.type}/${v.openedDetail?.id} playerOpen=${v.playerOpen}")
        } else {
            println("OV3 红：播放页没上报歌词卡片 bounds")
        }
        rule.mainClock.autoAdvance = true
    }
}