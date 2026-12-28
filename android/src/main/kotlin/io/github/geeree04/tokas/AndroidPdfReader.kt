package io.github.geeree04.tokas

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import io.github.geeree04.tokas.engine.receipt.TextLine
import io.github.geeree04.tokas.screens.statement.PdfReader
import io.github.geeree04.tokas.screens.statement.PdfText
import java.io.IOException
import java.io.StringWriter

/**
 * Takes the words out of a PDF with PDFBox. The Windows app has the same class with its own edition of
 * PDFBox, and both have to pass the same tests.
 */
internal class AndroidPdfReader(private val context: Context) : PdfReader {

    override fun read(file: ByteArray, password: String): PdfText = try {
        // Its letter tables are files inside the app.
        PDFBoxResourceLoader.init(context)
        PDDocument.load(file, password).use { pdf ->
            if (pdf.numberOfPages > MOST_PAGES) PdfText.Unreadable
            else PdfText.Pages((1..pdf.numberOfPages).map { page -> Words().of(pdf, page) })
        }
    } catch (_: InvalidPasswordException) {
        PdfText.Locked
    } catch (_: IOException) {
        PdfText.Unreadable
    } catch (_: RuntimeException) {
        // A damaged file can break PDFBox in many ways.
        PdfText.Unreadable
    } catch (_: StackOverflowError) {
        // One that points at itself.
        PdfText.Unreadable
    } catch (_: OutOfMemoryError) {
        // A small file can unpack to a huge one.
        PdfText.Unreadable
    }

    /** Collects every word with its place, where PDFBox itself would write lines. */
    private class Words : PDFTextStripper() {
        private val words = mutableListOf<TextLine>()

        fun of(pdf: PDDocument, page: Int): List<TextLine> {
            startPage = page
            endPage = page
            writeText(pdf, StringWriter())
            return words
        }

        override fun writeString(text: String, letters: List<TextPosition>) {
            var word = mutableListOf<TextPosition>()
            for (letter in letters) {
                val before = word.lastOrNull()
                val gap = before != null &&
                    letter.xDirAdj - (before.xDirAdj + before.widthDirAdj) > letter.widthOfSpace
                if (letter.unicode.isBlank() || gap) {
                    finish(word)
                    word = mutableListOf()
                }
                if (letter.unicode.isNotBlank()) word += letter
            }
            finish(word)
        }

        private fun finish(word: List<TextPosition>) {
            if (word.isEmpty()) return
            val last = word.last()
            val middle = (word.first().xDirAdj + last.xDirAdj + last.widthDirAdj) / 2
            words += TextLine(
                word.joinToString("") { it.unicode },
                middle.toDouble(), last.yDirAdj.toDouble(), last.heightDir.toDouble(), 0.0,
            )
        }
    }

    private companion object {
        const val MOST_PAGES = 200
    }
}
