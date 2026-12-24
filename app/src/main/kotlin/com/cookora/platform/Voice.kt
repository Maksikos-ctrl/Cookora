package com.cookora.platform

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech

/** Reads text aloud in the app language. */
class Speaker(context: Context) {
    private var ready = false
    private var pending: String? = null
    private val engine: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        pending?.let(::say)
    }

    fun say(text: String) {
        if (!ready) {
            pending = text
            return
        }
        pending = null
        engine.language = AppLanguage.locale()
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "step")
    }

    fun stop() {
        pending = null
        if (ready) engine.stop()
    }

    fun release() = engine.shutdown()
}

/**
 * Speech to text. In [continuous] mode it keeps listening after each phrase, for hands-free cooking.
 * Must be used from the main thread, as the system recognizer requires.
 */
class Listener(
    private val context: Context,
    private val continuous: Boolean,
    private val onPhrase: (String) -> Unit,
    private val onStopped: () -> Unit = {},
) {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    fun start(): Boolean {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return false
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply { setRecognitionListener(callbacks) }
        listen()
        return true
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, AppLanguage.locale().toLanguageTag())
        recognizer?.startListening(intent)
    }

    private fun finishPhrase(delayMs: Long) {
        if (continuous) {
            handler.postDelayed(::listen, delayMs)
        } else {
            stop()
            onStopped()
        }
    }

    private val callbacks = object : RecognitionListener {
        override fun onResults(results: Bundle) {
            results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPhrase)
            finishPhrase(300)
        }

        override fun onError(error: Int) {
            // Silence is normal in hands-free mode. Missing permission is not going to fix itself.
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                stop()
                onStopped()
            } else {
                finishPhrase(1_000)
            }
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onPartialResults(partialResults: Bundle?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
