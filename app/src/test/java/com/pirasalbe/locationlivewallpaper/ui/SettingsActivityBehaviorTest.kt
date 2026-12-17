package com.pirasalbe.locationlivewallpaper.ui

import android.content.res.Configuration
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.pirasalbe.locationlivewallpaper.data.Background
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.Net
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.testing.IntegrationTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.Duration
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Behavior of the settings screen while its pages are extracted into their own files:
 * every tab builds, controls save the right setting, and full screen toggles the chrome.
 */
@Category(IntegrationTest::class)
@RunWith(RobolectricTestRunner::class)
class SettingsActivityBehaviorTest {
    private lateinit var controller: ActivityController<SettingsActivity>
    private lateinit var activity: SettingsActivity
    private val realDownload = Net.download
    private val activationExecutor = Executors.newSingleThreadExecutor()

    @Before
    fun setUp() {
        // The preview renders after a short debounce; keep it off the network.
        Net.download = { _, target ->
            target.writeText("not an image")
            true
        }
        controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        activity = controller.get()
        // Photo/export work runs where it is called; activation keeps a thread that
        // settleActivation can wait for instead of sleeping.
        activity.ioExec = Executor { it.run() }
        activity.runInBackground = { work -> activationExecutor.execute(work) }
    }

    @After
    fun tearDown() {
        Net.download = realDownload
        activationExecutor.shutdownNow()
        // A test may leave a recreate() queued; run it now, while the controller is alive,
        // instead of letting it fail the next test's setUp.
        drainMainLooper()
        if (::activity.isInitialized && !activity.isDestroyed) controller.pause().stop().destroy()
    }

    private fun drainMainLooper() {
        repeat(10) {
            try {
                shadowOf(Looper.getMainLooper()).idle()
                return
            } catch (_: IllegalStateException) {
                // The queued task targeted an already destroyed activity: keep draining.
            }
        }
    }

    private fun descendants(group: ViewGroup): Sequence<View> =
        sequence {
            for (index in 0 until group.childCount) {
                val child = group.getChildAt(index)
                yield(child)
                if (child is ViewGroup) yieldAll(descendants(child))
            }
        }

    private fun views(): Sequence<View> = descendants(activity.findViewById(android.R.id.content))

    private inline fun <reified T : View> find(predicate: (T) -> Boolean): T = views().filterIsInstance<T>().first(predicate)

    /** Runs delayed posts: the 250 ms preview render and the 600 ms auto-save. */
    private fun idle(millis: Long = 800) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    private fun tab(label: String): TabLayout.Tab {
        val layout = find<TabLayout> { true }
        return (0 until layout.tabCount).map { layout.getTabAt(it)!! }.first { it.text == label }
    }

    private fun text(value: String): TextView = find<TextView> { it.text == value }

    /** Creates a profile through the header button, as a user would. */
    private fun createProfileThroughUi(name: String): Prefs.Profile {
        find<ImageButton> { it.contentDescription == "New profile" }.performClick()
        idle()
        val dialog = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val input =
            descendants(dialog.window!!.decorView as ViewGroup)
                .filterIsInstance<EditText>()
                .first()
        input.setText(name)
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        activity = controller.get()
        return Prefs.profiles(activity).first { it.name == name }
    }

    /** Picks the profile at [index] in the header picker; the screen reloads as its draft. */
    private fun selectDraftThroughPicker(index: Int) {
        find<MaterialButton> { it.contentDescription == "Select profile" }.performClick()
        idle()
        (ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog).listView
            .performItemClick(null, index, index.toLong())
        idle()
        activity = controller.get()
    }

    /** Waits for the activation thread to finish, then runs its posted recreate(). */
    private fun settleActivation() {
        activationExecutor.submit {}.get(5, TimeUnit.SECONDS)
        shadowOf(Looper.getMainLooper()).idle()
        activity = controller.get()
    }

