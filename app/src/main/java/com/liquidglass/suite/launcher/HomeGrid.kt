package com.liquidglass.suite.launcher

import org.json.JSONArray
import org.json.JSONObject

/** Widget sizes in home screen cells (4 columns × 6 rows per page), as on iOS. */
enum class WidgetSize(val label: String, val cols: Int, val rows: Int) {
    Small("Small", 2, 2),
    Medium("Medium", 4, 2),
    Large("Large", 4, 4),
}

/** Our own iOS-style home screen widgets. */
enum class WidgetKind(val title: String, val blurb: String, val sizes: List<WidgetSize>) {
    Weather("Weather", "Current conditions and the next hours where you are.", WidgetSize.entries),
    Music("Music", "What\u2019s playing, with artwork and play / pause.", WidgetSize.entries),
    Batteries("Batteries", "Charge of this phone and your Bluetooth devices.", WidgetSize.entries),
    Clock("Clock", "An analog clock with the date.", listOf(WidgetSize.Small, WidgetSize.Medium)),
    Calendar("Calendar", "Today\u2019s date and your next event.", listOf(WidgetSize.Small, WidgetSize.Medium)),
    UpNext("Up Next", "The next event on your calendar.", listOf(WidgetSize.Small, WidgetSize.Medium)),
}

data class HomeWidget(
    val id: String,
    val kind: WidgetKind,
    val size: WidgetSize,
    /** Further widgets of the same size stacked under this one (iOS Smart Stack). */
    val stack: List<WidgetKind> = emptyList(),
) {
    /** The front widget first, then everything stacked behind it. */
    val kinds: List<WidgetKind> get() = (listOf(kind) + stack).distinct()
}

/** Where an item landed: page, top-left cell and its span. */
data class GridSpot(val page: Int, val row: Int, val col: Int, val cols: Int, val rows: Int) {
    fun contains(row: Int, col: Int): Boolean =
        row in this.row until this.row + rows && col in this.col until this.col + cols
}

/**
 * Home screen order and grid packing. Every item has a token ("app:…",
 * "folder:…", "widget:…"); the saved order is a list of tokens. Pure, unit tested.
 */
internal object HomeGrid {
    const val COLS = 4
    const val ROWS = 6

    fun appToken(key: String) = "app:$key"
    fun folderToken(id: String) = "folder:$id"
    fun widgetToken(id: String) = "widget:$id"

    fun token(item: HomeItem): String = when (item) {
        is HomeItem.AppItem -> appToken(item.app.key)
        is HomeItem.FolderItem -> folderToken(item.folder.id)
        is HomeItem.WidgetItem -> widgetToken(item.widget.id)
    }

    fun span(item: HomeItem): Pair<Int, Int> = when (item) {
        is HomeItem.WidgetItem -> item.widget.size.cols to item.widget.size.rows
        else -> 1 to 1
    }

    /**
     * Saved tokens that still exist keep their place; anything new (an app
     * just installed, a new folder) goes after them in [available] order.
     */
    fun resolveOrder(saved: List<String>, available: List<String>): List<String> {
        val present = available.toSet()
        val kept = saved.distinct().filter { it in present }
        val keptSet = kept.toSet()
        return kept + available.filter { it !in keptSet }
    }

    /** Widgets first, then folders, then apps not in a folder, alphabetically. */
    fun items(
        order: List<String>,
        apps: List<AppEntry>,
        folders: List<Folder>,
        widgets: List<HomeWidget>,
        /** Apps kept off the pages: the dock's, and ones removed from the Home Screen. */
        hidden: Set<String> = emptySet(),
    ): List<HomeItem> {
        val grouped = folders.flatMap { it.keys }.toSet() + hidden
        val byToken = LinkedHashMap<String, HomeItem>()
        widgets.forEach { byToken[widgetToken(it.id)] = HomeItem.WidgetItem(it) }
        folders.forEach { byToken[folderToken(it.id)] = HomeItem.FolderItem(it) }
        apps.filter { it.key !in grouped }.forEach { byToken[appToken(it.key)] = HomeItem.AppItem(it) }
        return resolveOrder(order, byToken.keys.toList()).mapNotNull { byToken[it] }
    }

    /**
     * Simple launcher items: folders and widgets are flattened away, while
     * every app except the dock apps remains reachable on the home pages.
     */
    fun simpleItems(order: List<String>, apps: List<AppEntry>, dockKeys: Set<String>): List<HomeItem> =
        items(order, apps, emptyList(), emptyList(), dockKeys)

    /**
     * Flows items into pages like iOS: each item takes the first free spot on
     * the current page where it fits; when it does not fit, a new page starts.
     */
    fun pack(spans: List<Pair<Int, Int>>, cols: Int = COLS, rows: Int = ROWS): List<GridSpot> {
        val out = ArrayList<GridSpot>(spans.size)
        var page = 0
        var used = Array(rows) { BooleanArray(cols) }
        for ((rawW, rawH) in spans) {
            val w = rawW.coerceIn(1, cols)
            val h = rawH.coerceIn(1, rows)
            var spot = firstFit(used, w, h, cols, rows)
            if (spot == null) {
                page++
                used = Array(rows) { BooleanArray(cols) }
                spot = firstFit(used, w, h, cols, rows)!!
            }
            val (r, c) = spot
            for (y in r until r + h) for (x in c until c + w) used[y][x] = true
            out += GridSpot(page, r, c, w, h)
        }
        return out
    }

