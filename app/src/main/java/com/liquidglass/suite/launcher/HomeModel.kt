package com.liquidglass.suite.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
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

data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: ImageBitmap?,
    /** Our iPhone-style drawing for this app, when it is a built-in app. */
    val ios: IosGlyph? = null,
) {
    val key: String get() = "$packageName/$activityName"
}

data class Folder(val id: String, val name: String, val keys: List<String>)

sealed interface HomeItem {
    data class AppItem(val app: AppEntry) : HomeItem
    data class FolderItem(val folder: Folder) : HomeItem
    data class WidgetItem(val widget: HomeWidget) : HomeItem
}

enum class IconStyle {
    Glass, Clear, Original, Tinted,

    /** iOS 27 Light: milky white glass tiles with dark glyphs. */
    Light,

    /** iOS 27 Dark: the app's colours on a dark tile. */
    Dark,
}

/**
 * Every launchable app on the device, loaded off the main thread and reloaded
 * whenever a package is installed, removed, updated or (un)suspended.
 */
object AppRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private var started = false
    private var reloadJob: Job? = null

    private val packageWatcher = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) = reload()
        override fun onPackageAdded(packageName: String?, user: UserHandle?) = reload()
        override fun onPackageChanged(packageName: String?, user: UserHandle?) = reload()
        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = reload()
        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = reload()
    }

    private var appContext: Context? = null

    @Synchronized
    fun load(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        appContext = app
        runCatching {
            app.getSystemService(LauncherApps::class.java)
                ?.registerCallback(packageWatcher, Handler(Looper.getMainLooper()))
        }
        reload()
    }

    private fun reload() {
        val context = appContext ?: return
        reloadJob?.cancel()
        reloadJob = scope.launch {
            // Installs often fire several callbacks in a row; settle first.
            delay(RELOAD_DEBOUNCE_MS)
            _apps.value = query(context)
        }
    }

    private fun query(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        val seen = HashSet<String>()
        val iphone = HomePrefs.iosIcons.value
        val roles = if (iphone) runCatching { IosIcons.roles(context) }.getOrDefault(IosIcons.byPackage) else emptyMap()
        val drawn = HashMap<IosGlyph, ImageBitmap>()

        return resolved.asSequence()
            // One entry per launcher activity: apps with two entries keep both.
            .filter { seen.add("${it.activityInfo.packageName}/${it.activityInfo.name}") }
            .map { info ->
                val pkg = info.activityInfo.packageName
                val ios = roles[pkg]
                val label = info.loadLabel(pm).toString()
                val icon = if (ios != null) {
                    runCatching { drawn.getOrPut(ios) { IosIcons.render(ios).asImageBitmap() } }.getOrNull()
                } else {
                    runCatching {
                        val drawable = info.loadIcon(pm)
                        (if (iphone) fullTile(drawable) else null) ?: drawable.toBitmap(144, 144)
                    }.getOrNull()?.asImageBitmap()
                }
                AppEntry(
                    packageName = pkg,
                    activityName = info.activityInfo.name,
                    label = if (ios != null) IosIcons.name(pkg, label) else label,
                    icon = icon,
                    ios = ios,
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    private const val RELOAD_DEBOUNCE_MS = 300L

    /** Loads the apps again (after the iPhone icons switch changes). */
    fun refresh() {
        synchronized(this) { glyphs.clear() }
        reload()
    }

    /**
     * Another app's icon filling the whole iOS rounded square: adaptive icons
     * without the phone's own mask shape, older icons on a white tile when
     * they have see-through corners.
     */
    private fun fullTile(drawable: android.graphics.drawable.Drawable): android.graphics.Bitmap? {
        val size = 144
        val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        if (drawable is android.graphics.drawable.AdaptiveIconDrawable) {
            // Adaptive layers are 108 units with the visible 72 in the middle.
            val pad = size / 4
            drawable.background?.let { it.setBounds(-pad, -pad, size + pad, size + pad); it.draw(canvas) }
            drawable.foreground?.let { it.setBounds(-pad, -pad, size + pad, size + pad); it.draw(canvas) }
            return bitmap
        }
        val plain = drawable.toBitmap(size, size)
        val corner = (size * 0.06f).toInt()
        val seeThrough = android.graphics.Color.alpha(plain.getPixel(corner, corner)) < 40 ||
            android.graphics.Color.alpha(plain.getPixel(size - 1 - corner, size - 1 - corner)) < 40
        if (!seeThrough) return plain
        canvas.drawColor(android.graphics.Color.WHITE)
        val inset = size * 0.14f
        canvas.drawBitmap(
            plain,
            null,
            android.graphics.RectF(inset, inset, size - inset, size - inset),
            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG),
        )
        return bitmap
    }

    /* ---------------- Clear icons ---------------- */

    private val glyphs = HashMap<String, ImageBitmap?>()

    @Synchronized
    fun hasGlyph(key: String): Boolean = glyphs.containsKey(key)

    @Synchronized
    fun cachedGlyph(key: String): ImageBitmap? = glyphs[key]

    /** White-able glyph of an app for Clear icons (call off the main thread). */
    fun glyph(context: Context, entry: AppEntry): ImageBitmap? {
        if (hasGlyph(entry.key)) return cachedGlyph(entry.key)
        entry.ios?.let { ios ->
            val bitmap = runCatching { IosIcons.renderMono(ios).asImageBitmap() }.getOrNull()
            synchronized(this) { glyphs[entry.key] = bitmap }
            return bitmap
        }
        val drawable = runCatching {
            context.packageManager.getActivityIcon(ComponentName(entry.packageName, entry.activityName))
        }.getOrNull()
        val bitmap = drawable?.let { renderGlyph(it) }
        synchronized(this) { glyphs[entry.key] = bitmap }
        return bitmap
    }

    private fun renderGlyph(drawable: android.graphics.drawable.Drawable): ImageBitmap? = runCatching {
        if (drawable !is android.graphics.drawable.AdaptiveIconDrawable) return null
        val themed = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            drawable.monochrome
        } else {
            null
        }
        val layer = themed ?: drawable.foreground ?: return null
        val size = GLYPH_PX
        // Adaptive layers are 108 units with the visible 72 in the middle.
        val pad = size / 4
        val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        layer.setBounds(-pad, -pad, size + pad, size + pad)
        layer.draw(canvas)
        bitmap.asImageBitmap()
    }.getOrNull()

    private const val GLYPH_PX = 112

    fun launch(context: Context, entry: AppEntry) {
        HomePrefs.recordLaunch(entry.key)
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(entry.packageName, entry.activityName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        // iOS zoom: the app grows out of the icon that was tapped.
        val source = IconBounds.take()
        val options = source?.let { (view, rect) ->
            intent.sourceBounds = rect
            runCatching {
                android.app.ActivityOptions.makeScaleUpAnimation(view, rect.left, rect.top, rect.width(), rect.height())
                    .toBundle()
            }.getOrNull()
        }
        HomeSignals.appLaunched()
        runCatching { context.startActivity(intent, options) }
            .onFailure { runCatching { context.startActivity(intent) } }
        HomeReturn.launched = true
    }

    /**
     * Uninstall prompt for an app ("Delete App"). Android 9+ needs the
     * REQUEST_DELETE_PACKAGES permission for this; without it the intent is
     * refused. If the prompt cannot open, go to the app's info page, where
     * Uninstall always works.
     */
    fun uninstall(context: Context, entry: AppEntry) {
        val delete = Intent(Intent.ACTION_DELETE, android.net.Uri.fromParts("package", entry.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = runCatching { context.startActivity(delete) }.isSuccess
        if (!opened) openAppInfo(context, entry.packageName)
    }

    /** The phone's own App info page for a package. */
    fun openAppInfo(context: Context, packageName: String) {
        runCatching {
            context.startActivity(
                Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:$packageName"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Phone, Messages, browser and camera for a fresh dock, like the iPhone's. */
    fun defaultDock(context: Context, apps: List<AppEntry>): List<String> {
        val pm = context.packageManager
        fun pkgFor(intent: Intent): String? = runCatching {
            pm.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName?.takeIf { it != "android" }
        }.getOrNull()
        val wanted = listOfNotNull(
            pkgFor(Intent(Intent.ACTION_DIAL)),
            pkgFor(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:"))),
            pkgFor(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com"))),
            pkgFor(Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
        )
        val picked = wanted.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg }?.key }.distinct()
        val filler = apps.map { it.key }.filter { it !in picked }
        return (picked + filler).take(LayoutOps.DOCK_SIZE)
    }

    /** Opens an app by package name, used when a notification has no tap action. */
    fun launchPackage(context: Context, packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent != null) runCatching { context.startActivity(intent) }
    }
}

/** Pure folder / dock edits, kept separate from storage so they are unit tested. */
internal object LayoutOps {
    const val DOCK_SIZE = 4

    fun setDock(keys: List<String>): List<String> = keys.distinct().take(DOCK_SIZE)

    fun pin(dock: List<String>, key: String): List<String> =
        if (dock.size < DOCK_SIZE && key !in dock) dock + key else dock

    fun unpin(dock: List<String>, key: String): List<String> = dock - key

    /** A new folder holding [key]; the app leaves whatever folder it was in. */
    fun createFolder(folders: List<Folder>, id: String, name: String, key: String): List<Folder> =
        folders.map { it.copy(keys = it.keys - key) }.filter { it.keys.isNotEmpty() } +
            Folder(id, name, listOf(key))

    fun addToFolder(folders: List<Folder>, key: String, folderId: String): List<Folder> =
        folders.map { folder ->
            if (folder.id == folderId) {
                folder.copy(keys = (folder.keys + key).distinct())
            } else {
                folder.copy(keys = folder.keys - key)
            }
        }.filter { it.keys.isNotEmpty() }

    fun removeFromFolder(folders: List<Folder>, key: String, folderId: String): List<Folder> =
        folders.mapNotNull { folder ->
            if (folder.id != folderId) {
                folder
            } else {
                val keys = folder.keys - key
                if (keys.isEmpty()) null else folder.copy(keys = keys)
            }
        }

    /** Renames a folder; a blank name keeps the old one. */
    fun renameFolder(folders: List<Folder>, folderId: String, name: String): List<Folder> =
        folders.map {
            if (it.id == folderId) it.copy(name = name.trim().ifEmpty { it.name }) else it
        }

    fun deleteFolder(folders: List<Folder>, folderId: String): List<Folder> =
        folders.filterNot { it.id == folderId }
}

/** JSON format of the saved layout. Corrupt data loads as empty instead of crashing. */
internal object LayoutCodec {

    fun encodeFolders(folders: List<Folder>): String {
        val array = JSONArray()
        folders.forEach { folder ->
            array.put(
                JSONObject()
                    .put("id", folder.id)
                    .put("name", folder.name)
                    .put("keys", JSONArray(folder.keys))
            )
        }
        return array.toString()
    }

    fun decodeFolders(raw: String?): List<Folder> = runCatching {
        if (raw == null) return emptyList()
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

    fun encodeDock(dock: List<String>): String = JSONArray(dock).toString()

    fun decodeDock(raw: String?): List<String> = runCatching {
        if (raw == null) return emptyList()
        val array = JSONArray(raw)
        (0 until array.length()).map { array.getString(it) }
    }.getOrDefault(emptyList())
}

/** Folders and dock, persisted as JSON. Nothing leaves the device. */
object LayoutStore {

    private const val FILE = "home_layout"

    private var prefs: android.content.SharedPreferences? = null

    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()

    private val _dock = MutableStateFlow<List<String>>(emptyList())
    val dock: StateFlow<List<String>> = _dock.asStateFlow()

    /** Home screen order as tokens (see [HomeGrid]); empty until the user rearranges. */
    private val _order = MutableStateFlow<List<String>>(emptyList())
    val order: StateFlow<List<String>> = _order.asStateFlow()

    private val _widgets = MutableStateFlow<List<HomeWidget>>(emptyList())
    val widgets: StateFlow<List<HomeWidget>> = _widgets.asStateFlow()

    /** Apps removed from the Home Screen; they stay in the App Library. */
    private val _hidden = MutableStateFlow<Set<String>>(emptySet())
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    /**
     * iOS 27 Focus Home Screens: a second, separate layout (apps, folders,
     * widgets, dock) used while a Focus is on. Its keys end in "_focus".
     */
    private val _focusLayout = MutableStateFlow(false)
    val focusLayout: StateFlow<Boolean> = _focusLayout.asStateFlow()

    private fun key(name: String): String = if (_focusLayout.value) name + FOCUS_SUFFIX else name

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        _focusLayout.value = store.getBoolean("focus_layout", false)
        load(store)
        _freshNeeded.value = store.getInt("layout_version", 0) < HomeDefaults.LAYOUT_VERSION
        if (!store.contains(key("widgets"))) save()
    }

    private fun load(store: android.content.SharedPreferences) {
        _folders.value = LayoutCodec.decodeFolders(store.getString(key("folders"), null))
        _dock.value = LayoutCodec.decodeDock(store.getString(key("dock"), null))
        _order.value = LayoutCodec.decodeDock(store.getString(key("order"), null))
        _widgets.value = if (store.contains(key("widgets"))) {
            HomeGrid.decodeWidgets(store.getString(key("widgets"), null))
        } else {
            HomeGrid.DefaultWidgets
        }
        _hidden.value = LayoutCodec.decodeDock(store.getString(key("hidden"), null)).toSet()
        _today.value = if (store.contains(key("today"))) {
            HomeGrid.decodeWidgets(store.getString(key("today"), null))
        } else {
            DefaultToday
        }
    }

    /**
     * Swaps to the Focus layout (or back). The first time, the Focus layout
     * starts as a copy of the normal one, so it can be trimmed down from there.
     */
    fun useFocusLayout(focus: Boolean) {
        val store = prefs ?: return
        if (focus == _focusLayout.value) return
        save()
        _focusLayout.value = focus
        store.edit().putBoolean("focus_layout", focus).apply()
        if (store.contains(key("widgets"))) load(store) else save()
    }

    /* ---------------- Fresh iOS layout ---------------- */

    private val _freshNeeded = MutableStateFlow(false)

    /** True until the iOS default layout (see [HomeDefaults]) has been applied once. */
    val freshNeeded: StateFlow<Boolean> = _freshNeeded.asStateFlow()

    /** Settings → Launcher → Reset Home Screen. */
    fun requestFresh(context: Context) {
        init(context)
        prefs?.edit()?.putInt("layout_version", 0)?.apply()
        _freshNeeded.value = true
    }

    /** Replaces dock, pages, widgets and folders with the iPhone's defaults. */
    internal fun applyFresh(fresh: HomeDefaults.Fresh) {
        _dock.value = LayoutOps.setDock(fresh.dock)
        _order.value = fresh.order
        _widgets.value = fresh.widgets
        _folders.value = emptyList()
        _hidden.value = emptySet()
        _today.value = DefaultToday
        save()
        prefs?.edit()
            ?.putInt("layout_version", HomeDefaults.LAYOUT_VERSION)
            ?.putBoolean("dock_seeded", true)
            ?.apply()
        _freshNeeded.value = false
    }

    /* ---------------- Today View widgets ---------------- */

    private val _today = MutableStateFlow(DefaultToday)

    /** The widget column left of the first page (iOS Today View). */
    val today: StateFlow<List<HomeWidget>> = _today.asStateFlow()

    fun addTodayWidget(kind: WidgetKind, size: WidgetSize) {
        _today.value = listOf(HomeWidget("t" + System.currentTimeMillis(), kind, size)) + _today.value
        save()
    }

    fun removeTodayWidget(id: String) {
        _today.value = _today.value.filterNot { it.id == id }
        save()
    }

    /** Fills the dock with iPhone-like defaults once, on the very first launch. */
    fun seedDock(keys: List<String>) {
        val store = prefs ?: return
        if (store.getBoolean("dock_seeded", false)) return
        store.edit().putBoolean("dock_seeded", true).apply()
        if (_dock.value.isEmpty() && keys.isNotEmpty()) setDock(keys)
    }

    /** \u201cRemove from Home Screen\u201d: off the pages, still in the App Library. */
    fun hide(key: String) {
        _hidden.value = _hidden.value + key
        save()
    }

    /** \u201cAdd to Home Screen\u201d from the App Library. */
    fun unhide(key: String) {
        _hidden.value = _hidden.value - key
        save()
    }

    private fun save() {
        val store = prefs ?: return
        store.edit()
            .putString(key("folders"), LayoutCodec.encodeFolders(_folders.value))
            .putString(key("dock"), LayoutCodec.encodeDock(_dock.value))
            .putString(key("order"), LayoutCodec.encodeDock(_order.value))
            .putString(key("widgets"), HomeGrid.encodeWidgets(_widgets.value))
            .putString(key("hidden"), LayoutCodec.encodeDock(_hidden.value.toList()))
            .putString(key("today"), HomeGrid.encodeWidgets(_today.value))
            .apply()
    }

    private const val FOCUS_SUFFIX = "_focus"

    fun setOrder(tokens: List<String>) {
        _order.value = tokens.distinct()
        save()
    }

    /** Adds a widget at [index] of the full home order [current]. */
    fun addWidget(kind: WidgetKind, size: WidgetSize, current: List<String>, index: Int) {
        val widget = HomeWidget("w" + System.currentTimeMillis(), kind, size)
        val token = HomeGrid.widgetToken(widget.id)
        val at = index.coerceIn(0, current.size)
        _widgets.value = _widgets.value + widget
        _order.value = current.subList(0, at) + token + current.subList(at, current.size)
        save()
    }

    fun removeWidget(id: String) {
        _widgets.value = _widgets.value.filterNot { it.id == id }
        _order.value = _order.value - HomeGrid.widgetToken(id)
        save()
    }

    fun resizeWidget(id: String, size: WidgetSize) {
        _widgets.value = _widgets.value.map {
            // A stack can only take a size every widget in it supports.
            if (it.id == id && it.kinds.all { kind -> size in kind.sizes }) it.copy(size = size) else it
        }
        save()
    }

    /**
     * Drops one widget onto another of the same size, making an iOS Smart
     * Stack: the target stays in front, the dropped widget joins behind it.
     */
    fun stackWidgets(targetId: String, sourceId: String) {
        if (targetId == sourceId) return
        val target = _widgets.value.firstOrNull { it.id == targetId } ?: return
        val source = _widgets.value.firstOrNull { it.id == sourceId } ?: return
        if (target.size != source.size) return
        val merged = (target.kinds + source.kinds).distinct().filter { target.size in it.sizes }
        if (merged.size < 2) return
        _widgets.value = _widgets.value
            .map {
                if (it.id == targetId) it.copy(kind = merged.first(), stack = merged.drop(1)) else it
            }
            .filterNot { it.id == sourceId }
        _order.value = _order.value - HomeGrid.widgetToken(sourceId)
        save()
    }

    fun setDock(keys: List<String>) {
        _dock.value = LayoutOps.setDock(keys)
        save()
    }

    fun pin(key: String) = setDock(LayoutOps.pin(_dock.value, key))

    fun unpin(key: String) = setDock(LayoutOps.unpin(_dock.value, key))

    fun createFolder(name: String, key: String) {
        val id = "f" + System.currentTimeMillis()
        _folders.value = LayoutOps.createFolder(_folders.value, id, name, key)
        save()
    }

    fun addToFolder(key: String, folderId: String) {
        _folders.value = LayoutOps.addToFolder(_folders.value, key, folderId)
        save()
    }

    fun removeFromFolder(key: String, folderId: String) {
        _folders.value = LayoutOps.removeFromFolder(_folders.value, key, folderId)
        save()
    }

    fun renameFolder(folderId: String, name: String) {
        _folders.value = LayoutOps.renameFolder(_folders.value, folderId, name)
        save()
    }

    fun deleteFolder(folderId: String) {
        _folders.value = LayoutOps.deleteFolder(_folders.value, folderId)
        save()
    }
}

/** Today View on first run: weather, up next, batteries, music, like an iPhone's. */
internal val DefaultToday = listOf(
    HomeWidget("t-weather", WidgetKind.Weather, WidgetSize.Medium),
    HomeWidget("t-upnext", WidgetKind.UpNext, WidgetSize.Small),
    HomeWidget("t-clock", WidgetKind.Clock, WidgetSize.Small),
    HomeWidget("t-batteries", WidgetKind.Batteries, WidgetSize.Medium),
    HomeWidget("t-music", WidgetKind.Music, WidgetSize.Medium),
)

/** Icon style choice for the home screen. */
object HomePrefs {

    private const val FILE = "home_prefs"

    private var prefs: android.content.SharedPreferences? = null

    // iOS 26 Liquid Glass: clear icons by default; Original / Glass / Tinted are choices in Customise.
    private val _iconStyle = MutableStateFlow(IconStyle.Original)
    val iconStyle: StateFlow<IconStyle> = _iconStyle.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        // 1.45: the colour iPhone icons are what was asked for, so the look
        // switches to Default once; the user can pick Clear again in Customise.
        if (!store.getBoolean("ios_look_1_45", false)) {
            store.edit().putBoolean("ios_look_1_45", true).putString("icon_style", IconStyle.Original.name).apply()
        }
        _iconStyle.value = runCatching {
            IconStyle.valueOf(store.getString("icon_style", IconStyle.Original.name)!!)
        }.getOrDefault(IconStyle.Original)
        loadExtras(store)
    }

    fun setIconStyle(style: IconStyle) {
        _iconStyle.value = style
        prefs?.edit()?.putString("icon_style", style.name)?.apply()
    }

    /** iOS 18 \u201cLarge\u201d icons: bigger icons without names. */
    private val _largeIcons = MutableStateFlow(false)
    val largeIcons: StateFlow<Boolean> = _largeIcons.asStateFlow()

    /** iPhone-style icons for the built-in apps; other apps fill the iOS rounded square. */
    private val _iosIcons = MutableStateFlow(true)
    val iosIcons: StateFlow<Boolean> = _iosIcons.asStateFlow()

    /** Home screen only: hide the phone's status bar, so only the island shows at the top. */
    private val _hideStatusBar = MutableStateFlow(false)
    val hideStatusBar: StateFlow<Boolean> = _hideStatusBar.asStateFlow()

    fun setHideStatusBar(value: Boolean) {
        if (_hideStatusBar.value == value) return
        _hideStatusBar.value = value
        prefs?.edit()?.putBoolean("hide_status_bar", value)?.apply()
    }

    fun setIosIcons(value: Boolean) {
        if (_iosIcons.value == value) return
        _iosIcons.value = value
        prefs?.edit()?.putBoolean("ios_icons", value)?.apply()
        AppRepository.refresh()
    }

    fun setLargeIcons(value: Boolean) {
        _largeIcons.value = value
        prefs?.edit()?.putBoolean("large_icons", value)?.apply()
    }

    /** iPhone red number badges on app icons, from your notifications. */
    private val _badges = MutableStateFlow(true)
    val badges: StateFlow<Boolean> = _badges.asStateFlow()

    fun setBadges(value: Boolean) {
        _badges.value = value
        prefs?.edit()?.putBoolean("badges", value)?.apply()
    }

    internal fun loadExtras(store: android.content.SharedPreferences) {
        _badges.value = store.getBoolean("badges", true)
        _largeIcons.value = store.getBoolean("large_icons", false)
        _iosIcons.value = store.getBoolean("ios_icons", true)
        _hideStatusBar.value = store.getBoolean("hide_status_bar", false)
        _launches.value = SearchMath.decodeCounts(store.getString("launch_counts", null))
        _recentSearches.value = SearchMath.decodeList(store.getString("recent_searches", null))
        _libraryMoves.value = SearchMath.decodeCounts(store.getString("library_moves", null))
    }

    /** Apps the user moved to another App Library folder: package → [LibraryCategory] ordinal. */
    private val _libraryMoves = MutableStateFlow<Map<String, Int>>(emptyMap())
    val libraryMoves: StateFlow<Map<String, Int>> = _libraryMoves.asStateFlow()

    fun moveInLibrary(packageName: String, category: LibraryCategory?) {
        _libraryMoves.value = if (category == null) {
            _libraryMoves.value - packageName
        } else {
            _libraryMoves.value + (packageName to category.ordinal)
        }
        prefs?.edit()?.putString("library_moves", SearchMath.encodeCounts(_libraryMoves.value))?.apply()
    }

    /** How often each app was opened from the home screen: Siri Suggestions in Search. */
    private val _launches = MutableStateFlow<Map<String, Int>>(emptyMap())
    val launches: StateFlow<Map<String, Int>> = _launches.asStateFlow()

    fun recordLaunch(key: String) {
        _launches.value = SearchMath.bump(_launches.value, key)
        prefs?.edit()?.putString("launch_counts", SearchMath.encodeCounts(_launches.value))?.apply()
    }

    /** The last few things typed into Search. */
    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    fun addRecentSearch(query: String) {
        _recentSearches.value = SearchMath.remember(_recentSearches.value, query)
        prefs?.edit()?.putString("recent_searches", SearchMath.encodeList(_recentSearches.value))?.apply()
    }

    fun clearRecentSearches() {
        _recentSearches.value = emptyList()
        prefs?.edit()?.remove("recent_searches")?.apply()
    }
}

/**
 * Where the last tapped icon is on screen, so the app can zoom out of it.
 * Only used for a moment after the tap.
 */
object IconBounds {
    private var view: java.lang.ref.WeakReference<android.view.View>? = null
    private var rect: android.graphics.Rect? = null
    private var at = 0L

    fun record(view: android.view.View, rect: android.graphics.Rect) {
        this.view = java.lang.ref.WeakReference(view)
        this.rect = rect
        at = android.os.SystemClock.uptimeMillis()
    }

    fun take(): Pair<android.view.View, android.graphics.Rect>? {
        val v = view?.get()
        val r = rect
        val fresh = android.os.SystemClock.uptimeMillis() - at < 1_000L
        view = null
        rect = null
        return if (v != null && r != null && fresh) v to r else null
    }
}


/** Set when the home screen opens an app, so coming back plays the iOS settle-in zoom. */
object HomeReturn {
    @Volatile
    var launched: Boolean = false
}
