package de.zerogallery.data.mediastore

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import de.zerogallery.domain.model.MediaItem
import de.zerogallery.domain.model.MediaSource

/**
 * Deletes photos/videos, split by how each item was found ([MediaItem.source]):
 *
 * - [MediaSource.MEDIA_STORE]: on API 30+, actually deleting one of these normally requires the
 *   user's explicit confirmation via a system dialog (scoped storage) for anything this app
 *   doesn't itself own - [createDeleteRequest] returns the [IntentSender] the caller must launch
 *   (via `ActivityResultContracts.StartIntentSenderForResult`) to show that confirmation. Below
 *   API 30, where scoped storage doesn't apply yet, [delete] can remove it directly instead, with
 *   no dialog at all.
 * - [MediaSource.HIDDEN_FOLDER] (see [de.zerogallery.data.filesystem.HiddenMediaScanner]): never
 *   indexed by `MediaStore` in the first place, so there's no scoped-storage delete-request flow
 *   for it at all - [delete] instead deletes the underlying [MediaItem.file] directly via plain
 *   [java.io.File.delete], the same way that scanner reads it (both rely on the "All files
 *   access" special permission).
 */
object MediaDeleter {

    /**
     * Whether deleting a [MediaSource.MEDIA_STORE] item still needs the system's scoped-storage
     * confirmation dialog (see [createDeleteRequest]) - always `false` below API 30, where scoped
     * storage doesn't apply yet, in which case [delete] can remove it directly instead, with no
     * dialog at all.
     *
     * Also `false` whenever the app already holds the "All files access" special permission
     * ([isExternalStorageManager], granted for [de.zerogallery.data.filesystem.HiddenMediaScanner]'s
     * hidden-folder support): Android then auto-confirms [createDeleteRequest]'s [IntentSender]
     * immediately, with *no dialog ever shown to the user at all* - if this returned `true`
     * regardless, the caller would (wrongly) skip its own confirmation dialog too, assuming the
     * system would show one, and the delete would go through completely silently with no
     * confirmation whatsoever.
     *
     * [isExternalStorageManager] defaults to the real [Environment.isExternalStorageManager] check
     * and [sdkInt] to the real [Build.VERSION.SDK_INT] - both only exist as parameters so tests can
     * inject fixed values instead of either (a plain JVM unit test's `android.jar` stub always
     * reports [Build.VERSION.SDK_INT] as `0`, and can't call real framework methods like
     * [Environment.isExternalStorageManager] at all), with no Android-framework stubbing needed to
     * unit-test this.
     */
    fun needsSystemConfirmation(
        context: Context,
        isExternalStorageManager: Boolean = sdkIntAtLeastR() && Environment.isExternalStorageManager(),
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): Boolean = sdkInt >= Build.VERSION_CODES.R && !isExternalStorageManager

    private fun sdkIntAtLeastR() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /**
     * Returns the confirmation [IntentSender] for deleting [uris] (must all be `content://`
     * `MediaStore` uris), or `null` if none is actually needed (see [needsSystemConfirmation]) or
     * if [uris] is empty. Gated on the real [Build.VERSION.SDK_INT] (not just the [sdkInt]
     * parameter) so lint's `NewApi` check can see the API 30+ guard directly, rather than through
     * a parameter it can't trace back to a real SDK check.
     */
    fun createDeleteRequest(
        context: Context,
        uris: List<Uri>,
        isExternalStorageManager: Boolean = sdkIntAtLeastR() && Environment.isExternalStorageManager(),
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
            uris.isEmpty() ||
            !needsSystemConfirmation(context, isExternalStorageManager, sdkInt)
        ) {
            return null
        }
        return MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
    }

    /**
     * Deletes [items] directly, with no confirmation dialog - appropriate for
     * [MediaSource.HIDDEN_FOLDER] items on any API level, and for [MediaSource.MEDIA_STORE] items
     * whenever [needsSystemConfirmation] is `false` (see [createDeleteRequest] for when it's
     * `true` instead). Returns how many were actually deleted; items that fail (already gone,
     * permission denied, ...) are skipped rather than aborting the whole batch.
     */
    fun delete(context: Context, items: List<MediaItem>): Int {
        var deletedCount = 0
        for (item in items) {
            val deleted = try {
                when (item.source) {
                    MediaSource.HIDDEN_FOLDER -> item.file?.delete() == true
                    MediaSource.MEDIA_STORE -> context.contentResolver.delete(item.uri, null, null) > 0
                }
            } catch (e: Exception) {
                false
            }
            if (deleted) deletedCount++
        }
        return deletedCount
    }
}

