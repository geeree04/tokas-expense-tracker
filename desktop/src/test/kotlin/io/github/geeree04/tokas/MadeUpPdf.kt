package io.github.geeree04.tokas

import java.io.ByteArrayOutputStream
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.encryption.AccessPermission
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts

/**
 * A real PDF file with these rows.
 *
 * @param pages each text with the place where it starts, or as a negative number where it ends
 */
internal fun madeUpPdf(
    pages: List<List<List<Pair<Int, String>>>>,
    password: String = "",
): ByteArray = PDDocument().use { pdf ->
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
