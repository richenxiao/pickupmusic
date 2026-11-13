package com.shiyin.music.ui.detail.state

import com.shiyin.music.Tab
import com.shiyin.music.ui.DetailRef
import com.shiyin.music.ui.DetailType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 1.2：用 1.1 特征测试（DetailNavCharacterizationTest，仪器实测现有 MainViewModel）
 * 的**同一批命令序列**驱动纯 Kotlin [DetailController]，六元组快照必须逐条一致。
 *
 * 记号与 1.1 相同：A=夹具专辑 / B=第二专辑 / NAME=夹具歌手 / PL=夹具歌单。
 * 每条命令后调用 onFlightSettled() 落定（相当于 AppRoot 飞行结束），再比对快照；
 * 个别行在"飞行中"比对（busy=true 的瞬间状态，相当于 1.1 的 midFlight 行）。
 */
class DetailControllerCharacterizationTest {

    private fun ref(type: DetailType, key: String) = DetailRef(type, key, key, Tab.Library)

    private val A = ref(DetailType.Album, "lib-album:A")
    private val B = ref(DetailType.Album, "artist-album-B")
    private val D = ref(DetailType.Album, "direct-album-B")
    private val NAME = ref(DetailType.Artist, "la-NAME")
    private val NAME2 = ref(DetailType.Artist, "album-artist-NAME")
    private val PL = ref(DetailType.Playlist, "lib-pl:PL")

    private fun DetailController.snap(): String {
        val s = state
        fun r(x: DetailRef?) = x?.let { "${it.type}[${it.flightKey}]" } ?: "-"
        return "opened=${r(openedDetail)} behind=${r(s.behind)} below=${r(s.below)} " +
            "promote=${s.promote} returnTo=${r(s.returnTo)} busy=${s.busy}"
    }

    private val closed = "opened=- behind=- below=- promote=false returnTo=- busy=false"

    private fun DetailController.settled(): String {
        onFlightSettled()
        return snap()
    }

    // ── S1：各入口开+关 ─────────────────────────────────────────────
    @Test
    fun s1_tabsOpenClose() {
        val c = DetailController(Tab.Library)
        assertEquals(closed, c.snap())

        assertTrue(c.open(A))
        assertEquals("opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=true", c.snap())
        assertEquals(
            "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false",
            c.settled(),
        )
        assertTrue(c.closeTop())
        assertEquals(closed, c.settled())

        assertTrue(c.open(PL))
        assertEquals("opened=Playlist[lib-pl:PL] behind=- below=- promote=false returnTo=- busy=false", c.settled())
        assertTrue(c.closeTop())
        assertEquals(closed, c.settled())

        assertTrue(c.open(NAME))
        assertEquals("opened=Artist[la-NAME] behind=- below=- promote=false returnTo=- busy=false", c.settled())
        assertTrue(c.closeTop())
        assertEquals(closed, c.settled())
    }

    // ── S2：专辑⇄歌手 互跳与提升返回 ────────────────────────────────
    @Test
    fun s2_albumArtistStack() {
        val c = DetailController(Tab.Library)
        assertTrue(c.open(A))
        c.settled()

        // 专辑页→歌手（goAlbumArtistOf：behind=A、returnTo=A）
        assertTrue(c.open(NAME2, behind = A, returnTo = A))
        // 飞行中：压栈的源层 below 必须保持（H4），落地才清
        assertEquals(
            "opened=Artist[album-artist-NAME] behind=Album[lib-album:A] below=Album[lib-album:A] promote=false returnTo=Album[lib-album:A] busy=true",
            c.snap(),
        )
        assertEquals(
            "opened=Artist[album-artist-NAME] behind=Album[lib-album:A] below=- promote=false returnTo=Album[lib-album:A] busy=false",
            c.settled(),
        )

        // 返回：提升（退出飞行中 opened=-、promote=true、returnTo 已清）
        assertTrue(c.closeTop())
        assertEquals("opened=- behind=Album[lib-album:A] below=- promote=true returnTo=- busy=true", c.snap())
        assertEquals("opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false", c.settled())

        assertTrue(c.closeTop())
        assertEquals(closed, c.settled())

        // 歌手→专辑（openAlbumFromArtistFlight：behind=歌手、returnTo=歌手）
        assertTrue(c.open(NAME))
        c.settled()
        assertTrue(c.open(B, behind = NAME, returnTo = NAME))
        assertEquals(
            "opened=Album[artist-album-B] behind=Artist[la-NAME] below=Artist[la-NAME] promote=false returnTo=Artist[la-NAME] busy=true",
            c.snap(),
        )
        assertEquals(
            "opened=Album[artist-album-B] behind=Artist[la-NAME] below=- promote=false returnTo=Artist[la-NAME] busy=false",
            c.settled(),
        )

        assertTrue(c.closeTop())
        assertEquals("opened=Artist[la-NAME] behind=- below=- promote=false returnTo=- busy=false", c.settled())

        assertTrue(c.closeTop())
        assertEquals(closed, c.settled())
    }

