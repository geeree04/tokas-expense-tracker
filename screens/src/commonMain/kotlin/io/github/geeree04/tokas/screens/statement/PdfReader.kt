package io.github.geeree04.tokas.screens.statement

import io.github.geeree04.tokas.engine.receipt.TextLine

/** Takes the words out of a PDF. Android and Windows need another library for it. */
fun interface PdfReader {
    /** Can take a moment. Nothing of the file or the password is kept. */
    fun read(file: ByteArray, password: String): PdfText
}

sealed interface PdfText {
    /** The words of each page, with their places. */
    data class Pages(val pages: List<List<TextLine>>) : PdfText

    /** It needs a password, or another one. */
    data object Locked : PdfText

    data object Unreadable : PdfText
}
