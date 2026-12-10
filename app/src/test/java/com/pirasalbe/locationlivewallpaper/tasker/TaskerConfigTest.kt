package com.pirasalbe.locationlivewallpaper.tasker

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TaskerConfigTest {
    @Test
    fun `json round trip`() {
        val config = TaskerConfig(profileId = "p1", profileName = "Work", refreshLocation = true)
        assertEquals(config, TaskerConfig.fromJson(config.toJson()))
    }

    @Test
    fun `blank or invalid json gives defaults`() {
        assertEquals(TaskerConfig(), TaskerConfig.fromJson(null))
        assertEquals(TaskerConfig(), TaskerConfig.fromJson(""))
        assertEquals(TaskerConfig(), TaskerConfig.fromJson("not json"))
    }

    @Test
    fun `blurb summarises the action`() {
        assertEquals("Work · refresh location", TaskerConfig("p1", "Work", true).blurb())
        assertEquals("No changes", TaskerConfig().blurb())
    }
}
