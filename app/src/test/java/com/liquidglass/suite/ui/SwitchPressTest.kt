package com.liquidglass.suite.ui

import com.liquidglass.suite.ui.SwitchPress.Result
import com.liquidglass.suite.ui.SwitchPress.Step
import org.junit.Assert.assertEquals
import org.junit.Test

class SwitchPressTest {

    // The 1.64 regression, in one place: an accepted click whose state has not
    // moved yet must never be followed by another press of the same tile.

    @Test
    fun acceptedClickIsNeverFollowedByATap() {
        for (visible in listOf(true, false)) {
            for (hasBounds in listOf(true, false)) {
                assertEquals(
                    Step.Click,
                    SwitchPress.afterClick(accepted = true, visible = visible, hasBounds = hasBounds),
                )
            }
        }
    }

    @Test
    fun acceptedClickCountsAsPressedWhileThePhoneCatchesUp() {
        assertEquals(Result.Pressed, SwitchPress.result(Step.Click, before = false, after = false))
        assertEquals(Result.Pressed, SwitchPress.result(Step.Click, before = true, after = true))
        assertEquals(Result.Pressed, SwitchPress.result(Step.Click, before = null, after = null))
    }

    @Test
    fun acceptedClickThatMovedCountsAsPressed() {
        assertEquals(Result.Pressed, SwitchPress.result(Step.Click, before = false, after = true))
    }

    @Test
    fun refusedClickFallsBackToATapOnAVisibleTile() {
        assertEquals(Step.Tap, SwitchPress.afterClick(accepted = false, visible = true, hasBounds = true))
    }

    @Test
    fun refusedClickGivesUpWhenTheTileCannotBeTapped() {
        assertEquals(Step.None, SwitchPress.afterClick(accepted = false, visible = false, hasBounds = true))
        assertEquals(Step.None, SwitchPress.afterClick(accepted = false, visible = true, hasBounds = false))
        assertEquals(Step.None, SwitchPress.afterClick(accepted = false, visible = false, hasBounds = false))
    }

    @Test
    fun aClickableTileIsClickedNotTapped() {
        assertEquals(Step.Click, SwitchPress.step(canClick = true, visible = true, hasBounds = true))
        assertEquals(Step.Click, SwitchPress.step(canClick = true, visible = false, hasBounds = true))
    }

    @Test
    fun aTileWithoutAClickIsTappedOnlyOnScreen() {
        assertEquals(Step.Tap, SwitchPress.step(canClick = false, visible = true, hasBounds = true))
        assertEquals(Step.None, SwitchPress.step(canClick = false, visible = false, hasBounds = true))
        assertEquals(Step.None, SwitchPress.step(canClick = false, visible = true, hasBounds = false))
    }

    @Test
    fun tapThatMovedTheStateIsPressed() {
        assertEquals(Result.Pressed, SwitchPress.result(Step.Tap, before = false, after = true))
    }

    @Test
    fun tapThatDidNotMoveTheStateFailed() {
        assertEquals(Result.Failed, SwitchPress.result(Step.Tap, before = true, after = true))
    }

    @Test
    fun tapOnATileWithoutStateCountsAsPressed() {
        assertEquals(Result.Pressed, SwitchPress.result(Step.Tap, before = null, after = null))
        assertEquals(Result.Pressed, SwitchPress.result(Step.Tap, before = null, after = true))
    }

    @Test
    fun noPressAtAllFailed() {
        assertEquals(Result.Failed, SwitchPress.result(Step.None, before = false, after = false))
    }
}