    /** Polls main-thread work until [condition] holds; background work is bounded by the test. */
    private fun awaitCondition(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertTrue("the condition was not met in time", condition())
    }

    @Test
    fun `every page tab shows its page`() {
        assertTrue(text("Mode").isShown)

        tab("Photo").select()
        idle()
        assertTrue(text("Background photo").isShown)
        assertFalse(text("Mode").isShown)

        tab("Overlay").select()
        idle()
        assertTrue(text("Location details").isShown)
    }

    @Test
    fun `tapping Earth saves it in the profile`() {
        find<MaterialButton> { it.text == "Earth" }.performClick()
        idle()
        assertTrue(Prefs.load(activity).earth)
    }

    @Test
    fun `toggling the weather overlay saves it in the profile`() {
        tab("Overlay").select()
        idle()
        find<MaterialSwitch> { it.text == "Show weather" }.performClick()
        idle()
        assertTrue(Prefs.load(activity).weatherEnabled)
    }

    @Test
    fun `the settings destination shows the shared settings`() {
        val nav = find<BottomNavigationView> { true }
        nav.selectedItemId = nav.menu.getItem(1).itemId
        idle()
        assertTrue(text("API keys").isShown)
        assertTrue(text("Advanced").isShown)
    }

    @Test
    fun `the info destination shows the version`() {
        val nav = find<BottomNavigationView> { true }
        nav.selectedItemId = nav.menu.getItem(2).itemId
        idle()
        assertTrue(find<TextView> { it.text.startsWith("Version ") }.isShown)
    }

    @Test
    fun `full screen hides the chrome and restores it`() {
        val toggle = find<FloatingActionButton> { it.contentDescription == "Show full-screen preview" }
        toggle.performClick()
        idle()
        assertFalse(find<BottomNavigationView> { true }.isShown)
        assertFalse(find<TabLayout> { true }.isShown)

        toggle.performClick()
        idle()
        assertTrue(find<BottomNavigationView> { true }.isShown)
        assertTrue(find<TabLayout> { true }.isShown)
    }

    @Test
    fun `choosing a map style saves it in the profile`() {
        val box = find<TextInputLayout> { it.hint == "Style" }
        val field = descendants(box).filterIsInstance<MaterialAutoCompleteTextView>().first()
        // Position 2 is MapStyle.DARK (Voyager, Light, Dark...), as the dropdown would report it.
        field.onItemClickListener!!.onItemClick(null, field, 2, 2)
        idle()
        assertEquals(MapStyle.DARK, Prefs.load(activity).style)
    }

    @Test
    fun `typing an API key saves it globally`() {
        val nav = find<BottomNavigationView> { true }
        nav.selectedItemId = nav.menu.getItem(1).itemId
        idle()
        val box = find<TextInputLayout> { it.hint == "CARTO API key" }
        val field = descendants(box).filterIsInstance<TextInputEditText>().first()
        field.setText("test-carto-key")
        idle()
        assertEquals("test-carto-key", Prefs.load(activity).cartoKey)
        assertEquals("test-carto-key", Prefs.store(activity).getString("cartoKey", null))
    }

    @Test
    fun `selecting a profile does not activate it but applying does`() {
        val original = Prefs.activeProfileId(activity)
        val second = Prefs.createProfile(activity, "Second")

        find<MaterialButton> { it.contentDescription == "Select profile" }.performClick()
        idle()
        val dialog = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        dialog.listView.performItemClick(null, 1, 1)
        idle()
        // Picking a profile reloads the screen as a draft.
        activity = controller.get()
        assertEquals("selecting must not switch", original, Prefs.activeProfileId(activity))

        find<MaterialButton> { it.isEnabled && it.text.toString().startsWith("Apply") }.performClick()
        awaitCondition { Prefs.activeProfileId(activity) == second.id }
        settleActivation()
        assertEquals(second.id, Prefs.activeProfileId(activity))
    }

