package com.liquidglass.suite.launcher

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeDefaultsTest {

    private fun app(pkg: String, label: String) = AppEntry(pkg, "Main", label, null)

    @Test
    fun `fresh order puts widgets, then page one apps, then the rest A to Z without the dock`() {
        val phone = app("phone", "Phone")
        val cal = app("cal", "Calendar")
        val zed = app("zed", "Zed")
        val alpha = app("alpha", "alpha")
        val widgets = listOf(HomeWidget("w-calendar", WidgetKind.Calendar, WidgetSize.Small))
        val order = HomeDefaults.freshOrder(
            widgets = widgets,
            pageOne = listOf(cal.key),
            apps = listOf(zed, phone, cal, alpha),
            dock = setOf(phone.key),
        )
        assertEquals(
            listOf(
                HomeGrid.widgetToken("w-calendar"),
                HomeGrid.appToken(cal.key),
                HomeGrid.appToken(alpha.key),
                HomeGrid.appToken(zed.key),
            ),
            order,
        )
    }

    @Test
    fun `messengers are social even when the store says otherwise`() {
        assertEquals(
            LibraryCategory.Social,
            LibraryRules.categorise("com.whatsapp", "WhatsApp", ApplicationInfo.CATEGORY_PRODUCTIVITY, false),
        )
    }

    @Test
    fun `store categories win over keywords`() {
        assertEquals(
            LibraryCategory.Games,
            LibraryRules.categorise("com.example.music", "Beat", ApplicationInfo.CATEGORY_GAME, false),
        )
    }

    @Test
    fun `keywords sort apps without a category`() {
        val none = ApplicationInfo.CATEGORY_UNDEFINED
        assertEquals(LibraryCategory.Entertainment, LibraryRules.categorise("com.netflix.mediaclient", "Netflix", none, false))
        assertEquals(LibraryCategory.Travel, LibraryRules.categorise("com.pickme.passenger", "PickMe", none, false))
        assertEquals(LibraryCategory.Shopping, LibraryRules.categorise("com.daraz.android", "Daraz", none, false))
        assertEquals(LibraryCategory.Utilities, LibraryRules.categorise("com.sec.android.app.popupcalculator", "Calculator", none, true))
        assertEquals(LibraryCategory.Other, LibraryRules.categorise("lk.example.thing", "Thing", none, false))
    }
}
