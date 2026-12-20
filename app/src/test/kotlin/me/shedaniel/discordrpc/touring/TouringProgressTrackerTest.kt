package me.shedaniel.discordrpc.touring

import org.junit.Assert.assertEquals
import org.junit.Test

class TouringProgressTrackerTest {
    @Test
    fun calculatesProgressFromNavigationRemainingDistance() {
        val tracker = TouringProgressTracker()
        val initial = tracker.begin(100_000)
        assertEquals(0, initial.reachedMeters)
        assertEquals(100_000, initial.totalMeters)

        val halfway = tracker.update(50_000)
        assertEquals(50_000, halfway.reachedMeters)
        assertEquals(50, halfway.percent)
    }

    @Test
    fun reroutingNeverMovesReachedDistanceBackwards() {
        val tracker = TouringProgressTracker()
        tracker.begin(100_000)

        val beforeReroute = tracker.update(60_000)
        val afterReroute = tracker.update(90_000)
        assertEquals(40_000, beforeReroute.reachedMeters)
        assertEquals(40_000, afterReroute.reachedMeters)
        assertEquals(130_000, afterReroute.totalMeters)

        val continued = tracker.update(80_000)
        assertEquals(50_000, continued.reachedMeters)
        assertEquals(38, continued.percent)
    }

    @Test
    fun completeMarksTheWholeTargetAsReached() {
        val tracker = TouringProgressTracker()
        tracker.begin(24_000)

        val completed = tracker.complete()
        assertEquals(24_000, completed.reachedMeters)
        assertEquals(0, completed.remainingMeters)
        assertEquals(100, completed.percent)
    }
}
