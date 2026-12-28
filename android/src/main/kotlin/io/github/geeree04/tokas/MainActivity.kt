package io.github.geeree04.tokas

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.LocalBackHandler

class MainActivity : ComponentActivity() {

    private val app get() = application as TokasApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideInRecentApps()
        val deviceLock = AndroidDeviceLock(this)
        val photos = AndroidReceiptPhotos(this, app.model)
        setContent {
            CompositionLocalProvider(LocalBackHandler provides { onBack -> BackHandler { onBack() } }) {
                App(app.model, lock = app.lock, device = deviceLock, photos = photos)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        app.lock.cameBack()
    }

    override fun onStop() {
        app.lock.left()
        super.onStop()
    }

    private fun hideInRecentApps() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        } else {
            // The only way on older phones. It also stops screenshots.
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
