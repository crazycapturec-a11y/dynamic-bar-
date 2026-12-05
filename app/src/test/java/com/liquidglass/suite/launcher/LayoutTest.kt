package com.liquidglass.suite.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {

    @Test
    fun `dock keeps four distinct apps`() {
        assertEquals(listOf("a", "b", "c", "d"), LayoutOps.setDock(listOf("a", "b", "a", "c", "d", "e")))
    }

    @Test
    fun `pin ignores duplicates and a full dock`() {
        assertEquals(listOf("a", "b"), LayoutOps.pin(listOf("a"), "b"))
        assertEquals(listOf("a"), LayoutOps.pin(listOf("a"), "a"))
        val full = listOf("a", "b", "c", "d")
        assertEquals(full, LayoutOps.pin(full, "e"))
        assertEquals(listOf("a", "c", "d"), LayoutOps.unpin(full, "b"))
    }

    @Test
    fun `an app lives in one folder at a time`() {
        var folders = LayoutOps.createFolder(emptyList(), "f1", "Games", "a")
        folders = LayoutOps.addToFolder(folders, "b", "f1")
        folders = LayoutOps.createFolder(folders, "f2", "Work", "b")
        assertEquals(listOf("a"), folders.first { it.id == "f1" }.keys)
        assertEquals(listOf("b"), folders.first { it.id == "f2" }.keys)
    }

    @Test
    fun `folders emptied by a move or removal disappear`() {
        var folders = LayoutOps.createFolder(emptyList(), "f1", "Games", "a")
        folders = LayoutOps.createFolder(folders, "f2", "Work", "a")
        assertEquals(listOf("f2"), folders.map { it.id })

        folders = LayoutOps.removeFromFolder(folders, "a", "f2")
        assertTrue(folders.isEmpty())
    }

    @Test
    fun `delete removes only that folder`() {
        val folders = listOf(Folder("f1", "A", listOf("a")), Folder("f2", "B", listOf("b")))
        assertEquals(listOf("f2"), LayoutOps.deleteFolder(folders, "f1").map { it.id })
    }

    @Test
    fun `layout survives a save and load`() {
        val folders = listOf(Folder("f1", "Games \"&\" fun", listOf("pkg/A", "pkg/B")))
        assertEquals(folders, LayoutCodec.decodeFolders(LayoutCodec.encodeFolders(folders)))
        val dock = listOf("x/Y", "z/W")
        assertEquals(dock, LayoutCodec.decodeDock(LayoutCodec.encodeDock(dock)))
    }

    @Test
    fun `missing or corrupt data loads as empty`() {
        assertTrue(LayoutCodec.decodeFolders(null).isEmpty())
        assertTrue(LayoutCodec.decodeFolders("{not json").isEmpty())
        assertTrue(LayoutCodec.decodeDock("not json").isEmpty())
        assertTrue(LayoutCodec.decodeDock(null).isEmpty())
    }
}
