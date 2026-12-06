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

    /** True when the switches helper is running. */
    fun available(): Boolean = SwitchService.instance != null

    /** Flips [switch]; [done] gets true when it was pressed. Failures go to [HelperLog]. */
    fun press(switch: SystemSwitch, done: (Boolean) -> Unit = {}) {
        scope.launch {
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
        if (!service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)) {
            HelperLog.note(service, "${switch.name}: Android refused to open the quick panel")
            return false
        }
        var pressed = false
        var sawPanel = false
        try {
            // The panel slides down; look for the switch as it arrives, turning
            // its pages if the switch is further along.
            for (attempt in 0 until 24) {
                delay(if (attempt == 0) 220L else 90L)
                if (!sawPanel) sawPanel = systemRoots(service).isNotEmpty()
                val node = find(service, switch)
                if (node != null && bestScore >= 2) {
                    pressed = click(node)
                    if (pressed) break
                }
                if (attempt == 10 || attempt == 16) nextPage(service)
            }
            if (pressed) {
                delay(260L)
            } else {
                // Write down what the panel showed, for the helper report.
                val seen = if (sawPanel) labels(service).take(40).joinToString(" | ") else "panel not readable"
                HelperLog.note(service, "${switch.name}: not found. Seen: $seen")
            }
        } finally {
            closePanel(service)
        }
        return pressed
    }

    private fun systemRoots(service: AccessibilityService): List<AccessibilityNodeInfo> {
        val fromWindows = runCatching {
            service.windows.mapNotNull { it.root }.filter { it.packageName?.toString() == SYSTEM_UI }
        }.getOrDefault(emptyList())
        if (fromWindows.isNotEmpty()) return fromWindows
        val active = runCatching { service.rootInActiveWindow }.getOrNull()
        return if (active?.packageName?.toString() == SYSTEM_UI) listOf(active) else emptyList()
    }

    /** How well the last [find] matched (see [SwitchLabels.score]). */
    private var bestScore = 0

    private fun find(service: AccessibilityService, switch: SystemSwitch): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        bestScore = 0
        for (root in systemRoots(service)) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.addLast(root)
            var seen = 0
            while (queue.isNotEmpty() && seen < MAX_NODES) {
                val node = queue.removeFirst()
                seen++
                if (node.isVisibleToUser) {
                    val score = maxOf(
                        SwitchLabels.score(switch, node.contentDescription?.toString() ?: ""),
                        SwitchLabels.score(switch, node.text?.toString() ?: ""),
                    )
                    if (score > bestScore) {
                        best = node
                        bestScore = score
                        if (score == 3 && node.isClickable) return node
                    }
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return best
    }

    /** Clicks the node, or the nearest parent that takes clicks (the tile around a label). */
    private fun click(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable && current.isEnabled) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
            depth++
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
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

    private fun nextPage(service: AccessibilityService) {
        for (root in systemRoots(service)) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.addLast(root)
            var seen = 0
            while (queue.isNotEmpty() && seen < MAX_NODES) {
                val node = queue.removeFirst()
                seen++
                if (node.isScrollable && node.isVisibleToUser &&
                    node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                ) {
                    return
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.addLast(it) }
            }
        }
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
}
