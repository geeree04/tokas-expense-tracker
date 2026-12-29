package io.github.geeree04.tokas.screens.backup

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.draw
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.screens.save
import io.github.geeree04.tokas.store.InMemoryStore
import io.github.geeree04.tokas.sync.Cloud
import io.github.geeree04.tokas.sync.SyncException
import io.github.geeree04.tokas.sync.SyncException.Reason
import io.github.geeree04.tokas.sync.SyncNotes
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Two devices with a stand-in for Google Drive between them. All figures are made up. */
@OptIn(ExperimentalTestApi::class)
class BackupTest {

    /** @property problem what Google says at the moment */
    private class MadeUpDrive : Cloud {
        val files = ConcurrentHashMap<String, Pair<String, ByteArray>>()
        @Volatile var problem: Reason? = null

        override fun list() = connected().map { Cloud.CloudFile(it.key, it.value.first) }
        override fun read(id: String) = connected().getValue(id).second
        override fun create(name: String, content: ByteArray) {
            connected()["id-$name"] = name to content
        }
        override fun replace(id: String, content: ByteArray) {
            connected().computeIfPresent(id) { _, old -> old.first to content }
        }

        private fun connected() =
            problem?.let { throw SyncException(it, "made up", null) } ?: files
    }

    private class Account(override val cloud: Cloud) : CloudAccount {
        var answer: Reason? = null
        var waits = false
        var signedOut = false

        override fun signIn(done: (Reason?) -> Unit) {
            if (!waits) done(answer)
        }

        override fun signOut() {
            signedOut = true
        }
    }

    private val folder = Files.createTempDirectory("tokas-backup-test")
    private val drive = MadeUpDrive()
    private val clock = Clock.fixed(Instant.parse("2026-12-28T14:05:00+04:00"), ZoneOffset.UTC)
    private val today = MadeUp.day(12, 28)
    private val bus = MadeUp.spent(40, today, Category.TRANSPORT, PaidWith.CASH, "Bus")

    @AfterTest
    fun cleanUp() {
        folder.toFile().deleteRecursively()
    }

    private inner class Device(name: String) {
        val store = InMemoryStore()
        val account = Account(drive)
        val notes = SyncNotes(folder.resolve(name))
        val model = TokasModel(
            clock, backupParts = BackupParts(account, notes, 20.milliseconds),
        ) { store }
        val backup = model.backup!!

        fun open() = also { until { model.state.first { it is TokasModel.State.Open } } }

        fun shows(note: String) = until {
            model.state.first { state ->
                state is TokasModel.State.Open && state.entries.any { it.note == note }
            }
        }

        fun backupIs(check: (Backup.State) -> Boolean) = until { backup.state.first(check) }
    }

    private fun until(wait: suspend () -> Unit) =
        runBlocking { withTimeout(10_000) { wait() } }

    @Test
    fun whatIsWrittenOnThePhoneAppearsOnTheLaptop() {
        val phone = Device("phone").open()
        val laptop = Device("laptop").open()
        phone.backup.signIn()
        laptop.backup.signIn()
        phone.backupIs { it.finished != null && !it.working }
        laptop.backupIs { it.finished != null && !it.working }

        phone.model.save(bus)
        phone.shows("Bus")
        until { while (drive.files.size < 2) delay(5) }
        until {
            while (laptop.store.all().isEmpty()) {
                laptop.backup.soon()
                delay(30)
            }
        }
        laptop.shows("Bus")
        assertEquals(1, laptop.store.all().size)
    }

    @Test
    fun withoutSigningInNothingLeavesTheDevice() {
        val phone = Device("phone").open()
        phone.model.save(bus)
        phone.shows("Bus")
        phone.backup.soon()
        Thread.sleep(150)
        assertTrue(drive.files.isEmpty())
        assertFalse(phone.backup.state.value.on)
    }

