package com.pirasalbe.locationlivewallpaper.widget.ui

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.RadioButton
import androidx.test.core.app.ApplicationProvider
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.widget.data.WidgetStore
import com.pirasalbe.locationlivewallpaper.widget.provider.MapWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController

/** Picking a widget's profile: preselection, save, cancel and back. */
@RunWith(RobolectricTestRunner::class)
class WidgetConfigActivityTest {
    private lateinit var context: Context
    private lateinit var store: WidgetStore
    private lateinit var secondProfile: Prefs.Profile

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = WidgetStore(context)
        store.allAppWidgetIds().forEach { appWidgetId -> store.unbind(appWidgetId) }
        secondProfile = Prefs.createProfile(context, "Second")
    }

    @Test
    fun `saving a selection writes the binding and returns RESULT_OK`() {
        val controller = launchConfigActivity(appWidgetId = 11)
        val activity = controller.get()

        assertFalse(saveButton(activity).isEnabled)
        radioButtonWithText(activity, secondProfile.name).performClick()
        assertTrue(saveButton(activity).isEnabled)
        saveButton(activity).performClick()

        assertEquals(secondProfile.id, store.profileIdFor(appWidgetId = 11))
        assertTrue(activity.isFinishing)
        val shadowActivity = Shadows.shadowOf(activity)
        assertEquals(Activity.RESULT_OK, shadowActivity.resultCode)
        assertEquals(11, shadowActivity.resultIntent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID))
        val updateBroadcast =
            Shadows.shadowOf(context.applicationContext as Application).broadcastIntents
                .single { broadcastIntent -> broadcastIntent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE }
        assertEquals(AppWidgetManager.ACTION_APPWIDGET_UPDATE, updateBroadcast.action)
        assertEquals(
            ComponentName(context, MapWidgetProvider::class.java),
            updateBroadcast.component,
        )
        assertTrue(
            updateBroadcast.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)?.contains(11) == true,
        )
    }

    @Test
    fun `the bound profile is preselected when the screen opens`() {
        store.bind(appWidgetId = 11, profileId = secondProfile.id)

        val controller = launchConfigActivity(appWidgetId = 11)
        val activity = controller.get()

        assertTrue(radioButtonWithText(activity, secondProfile.name).isChecked)
        assertFalse(radioButtonWithText(activity, "Default").isChecked)
        assertTrue(saveButton(activity).isEnabled)
    }

    @Test
    fun `a deleted binding opens with nothing selected and saving rebinds it`() {
        store.bind(appWidgetId = 11, profileId = "missing-profile")

        val controller = launchConfigActivity(appWidgetId = 11)
        val activity = controller.get()

        assertFalse(saveButton(activity).isEnabled)
        radioButtonWithText(activity, "Default").performClick()
        assertTrue(saveButton(activity).isEnabled)
        saveButton(activity).performClick()

        val defaultProfile = Prefs.profiles(context).first { profile -> profile.name == "Default" }
        assertEquals(defaultProfile.id, store.profileIdFor(appWidgetId = 11))
        assertEquals(Activity.RESULT_OK, Shadows.shadowOf(activity).resultCode)
    }

    @Test
    fun `cancel returns RESULT_CANCELED and changes nothing`() {
        store.bind(appWidgetId = 11, profileId = secondProfile.id)

        val controller = launchConfigActivity(appWidgetId = 11)
        val activity = controller.get()
        radioButtonWithText(activity, "Default").performClick()
        cancelButton(activity).performClick()

        assertEquals(Activity.RESULT_CANCELED, Shadows.shadowOf(activity).resultCode)
        assertEquals(secondProfile.id, store.profileIdFor(appWidgetId = 11))
    }

    @Test
    fun `back returns RESULT_CANCELED and changes nothing`() {
        store.bind(appWidgetId = 11, profileId = secondProfile.id)

        val controller = launchConfigActivity(appWidgetId = 11)
        val activity = controller.get()
        radioButtonWithText(activity, "Default").performClick()
        activity.onBackPressedDispatcher.onBackPressed()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals(Activity.RESULT_CANCELED, Shadows.shadowOf(activity).resultCode)
        assertEquals(secondProfile.id, store.profileIdFor(appWidgetId = 11))
    }

    @Test
    fun `a missing widget id cancels immediately`() {
        val intent = Intent(context, WidgetConfigActivity::class.java)
        val controller = Robolectric.buildActivity(WidgetConfigActivity::class.java, intent).setup()
        val activity = controller.get()

        assertTrue(activity.isFinishing)
        assertEquals(Activity.RESULT_CANCELED, Shadows.shadowOf(activity).resultCode)
    }

    private fun launchConfigActivity(appWidgetId: Int): ActivityController<WidgetConfigActivity> {
        val intent =
            Intent(context, WidgetConfigActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
        return Robolectric.buildActivity(WidgetConfigActivity::class.java, intent).setup()
    }

    private fun radioButtonWithText(
        activity: WidgetConfigActivity,
        text: String,
    ): RadioButton = findViewWithText(activity.window.decorView, text) as RadioButton

    private fun saveButton(activity: WidgetConfigActivity): Button =
        findViewWithText(activity.window.decorView, context.getString(R.string.save)) as Button

    private fun cancelButton(activity: WidgetConfigActivity): Button =
        findViewWithText(activity.window.decorView, context.getString(R.string.cancel)) as Button

    private fun findViewWithText(
        rootView: View,
        text: String,
    ): View {
        if (rootView is Button && rootView.text.toString() == text) return rootView
        if (rootView is RadioButton && rootView.text.toString() == text) return rootView
        if (rootView is ViewGroup) {
            for (childIndex in 0 until rootView.childCount) {
                val childView = rootView.getChildAt(childIndex)
                try {
                    return findViewWithText(childView, text)
                } catch (_: AssertionError) {
                    continue
                }
            }
        }
        throw AssertionError("No view with text: $text")
    }
}
