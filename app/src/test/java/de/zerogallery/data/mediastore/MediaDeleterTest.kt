package de.zerogallery.data.mediastore

import android.net.Uri
import android.os.Build
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

/**
 * [MediaDeleter.needsSystemConfirmation]/[MediaDeleter.createDeleteRequest] depend on
 * [Build.VERSION.SDK_INT] and whether the app holds the "All files access" special permission -
 * both are passed in directly as plain parameters instead of actually reading [Build.VERSION
 * .SDK_INT]/[android.os.Environment.isExternalStorageManager] (unusable/always-`0` in a plain JVM
 * unit test's `android.jar` stub), so no Android runtime/Robolectric is needed here.
 */
class MediaDeleterTest {

    private val context = mock(android.content.Context::class.java)

    private val fakeUri: Uri = mock(Uri::class.java)

    @Test
    fun `needsSystemConfirmation does not require confirmation on API 30+ when the app already has All files access`() {
        val result = MediaDeleter.needsSystemConfirmation(
            context,
            isExternalStorageManager = true,
            sdkInt = Build.VERSION_CODES.R,
        )

        assertFalse(result)
    }

    @Test
    fun `needsSystemConfirmation requires confirmation on API 30+ without All files access`() {
        val result = MediaDeleter.needsSystemConfirmation(
            context,
            isExternalStorageManager = false,
            sdkInt = Build.VERSION_CODES.R,
        )

        assertTrue(result)
    }

    @Test
    fun `needsSystemConfirmation never requires confirmation below API 30 regardless of All files access`() {
        assertFalse(
            MediaDeleter.needsSystemConfirmation(context, isExternalStorageManager = false, sdkInt = Build.VERSION_CODES.Q),
        )
        assertFalse(
            MediaDeleter.needsSystemConfirmation(context, isExternalStorageManager = true, sdkInt = Build.VERSION_CODES.Q),
        )
    }

    @Test
    fun `createDeleteRequest is null when needsSystemConfirmation is false because of the API level`() {
        val result = MediaDeleter.createDeleteRequest(
            context,
            listOf(fakeUri),
            isExternalStorageManager = false,
            sdkInt = Build.VERSION_CODES.Q,
        )

        assertNull(result)
    }

    @Test
    fun `createDeleteRequest is null when needsSystemConfirmation is false because of All files access`() {
        val result = MediaDeleter.createDeleteRequest(
            context,
            listOf(fakeUri),
            isExternalStorageManager = true,
            sdkInt = Build.VERSION_CODES.R,
        )

        assertNull(result)
    }

    @Test
    fun `createDeleteRequest is null when uris is empty`() {
        val result = MediaDeleter.createDeleteRequest(
            context,
            emptyList(),
            isExternalStorageManager = false,
            sdkInt = Build.VERSION_CODES.R,
        )

        assertNull(result)
    }
}

