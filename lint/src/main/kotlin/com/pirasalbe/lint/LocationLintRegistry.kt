package com.pirasalbe.lint

import com.android.tools.lint.client.api.IssueRegistry
import com.android.tools.lint.client.api.Vendor
import com.android.tools.lint.detector.api.Issue

/** Entry point discovered by lint through META-INF/services. */
class LocationLintRegistry : IssueRegistry() {
    override val issues: List<Issue> = listOf(HardcodedUiStringDetector.ISSUE, ActiveProfileInSettingsPageDetector.ISSUE)
    override val vendor: Vendor =
        Vendor(
            vendorName = "Location Live Wallpaper",
            identifier = "location-live-wallpaper",
            feedbackUrl = "https://github.com/pirasalbe/location-live-wallpaper/issues",
            contact = null,
        )
}
