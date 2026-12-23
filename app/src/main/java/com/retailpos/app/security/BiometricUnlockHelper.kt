package com.retailpos.app.security

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

object BiometricUnlockHelper {
    internal fun allowedAuthenticatorsForSdk(sdkInt: Int): Int =
        if (sdkInt >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }

    fun canUseDeviceUnlock(activity: FragmentActivity): Boolean =
        BiometricManager.from(activity).canAuthenticate(allowedAuthenticatorsForSdk(Build.VERSION.SDK_INT)) ==
            BiometricManager.BIOMETRIC_SUCCESS

    fun promptDeviceUnlock(
        activity: FragmentActivity,
        title: String = "Unlock KiranaTap",
        subtitle: String = "Verify your fingerprint or phone lock to access shop controls",
        onAuthenticated: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!canUseDeviceUnlock(activity)) {
            onError("Set a screen lock or biometric credential in Android settings to use device unlock.")
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onAuthenticated()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_CANCELED) {
                        onError(errString.toString())
                    }
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(allowedAuthenticatorsForSdk(Build.VERSION.SDK_INT))
            .build()
        prompt.authenticate(info)
    }
}
