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
 * P1.3 任务 3：栈化后的 [DetailController] JVM 测试。
 *
 * 对照基准 = Phase 1.1 特征测试（DetailNavCharacterizationTest 驱动真实 MainViewModel）。
 * 与旧行为的**有意偏差**见 [DetailController] 的 KDoc；这里逐条固化新语义。
 *
 * 记号：A=夹具专辑 / B=第二专辑 / D=无源直开专辑 / NAME=夹具歌手 / NAME2=专辑页点进来的歌手。
 * busy 默认不随命令置位（busyOnAccept=false），需要"飞行中"时显式 setFlightBusy(true)。
 */
class DetailControllerCharacterizationTest {

    private fun ref(type: DetailType, key: String) = DetailRef(type, key, key, Tab.Library)

    private val A = ref(DetailType.Album, "lib-album:A")
    private val B = ref(DetailType.Album, "artist-album-B")
    private val D = ref(DetailType.Album, "direct-album-B")
    private val NAME = ref(DetailType.Artist, "la-NAME")
    private val NAME2 = ref(DetailType.Artist, "album-artist-NAME")

    private fun DetailController.snap(): String {
        val s = state
        fun r(x: DetailRef?) = x?.let { "${it.type}[${it.flightKey}]" } ?: "-"
        return "opened=${r(openedDetail)} behind=${r(s.behind)} below=${r(s.below)} " +
            "promote=${s.promote} returnTo=${r(s.returnTo)} transition=${s.transition} busy=${s.busy}"
    }

    private val closed = "opened=- behind=- below=- promote=false returnTo=- transition=Idle busy=false"

    private fun DetailController.settled(): String {
        onFlightSettled()
        return snap()
    }

    // ── 各入口开+关：栈空后 closeTop 不再受理 ─────────────────────────
    @Test
    fun s1_openClose() {
        val c = DetailController(Tab.Library)
        assertEquals(closed, c.snap())

        assertTrue(c.open(A))
        // 栈化后：受理即 Entering，但 busy 仍由 UI 写入（开关默认关）
        assertEquals(
            "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- transition=Entering busy=false",
            c.snap(),
        )
        assertEquals(
            "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- transition=Idle busy=false",
            c.settled(),
        )
        assertTrue(c.closeTop())
        assertEquals(closed, c.settled())
        assertFalse(c.closeTop())   // 栈已空：没有可弹的层
    }

    // ── 专辑⇄歌手：栈 = [A, NAME2]，返回逐层弹 ────────────────────────
    @Test
    fun s2_albumArtistStack() {
        val c = DetailController(Tab.Library)
        c.open(A); c.settled()

        assertTrue(c.open(NAME2, behind = A, returnTo = A))
        assertEquals(
            "opened=Artist[album-artist-NAME] behind=Album[lib-album:A] below=Album[lib-album:A] promote=false returnTo=Album[lib-album:A] transition=Entering busy=false",
            c.snap(),
        )
        assertEquals(
            "opened=Artist[album-artist-NAME] behind=Album[lib-album:A] below=Album[lib-album:A] promote=false returnTo=Album[lib-album:A] transition=Idle busy=false",
            c.settled(),
        )

        // 弹一层：栈顶立刻变成下层（A），退出期间 exitingKey 是 NAME2
        assertTrue(c.closeTop())
        assertEquals("album-artist-NAME", c.state.exitingKey)
        assertEquals(
            "opened=Album[lib-album:A] behind=- below=- promote=true returnTo=- transition=Exiting busy=false",
            c.snap(),
        )
        assertEquals(
            "opened=Album[lib-album:A] behind=- below=- promote=false returnTo=- transition=Idle busy=false",
            c.settled(),
        )
        assertTrue(c.closeTop())
        assertEquals(closed, c.settled())
    }

    // ── 栈顶=目标：重复打开被拒绝；A→X→A 仍允许 ─────────────────────
    @Test
    fun duplicateTopRejectedButABCAAllowed() {
        val c = DetailController(Tab.Library)
        c.open(A); c.settled()

        assertFalse("栈顶已是 A：重复打开应拒绝", c.open(A))
        assertEquals(1, c.state.stack.size)

        assertTrue(c.open(NAME)); c.settled()          // A→X
        assertTrue("A→X→A 是新的层，应允许", c.open(A)); c.settled()
        assertEquals(listOf(A.flightKey, NAME.flightKey, A.flightKey), c.state.stack.map { it.ref.flightKey })
    }

