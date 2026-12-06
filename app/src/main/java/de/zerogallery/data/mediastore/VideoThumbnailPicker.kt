package de.zerogallery.data.mediastore

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.annotation.RequiresApi
import androidx.core.graphics.get

/**
 * Rescues video thumbnails that would otherwise show an almost entirely black tile. Some clips
 * genuinely open on a black/fade-in frame (a flash going off, a title card, footage starting in a
 * dark room before panning somewhere brighter) - [MediaThumbnailFetcher]'s usual sources (Android's
 * own cached `MediaStore` thumbnail, or Coil's [coil3.video.VideoFrameDecoder] fallback) both
 * always grab whatever frame sits at/near the very start of the file, with no way to tell they
 * picked a bad one.
 *
 * [isMostlyBlack] is a cheap heuristic, deliberately only ever run against an already-decoded,
 * thumbnail-sized [Bitmap] (never a full-resolution frame) - it samples on a coarse grid rather
 * than scanning every pixel, which is already plenty accurate at that size.
 *
 * [pickNonBlackFrame] only runs once a candidate frame has already failed that check (or couldn't
 * be produced any other way, e.g. no cached `MediaStore` thumbnail exists yet) - decoding extra
 * frames via [MediaMetadataRetriever] is comparatively expensive, so this is deliberately never
 * the first thing tried for every single video tile in a grid, only the rare black-looking ones.
 */
internal object VideoThumbnailPicker {

    /** A sampled pixel is considered "black" if its perceptual luma falls below this (of 255). */
    private const val BlackLumaThreshold = 16

    /** [isMostlyBlack] considers a frame black once at least this fraction of samples are. */
    private const val BlackSampleFraction = 0.95

    /** Every `SampleStep`-th pixel in both axes is sampled - plenty for a thumbnail-sized decision. */
    private const val SampleStep = 6

    /** Alternative timestamps to try, as fractions of the video's total duration, in order. */
    private val candidateFractions = listOf(0.10, 0.25, 0.50)

    fun isMostlyBlack(bitmap: Bitmap): Boolean {
        var sampled = 0
        var black = 0
        var x = 0
        while (x < bitmap.width) {
            var y = 0
            while (y < bitmap.height) {
                val pixel = bitmap[x, y]
                // Standard (ITU-R BT.601) perceptual luma weighting - cheap integer math, no need
                // for anything fancier just to tell "black" from "not black".
                val luma = (
                    (pixel shr 16 and 0xFF) * 299 +
                        (pixel shr 8 and 0xFF) * 587 +
                        (pixel and 0xFF) * 114
                    ) / 1000
                sampled++
                if (luma < BlackLumaThreshold) black++
                y += SampleStep
            }
            x += SampleStep
        }
        if (sampled == 0) return false
        return black.toDouble() / sampled >= BlackSampleFraction
    }

    /**
     * Tries a few alternative timestamps further into the clip (see [candidateFractions]),
     * returning the first one that isn't [isMostlyBlack], or the *first successfully decoded*
     * frame if every candidate is - better to show some real frame from the video than nothing,
     * or than silently keeping an all-black one when a non-black alternative couldn't be found in
     * Returns `null` only if no frame could be decoded at all (corrupt/unsupported file,
     * permission revoked, ...).
     *
     * Only ever called from [MediaThumbnailFetcher.fetch] (`@RequiresApi(Build.VERSION_CODES.Q)`,
     * i.e. API 29+), well above [getScaledFrameAtTime]'s own API 27 requirement - spelled out
     * again here regardless, since lint's `NewApi` check can't follow that guarantee across the
     * function call boundary (same reasoning as [MediaDeleter.createDeleteRequest]'s explicit SDK
     * check).
     */
    @RequiresApi(Build.VERSION_CODES.O_MR1)
    fun pickNonBlackFrame(uri: Uri, context: Context, size: Size): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            var firstDecoded: Bitmap? = null
            for (fraction in candidateFractions) {
                val timeUs = (durationMs * fraction).toLong() * 1000
                val frame = runCatching {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        size.width,
                        size.height,
                    )
                }.getOrNull() ?: continue
                if (firstDecoded == null) firstDecoded = frame
                if (!isMostlyBlack(frame)) return frame
            }
            firstDecoded
        } catch (_: Exception) {
            null
        } finally {
            retriever.release()
        }
    }
}



