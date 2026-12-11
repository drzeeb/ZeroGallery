package de.zerogallery.ui.privacy

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Requires the device owner's own fingerprint/face/PIN/pattern/password before Privacy mode (see
 * [PrivacySettings]) can be exited again - otherwise whoever the phone was just handed to could
 * simply press back/tap the lock button to get straight back into the full, unrestricted gallery,
 * defeating the entire point of the feature.
 *
 * [BIOMETRIC_WEAK] *or* [DEVICE_CREDENTIAL] is deliberately allowed (not just a fingerprint/face
 * scan) so this still works on devices with no biometric hardware enrolled at all, falling back to
 * whatever screen lock the device already has set up - the same one already protecting the lock
 * screen itself, so this adds no new secret for the owner to separately remember.
 */
object PrivacyAuthenticator {

    private val allowedAuthenticators = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /**
     * Whether this device even has an authentication method [authenticate] could use at all - a
     * device with no screen lock configured (`BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED`) has
     * none, in which case Privacy mode must not be enterable in the first place: if it could be
     * entered but never exited via authentication, the only way out would be an unlimited, totally
     * unprotected bypass.
     */
    fun canAuthenticate(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(allowedAuthenticators) ==
            BiometricManager.BIOMETRIC_SUCCESS

    /**
     * Shows the system's biometric/device-credential prompt, calling [onSuccess] once the owner
     * authenticates or [onError] if it's cancelled/fails outright (e.g. too many attempts) - a
     * single wrong fingerprint/PIN attempt alone does *not* call [onError]; the system prompt stays
     * open and lets the owner simply try again.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        onSuccess: () -> Unit,
        onError: (CharSequence) -> Unit,
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onError(errString)
                }
            },
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setAllowedAuthenticators(allowedAuthenticators)
            .build()
        prompt.authenticate(promptInfo)
    }
}

