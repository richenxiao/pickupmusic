package com.shiyin.music.ui.detail.state

import com.shiyin.music.Tab
import com.shiyin.music.ui.DetailRef
import com.shiyin.music.ui.DetailType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-09 导航层级修复（任务 E）红灯先行。
 *
 * 现象：歌手页 A → 播放页 → 点同一个歌手名 A → 再返回，要按两次才退出。
 * 根因假设：同实体（type+id）相邻压了两层（入口不同 => flightKey 不同），
 * 一次 closeTop 只弹掉顶层，把底下同实体的那一层"升位"上来，画面看起来没动。
 *
 * 目标语义：一次返回必须离开"当前这一页"；相邻的同实体层应一并收起。
 * 但 A→B→A 这种**不相邻**的重复必须保留（返回应回到 B）。
 */
class DetailControllerSameEntityCloseTest {

    private fun ref(type: DetailType, id: String, flightKey: String) =
        DetailRef(type, id, flightKey, Tab.Library)

    private val artistFromAlbum = ref(DetailType.Artist, "X", "album-artist-X")
    private val artistFromPlayer = ref(DetailType.Artist, "X", "player-artist-X")
    private val albumA = ref(DetailType.Album, "album:A", "lib-album:A")
    private val artistB = ref(DetailType.Artist, "Y", "album-artist-Y")

    @Test
    fun oneBackLeavesTheArtistPageEvenWhenSameArtistWasPushedTwice() {
        val c = DetailController(Tab.Library)
        assertTrue(c.open(artistFromAlbum))
        c.onFlightSettled()
        assertTrue(c.open(artistFromPlayer))
        c.onFlightSettled()
        assertEquals(2, c.state.stack.size)

        assertTrue(c.closeTop())
        c.onFlightSettled()

        // 一次返回应退出这张歌手页（栈空，回到底下的专辑/根页），
        // 而不是把同一实体的另一层升位上来（那就是"第一次返回没反应"）。
        assertNull(c.state.opened)
        assertTrue(c.state.stack.isEmpty())
    }

    @Test
    fun threeAdjacentCopiesCollapseInOneBack() {
        val c = DetailController(Tab.Library)
        assertTrue(c.open(artistFromAlbum)); c.onFlightSettled()
        assertTrue(c.open(artistFromPlayer)); c.onFlightSettled()
        assertTrue(c.open(ref(DetailType.Artist, "X", "direct-artist-X"))); c.onFlightSettled()
        assertEquals(3, c.state.stack.size)

        assertTrue(c.closeTop())
        c.onFlightSettled()
        assertNull(c.state.opened)
    }

    @Test
    fun replaceTopEntryKeepsSingleLayerAndSwitchesFlightKey() {
        val c = DetailController(Tab.Library)
        assertTrue(c.open(artistFromAlbum)); c.onFlightSettled()
        c.replaceTopEntry(
            DetailController.Entry(artistFromPlayer, originKey = "player-artist-X"),
        )
        c.onFlightSettled()
        // 同实体原地换实例：层数仍为 1，flightKey 指到播放页入口，起点锚点也换了。
        assertEquals(1, c.state.stack.size)
        assertEquals("player-artist-X", c.state.opened?.flightKey)
        assertEquals("player-artist-X", c.state.stack.last().originKey)
    }

    @Test
    fun differentEntitiesAreNotCollapsed() {
        val c = DetailController(Tab.Library)
        assertTrue(c.open(albumA)); c.onFlightSettled()
        assertTrue(c.open(artistB)); c.onFlightSettled()

        assertTrue(c.closeTop())
        c.onFlightSettled()

        // 专辑→歌手：返回应回到专辑，不能被收起。
        assertEquals(albumA.id, c.state.opened?.id)
        assertEquals(1, c.state.stack.size)
    }

    @Test
    fun nonAdjacentRepeatKeepsHistory() {
        val c = DetailController(Tab.Library)
        assertTrue(c.open(artistFromAlbum)); c.onFlightSettled()
        assertTrue(c.open(albumA)); c.onFlightSettled()
        assertTrue(c.open(artistFromPlayer)); c.onFlightSettled()

        // [歌手X, 专辑A, 歌手X(player)]：重复不相邻，必须保留历史，返回回到专辑 A。
        assertEquals(3, c.state.stack.size)
        assertTrue(c.closeTop())
        c.onFlightSettled()
        assertEquals(albumA.id, c.state.opened?.id)
    }
}
