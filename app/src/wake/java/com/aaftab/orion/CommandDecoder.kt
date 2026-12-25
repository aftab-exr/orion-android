package com.aaftab.orion

import android.content.Context
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import java.io.Closeable

// One local decoder per active session. Reset each utterance, including silence.
class CommandDecoder(context: Context) : Closeable {
    private val engine = OnlineRecognizer(context.assets, OnlineRecognizerConfig().apply {
        featConfig.sampleRate = 16000
        featConfig.featureDim = 80
        modelConfig.transducer.encoder = "wake/encoder.onnx"
        modelConfig.transducer.decoder = "wake/decoder.onnx"
        modelConfig.transducer.joiner = "wake/joiner.onnx"
        modelConfig.tokens = "wake/tokens.txt"
        modelConfig.numThreads = 1
        modelConfig.debug = false
        modelConfig.provider = "cpu"
        enableEndpoint = true
        endpointConfig.rule2 = EndpointRule(true, 0.75f, 0f)
        endpointConfig.rule3 = EndpointRule(false, 0f, 10f)
        decodingMethod = "modified_beam_search"
        modelConfig.modelingUnit = "bpe"
        modelConfig.bpeVocab = "wake/scores.txt"
        hotwordsScore = 2.5f
    })
    private val stream = engine.createStream("OPEN FREE FIRE/OPEN YOUTUBE/OPEN YOU TUBE/OPEN CALCULATOR/CALL/ON SPEAKER/WHAT TIME IS IT")

    fun accept(samples: FloatArray): String? {
        stream.acceptWaveform(samples, 16000)
        while (engine.isReady(stream)) engine.decode(stream)
        if (!engine.isEndpoint(stream)) return null
        val text = engine.getResult(stream).text.trim()
        engine.reset(stream)
        return text.takeIf { it.isNotBlank() }
    }

    override fun close() {
        stream.release()
        engine.release()
    }
}
