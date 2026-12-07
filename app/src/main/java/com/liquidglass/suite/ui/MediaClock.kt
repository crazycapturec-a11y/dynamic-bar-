package com.liquidglass.suite.ui

/**
 * A track position or remaining time as "m:ss", for the media card and the
 * expanded player in Control Centre.
 *
 * Split out of ControlCenter.kt so it can be unit tested without Compose, and
 * so the two call sites there keep one definition. Negative input (a position
 * briefly ahead of a stale duration) reads as "0:00" instead of "-0:01".
 */
internal fun clockText(ms: Long): String {
    val seconds = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
