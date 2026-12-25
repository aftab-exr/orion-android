package com.aaftab.orion

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener

class Voice(
    private val context: Context,
    private val status: (Phase, Int) -> Unit,
    private val level: (Float) -> Unit,
    private val recognized: (String) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private val gate = VoiceGate()
    private val audio by lazy { context.getSystemService(AudioManager::class.java) }
    private var focus: AudioFocusRequest? = null
    private var recognizer: SpeechRecognizer? = null
    private var output: TextToSpeech? = null

    fun stop() {
        gate.next()
        handler.removeCallbacksAndMessages(null)
        recognizer?.let {
            runCatching { it.cancel() }
            runCatching { it.destroy() }
        }
        recognizer = null
        output?.let {
            runCatching { it.stop() }
            runCatching { it.shutdown() }
        }
        output = null
        focus?.let { audio?.abandonAudioFocusRequest(it) }
        focus = null
    }

    private fun finish(id: Int, error: Int = 0) {
        if (!gate.consume(id)) return
        stop()
        if (error == 0) status(Phase.IDLE, 0) else status(Phase.ERROR, error)
    }

    private fun attempt(id: Int, error: Int, block: () -> Unit) {
        if (!gate.active(id)) return
        try {
            block()
        } catch (_: SecurityException) {
            finish(id, R.string.voice_denied)
        } catch (_: RuntimeException) {
            finish(id, error)
        }
    }

    fun listen(language: Language) {
        stop()
        val id = gate.next()
        status(Phase.CHECKING, R.string.checking)
        handler.postDelayed({ finish(id, R.string.voice_timeout) }, 12_000)
        attempt(id, R.string.voice_missing) {
            if (audio?.mode != AudioManager.MODE_NORMAL || audio?.isMicrophoneMute != false) {
                return@attempt finish(id, R.string.mic_busy)
            }
            if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
                return@attempt finish(id, R.string.voice_missing)
            }
            val service = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizer = service
            service.setRecognitionListener(listener(id))
            checkLanguage(id, service, language, 0)
        }
    }

    private fun request(tag: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 5000L)

    private fun checkLanguage(id: Int, service: SpeechRecognizer, language: Language, index: Int) {
        if (!gate.active(id)) return
        val tag = language.tags.getOrNull(index) ?: return finish(id, R.string.voice_missing)
        val intent = request(tag)
        if (Build.VERSION.SDK_INT < 33) {
            service.startListening(intent)
            return
        }
        service.checkRecognitionSupport(intent, context.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                attempt(id, R.string.voice_missing) {
                    val installed = language.installed(support.installedOnDeviceLanguages)
                    if (installed != null) service.startListening(request(installed))
                    else checkLanguage(id, service, language, index + 1)
                }
            }

            override fun onError(error: Int) {
                attempt(id, R.string.voice_missing) {
                    // Some local engines cannot report support. Never use a generic recognizer.
                    if (error == SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT) service.startListening(intent)
                    else checkLanguage(id, service, language, index + 1)
                }
            }
        })
    }

    private fun listener(id: Int) = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (gate.active(id)) status(Phase.LISTENING, R.string.listening)
        }
        override fun onEndOfSpeech() {
            if (gate.active(id)) status(Phase.THINKING, R.string.processing)
        }
        override fun onResults(results: Bundle?) {
            if (!gate.consume(id)) return
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            stop()
            if (text.isNullOrBlank()) status(Phase.ERROR, R.string.no_speech)
            else recognized(text)
        }
        override fun onError(error: Int) = finish(id, when (error) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.voice_denied
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_AUDIO -> R.string.mic_busy
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.no_speech
            else -> R.string.voice_missing
        })
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) {
            if (gate.active(id) && rmsdB.isFinite()) level(rmsdB)
        }
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onPartialResults(partialResults: Bundle?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    fun speak(answer: String, language: Language) {
        stop()
        val id = gate.next()
        status(Phase.CHECKING, R.string.checking_voice)
        handler.postDelayed({ finish(id, R.string.tts_missing) }, 12_000)
        attempt(id, R.string.tts_missing) {
            output = TextToSpeech(context) { result ->
                handler.post {
                    attempt(id, R.string.tts_missing) {
                        val tts = output
                        if (tts == null || result != TextToSpeech.SUCCESS) finish(id, R.string.tts_missing)
                        else play(id, tts, language, answer)
                    }
                }
            }
        }
    }

    private fun play(id: Int, tts: TextToSpeech, language: Language, answer: String) {
        val voices = tts.voices.orEmpty().filter {
            !it.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
        }
        val tag = language.installed(voices.map { it.locale.toLanguageTag() })
        val voice = voices.firstOrNull { it.locale.toLanguageTag() == tag }
        if (voice == null || tts.setVoice(voice) != TextToSpeech.SUCCESS || tts.voice?.name != voice.name) {
            return finish(id, R.string.tts_missing)
        }
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener({ change ->
                if (change < 0) finish(id, R.string.audio_interrupted)
            }, handler).build()
        if (audio?.mode != AudioManager.MODE_NORMAL ||
            audio?.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            return finish(id, R.string.audio_interrupted)
        }
        focus = request
        tts.setAudioAttributes(attributes)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                handler.post { if (gate.active(id)) status(Phase.SPEAKING, R.string.speaking) }
            }
            override fun onDone(utteranceId: String?) { handler.post { finish(id) } }
            @Deprecated("Required by Android")
            override fun onError(utteranceId: String?) { handler.post { finish(id, R.string.tts_missing) } }
        })
        if (tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "answer") != TextToSpeech.SUCCESS) {
            finish(id, R.string.tts_missing)
        }
    }
}
