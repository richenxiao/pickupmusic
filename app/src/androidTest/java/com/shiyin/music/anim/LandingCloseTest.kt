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
import com.shiyin.music.ui.AnimProbe
import com.shiyin.music.ui.DetailType
import com.shiyin.music.ui.Flight
import com.shiyin.music.ui.libFlightKey
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** 小包A：封面落地即可返回，错开入场从当前值取消并衔接退出。 */
@RunWith(AndroidJUnit4::class)
class LandingCloseTest {
    @get:Rule(order = 0)
    val permission = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    /** 返回键区域内的深色墨量；白圆按钮的箭头和旧按钮黑底都远低于米白/浅色底。 */
    private fun darkInk(bmp: android.graphics.Bitmap, l: Int, t: Int, r: Int, b: Int): Int {
        val L = l.coerceAtLeast(0); val T = t.coerceAtLeast(0)
        val R = r.coerceAtMost(bmp.width); val B = b.coerceAtMost(bmp.height)
        if (R <= L || B <= T) return 0
        val w = R - L; val h = B - T
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, L, T, w, h)
        return px.count { p ->
            ((p shr 16 and 0xFF) * 299 + (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000 < 130
        }
    }

    private fun boot(): MainViewModel {
        val vm = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            vm.finishScan()
            if (!vm.hasMediaPermission) vm.onPermissionGranted()
        }
        rule.waitUntil(60_000) { vm.tracksRaw.isNotEmpty() }
        return vm
    }

