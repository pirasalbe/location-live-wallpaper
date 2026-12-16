package com.pirasalbe.locationlivewallpaper.ui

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
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.Net
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.testing.IntegrationTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.time.Duration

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

    @Before
    fun setUp() {
        // The preview renders after a short debounce; keep it off the network.
        Net.download = { _, target ->
            target.writeText("not an image")
            true
        }
        controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        activity = controller.get()
    }

    @After
    fun tearDown() {
        Net.download = realDownload
        controller.pause().stop().destroy()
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
        val deadline = System.currentTimeMillis() + 5_000
        while (Prefs.activeProfileId(activity) != second.id && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idle()
        }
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
}
