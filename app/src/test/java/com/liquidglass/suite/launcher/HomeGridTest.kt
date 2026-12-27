package com.liquidglass.suite.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGridTest {

    private fun app(key: String) = AppEntry(key, "Main", key, null)

    @Test
    fun `apps fill the grid four across and six down`() {
        val spots = HomeGrid.pack(List(25) { 1 to 1 })
        assertEquals(GridSpot(0, 0, 0, 1, 1), spots[0])
        assertEquals(GridSpot(0, 0, 3, 1, 1), spots[3])
        assertEquals(GridSpot(0, 5, 3, 1, 1), spots[23])
        assertEquals(GridSpot(1, 0, 0, 1, 1), spots[24])
        assertEquals(2, HomeGrid.pageCount(spots))
    }

    @Test
    fun `widgets take their span and apps flow around them`() {
        // Medium weather, small music, small calendar, then apps.
        val spans = listOf(4 to 2, 2 to 2, 2 to 2, 1 to 1, 1 to 1)
        val spots = HomeGrid.pack(spans)
        assertEquals(GridSpot(0, 0, 0, 4, 2), spots[0])
        assertEquals(GridSpot(0, 2, 0, 2, 2), spots[1])
        assertEquals(GridSpot(0, 2, 2, 2, 2), spots[2])
        assertEquals(GridSpot(0, 4, 0, 1, 1), spots[3])
        assertEquals(GridSpot(0, 4, 1, 1, 1), spots[4])
    }

    @Test
    fun `small apps fill the gap beside a small widget`() {
        val spots = HomeGrid.pack(listOf(2 to 2, 1 to 1, 1 to 1, 1 to 1, 1 to 1, 1 to 1))
        assertEquals(GridSpot(0, 0, 2, 1, 1), spots[1])
        assertEquals(GridSpot(0, 0, 3, 1, 1), spots[2])
        assertEquals(GridSpot(0, 1, 2, 1, 1), spots[3])
        assertEquals(GridSpot(0, 1, 3, 1, 1), spots[4])
        assertEquals(GridSpot(0, 2, 0, 1, 1), spots[5])
    }

    @Test
    fun `a widget that does not fit starts a new page`() {
        val spans = List(20) { 1 to 1 } + listOf(4 to 4)
        val spots = HomeGrid.pack(spans)
        assertEquals(GridSpot(1, 0, 0, 4, 4), spots[20])
    }

    @Test
    fun `saved order wins, new items follow, missing ones drop`() {
        val order = HomeGrid.resolveOrder(listOf("c", "gone", "a"), listOf("a", "b", "c", "d"))
        assertEquals(listOf("c", "a", "b", "d"), order)
    }

    @Test
    fun `widgets come first, then folders, then loose apps`() {
        val folder = Folder("f1", "Games", listOf("x/Main"))
        val widget = HomeWidget("w1", WidgetKind.Clock, WidgetSize.Small)
        val items = HomeGrid.items(emptyList(), listOf(app("a"), app("x")), listOf(folder), listOf(widget))
        assertEquals(
            listOf("widget:w1", "folder:f1", "app:a/Main"),
            items.map { HomeGrid.token(it) },
        )
    }

    @Test
    fun `simple grid keeps folder apps but removes widgets and dock duplicates`() {
        val apps = listOf(app("a"), app("b"), app("c"), app("d"))
        val folder = Folder("f1", "Games", listOf("b/Main"))
        val widget = HomeWidget("w1", WidgetKind.Clock, WidgetSize.Small)
        val items = HomeGrid.items(emptyList(), apps, listOf(folder), listOf(widget))
        assertTrue(items.any { it is HomeItem.WidgetItem || it is HomeItem.FolderItem })

        val simple = HomeGrid.simpleItems(emptyList(), apps, setOf("d/Main"))
        assertEquals(
            listOf("app:a/Main", "app:b/Main", "app:c/Main"),
            simple.map { HomeGrid.token(it) },
        )
    }

    @Test
    fun `move before and after`() {
        val order = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), HomeGrid.move(order, "a", "d"))
        assertEquals(listOf("d", "a", "b", "c"), HomeGrid.move(order, "d", "a"))
        assertEquals(listOf("b", "c", "d", "a"), HomeGrid.move(order, "a", null))
        assertEquals(listOf("b", "c", "a", "d"), HomeGrid.moveAfter(order, "a", "c"))
    }

    @Test
    fun `dropping on an item takes its place`() {
        val tokens = listOf("a", "b", "c", "d", "e")
        val spots = HomeGrid.pack(List(5) { 1 to 1 })
        // Drag "a" onto "c" (row 0, col 2): forward drags land after it.
        assertEquals(listOf("b", "c", "a", "d", "e"), HomeGrid.dropTarget(tokens, spots, "a", 0, 0, 2))
        // Drag "e" onto "b": backward drags land before it.
        assertEquals(listOf("a", "e", "b", "c", "d"), HomeGrid.dropTarget(tokens, spots, "e", 0, 0, 1))
    }

    @Test
    fun `dropping on an empty cell goes after the last earlier item`() {
        val tokens = listOf("a", "b", "c")
        val spots = HomeGrid.pack(List(3) { 1 to 1 })
        assertEquals(listOf("b", "c", "a"), HomeGrid.dropTarget(tokens, spots, "a", 0, 3, 0))
    }

    @Test
    fun `widget storage round trips and drops unknown kinds`() {
        val widgets = listOf(
            HomeWidget("w1", WidgetKind.Weather, WidgetSize.Medium),
            HomeWidget("w2", WidgetKind.Music, WidgetSize.Large),
        )
        assertEquals(widgets, HomeGrid.decodeWidgets(HomeGrid.encodeWidgets(widgets)))
        val raw = """[{"id":"x","kind":"Nope","size":"Small"},{"id":"y","kind":"Clock","size":"Large"}]"""
        // Clock has no large size, so it falls back to small.
        assertEquals(listOf(HomeWidget("y", WidgetKind.Clock, WidgetSize.Small)), HomeGrid.decodeWidgets(raw))
        assertTrue(HomeGrid.decodeWidgets("not json").isEmpty())
    }
}
