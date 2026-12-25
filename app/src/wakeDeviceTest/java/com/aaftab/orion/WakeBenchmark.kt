package com.aaftab.orion

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import android.os.SystemClock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random

// Runs in the test APK only. No AudioRecord, network, saved preferences or UI.
class WakeBenchmark : Instrumentation() {
    private var commands = false

    override fun onCreate(arguments: Bundle?) {
        commands = arguments?.getString("commands") == "true"
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val report = Bundle()
        val started = SystemClock.elapsedRealtime()
        try {
            if (commands) {
                CommandDecoder(targetContext).use { decoder ->
                    for (source in 0..5) for (sample in 0..2) {
                        val clip = samples(source, sample, false)
                        val results = clip.mapNotNull { decoder.accept(it) }
                        // Only synthetic fixture text is reported. Never execute a command.
                        report.putString("sample${source}_$sample", results.joinToString(" / ").take(100))
                    }
                }
                finish(Activity.RESULT_OK, report)
                return
            }
            WakeEngine(targetContext).use { engine ->
                val phrases = listOf(WakePhrase.DEFAULT, "Blue Planet")
                for ((index, phrase) in phrases.withIndex()) {
                    for (source in 0..2) {
                        for (noisy in listOf(false, true)) {
                            if (noisy && source != index) continue
                            val count = (0 until 30).count { sample ->
                                val frames = samples(source, sample, noisy)
                                engine.stream(phrase)!!.use { detector ->
                                    frames.any { detector.accept(it) }
                                }
                            }
                            val kind = when {
                                source == 2 -> "unrelated"
                                source != index -> "otherPhrase"
                                noisy -> "noisy"
                                else -> "clean"
                            }
                            report.putInt("phrase${index}_$kind", count)
                        }
                    }
                }
                val reset = engine.stream(WakePhrase.DEFAULT)!!
                report.putBoolean("resetMatched", reset.use { detector ->
                    samples(0, 0, false).any { detector.accept(it) }
                })
            }
            report.putLong("elapsedMs", SystemClock.elapsedRealtime() - started)
            finish(Activity.RESULT_OK, report)
        } catch (e: Throwable) {
            report.putString("failure", e.javaClass.simpleName)
            finish(Activity.RESULT_CANCELED, report)
        }
    }

    private fun samples(source: Int, sample: Int, noisy: Boolean): List<FloatArray> {
        val folder = if (commands) "commands" else "synthetic"
        val bytes = context.assets.open("$folder/$source-$sample.pcm").use { it.readBytes() }
        val pcm = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val random = Random((source * 100 + sample).toLong())
        // 300 ms lead-in and at least one second of trailing silence for streaming decode.
        return List((if (commands) 25 else 13) + (pcm.remaining() + 1599) / 1600) { block ->
            FloatArray(1600) {
                val value = if (block >= 3 && pcm.hasRemaining()) pcm.get() / 32768f else 0f
                val noise = if (noisy) random.nextGaussian().toFloat() * 0.01f else 0f
                (value + noise).coerceIn(-1f, 1f)
            }
        }
    }
}
