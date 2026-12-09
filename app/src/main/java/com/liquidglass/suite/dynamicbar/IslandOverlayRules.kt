package com.liquidglass.suite.dynamicbar

/**
 * Pure decision rules for overlay window lifecycle & top-edge strip layout,
 * kept free of Android [WindowManager] types so unit tests can verify them.
 */
internal object IslandOverlayRules {

    data class RebuildDecision(
        val rebuild: Boolean,
        val resetRetries: Boolean,
        val consumeRetry: Boolean,
        val reason: String,
    )

    /**
     * Decides whether [IslandService] must detach and re-attach its overlay
     * when the accessibility helper connects, disconnects, or rebounds.
     *
     * Comparing against the window type & host actually used by `attachOverlay()`
     * avoids the start-up race where the helper binds after `attachOverlay()`
     * ran as an app overlay but before the collector started.
     */
    fun decideRebuild(
        attachedType: Int,
        typeAccessibility: Int,
        typeAppOverlay: Int,
        hasHost: Boolean,
        hostChanged: Boolean,
        fixedWidth: Boolean,
        steadyRetries: Int,
        maxSteadyRetries: Int,
    ): RebuildDecision {
        if (attachedType == 0) {
            return RebuildDecision(rebuild = false, resetRetries = false, consumeRetry = false, reason = "")
        }
        val wantType = if (hasHost) typeAccessibility else typeAppOverlay
        return when {
            attachedType != wantType && hasHost -> RebuildDecision(
                rebuild = true,
                resetRetries = true,
                consumeRetry = false,
                reason = "helper connected: rebuild as steady window",
            )
            attachedType != wantType -> RebuildDecision(
                rebuild = true,
                resetRetries = true,
                consumeRetry = false,
                reason = "helper gone: rebuild as app overlay",
            )
            hasHost && hostChanged -> RebuildDecision(
                rebuild = true,
                resetRetries = true,
                consumeRetry = false,
                reason = "helper rebound: refresh overlay above strips",
            )
            hasHost && !fixedWidth && steadyRetries < maxSteadyRetries -> RebuildDecision(
                rebuild = true,
                resetRetries = false,
                consumeRetry = true,
                reason = "helper bound but island not steady: rebuild",
            )
            else -> RebuildDecision(rebuild = false, resetRetries = false, consumeRetry = false, reason = "")
        }
    }
}

/**
 * Computes the left and right widths for the top-edge pull strips so they
 * leave a clear gap over the Dynamic Island while active in portrait mode.
 */
internal object EdgeStripLayout {

    data class Widths(val leftWidth: Int, val rightWidth: Int)

    fun widths(
        screenWidth: Int,
        islandRunning: Boolean,
        landscape: Boolean,
        anchorCenterX: Int,
        islandRestingWidthPx: Int,
        gapSlackPx: Int,
        minStripPx: Int,
    ): Widths {
        if (screenWidth <= 0) return Widths(0, 0)
        if (!islandRunning || landscape) {
            val half = screenWidth / 2
            return Widths(half, screenWidth - half)
        }
        val gapHalf = (islandRestingWidthPx / 2 + gapSlackPx).coerceAtLeast(0)
        val min = minStripPx.coerceIn(0, screenWidth / 3)
        val maxSide = screenWidth / 2
        val left = (anchorCenterX - gapHalf).coerceIn(min, maxSide)
        val right = (screenWidth - (anchorCenterX + gapHalf)).coerceIn(min, maxSide)
        return Widths(left, right)
    }
}
