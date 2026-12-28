package io.github.geeree04.tokas

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import io.github.geeree04.tokas.engine.receipt.Statement
import io.github.geeree04.tokas.screens.statement.PdfText
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Real PDF files with a made-up statement. The Windows app has the same tests. */
@RunWith(AndroidJUnit4::class)
class AndroidPdfReaderTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val reader = AndroidPdfReader(context)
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
        for (bits in listOf(128, 256)) {
            val locked = locked("made-up", bits)
            assertEquals(PdfText.Locked, reader.read(locked, ""))
            assertEquals(PdfText.Locked, reader.read(locked, "wrong"))
            assertEquals(expected, changes(reader.read(locked, "made-up")))
        }
    }

    @Test
    fun damagedFilesDoNotStopTheApp() {
        assertEquals(PdfText.Unreadable, reader.read(ByteArray(0), ""))
        assertEquals(PdfText.Unreadable, reader.read("not a PDF".toByteArray(), ""))
        val file = pdf()
        val random = Random(1)
        repeat(30) {
            val damaged = file.copyOf()
            repeat(20) { damaged[random.nextInt(damaged.size)] = random.nextInt().toByte() }
            reader.read(damaged, "")
        }
    }

    private fun changes(text: PdfText): List<String> =
        Statement.read((text as PdfText.Pages).pages, today).get().movements()
            .map { it.change().format() }

    private fun pdf(): ByteArray {
        val document = PdfDocument()
        pages.forEachIndexed { number, rows ->
            val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, number + 1).create())
            rows.forEachIndexed { i, row ->
                for ((x, text) in row) {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 10f
                        textAlign = if (x < 0) Paint.Align.RIGHT else Paint.Align.LEFT
                    }
                    page.canvas.drawText(text, kotlin.math.abs(x).toFloat(), 60f + 16 * i, paint)
                }
            }
            document.finishPage(page)
        }
        return ByteArrayOutputStream().also(document::writeTo).toByteArray()
            .also { document.close() }
    }

    private fun locked(password: String, bits: Int): ByteArray {
        PDFBoxResourceLoader.init(context)
        return PDDocument.load(pdf()).use { pdf ->
            pdf.protect(
                StandardProtectionPolicy("owner", password, AccessPermission())
                    .apply { encryptionKeyLength = bits },
            )
            ByteArrayOutputStream().also(pdf::save).toByteArray()
        }
    }
}
