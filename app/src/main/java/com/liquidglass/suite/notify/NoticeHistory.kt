package com.liquidglass.suite.notify

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Notification History: the last [HistoryRules.MAX] notifications, kept on the
 * phone only (app private storage), so a dismissed message can be read again.
 */
object NoticeHistory {
    private val _items = MutableStateFlow<List<HistoryItem>>(emptyList())
    val items: StateFlow<List<HistoryItem>> = _items.asStateFlow()

    private var file: File? = null
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null

    fun load(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "notice_history.json")
        file = f
        io.launch {
            val loaded = runCatching {
                if (!f.exists()) return@runCatching emptyList()
                val array = JSONArray(f.readText())
                List(array.length()) { i ->
                    val o = array.getJSONObject(i)
                    HistoryItem(
                        key = o.optString("k"),
                        packageName = o.optString("p"),
                        app = o.optString("a"),
                        title = o.optString("t"),
                        body = o.optString("b"),
                        postedAt = o.optLong("w"),
                    )
                }
            }.getOrDefault(emptyList())
            // Anything recorded while loading stays on top.
            _items.value = (_items.value + loaded).distinctBy { it.key + "|" + it.title + "|" + it.body }.take(HistoryRules.MAX)
        }
    }

    fun record(item: HistoryItem) {
        if (!SmartPrefs.history.value) return
        val next = HistoryRules.add(_items.value, item)
        if (next === _items.value) return
        _items.value = next
        scheduleSave()
    }

    fun clear() {
        _items.value = emptyList()
        scheduleSave()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = io.launch {
            delay(1_500L)
            val f = file ?: return@launch
            val array = JSONArray()
            _items.value.forEach {
                array.put(
                    JSONObject()
                        .put("k", it.key).put("p", it.packageName).put("a", it.app)
                        .put("t", it.title).put("b", it.body).put("w", it.postedAt)
                )
            }
            runCatching { f.writeText(array.toString()) }
        }
    }
}