    // ── 任务 1(c)：A歌手页→XXX→A'→返回→返回→返回 = XXX、A、列表 ────────
    @Test
    fun c_returnStackOrder() {
        val c = DetailController(Tab.Library)
        c.open(NAME); c.settled()                 // 最初的 A 歌手页
        c.open(A, behind = NAME, returnTo = NAME); c.settled()   // 歌手页 → 专辑 XXX
        c.open(NAME2, behind = A, returnTo = A); c.settled()     // 专辑页 → 点歌手名 A'

        val seen = ArrayList<String?>()
        repeat(3) {
            assertTrue("第 ${it + 1} 次返回应受理", c.closeTop())
            c.onFlightSettled()
            seen += c.openedDetail?.flightKey
        }
        println("STACK 返回序列=$seen")
        assertEquals(
            listOf("lib-album:A", "la-NAME", null),
            seen,
        )
    }

    // ── 深度上限 20：超过时丢弃最底层 ─────────────────────────────────
    @Test
    fun stackDepthCap() {
        val c = DetailController(Tab.Library)
        repeat(DetailController.MAX_DEPTH) { i ->
            assertTrue(c.open(ref(DetailType.Album, "album:$i")))
            c.settled()
        }
        assertEquals(DetailController.MAX_DEPTH, c.state.stack.size)
        assertEquals("album:0", c.state.stack.first().ref.flightKey)

        assertTrue(c.open(ref(DetailType.Album, "album:overflow")))
        c.settled()
        assertEquals(DetailController.MAX_DEPTH, c.state.stack.size)
        assertEquals("超过上限应丢弃最底层 album:0", "album:1", c.state.stack.first().ref.flightKey)
    }

    // ── A1(b)：6 层连续返回 = 进入顺序逆序，且每层滚动位置恢复 ─────────
    @Test
    fun deepStackLifoAndScrollRestore() {
        val c = DetailController(Tab.Library)
        val entries = (0 until 6).map { ref(DetailType.Album, "album:$it") }
        entries.forEachIndexed { i, e ->
            assertTrue(c.open(e))
            c.settled()
            c.updateTopScroll(i * 100)
        }
        assertEquals(5 * 100, c.state.openedScroll)

        // 连续返回：栈顶依次退回 4、3、2、1、0，每次恢复该层滚动位置。
        for (i in 4 downTo 0) {
            assertTrue(c.closeTop())
            c.onFlightSettled()
            assertEquals("album:$i", c.openedDetail?.flightKey)
            assertEquals("第 $i 层滚动位置应恢复", i * 100, c.state.openedScroll)
        }
        assertTrue(c.closeTop())
        c.onFlightSettled()
        assertNull(c.openedDetail)
    }

    // ── 偏差④：切 tab 清空所有栈，旧字段无残留 ───────────────────────
    @Test
    fun s5_tabSwitchClearsEverything() {
        val c = DetailController(Tab.Library)
        c.open(A); c.settled()
        c.open(NAME2, behind = A, returnTo = A); c.settled()

        c.switchTab(Tab.Home)
        assertEquals(closed, c.snap())
        c.switchTab(Tab.Library)
        assertEquals(closed, c.snap())
        assertNull(c.detailFor(Tab.Library))
    }

    // ── 起点锚点不存在：退出一律整体淡出 ─────────────────────────────
    @Test
    fun noOriginExitIsFadeOnly() {
        val c = DetailController(Tab.Library)
        c.open(A); c.settled()
        assertTrue(c.closeTop(hasOrigin = false))
        assertTrue("无起点必须标记整层淡出", c.state.exitFadeOnly)
        c.onFlightSettled()
        assertFalse(c.state.exitFadeOnly)
        assertEquals(closed, c.snap())
    }

    // ── 起点锚点存在（即使已滚出视野）→ 仍飞行 ───────────────────────
    @Test
    fun originExistsOffscreenStillFlies() {
        val c = DetailController(Tab.Library)
        c.open(A); c.settled()
        // 元素已被回收/滚出屏幕不是"无起点"：锚点登记还在 ⇒ hasOrigin=true ⇒ 允许飞行。
        assertTrue(c.closeTop(hasOrigin = true))
        assertFalse("锚点存在时不得退化成整层淡出", c.state.exitFadeOnly)
        c.onFlightSettled()
        assertEquals(closed, c.snap())
    }

