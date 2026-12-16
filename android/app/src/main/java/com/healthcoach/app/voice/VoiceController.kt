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
 *
 * Each listening turn uses a fresh recogniser and a turn id. Callbacks from an older turn are
 * dropped, so a cancelled recogniser can never restart or overwrite the current turn.
 * The UI decides when to listen again (after the reply has been spoken, with a short gap).
 */
class VoiceController(private val context: Context) {
    enum class State { Idle, Listening, Speaking }

    var onPartial: (String) -> Unit = {}
    var onFinal: (String) -> Unit = {}
    var onState: (State) -> Unit = {}
    /** Nothing usable was heard (silence timeout, no match, or the speech service was busy). */
    var onSilence: () -> Unit = {}
    var onError: (String) -> Unit = {}

    var locale: Locale = Locale.getDefault()
        set(value) {
            field = value
            applyTtsLocale()
        }

    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var turn = 0
    private var finalDelivered = false
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pending: Pair<String, (() -> Unit)?>? = null
    private var activeUtterance: String? = null
    private val doneCallbacks = mutableMapOf<String, () -> Unit>()

    val recognitionAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    // ---------- listening ----------

    /** Starts one listening turn. Any speaking stops first, so the phone does not hear itself. */
    fun listen() = main.post {
        if (!recognitionAvailable) {
            onError("Speech recognition is not available on this phone. You can still type.")
            return@post
        }
        silenceTts()
        startTurn()
    }

    private fun startTurn() {
        dropRecognizer()
        val id = ++turn
        finalDelivered = false
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                if (id != turn || finalDelivered) return
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
            }

            override fun onResults(results: Bundle?) {
                if (id != turn || finalDelivered) return
                finalDelivered = true
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                onState(State.Idle)
                dropRecognizer()
                if (text.isNotEmpty()) onFinal(text) else onSilence()
            }

            override fun onError(error: Int) {
                if (id != turn || finalDelivered) return
                finalDelivered = true
                onState(State.Idle)
                dropRecognizer()
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_CLIENT,
                    SpeechRecognizer.ERROR_AUDIO -> onSilence()
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        onError("The microphone permission is needed for voice.")
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                    SpeechRecognizer.ERROR_SERVER ->
                        onError("Speech recognition on this phone needs an internet connection right now.")
                    else -> onError("I could not hear that. Please try again.")
                }
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Give the user time to start and to finish. The defaults are too short and cut people off.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        try {
            r.startListening(intent)
            onState(State.Listening)
        } catch (e: Exception) {
            dropRecognizer()
            onState(State.Idle)
            onSilence()
        }
    }

    /** Stops the current listening turn and ignores any late callback from it. */
    fun stopListening() = main.post {
        dropRecognizer()
        onState(State.Idle)
    }

    private fun dropRecognizer() {
        turn++
        val r = recognizer
        recognizer = null
        if (r != null) {
            runCatching { r.cancel() }
            main.post { runCatching { r.destroy() } }
        }
    }

    // ---------- speaking ----------

    private fun ensureTts() {
        if (tts != null) return
        tts = TextToSpeech(context) { status ->
            main.post {
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    applyTtsLocale()
                    pending?.let { (text, done) ->
                        pending = null
                        speak(text, done)
                    }
                } else {
                    pending = null
                    onError("Text to speech is not available on this phone.")
                }
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                main.post { if (utteranceId != null && utteranceId == activeUtterance) onState(State.Speaking) }
            }

            override fun onDone(utteranceId: String?) {
                main.post {
                    if (utteranceId == null || utteranceId != activeUtterance) return@post
                    activeUtterance = null
                    onState(State.Idle)
                    doneCallbacks.remove(utteranceId)?.invoke()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                main.post {
                    if (utteranceId == null || utteranceId != activeUtterance) return@post
                    activeUtterance = null
                    onState(State.Idle)
                    doneCallbacks.remove(utteranceId)?.invoke()
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                // Called for an interrupted utterance. Never continue the call from a stopped one.
                main.post { if (utteranceId != null && utteranceId == activeUtterance) { activeUtterance = null; onState(State.Idle) } }
            }
        })
    }

    private fun applyTtsLocale() {
        if (ttsReady) tts?.language = locale
    }

    /** Stops TTS without calling the done callback of the current utterance. */
    private fun silenceTts() {
        activeUtterance = null
        doneCallbacks.clear()
        runCatching { tts?.stop() }
    }

    /** Reads `text` aloud, then calls `onDone`. Stops any listening first so the phone does not hear itself. */
    fun speak(text: String, onDone: (() -> Unit)? = null) {
        main.post {
            ensureTts()
            if (!ttsReady) {
                pending = text to onDone
                return@post
            }
            dropRecognizer()
            silenceTts()
            val id = UUID.randomUUID().toString()
            activeUtterance = id
            if (onDone != null) doneCallbacks[id] = onDone
            onState(State.Speaking)
            try {
                val mode = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
                if (mode == null || mode == TextToSpeech.ERROR) {
                    activeUtterance = null
                    doneCallbacks.remove(id)
                    onState(State.Idle)
                    onDone?.invoke()
                }
            } catch (e: Exception) {
                activeUtterance = null
                doneCallbacks.remove(id)
                onState(State.Idle)
                onDone?.invoke()
            }
        }
    }

    /** Stops speaking right now. The done callback of the stopped utterance is not called. */
    fun stopSpeaking() = main.post {
        silenceTts()
        onState(State.Idle)
    }

    /** Ends everything: listening, speaking and any queued callbacks. */
    fun stopAll() = main.post {
        pending = null
        silenceTts()
        dropRecognizer()
        onState(State.Idle)
    }

    fun release() = main.post {
        pending = null
        silenceTts()
        dropRecognizer()
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
    }
}
