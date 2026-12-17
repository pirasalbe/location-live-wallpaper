package com.pirasalbe.locationlivewallpaper.ui.settings

/**
 * The one answer to "which profile does this screen act on?": the active profile, or a draft
 * picked in the header and not applied yet.
 *
 * It is plain state on purpose - no Android, no [com.pirasalbe.locationlivewallpaper.data.Prefs] -
 * so the decisions that used to be spread over the activity (selection after create, duplicate,
 * apply and delete, and the pending photo target) can be tested directly.
 */
internal class ProfileTarget(
    activeId: String,
    draftId: String? = null,
) {
    /** The profile the wallpaper currently shows; only Apply changes it. */
    var activeId: String = activeId
        private set

    /** The profile every control, the preview and auto-save target. */
    var selectedId: String = draftId ?: activeId
        private set

    /** Profile the photo picker was opened for; its result can arrive after a profile switch. */
    var photoTargetId: String? = null
        private set

    /** True between opening the photo picker and consuming its result. */
    private var photoPickerPending = false

    /** True while the selection is a draft: edited, but not applied. */
    val isDraft: Boolean get() = selectedId != activeId

    /** The draft id to restore after recreation, or null when the active profile is selected. */
    fun draftId(): String? = selectedId.takeIf { it != activeId }

    /** Targets [id] (null means the active profile). Returns true when the selection changed. */
    fun select(id: String?): Boolean {
        val next = id ?: activeId
        if (next == selectedId) return false
        selectedId = next
        return true
    }

    /** Remembers the selection for the photo picker that is about to open. */
    fun openPhotoPicker() {
        photoPickerPending = true
        photoTargetId = selectedId
    }

    /**
     * The profile a returned photo belongs to, consuming the pending target. Without a pending
     * picker this is the active profile; null means the profile it was picked for was deleted
     * meanwhile, so the photo must not land on a different one.
     */
    fun consumePhotoTarget(): String? {
        if (!photoPickerPending) return activeId
        photoPickerPending = false
        val id = photoTargetId
        photoTargetId = null
        return id
    }

    /**
     * Re-reads the profile store: [active] is the current active id and [existingIds] every
     * profile. The selection and the pending photo target fall back to the active profile when
     * they no longer exist (deleted, or replaced by a configuration import). A draft that still
     * exists stays selected even if another profile became active.
     */
    fun sync(
        active: String,
        existingIds: Collection<String>,
    ) {
        activeId = active
        if (selectedId !in existingIds) selectedId = active
        if (photoTargetId != null && photoTargetId !in existingIds) photoTargetId = null
    }
}
