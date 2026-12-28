package io.github.geeree04.tokas

import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.inbox.Source
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real notifications with made-up payments. The shell of the phone plays the bank. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 30) // Older ones cannot post from the shell.
class NoticeServiceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = (context.applicationContext as TestApplication).store
    private val service = "${context.packageName}/${NoticeService::class.java.name}"

    @After
    fun tidyUp() {
        shell("cmd notification disallow_listener $service")
        store.saveWatchedApps(emptySet(), Instant.now())
    }

    @Test
    fun onlyPaymentsOfPickedAppsWaitInTheInbox() {
        shell("cmd notification disallow_listener $service") // It may be allowed from before.
        val apps = AndroidNoticeApps(context)
        assertFalse(apps.allowed)
        (context.applicationContext as TestApplication).model
        shell("cmd notification allow_listener $service")
        waitFor("the permission") { apps.lookAgain(); apps.allowed }

        post("early", "You paid Rs 999 at Corner Shop")
        Thread.sleep(3_000)
        assertTrue("An app that was not picked was read", store.drafts().isEmpty())

        store.saveWatchedApps(setOf(SHELL), Instant.now())
        post("code", "Your code is 123456 to pay Rs 350")
        post("taxi", "You paid Rs 350 at Corner Taxi. Balance: Rs 9,999")
        waitFor("the payment") { store.drafts().isNotEmpty() }
        val draft = store.drafts().single()
        assertEquals(Source.NOTIFICATION, draft.source)
        assertEquals(Money.rupees(350), draft.amount)
        assertEquals("Corner Taxi", draft.note)
    }

    /** The shell splits at normal spaces, so these are the ones that do not break. */
    private fun post(tag: String, text: String) =
        shell("cmd notification post -t Card $tag ${text.replace(' ', '\u00a0')}")

    private fun shell(command: String) {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(output).use { answer ->
            answer.reader().forEachLine { Log.i("NoticeServiceTest", it) }
        }
    }

    private fun waitFor(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 60_000_000_000
        while (!done()) {
            if (System.nanoTime() > end) throw AssertionError("Waited too long for $what")
            Thread.sleep(100)
        }
    }

    private companion object {
        const val SHELL = "com.android.shell"
    }
}
