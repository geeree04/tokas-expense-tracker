package io.github.geeree04.tokas.screens.receipt

/**
 * Lets someone photograph a receipt or pick a photo of one. The answer goes to the model and not
 * back here, because Android may restart the app while the camera is open.
 */
interface ReceiptPhotos {
    fun take()

    fun choose()
}
