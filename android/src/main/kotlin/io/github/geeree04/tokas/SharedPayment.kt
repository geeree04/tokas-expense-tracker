package io.github.geeree04.tokas

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.content.IntentCompat
import androidx.core.graphics.createBitmap
import com.google.mlkit.vision.common.InputImage
import io.github.geeree04.tokas.engine.receipt.PaymentText
import io.github.geeree04.tokas.screens.TokasModel
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.concurrent.thread

/**
 * Reads what another app shares with ToKas: the PDF or a screenshot of a Juice confirmation, a
 * bank statement, the photo of a receipt, or text. Nothing of it is kept but the payment.
 */
internal class SharedPayment(private val context: Context, private val model: TokasModel) {

    fun read(intent: Intent) {
        model.startReading()
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
        when {
            uri != null -> read(uri)
            text != null -> model.readPayment(PaymentText.lines(text.take(LONGEST_TEXT).toString()))
            else -> model.readPayment(null)
        }
    }

    /** Also for a file that someone chose inside ToKas. */
    fun read(uri: Uri) {
        model.startReading()
        thread {
            // Other addresses could point at the files of ToKas itself.
            if (uri.scheme != ContentResolver.SCHEME_CONTENT) model.readPayment(null)
            else if (context.contentResolver.getType(uri) == PDF) readPdf(uri)
            else readPicture { InputImage.fromFilePath(context, uri) }
        }
    }

    /** Most PDFs hold their text. One that was scanned is a picture, so it is read as one. */
    private fun readPdf(uri: Uri) {
        val file = orNull {
            context.contentResolver.openInputStream(uri)?.use { it.upTo(LARGEST_PDF) }
        }
        if (file == null) model.readPayment(null)
        else model.readPdf(file) { readPicture { InputImage.fromBitmap(firstPage(file), 0) } }
    }

    private fun readPicture(open: () -> InputImage) {
        val image = orNull(open)
        if (image == null) model.readPayment(null) else PhotoText.read(image, model::readPayment)
    }

    private fun <T> orNull(work: () -> T): T? = try {
        work()
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        // Not allowed to open it, or the PDF has a password.
        null
    }

    /** Null when there is more. */
    private fun InputStream.upTo(limit: Int): ByteArray? {
        val file = ByteArrayOutputStream()
        val part = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = read(part)
            if (count < 0) return file.toByteArray()
            file.write(part, 0, count)
            if (file.size() > limit) return null
        }
    }

    /** Android can only draw a PDF that is a file, so it is one for a moment. */
    private fun firstPage(file: ByteArray): Bitmap {
        val copy = File.createTempFile("shared", ".pdf", context.cacheDir)
        try {
            copy.writeBytes(file)
            ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY).use { opened ->
                PdfRenderer(opened).use { pdf ->
                    pdf.openPage(0).use { page ->
                        val height = (WIDTH.toLong() * page.height / page.width)
                            .coerceIn(1, TALLEST)
                        // A PDF has no paper colour, so without this it is black on black.
                        return createBitmap(WIDTH, height.toInt()).apply {
                            eraseColor(Color.WHITE)
                            page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }
        } finally {
            copy.delete()
        }
    }

    private companion object {
        const val LONGEST_TEXT = 10_000
        const val LARGEST_PDF = 30_000_000
        const val WIDTH = 1_600
        const val TALLEST = 4_800L
    }
}

internal const val PDF = "application/pdf"