    // ── S3：重复打开 / 来时那张 ─────────────────────────────────────
    @Test
    fun s3_reopenAndSameSheet() {
        val c = DetailController(Tab.Library)
        assertTrue(c.open(A))
        c.settled()

        // 已开着同一目标再开：拒绝、状态不变
        assertFalse(c.open(A))
        assertEquals("opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false", c.snap())

        assertTrue(c.closeTop())
        c.settled()
        assertTrue(c.open(A))
        assertEquals("opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false", c.settled())
        c.closeTop()
        c.settled()

        // 歌手页点专辑（压栈）
        assertTrue(c.open(NAME))
        c.settled()
        assertTrue(c.open(B, behind = NAME, returnTo = NAME))
        c.settled()
        assertEquals(
            "opened=Album[artist-album-B] behind=Artist[la-NAME] below=- promote=false returnTo=Artist[la-NAME] busy=false",
            c.snap(),
        )

        // 专辑上再点同一张：拒绝（behind != opened ⇒ 非压栈）
        assertFalse(c.open(B, behind = NAME, returnTo = NAME))
        assertEquals(
            "opened=Album[artist-album-B] behind=Artist[la-NAME] below=- promote=false returnTo=Artist[la-NAME] busy=false",
            c.snap(),
        )

        // 返回提升歌手后，点"来时那张"= 新开一层（不是当返回）
        assertTrue(c.closeTop())
        assertEquals("opened=Artist[la-NAME] behind=- below=- promote=false returnTo=- busy=false", c.settled())
        assertTrue(c.open(B, behind = NAME, returnTo = NAME))
        assertEquals(
            "opened=Album[artist-album-B] behind=Artist[la-NAME] below=- promote=false returnTo=Artist[la-NAME] busy=false",
            c.settled(),
        )
        assertTrue(c.closeTop())
        assertEquals("opened=Artist[la-NAME] behind=- below=- promote=false returnTo=- busy=false", c.settled())
        assertTrue(c.closeTop())
        assertEquals(closed, c.settled())
    }

    // ── S4：busy 期间的打开/返回被忽略 ─────────────────────────────
    @Test
    fun s4_busyIgnores() {
        val c = DetailController(Tab.Library)

        // 进入飞行中：开别的被拒
        assertTrue(c.open(A))
        assertFalse(c.open(PL))
        assertEquals("opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=true", c.snap())
        c.settled()

        // 退出飞行中：开+关都被拒，退出照常完成
        assertTrue(c.closeTop())
        assertFalse(c.open(A))
        assertFalse(c.closeTop())
        assertEquals("opened=- behind=- below=- promote=false returnTo=- busy=true", c.snap())
        assertEquals(closed, c.settled())

        // busy 结束后再开：正常
        assertTrue(c.open(PL))
        assertEquals("opened=Playlist[lib-pl:PL] behind=- below=- promote=false returnTo=- busy=false", c.settled())
    }

    // ── S5：切 tab 丢弃 ─────────────────────────────────────────────
    @Test
    fun s5_tabSwitchDiscards() {
        val c = DetailController(Tab.Library)
        assertTrue(c.open(A))
        c.settled()

        c.switchTab(Tab.Home)
        assertEquals(closed, c.snap())
        assertNull(c.detailFor(Tab.Library))

        c.switchTab(Tab.Library)
        assertEquals(closed, c.snap())

        assertTrue(c.open(A))
        assertEquals("opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false", c.settled())
    }

