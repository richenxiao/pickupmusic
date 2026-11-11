package com.shiyin.music.nav

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.data.MediaScanner
import com.shiyin.music.data.albumKeyOf
import com.shiyin.music.ui.DetailType
import com.shiyin.music.ui.TextAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 播放页 / 专辑页 → 歌手页 的飞行与返回契约（2026-11-10 用户拍板后重写）。
 *
 * 三条规则：
 *  R1 歌手页的锚点是**歌手名**：无写真源（专辑页头部歌手名、播放页歌手名）进出只飞名字；
 *  R2 只有带写真源的入口（音乐库歌手行、搜索歌手卡）才让写真飞；
 *  R3 播放页打开的页面，返回时回**播放页展开时所在页**（tab 或其上的详情页），不回播放页。
 *
 * 上一轮（b991a4e）的 `playerBackFor` 是"关掉详情回播放页"，与本轮 R3 相反，已整体作废。
 * 修复前实测状态链见 tmp-animshots/fly2/ 与 tmp-animshots/FLY_CONTRACT_REPORT.md。
 */
@RunWith(AndroidJUnit4::class)
class PlayerDetailNavRegressionTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(android.Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun boot(): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        settle(v)
        return v
    }

    private fun settle(vm: MainViewModel) {
        rule.waitForIdle()
        rule.waitUntil(15_000) { !vm.detailBusy }
        rule.waitForIdle()
    }

    private fun ui(block: () -> Unit) = rule.runOnUiThread(block)

    private fun singleArtistAlbum(vm: MainViewModel): Pair<String, com.shiyin.music.data.Track> {
        val keys = vm.tracksRaw.map { albumKeyOf(it.album, it.artist, it.albumId) }.distinct()
        for (k in keys) {
            val tracks = vm.albumOrder(k)
            if (tracks.isEmpty()) continue
            if (vm.albumArtistSet(tracks).filter { it.isNotBlank() }.size != 1) continue
            // goArtistOf 走的是**曲目自己的** artist 串（splitArtists），多歌手会弹选择器
            // 而不开详情——挑一首单歌手的曲目，才能验证"点歌手名开出歌手页"。
            val one = tracks.firstOrNull { MediaScanner.splitArtists(it.artist).size == 1 }
                ?: continue
            return k to one
        }
        throw AssertionError("夹具库里找不到单歌手专辑+单歌手曲目，无法验证播放页详情导航")
    }

    private val rect = Rect(10f, 10f, 110f, 110f)

    /** 打开播放页（不真的播音频：这些用例只验证导航状态）。 */
    private fun openPlayer(vm: MainViewModel) {
        ui { vm.playerOpen = true }
        settle(vm)
    }

    // ── R3：播放页打开的详情，返回回"展开时所在页" ─────────────────────────

    /** 播放页是在 tab 上展开的（底下没有详情）⇒ 关掉歌手页落回 tab。 */
    @Test
    fun playerToArtist_backLandsOnTabPage_notPlayer() {
        val vm = boot()
        val (_, track) = singleArtistAlbum(vm)
        openPlayer(vm)

        ui { vm.goArtistOf(track.id, rect) }
        settle(vm)
        assertEquals("点歌手名必须真的开出歌手页", DetailType.Artist, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        settle(vm)
        assertNull("关掉歌手页后不该还留着详情", vm.openedDetail)
        assertFalse("R3：返回上一级目录，不回播放页", vm.playerOpen)
    }

    /** 播放页是在专辑详情页上展开的 ⇒ 关掉歌手页要回那张专辑详情页。 */
    @Test
    fun playerToArtist_backReturnsToAlbumDetailUnderneath() {
        val vm = boot()
        val (albumKey, track) = singleArtistAlbum(vm)
        ui { vm.tab = Tab.Library; vm.openLibraryAlbumDetail(albumKey, "t-lib-$albumKey") }
        settle(vm)
        assertEquals(DetailType.Album, vm.openedDetail?.type)

        openPlayer(vm)
        ui { vm.goArtistOf(track.id, rect) }
        settle(vm)
        assertEquals("底下开着专辑详情时，歌手页也必须开得出来", DetailType.Artist, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        settle(vm)
        assertEquals(
            "R3：返回播放页展开时所在的那张专辑详情页",
            DetailType.Album, vm.openedDetail?.type,
        )
        assertFalse("不回播放页", vm.playerOpen)
    }

    /** 播放页是在 tab 上展开的，点歌名进专辑详情后返回同样落回 tab。 */
    @Test
    fun playerToAlbum_backLandsOnTabPage_notPlayer() {
        val vm = boot()
        val (albumKey, track) = singleArtistAlbum(vm)
        openPlayer(vm)

        ui { vm.startPlayerCoverFlight(track.id, albumKey, focusTrack = true) }
        settle(vm)
        assertEquals("点歌名要开出专辑详情", DetailType.Album, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        settle(vm)
        assertNull("返回要落回 tab（不新建、不重开播放页）", vm.openedDetail)
        // 不断言 playerOpen：这条入口的播放页是靠 sheet 退场动画自己收的
        // （playerSheetFade → Hidden），测试里没有真正的 sheet 状态机可等。
        // "不返回播放页"由上面的 R3 用例覆盖（goArtistOf 会同步关掉播放页）。
    }

    /** 回到专辑详情页之后，重新展开播放页还能再次进入同一歌手页。 */
    @Test
    fun afterReturningToUnderlying_canOpenArtistAgain() {
        val vm = boot()
        val (albumKey, track) = singleArtistAlbum(vm)
        ui { vm.tab = Tab.Library; vm.openLibraryAlbumDetail(albumKey, "t-lib-$albumKey") }
        settle(vm)

        repeat(2) { round ->
            openPlayer(vm)
            ui { vm.goArtistOf(track.id, rect) }
            settle(vm)
            assertEquals("第 ${round + 1} 次也要开出歌手页", DetailType.Artist, vm.openedDetail?.type)
            ui { vm.requestCloseDetail() }
            settle(vm)
            assertEquals(
                "第 ${round + 1} 次返回要回专辑详情页",
                DetailType.Album, vm.openedDetail?.type,
            )
        }
    }

    /** 每一下返回只消费一层：回专辑详情后再返回，才退出到音乐库。 */
    @Test
    fun backFromAlbumDetail_afterArtistRoundTrip_exitsOnlyOneLayer() {
        val vm = boot()
        val (albumKey, track) = singleArtistAlbum(vm)
        ui { vm.tab = Tab.Library; vm.openLibraryAlbumDetail(albumKey, "t-lib-$albumKey") }
        settle(vm)

        openPlayer(vm)
        ui { vm.goArtistOf(track.id, rect) }
        settle(vm)
        ui { vm.requestCloseDetail() }
        settle(vm)
        assertEquals("第一下返回：回专辑详情页", DetailType.Album, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        settle(vm)
        assertNull("第二下返回：只退一层，到音乐库", vm.openedDetail)
    }

    // ── R1/R2：飞行元素契约 ────────────────────────────────────────────────

    /** 乙：播放页点歌手名，只飞名字 —— 封面不得参与手写飞行（manualCover=false）。 */
    @Test
    fun playerToArtist_flyesNameOnly() {
        val vm = boot()
        val (_, track) = singleArtistAlbum(vm)
        openPlayer(vm)

        ui { vm.goArtistOf(track.id, rect) }
        settle(vm)
        assertEquals(DetailType.Artist, vm.openedDetail?.type)
        assertEquals(
            "播放页入口只飞歌手名，封面不能飞（R1）",
            false, vm.openedDetail?.manualCover,
        )
    }

    /** 甲：专辑页→歌手页返回，不得触发"专辑封面飞回"的专用飞行（那是 E13 的）。 */
    @Test
    fun albumToArtist_backDoesNotArmCoverReturnFlight() {
        val vm = boot()
        val (albumKey, _) = singleArtistAlbum(vm)
        ui { vm.tab = Tab.Library; vm.openLibraryAlbumDetail(albumKey, "t-lib-$albumKey") }
        settle(vm)

        ui { vm.goAlbumArtistOf(albumKey) }
        settle(vm)
        assertEquals(DetailType.Artist, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        // 断言取"返回被受理"这一刻：AppRoot 之后会把这个标志按需清掉，
        // 等转场跑完再断言就测不出"误触发"了。
        assertFalse("专辑→歌手返回不得触发专辑封面回飞", vm.artistReturnFlight)
        settle(vm)
        assertEquals("返回要回专辑详情页", DetailType.Album, vm.openedDetail?.type)
    }

    /** 返回专辑页后，歌手名配色必须渐变回强调色（不能停在灰色）。 */
    @Test
    fun albumToArtist_backRestoresArtistAccentColor() {
        val vm = boot()
        val (albumKey, _) = singleArtistAlbum(vm)
        ui { vm.tab = Tab.Library; vm.openLibraryAlbumDetail(albumKey, "t-lib-$albumKey") }
        settle(vm)

        ui { vm.goAlbumArtistOf(albumKey) }
        settle(vm)
        assertEquals(DetailType.Artist, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        settle(vm)
        assertEquals(DetailType.Album, vm.openedDetail?.type)
        // 提升为前后台跳过了进入动画的收尾，这里必须有人把配色推回 1（强调色）。
        rule.waitUntil(5_000) { vm.detailArtistColorProgress > 0.99f }
    }

    /** E13 保护：歌手页 → 点专辑卡 → 开专辑页 → 返回，专辑封面回飞必须保留。 */
    @Test
    fun artistToAlbumCard_backKeepsCoverReturnFlight() {
        val vm = boot()
        val (albumKey, track) = singleArtistAlbum(vm)
        val artist = MediaScanner.splitArtists(track.artist).first()

        ui { vm.openArtistDetailDirect(artist) }
        settle(vm)
        assertEquals(DetailType.Artist, vm.openedDetail?.type)

        ui { vm.openAlbumFromArtistFlight(albumKey) }
        settle(vm)
        assertEquals(DetailType.Album, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        assertTrue("E13 的专辑封面回飞必须保留", vm.artistReturnFlight)
        settle(vm)
        assertEquals(DetailType.Artist, vm.openedDetail?.type)
    }

    /**
     * 反向保护：**不是**从播放页打开的详情，关掉它不该把播放页拽出来
     * （普通专辑详情 → 歌手页 → 返回，必须仍然是回到专辑详情）。
     */
    @Test
    fun detailNotFromPlayer_doesNotReopenPlayer() {
        val vm = boot()
        val (albumKey, _) = singleArtistAlbum(vm)

        ui { vm.tab = Tab.Library; vm.openLibraryAlbumDetail(albumKey, "t-lib-$albumKey") }
        settle(vm)
        assertFalse(vm.playerOpen)

        ui { vm.goAlbumArtistOf(albumKey) }
        settle(vm)
        assertEquals(DetailType.Artist, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        settle(vm)
        assertEquals("应回到专辑详情（上一轮修好的那条路径）", DetailType.Album, vm.openedDetail?.type)
        assertFalse("非播放页入口不得把播放页拽出来", vm.playerOpen)
    }

    /**
     * 专辑页 → 点歌手名 → 歌手页：歌手页必须以**展开位**打开，歌手名落在写真左下角的大字上。
     *
     * 歌手页的滚动/展开快照（`ArtistUiState`）只服务于"页内下钻再返回"那条链
     * （音乐库 → 歌手页 → 下钻专辑 → 返回）。**详情覆盖层入口读到它就是错的**：
     * 恢复出来的滚动量让 `collapseProgress` 首帧即为 1 ⇒ AppRoot 从歌手页读到的
     * 落点锚点是**顶栏折叠位的小字**，名字于是飞向"下滑之后的小歌手名"，而不是
     * 写真左下角那颗大字（用户 2026-11-11 报："你整错了吧？"）。
     *
     * 判据用「热门」小节的位置：展开位时它在 320dp 写真之下，折叠位时被顶到屏幕顶部。
     */
    @Test
    fun albumToArtist_opensAtExpandedPosition_notRestoredScroll() {
        val vm = boot()
        val (albumKey, _) = singleArtistAlbum(vm)
        val name = vm.albumArtistSet(vm.albumOrder(albumKey)).first { it.isNotBlank() }

        // 复刻真实写入路径（ArtistDetail 的 onDispose 在"歌手页 → 下钻专辑"时写回）
        ui {
            vm.saveArtistUiState(
                name,
                com.shiyin.music.ui.ArtistUiState(
                    showAllAlbums = false,
                    songCap = 5,
                    firstVisibleIndex = 1,
                    firstVisibleOffset = 1200,
                ),
            )
        }
        ui { vm.tab = Tab.Library; vm.openLibraryAlbumDetail(albumKey, "t-lib-$albumKey") }
        settle(vm)
        assertEquals("前置：专辑详情必须打开", DetailType.Album, vm.openedDetail?.type)

        ui { vm.goAlbumArtistOf(albumKey) }
        settle(vm)
        assertEquals("点歌手名必须开出歌手页", DetailType.Artist, vm.openedDetail?.type)

        val hotTop = rule.onNodeWithText("热门").getUnclippedBoundsInRoot().top
        assertTrue(
            "歌手页必须停在展开位（名字在写真左下角）；热门行被顶到顶部说明恢复了下滑位置，实际 top=$hotTop",
            hotTop > 200.dp,
        )
    }

    /**
     * 歌手页专辑栏 → 点一张**不是来时那张**的专辑卡。
     *
     * 必须：走统一飞行层（封面从卡片飞向详情封面、专辑名从卡片标题飞向详情标题）、
     * 专辑页压着歌手页（`detailBehind` = 歌手页）、第一次返回就回歌手页。
     * 歌手名**不**参与飞行（已经在歌手的页面里了）。
     */
    @Test
    fun artistAlbumCard_fliesToAlbum_backReturnsToArtist() {
        val vm = boot()
        val (albumKey, _) = singleArtistAlbum(vm)
        val name = vm.albumArtistSet(vm.albumOrder(albumKey)).first { it.isNotBlank() }

        ui { vm.tab = Tab.Library; vm.openLibraryAlbumDetail(albumKey, "t-lib-$albumKey") }
        settle(vm)
        ui { vm.goAlbumArtistOf(albumKey) }
        settle(vm)
        assertEquals(DetailType.Artist, vm.openedDetail?.type)

        // 该歌手名下**另一张**专辑（等于来时那张就走 E13 返回，是另一条用例）
        val other = vm.albumsMap().keys.firstOrNull { k ->
            k != albumKey && vm.albumArtistSet(vm.albumOrder(k)).contains(name)
        } ?: return

        val srcRect = Rect(20f, 700f, 220f, 900f)
        val srcTitle = TextAnchor(20f, 910f, 180f, 26f, 12.5f)
        // 卡片自己的 onGloballyPositioned 会把这些登记进去（key = artist-album-<专辑>）；
        // 测试里直接按同一 key 预置，验证飞行层拿到的起点键与卡片一致。
        ui {
            vm.flightSrcRects["artist-album-$other"] = srcRect
            vm.srcTitleAnchors["artist-album-$other"] = srcTitle
        }
        ui { vm.openAlbumFromArtistFlight(other) }
        settle(vm)

        assertEquals("点专辑卡必须开出专辑页", DetailType.Album, vm.openedDetail?.type)
        assertEquals("飞行 key 必须与卡片登记的起点同一把", "artist-album-$other", vm.openedDetail?.flightKey)
        assertEquals("底层必须压着歌手页，否则返回回不去", DetailType.Artist, vm.detailBehind?.type)
        assertEquals("封面起点不能被清掉", srcRect, vm.flightSrcRects["artist-album-$other"])
        assertNotNull("专辑名要能飞：标题锚点已归档", vm.titleAnchorOf("artist-album-$other"))
        assertNull("歌手名不参与飞行", vm.artistAnchorOf("artist-album-$other"))

        ui { vm.requestCloseDetail() }
        settle(vm)
        assertEquals("第一次返回必须回歌手页", DetailType.Artist, vm.openedDetail?.type)
    }
}