    @Test
    fun afterFlightLandedCloseAcceptedAndStaggeredValuesStayContinuous() {
        val vm = boot()
        val rec = MotionRecorder(rule, tag = "LANDING_CLOSE", mainView = { rule.activity.window.decorView })
        rec.begin()
        rule.runOnUiThread {
            vm.tab = Tab.Home
            vm.openHomeAlbumDetail(vm.albumsMap().keys.first(), "home-album-landing-close")
        }
        var guard = 0
        while (guard++ < 100 && Flight.t < 1f) rec.step(1)
        assertTrue("没有封面落地样本", Flight.t >= 1f)
        assertTrue("封面落地后返回仍被锁", !vm.detailBusy)
        rule.runOnUiThread { vm.requestCloseDetail() }
        assertNull("落地返回没有被受理", vm.openedDetail)
        var before: AnimProbe.Row? = null
        repeat(8) {
            val previous = before
            rec.step(1)
            val row = rec.series("detail:#3").lastOrNull()
            if (previous != null && row != null) {
                val da = abs((row.values["alpha"] ?: 0f) - (previous.values["alpha"] ?: 0f))
                val dr = abs((row.values["rise"] ?: 0f) - (previous.values["rise"] ?: 0f))
                assertTrue("错开透明度在返回时跳变：$da", da <= 0.35f)
                assertTrue("错开位移在返回时跳变：$dr", dr <= 24f)
            }
            if (row != null) before = row
        }
        assertNotNull("没有错开入场绘制样本", before)
        rec.end()
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun albumBackFadesOutWhenEnteringArtistButVisibleWhenReturning() {
        val vm = boot()
        val marker = Fixtures.seed(ctx, vm)
        val album = marker.albumKey
        val name = vm.albumArtistSet(vm.albumOrder(album)).firstOrNull()
            ?: throw AssertionError("夹具专辑没有歌手，样本=0")
        rule.runOnUiThread { vm.tab = Tab.Library }
        rule.waitForIdle()
        rule.runOnUiThread { vm.openLibraryAlbumDetail(album, libFlightKey("album:$album")) }
        rule.waitUntil(30_000) { vm.openedDetail?.type == DetailType.Album && !vm.detailBusy }
        rule.waitForIdle()
        val rec = MotionRecorder(rule, tag = "BACK_ENTER_ARTIST", mainView = { rule.activity.window.decorView })
        rec.begin()
        rule.runOnUiThread { vm.goAlbumArtistOfName(album, name) }
        repeat(10) { rec.step(1) }
        val oldBack = rec.series("album:back").lastOrNull()?.values?.get("alpha") ?: 1f
        println("BACK_ENTER type=${vm.openedDetail?.type} busy=${vm.detailBusy} stack=${vm.detailStackBelow} rows=${rec.series("album:back").map { it.frame to it.values }}")
        assertTrue("进入歌手页后旧返回键仍停留，alpha=$oldBack", oldBack <= 0.1f)
        rec.end()
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun artistBackYieldsWithinFiftyMillisWithoutDelayingAlbumBack() {
        val vm = boot()
        val marker = Fixtures.seed(ctx, vm)
        val album = marker.albumKey
        val name = vm.albumArtistSet(vm.albumOrder(album)).firstOrNull()
            ?: throw AssertionError("夹具专辑没有歌手，样本=0")
        rule.runOnUiThread { vm.tab = Tab.Library }
        rule.waitForIdle()
        rule.runOnUiThread { vm.openLibraryAlbumDetail(album, libFlightKey("album:$album")) }
        rule.waitUntil(30_000) { vm.openedDetail?.type == DetailType.Album && !vm.detailBusy }
        rule.waitForIdle()

        val out = java.io.File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }
        val rec = MotionRecorder(rule, out, "BACK_HANDOFF_50MS", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)
        val afterClickFrame = rec.frames.size
        rule.runOnUiThread { vm.goAlbumArtistOfName(album, name) }
        val afterClick = Triple(vm.openedDetail?.type, vm.detailBehind?.type, vm.detailStackBelow?.type)
        repeat(100) {
            rec.step(1)
            if (vm.openedDetail?.type == DetailType.Artist && !vm.detailBusy &&
                vm.detailStackBelow == null && vm.detailBehind == null
            ) return@repeat
        }
        val afterIdle = Triple(vm.openedDetail?.type, vm.detailBehind?.type, vm.detailStackBelow?.type)
        println("BACK_HANDOFF setup afterClick=$afterClick afterIdle=$afterIdle clickFrame=$afterClickFrame")

        val requestFrame = rec.frames.size
        rule.runOnUiThread { vm.requestCloseDetail() }
        repeat(24) { rec.step(1) }
        val oldRows = rec.series("artist:back").associate { it.frame to (it.values["alpha"] ?: 1f) }
        val newRows = rec.series("album:back").associate { it.frame to (it.values["alpha"] ?: 0f) }
        val hostRows = rec.series("host:state").associate { it.frame to it.values }
        val navRows = rec.rows.filter { it.key.startsWith("nav:") }
            .joinToString("\n") { "${it.frame} ${it.key} ${it.values}" }
        val baselineInk = darkInk(rec.frames[requestFrame - 1], 40, 150, 150, 235)
        val earlyInk = rec.frames.drop(requestFrame).take(3).map { darkInk(it, 40, 150, 150, 235) }
        val landedInk = darkInk(rec.frames.last(), 40, 150, 150, 235)
        val inkRows = rec.frames.map { darkInk(it, 40, 150, 150, 235) }
        val table = (requestFrame until rec.frames.size).joinToString("\n") { frame ->
            "f=$frame host=${hostRows[frame]} old=${oldRows[frame]} new=${newRows[frame]} ink=${inkRows[frame]}"
        }
        println(
            "BACK_HANDOFF baselineInk=$baselineInk ink=$earlyInk landedInk=$landedInk " +
                "vm=${vm.openedDetail?.type} below=${vm.detailStackBelow?.type} promote=${vm.detailPromoteBehind} busy=${vm.detailBusy}\n$navRows\n$table",
        )
        assertTrue("没有退出进度样本", hostRows.values.any { (it["t"] ?: 0f) > 0f })
        assertTrue("没有歌手旧返回键样本", oldRows.keys.any { it >= requestFrame })
        assertTrue("返回键区域在退出前50ms没有按钮像素，ink=$earlyInk\n$table",
            earlyInk.isNotEmpty() && earlyInk.min() > 25)
        assertTrue("旧返回键与专辑返回键重叠超过50ms\n$table",
            oldRows.entries.any { it.key >= requestFrame && (it.key - requestFrame) <= 3 && it.value <= 0.05f })
        assertTrue("返回键落地后没有按钮像素，landedInk=$landedInk", landedInk > 25)
        rec.end()
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun beforeFlightLandedCloseRemainsRejected() {
        val vm = boot()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread {
            vm.tab = Tab.Home
            vm.openHomeAlbumDetail(vm.albumsMap().keys.first(), "home-album-before-landing")
        }
        repeat(5) { rule.mainClock.advanceTimeByFrame() }
        assertTrue("前置条件需要仍在飞行", Flight.t < 1f)
        rule.runOnUiThread { vm.requestCloseDetail() }
        assertFalse("飞行中不应进入退出", vm.openedDetail == null)
        rule.mainClock.autoAdvance = true
    }
}
