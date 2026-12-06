package de.zerogallery.ui.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.net.toUri

/**
 * Runtime permissions required to read photos and videos from the device's MediaStore.
 *
 * Uses the granular per-media-type permissions introduced in API 33 (Android 13), falling back
 * to the legacy, coarser storage permission on older platform versions.
 */
object MediaPermissions {

    val required: Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /**
     * Whether [required] has already been granted, e.g. from a previous app launch or because the
     * user granted it from the system Settings screen. Used so the app remembers a prior grant
     * instead of always showing the permission rationale screen again on every cold start.
     */
    fun hasAll(context: Context): Boolean = required.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Whether the "All files access" special permission (see [de.zerogallery.data.filesystem
     * .HiddenMediaScanner]) is currently granted. Below API 30 (where this special permission
     * doesn't exist at all), [required] being granted already covers the whole of external
     * storage, so this is unconditionally `true` there instead.
     */
    fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    /**
     * The system Settings screen that lets the user grant/revoke "All files access" for this app
     * specifically - unlike a normal runtime permission, there's no in-app request dialog for
     * this one at all, only this screen. Only ever called while [hasAllFilesAccess] is already
     * `false`, which itself implies API 30+ (see above); the explicit SDK check below is spelled
     * out again regardless, since lint's `NewApi` check can't follow that guarantee across the
     * function call boundary (same reasoning as [de.zerogallery.data.mediastore.MediaDeleter
     * .createDeleteRequest]'s).
     */
    fun allFilesAccessSettingsIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
        }
        val perApp = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            "package:${context.packageName}".toUri(),
        )
        return if (perApp.resolveActivity(context.packageManager) != null) {
            perApp
        } else {
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        }
    }
}

