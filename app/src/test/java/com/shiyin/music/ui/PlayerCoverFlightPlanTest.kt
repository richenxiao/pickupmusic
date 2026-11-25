package com.shiyin.music.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 播放页↔专辑页：确认没有位图时，生成封面也是可飞行的封面内容。 */
class PlayerCoverFlightPlanTest {
    @Test
    fun confirmedMissingArtworkStillFliesGeneratedCover() {
        val plan = playerCoverFlightPlan(
            hasBitmap = false,
            hasCoverTrack = true,
            hasSourceRect = true,
            hasTargetRect = true,
        )
        assertTrue(plan.canFly)
        assertTrue(plan.drawPlaceholder)
        assertFalse(plan.drawBitmap)
    }

    @Test
    fun realArtworkUsesBitmapWithoutPlaceholder() {
        val plan = playerCoverFlightPlan(true, true, true, true)
        assertTrue(plan.canFly)
        assertTrue(plan.drawBitmap)
        assertFalse(plan.drawPlaceholder)
    }

    @Test
    fun missingTrackOrGeometryCannotFly() {
        assertFalse(playerCoverFlightPlan(false, false, true, true).canFly)
        assertFalse(playerCoverFlightPlan(false, true, false, true).canFly)
        assertFalse(playerCoverFlightPlan(true, true, true, false).canFly)
    }
}
