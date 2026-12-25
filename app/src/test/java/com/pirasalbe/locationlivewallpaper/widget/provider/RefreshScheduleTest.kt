package com.pirasalbe.locationlivewallpaper.widget.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Per-surface due times: a surface is due at its own anchor plus its bound
 * profile's interval. The wallpaper anchor/intervals stay in Prefs; widgets
 * carry their anchor in WidgetStore. No clock or Android state here: callers
 * pass the current time in.
 */
class RefreshScheduleTest {
    @Test
    fun `each surface is due from its own anchor plus its interval`() {
        assertEquals(
            1_000_000L + 15 * 60_000L,
            RefreshSchedule.dueAt(lastRefreshAt = 1_000_000L, refreshMin = 15, batterySaver = false),
        )
        assertEquals(
            2_000_000L + 60 * 60_000L,
            RefreshSchedule.dueAt(lastRefreshAt = 2_000_000L, refreshMin = 60, batterySaver = false),
        )
    }

    @Test
    fun `a surface that never refreshed is due at the next pass`() {
        assertEquals(
            0L,
            RefreshSchedule.dueAt(lastRefreshAt = 0L, refreshMin = 15, batterySaver = false),
        )
        assertTrue(RefreshSchedule.isDue(dueAt = 0L, nowMillis = 123L))
    }

    @Test
    fun `battery saver stretches each interval to the four hour cap`() {
        assertEquals(
            1_000_000L + 240 * 60_000L,
            RefreshSchedule.dueAt(lastRefreshAt = 1_000_000L, refreshMin = 15, batterySaver = true),
        )
        assertEquals(
            1_000_000L + 300 * 60_000L,
            RefreshSchedule.dueAt(lastRefreshAt = 1_000_000L, refreshMin = 300, batterySaver = true),
        )
        assertEquals(
            1_000_000L + 15 * 60_000L,
            RefreshSchedule.dueAt(lastRefreshAt = 1_000_000L, refreshMin = 15, batterySaver = false),
        )
    }

    @Test
    fun `isDue compares the due time with now`() {
        assertFalse(RefreshSchedule.isDue(dueAt = 1_000L, nowMillis = 999L))
        assertTrue(RefreshSchedule.isDue(dueAt = 1_000L, nowMillis = 1_000L))
        assertTrue(RefreshSchedule.isDue(dueAt = 1_000L, nowMillis = 1_001L))
    }

    @Test
    fun `the next wake-up is the earliest future due time`() {
        assertEquals(
            3_000L,
            RefreshSchedule.nextWakeAt(dueAts = listOf(5_000L, 3_000L, 8_000L), nowMillis = 1_000L),
        )
    }

    @Test
    fun `an overdue surface wakes immediately`() {
        assertEquals(
            1_000L,
            RefreshSchedule.nextWakeAt(dueAts = listOf(500L, 9_000L), nowMillis = 1_000L),
        )
    }

    @Test
    fun `an empty schedule has no wake-up`() {
        assertNull(RefreshSchedule.nextWakeAt(dueAts = emptyList(), nowMillis = 1_000L))
    }

    @Test
    fun `shortening the interval makes a surface due earlier from the same anchor`() {
        val anchor = 1_000_000L
        val nowMillis = anchor + 15 * 60_000L

        val shortenedDueAt =
            RefreshSchedule.dueAt(lastRefreshAt = anchor, refreshMin = 15, batterySaver = false)
        val originalDueAt =
            RefreshSchedule.dueAt(lastRefreshAt = anchor, refreshMin = 60, batterySaver = false)

        assertTrue(RefreshSchedule.isDue(dueAt = shortenedDueAt, nowMillis = nowMillis))
        assertFalse(RefreshSchedule.isDue(dueAt = originalDueAt, nowMillis = nowMillis))
    }
}
