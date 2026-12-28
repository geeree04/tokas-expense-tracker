package io.github.geeree04.tokas

import io.github.geeree04.tokas.engine.receipt.Statement
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.statement.PdfText
import io.github.geeree04.tokas.store.SqlStore
import io.github.geeree04.tokas.store.desktop.JdbcDatabase
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.encryption.AccessPermission
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts

/** Real PDF files with a made-up statement. The Android app has the same tests. */
class PdfReaderTest {

    private val reader = DesktopPdfReader()
    private val today = LocalDate.of(2027, 2, 10)

    /** The place where each text starts, or ends when it is an amount. */
    private val pages = listOf(
        listOf(
            listOf(40 to "Date", 120 to "Details", -380 to "Debit", -460 to "Credit", -550 to "Balance"),
            listOf(120 to "Opening balance", -550 to "1,000.00"),
            listOf(40 to "04/01/2027", 120 to "SALARY EXAMPLE LTD", -460 to "40,000.00", -550 to "41,000.00"),
            listOf(40 to "05/01/2027", 120 to "POS CORNER SUPERMARKET", -380 to "1,285.50", -550 to "39,714.50"),
        ),
        listOf(
            listOf(40 to "Date", 120 to "Details", -380 to "Debit", -460 to "Credit", -550 to "Balance"),
            listOf(120 to "Brought forward", -550 to "39,714.50"),
            listOf(40 to "06/01/2027", 120 to "ATM EXAMPLE ROAD", -380 to "2,000.00", -550 to "37,714.50"),
            listOf(120 to "Closing balance", -550 to "37,714.50"),
        ),
    )
    private val expected = listOf("Rs 40,000", "-Rs 1,285.50", "-Rs 2,000")

    @Test
    fun aStatementOfTwoPagesAddsUp() {
        assertEquals(expected, changes(reader.read(pdf(), "")))
    }

    @Test
    fun aLockedOneNeedsItsPassword() {
        val locked = pdf("made-up")
        assertEquals(PdfText.Locked, reader.read(locked, ""))
        assertEquals(PdfText.Locked, reader.read(locked, "wrong"))
        assertEquals(expected, changes(reader.read(locked, "made-up")))
    }

    @Test
    fun damagedFilesDoNotStopTheApp() {
        assertEquals(PdfText.Unreadable, reader.read(ByteArray(0), ""))
        assertEquals(PdfText.Unreadable, reader.read("not a PDF".toByteArray(), ""))
        val file = pdf()
        val random = Random(1)
        repeat(200) {
            val damaged = file.copyOf()
            repeat(20) { damaged[random.nextInt(damaged.size)] = random.nextInt().toByte() }
            reader.read(damaged, "")
        }
    }

    /** With the real encrypted file: closing the app and reading it again adds nothing. */
    @Test
    fun readingItTwiceAddsNothing() {
        val folder = Files.createTempDirectory("tokas-statement").toFile()
        try {
            repeat(2) { time ->
                val store = SqlStore(JdbcDatabase.open(folder.resolve("a.db"), ByteArray(32)))
                store.use {
                    val model = TokasModel(pdfs = reader) { store }
                    model.readPdf(pdf(), "")
                    val wanted = if (time == 0) TokasModel.Found.NEW else TokasModel.Found.KNOWN
                    runBlocking {
                        model.state.first { it is TokasModel.State.Open && it.found == wanted }
                        model.keepAll()
                        model.state.first { it is TokasModel.State.Open && it.entries.size == 3 }
                    }
                    assertEquals(3, store.all().size)
                    assertEquals(0, store.drafts().size)
                }
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun changes(text: PdfText): List<String> {
        val statement = Statement.read(assertIs<PdfText.Pages>(text).pages, today).orElse(null)
        return assertNotNull(statement).movements().map { it.change().format() }
    }

    private fun pdf(password: String = ""): ByteArray = PDDocument().use { pdf ->
        val font = PDType1Font(Standard14Fonts.FontName.HELVETICA)
        for (rows in pages) {
            val page = PDPage().also(pdf::addPage)
            PDPageContentStream(pdf, page).use { out ->
                rows.forEachIndexed { i, row ->
                    for ((x, text) in row) {
                        val width = font.getStringWidth(text) / 1000 * 10
                        out.beginText()
                        out.setFont(font, 10f)
                        out.newLineAtOffset(if (x < 0) -x - width else x.toFloat(), 700f - 16 * i)
                        out.showText(text)
                        out.endText()
                    }
                }
            }
        }
        if (password.isNotEmpty()) {
            pdf.protect(
                StandardProtectionPolicy("owner", password, AccessPermission())
                    .apply { encryptionKeyLength = 256 },
            )
        }
        ByteArrayOutputStream().also(pdf::save).toByteArray()
    }
}
