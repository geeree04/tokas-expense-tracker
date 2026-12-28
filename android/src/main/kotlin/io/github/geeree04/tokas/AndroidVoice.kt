package io.github.geeree04.tokas

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import io.github.geeree04.tokas.engine.text.QuickText
import io.github.geeree04.tokas.screens.voice.SpokenLanguage
import io.github.geeree04.tokas.screens.voice.Voice
import java.util.Locale

/** Null on phones that cannot turn speech into text by themselves. */
internal fun voiceOf(activity: ComponentActivity): Voice? {
    val possible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)
    return if (possible) AndroidVoice(activity) else null
}

/**
 * Uses only the speech reader that works on the phone itself, which Android has since version 12.
 * The usual one may send the sound to a server, so it is never used instead.
 *
 * Has to be made in onCreate, because it may ask for the microphone.
 */
@RequiresApi(Build.VERSION_CODES.S)
private class AndroidVoice(private val activity: ComponentActivity) : Voice {

    override var state: Voice.State by mutableStateOf(Voice.State.Quiet)
        private set
    override var language by mutableStateOf(
        if (Locale.getDefault().language == "fr") SpokenLanguage.FRENCH else SpokenLanguage.ENGLISH,
    )
        private set

    private var reader: SpeechRecognizer? = null

    private val microphone = activity.registerForActivityResult(RequestPermission()) { allowed ->
        if (allowed) {
            start()
        } else {
            state = Voice.State.Problem(
                "ToKas may not use the microphone. You can allow it in the settings of the phone.",
            )
        }
    }

    override fun listen(language: SpokenLanguage) {
        this.language = language
        val permission = Manifest.permission.RECORD_AUDIO
        val allowed = ContextCompat.checkSelfPermission(activity, permission)
        if (allowed == PackageManager.PERMISSION_GRANTED) start() else microphone.launch(permission)
    }

    override fun stop() {
        close()
        state = Voice.State.Quiet
    }

    private fun start() {
        close()
        state = Voice.State.Listening()
        reader = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity).apply {
            setRecognitionListener(Listener())
            startListening(request())
        }
    }

    private fun close() {
        reader?.destroy()
        reader = null
    }

    private fun request() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(
            RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
        )
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.tag)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, GUESSES)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            putStringArrayListExtra(
                RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(QuickText.knownWords()),
            )
        }
    }

    private fun problem(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
            "ToKas did not hear that. Tap the microphone to try again."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ->
            "This phone cannot understand ${language.nameInEnglish} without internet."
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // The phone downloads it, not ToKas.
                reader?.triggerModelDownload(request())
                "The phone has to fetch ${language.nameInEnglish} first. Try again in some minutes."
            } else {
                "Add ${language.nameInEnglish} for speech without internet in the phone's settings."
            }
        else -> "That did not work. Tap the microphone to try again."
    }

    private inner class Listener : RecognitionListener {
        override fun onPartialResults(partialResults: Bundle) {
            val soFar = partialResults.guesses().firstOrNull() ?: return
            if (state is Voice.State.Listening) state = Voice.State.Listening(soFar)
        }

        override fun onResults(results: Bundle) {
            val guesses = results.guesses()
            state = if (guesses.isEmpty()) {
                Voice.State.Problem(problem(SpeechRecognizer.ERROR_NO_MATCH))
            } else {
                Voice.State.Heard(guesses)
            }
        }

        override fun onError(error: Int) {
            state = Voice.State.Problem(problem(error))
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        private fun Bundle.guesses(): List<String> =
            getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                .filter { it.isNotBlank() }
    }

    companion object {
        private const val GUESSES = 5

        private val SpokenLanguage.tag: String
            get() = when (this) {
                SpokenLanguage.ENGLISH -> "en-US"
                SpokenLanguage.FRENCH -> "fr-FR"
            }

        private val SpokenLanguage.nameInEnglish: String
            get() = when (this) {
                SpokenLanguage.ENGLISH -> "English"
                SpokenLanguage.FRENCH -> "French"
            }
    }
}
