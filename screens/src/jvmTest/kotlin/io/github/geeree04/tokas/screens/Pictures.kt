package io.github.geeree04.tokas.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import java.io.File
import org.jetbrains.skia.EncodedImageFormat

/** Draws a screen without opening a window. The result is a PNG. */
fun draw(
    width: Int,
    height: Int,
    moment: Float = 1.5f,
    letters: Float = 1f,
    sharpness: Float = 1f,
    content: @Composable () -> Unit,
): ByteArray {
    val scene = ImageComposeScene(
        (width * sharpness).toInt(),
        (height * sharpness).toInt(),
        Density(sharpness, letters),
    ) {
        CompositionLocalProvider(LocalFrozenMotion provides moment, content = content)
    }
    try {
        // More than once, because fonts are ready only after the first time.
        for (frame in 0L..2L) scene.render(frame * 1_000_000_000)
        return scene.render(3_000_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes
    } finally {
        scene.close()
    }
}

/** Saves a picture in build/look, to compare it with the approved design. */
fun save(name: String, picture: ByteArray) {
    File("build/look").apply { mkdirs() }.resolve("$name.png").writeBytes(picture)
}
