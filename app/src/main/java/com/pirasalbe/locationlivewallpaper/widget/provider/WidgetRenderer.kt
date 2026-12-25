package com.pirasalbe.locationlivewallpaper.widget.provider

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.RemoteViews
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.Background
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.Loc
import com.pirasalbe.locationlivewallpaper.data.OverlayDetails
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.render.Render
import com.pirasalbe.locationlivewallpaper.widget.data.WidgetStore
import com.pirasalbe.locationlivewallpaper.widget.ui.WidgetConfigActivity

/**
 * Builds the RemoteViews for one widget: the bound profile rendered like the
 * wallpaper, or a placeholder while its binding cannot be resolved. Runs its
 * caller-blocking work (decode, tile/texture fetch) on whatever thread calls it,
 * so the provider always invokes it from its executor seam.
 */
object WidgetRenderer {
    fun remoteViewsFor(
        context: Context,
        appWidgetId: Int,
        fixOverride: Fix? = null,
    ): RemoteViews {
        val store = WidgetStore(context)
        val profileId = store.profileIdFor(appWidgetId)
        val profile =
            Prefs.profiles(context).firstOrNull { candidate -> candidate.id == profileId }
                ?: return placeholderViews(context, appWidgetId)

        val manager = AppWidgetManager.getInstance(context)
        val options = manager.getAppWidgetOptions(appWidgetId)
        val size =
            WidgetSize.fromOptions(
                minimumWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
                maximumWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH),
                minimumHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT),
                maximumHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
            )
        val boundSettings = Prefs.loadFor(context, profile.id)
        // Content is decided by the minimum size: below size class 2 the details
        // box would only turn illegible when the bitmap is scaled down.
        val settings =
            if (size.showsDetails) {
                boundSettings
            } else {
                boundSettings.copy(overlayDetails = OverlayDetails.NEVER)
            }
        val fix = fixOverride ?: Loc.stored(context) ?: Loc.sample()
        val decodedBackdrop = backdropFor(context, profile.id, profile.photoUri)
        val bitmap =
            Render.draw(
                context = context,
                settings = settings,
                fix = fix,
                widthDp = size.renderWidthDp,
                heightDp = size.renderHeightDp,
                backdrop = decodedBackdrop,
                ignoreStoredPhoto = decodedBackdrop == null && profile.id != Prefs.activeProfileId(context),
            )
        decodedBackdrop?.recycle()
        return RemoteViews(context.packageName, R.layout.widget_map).apply {
            setImageViewBitmap(R.id.widget_map_image, bitmap)
            setContentDescription(R.id.widget_map_image, fix.name)
            setOnClickPendingIntent(
                R.id.widget_map_image,
                editPendingIntent(context, appWidgetId),
            )
        }
    }

    private fun placeholderViews(
        context: Context,
        appWidgetId: Int,
    ): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_placeholder).apply {
            setTextViewText(
                R.id.widget_placeholder_text,
                context.getString(R.string.widget_profile_deleted),
            )
            setOnClickPendingIntent(
                R.id.widget_placeholder_text,
                editPendingIntent(context, appWidgetId),
            )
        }

    /**
     * The photo a bound profile draws under its map, without ever storing it:
     * the active profile reads the stored backdrop through Render instead, and
     * any other profile must not leak that backdrop into its own widget.
     */
    private fun backdropFor(
        context: Context,
        profileId: String,
        photoUri: String?,
    ): Bitmap? {
        if (profileId == Prefs.activeProfileId(context) || photoUri.isNullOrBlank()) return null
        return runCatching { Background.decode(context, Uri.parse(photoUri)) }
            .onFailure { error -> AppLog.w("Widget", "Bound profile photo decode failed", error) }
            .getOrNull()
    }

    private fun editPendingIntent(
        context: Context,
        appWidgetId: Int,
    ): PendingIntent {
        val intent =
            Intent(context, WidgetConfigActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        return PendingIntent.getActivity(
            context,
            appWidgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
