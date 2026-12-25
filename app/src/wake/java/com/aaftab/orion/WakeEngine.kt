package com.aaftab.orion

import android.content.Context
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import java.io.Closeable

// Each live session or synthetic trial gets a fresh stream. Never feed samples across trials.
class WakeEngine(context: Context) : Closeable {
    companion object { const val RATE = 16000 }

    private val encoder = context.assets.open("wake/scores.txt").bufferedReader()
        .useLines { WakePhrase.parseScores(it) }
    private val detector = KeywordSpotter(context.assets, KeywordSpotterConfig().apply {
        featConfig.sampleRate = RATE
        featConfig.featureDim = 80
        modelConfig.transducer.encoder = "wake/encoder.onnx"
        modelConfig.transducer.decoder = "wake/decoder.onnx"
        modelConfig.transducer.joiner = "wake/joiner.onnx"
        modelConfig.tokens = "wake/tokens.txt"
        modelConfig.numThreads = 1
        modelConfig.debug = false
        modelConfig.provider = "cpu"
        keywordsScore = 2.5f
        keywordsThreshold = 0.10f
        maxActivePaths = 4
        keywordsFile = "wake/base.txt"
    })

    fun stream(phrase: String): Trial? {
        val tokens = encoder.encode(phrase) ?: return null
        val custom = !phrase.equals(WakePhrase.DEFAULT, ignoreCase = true)
        // ION is usually pronounced as a suffix. Also try a segmentation preserving the I sound.
        val keywords = if (custom) "$tokens @chosen" else
            "▁OR ▁I AN @default"
        val stream = detector.createStream(keywords)
        return Trial(stream, if (custom) "chosen" else "default")
    }

    inner class Trial internal constructor(private val stream: OnlineStream, private val expected: String) : Closeable {
        fun accept(frame: FloatArray): Boolean {
            stream.acceptWaveform(frame, RATE)
            while (detector.isReady(stream)) {
                detector.decode(stream)
                val label = detector.getResult(stream).keyword
                if (label == expected) return true
                // The native library appends the base graph to every custom stream.
                if (label.isNotEmpty()) detector.reset(stream)
            }
            return false
        }

        override fun close() = stream.release()
    }

    override fun close() = detector.release()
}
