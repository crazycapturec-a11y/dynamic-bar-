package com.liquidglass.suite

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps one error from taking the whole app down.
 *
 * The accessibility helper lives in this app's process. If the process ever
 * crashes, Android marks the helper as "crashed" and does not start it again,
 * although its switch still shows ON. Then the island drops under the status
 * bar and Samsung's panel opens instead of ours, until the helper is turned
 * off and on. So errors are written down (Settings shows the last one) and
 * the app keeps running instead.
 */
object CrashShield {

    private const val TAG = "CrashShield"
    private var prefs: SharedPreferences? = null
    private val recent = ArrayDeque<Long>()

    private val _last = MutableStateFlow("")

    /** The last error, short, for Settings ("" when none). */
    val last: StateFlow<String> = _last.asStateFlow()

    fun install(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences("crash_shield", Context.MODE_PRIVATE)
        prefs = store
        _last.value = store.getString(KEY, "") ?: ""
        // Debug builds keep Android's own crash behaviour: while developing (and
        // in CI smoke runs) a crash has to be loud and get a stack trace, not be
        // swallowed by the shield that exists to protect users.
        if (BuildConfig.DEBUG) return

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record(error)
            // Background threads: note the error, then let Android end the thread
            // the normal way. Swallowing these hid bugs and left half-dead threads
            // (and half-updated state) behind for no benefit.
            if (thread !== Looper.getMainLooper().thread) previous?.uncaughtException(thread, error)
        }

        // Main thread: note the error and keep the loop going, so a single bad tap
        // handler does not take the island and its accessibility helpers down with
        // it (Android then refuses to restart a helper whose process crashed).
        // Anything the loop cannot survive is rethrown after [tooMany], which
        // hands control back to Android.
        Handler(Looper.getMainLooper()).post {
            while (true) {
                try {
                    Looper.loop()
                } catch (error: Throwable) {
                    record(error)
                    // The same error every frame would only freeze the screen: give up then.
                    if (tooMany()) throw error
                }
            }
        }
    }

    fun clear() {
        prefs?.edit()?.remove(KEY)?.apply()
        _last.value = ""
    }

    private fun record(error: Throwable) {
        Log.e(TAG, "Caught", error)
        val frames = error.stackTrace.take(6).joinToString("\n") { "  at ${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
        val cause = error.cause?.let { "\nCaused by ${it.javaClass.simpleName}: ${it.message}" } ?: ""
        val text = "${java.text.DateFormat.getDateTimeInstance().format(java.util.Date())}\n" +
            "${error.javaClass.simpleName}: ${error.message}\n$frames$cause"
        _last.value = text
        prefs?.edit()?.putString(KEY, text)?.apply()
    }

    private fun tooMany(): Boolean {
        val now = SystemClock.uptimeMillis()
        recent.addLast(now)
        while (recent.isNotEmpty() && now - recent.first() > 10_000L) recent.removeFirst()
        return recent.size > 25
    }

    private const val KEY = "last"
}
