package com.shiyin.music.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumDateResponseTest {
    private val albums = listOf(
        Triple("a", 1L, "F.T.W"),
        Triple("b", 2L, "W.T.F (Deluxe)"),
        Triple("c", 3L, "未知道"),
    )

    @Test
    fun `real response and full width json resolve against local names`() {
        val standard = AlbumDateResponse.parse(
            """{"albums":[{"name":"F.T.W","date":"2026-01-03"},{"name":"W.T.F","date":"2025-12"}]}""",
            albums,
        )
        assertEquals(mapOf("a" to "2026-01-03", "b" to "2025-12-01"), standard.datesByAlbumKey)
        assertEquals(listOf("未知道"), standard.unresolvedNames)

        val fullWidth = AlbumDateResponse.parse(
            "｛＂albums＂：[｛＂name＂：＂F.T.W＂，＂date＂：＂２０２６-０１-０３＂｝]｝",
            albums,
        )
        assertEquals("2026-01-03", fullWidth.datesByAlbumKey["a"])
    }

    @Test
    fun `invalid dates and malformed rows cannot become real release dates`() {
        assertNull(AlbumDateResponse.normalizeDate("2026-13"))
        assertNull(AlbumDateResponse.normalizeDate("2026-02-30"))
        assertNull(AlbumDateResponse.normalizeDate("2026-01-01 extra"))
        assertEquals("2024-02-29", AlbumDateResponse.normalizeDate("2024-2-29"))

        val result = AlbumDateResponse.parse(
            """{"albums":[{"name":"F.T.W","date":"2026-13"},{"name":"W.T.F"},{"name":"未知道","date":null}]}""",
            albums,
        )
        assertTrue(result.datesByAlbumKey.isEmpty())
        assertEquals(3, result.unresolvedNames.size)
    }
}
