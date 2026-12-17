package com.pirasalbe.lint

import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UElement

/**
 * Flags direct reads of the active profile, or of the stored backdrop, from the settings page
 * builders. They must go through `ProfileTarget` via `SettingsActivity`, so a page can never show
 * or edit the active profile while a draft is selected.
 */
class ActiveProfileInSettingsPageDetector : Detector(), SourceCodeScanner {
    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(UCallExpression::class.java)

    override fun createUastHandler(context: JavaContext): UElementHandler =
        object : UElementHandler() {
            override fun visitCallExpression(node: UCallExpression) {
                if (!isSettingsPage(context)) return
                val method = node.resolve() ?: return
                val owner = method.containingClass?.qualifiedName ?: return
                if ("$owner.${method.name}" !in GUARDED_CALLS) return
                context.report(
                    ISSUE,
                    node,
                    context.getLocation(node),
                    "Settings pages target ProfileTarget.selectedId: do not read the active " +
                        "profile or the stored backdrop directly",
                )
            }
        }

    private fun isSettingsPage(context: JavaContext): Boolean = context.file.path.replace('\\', '/').contains("/ui/settings/")

    companion object {
        /** Calls that bypass the draft selection; the allowlist is empty on purpose. */
        private val GUARDED_CALLS =
            setOf(
                "com.pirasalbe.locationlivewallpaper.data.Prefs.activeProfile",
                "com.pirasalbe.locationlivewallpaper.data.Prefs.activeProfileId",
                "com.pirasalbe.locationlivewallpaper.data.Background.has",
            )

        val ISSUE: Issue =
            Issue.create(
                id = "ActiveProfileInSettingsPage",
                briefDescription = "Settings page reads the active profile directly",
                explanation =
                    "The settings pages must act on ProfileTarget.selectedId, which is the active " +
                        "profile or the draft being edited. Reading Prefs.activeProfile, " +
                        "Prefs.activeProfileId or Background.has from a page bypasses that selection.",
                category = Category.CORRECTNESS,
                priority = 8,
                severity = Severity.ERROR,
                implementation = Implementation(ActiveProfileInSettingsPageDetector::class.java, Scope.JAVA_FILE_SCOPE),
            )
    }
}
