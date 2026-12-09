package com.liquidglass.suite.ui

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.liquidglass.suite.lockscreen.DepthCaptureService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The phone switches our Control Centre flips for real. */
enum class SystemSwitch(val label: String, val labels: List<String>) {
    Wifi("Wi-Fi", listOf("wi-fi", "wifi", "wlan")),
    Bluetooth("Bluetooth", listOf("bluetooth")),
    MobileData("Mobile data", listOf("mobile data", "cellular data", "mobile network data", "data")),
    Airplane("Aeroplane mode", listOf("airplane mode", "flight mode", "aeroplane mode", "airplane", "flight")),
    Hotspot("Hotspot", listOf("mobile hotspot", "hotspot", "personal hotspot", "wi-fi hotspot")),
    Location("Location", listOf("location", "gps")),
    DarkMode("Dark mode", listOf("dark mode", "dark theme", "night mode")),
    PowerSaving("Low Power", listOf("power saving", "battery saver", "low power mode", "power saving mode", "power mode")),
    Rotation("Rotation lock", listOf("auto rotate", "auto-rotate", "portrait", "landscape", "rotation lock", "lock rotation", "screen rotation")),
    DoNotDisturb("Do Not Disturb", listOf("do not disturb", "dnd")),
    QuickShare("Quick Share", listOf("quick share", "nearby share")),
}

/** Matching a switch in Samsung's panel by its label (pure, for tests). */
object SwitchLabels {

    /** Words that belong to a different switch with a similar name. */
    private val others = listOf("calling")

    /**
     * How well [words] (a tile's text or description, lower case) names
     * [switch]: 3 exact, 2 "label, state", 1 "label something", 0 no.
     */
    fun score(switch: SystemSwitch, words: String): Int {
        val text = words.trim().lowercase()
            .replace('\u2011', '-').replace('\u2010', '-').replace('\u00a0', ' ')
        if (text.isEmpty() || others.any { text.contains(it) }) return 0
        var best = 0
        for (label in switch.labels) {
            val s = when {
                text == label -> 3
                text.startsWith("$label,") || text.startsWith("$label.") || text.startsWith("$label\n") -> 2
                text.startsWith("$label ") -> 1
                else -> 0
            }
            if (s > best) best = s
        }
        return best
    }
}

/**
 * Android lets apps switch almost none of these. The accessibility helper
 * can: it pulls Samsung's panel down behind our Control Centre (which covers
 * it), presses the same switch there and puts the panel away again. Our
 * panel stays open, like iOS.
 */
object SystemToggles {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val busy = Mutex()

    /** True while a switch is being pressed: nothing may close Samsung's panel then. */
    @Volatile
    var pressing = false
        private set

    /** True when the switches helper is running (not available in Play Store builds). */
    fun available(): Boolean = !com.liquidglass.suite.BuildConfig.PLAY_STORE && SwitchService.instance != null

    /** When the helper last opened the phone's panel to press a switch. */
    @Volatile
    private var pressedAt = 0L

    /**
     * True for a few seconds after a press. Opening the phone's quick panel
     * covers Control Centre, which stops its activity; the panel must not
     * close itself for a stop it caused.
     */
    fun pressedRecently(): Boolean =
        android.os.SystemClock.uptimeMillis() - pressedAt < PANEL_GRACE_MS

    /** Flips [switch]; [done] gets true when it was pressed. Failures go to [HelperLog]. */
    fun press(switch: SystemSwitch, done: (Boolean) -> Unit = {}) {
        scope.launch {
            pressedAt = android.os.SystemClock.uptimeMillis()
            val ok = runCatching {
                busy.withLock {
                    pressing = true
                    try {
                        pressNow(switch)
                    } finally {
                        pressing = false
                    }
                }
            }.getOrDefault(false)
            done(ok)
        }
    }

