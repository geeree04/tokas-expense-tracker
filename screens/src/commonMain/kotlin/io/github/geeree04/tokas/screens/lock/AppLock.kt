package io.github.geeree04.tokas.screens.lock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Remembers whether the app is locked. There is one for the whole app; it starts locked.
 *
 * It only decides. Asking for the fingerprint is the work of a [DeviceLock], and showing nothing
 * while it is locked is the work of the screens.
 *
 * @param millis a clock that keeps counting and that nobody can set back
 */
class AppLock(private val millis: () -> Long) {

    var isLocked by mutableStateOf(true)
        private set

    private var leftAt: Long? = null

    fun unlock() {
        isLocked = false
        leftAt = null
    }

    /** The app is no longer on the screen. */
    fun left() {
        // Asking for the PIN can cover the app too. That is not leaving it.
        if (!isLocked) leftAt = millis()
    }

    /** The app is on the screen again. A short look at another app does not lock it. */
    fun cameBack() {
        val left = leftAt ?: return
        leftAt = null
        if (millis() - left >= SHORT_BREAK_MILLIS) isLocked = true
    }

    companion object {
        const val SHORT_BREAK_MILLIS = 30_000L
    }
}

/** The lock of the phone itself: its fingerprint, face, PIN, pattern or password. */
interface DeviceLock {
    /** False when the phone has no screen lock. */
    val isSet: Boolean

    /** Lets the phone ask. ToKas never sees the fingerprint or the PIN, only the answer. */
    fun ask(onAnswer: (Boolean) -> Unit)
}
