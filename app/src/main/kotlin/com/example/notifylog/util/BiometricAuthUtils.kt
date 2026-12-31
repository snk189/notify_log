package com.example.notifylog.util

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import androidx.core.content.ContextCompat

object BiometricAuthUtils {

    /**
     * Prompts the user for fingerprint / biometric / device PIN authentication before any deletion.
     * Invokes [onAuthenticated] ONLY if authentication succeeds (or if the device has no lock screen configured).
     */
    fun authenticateForDeletion(
        context: Context,
        title: String = "Confirm Deletion",
        subtitle: String = "Verify your fingerprint or screen lock to delete notifications",
        onAuthenticated: () -> Unit
    ) {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard != null && !keyguard.isDeviceSecure) {
            // No fingerprint / PIN / pattern enrolled on this device
            onAuthenticated()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val executor = ContextCompat.getMainExecutor(context)
                val builder = BiometricPrompt.Builder(context)
                    .setTitle(title)
                    .setSubtitle(subtitle)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    @Suppress("DEPRECATION")
                    builder.setDeviceCredentialAllowed(true)
                }

                val prompt = builder.build()
                val cancellationSignal = CancellationSignal()
                prompt.authenticate(
                    cancellationSignal,
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            onAuthenticated()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                                errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                            ) {
                                Toast.makeText(
                                    context,
                                    errString?.toString() ?: "Authentication required to delete",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }

                        override fun onAuthenticationFailed() {
                            Toast.makeText(context, "Fingerprint not recognized", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
                return
            } catch (e: Exception) {
                Toast.makeText(context, "Biometric prompt unavailable: ${e.message}", Toast.LENGTH_SHORT).show()
                return
            }
        }

        // Pre-API 28 fallback: do not bypass if secure lock exists
        Toast.makeText(context, "BiometricPrompt requires Android 9+", Toast.LENGTH_SHORT).show()
    }
}
