package com.shiyin.music.ui

data class PlayerCoverFlightPlan(
    val canFly: Boolean,
    val drawBitmap: Boolean,
    val drawPlaceholder: Boolean,
)

/** 无位图不是无封面：已确认缺图的专辑仍有稳定的调色板与首字。 */
internal fun playerCoverFlightPlan(
    hasBitmap: Boolean,
    hasCoverTrack: Boolean,
    hasSourceRect: Boolean,
    hasTargetRect: Boolean,
): PlayerCoverFlightPlan {
    val canFly = hasCoverTrack && hasSourceRect && hasTargetRect
    return PlayerCoverFlightPlan(
        canFly = canFly,
        drawBitmap = canFly && hasBitmap,
        drawPlaceholder = canFly && !hasBitmap,
    )
}
