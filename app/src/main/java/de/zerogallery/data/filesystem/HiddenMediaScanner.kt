package de.zerogallery.data.filesystem

import android.content.Context
import android.os.Environment
import androidx.core.content.FileProvider
import de.zerogallery.domain.model.MediaItem
import de.zerogallery.domain.model.MediaSource
import de.zerogallery.domain.model.MediaType
import de.zerogallery.ui.permission.MediaPermissions
import java.io.File

/**
 * Finds photos/videos that `MediaStore` is architecturally incapable of ever indexing: the
 * platform's media scanner explicitly skips any directory whose name starts with a dot - exactly
 * the convention several messaging/"vault" apps rely on to hide their media from gallery apps
 * like this one. There is no `MediaStore` query that can surface this content; it was simply
 * never scanned into that database in the first place.
 *
 * Reads via a plain recursive [File] walk of the whole of external storage
 * ([Environment.getExternalStorageDirectory]), gated behind the "All files access" special
 * permission ([MediaPermissions.hasAllFilesAccess]) - the only way to read an arbitrary
 * dot-prefixed folder without the user having to individually pick each one via a folder picker
 * first. [scan] simply returns an empty list until that permission is granted, rather than
 * throwing, so callers can unconditionally merge its result into their regular `MediaStore`-backed
 * list.
 *
 * Each hidden folder found, and everything inside it (recursively), is included - a single
 * dot-prefixed folder several levels deep inside an otherwise perfectly ordinary, non-hidden
 * folder tree is enough to hide everything under it, matching how the vault/messaging apps that
 * rely on this convention actually nest their own storage.
 */
object HiddenMediaScanner {

    private val imageExtensions =
        setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp")
    private val videoExtensions =
        setOf("mp4", "mkv", "webm", "3gp", "3gpp", "mov", "avi", "m4v")

    fun scan(context: Context): List<MediaItem> {
        if (!MediaPermissions.hasAllFilesAccess()) return emptyList()
        val root = Environment.getExternalStorageDirectory() ?: return emptyList()
        return findHiddenFolders(root).flatMap { folder ->
            scanHiddenFolder(context, folder, bucketName = folder.name)
        }
    }

    /** Recursively looks for dot-prefixed directories anywhere under [dir], [dir] itself included. */
    private fun findHiddenFolders(dir: File): List<File> =
        listChildren(dir).flatMap { child ->
            when {
                !child.isDirectory -> emptyList()
                child.name.startsWith(".") -> listOf(child)
                else -> findHiddenFolders(child)
            }
        }

    /** Once inside a hidden folder, every media file below it (recursively) belongs to it. */
    private fun scanHiddenFolder(context: Context, folder: File, bucketName: String): List<MediaItem> =
        listChildren(folder).flatMap { child ->
            if (child.isDirectory) {
                scanHiddenFolder(context, child, bucketName)
            } else {
                listOfNotNull(mediaItemOrNull(context, child, bucketName))
            }
        }

    /**
     * Directory listings can throw [SecurityException] for individual folders even with "All
     * files access" granted (e.g. `Android/data`/`Android/obb` on API 30+, which remain
     * off-limits to every app but the one that owns them) - skipped like an empty folder rather
     * than aborting the whole scan.
     */
    private fun listChildren(dir: File): List<File> =
        runCatching { dir.listFiles()?.toList() }.getOrNull().orEmpty()

    private fun mediaItemOrNull(context: Context, file: File, bucketName: String): MediaItem? {
        val mediaType = when (file.extension.lowercase()) {
            in imageExtensions -> MediaType.IMAGE
            in videoExtensions -> MediaType.VIDEO
            else -> return null
        }
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull() ?: return null
        return MediaItem(
            // Distinguished from regular MediaStore ids (small, sequential autoincrement values)
            // by always setting the highest bit, so a hash collision between the two sources
            // would require an astronomically unlikely coincidence rather than just a common one.
            id = (1L shl 62) or (file.absolutePath.hashCode().toLong() and 0x3FFFFFFFL),
            uri = uri,
            displayName = file.name,
            mediaType = mediaType,
            dateAddedSeconds = file.lastModified() / 1000,
            sizeBytes = file.length(),
            bucketName = bucketName,
            source = MediaSource.HIDDEN_FOLDER,
            file = file,
        )
    }
}