    private fun firstFit(used: Array<BooleanArray>, w: Int, h: Int, cols: Int, rows: Int): Pair<Int, Int>? {
        for (r in 0..rows - h) {
            for (c in 0..cols - w) {
                var free = true
                loop@ for (y in r until r + h) {
                    for (x in c until c + w) {
                        if (used[y][x]) {
                            free = false
                            break@loop
                        }
                    }
                }
                if (free) return r to c
            }
        }
        return null
    }

    fun pageCount(spots: List<GridSpot>): Int = (spots.maxOfOrNull { it.page } ?: 0) + 1

    /** Moves [token] so it sits right before [before] (or to the end when null). */
    fun move(order: List<String>, token: String, before: String?): List<String> {
        if (token == before) return order
        val without = order - token
        if (before == null) return without + token
        val index = without.indexOf(before)
        if (index < 0) return without + token
        return without.subList(0, index) + token + without.subList(index, without.size)
    }

    /** Moves [token] right after [after]. */
    fun moveAfter(order: List<String>, token: String, after: String): List<String> {
        if (token == after) return order
        val without = order - token
        val index = without.indexOf(after)
        if (index < 0) return without + token
        return without.subList(0, index + 1) + token + without.subList(index + 1, without.size)
    }

    /**
     * Where a drag ended: the item under the target cell on [page] takes the
     * dragged item before it; on an empty cell it goes after the last item
     * that comes earlier on that page (or first on the page).
     */
    fun dropTarget(
        tokens: List<String>,
        spots: List<GridSpot>,
        dragged: String,
        page: Int,
        row: Int,
        col: Int,
    ): List<String> {
        val hit = spots.indices.firstOrNull { i ->
            spots[i].page == page && spots[i].contains(row, col) && tokens[i] != dragged
        }
        if (hit != null) {
            val from = tokens.indexOf(dragged)
            // Dragging forward lands after the hit item, backward lands before it.
            return if (from in 0 until hit) moveAfter(tokens, dragged, tokens[hit]) else move(tokens, dragged, tokens[hit])
        }
        val earlier = spots.indices.lastOrNull { i ->
            val s = spots[i]
            s.page == page && tokens[i] != dragged && (s.row < row || (s.row == row && s.col < col))
        }
        if (earlier != null) return moveAfter(tokens, dragged, tokens[earlier])
        val firstOnPage = spots.indices.firstOrNull { spots[it].page == page && tokens[it] != dragged }
        return if (firstOnPage != null) move(tokens, dragged, tokens[firstOnPage]) else tokens
    }

    /* ---------------- Storage format ---------------- */

    fun encodeWidgets(widgets: List<HomeWidget>): String {
        val array = JSONArray()
        widgets.forEach {
            val o = JSONObject().put("id", it.id).put("kind", it.kind.name).put("size", it.size.name)
            if (it.stack.isNotEmpty()) {
                o.put("stack", JSONArray().also { stack -> it.stack.forEach { kind -> stack.put(kind.name) } })
            }
            array.put(o)
        }
        return array.toString()
    }

    /** Unknown kinds are dropped; a size the kind does not offer falls back to its first size. */
    fun decodeWidgets(raw: String?): List<HomeWidget> = runCatching {
        if (raw == null) return emptyList()
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val o = array.getJSONObject(index)
            val kind = runCatching { WidgetKind.valueOf(o.getString("kind")) }.getOrNull() ?: return@mapNotNull null
            val size = runCatching { WidgetSize.valueOf(o.getString("size")) }.getOrNull()
                ?.takeIf { it in kind.sizes } ?: kind.sizes.first()
            val stack = runCatching {
                val raw = o.optJSONArray("stack") ?: return@runCatching emptyList<WidgetKind>()
                (0 until raw.length()).mapNotNull { i ->
                    runCatching { WidgetKind.valueOf(raw.getString(i)) }.getOrNull()
                }
            }.getOrDefault(emptyList())
            HomeWidget(o.getString("id"), kind, size, stack).let { widget ->
                // A size only stays if every member of the stack supports it.
                if (widget.kinds.all { size in it.sizes }) widget
                else widget.copy(kind = widget.kinds.first(), size = widget.kinds.first().sizes.first(), stack = widget.kinds.drop(1))
            }
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    /** First run: Weather on top with Music and Calendar under it, like the iOS home screen. */
    val DefaultWidgets = listOf(
        HomeWidget("w-weather", WidgetKind.Weather, WidgetSize.Medium),
        HomeWidget("w-music", WidgetKind.Music, WidgetSize.Small),
        HomeWidget("w-calendar", WidgetKind.Calendar, WidgetSize.Small),
    )
}
