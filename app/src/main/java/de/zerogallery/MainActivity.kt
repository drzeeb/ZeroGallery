package de.zerogallery

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import de.zerogallery.data.mediastore.MediaStoreRepository
import de.zerogallery.ui.gallery.GalleryRoute
import de.zerogallery.ui.gallery.GalleryViewModel
import de.zerogallery.ui.theme.ZeroGalleryTheme

// FragmentActivity (not just ComponentActivity) is required to host a BiometricPrompt - used by
// Privacy mode (see de.zerogallery.ui.privacy.PrivacyAuthenticator) to require the device owner's
// own fingerprint/PIN/pattern/password before it can be exited again.
class MainActivity : FragmentActivity() {

    private val viewModel: GalleryViewModel by viewModels {
        GalleryViewModel.Factory(MediaStoreRepository(applicationContext))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ZeroGalleryTheme {
                GalleryRoute(viewModel = viewModel)
            }
        }
    }
}

