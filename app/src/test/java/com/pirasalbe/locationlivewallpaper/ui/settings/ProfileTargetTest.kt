package com.pirasalbe.locationlivewallpaper.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Locks the selection contract: a draft is edited but never treated as the active profile. */
class ProfileTargetTest {
    @Test
    fun `a new target selects the active profile`() {
        val target = ProfileTarget("default")

        assertEquals("default", target.activeId)
        assertEquals("default", target.selectedId)
        assertFalse(target.isDraft)
        assertNull(target.draftId())
    }

    @Test
    fun `a restored draft id is the selection`() {
        val target = ProfileTarget("default", draftId = "second")

        assertEquals("default", target.activeId)
        assertEquals("second", target.selectedId)
        assertEquals("second", target.draftId())
        assertTrue(target.isDraft)
    }

    @Test
    fun `selecting null goes back to the active profile`() {
        val target = ProfileTarget("default", draftId = "second")

        assertTrue(target.select(null))

        assertEquals("default", target.selectedId)
        assertFalse(target.isDraft)
        assertNull(target.draftId())
    }

    @Test
    fun `select reports whether the selection changed`() {
        val target = ProfileTarget("default")

        assertTrue(target.select("second"))
        assertFalse("selecting the current profile is not a change", target.select("second"))
        assertTrue(target.select("default"))
    }

    @Test
    fun `the photo picker targets the selection`() {
        val target = ProfileTarget("default", draftId = "second")

        target.openPhotoPicker()

        assertEquals("second", target.photoTargetId)
        assertEquals("second", target.consumePhotoTarget())
        assertNull("the target is consumed once", target.photoTargetId)
    }

    @Test
    fun `without a picker the photo belongs to the active profile`() {
        val target = ProfileTarget("default", draftId = "second")

        assertEquals("default", target.consumePhotoTarget())
    }

    @Test
    fun `a photo picked for a deleted profile is not retargeted`() {
        val target = ProfileTarget("default")
        target.select("second")
        target.openPhotoPicker()

        target.sync("default", listOf("default"))

        assertNull(target.consumePhotoTarget())
    }

    @Test
    fun `sync falls back to the active profile when the draft is gone`() {
        val target = ProfileTarget("default", draftId = "second")

        target.sync("default", listOf("default"))

        assertEquals("default", target.selectedId)
        assertFalse(target.isDraft)
    }

    @Test
    fun `sync keeps an existing draft when another profile becomes active`() {
        val target = ProfileTarget("default", draftId = "second")

        target.sync("third", listOf("default", "second", "third"))

        assertEquals("third", target.activeId)
        assertEquals("the draft stays selected", "second", target.selectedId)
        assertTrue(target.isDraft)
    }
}
