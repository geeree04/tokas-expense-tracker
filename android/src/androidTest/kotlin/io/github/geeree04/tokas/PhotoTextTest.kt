package io.github.geeree04.tokas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.mlkit.vision.common.InputImage
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.receipt.Receipt
import io.github.geeree04.tokas.engine.receipt.TextLine
import java.time.LocalDate
import java.util.Optional
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Draws made-up receipts and reads them with the real text reader. */
@RunWith(AndroidJUnit4::class)
class PhotoTextTest {

    private val today = LocalDate.of(2027, 2, 10)
    private val total = Optional.of(Money(128_550))

    @Test
    fun aStraightReceiptIsRead() {
        val receipt = read(photo())!!
        assertEquals(total, receipt.total)
        assertEquals(Optional.of(LocalDate.of(2027, 2, 9)), receipt.day)
        assertEquals("Corner supermarket", receipt.shop)
    }

    @Test
    fun aTiltedReceiptIsRead() {
        for (degrees in listOf(-12f, 7f, 15f)) {
            assertEquals("$degrees degrees", total, read(photo(degrees = degrees))!!.total)
        }
    }

    @Test
    fun aFadedReceiptIsRightOrAsks() {
        for (ink in listOf(120, 170, 200, 215, 225, 235)) {
            val found = read(photo(ink = ink))?.total ?: Optional.empty()
            assertTrue("Ink $ink gave $found", found.isEmpty || found == total)
        }
    }

    @Test
    fun aPhotoWithoutTextIsNoReceipt() {
        assertEquals(null, read(photo(ink = 255)))
    }

    private fun read(photo: Bitmap): Receipt? {
        val lines = CompletableFuture<List<TextLine>?>()
        PhotoText.read(InputImage.fromBitmap(photo, 0), lines::complete)
        return Receipt.read(lines.get(60, TimeUnit.SECONDS)!!, today).orElse(null)
    }

    /** @param ink 0 is black, 255 is as white as the paper */
    private fun photo(degrees: Float = 0f, ink: Int = 20): Bitmap {
        val picture = Bitmap.createBitmap(1000, 1200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        canvas.drawColor(Color.WHITE)
        canvas.rotate(degrees, 500f, 600f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(ink, ink, ink)
            typeface = Typeface.MONOSPACE
            textSize = 40f
        }
        val rows = listOf(
            "CORNER SUPERMARKET" to "", "12 Example Road" to "", "09/02/2027 17:42" to "",
            "Rice 5kg" to "310.00", "Milk 1L" to "62.50", "Soap" to "913.00",
            "TOTAL" to "Rs 1,285.50", "Cash" to "1,300.00", "Change" to "14.50",
        )
        rows.forEachIndexed { i, (left, right) ->
            val y = 200f + i * 90
            canvas.drawText(left, 170f, y, paint)
            canvas.drawText(right, 830f - paint.measureText(right), y, paint)
        }
        return picture
    }
}