    // ── busy 开关：默认关 = 旧时序；开启 = 受理即置位 ─────────────────
    @Test
    fun busyOnAcceptSwitch() {
        val legacy = DetailController(Tab.Library)
        assertTrue(legacy.open(A))
        assertFalse("默认关：命令受理后 busy 仍为 false（等 UI 起跑）", legacy.busy)
        legacy.setFlightBusy(true)
        assertTrue(legacy.busy)
        assertFalse("飞行中开新层应被拒", legacy.open(B))
        assertFalse("飞行中返回应被拒", legacy.closeTop())
        legacy.setFlightBusy(false)
        legacy.onFlightSettled()
        assertFalse(legacy.busy)

        val eager = DetailController(Tab.Library, busyOnAccept = true)
        assertTrue(eager.open(A))
        assertTrue("开启：受理即 busy", eager.busy)
        assertFalse("busy 期间返回被拒", eager.closeTop())
        eager.onFlightSettled()
        assertFalse(eager.busy)
        assertTrue(eager.closeTop())
    }

    // ── 派生：hiddenAnchors（进入=栈顶；退出=exitingKey） ────────────
    @Test
    fun s8_hiddenAnchorsDerived() {
        val c = DetailController(Tab.Library)
        assertTrue(c.hiddenAnchors().isEmpty())

        c.open(A)
        assertEquals(setOf(A.flightKey), c.hiddenAnchors())
        c.onFlightSettled()
        assertTrue(c.hiddenAnchors().isEmpty())

        c.closeTop()
        assertEquals(setOf(A.flightKey), c.hiddenAnchors())
        c.onFlightSettled()
        assertTrue(c.hiddenAnchors().isEmpty())

        // 栈里两层时退出：隐的是正在退出的那层，不是被露出的下层
        c.open(A); c.onFlightSettled()
        c.open(NAME2, behind = A); c.onFlightSettled()
        c.closeTop()
        assertEquals(setOf(NAME2.flightKey), c.hiddenAnchors())
        c.onFlightSettled()
        assertTrue(c.hiddenAnchors().isEmpty())
    }