    // ── S7：深度链（单槽返回）与 returnTo 残留 ──────────────────────
    @Test
    fun s7_depthChainAndReturnToLeak() {
        val c = DetailController(Tab.Library)
        assertTrue(c.open(A))
        c.settled()

        // A→歌手：behind=A、returnTo=A
        assertTrue(c.open(NAME2, behind = A, returnTo = A))
        c.settled()

        // 歌手→第二张专辑：behind/returnTo 被覆盖为歌手 —— A 已不在"栈"里（单槽）
        assertTrue(c.open(B, behind = NAME2, returnTo = NAME2))
        assertEquals(
            "opened=Album[artist-album-B] behind=Artist[album-artist-NAME] below=- promote=false returnTo=Artist[album-artist-NAME] busy=false",
            c.settled(),
        )

        assertTrue(c.closeTop())
        assertEquals("opened=Artist[album-artist-NAME] behind=- below=- promote=false returnTo=- busy=false", c.settled())

        // 再返回：A 不可达
        assertTrue(c.closeTop())
        assertEquals(closed, c.settled())

        // 可疑行为（现状固化）：returnTo 残留 + 无源直开 ⇒ 关闭时把上一层重开一遍
        assertTrue(c.open(A))
        c.settled()
        assertTrue(c.open(NAME2, behind = A, returnTo = A))
        c.settled()
        // 无源直开 D（direct：先清当前再开，behind 落 null），returnTo 仍指 A
        assertTrue(c.open(D, direct = true))
        assertEquals(
            "opened=Album[direct-album-B] behind=- below=- promote=false returnTo=Album[lib-album:A] busy=false",
            c.settled(),
        )
        assertTrue(c.closeTop())
        // returnTo 分支：A 被重新打开一遍（不是提升）
        assertEquals(
            "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- busy=false",
            c.settled(),
        )
        assertTrue(c.closeTop())
        assertEquals(closed, c.settled())
    }

    // ── S5 变体：飞行中切 tab（丢弃页的飞行作废、busy 解除） ─────────
    @Test
    fun s5b_switchTabDuringFlightReleasesBusy() {
        val c = DetailController(Tab.Library)
        assertTrue(c.open(A))
        assertTrue(c.busy)
        c.switchTab(Tab.Home)
        assertFalse(c.busy)
        assertNull(c.detailFor(Tab.Library))
        assertEquals(closed, c.snap())
    }

    // ── 派生：hiddenAnchors（只读；空集=无飞行） ─────────────────────
    @Test
    fun s8_hiddenAnchorsDerived() {
        val c = DetailController(Tab.Library)
        assertTrue(c.hiddenAnchors().isEmpty())

        assertTrue(c.open(A))
        assertEquals(setOf(A.flightKey), c.hiddenAnchors())   // 进入飞行中：源锚点不画
        c.onFlightSettled()
        assertTrue(c.hiddenAnchors().isEmpty())               // 落定后全部恢复绘制

        assertTrue(c.closeTop())
        assertEquals(setOf(A.flightKey), c.hiddenAnchors())   // 退出飞行中
        c.onFlightSettled()
        assertTrue(c.hiddenAnchors().isEmpty())

        // 提升返回：退出期间隐的是"正在退出"的那份（opened 已为 null，靠 exitingKey）
        c.open(A); c.onFlightSettled()
        c.open(NAME2, behind = A, returnTo = A); c.onFlightSettled()
        c.closeTop()
        assertEquals(setOf(NAME2.flightKey), c.hiddenAnchors())
        c.onFlightSettled()
        assertTrue(c.hiddenAnchors().isEmpty())
    }

    // ── FlightOrigin：sealed、无几何默认值 ─────────────────────────
    @Test
    fun s9_flightOriginMapping() {
        val card = originOf(DetailRef(DetailType.Album, "a", "lib-album:a", Tab.Library,
            startWidthPx = 56f, startRadiusDp = 8f))
        assertTrue(card is FlightOrigin.Card)
        card as FlightOrigin.Card
        assertEquals(56f, card.startWidthPx, 0f)
        assertEquals(8f, card.startRadiusDp, 0f)
        assertTrue(card.titleFlies)

        val player = originOf(DetailRef(DetailType.Album, "a", "player-cover-a", Tab.Library,
            coverTrackId = 7L, manualCover = true))
        assertTrue(player is FlightOrigin.PlayerWindow)
        assertEquals(7L, (player as FlightOrigin.PlayerWindow).trackId)

        val artistNameOnly = originOf(DetailRef(DetailType.Artist, "n", "player-artist-n", Tab.Library,
            manualNoSheet = true))
        assertEquals(null, (artistNameOnly as FlightOrigin.PlayerWindow).trackId)

        val direct = originOf(DetailRef(DetailType.Album, "a", "direct-album-a", Tab.Library))
        assertTrue(direct is FlightOrigin.None)
    }
}
