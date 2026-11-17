package com.shiyin.music.anim

import android.Manifest
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Phase 1.1 特征测试（characterization）：以**现有代码的实际行为**为准，
 * 按命令序列驱动现有 MainViewModel，每步记录六元组状态
 * (openedDetail, detailBehind, detailStackBelow, detailPromoteBehind, detailReturnTo, detailBusy)。
 *
 * 目的：为 1.2 的纯 Kotlin DetailController 提供逐条对照的行为基准。
 * 断言失败 = 现有行为与代码读出来的预期不一致 —— 那是**发现**，不是回归；
 * 先跑绿（把预期修到与实际一致），可疑之处汇总在 docs 里由用户裁决。
 *
 * 状态记号：A=夹具专辑 / B=第二专辑 / NAME=夹具歌手 / PL=夹具歌单；Type[key] 为详情引用。
 */
@RunWith(AndroidJUnit4::class)
class DetailNavCharacterizationTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private var keys: List<Pair<String, String>> = emptyList()
    private var fails = 0

    private fun boot(): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        return v
    }

    private fun seedKeys(m: Fixtures.Marker) {
        keys = buildList {
            if (m.album2Key.isNotEmpty()) add(m.album2Key to "B")
            add(m.albumKey to "A")
            m.artists.forEachIndexed { i, name -> add(name to if (i == 0) "NAME" else "NAME${i + 1}") }
            add(Fixtures.PLAYLIST_ID to "PL")
        }.sortedByDescending { it.first.length }
    }

    private fun sym(s: String?): String {
        var r: String = s ?: return "-"
        for ((raw, tag) in keys) r = r.replace(raw, tag)
        return r
    }

    private fun ref(r: com.shiyin.music.ui.DetailRef?): String =
        r?.let { "${it.type}[${sym(it.flightKey)}]" } ?: "-"

    private fun snap(v: MainViewModel): String =
        "opened=${ref(v.openedDetail)} behind=${ref(v.detailBehind)} below=${ref(v.detailStackBelow)} " +
            "promote=${v.detailPromoteBehind} returnTo=${ref(v.detailReturnTo)} busy=${v.detailBusy}"

    private val closed = "opened=- behind=- below=- promote=false returnTo=- busy=false"

    /** 发命令 → 等状态落到期望（settle）→ 输出一行「命令 → 状态」。
     *
     *  开类命令（期望里 opened 非空）必须**先等 busy=true 再等 settle**：点击帧到
     *  AppRoot 的 LaunchedEffect 置位 busy 之间有一帧空窗（E3 注释同款坑），直接
     *  settle 会在空窗里提前命中，把"还没开始飞"当成"已落定"，下一个命令就会撞上
     *  飞行期被静默忽略。被拒绝的打开永远不会 busy ⇒ 这里用短超时不判红。
     */
    private fun step(v: MainViewModel, cmd: String, expect: String, timeoutMs: Long = 15_000) {
        if (!expect.startsWith("opened=-")) {
            runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        }
        val ok = runCatching { rule.waitUntil(timeoutMs) { snap(v) == expect } }.isSuccess
        val actual = snap(v)
        if (!ok) fails++
        println("NAV $cmd ⇒ $actual${if (ok) "" else "  红:期望 $expect"}")
        // 升位是退出协程末尾写 setDetail 的：状态已对上时宿主还没重组，
        // 紧接着发下一条返回会让它拿到"open 没变过"的旧组合而跳过退出协程。
        // 真机上两帧之间一定发生重组；测试里显式泵一帧。
        runCatching { rule.waitForIdle() }
    }

    /** 飞行中的瞬间状态：**手动泵帧**直到 busy=true 再拍快照。
     *  Compose 测试时钟只在 waitUntil/waitForIdle 时推进；裸轮询不泵帧 ⇒ 退出/进入
     *  协程卡在 withFrameNanos、busy 永远不置位（实测：轮询 8s 读到的还是请求刚发出
     *  那一刻的状态）。 */
    private fun midFlight(v: MainViewModel, cmd: String, mustContain: List<String>) {
        val prevAuto = rule.mainClock.autoAdvance
        rule.mainClock.autoAdvance = false
        var seenBusy = false
        var sample = ""
        var n = 0
        while (n < 400) {
            if (v.detailBusy) { seenBusy = true; sample = snap(v); break }
            rule.mainClock.advanceTimeByFrame()
            n++
        }
        rule.mainClock.autoAdvance = prevAuto
        val actual = if (seenBusy) sample else snap(v)
        val ok = seenBusy && mustContain.all { actual.contains(it) }
        if (!ok) fails++
        println("NAV $cmd(飞行中) ⇒ $actual${if (ok) "" else "  红:期望含 $mustContain"}")
    }

    /** 与六元组无关的补充断言（单独成行）。 */
    private fun check(cmd: String, ok: Boolean, actual: String) {
        if (!ok) fails++
        println("NAV $cmd ⇒ $actual${if (ok) "" else "  红:期望不符"}")
    }

    private fun summary(name: String) {
        println("NAV [$name] ${if (fails == 0) "绿" else "红: ${fails} 项与期望不符"}")
    }

    // ── S1：各 tab 打开专辑/歌手/歌单并返回 ─────────────────────────────
    @Test
    fun s1_tabsOpenClose() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        seedKeys(m)
        val artist = m.artists.firstOrNull() ?: "Dirty Moss"

        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "音乐库→专辑 A", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(专辑 A)", closed)

        rule.runOnUiThread { v.openLibraryPlaylistDetail(Fixtures.PLAYLIST_ID, "lib-pl:${Fixtures.PLAYLIST_ID}") }
        step(v, "音乐库→歌单 PL", "opened=Playlist[lib-pl:PL] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(歌单 PL)", closed)

        rule.runOnUiThread { v.openLibraryArtistDetail(artist, "la-$artist", 56f, 28f) }
        step(v, "音乐库→歌手 NAME", "opened=Artist[la-NAME] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(歌手 NAME)", closed)

        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        rule.runOnUiThread { v.openHomeAlbumDetail(m.albumKey, "home-recent-${m.albumKey}") }
        step(v, "首页→专辑 A", "opened=Album[home-recent-A] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(首页专辑)", closed)

        rule.runOnUiThread { v.openHomePlaylistDetail(Fixtures.PLAYLIST_ID) }
        step(v, "首页→歌单 PL", "opened=Playlist[home-shortcut-PL] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(首页歌单)", closed)

        rule.runOnUiThread { v.tab = Tab.Search }
        rule.waitForIdle()
        rule.runOnUiThread { v.openSearchAlbumDetail(m.albumKey, "sr-${m.albumKey}") }
        step(v, "搜索→专辑 A", "opened=Album[sr-A] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(搜索专辑)", closed)

        rule.runOnUiThread { v.openSearchArtistDetail(artist, "sa-$artist", 56f, 28f) }
        step(v, "搜索→歌手 NAME", "opened=Artist[sa-NAME] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(搜索歌手)", closed)

        summary("S1 各tab开关")
    }

    // ── S2：专辑⇄歌手 互跳与提升返回 ────────────────────────────────────
    @Test
    fun s2_albumArtistStack() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        seedKeys(m)

        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "音乐库→专辑 A", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")

        rule.runOnUiThread { v.goAlbumArtistOf(m.albumKey) }
        midFlight(v, "专辑页→歌手(进入)", listOf("busy=true", "opened=Artist[album-artist-"))
        step(v, "专辑页→歌手 settle", "opened=Artist[album-artist-NAME] behind=Album[lib-album:A] below=- promote=false returnTo=Album[lib-album:A] busy=false")

        rule.runOnUiThread { v.requestCloseDetail() }
        midFlight(v, "歌手→返回专辑(退出)", listOf("busy=true", "opened=-", "promote=true"))
        step(v, "返回专辑 settle(提升)", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")

        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "再返回(回列表)", closed)

        val artist = m.artists.firstOrNull() ?: "Dirty Moss"
        rule.runOnUiThread { v.openLibraryArtistDetail(artist, "la-$artist", 56f, 28f) }
        step(v, "音乐库→歌手 NAME", "opened=Artist[la-NAME] behind=- below=- promote=false returnTo=- busy=false")

        rule.runOnUiThread { v.openAlbumFromArtistFlight(m.albumKey, 56f, 28f) }
        midFlight(v, "歌手→专辑(压栈进入)", listOf("busy=true", "opened=Album[artist-album-"))
        step(v, "歌手→专辑 settle", "opened=Album[artist-album-A] behind=Artist[la-NAME] below=- promote=false returnTo=Artist[la-NAME] busy=false")

        rule.runOnUiThread { v.requestCloseDetail() }
        midFlight(v, "专辑→返回歌手(退出)", listOf("busy=true", "opened=-", "promote=true"))
        step(v, "返回歌手 settle(提升)", "opened=Artist[la-NAME] behind=- below=- promote=false returnTo=- busy=false")

        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "再返回(回列表)", closed)

        summary("S2 专辑⇄歌手")
    }

    // ── S3：重复打开同一目标 / 点「来时那张」 ────────────────────────────
    @Test
    fun s3_reopenAndSameSheet() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        seedKeys(m)
        val artist = m.artists.firstOrNull() ?: "Dirty Moss"

        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "开专辑 A", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")

        // 已开着同一目标再开：openedDetail!=null 且非压栈 ⇒ 拒绝，状态不变。
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "重复开同一专辑(应拒绝)", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")

        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回", closed)
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "关后再开 A(应正常)", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回", closed)

        // 歌手页里点「来时那张专辑」：压栈判据 behind==opened ⇒ 拒绝（打开着专辑时再点它）。
        rule.runOnUiThread { v.openLibraryArtistDetail(artist, "la-$artist", 56f, 28f) }
        step(v, "开歌手 NAME", "opened=Artist[la-NAME] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.openAlbumFromArtistFlight(m.albumKey, 56f, 28f) }
        step(v, "歌手页点专辑 A", "opened=Album[artist-album-A] behind=Artist[la-NAME] below=- promote=false returnTo=Artist[la-NAME] busy=false")
        rule.runOnUiThread { v.openAlbumFromArtistFlight(m.albumKey, 56f, 28f) }
        step(v, "专辑上再点同一张(应拒绝)", "opened=Album[artist-album-A] behind=Artist[la-NAME] below=- promote=false returnTo=Artist[la-NAME] busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(提升歌手)", "opened=Artist[la-NAME] behind=- below=- promote=false returnTo=- busy=false")

        // 现在点「来时那张」= 从被提升的歌手页再点 A —— 实际行为：**新开一层**，不是「当返回」。
        rule.runOnUiThread { v.openAlbumFromArtistFlight(m.albumKey, 56f, 28f) }
        step(v, "提升后点来时那张", "opened=Album[artist-album-A] behind=Artist[la-NAME] below=- promote=false returnTo=Artist[la-NAME] busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(提升歌手)", "opened=Artist[la-NAME] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(回列表)", closed)

        summary("S3 重复打开与来时那张")
    }

    // ── S4：busy 期间的打开/返回被忽略 ──────────────────────────────────
    @Test
    fun s4_busyIgnores() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        seedKeys(m)

        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()

        // 退出飞行中：requestCloseDetail 与新开都应被忽略。
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "开专辑 A", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        midFlight(v, "退出飞行中", listOf("busy=true", "opened=-"))
        rule.runOnUiThread {
            v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}")
            v.requestCloseDetail()
        }
        step(v, "飞行中(开+关)应被忽略", closed)

        // 进入飞行中：打开别的目标应被忽略。
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        runCatching { rule.waitUntil(6_000) { v.detailBusy } }
        rule.runOnUiThread {
            v.openLibraryPlaylistDetail(Fixtures.PLAYLIST_ID, "lib-pl:${Fixtures.PLAYLIST_ID}")
        }
        step(v, "进入飞行中开歌单(应忽略)", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")

        // busy 结束后再开歌单：正常。
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回", closed)
        rule.runOnUiThread { v.openLibraryPlaylistDetail(Fixtures.PLAYLIST_ID, "lib-pl:${Fixtures.PLAYLIST_ID}") }
        step(v, "busy 后开歌单(应正常)", "opened=Playlist[lib-pl:PL] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回", closed)

        summary("S4 busy忽略")
    }

    // ── S5：切 tab 时详情被丢弃、不播退出动画（状态层面） ────────────────
    @Test
    fun s5_tabSwitchDiscards() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        seedKeys(m)

        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "音乐库开专辑 A", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")

        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        rule.waitUntil(10_000) { v.detailFor(Tab.Library) == null }
        step(v, "切到首页(opened)", closed)
        check("切页后 detailFor(Library)", v.detailFor(Tab.Library) == null, "null")
        check("切页后 Library 详情面无残留", !v.detailSurfaceByTab.containsKey(Tab.Library), "surface(Library) 已丢弃")

        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        rule.waitUntil(10_000) { !v.detailBusy }
        step(v, "切回音乐库(应是列表)", closed)

        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "切回后再开 A(D9)", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回", closed)

        summary("S5 切tab丢弃")
    }

    // ── S6：播放页入口（封面飞行 / 反向回已有专辑 / 点歌手名） ────────────
    @Test
    fun s6_playerEntries() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        seedKeys(m)
        val artist = m.artists.firstOrNull() ?: "Dirty Moss"
        val trackId = m.trackIds.first()
        // 播的这条曲目的歌手不一定等于歌手栏第一位（夹具 trackIds 取的是"最近添加"那批），
        // 期望串里的 NAME/NAME2 必须按**实际会打开的歌手**来取，否则张冠李戴（实测红）。
        val playedArtist = v.trackById(trackId)?.artist
            ?.let { com.shiyin.music.data.MediaScanner.splitArtists(it).firstOrNull() }
        val artistSym = when (playedArtist) {
            m.artists.getOrNull(0) -> "NAME"
            m.artists.getOrNull(1) -> "NAME2"
            null -> "NAME"
            else -> playedArtist
        }

        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        rule.runOnUiThread { v.play(trackId) }
        rule.waitForIdle()

        rule.runOnUiThread { v.startPlayerCoverFlight(trackId, m.albumKey, focusTrack = false) }
        step(v, "播放页点封面→专辑", "opened=Album[player-cover-A] behind=- below=- promote=false returnTo=- busy=false")
        check("manualCover=true", v.openedDetail?.manualCover == true, "manualCover=${v.openedDetail?.manualCover}")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(整层淡出)", closed)

        // 反向：专辑已开着，播放页再点同一封面 —— 回到已有详情，不重建。
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "开专辑 A", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.startPlayerCoverFlight(trackId, m.albumKey, focusTrack = false) }
        step(v, "播放页再点同一封面", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")
        // 行为发现：playerReturnToExistingDetail 是**瞬时标志**（供播放页消费一次），
        // 落定时已被消费归 false。真正要固化的不变量是"详情没有被重建"——仍是进详情
        // 入口那份 lib-album:A，而不是 player-cover-A。
        check(
            "播放页反向⇒沿用已有详情(未重建)",
            v.openedDetail?.flightKey == "lib-album:${m.albumKey}",
            "opened=${v.openedDetail?.flightKey}（瞬时标志 returnExisting=${v.playerReturnToExistingDetail}）",
        )
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回", closed)

        // 播放页点歌手名：底层=当时开着的详情（这里为空 → 无 behind 直开）。
        rule.runOnUiThread { v.goArtistOf(trackId, androidx.compose.ui.geometry.Rect(0f, 0f, 10f, 10f)) }
        step(v, "播放页点歌手名", "opened=Artist[player-artist-$artistSym] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回", closed)

        // 播放页在专辑页上展开再点歌手名：底层=专辑页，返回提升回专辑。
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "开专辑 A", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.goArtistOf(trackId, androidx.compose.ui.geometry.Rect(0f, 0f, 10f, 10f)) }
        step(v, "专辑上播放页点歌手名", "opened=Artist[player-artist-$artistSym] behind=Album[lib-album:A] below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        midFlight(v, "歌手→返回专辑(退出)", listOf("busy=true", "opened=-", "promote=true"))
        step(v, "返回专辑 settle(提升)", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(回列表)", closed)

        summary("S6 播放页入口")
    }

    // ── S7：详情层深度行为（无上限 + 单槽返回） ─────────────────────────
    @Test
    fun s7_depthChain() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        seedKeys(m)
        val other = m.album2Key.ifEmpty { m.albumKey }
        val otherSym = if (m.album2Key.isNotEmpty()) "B" else "A"

        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "开专辑 A", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")

        rule.runOnUiThread { v.goAlbumArtistOf(m.albumKey) }
        step(v, "A→歌手", "opened=Artist[album-artist-NAME] behind=Album[lib-album:A] below=- promote=false returnTo=Album[lib-album:A] busy=false")

        rule.runOnUiThread { v.openAlbumFromArtistFlight(other, 56f, 28f) }
        step(
            v, "歌手→第二张专辑",
            "opened=Album[artist-album-$otherSym] behind=Artist[album-artist-NAME] below=- promote=false returnTo=Artist[album-artist-NAME] busy=false",
        )

        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(提升歌手)", "opened=Artist[album-artist-NAME] behind=- below=- promote=false returnTo=- busy=false")

        // 阶段二（2026-11-17）裁决：返回一律走详情栈 —— 歌手层下面是音乐库专辑 A，
        // 再按返回提升 A（旧单槽模型这里直接回列表，A 不可达，即 BUG-7）。
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "再返回(提升专辑 A)", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(回列表)", closed)

        // 无上限：从被提升的歌手页继续压新专辑，链条可以无限长。
        val artist = m.artists.firstOrNull() ?: "Dirty Moss"
        rule.runOnUiThread { v.openLibraryArtistDetail(artist, "la2-$artist", 56f, 28f) }
        step(v, "重新开歌手", "opened=Artist[la2-NAME] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.openAlbumFromArtistFlight(other, 56f, 28f) }
        step(v, "歌手→专辑(再压一层)", "opened=Album[artist-album-$otherSym] behind=Artist[la2-NAME] below=- promote=false returnTo=Artist[la2-NAME] busy=false")

        // 返回依次弹栈：B → 歌手 la2 → 列表（la2 是直开，栈里只有它一层）。
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "返回(提升歌手)", "opened=Artist[la2-NAME] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "回列表", closed)

        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        step(v, "开专辑 A", "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false")
        rule.runOnUiThread { v.goAlbumArtistOf(m.albumKey) }
        step(v, "A→歌手", "opened=Artist[album-artist-NAME] behind=Album[lib-album:A] below=- promote=false returnTo=Album[lib-album:A] busy=false")
        rule.runOnUiThread { v.openAlbumDetailDirect(other) }
        step(
            v, "无源直开 D（returnTo 仍指 A）",
            "opened=Album[direct-album-$otherSym] behind=- below=- promote=false returnTo=Album[lib-album:A] busy=false",
        )

        // ── 无源直开：返回只认详情栈（不再走 returnTo 把旧层重开一遍）──
        // 旧单槽模型里 returnTo 残留会在关闭 D 时把 A 重新打开（"按一下却回到别的页"家族）。
        // 阶段二后栈里仍记着下层：D 弹掉后依次回到歌手页、专辑 A。
        rule.runOnUiThread { v.requestCloseDetail() }
        step(
            v, "关闭 D ⇒ 回到下层歌手",
            "opened=Artist[album-artist-NAME] behind=- below=- promote=false returnTo=- busy=false",
        )
        rule.runOnUiThread { v.requestCloseDetail() }
        step(
            v, "再返回(提升专辑 A)",
            "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false",
        )
        rule.runOnUiThread { v.requestCloseDetail() }
        step(v, "再返回(回列表)", closed)

        summary("S7 深度链")
    }
}