    // ── 旧字段是派生视图：behind/below/returnTo = 下一层 ──────────────
    @Test
    fun legacyViewsDerived() {
        val c = DetailController(Tab.Library)
        c.open(A); c.onFlightSettled()
        assertNull(c.state.behind)
        c.open(NAME2); c.onFlightSettled()
        assertEquals(A.flightKey, c.state.behind?.flightKey)
        assertEquals(A.flightKey, c.state.returnTo?.flightKey)
        assertEquals(A.flightKey, c.state.below?.flightKey)
        assertFalse(c.state.promote)
        c.closeTop()
        assertTrue("退出会露出下层 ⇒ promote=true", c.state.promote)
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

    // ── 2026-11-17 阶段二：出现次数上限 K（默认 2；K=3 同样要过）───────

    private fun DetailController.keys() = state.stack.map { it.ref.flightKey }

    /** K=2：A→歌手1→A，返回依次 歌手1 → A → 空。 */
    @Test
    fun k2_enterArtistBackReturnsArtistThenAlbum() {
        val c = DetailController(Tab.Home)
        c.open(A); c.settled()
        c.open(NAME); c.settled()
        c.open(A); c.settled()
        assertEquals(listOf("lib-album:A", "la-NAME", "lib-album:A"), c.keys())

        assertTrue(c.closeTop()); c.settled()
        assertEquals("la-NAME", c.openedDetail?.flightKey)
        assertTrue(c.closeTop()); c.settled()
        assertEquals("lib-album:A", c.openedDetail?.flightKey)
        assertTrue(c.closeTop()); c.settled()
        assertNull("最后一层弹完应回根页", c.openedDetail)
    }

    /** K=2：交替进 A/歌手1/B，第三次点歌手1 时回到最近的歌手1，不新增层。 */
    @Test
    fun k2_alternatingSequenceRewindsToLastOccurrence() {
        val c = DetailController(Tab.Home)
        val steps = ArrayList<List<String>>()
        fun nav(r: DetailRef) { c.open(r); c.settled(); steps += c.keys() }

        nav(A)
        nav(NAME)
        nav(A)
        nav(NAME)
        nav(B)
        nav(NAME)   // 歌手1 已 2 次 → 回到最近的歌手1（丢弃其上的 B）
        nav(B)
        nav(NAME)   // 再次回到最近的歌手1
        assertEquals(
            listOf(
                listOf("lib-album:A"),
                listOf("lib-album:A", "la-NAME"),
                listOf("lib-album:A", "la-NAME", "lib-album:A"),
                listOf("lib-album:A", "la-NAME", "lib-album:A", "la-NAME"),
                listOf("lib-album:A", "la-NAME", "lib-album:A", "la-NAME", "artist-album-B"),
                listOf("lib-album:A", "la-NAME", "lib-album:A", "la-NAME"),
                listOf("lib-album:A", "la-NAME", "lib-album:A", "la-NAME", "artist-album-B"),
                listOf("lib-album:A", "la-NAME", "lib-album:A", "la-NAME"),
            ),
            steps,
        )
    }

    /** 栈顶重复忽略；回到已有层时恢复该层保存的滚动位置；超过 20 层丢最底层；切 tab 清空。 */
    @Test
    fun k2_topRepeatScrollDepthAndTabSwitch() {
        val c = DetailController(Tab.Home)
        c.open(A); c.settled()
        assertFalse("栈顶重复应忽略", c.open(A))
        assertEquals(1, c.state.stack.size)

        c.updateTopScroll(1234)
        c.open(NAME); c.settled()       // [A, N]
        c.open(A); c.settled()          // [A, N, A]（A 第 2 次）
        c.open(NAME); c.settled()       // [A, N, A, N]（N 第 2 次，未达上限仍压栈）
        c.open(B); c.settled()          // [A, N, A, N, B]
        c.open(NAME); c.settled()       // N 已出现 2 次 → 回到最近的 N，其上的 B 丢弃
        assertEquals(listOf("lib-album:A", "la-NAME", "lib-album:A", "la-NAME"), c.keys())

        // 深度上限与切标签用一条干净的栈验证（上面那条栈已有 4 层，混在一起算不清）。
        val d = DetailController(Tab.Home)
        repeat(DetailController.MAX_DEPTH) { i ->
            d.open(ref(DetailType.Album, "album:$i")); d.settled()
        }
        assertEquals(DetailController.MAX_DEPTH, d.state.stack.size)
        d.open(ref(DetailType.Album, "album:overflow")); d.settled()
        assertEquals(DetailController.MAX_DEPTH, d.state.stack.size)
        assertEquals("超上限应丢最底层", "album:1", d.state.stack.first().ref.flightKey)

        d.switchTab(Tab.Library)
        assertTrue("切 tab 清空所有栈", d.state.stacks.values.all { it.isEmpty() })
        assertNull(d.openedDetail)
    }

    /** 回到已有层时恢复它保存的滚动位置。 */
    @Test
    fun k2_returnRestoresScroll() {
        val c = DetailController(Tab.Home)
        c.open(A); c.settled()
        c.updateTopScroll(888)
        c.open(NAME); c.settled()
        c.open(A); c.settled()          // A 第二次压栈（滚动从 0 开始）
        c.updateTopScroll(99)
        assertEquals(99, c.state.openedScroll)
        c.open(NAME); c.settled()       // 歌手1 已达上限 → 回到最近的歌手1
        assertEquals("回到已有层用的是该层自己的滚动值", 0, c.state.openedScroll)
    }

    /** 从播放页进入：按**当前标签**的栈 navigate。 */
    @Test
    fun k2_playerEntryUsesCurrentTabStack() {
        val c = DetailController(Tab.Home)
        c.open(A); c.settled()
        c.switchTab(Tab.Library)
        assertNull("切标签后当前页栈为空", c.openedDetail)
        c.open(ref(DetailType.Artist, "player-artist-NAME")); c.settled()
        assertEquals(listOf("player-artist-NAME"), c.state.stack.map { it.ref.flightKey })
        assertTrue("只写当前标签的栈", c.state.stacks.getValue(Tab.Library).isNotEmpty())
    }

    /** K=3：同名实体允许出现 3 次，第 4 次才回跳（同一个规则，只换常量）。 */
    @Test
    fun k3_sameRuleWithHigherLimit() {
        val c = DetailController(Tab.Home, maxOccurrences = 3)
        c.open(A); c.settled()
        c.open(NAME); c.settled()
        c.open(A); c.settled()
        c.open(NAME); c.settled()
        c.open(A); c.settled()          // [A,N,A,N,A]
        c.open(NAME); c.settled()       // N 第 3 次（未达 3）→ 压栈
        assertEquals(
            listOf("lib-album:A", "la-NAME", "lib-album:A", "la-NAME", "lib-album:A", "la-NAME"),
            c.keys(),
        )
        c.open(B); c.settled()          // 其上加 B
        c.open(NAME); c.settled()       // N 已出现 3 次 → 回到最近的 N，丢弃 B
        assertEquals(
            listOf("lib-album:A", "la-NAME", "lib-album:A", "la-NAME", "lib-album:A", "la-NAME"),
            c.keys(),
        )
    }
}
