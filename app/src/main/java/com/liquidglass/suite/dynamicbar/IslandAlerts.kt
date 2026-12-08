package com.liquidglass.suite.dynamicbar

/**
 * iOS presents some events by popping the island open on its own for a moment
 * before it settles into the small split pill: the silent switch, charging,
 * AirPods, a new notification (in apps like this one), a finished timer.
 *
 * Kept free of Compose so the rules can be unit tested.
 */
internal enum class AlertStyle {
    /** Wider and a little taller pill, icon on the left of the camera, label on the right. */
    Wide,

    /** The island opens into a card. */
    Card,
}

internal data class IslandAlert(
    /** A new key means a new alert; the same key keeps the one that is up. */
    val key: String,
    val style: AlertStyle,
    val durationMs: Long,
    /** Shake side to side when it appears, like the iOS alarm / timer and low battery. */
    val shake: Boolean = false,
    /** Updates on live HUD steps (volume / brightness) to refresh the hide timer without re-animating. */
    val pulse: String = "",
)

/**
 * [noticeMs] = Settings → Notification time (null: until tapped), [systemMs] =
 * the same choice for system pills, which always go away by themselves.
 */
internal fun alertFor(
    content: IslandContent,
    noticeMs: Long? = NOTICE_ALERT_MS,
    systemMs: Long = WIDE_ALERT_MS,
): IslandAlert? = when (content) {
    is IslandContent.Notice -> IslandAlert(
        key = "notice:" + (content.key ?: "${content.app}|${content.title}|${content.body}"),
        style = AlertStyle.Card,
        durationMs = noticeMs ?: UNTIL_TAPPED_MS,
    )

    is IslandContent.Status -> when (content.kind) {
        StatusKind.TimerDone -> IslandAlert("status:TimerDone", AlertStyle.Card, TIMER_DONE_ALERT_MS, shake = true)
        StatusKind.LowBattery -> IslandAlert("status:LowBattery", AlertStyle.Wide, systemMs, shake = true)
        StatusKind.Volume, StatusKind.Brightness ->
            IslandAlert("status:${content.kind.name}", AlertStyle.Wide, HUD_ALERT_MS, pulse = content.detail)
        // A security code opens as a card with its Copy button.
        StatusKind.Code -> if (content.action == StatusAction.CopyCode) {
            IslandAlert("status:Code:${content.title}", AlertStyle.Card, maxOf(CODE_ALERT_MS, systemMs))
        } else {
            // Already copied: just the small pill.
            IslandAlert("status:Code:${content.title}", AlertStyle.Wide, systemMs)
        }
        // Buds / speaker connected: the island opens with the last song and a Play button.
        StatusKind.Headset -> if (content.action == StatusAction.PlayMusic) {
            IslandAlert("status:suggest:${content.title}", AlertStyle.Card, maxOf(SUGGEST_ALERT_MS, systemMs))
        } else {
            IslandAlert("status:Headset:${content.title}", AlertStyle.Wide, maxOf(HEADSET_ALERT_MS, systemMs))
        }
        // Tap-to-pay and Find My open as a card with the tick / the details.
        StatusKind.Payment, StatusKind.FindMy ->
            IslandAlert("status:${content.kind.name}:${content.title}:${content.detail}", AlertStyle.Card, maxOf(PAY_ALERT_MS, systemMs))
        else -> IslandAlert("status:${content.kind.name}:${content.title}", AlertStyle.Wide, systemMs)
    }

    // Plugging in alerts once; becoming full alerts once more. Percent changes do not.
    // The plug-in time is part of the key, so the island can tell a new plug-in
    // from the same one coming back (it never replays an alert it already played).
    is IslandContent.Charging -> IslandAlert(
        key = when {
            content.full -> "charging:full:"
            content.paused -> "charging:paused:"
            else -> "charging:"
        } + content.since,
        style = AlertStyle.Wide,
        durationMs = content.alertMs,
    )

    // A ride or delivery opens into its card when it starts, like an iOS Live Activity.
    is IslandContent.Live -> when (content.kind) {
        LiveKind.Ride, LiveKind.Delivery, LiveKind.Update, LiveKind.Flight, LiveKind.Transfer ->
            IslandAlert("live:start:${content.key}", AlertStyle.Card, LIVE_ALERT_MS)
        // Recording starts as the wider pill with the red dot, like the iPhone.
        LiveKind.Recording -> IslandAlert("live:start:${content.key}", AlertStyle.Wide, WIDE_ALERT_MS)
        else -> null
    }

    IslandContent.Idle,
    is IslandContent.Music,
    is IslandContent.Call,
    is IslandContent.Timer,
    is IslandContent.Stopwatch,
    -> null
}

/** "15% left — plug in soon" → 15. */
internal fun leadingPercent(text: String): Int? =
    Regex("""^\s*(\d{1,3})\s*%""").find(text)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 100)

internal const val NOTICE_ALERT_MS = 3_800L
/** "Until I tap": a day, i.e. until the notice is tapped or removed. */
internal const val UNTIL_TAPPED_MS = 86_400_000L
internal const val CODE_ALERT_MS = 8_000L
internal const val COPIED_ALERT_MS = 2_800L
internal const val WIDE_ALERT_MS = 3_000L
internal const val HUD_ALERT_MS = 1_700L
internal const val TIMER_DONE_ALERT_MS = 12_000L
internal const val SUGGEST_ALERT_MS = 7_000L
internal const val LIVE_ALERT_MS = 4_000L
internal const val PAY_ALERT_MS = 3_200L
/** Long enough for the buds to report their charge. */
internal const val HEADSET_ALERT_MS = 4_800L
