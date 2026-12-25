package com.pirasalbe.locationlivewallpaper.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Bindings are device-local: widget id -> profile id, kept until reconfigured or removed. */
@RunWith(RobolectricTestRunner::class)
class WidgetStoreTest {
    private lateinit var context: Context
    private lateinit var store: WidgetStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = WidgetStore(context)
        store.allAppWidgetIds().forEach { appWidgetId -> store.unbind(appWidgetId) }
    }

    @Test
    fun `binding a widget and reading it back`() {
        store.bind(appWidgetId = 11, profileId = "default")

        assertEquals("default", store.profileIdFor(appWidgetId = 11))
    }

    @Test
    fun `rebinding a widget replaces its profile`() {
        store.bind(appWidgetId = 11, profileId = "default")
        store.bind(appWidgetId = 11, profileId = "photo-profile")

        assertEquals("photo-profile", store.profileIdFor(appWidgetId = 11))
    }

    @Test
    fun `unbinding one widget leaves the others untouched`() {
        store.bind(appWidgetId = 11, profileId = "default")
        store.bind(appWidgetId = 12, profileId = "photo-profile")

        store.unbind(appWidgetId = 11)

        assertNull(store.profileIdFor(appWidgetId = 11))
        assertEquals("photo-profile", store.profileIdFor(appWidgetId = 12))
    }

    @Test
    fun `a binding to a deleted profile is kept and reported unresolved`() {
        store.bind(appWidgetId = 11, profileId = "deleted-profile")

        assertEquals("deleted-profile", store.profileIdFor(appWidgetId = 11))
        assertTrue(
            store.hasUnresolvedBinding(
                appWidgetId = 11,
                existingProfileIds = setOf("default", "photo-profile"),
            ),
        )
        assertFalse(
            store.hasUnresolvedBinding(
                appWidgetId = 11,
                existingProfileIds = setOf("default", "deleted-profile"),
            ),
        )
    }

    @Test
    fun `the mapping survives a new store instance`() {
        store.bind(appWidgetId = 11, profileId = "default")

        val reopenedStore = WidgetStore(context)

        assertEquals("default", reopenedStore.profileIdFor(appWidgetId = 11))
        assertEquals(listOf(11), reopenedStore.allAppWidgetIds())
    }

    @Test
    fun `an unknown widget id returns null instead of throwing`() {
        assertNull(store.profileIdFor(appWidgetId = 99))
        assertFalse(
            store.hasUnresolvedBinding(
                appWidgetId = 99,
                existingProfileIds = setOf("default"),
            ),
        )
    }

    @Test
    fun `binding an invalid widget id is ignored`() {
        store.bind(appWidgetId = 0, profileId = "default")

        assertNull(store.profileIdFor(appWidgetId = 0))
        assertEquals(emptyList<Int>(), store.allAppWidgetIds())
    }

    @Test
    fun `widgets bound to a profile can be listed for the delete warning`() {
        store.bind(appWidgetId = 11, profileId = "default")
        store.bind(appWidgetId = 12, profileId = "default")
        store.bind(appWidgetId = 13, profileId = "photo-profile")

        assertEquals(
            listOf(11, 12),
            store.appWidgetIdsForProfile(profileId = "default"),
        )
        assertEquals(
            emptyList<Int>(),
            store.appWidgetIdsForProfile(profileId = "unbound-profile"),
        )
    }
}