    @Test
    fun itStaysOnAfterStartingAgainAndOffAfterSigningOut() {
        val phone = Device("phone").open()
        phone.backup.signIn()
        phone.backupIs { it.on && it.finished != null }
        assertTrue(Device("phone").backup.state.value.on)

        phone.backup.signOut()
        until { while (!phone.account.signedOut) delay(5) }
        assertFalse(Device("phone").backup.state.value.on)
        assertEquals(1, drive.files.size, "the copy stays")
    }

    @Test
    fun sayingNoToGoogleChangesNothing() {
        val phone = Device("phone").open()
        phone.account.answer = Reason.SIGN_IN
        phone.backup.signIn()
        phone.backupIs { !it.signingIn && it.problem == Reason.SIGN_IN }
        assertFalse(phone.backup.state.value.on)
        assertTrue(drive.files.isEmpty())
    }

    @Test
    fun aProblemIsShownAndGoesAwayByItself() {
        val phone = Device("phone").open()
        drive.problem = Reason.OFFLINE
        phone.backup.signIn()
        phone.backupIs { it.problem == Reason.OFFLINE && !it.working }
        drive.problem = null
        phone.model.save(bus)
        phone.backupIs { it.problem == null && it.finished != null }
    }

    @Test
    fun theCardSignsInAndSaysWhenTheLastCopyWas() = runComposeUiTest {
        val phone = Device("phone").open()
        show(phone)
        onNodeWithContentDescription("Plan").performClick()
        onNodeWithText("Sign in with Google").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("The last copy is from today, 14:05.").fetchSemanticsNodes().size == 1
        }
        onNodeWithText("Copy now").performScrollTo()
        onNodeWithText("Sign out on this device").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Sign in with Google").assertExists()
    }

    @Test
    fun waitingForTheBrowserCanBeStopped() = runComposeUiTest {
        val laptop = Device("laptop").open()
        laptop.account.waits = true
        show(laptop)
        onNodeWithContentDescription("Plan").performClick()
        onNodeWithText("Sign in with Google").performScrollTo().performClick()
        onNodeWithText("Stop waiting").performScrollTo().performClick()
        onNodeWithText("Sign in with Google").assertExists()
    }

    @Test
    fun theHomeScreenSaysWhenGoogleWantsANewSignIn() = runComposeUiTest {
        SyncNotes(folder.resolve("phone")).turn(true)
        drive.problem = Reason.SIGN_IN
        val phone = Device("phone").open()
        show(phone)
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("The backup has stopped").fetchSemanticsNodes().size == 1
        }
        onNodeWithText("The backup has stopped").performClick()
        onNodeWithText("Sign in with Google").performScrollTo()
        onNode(hasText("Google wants you to sign in again.", substring = true)).assertExists()
    }

    @Test
    fun everyProblemHasWords() {
        val on = Backup.State(on = true, finished = clock.instant())
        for (reason in Reason.entries) {
            val words = backupWords(on.copy(problem = reason), today)
            assertTrue(words.endsWith("The last copy is from today, 14:05."), words)
        }
        val later = LocalDate.of(2027, 1, 3)
        assertEquals("The last copy is from 28 Dec 2026, 14:05.", backupWords(on, later))
    }

    @Test
    fun picturesForComparing() {
        for (time in listOf("14:00", "21:00")) {
            val at = Clock.fixed(Instant.parse("2026-12-28T$time:00+04:00"), ZoneOffset.UTC)
            val name = time.replace(':', '-')
            SyncNotes(folder.resolve(name)).turn(true)
            drive.problem = Reason.SIGN_IN
            val device = Device(name).open()
            device.model.save(MadeUp.december.first())
            device.backupIs { it.problem != null && !it.working }
            save("backup-home-$name", draw(412, 844, sharpness = 2f) { App(device.model, at) })
        }
    }

    private fun ComposeUiTest.show(device: Device) = setContent {
        CompositionLocalProvider(LocalFrozenMotion provides 0f) { App(device.model, clock) }
    }
}
