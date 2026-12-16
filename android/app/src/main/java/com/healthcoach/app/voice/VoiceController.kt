package com.healthcoach.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

val LANGUAGES = listOf("English", "Hindi", "Tamil", "Telugu", "Kannada", "Malayalam", "Bengali", "Marathi", "Gujarati", "Punjabi")

/** The speech language to use for a chosen reply language and country. */
fun localeFor(language: String, country: String): Locale = when (language) {
    "Hindi" -> Locale.forLanguageTag("hi-IN")
    "Tamil" -> Locale.forLanguageTag("ta-IN")
    "Telugu" -> Locale.forLanguageTag("te-IN")
    "Kannada" -> Locale.forLanguageTag("kn-IN")
    "Malayalam" -> Locale.forLanguageTag("ml-IN")
    "Bengali" -> Locale.forLanguageTag("bn-IN")
    "Marathi" -> Locale.forLanguageTag("mr-IN")
    "Gujarati" -> Locale.forLanguageTag("gu-IN")
    "Punjabi" -> Locale.forLanguageTag("pa-IN")
    else -> if (country.equals("India", ignoreCase = true)) Locale.forLanguageTag("en-IN") else Locale.US
}

/**
 * Voice for every AI provider, using the phone's own speech recognition and text-to-speech.
 * The AI only ever sees text, so it works the same with any provider.
 * The recogniser stops by itself when the user stops talking (silence detection), then `onFinal` fires.
 *
 * Upgrade path (see README): providers with native voice (Gemini Live, OpenAI Realtime, Grok Voice) or cloud
 * speech-to-text (Groq Whisper) can replace this class behind the same callbacks.
 */
class VoiceController(private val context: Context) {
    enum class State { Idle, Listening, Speaking }

    var onPartial: (String) -> Unit = {}
    var onFinal: (String) -> Unit = {}
    var onState: (State) -> Unit = {}
    /** Nothing was heard (timeout or no match). In call mode the UI usually just listens again. */
    var onSilence: () -> Unit = {}
    var onError: (String) -> Unit = {}

    var locale: Locale = Locale.getDefault()
        set(value) {
            field = value
            applyTtsLocale()
        }

    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pending: Pair<String, (() -> Unit)?>? = null
    private val doneCallbacks = mutableMapOf<String, () -> Unit>()

    val recognitionAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    // ---------- listening ----------

    fun listen() = main.post {
        if (!recognitionAvailable) {
            onError("Speech recognition is not available on this phone. You can still type.")
            return@post
        }
        tts?.stop()
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also {
            it.setRecognitionListener(listener)
            recognizer = it
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        r.startListening(intent)
        onState(State.Listening)
    }

    fun stopListening() = main.post { recognizer?.cancel(); onState(State.Idle) }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
        }

        override fun onResults(results: Bundle?) {
            onState(State.Idle)
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
            if (text.isNotEmpty()) onFinal(text) else onSilence()
        }

        override fun onError(error: Int) {
            onState(State.Idle)
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> onSilence()
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> this@VoiceController.onError("The microphone permission is needed for voice.")
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                    this@VoiceController.onError("Speech recognition on this phone needs an internet connection right now.")
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    recognizer?.cancel()
                    this@VoiceController.onError("The speech service is busy. Please try again.")
                }
                else -> this@VoiceController.onError("I could not hear that. Please try again.")
            }
        }
    }

    // ---------- speaking ----------

    private fun ensureTts() {
        if (tts != null) return
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                applyTtsLocale()
                pending?.let { (text, done) ->
                    pending = null
                    speak(text, done)
                }
            } else {
                onError("Text to speech is not available on this phone.")
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                main.post { onState(State.Speaking) }
            }

            override fun onDone(utteranceId: String?) {
                main.post {
                    onState(State.Idle)
                    utteranceId?.let { doneCallbacks.remove(it)?.invoke() }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                main.post {
                    onState(State.Idle)
                    utteranceId?.let { doneCallbacks.remove(it)?.invoke() }
                }
            }
        })
    }

    private fun applyTtsLocale() {
        if (ttsReady) tts?.language = locale
    }

    /** Reads `text` aloud, then calls `onDone`. Stops any listening first so the phone does not hear itself. */
    fun speak(text: String, onDone: (() -> Unit)? = null) {
        main.post {
            ensureTts()
            if (!ttsReady) {
                pending = text to onDone
                return@post
            }
            recognizer?.cancel()
            val id = UUID.randomUUID().toString()
            if (onDone != null) doneCallbacks[id] = onDone
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        }
    }

    fun stopSpeaking() = main.post {
        doneCallbacks.clear()
        tts?.stop()
        onState(State.Idle)
    }

    /** Ends everything: listening, speaking and any queued callbacks. */
    fun stopAll() = main.post {
        pending = null
        doneCallbacks.clear()
        recognizer?.cancel()
        tts?.stop()
        onState(State.Idle)
    }

    fun release() = main.post {
        pending = null
        doneCallbacks.clear()
        recognizer?.destroy()
        recognizer = null
        tts?.shutdown()
        tts = null
        ttsReady = false
    }
}
