package com.shiyin.music.data.stats

import com.shiyin.music.data.db.ListeningDaySliceEntity
import com.shiyin.music.data.db.PlayEventEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ListeningOverviewTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test fun `2026 is complete in 53 Monday-first columns`() {
        val grid = yearGrid(2026)
        assertEquals(53, grid.size)
        assertEquals(365, grid.flatten().count { it != null })
        assertEquals(LocalDate.of(2026, 1, 1), grid[0][3])
        assertEquals(LocalDate.of(2026, 12, 31), grid[52][3])
        assertTrue(grid[0].take(3).all { it == null })
        assertTrue(grid[52].takeLast(3).all { it == null })
    }

    @Test fun `fixed heat levels use minutes not play count`() {
        assertEquals(0, heatLevel(0))
        assertEquals(1, heatLevel(1))
        assertEquals(1, heatLevel(29 * 60_000L))
        assertEquals(2, heatLevel(30 * 60_000L))
        assertEquals(3, heatLevel(60 * 60_000L))
        assertEquals(4, heatLevel(120 * 60_000L))
    }

    @Test fun `listening across midnight is split without doubling`() {
        val end = LocalDate.of(2026, 11, 28).atStartOfDay(zone).toInstant().toEpochMilli() + 10 * 60_000L
        val parts = intervalDaySlices(ListeningInterval(end - 25 * 60_000L, 25 * 60_000L), zone)
        assertEquals(15 * 60_000L, parts[LocalDate.of(2026, 11, 27)])
        assertEquals(10 * 60_000L, parts[LocalDate.of(2026, 11, 28)])
        assertEquals(25 * 60_000L, parts.values.sum())
    }

    @Test fun `today week month use actual local calendar boundaries`() {
        val now = LocalDate.of(2026, 11, 29).atStartOfDay(zone).toInstant().toEpochMilli() + 3600_000L
        fun slice(day: Int, ms: Long) = ListeningDaySliceEntity(1, day, ms, 0)
        val result = buildListeningOverview(
            listOf(slice(20261129, 20_000L), slice(20261128, 40_000L), slice(20261122, 50_000L), slice(20261031, 60_000L)),
            emptyList(), now, zone, emptyList(), { null }, { false }, { null },
        )
        assertEquals(20_000L, result.todayMs)
        assertEquals(60_000L, result.weekMs)
        assertEquals(110_000L, result.monthMs)
    }

    @Test fun `legacy seconds remain exact when milliseconds are absent`() {
        val event = PlayEventEntity(mediaId = 1, playedAt = 0, durationSec = 180, playedSec = 37)
        assertEquals(37_000L, playedMillis(event))
    }
}
