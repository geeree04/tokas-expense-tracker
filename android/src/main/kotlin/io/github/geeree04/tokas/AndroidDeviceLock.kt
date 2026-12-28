package io.github.geeree04.tokas

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.annotation.RequiresApi
import io.github.geeree04.tokas.screens.lock.DeviceLock

/** Asks for the fingerprint, face, PIN, pattern or password of the phone. Made in onCreate. */
class AndroidDeviceLock(private val activity: ComponentActivity) : DeviceLock {

    private val keyguard = activity.getSystemService(KeyguardManager::class.java)
    private var answer: ((Boolean) -> Unit)? = null

    private val askOnOlderPhones = activity.registerForActivityResult(StartActivityForResult()) {
        answered(it.resultCode == Activity.RESULT_OK)
    }

    override val isSet: Boolean get() = keyguard.isDeviceSecure

    override fun ask(onAnswer: (Boolean) -> Unit) {
        // A second tap while the phone is already asking.
        if (answer != null) return
        answer = onAnswer
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) askWithPrompt() else askWithKeyguard()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun askWithPrompt() {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) =
                answered(true)

            // Also comes when the person cancels. A finger that is not recognised does not end
            // the question, so it needs no answer here.
            override fun onAuthenticationError(code: Int, message: CharSequence) = answered(false)
        }
        BiometricPrompt.Builder(activity)
            .setTitle(TITLE)
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()
            .authenticate(CancellationSignal(), activity.mainExecutor, callback)
    }

    /** The newer prompt cannot ask for a PIN before Android 11. */
    @Suppress("DEPRECATION")
    private fun askWithKeyguard() {
        val question = keyguard.createConfirmDeviceCredentialIntent(TITLE, null)
        if (question == null) answered(false) else askOnOlderPhones.launch(question)
    }

    private fun answered(yes: Boolean) {
        val waiting = answer
        answer = null
        waiting?.invoke(yes)
    }

    private companion object {
        const val TITLE = "Unlock ToKas"
    }
}
