package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.data.albumKeyOf
import com.shiyin.music.ui.DetailType
import com.shiyin.music.ui.AnimProbe
import com.shiyin.music.ui.components.ArtCache
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * 2026-12-07 用户报障：**未知艺术家封面转场纵向拉伸**。
 *
 * 现象：没有内嵌封面的专辑（"未知艺术家"这类）在**打开专辑页的过渡中**封面被上下
 * 拉伸，落地后恢复；有内嵌封面的专辑不会。
 *
 * 取证思路（真实点击路径 + 逐帧探针）：
 *  ① 音乐库卡片 → 专辑页：统一飞行层由 AppRoot 画（`flight:cover` / `flight:placeholder`）
 *  ② 播放页大封面 → 专辑页：手写跨窗口层（`manual` / `manual:placeholder`）
 * 判据：飞行中占位分支绘制时，**可见矩形**（飞行矩形 ∩ 画布）的宽高比与两端方形
 * 相差 >10% = 形变。另外把代表帧按 ContentScale.Crop 口径把画布中心裁到矩形比例，
 * 看裁后宽高比是否 == 矩形比例（固定后应恒等）。
 *
 * 样本：模拟器上没有真实的"无内嵌封面"专辑（全部走 iTunes 兜底），因此这里用
 * `AnimProbe.injection` 的测试注入位让详情侧把飞行封面按"无位图"处理，其余链路
 * 全部真实（点击、详情栈、统一时钟、绘制）。
 */
