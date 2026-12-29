package io.github.geeree04.tokas

import android.content.Intent
import android.content.IntentSender
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.LocalBackHandler

class MainActivity : ComponentActivity() {

    private val app get() = application as TokasApplication
    private val noticeApps by lazy { AndroidNoticeApps(this) }
    private var juiceAsked by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideInRecentApps()
        val deviceLock = AndroidDeviceLock(this)
        val photos = AndroidReceiptPhotos(this, app.model)
        val voice = voiceOf(this)
        val statement = registerForActivityResult(OpenDocument()) { chosen ->
            if (chosen != null) SharedPayment(this, app.model).read(chosen)
        }
        val googlePage = registerForActivityResult(StartIntentSenderForResult()) { answer ->
            app.google.answered(answer.data)
        }
        val show = { page: IntentSender ->
            googlePage.launch(IntentSenderRequest.Builder(page).build())
        }
        app.google.show = show
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                // After turning the phone, the new screen is there before the old one goes.
                if (app.google.show === show) app.google.show = null
            }
        })
        setContent {
            CompositionLocalProvider(LocalBackHandler provides { onBack -> BackHandler { onBack() } }) {
                App(
                    app.model, lock = app.lock, device = deviceLock, photos = photos,
                    voice = voice, noticeApps = noticeApps,
                    onStatement = { statement.launch(arrayOf(PDF)) },
                    juiceAsked = juiceAsked, onJuiceOpened = { juiceAsked = false },
                )
            }
        }
        // Android gives the same intent again after turning the phone or from the recent apps.
        val old = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !old) take(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent) {
        when (intent.action) {
            ACTION_JUICE -> juiceAsked = true
            Intent.ACTION_SEND -> SharedPayment(this, app.model).read(intent)
        }
    }

    override fun onStart() {
        super.onStart()
        app.lock.cameBack()
        noticeApps.lookAgain()
        app.model.backup?.soon()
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

    private companion object {
        /** The same as in shortcuts.xml. */
        const val ACTION_JUICE = "io.github.geeree04.tokas.JUICE"
    }
}
