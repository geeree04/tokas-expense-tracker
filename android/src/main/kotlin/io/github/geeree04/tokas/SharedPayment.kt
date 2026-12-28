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
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

/**
 * Reads what another app shares with ToKas: the PDF or a screenshot of a Juice confirmation, the
 * photo of a receipt, or text. Nothing of it is kept but the payment.
 */
internal class SharedPayment(private val context: Context, private val model: TokasModel) {

    fun read(intent: Intent) {
        model.startReading()
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
        when {
            uri != null -> thread { readFile(uri) }
            text != null -> model.readPayment(PaymentText.lines(text.take(LONGEST_TEXT).toString()))
            else -> model.readPayment(null)
        }
    }

    private fun readFile(uri: Uri) {
        val image = try {
            // Other addresses could point at the files of ToKas itself.
            if (uri.scheme != ContentResolver.SCHEME_CONTENT) null
            else if (context.contentResolver.getType(uri) == "application/pdf") {
                InputImage.fromBitmap(firstPage(uri), 0)
            } else {
                InputImage.fromFilePath(context, uri)
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            // Not allowed to open it, or the PDF has a password.
            null
        }
        if (image == null) model.readPayment(null) else PhotoText.read(image, model::readPayment)
    }

    /** Android can only draw a PDF that is a file, so it is one for a moment. */
    private fun firstPage(uri: Uri): Bitmap {
        val copy = File.createTempFile("shared", ".pdf", context.cacheDir)
        try {
            val shared = context.contentResolver.openInputStream(uri) ?: throw IOException()
            shared.use { from -> copy.outputStream().use(from::copyTo) }
            ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY).use { file ->
                PdfRenderer(file).use { pdf ->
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
        const val WIDTH = 1_600
        const val TALLEST = 4_800L
    }
}
