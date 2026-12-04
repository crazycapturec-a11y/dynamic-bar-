package com.liquidglass.suite.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: ImageBitmap?,
) {
    val key: String get() = "$packageName/$activityName"
}

data class Folder(val id: String, val name: String, val keys: List<String>)

sealed interface HomeItem {
    data class AppItem(val app: AppEntry) : HomeItem
    data class FolderItem(val folder: Folder) : HomeItem
}

enum class IconStyle { Glass, Original, Tinted }

/** Every launchable app on the device, loaded off the main thread. */
object AppRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private var started = false

    fun load(context: Context) {
        if (started) return
        started = true
        val appContext = context.applicationContext

        scope.launch {
            val pm = appContext.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
            val seen = HashSet<String>()

            val entries = resolved.asSequence()
                .filter { seen.add(it.activityInfo.packageName) }
                .map { info ->
                    val icon = runCatching {
                        info.loadIcon(pm).toBitmap(144, 144).asImageBitmap()
                    }.getOrNull()
                    AppEntry(
                        packageName = info.activityInfo.packageName,
                        activityName = info.activityInfo.name,
                        label = info.loadLabel(pm).toString(),
                        icon = icon,
                    )
                }
                .sortedBy { it.label.lowercase() }
                .toList()

            _apps.value = entries
        }
    }

    fun launch(context: Context, entry: AppEntry) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(entry.packageName, entry.activityName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { context.startActivity(intent) }
    }

    /** Opens an app by package name, used when a notification has no tap action. */
    fun launchPackage(context: Context, packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent != null) runCatching { context.startActivity(intent) }
    }
}

/** Folders and dock, persisted as JSON. Nothing leaves the device. */
object LayoutStore {

    private const val FILE = "home_layout"

    private var prefs: android.content.SharedPreferences? = null

    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()

    private val _dock = MutableStateFlow<List<String>>(emptyList())
    val dock: StateFlow<List<String>> = _dock.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store

        _folders.value = runCatching {
            val raw = store.getString("folders", null) ?: return@runCatching emptyList<Folder>()
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                val keys = item.getJSONArray("keys")
                Folder(
                    id = item.getString("id"),
                    name = item.getString("name"),
                    keys = (0 until keys.length()).map { keys.getString(it) },
                )
            }
        }.getOrDefault(emptyList())

        _dock.value = runCatching {
            val raw = store.getString("dock", null) ?: return@runCatching emptyList<String>()
            val array = JSONArray(raw)
            (0 until array.length()).map { array.getString(it) }
        }.getOrDefault(emptyList())
    }

    private fun save() {
        val store = prefs ?: return
        val foldersJson = JSONArray()
        _folders.value.forEach { folder ->
            foldersJson.put(
                JSONObject()
                    .put("id", folder.id)
                    .put("name", folder.name)
                    .put("keys", JSONArray(folder.keys))
            )
        }
        store.edit()
            .putString("folders", foldersJson.toString())
            .putString("dock", JSONArray(_dock.value).toString())
            .apply()
    }

    fun setDock(keys: List<String>) {
        _dock.value = keys.distinct().take(4)
        save()
    }

    fun pin(key: String) {
        if (_dock.value.size < 4 && key !in _dock.value) setDock(_dock.value + key)
    }

    fun unpin(key: String) {
        setDock(_dock.value - key)
    }

    fun createFolder(name: String, key: String) {
        val id = "f" + System.currentTimeMillis()
        _folders.value = _folders.value.map { it.copy(keys = it.keys - key) } +
            Folder(id, name, listOf(key))
        save()
    }

    fun addToFolder(key: String, folderId: String) {
        _folders.value = _folders.value.map { folder ->
            if (folder.id == folderId) {
                folder.copy(keys = (folder.keys + key).distinct())
            } else {
                folder.copy(keys = folder.keys - key)
            }
        }
        save()
    }

    fun removeFromFolder(key: String, folderId: String) {
        _folders.value = _folders.value.mapNotNull { folder ->
            if (folder.id != folderId) {
                folder
            } else {
                val keys = folder.keys - key
                if (keys.isEmpty()) null else folder.copy(keys = keys)
            }
        }
        save()
    }

    fun deleteFolder(folderId: String) {
        _folders.value = _folders.value.filterNot { it.id == folderId }
        save()
    }
}

/** Icon style choice for the home screen. */
object HomePrefs {

    private const val FILE = "home_prefs"

    private var prefs: android.content.SharedPreferences? = null

    private val _iconStyle = MutableStateFlow(IconStyle.Glass)
    val iconStyle: StateFlow<IconStyle> = _iconStyle.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        _iconStyle.value = runCatching {
            IconStyle.valueOf(store.getString("icon_style", IconStyle.Glass.name)!!)
        }.getOrDefault(IconStyle.Glass)
    }

    fun setIconStyle(style: IconStyle) {
        _iconStyle.value = style
        prefs?.edit()?.putString("icon_style", style.name)?.apply()
    }
}