@RunWith(AndroidJUnit4::class)
class NoCoverStretchProbeTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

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

    private fun pump() = rule.mainClock.advanceTimeByFrame()

    private fun row(rows: List<AnimProbe.Row>, f: Int, key: String) =
        rows.lastOrNull { it.frame == f && it.key == key }?.values

    private fun visibleRect(v: Map<String, Float>?): FloatArray? {
        if (v == null) return null
        val l = v["l"] ?: return null; val t = v["t"] ?: return null
        val r = v["r"] ?: return null; val b = v["b"] ?: return null
        if (b - t <= 0.5f || r - l <= 0.5f) return null
        val vl = maxOf(l, 0f); val vt = maxOf(t, 0f)
        val vr = minOf(r, rule.activity.window.decorView.width.toFloat())
        val vb = minOf(b, rule.activity.window.decorView.height.toFloat())
        if (vr - vl <= 0.5f || vb - vt <= 0.5f) return null
        return floatArrayOf(vl, vt, vr, vb)
    }

    /** 合成帧（PixelCopy）：绕开 RenderNode 阶跃缓存，抓真正上屏的画面。 */
    private fun shot(tag: String) {
        val w = rule.activity.window
        val v = w.decorView
        val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
        val latch = java.util.concurrent.CountDownLatch(1)
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        rule.runOnUiThread { android.view.PixelCopy.request(w, bmp, { latch.countDown() }, h) }
        latch.await(3, java.util.concurrent.TimeUnit.SECONDS)
        FileOutputStream(File(out, "ncs_shot_$tag.png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, it) }
        println("NCS 截图 $tag ${bmp.width}x${bmp.height}")
        bmp.recycle()
    }

    private fun dump(label: String, rec: MotionRecorder, from: Int) {
        val rows = rec.rows
        var worst = 1f
        var placeholderFrames = 0
        val deviant = ArrayList<String>()
        for (f in from until rec.frames.size) {
            val fc = row(rows, f, "flight:cover")
            val man = row(rows, f, "manual")
            val ph = row(rows, f, "flight:placeholder") != null
            val mph = row(rows, f, "manual:placeholder") != null
            if (ph || mph) placeholderFrames++
            val raw = if (ph || fc != null) visibleRect(fc) else if (mph || man != null) visibleRect(man) else null
            if (raw == null) continue
            val ar = (raw[2] - raw[0]) / (raw[3] - raw[1])
            // 占位分支的判据：首字字号与边长的比例必须是 0.36（方形口径）。
            // 旧实现字号 = 高度*0.36；非方形帧会偏离 —— 这是"上下拉伸"的直接度量。
            val side = (row(rows, f, "flight:placeholder") ?: row(rows, f, "manual:placeholder"))?.get("side")
            val dev = if (side != null) {
                kotlin.math.abs(side - maxOf(raw[2] - raw[0], raw[3] - raw[1])) /
                    maxOf(raw[2] - raw[0], raw[3] - raw[1])
            } else 0f
            if (dev > worst) worst = dev
            if (dev > 0.05f) deviant += "f$f(side=%.0f,%sar=%.2f)".format(
                side ?: -1f, "%.0f,%.0f ".format(raw[2] - raw[0], raw[3] - raw[1]), ar,
            )
            if ((ph || mph) || f % 6 == 0) {
                println(
                    "NCS %s f=%02d ar=%.3f side=%s branch=%s rect=%.0f,%.0f-%.0f,%.0f".format(
                        label, f, ar,
                        side?.let { "%.0f".format(it) } ?: "-",
                        if (ph) "flightPlaceholder" else if (mph) "manualPlaceholder"
                        else if (fc != null) "flightBitmap" else "manualBitmap",
                        raw[0], raw[1], raw[2], raw[3],
                    ),
                )
            }
        }
        println("NCS %s 结论：占位帧=$placeholderFrames 方形口径最大偏离=%.3f 形变帧=%s".format(label, worst, deviant))
    }

    @Test
    fun libraryCardToAlbum() {
        val v = boot()
        val t = v.tracksRaw.firstOrNull { it.albumId > 0 && it.album.isNotBlank() }!!
        val key = albumKeyOf(t.album, t.artist, t.albumId)
        println("NCS 音乐库入口 专辑=${t.album} key=$key track=${t.id}")

        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "albums" }
        rule.waitForIdle()
        AnimProbe.injection = AnimProbe.INJ_NO_COVER_SAMPLE
        val rec = MotionRecorder(rule, out, "ncs_lib", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        val from = rec.frames.size
        rule.runOnUiThread {
            v.openLibraryAlbumDetail(key, com.shiyin.music.ui.libFlightKey("album:$key"))
        }
        var w = 0
        while (w < 240 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f ||
                v.openedDetail?.type != DetailType.Album)
        ) { rec.step(1); w++ }
        rec.step(10)
        rec.end()
        dump("lib", rec, from)
        println("NCS 音乐库落地 detail=${v.openedDetail?.flightKey}")
        rec.frames.forEach { it.recycle() }; rec.frames.clear()
        rule.mainClock.autoAdvance = true
        AnimProbe.injection = 0
    }

    @Test
    fun playerCoverToAlbum() = playerFlight(AnimProbe.INJ_NO_COVER_SAMPLE, "player")

    /** 检测器自检：占位边长退回"矩形高度"的旧口径 —— 必须被判红。 */
    @Test
    fun playerCoverToAlbumOldRule() = playerFlight(
        AnimProbe.INJ_NO_COVER_SAMPLE or AnimProbe.INJ_PLACEHOLDER_HEIGHT, "playerOld",
    )

    private fun playerFlight(inj: Int, label: String) {
        val v = boot()
        val t = v.tracksRaw.firstOrNull { it.albumId > 0 && it.album.isNotBlank() }!!
        val key = albumKeyOf(t.album, t.artist, t.albumId)
        println("NCS 播放页入口[$label] 专辑=${t.album} key=$key track=${t.id}")

        rule.runOnUiThread { v.play(t.id); v.playerOpen = true }
        repeat(45) { pump() }
        val rect = v.playerCoverRectScreen
        println("NCS 播放页源矩形=$rect ar=%.3f".format(
            rect?.let { if (it.height > 0.5f) it.width / it.height else -1f } ?: -1f))

        AnimProbe.injection = inj
        val rec = MotionRecorder(rule, out, "ncs_pl", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        val from = rec.frames.size
        rule.runOnUiThread { v.startPlayerCoverFlight(t.id, key) }
        var w = 0
        while (w < 240 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f ||
                v.openedDetail?.type != DetailType.Album)
        ) {
            rec.step(1); w++
            // 过渡中的合成帧：第 4、10、18 帧（足够看到首字/底色是否变形）
            if (w == 4 || w == 10 || w == 18) shot("${label}_mid$w")
        }
        rec.step(10)
        // 落地后（Flight 结束）的合成帧
        shot("${label}_landed")
        rec.end()
        dump(label, rec, from)
        println("NCS 播放页落地[$label] detail=${v.openedDetail?.flightKey} playerOpen=${v.playerOpen}")
        rec.frames.forEach { it.recycle() }; rec.frames.clear()
        rule.mainClock.autoAdvance = true
        AnimProbe.injection = 0
    }
}
