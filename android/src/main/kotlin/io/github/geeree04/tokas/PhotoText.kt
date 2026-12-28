package io.github.geeree04.tokas

import android.graphics.Point
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.geeree04.tokas.engine.receipt.TextLine
import kotlin.math.atan2
import kotlin.math.hypot

/** Reads the text on a photo, on the phone itself. */
internal object PhotoText {

    /** Null when the photo could not be read. */
    fun read(image: InputImage, onRead: (List<TextLine>?) -> Unit) {
        val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        reader.process(image).addOnCompleteListener { task ->
            reader.close()
            val text = if (task.isSuccessful) task.result else null
            onRead(text?.textBlocks?.flatMap { it.lines }?.mapNotNull { it.toTextLine() })
        }
    }

    private fun Text.Line.toTextLine(): TextLine? {
        // From the upper left corner of the text, clockwise.
        val (upperLeft, upperRight, lowerRight, lowerLeft) = cornerPoints?.toList() ?: return null
        return TextLine(
            text,
            (upperLeft.x + lowerRight.x) / 2.0,
            (upperLeft.y + lowerRight.y) / 2.0,
            distance(upperLeft, lowerLeft),
            Math.toDegrees(
                atan2(
                    (upperRight.y - upperLeft.y).toDouble(), (upperRight.x - upperLeft.x).toDouble(),
                ),
            ),
        )
    }

    private fun distance(one: Point, other: Point): Double =
        hypot((one.x - other.x).toDouble(), (one.y - other.y).toDouble())
}
