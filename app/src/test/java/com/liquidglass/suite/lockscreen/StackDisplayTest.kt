package com.liquidglass.suite.lockscreen

import org.junit.Assert.assertEquals
import org.junit.Test

class StackDisplayTest {

    @Test
    fun moreFromNamesUpToThreeApps() {
        assertEquals("", NoticeGrouping.moreFrom(emptyList()))
        assertEquals("1 more from Slack", NoticeGrouping.moreFrom(listOf("Slack")))
        assertEquals("3 more from Slack", NoticeGrouping.moreFrom(listOf("Slack", "Slack", "Slack")))
        assertEquals("2 more from Slack and Yelp", NoticeGrouping.moreFrom(listOf("Slack", "Yelp")))
        assertEquals(
            "6 more from Slack, Yelp and LinkedIn",
            NoticeGrouping.moreFrom(listOf("Slack", "Yelp", "Slack", "LinkedIn", "Yelp", "Slack")),
        )
        assertEquals("4 more from A, B and 2 others", NoticeGrouping.moreFrom(listOf("A", "B", "C", "D")))
    }

    @Test
    fun countLabel() {
        assertEquals("1 Notification", NoticeGrouping.countLabel(1))
        assertEquals("8 Notifications", NoticeGrouping.countLabel(8))
    }
}