    private suspend fun pressNow(switch: SystemSwitch): Boolean {
        val service: AccessibilityService = SwitchService.instance ?: return false
        DepthCaptureService.allowShade()
        var lastTried = ""
        var lastSeen = ""
        // Two tries: Samsung sometimes opens a half-shown panel (a header and a
        // dialog, no tiles). Closing it and opening it again gives the real
        // panel, which is what the old single try never recovered from.
        for (attempt in 0..1) {
            if (!service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)) {
                HelperLog.note(service, "${switch.name}: Android refused to open the quick panel")
                return false
            }
            val found = searchAndPress(service, switch)
            if (found.pressed) {
                HelperLog.note(service, "${switch.name}: ${found.detail}")
                delay(300L)
                closePanel(service)
                return true
            }
            lastTried = found.detail
            lastSeen = found.seen
            closePanel(service)
            if (attempt == 0) delay(300L)
        }
        // Write down what happened and what the panel showed, for the helper report.
        HelperLog.note(
            service,
            "${switch.name}: " + lastTried.ifEmpty { "not found" } +
                ". Seen: " + lastSeen.ifEmpty { "panel not readable" },
        )
        return false
    }

    private class Attempt(val pressed: Boolean, val detail: String, val seen: String)

    /** Looks for the switch in the open panel and presses it; one pass. */
    private suspend fun searchAndPress(service: AccessibilityService, switch: SystemSwitch): Attempt {
        var tried = ""
        var turnedPage = false
        var expanded = false
        val started = android.os.SystemClock.uptimeMillis()
        // The panel slides down; look for the switch as it arrives.
        delay(260L)
        while (android.os.SystemClock.uptimeMillis() - started < 4_800L) {
            val elapsed = android.os.SystemClock.uptimeMillis() - started
            val match = find(service, switch)
            if (match != null) {
                val way = press(service, switch, match)
                tried = "found \"${match.label}\" (visible=${match.node.isVisibleToUser}, " +
                    "clickable=${match.node.isClickable}) \u2192 $way"
                if (way.startsWith("ok")) return Attempt(true, tried, "")
                delay(220L)
            } else {
                // Samsung sometimes opens the shade only half way: a clock, the
                // battery and the brightness bar, no tiles at all. Open it fully
                // once before deciding the switch is not there.
                if (!expanded && elapsed > 900L && !hasTiles(service)) {
                    expanded = true
                    expandPanel(service)
                    continue
                }
                // Not on this page: turn it once, after the panel has settled.
                if (!turnedPage && elapsed > 1_300L) {
                    turnedPage = nextPage(service)
                }
                delay(110L)
            }
        }
        return Attempt(false, tried, labels(service).take(40).joinToString(" | "))
    }

    private class Match(val node: AccessibilityNodeInfo, val label: String, val score: Int)

    private fun systemRoots(service: AccessibilityService): List<AccessibilityNodeInfo> {
        val fromWindows = runCatching {
            service.windows.mapNotNull { it.root }.filter { it.packageName?.toString() == SYSTEM_UI }
        }.getOrDefault(emptyList())
        if (fromWindows.isNotEmpty()) return fromWindows
        val active = runCatching { service.rootInActiveWindow }.getOrNull()
        return if (active?.packageName?.toString() == SYSTEM_UI) listOf(active) else emptyList()
    }

    /**
     * The best node naming [switch] (score 2+) with a real tile around it.
     * Visible nodes win by a wide margin, and a label with no small clickable
     * ancestor is skipped \u2014 so the words in Samsung's own "Allow \u2026 to turn on
     * Bluetooth?" dialog (or a panel header) are never mistaken for the tile
     * and tapped at random coordinates.
     */
    private fun find(service: AccessibilityService, switch: SystemSwitch): Match? {
        val screen = screenBounds(service)
        var best: Match? = null
        var bestRank = 0
        for (root in systemRoots(service)) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.addLast(root)
            var seen = 0
            while (queue.isNotEmpty() && seen < MAX_NODES) {
                val node = queue.removeFirst()
                seen++
                // Never search a system dialog: it holds the same words but no tile.
                if (node.className?.toString()?.contains(DIALOG, ignoreCase = true) == true) continue
                val desc = node.contentDescription?.toString() ?: ""
                val text = node.text?.toString() ?: ""
                val viewId = node.viewIdResourceName
                // Panel labels are translated; resource ids are not, so an id
                // match still finds the tile on a phone that is not in English.
                val score = maxOf(
                    SwitchLabels.score(switch, desc),
                    SwitchLabels.score(switch, text),
                    SwitchIds.score(switch, viewId),
                )
                if (score >= 2) {
                    val bounds = android.graphics.Rect()
                    node.getBoundsInScreen(bounds)
                    val onScreen = !bounds.isEmpty &&
                        screen.contains(bounds.centerX(), bounds.centerY())
                    if (onScreen && tileAround(node, bounds)) {
                        val rank = score * 4 + (if (node.isVisibleToUser) VISIBLE_BONUS else 0) +
                            (if (node.isClickable) 1 else 0)
                        if (rank > bestRank) {
                            bestRank = rank
                            val label = desc.ifEmpty { text }
                                .ifEmpty { viewId?.substringAfterLast('/') ?: "" }
                            best = Match(node, label, score)
                        }
                    }
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return best
    }

    private fun screenBounds(service: AccessibilityService): android.graphics.Rect {
        val metrics = service.resources.displayMetrics
        return android.graphics.Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    /** True when [node] sits inside a clickable ancestor about the size of a tile. */
    private fun tileAround(node: AccessibilityNodeInfo, label: android.graphics.Rect): Boolean {
        val labelArea = area(label)
        var current = if (node.isClickable) node else node.parent
        var depth = 0
        while (current != null && depth < 3) {
            val canClick = current.isClickable ||
                current.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }
            if (canClick) {
                val bounds = android.graphics.Rect()
                current.getBoundsInScreen(bounds)
                val tile = area(bounds)
                return tile > 0 && tile <= labelArea * MAX_TILE_GROWTH
            }
            current = current.parent
            depth++
        }
        return false
    }

    private fun area(bounds: android.graphics.Rect): Long =
        bounds.width().toLong() * bounds.height().toLong()

    /**
     * Presses the tile exactly once: an accessibility click on the tile (or the
     * clickable around the label), and a real tap on its spot only when the
     * click was not delivered at all.
     *
     * It is never pressed twice. Samsung reports a tile's new state a moment or
     * two late (Wi-Fi has to connect first), so a state that has not moved yet
     * is not a refused press. This used to read the state after 320 ms, decide
     * the click had failed and tap the tile a second time, which switched it
     * straight back \u2014 so Wi-Fi, Bluetooth, data and DND looked like they did
     * nothing at all.
     */
    private suspend fun press(service: AccessibilityService, switch: SystemSwitch, match: Match): String {
        val before = checkedOf(match.node)
        val labelBounds = android.graphics.Rect()
        match.node.getBoundsInScreen(labelBounds)
        val labelArea = area(labelBounds)
        // The nearest clickable around the label that is a tile, not the panel.
        var tile: AccessibilityNodeInfo? = null
        var current: AccessibilityNodeInfo? = match.node
        var depth = 0
        while (current != null && depth < 5) {
            val bounds = android.graphics.Rect()
            current.getBoundsInScreen(bounds)
            // A tile, not the panel or a dialog around it.
            if (area(bounds) > labelArea * MAX_TILE_GROWTH) break
            val canClick = current.isClickable ||
                current.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }
            if (canClick && current.isEnabled) {
                tile = current
                break
            }
            current = current.parent
            depth++
        }

        // What to press, and what that press means: both decided by
        // [SwitchPress], so the press-once rule has a test of its own.
        val visible = match.node.isVisibleToUser
        val hasBounds = !labelBounds.isEmpty
        val step = SwitchPress.step(canClick = tile != null, visible = visible, hasBounds = hasBounds)
        val clicked = step == SwitchPress.Step.Click &&
            tile?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        val used = SwitchPress.afterClick(clicked, visible, hasBounds)
        if (used == SwitchPress.Step.None) {
            // Only a tap on something the user can actually see: a hidden node's
            // position belongs to a panel that is not on screen.
            return if (!visible) "click refused, tile not on screen" else "click refused, no position to tap"
        }
        val tapped = used == SwitchPress.Step.Tap
        if (tapped && !tap(service, labelBounds.exactCenterX(), labelBounds.exactCenterY())) {
            return "click and tap refused"
        }
        // Samsung may answer with a confirmation dialog ("Turn on Bluetooth?")
        // instead of flipping the tile. Press its confirm button so the switch
        // actually moves instead of looking like it did nothing.
        val dialogStarted = android.os.SystemClock.uptimeMillis()
        while (android.os.SystemClock.uptimeMillis() - dialogStarted < 600L) {
            if (confirmDialog(service)) break
            delay(120L)
        }
        val after = settle(service, switch, before)
        val how = if (tapped) "tap at ${labelBounds.centerX()},${labelBounds.centerY()}" else "click"
        return when {
            SwitchPress.result(used, before, after) == SwitchPress.Result.Failed ->
                "$how but the switch did not move (${state(before)})"
            before == null || after == null -> "ok ($how)"
            // A click the phone has not caught up with yet is still a press.
            else -> "ok ($how, ${state(before)} \u2192 ${state(after)})"
        }
    }

    /** The tile's own on/off state, when Samsung exposes one. */
    private fun checkedOf(node: AccessibilityNodeInfo?): Boolean? {
        var current = node
        var depth = 0
        while (current != null && depth < 4) {
            if (current.isCheckable) return current.isChecked
            current = current.parent
            depth++
        }
        return null
    }

    private fun state(value: Boolean?): String = when (value) {
        true -> "on"
        false -> "off"
        null -> "no state"
    }

    /**
     * Presses the confirm button of a system dialog that is blocking a switch
     * (Samsung's "Turn on Bluetooth?" prompt). Returns true when one was pressed.
     */
    private suspend fun confirmDialog(service: AccessibilityService): Boolean {
        for (root in systemRoots(service)) {
            val dialogs = mutableListOf<AccessibilityNodeInfo>()
            collectDialogs(root, dialogs)
            for (dialog in dialogs) {
                val buttons = mutableListOf<AccessibilityNodeInfo>()
                collectDialogButtons(dialog, buttons)
                val labels = buttons.map {
                    (it.text?.toString() ?: it.contentDescription?.toString() ?: "").trim()
                }
                val idx = DialogConfirm.pick(labels)
                if (idx != null) {
                    val btn = buttons[idx]
                    if (btn.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                    val b = android.graphics.Rect()
                    btn.getBoundsInScreen(b)
                    if (!b.isEmpty && tap(service, b.exactCenterX(), b.exactCenterY())) return true
                }
            }
        }
        return false
    }

    private fun collectDialogs(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        if (node.className?.toString()?.contains("Dialog", ignoreCase = true) == true) {
            out.add(node)
            return
        }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collectDialogs(it, out) }
        }
    }

    private fun collectDialogButtons(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        val canClick = node.isClickable ||
            node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }
        val label = (node.text?.toString() ?: node.contentDescription?.toString() ?: "").trim()
        if (canClick && label.isNotEmpty()) out.add(node)
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collectDialogButtons(it, out) }
        }
    }

    /**
     * Lets the panel settle after a press, then reads the same switch again.
     * Wi-Fi and Bluetooth can take a second or two to report the change, so it
     * watches for up to [SETTLE_MS] instead of reading once.
     */
    private suspend fun settle(
        service: AccessibilityService,
        switch: SystemSwitch,
        before: Boolean?,
    ): Boolean? {
        if (before == null) {
            delay(320L)
            return null
        }
        val started = android.os.SystemClock.uptimeMillis()
        var after: Boolean? = before
        while (android.os.SystemClock.uptimeMillis() - started < SETTLE_MS) {
            delay(200L)
            after = checkedOf(find(service, switch)?.node) ?: return null
            if (after != before) return after
        }
        return after
    }

    /** True when the open panel shows tiles at all (a half-open one shows none). */
    private fun hasTiles(service: AccessibilityService): Boolean {
        for (root in systemRoots(service)) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.addLast(root)
            var seen = 0
            while (queue.isNotEmpty() && seen < MAX_NODES) {
                val node = queue.removeFirst()
                seen++
                if (node.isCheckable && node.isVisibleToUser) return true
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return false
    }

    /**
     * The shade can come up half open (clock, battery, brightness bar and no
     * tiles). Asking for the settings page again expands it on most phones; a
     * swipe up inside the panel does it on the rest.
     */
    private suspend fun expandPanel(service: AccessibilityService) {
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
        if (waitForTiles(service, 900L)) return
        val screen = screenBounds(service)
        swipe(service, screen.width() / 2f, screen.height() * 0.82f, screen.height() * 0.38f)
        waitForTiles(service, 700L)
    }

    private suspend fun waitForTiles(service: AccessibilityService, timeoutMs: Long): Boolean {
        val started = android.os.SystemClock.uptimeMillis()
        while (android.os.SystemClock.uptimeMillis() - started < timeoutMs) {
            delay(120L)
            if (hasTiles(service)) return true
        }
        return false
    }

    private suspend fun tap(service: AccessibilityService, x: Float, y: Float): Boolean =
        gesture(service, x, y, x, y, 60L)

    private suspend fun swipe(
        service: AccessibilityService,
        x: Float,
        fromY: Float,
        toY: Float,
    ): Boolean = gesture(service, x, fromY, x, toY, 240L)

    /** One finger down a straight line, with our panel letting the touch through. */
    private suspend fun gesture(
        service: AccessibilityService,
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        durationMs: Long,
    ): Boolean {
        if (fromX < 0f || fromY < 0f) return false
        PanelOverlay.passTouches(true)
        return try {
            delay(60L)
            val path = android.graphics.Path().apply {
                moveTo(fromX, fromY)
                if (toX != fromX || toY != fromY) lineTo(toX, toY)
            }
            val gesture = android.accessibilityservice.GestureDescription.Builder()
                .addStroke(
                    android.accessibilityservice.GestureDescription.StrokeDescription(path, 0L, durationMs)
                )
                .build()
            val done = kotlinx.coroutines.CompletableDeferred<Boolean>()
            val sent = service.dispatchGesture(
                gesture,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: android.accessibilityservice.GestureDescription?) {
                        done.complete(true)
                    }

                    override fun onCancelled(gestureDescription: android.accessibilityservice.GestureDescription?) {
                        done.complete(false)
                    }
                },
                null,
            )
            sent && (kotlinx.coroutines.withTimeoutOrNull(1_500L) { done.await() } == true)
        } finally {
            delay(80L)
            PanelOverlay.passTouches(false)
        }
    }

    /** Every label in the phone's panel, for the report when a switch can't be found. */
    private fun labels(service: AccessibilityService): List<String> {
        val out = LinkedHashSet<String>()
        for (root in systemRoots(service)) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.addLast(root)
            var seen = 0
            while (queue.isNotEmpty() && seen < MAX_NODES) {
                val node = queue.removeFirst()
                seen++
                val text = (node.contentDescription ?: node.text)?.toString()?.trim()
                if (!text.isNullOrEmpty() && text.length < 60) out.add(text)
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return out.toList()
    }

    /** Turns the tile pages (a pager first, never the notification list). */
    private fun nextPage(service: AccessibilityService): Boolean {
        val scrollables = ArrayList<AccessibilityNodeInfo>()
        for (root in systemRoots(service)) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.addLast(root)
            var seen = 0
            while (queue.isNotEmpty() && seen < MAX_NODES) {
                val node = queue.removeFirst()
                seen++
                if (node.isScrollable) scrollables.add(node)
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.addLast(it) }
            }
        }
        val pager = scrollables.firstOrNull { it.className?.toString()?.contains("Pager", ignoreCase = true) == true }
            ?: return false
        return pager.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
    }

    private fun closePanel(service: AccessibilityService) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
    }

    private const val SYSTEM_UI = "com.android.systemui"
    private const val MAX_NODES = 1500
    /** Nodes that are not on screen still count, but visible ones win by this much. */
    private const val VISIBLE_BONUS = 40
    /** How much bigger than its label a clickable ancestor may be and still be a tile. */
    private const val MAX_TILE_GROWTH = 30L
    /** How long a tile gets to report its new state after a press. */
    private const val SETTLE_MS = 2_600L
    /** Control Centre ignores a stop it caused while the helper drives the panel. */
    private const val PANEL_GRACE_MS = 15_000L
    private const val DIALOG = "Dialog"
}
