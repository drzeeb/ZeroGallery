package de.zerogallery.ui.privacy

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import de.zerogallery.R
import de.zerogallery.domain.model.MediaItem
import de.zerogallery.domain.model.MediaType
import de.zerogallery.ui.detail.VideoPlayer
import de.zerogallery.ui.detail.ZoomableAsyncImage
import de.zerogallery.ui.util.findActivity

/**
 * Privacy mode's own, deliberately restricted detail viewer: a full-screen pager swiping *only*
 * through [items] (the ones selected before entering Privacy mode, see
 * [de.zerogallery.ui.gallery.GalleryRoute]) - no path back to the grid/the rest of the library at
 * all, and no delete/share actions either, since the whole point is that whoever the phone was
 * just handed to can only ever see this one curated set and nothing else.
 *
 * Both the system back gesture/button ([BackHandler]) and the lock icon in the top bar call
 * [onUnlockRequested] instead of actually closing anything themselves - [GalleryRoute] is the one
 * that decides whether that actually exits Privacy mode, by requiring the device owner to
 * authenticate first (see [PrivacyAuthenticator]). Tapping either one while that authentication
 * prompt is being shown or was just cancelled simply leaves this screen exactly as it was.
 *
 * [items] can briefly be empty right after a cold start if Privacy mode was still active from a
 * previous session (persisted via [PrivacySettings]) and the media list hasn't loaded yet - this
 * still renders the locked chrome (with a working unlock button) rather than falling through to
 * any other screen, so there's no frame where the full gallery flashes on screen first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyViewerScreen(items: List<MediaItem>, onUnlockRequested: () -> Unit) {
    BackHandler(onBack = onUnlockRequested)

    var isChromeVisible by remember { mutableStateOf(true) }

    val view = LocalView.current
    DisposableEffect(isChromeVisible) {
        val window = view.context.findActivity()?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isChromeVisible) {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (items.isEmpty()) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White,
            )
        } else {
            val pagerState = rememberPagerState { items.size }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = items[page]
                Box(modifier = Modifier.fillMaxSize()) {
                    when (item.mediaType) {
                        MediaType.IMAGE -> ZoomableAsyncImage(
                            model = item.uri,
                            contentDescription = item.displayName,
                            onTap = { isChromeVisible = !isChromeVisible },
                        )

                        MediaType.VIDEO -> VideoPlayer(
                            uri = item.uri,
                            isActive = pagerState.currentPage == page,
                            isChromeVisible = isChromeVisible,
                            onTap = { isChromeVisible = !isChromeVisible },
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isChromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                TopAppBar(
                    title = {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${items.size}",
                            color = Color.White,
                        )
                    },
                    actions = {
                        IconButton(onClick = onUnlockRequested) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = stringResource(R.string.privacy_mode_unlock_action),
                                tint = Color.White,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Black.copy(alpha = 0.6f),
                    ),
                )
            }
        }
    }
}

