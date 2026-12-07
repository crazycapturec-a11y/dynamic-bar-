package com.liquidglass.suite.lockscreen

import com.liquidglass.suite.notify.DisplayAs
import org.junit.Assert.assertEquals
import org.junit.Test

class NoticeViewTest {

    @Test
    fun swipeUpAlwaysOpensTheList() {
        assertEquals(DisplayAs.LIST, NoticeView.next(DisplayAs.COUNT, up = true))
        assertEquals(DisplayAs.LIST, NoticeView.next(DisplayAs.STACK, up = true))
        assertEquals(DisplayAs.LIST, NoticeView.next(DisplayAs.LIST, up = true))
    }

    @Test
    fun swipeDownFoldsListToStackThenCount() {
        assertEquals(DisplayAs.STACK, NoticeView.next(DisplayAs.LIST, up = false))
        assertEquals(DisplayAs.COUNT, NoticeView.next(DisplayAs.STACK, up = false))
        assertEquals(DisplayAs.COUNT, NoticeView.next(DisplayAs.COUNT, up = false))
    }
}
