package de.zerogallery.ui.privacy

import android.content.Context
import androidx.core.content.edit

private const val PREFS_NAME = "privacy_mode_settings"
private const val KEY_ACTIVE = "active"
private const val KEY_ITEM_IDS = "item_ids"

/**
 * Persists Privacy mode's "currently active, locked to this set of items" state in plain
 * `SharedPreferences` - across full app restarts, not just [androidx.compose.runtime.saveable
 * .rememberSaveable] (which only survives configuration changes/process death while the system
 * still keeps some trace of the activity around, see [de.zerogallery.ui.gallery.GallerySettings]'s
 * class doc for the same distinction). This is essential for Privacy mode specifically: its entire
 * point is that whoever was just handed the phone can't get back to the full gallery on their own -
 * if force-stopping the app from the recents screen (trivially done by anyone) and relaunching it
 * dropped back into the regular, unrestricted gallery, Privacy mode would offer no real protection
 * at all. [de.zerogallery.ui.gallery.GalleryRoute] re-checks this on every fresh composition
 * (including a cold start) and re-enters the locked viewer immediately if still active, requiring
 * [PrivacyAuthenticator] to succeed before falling through to the normal gallery.
 */
object PrivacySettings {

    fun isActive(context: Context): Boolean = prefs(context).getBoolean(KEY_ACTIVE, false)

    fun loadItemIds(context: Context): Set<Long> =
        prefs(context).getStringSet(KEY_ITEM_IDS, emptySet())
            .orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toSet()

    /** Activates Privacy mode, restricted to [itemIds] - stays active until [deactivate] is called. */
    fun activate(context: Context, itemIds: Set<Long>) {
        prefs(context).edit {
            putBoolean(KEY_ACTIVE, true)
            putStringSet(KEY_ITEM_IDS, itemIds.map { it.toString() }.toSet())
        }
    }

    /** Deactivates Privacy mode - only ever called once [PrivacyAuthenticator] confirms the owner. */
    fun deactivate(context: Context) {
        prefs(context).edit {
            putBoolean(KEY_ACTIVE, false)
            remove(KEY_ITEM_IDS)
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

