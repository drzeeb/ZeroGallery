package de.zerogallery.data.mediastore

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Size as AndroidSize
import androidx.annotation.RequiresApi
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.size.Dimension

/**
 * Cap on the requested pixel size this fetcher will handle - deliberately small, matching
 * [de.zerogallery.ui.gallery.MediaGrid]'s thumbnail tiles rather than a full-screen photo. Above
 * this, [MediaThumbnailFetcher.Factory.create] returns `null` so the request falls through to
 * Coil's normal, full-resolution `ContentUriFetcher` (`+VideoFrameDecoder` for videos) - needed
 * for [de.zerogallery.ui.detail.MediaDetailScreen], where pinch-zooming into a photo/video frame
 * this small would look visibly blurry.
 */
private const val MaxThumbnailSizePx = 512

/**
 * Coil request model for [MediaThumbnailFetcher]-backed grid/folder-cover thumbnails - wraps the
 * plain content [uri] together with [isVideo] (from [de.zerogallery.domain.model.MediaItem
 * .mediaType]), so the fetcher never has to pay for its own `ContentResolver.getType` call on
 * every single tile just to find that out (see [de.zerogallery.ui.gallery.MediaGrid]'s call
 * sites). Full-resolution requests (the detail viewer, see
 * [de.zerogallery.ui.detail.ZoomableAsyncImage]) use a plain [Uri] as their model instead and so
 * never go through this type/fetcher at all.
 */
internal data class MediaThumbnailRequest(val uri: Uri, val isVideo: Boolean)

/**
 * Loads grid thumbnails via [ContentResolver.loadThumbnail] (API 29+) instead of Coil's default
 * behaviour of opening and decoding the *entire original* photo/video file for every single tile.
 *
 * `loadThumbnail` reuses a small, already-generated bitmap that Android itself maintains for every
 * `MediaStore` item (the same one the system's own Photos/Files apps use) - dramatically cheaper
 * than decoding a full 12+ MP camera photo, and *especially* cheaper than the previous per-tile
 * video path, which had to decode an actual video frame (`VideoFrameDecoder`, backed by
 * `MediaMetadataRetriever`) from the complete video file just to show one small thumbnail. This
 * was one of the bigger contributors to fast-scroll dragging feeling janky, since every newly
 * revealed row of tiles had to pay that full decode cost from scratch.
 *
 * Videos get an extra safety net on top: whatever candidate frame was decoded (the cached
 * `MediaStore` thumbnail, or nothing at all if that failed) is checked via
 * [VideoThumbnailPicker.isMostlyBlack] - some clips genuinely open on a black/fade-in frame, which
 * both that cache and the fallback `VideoFrameDecoder` path always grab without any way to tell
 * it's a bad pick. Only for videos, and only once that check actually fails, is
 * [VideoThumbnailPicker.pickNonBlackFrame] tried as a (comparatively expensive) fallback - photos
 * are never second-guessed this way, since a genuinely black photo (e.g. a night sky) isn't a bug.
 *
 * This only ever affects small, grid-sized requests (see [MaxThumbnailSizePx]) for regular
 * `content://` `MediaStore` items - it deliberately does *not* apply to full-size detail-viewer
 * requests, which continue to fall through to Coil's normal fetchers/decoders unchanged.
 * [de.zerogallery.data.filesystem.HiddenMediaScanner]'s items are also `content://` (via
 * `FileProvider`) but aren't registered with `MediaStore`, so `loadThumbnail` simply throws for
 * them; the video black-frame fallback above still applies on top of that (sourcing frames
 * directly from the file instead), but non-video items still fall through to Coil's normal
 * fetchers/decoders exactly like they always did.
 *
 * Since Android already generates and caches these thumbnails itself (regardless of whether this
 * app reads them), routing grid tiles through them is a pure win with no extra on-disk storage
 * cost - unlike, say, adding an *app-level* disk cache of decoded thumbnails, which would just
 * duplicate space already spent by the OS for no real speed benefit on local files.
 */
internal class MediaThumbnailFetcher(
    private val context: Context,
    private val uri: Uri,
    private val isVideo: Boolean,
    private val size: AndroidSize,
) : Fetcher {

    @RequiresApi(Build.VERSION_CODES.Q)
    override suspend fun fetch(): FetchResult? {
        val systemThumbnail = try {
            context.contentResolver.loadThumbnail(uri, size, null)
        } catch (_: Exception) {
            null
        }

        val bitmap: Bitmap = if (isVideo && (systemThumbnail == null || VideoThumbnailPicker.isMostlyBlack(systemThumbnail))) {
            VideoThumbnailPicker.pickNonBlackFrame(uri, context, size) ?: systemThumbnail
        } else {
            systemThumbnail
        } ?: return null

        return ImageFetchResult(image = bitmap.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory : Fetcher.Factory<MediaThumbnailRequest> {

        override fun create(data: MediaThumbnailRequest, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            if (data.uri.scheme != ContentResolver.SCHEME_CONTENT) return null
            val width = (options.size.width as? Dimension.Pixels)?.px ?: return null
            val height = (options.size.height as? Dimension.Pixels)?.px ?: return null
            if (width > MaxThumbnailSizePx || height > MaxThumbnailSizePx) return null
            return MediaThumbnailFetcher(
                context = options.context,
                uri = data.uri,
                isVideo = data.isVideo,
                size = AndroidSize(width, height),
            )
        }
    }
}