    @Test
    fun `creating a profile selects it without activating it`() {
        val original = Prefs.activeProfileId(activity)

        find<ImageButton> { it.contentDescription == "New profile" }.performClick()
        idle()
        val dialog = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val input =
            descendants(dialog.window!!.decorView as android.view.ViewGroup)
                .filterIsInstance<EditText>()
                .first()
        input.setText("Third")
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        activity = controller.get()

        assertEquals(original, Prefs.activeProfileId(activity))
        assertTrue(Prefs.profiles(activity).any { it.name == "Third" })
        assertTrue(find<MaterialButton> { it.isEnabled && it.text.toString().startsWith("Apply") }.isEnabled)
    }

    @Test
    fun `editing a draft saves it to the draft profile, not the active one`() {
        val activeId = Prefs.activeProfileId(activity)
        val second = Prefs.createProfile(activity, "Second")

        find<MaterialButton> { it.contentDescription == "Select profile" }.performClick()
        idle()
        val dialog = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        dialog.listView.performItemClick(null, 1, 1)
        idle()
        activity = controller.get()
        assertEquals(activeId, Prefs.activeProfileId(activity))

        find<MaterialButton> { it.text == "Earth" }.performClick()
        idle()

        assertTrue("the draft must keep the edit", Prefs.loadFor(activity, second.id).earth)
        assertFalse("the active profile must stay untouched", Prefs.loadFor(activity, activeId).earth)
    }

    @Test
    fun `duplicating a profile selects the copy without activating it`() {
        val activeId = Prefs.activeProfileId(activity)

        val copy = activity.duplicateSelectedProfile()
        idle()

        assertNotNull(copy)
        assertEquals(activeId, Prefs.activeProfileId(activity))
        assertEquals(2, Prefs.profiles(activity).size)
        assertEquals("the copy must be the selection", copy!!.id, activity.selectedProfileId)
        assertTrue(find<MaterialButton> { it.text == "Apply" }.isEnabled)
    }

    @Test
    fun `deleting the selected draft keeps the active profile`() {
        val activeId = Prefs.activeProfileId(activity)
        val second = Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)
        assertEquals(second.id, activity.selectedProfileId)

        activity.deleteProfile(second.id)
        idle()
        activity = controller.get()

