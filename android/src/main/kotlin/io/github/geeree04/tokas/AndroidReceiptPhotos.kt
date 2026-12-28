package io.github.geeree04.tokas

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.receipt.ReceiptPhotos
import java.io.IOException

/**
 * Uses the camera app and the photo picker of the phone, so ToKas needs no permission for the
 * camera or the gallery. The text is read on the phone.
 *
 * Has to be made in onCreate: Android gives a photo back also when it restarted the app meanwhile.
 */
internal class AndroidReceiptPhotos(
    private val activity: ComponentActivity,
    private val model: TokasModel,
) : ReceiptPhotos {

    private val photo = activity.cacheDir.resolve("photos/receipt.jpg")

    private val camera = activity.registerForActivityResult(TakePicture()) { taken ->
        if (taken) read(Uri.fromFile(photo)) else photo.delete()
    }

    private val gallery = activity.registerForActivityResult(PickVisualMedia()) { chosen ->
        if (chosen != null) read(chosen)
    }

    override fun take() {
        photo.parentFile?.mkdirs()
        camera.launch(FileProvider.getUriForFile(activity, "${activity.packageName}.photos", photo))
    }

    override fun choose() =
        gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))

    private fun read(uri: Uri) {
        model.startReading()
        val image = try {
            InputImage.fromFilePath(activity, uri)
        } catch (_: IOException) {
            photo.delete()
            return model.readPayment(null)
        }
        // The picture is in memory by now.
        photo.delete()
        PhotoText.read(image, model::readPayment)
    }
}
