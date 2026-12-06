package com.liquidglass.suite.launcher

import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import com.liquidglass.suite.ui.GlassPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

/** When the Focus Home Screen takes over (pure, for tests). */
object FocusRules {

    enum class Trigger(val label: String) {
        Off("Off"),
        DoNotDisturb("Do Not Disturb"),
        Schedule("Schedule"),
        Always("Always"),
    }

    fun active(trigger: Trigger, dndOn: Boolean, minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean =
        when (trigger) {
            Trigger.Off -> false
            Trigger.Always -> true
            Trigger.DoNotDisturb -> dndOn
            Trigger.Schedule -> inWindow(minuteOfDay, startMinute, endMinute)
        }

    /** start–end in minutes of the day; a window past midnight (22:00–07:00) works too. */
    fun inWindow(minute: Int, start: Int, end: Int): Boolean = when {
        start == end -> false
        start < end -> minute in start until end
        else -> minute >= start || minute < end
    }

    /** Android's Do Not Disturb (Samsung Modes like Sleep and Work switch it on too). */
    fun isDndFilter(filter: Int): Boolean =
        filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
}

/**
 * iOS 27 Focus Home Screens: a second Home Screen (its own apps, widgets,
 * folders and dock) with its own icon style and Liquid Glass level, shown
 * while Do Not Disturb is on, on a schedule, or always (to set it up).
 */
object FocusHome {

    private const val FILE = "focus_home"
    private var prefs: SharedPreferences? = null

    private val _trigger = MutableStateFlow(FocusRules.Trigger.Off)
    val trigger: StateFlow<FocusRules.Trigger> = _trigger.asStateFlow()

    private val _startHour = MutableStateFlow(9)
    val startHour: StateFlow<Int> = _startHour.asStateFlow()

    private val _endHour = MutableStateFlow(17)
    val endHour: StateFlow<Int> = _endHour.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        _trigger.value = runCatching {
            FocusRules.Trigger.valueOf(store.getString("trigger", FocusRules.Trigger.Off.name)!!)
        }.getOrDefault(FocusRules.Trigger.Off)
        _startHour.value = store.getInt("start_hour", 9)
        _endHour.value = store.getInt("end_hour", 17)
    }

    fun setTrigger(context: Context, value: FocusRules.Trigger) {
        init(context)
        _trigger.value = value
        prefs?.edit()?.putString("trigger", value.name)?.apply()
        evaluate(context)
    }

    fun setHours(context: Context, start: Int, end: Int) {
        init(context)
        _startHour.value = start.coerceIn(0, 23)
        _endHour.value = end.coerceIn(0, 23)
        prefs?.edit()?.putInt("start_hour", _startHour.value)?.putInt("end_hour", _endHour.value)?.apply()
        evaluate(context)
    }

    /** Checks the trigger and swaps Home Screens if needed. Cheap; call often. */
    fun evaluate(context: Context) {
        init(context)
        LayoutStore.init(context)
        val filter = runCatching {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).currentInterruptionFilter
        }.getOrDefault(NotificationManager.INTERRUPTION_FILTER_UNKNOWN)
        val now = Calendar.getInstance()
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val want = FocusRules.active(
            trigger = _trigger.value,
            dndOn = FocusRules.isDndFilter(filter),
            minuteOfDay = minute,
            startMinute = _startHour.value * 60,
            endMinute = _endHour.value * 60,
        )
        if (want != LayoutStore.focusLayout.value) switchTo(want)
    }

    private fun switchTo(focus: Boolean) {
        val store = prefs ?: return
        val from = if (focus) "normal" else "focus"
        val to = if (focus) "focus" else "normal"
        // Remember the look of the Home Screen being left …
        store.edit()
            .putString("icon_$from", HomePrefs.iconStyle.value.name)
            .putFloat("glass_$from", GlassPrefs.appearance.value)
            .apply()
        LayoutStore.useFocusLayout(focus)
        // … and bring back the look this one had.
        store.getString("icon_$to", null)
            ?.let { name -> runCatching { IconStyle.valueOf(name) }.getOrNull() }
            ?.let { if (it != HomePrefs.iconStyle.value) HomePrefs.setIconStyle(it) }
        if (store.contains("glass_$to")) {
            val glass = store.getFloat("glass_$to", GlassPrefs.appearance.value)
            if (glass != GlassPrefs.appearance.value) GlassPrefs.setAppearance(glass)
        }
    }
}
