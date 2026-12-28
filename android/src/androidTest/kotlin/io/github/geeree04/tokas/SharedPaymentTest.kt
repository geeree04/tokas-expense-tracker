package io.github.geeree04.tokas

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.inbox.Source
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.store.InMemoryStore
import java.io.File
import java.io.OutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Shares made-up confirmations the way another app does. */
@RunWith(AndroidJUnit4::class)
class SharedPaymentTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = context.cacheDir.resolve("photos").apply { mkdirs() }
    private val store = InMemoryStore()
    private val model = TokasModel(pdfs = AndroidPdfReader(context)) { store }
    private val rows = listOf(
        "MCB Juice", "Payment successful", "Amount: Rs 1,285.50", "Merchant: Corner supermarket",
        "Reference: AB12345678",
    )

    @After
    fun tidyUp() {
        folder.deleteRecursively()
    }

    @Test
    fun aPdfAScreenshotAndTextOfOnePaymentAreOneDraft() {
        val pdf = file("made-up.pdf") { out ->
            val document = PdfDocument()
            val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
            write(page.canvas, size = 18f)
            document.finishPage(page)
            document.writeTo(out)
            document.close()
        }
        assertEquals(TokasModel.Found.NEW, share("application/pdf", pdf))
        val draft = store.drafts().single()
        assertEquals(Source.JUICE, draft.source)
        assertEquals(Money(128_550), draft.amount)
        assertEquals("Corner supermarket", draft.note)

        val screenshot = file("made-up.png") { out ->
            val picture = createBitmap(1080, 1920)
            picture.eraseColor(Color.WHITE)
            write(Canvas(picture), size = 44f)
            picture.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        assertEquals(TokasModel.Found.KNOWN, share("image/png", screenshot))
        assertEquals(TokasModel.Found.KNOWN, share(rows.joinToString("\n")))
        assertTrue(context.cacheDir.listFiles()!!.none { it.name.startsWith("shared") })
    }

    /** A scanned PDF holds a picture and no text. */
    @Test
    fun aScannedPdfIsReadLikeAPhoto() {
        val picture = createBitmap(1190, 1684)
        picture.eraseColor(Color.WHITE)
        write(Canvas(picture), size = 36f)
        val pdf = file("scanned.pdf") { out ->
            val document = PdfDocument()
            val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
            page.canvas.drawBitmap(picture, null, Rect(0, 0, 595, 842), null)
            document.finishPage(page)
            document.writeTo(out)
            document.close()
        }
        assertEquals(TokasModel.Found.NEW, share("application/pdf", pdf))
        assertEquals(Money(128_550), store.drafts().single().amount)
    }

    @Test
    fun whatCannotBeReadIsRefusedPolitely() {
        val damaged = file("damaged.pdf") { it.write("not a PDF".toByteArray()) }
        assertEquals(TokasModel.Found.NOTHING, share("application/pdf", damaged))
        val gone = damaged.buildUpon().path("/photos/gone.png").build()
        assertEquals(TokasModel.Found.NOTHING, share("image/png", gone))
        val ownFile = Uri.fromFile(File(context.dataDir, "databases/tokas.db"))
        assertEquals(TokasModel.Found.NOTHING, share("image/png", ownFile))
        assertEquals(TokasModel.Found.NOTHING, share("Happy birthday"))
        assertTrue(store.drafts().isEmpty())
    }

    private fun write(canvas: Canvas, size: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = size
        }
        rows.forEachIndexed { i, row -> canvas.drawText(row, size * 2, size * (5 + 3 * i), paint) }
    }

    private fun file(name: String, write: (OutputStream) -> Unit): Uri {
        val file = folder.resolve(name)
        file.outputStream().use(write)
        return FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
    }

    private fun share(type: String, uri: Uri) =
        share(Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri))

    private fun share(text: String) =
        share(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text))

    private fun share(intent: Intent): TokasModel.Found {
        waitFor { it.found == null }
        SharedPayment(context, model).read(intent)
        val found = waitFor { it.found != null && it.found != TokasModel.Found.READING }.found!!
        model.forgetFound()
        return found
    }

    private fun waitFor(done: (TokasModel.State.Open) -> Boolean): TokasModel.State.Open {
        val end = System.nanoTime() + 90_000_000_000
        while (System.nanoTime() < end) {
            (model.state.value as? TokasModel.State.Open)?.let { if (done(it)) return it }
            Thread.sleep(50)
        }
        throw AssertionError("Nothing happened: ${model.state.value}")
    }
}
