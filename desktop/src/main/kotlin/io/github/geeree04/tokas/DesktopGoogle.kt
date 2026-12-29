package io.github.geeree04.tokas

import io.github.geeree04.tokas.screens.backup.CloudAccount
import io.github.geeree04.tokas.sync.BrowserSignIn
import io.github.geeree04.tokas.sync.DriveCloud
import io.github.geeree04.tokas.sync.SyncException
import io.github.geeree04.tokas.sync.SyncException.Reason
import java.awt.Desktop
import java.io.IOException
import java.net.URI
import kotlin.concurrent.thread

/** The Google account on Windows. The page of Google opens in the usual browser. */
internal class DesktopGoogle(private val google: BrowserSignIn) : CloudAccount {

    override val cloud = DriveCloud(google)

    override fun signIn(done: (Reason?) -> Unit) {
        thread(isDaemon = true, name = "tokas-sign-in") {
            done(
                try {
                    google.signIn()
                    null
                } catch (e: SyncException) {
                    e.reason()
                },
            )
        }
    }

    override fun stopWaiting() = google.cancel()

    override fun signOut() = google.signOut()
}

internal fun openBrowser(page: URI) {
    try {
        Desktop.getDesktop().browse(page)
    } catch (e: IOException) {
        throw SyncException(Reason.FAILED, "No browser was found", e)
    } catch (e: UnsupportedOperationException) {
        throw SyncException(Reason.FAILED, "No browser was found", e)
    }
}

/** The name of the app at Google. It is public; empty in a build that has none. */
internal val googleClientId: String =
    object {}.javaClass.getResource("/google-client-id.txt")?.readText()?.trim().orEmpty()
