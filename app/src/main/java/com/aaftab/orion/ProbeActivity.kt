package com.aaftab.orion

import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Log
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.aaftab.orion.databinding.ProbeBinding

class ProbeActivity : OrionActivity() {
    private lateinit var binding: ProbeBinding
    private var engine: TextToSpeech? = null
    private var generation = 0

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        binding = ProbeBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun onStart() {
        super.onStart()
        val current = ++generation
        val service = try {
            if (SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) R.string.available
            else R.string.missing
        } catch (_: RuntimeException) {
            R.string.failed
        }

        fun show(locales: String) {
            if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                Log.i("OrionProbe", "Service=${getString(service)}, TTS=$locales")
            }
            binding.root.text = getString(R.string.probe, getString(service), locales)
        }

        show(getString(R.string.checking))
        engine = TextToSpeech(this) { status ->
            binding.root.post {
                if (current != generation) return@post
                val voices = if (status == TextToSpeech.SUCCESS) engine?.voices else null
                val tags = voices?.filter {
                    !it.isNetworkConnectionRequired &&
                        TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
                }?.map { it.locale.toLanguageTag() }
                show(if (tags == null) getString(R.string.failed)
                    else supportedLocales(tags).ifEmpty { getString(R.string.missing) })
            }
        }
    }

    override fun onStop() {
        generation++
        engine?.shutdown()
        engine = null
        super.onStop()
    }
}
