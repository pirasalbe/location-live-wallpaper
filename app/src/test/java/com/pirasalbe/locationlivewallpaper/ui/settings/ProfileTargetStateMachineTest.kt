package com.pirasalbe.locationlivewallpaper.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs every short sequence of profile operations - create, duplicate, select, edit, apply,
 * delete, pick a photo - and asserts the invariants the draft bugs violated: the selection always
 * exists, a draft is never mistaken for the active profile, and a photo only lands on the profile
 * it was picked for.
 */
class ProfileTargetStateMachineTest {
    /**
     * In-memory stand-in for the profile store plus the screen's selection. Each operation mirrors
     * what SettingsActivity does with ProfileTarget and Prefs.
     */
    private class World {
        val values = mutableMapOf("default" to "seed")
        val photos = mutableMapOf<String, String>()
        var active = "default"
        val target = ProfileTarget(active)
        private var created = 0

        fun ids(): List<String> = values.keys.toList()

        fun create() {
            val before = values.toMap()
            val id = "p${++created}"
            values[id] = "fresh"
            target.select(id)
            assertEquals("creating selects the new profile", id, target.selectedId)
            assertEquals("creating leaves the other profiles untouched", before, values.filterKeys { it != id })
        }

        fun duplicate() {
            val source = target.selectedId
            val id = "p${++created}"
            values[id] = values.getValue(source)
            target.select(id)
            assertEquals("the copy is selected", id, target.selectedId)
        }

        fun pickOther() {
            ids().firstOrNull { it != target.selectedId }?.let { target.select(it) }
        }

        fun pickActive() {
            target.select(active)
        }

        fun edit() {
            val before = values.toMap()
            values[target.selectedId] = "edited-${++created}"
            val changed = values.keys.filter { before[it] != values[it] }
            assertEquals("an edit only touches the selection", listOf(target.selectedId), changed)
        }

        fun apply() {
            active = target.selectedId
            target.sync(active, ids())
            assertEquals("applying ends the draft", false, target.isDraft)
        }

        fun deleteSelected() {
            if (values.size <= 1) return
            val id = target.selectedId
            values.remove(id)
            photos.remove(id)
            if (id == active) active = ids().first()
            target.sync(active, ids())
        }

        fun deleteActive() {
            if (values.size <= 1) return
            values.remove(active)
            photos.remove(active)
            active = ids().first()
            target.sync(active, ids())
        }

        fun openPicker() {
            target.openPhotoPicker()
        }

        fun photoArrives() {
            val id = target.consumePhotoTarget()
            if (id != null) {
                assertTrue("a photo must never target a deleted profile", id in values)
                photos[id] = "photo-${++created}"
            }
        }

        /** The contract every operation sequence must preserve. */
        fun check(step: String) {
            assertTrue("$step: the active profile must exist", active in values)
            assertEquals("$step: the target must know the active profile", active, target.activeId)
            assertTrue("$step: the selection must exist", target.selectedId in values)
            assertEquals("$step: isDraft must match the ids", target.selectedId != active, target.isDraft)
            assertEquals(
                "$step: the draft id must match the selection",
                target.selectedId.takeIf { it != active },
                target.draftId(),
            )
            assertTrue("$step: a photo must never stay on a deleted profile", photos.keys.all { it in values })
            target.photoTargetId?.let {
                assertTrue("$step: a pending photo target must exist", it in values)
            }
        }
    }

    private val operations: List<Pair<String, World.() -> Unit>> =
        listOf(
            "create" to { create() },
            "duplicate" to { duplicate() },
            "pickOther" to { pickOther() },
            "pickActive" to { pickActive() },
            "edit" to { edit() },
            "apply" to { apply() },
            "deleteSelected" to { deleteSelected() },
            "deleteActive" to { deleteActive() },
            "openPicker" to { openPicker() },
            "photoArrives" to { photoArrives() },
        )

    private fun verify(sequence: List<Pair<String, World.() -> Unit>>) {
        val world = World()
        val trace = StringBuilder()
        sequence.forEach { (name, operation) ->
            trace.append(name).append(" -> ")
            world.operation()
            world.check(trace.toString())
        }
    }

    private fun runAll(prefix: List<Pair<String, World.() -> Unit>>) {
        if (prefix.size == DEPTH) {
            verify(prefix)
            return
        }
        operations.forEach { runAll(prefix + it) }
    }

    @Test
    fun `every short sequence of profile operations keeps the target consistent`() {
        runAll(emptyList())
    }

    private companion object {
        const val DEPTH = 4
    }
}