        assertEquals(activeId, Prefs.activeProfileId(activity))
        assertEquals(1, Prefs.profiles(activity).size)
        assertEquals(activeId, activity.selectedProfileId)
    }

    @Test
    fun `setting a photo on a draft stores it on the draft and refreshes the preview`() {
        val activeId = Prefs.activeProfileId(activity)
        val second = Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)

        val photo =
            File(activity.cacheDir, "draft-photo.png").apply {
                writeBytes(
                    android.util.Base64.decode(
                        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==",
                        android.util.Base64.DEFAULT,
                    ),
                )
            }
        tab("Photo").select()
        idle()
        find<MaterialButton> { it.text == "Choose photo" }.performClick()
        idle()
        assertEquals("the picker must target the draft", second.id, activity.target.photoTargetId)

        activity.previewBackdrop = null
        activity.importPhoto(android.net.Uri.fromFile(photo))
        awaitCondition { Prefs.profiles(activity).first { it.id == second.id }.photoUri != null }

        assertEquals(
            android.net.Uri.fromFile(photo).toString(),
            Prefs.profiles(activity).first { it.id == second.id }.photoUri,
        )
        assertNull("the active profile must stay untouched", Prefs.profiles(activity).first { it.id == activeId }.photoUri)
        assertNotNull("the preview must show the draft photo", activity.previewBackdrop)
    }

    @Test
    fun `adding and removing a photo edits only the selected profile`() {
        val activeId = Prefs.activeProfileId(activity)
        val photo =
            File(activity.cacheDir, "shared-photo.png").apply {
                writeBytes(
                    android.util.Base64.decode(
                        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==",
                        android.util.Base64.DEFAULT,
                    ),
                )
            }
        val photoUri = android.net.Uri.fromFile(photo).toString()

        // The active profile: add...
        tab("Photo").select()
        idle()
        find<MaterialButton> { it.text == "Choose photo" }.performClick()
        idle()
        activity.importPhoto(android.net.Uri.fromFile(photo))
        awaitCondition { Prefs.profiles(activity).first { it.id == activeId }.photoUri != null }
        val activeWithPhoto = Prefs.profiles(activity).first { it.id == activeId }
        assertEquals(photoUri, activeWithPhoto.photoUri)
        assertTrue("the active profile owns the stored backdrop", activeWithPhoto.photoOwned)
        assertNotNull(activity.previewBackdrop)

        // ...and remove.
        find<MaterialButton> { it.text == "Remove photo" }.performClick()
        idle()
        assertNull(Prefs.profiles(activity).first { it.id == activeId }.photoUri)
        assertFalse(Prefs.profiles(activity).first { it.id == activeId }.photoOwned)
        assertNull("the preview must drop the removed photo", activity.previewBackdrop)
        assertFalse("the stored backdrop is cleared", Background.has(activity))

        // A draft: add...
        val second = Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)
        tab("Photo").select()
        idle()
        find<MaterialButton> { it.text == "Choose photo" }.performClick()
        idle()
        activity.importPhoto(android.net.Uri.fromFile(photo))
        awaitCondition { Prefs.profiles(activity).first { it.id == second.id }.photoUri != null }
        assertEquals(photoUri, Prefs.profiles(activity).first { it.id == second.id }.photoUri)
        assertFalse("a draft never owns the stored backdrop", Prefs.profiles(activity).first { it.id == second.id }.photoOwned)
        assertNull("the active profile must stay untouched", Prefs.profiles(activity).first { it.id == activeId }.photoUri)
        assertNotNull(activity.previewBackdrop)

        // ...and remove.
        find<MaterialButton> { it.text == "Remove photo" }.performClick()
        idle()
        assertNull(Prefs.profiles(activity).first { it.id == second.id }.photoUri)
        assertNull("the active profile must stay untouched", Prefs.profiles(activity).first { it.id == activeId }.photoUri)
        assertNull("the preview must drop the removed photo", activity.previewBackdrop)
    }

    @Test
    fun `a photo picked for the active profile is not imported after switching`() {
        val firstId = Prefs.activeProfileId(activity)
        val second = Prefs.createProfile(activity, "Second")
        val photo =
            File(activity.cacheDir, "race-photo.png").apply {
                writeBytes(
                    android.util.Base64.decode(
                        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==",
                        android.util.Base64.DEFAULT,
                    ),
                )
            }

        // The picker was opened while First was active...
        activity.target.select(firstId)
        activity.target.openPhotoPicker()
        // ...and the user switched to Second before it returned.
        Prefs.setActiveProfile(activity, second.id)
        activity.importPhoto(android.net.Uri.fromFile(photo))
        awaitCondition { Prefs.profiles(activity).first { it.id == firstId }.photoUri != null }

        val picked = Prefs.profiles(activity).first { it.id == firstId }
        assertEquals(android.net.Uri.fromFile(photo).toString(), picked.photoUri)
        assertFalse("the stored backdrop belongs to the new active profile", picked.photoOwned)
        assertFalse("no backdrop was imported for the old one", Background.has(activity))
    }

    @Test
    fun `a photo picked for a profile deleted meanwhile is not saved`() {
        val ghost = Prefs.createProfile(activity, "Ghost")
        activity.target.select(ghost.id)
        activity.target.openPhotoPicker()
        Prefs.deleteProfile(activity, ghost.id)
        val photo =
            File(activity.cacheDir, "ghost-photo.png").apply {
                writeBytes(byteArrayOf(1, 2, 3))
            }

        activity.importPhoto(android.net.Uri.fromFile(photo))
        idle()

        assertTrue("no profile must receive the photo", Prefs.profiles(activity).all { it.photoUri == null })
    }

    @Test
    fun `a draft id saved before its profile was deleted is ignored`() {
        val activeId = Prefs.activeProfileId(activity)
        val ghost = Prefs.createProfile(activity, "Ghost")
        Prefs.deleteProfile(activity, ghost.id)

        activity.intent.putExtra(SettingsActivity.EXTRA_DRAFT_PROFILE, ghost.id)
        activity.recreate()
        idle()
        activity = controller.get()

        assertEquals(activeId, activity.selectedProfileId)
    }

    @Test
    fun `the picker lists every profile with its full name`() {
        Prefs.createProfile(activity, "A very long profile name that should not be cut in the picker")
        find<MaterialButton> { it.contentDescription == "Select profile" }.performClick()
        idle()

        val dialog = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val items = (0 until dialog.listView.adapter.count).map { dialog.listView.adapter.getItem(it) as String }

        assertEquals(Prefs.profiles(activity).map { it.name }, items)
    }

    @Test
    fun `applying a draft keeps its photo`() {
        val second = Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)
        val photo =
            File(activity.cacheDir, "apply-photo.png").apply {
                writeBytes(
                    android.util.Base64.decode(
                        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==",
                        android.util.Base64.DEFAULT,
                    ),
                )
            }
        tab("Photo").select()
        idle()
        find<MaterialButton> { it.text == "Choose photo" }.performClick()
        idle()
        activity.importPhoto(android.net.Uri.fromFile(photo))
        awaitCondition { Prefs.profiles(activity).first { it.id == second.id }.photoUri != null }

        find<MaterialButton> { it.text == "Apply" }.performClick()
        awaitCondition { Prefs.profiles(activity).first { it.id == second.id }.photoOwned }
        settleActivation()

        val applied = Prefs.profiles(activity).first { it.id == second.id }
        assertEquals(android.net.Uri.fromFile(photo).toString(), applied.photoUri)
        assertTrue("activation imports the photo and takes ownership", applied.photoOwned)
    }

    @Test
    fun `a draft keeps its photo when another draft is selected`() {
        val first = Prefs.createProfile(activity, "First draft")
        val second = Prefs.createProfile(activity, "Second draft")
        Prefs.setProfilePhoto(activity, first.id, "content://photos/first.png")
        selectDraftThroughPicker(1)
        assertEquals(first.id, activity.selectedProfileId)
        selectDraftThroughPicker(2)
        assertEquals(second.id, activity.selectedProfileId)

        assertEquals("content://photos/first.png", Prefs.profiles(activity).first { it.id == first.id }.photoUri)
        assertNull(Prefs.profiles(activity).first { it.id == second.id }.photoUri)
    }

    @Test
    fun `the photo page follows the selected profile, not the active one`() {
        val activeId = Prefs.activeProfileId(activity)
        // The active profile owns a stored backdrop and a photo pointer.
        File(activity.filesDir, "background.jpg").writeBytes(byteArrayOf(1, 2, 3))
        Prefs.setProfilePhoto(activity, activeId, "content://photos/active.png", owned = true)
        Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)
        tab("Photo").select()
        idle()

        // The draft has no photo: the active profile's backdrop must not leak into it.
        assertFalse(find<MaterialButton> { it.text == "Remove photo" }.isEnabled)

        // Picking one for the draft enables removal without touching the active profile.
        val photo =
            File(activity.cacheDir, "draft-photo.png").apply {
                writeBytes(
                    android.util.Base64.decode(
                        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==",
                        android.util.Base64.DEFAULT,
                    ),
                )
            }
        find<MaterialButton> { it.text == "Choose photo" }.performClick()
        idle()
        activity.importPhoto(android.net.Uri.fromFile(photo))
        awaitCondition { Prefs.profiles(activity).first { it.name == "Second" }.photoUri != null }

        assertTrue("the draft has a photo now", find<MaterialButton> { it.text == "Remove photo" }.isEnabled)
        assertNotNull("the preview must show the draft photo", activity.previewBackdrop)
        assertEquals("content://photos/active.png", Prefs.profiles(activity).first { it.id == activeId }.photoUri)

        find<MaterialButton> { it.text == "Remove photo" }.performClick()
        idle()
        assertNull("the preview must drop the removed photo", activity.previewBackdrop)
        assertNull(Prefs.profiles(activity).first { it.name == "Second" }.photoUri)
        assertEquals(
            "the active photo must survive",
            "content://photos/active.png",
            Prefs.profiles(activity).first { it.id == activeId }.photoUri,
        )
    }

    @Test
    fun `creating, editing and deleting a draft keeps the active profile`() {
        val activeId = Prefs.activeProfileId(activity)
        val activeBefore = Prefs.loadFor(activity, activeId)

        val draft = createProfileThroughUi("Third")
        assertEquals(activeId, Prefs.activeProfileId(activity))
        assertEquals(draft.id, activity.selectedProfileId)

        find<MaterialButton> { it.text == "Earth" }.performClick()
        idle()
        assertTrue("the edit must stay in the draft", Prefs.loadFor(activity, draft.id).earth)
        assertEquals("the active profile must stay untouched", activeBefore, Prefs.loadFor(activity, activeId))

        activity.deleteProfile(draft.id)
        idle()
        activity = controller.get()

        assertEquals(activeId, Prefs.activeProfileId(activity))
        assertEquals(activeBefore, Prefs.loadFor(activity, activeId))
        assertEquals(1, Prefs.profiles(activity).size)
    }

    @Test
    fun `a second draft does not leak into the first when it is deleted`() {
        val activeId = Prefs.activeProfileId(activity)
        val first = createProfileThroughUi("First draft")
        find<MaterialButton> { it.text == "Earth" }.performClick()
        idle()
        assertTrue(Prefs.loadFor(activity, first.id).earth)

        val second = createProfileThroughUi("Second draft")
        assertFalse("a new draft starts from defaults", Prefs.loadFor(activity, second.id).earth)
        find<MaterialButton> { it.text == "Earth" }.performClick()
        idle()
        assertTrue(Prefs.loadFor(activity, second.id).earth)

        find<MaterialButton> { it.text == "Map" }.performClick()
        idle()
        assertFalse(Prefs.loadFor(activity, second.id).earth)
        assertTrue("the first draft must not follow the second", Prefs.loadFor(activity, first.id).earth)

        activity.deleteProfile(second.id)
        idle()
        activity = controller.get()

        assertEquals(activeId, Prefs.activeProfileId(activity))
        assertTrue("the original draft must survive", Prefs.loadFor(activity, first.id).earth)
        assertEquals(2, Prefs.profiles(activity).size)
    }

    @Test
    fun `the picker marks the selected profile`() {
        Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)

        find<MaterialButton> { it.contentDescription == "Select profile" }.performClick()
        idle()

        val dialog = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        assertEquals("the draft must be checked", 1, dialog.listView.checkedItemPosition)
    }

    @Test
    fun `leaving the screen does not activate the draft`() {
        val activeId = Prefs.activeProfileId(activity)
        Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)

        // onStop persists the screen's edits into the draft; it must never activate it.
        controller.pause().stop()

        assertEquals(activeId, Prefs.activeProfileId(activity))
        controller.destroy()
    }

    @Test
    fun `picking the active profile clears the draft`() {
        val activeId = Prefs.activeProfileId(activity)
        Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)

        selectDraftThroughPicker(0)

        assertEquals(activeId, activity.selectedProfileId)
        assertFalse("Apply needs a draft", find<MaterialButton> { it.text == "Apply" }.isEnabled)
    }

    @Test
    fun `a draft survives a rotation`() {
        val second = Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)
        val before = activity

        val rotated =
            Configuration(activity.resources.configuration).apply {
                orientation = Configuration.ORIENTATION_LANDSCAPE
            }
        controller.configurationChange(rotated)
        activity = controller.get()

        // The manifest does not handle orientation, so the activity is recreated from the
        // saved instance state and must reload the draft.
        org.junit.Assert.assertNotSame("rotation must recreate the screen", before, activity)
        assertEquals(second.id, activity.selectedProfileId)
        org.junit.Assert.assertNotEquals("a rotation must not activate it", second.id, Prefs.activeProfileId(activity))
    }

    @Test
    fun `applying a draft activates it with the edited values`() {
        val activeId = Prefs.activeProfileId(activity)
        val second = Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)
        find<MaterialButton> { it.text == "Earth" }.performClick()
        idle()

        find<MaterialButton> { it.text == "Apply" }.performClick()
        awaitCondition { Prefs.activeProfileId(activity) == second.id }
        settleActivation()

        assertEquals(second.id, Prefs.activeProfileId(activity))
        assertTrue("the draft values must be applied", Prefs.loadFor(activity, second.id).earth)
        assertFalse(Prefs.loadFor(activity, activeId).earth)
    }

    @Test
    fun `applying a newly created profile activates its defaults`() {
        val created = createProfileThroughUi("Fourth")

        find<MaterialButton> { it.text == "Apply" }.performClick()
        awaitCondition { Prefs.activeProfileId(activity) == created.id }
        settleActivation()

        assertEquals(created.id, Prefs.activeProfileId(activity))
        assertFalse("a new profile starts from defaults", Prefs.loadFor(activity, created.id).earth)
    }

    @Test
    fun `renaming targets the selected draft`() {
        val activeId = Prefs.activeProfileId(activity)
        val activeName = Prefs.activeProfile(activity).name
        val second = Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)

        activity.renameSelectedProfile("Renamed")
        activity = controller.get()

        assertEquals("Renamed", Prefs.profiles(activity).first { it.id == second.id }.name)
        assertEquals(activeName, Prefs.profiles(activity).first { it.id == activeId }.name)
    }

    @Test
    fun `renaming a draft keeps its edits and the active profile`() {
        val activeId = Prefs.activeProfileId(activity)
        val draft = createProfileThroughUi("Draft")
        find<MaterialButton> { it.text == "Earth" }.performClick()
        idle()

        activity.renameSelectedProfile("Renamed")
        activity = controller.get()
        // A second edit after the rename must still land in the same profile.
        find<MaterialButton> { it.text == "Map" }.performClick()
        idle()

        assertEquals("Renamed", Prefs.profiles(activity).first { it.id == draft.id }.name)
        assertFalse(Prefs.loadFor(activity, draft.id).earth)
        assertEquals(activeId, Prefs.activeProfileId(activity))
    }

    @Test
    fun `renaming a draft then applying activates the renamed profile`() {
        val draft = createProfileThroughUi("Draft")
        find<MaterialButton> { it.text == "Earth" }.performClick()
        idle()
        activity.renameSelectedProfile("Renamed")
        activity = controller.get()

        find<MaterialButton> { it.text == "Apply" }.performClick()
        awaitCondition { Prefs.activeProfileId(activity) == draft.id }
        settleActivation()

        assertEquals(draft.id, Prefs.activeProfileId(activity))
        assertEquals("Renamed", Prefs.activeProfile(activity).name)
        assertTrue("the edit before the rename must survive", Prefs.loadFor(activity, draft.id).earth)
    }

    @Test
    fun `renaming a draft then deleting keeps the active profile`() {
        val activeId = Prefs.activeProfileId(activity)
        val draft = createProfileThroughUi("Draft")
        activity.renameSelectedProfile("Renamed")
        activity = controller.get()

        activity.deleteProfile(draft.id)
        idle()
        activity = controller.get()

        assertEquals(activeId, Prefs.activeProfileId(activity))
        assertTrue(Prefs.profiles(activity).none { it.id == draft.id })
    }

    @Test
    fun `renaming the active profile keeps it active`() {
        val activeId = Prefs.activeProfileId(activity)

        activity.renameSelectedProfile("Default renamed")
        activity = controller.get()

        assertEquals(activeId, Prefs.activeProfileId(activity))
        assertEquals("Default renamed", Prefs.profiles(activity).first { it.id == activeId }.name)
    }

    @Test
    fun `deleting the active profile activates the first remaining`() {
        val second = Prefs.createProfile(activity, "Second")
        val activeId = Prefs.activeProfileId(activity)

        activity.deleteProfile(activeId)
        awaitCondition { Prefs.activeProfileId(activity) != activeId }
        settleActivation()

        assertEquals(second.id, Prefs.activeProfileId(activity))
    }

    @Test
    fun `the header labels share a row without overlapping`() {
        createProfileThroughUi("A very long profile name that should truncate")

        val mapLabel = find<TextView> { it.text.startsWith("Map ·") || it.text.startsWith("Earth ·") }
        val status = find<TextView> { it.text.startsWith("Selected:") }

        // The visual truncation is checked on a device; here we lock the layout contract.
        assertSame("both labels live in the same row", mapLabel.parent, status.parent)
        assertTrue("the status must start at or after the map label ends (no overlap)", status.left >= mapLabel.right)
        assertEquals("the labels must be vertically aligned", mapLabel.top, status.top)
        assertEquals("the status is right-aligned", (status.parent as View).width, status.right)
        assertEquals("the status stays on one line", 1, status.maxLines)
        assertEquals("the status truncates", android.text.TextUtils.TruncateAt.END, status.ellipsize)
        assertEquals(
            "the status is capped",
            (180 * activity.resources.displayMetrics.density).toInt(),
            status.maxWidth,
        )
        assertTrue("the map label keeps the remaining width", mapLabel.width > 0)
    }

    @Test
    fun `a new profile starts from default values, not from the edited draft`() {
        val first = createProfileThroughUi("First draft")
        find<MaterialButton> { it.text == "Earth" }.performClick()
        idle()
        assertTrue(Prefs.loadFor(activity, first.id).earth)

        val second = createProfileThroughUi("Second draft")

        assertFalse("a new profile must start from defaults", Prefs.loadFor(activity, second.id).earth)
        assertTrue("the edited draft must keep its values", Prefs.loadFor(activity, first.id).earth)
    }

    @Test
    fun `editing the active profile does not change a draft`() {
        val activeId = Prefs.activeProfileId(activity)
        val second = Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)
        assertEquals(second.id, activity.selectedProfileId)

        // Back to the active profile and edit it there.
        selectDraftThroughPicker(0)
        assertEquals(activeId, activity.selectedProfileId)
        find<MaterialButton> { it.text == "Earth" }.performClick()
        idle()

        assertTrue(Prefs.loadFor(activity, activeId).earth)
        assertFalse("the draft must not follow the active profile", Prefs.loadFor(activity, second.id).earth)
    }

    @Test
    fun `removing a draft photo does not clear the active profile photo`() {
        val activeId = Prefs.activeProfileId(activity)
        val activePhoto = "content://photos/active.png"
        Prefs.setProfilePhoto(activity, activeId, activePhoto, owned = true)
        val second = Prefs.createProfile(activity, "Second")
        selectDraftThroughPicker(1)
        Prefs.setProfilePhoto(activity, second.id, "content://photos/draft.png")

        tab("Photo").select()
        idle()
        find<MaterialButton> { it.text == "Remove photo" }.performClick()
        idle()

        assertNull(Prefs.profiles(activity).first { it.id == second.id }.photoUri)
        val stillActive = Prefs.profiles(activity).first { it.id == activeId }
        assertEquals("the active photo must survive", activePhoto, stillActive.photoUri)
        assertTrue("the stored backdrop still belongs to the active profile", stillActive.photoOwned)
    }
}
