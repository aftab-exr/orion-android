package com.aaftab.orion

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import com.aaftab.orion.WakeEngine.Companion.RATE
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class Detection { MATCH, INVALID, UNAVAILABLE }

object WakeDetector {
    private val microphone = Mutex()

    suspend fun listen(context: Context, phrase: String, ready: () -> Unit): Detection =
        withContext(Dispatchers.Default) {
            microphone.withLock {
                try {
                    WakeEngine(context).use { engine ->
                        currentCoroutineContext().ensureActive()
                        engine.stream(phrase)?.use { trial ->
                            capture(context, trial, ready)
                        } ?: Detection.INVALID
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    Detection.UNAVAILABLE
                } catch (_: LinkageError) {
                    Detection.UNAVAILABLE
                }
            }
        }

    private suspend fun capture(
        context: Context, trial: WakeEngine.Trial, ready: () -> Unit
    ): Detection {
        val manager = context.getSystemService(AudioManager::class.java) ?: return Detection.UNAVAILABLE
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
            manager.mode != AudioManager.MODE_NORMAL || manager.isMicrophoneMute) return Detection.UNAVAILABLE
        val channel = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioRecord.getMinBufferSize(RATE, channel, format)
        if (minimum <= 0) return Detection.UNAVAILABLE
        val pcm = ShortArray(1600)
        val samples = FloatArray(pcm.size)
        val recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
            channel, format, maxOf(6400, minimum))
        try {
            currentCoroutineContext().ensureActive()
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) return Detection.UNAVAILABLE
            withContext(Dispatchers.Main) { ready() }
            while (true) {
                currentCoroutineContext().ensureActive()
                if (manager.mode != AudioManager.MODE_NORMAL || manager.isMicrophoneMute ||
                    recorder.activeRecordingConfiguration?.isClientSilenced == true) return Detection.UNAVAILABLE
                // A blocking read may hang across OEM microphone interruptions.
                val count = recorder.read(pcm, 0, pcm.size, AudioRecord.READ_NON_BLOCKING)
                if (count < 0) return Detection.UNAVAILABLE
                if (count == 0) {
                    delay(50)
                    continue
                }
                currentCoroutineContext().ensureActive()
                for (i in 0 until count) samples[i] = pcm[i] / 32768f
                val frame = if (count == samples.size) samples else samples.copyOf(count)
                try {
                    if (trial.accept(frame)) return Detection.MATCH
                } finally {
                    frame.fill(0f)
                }
                pcm.fill(0)
            }
        } finally {
            pcm.fill(0)
            samples.fill(0f)
            recorder.release()
        }
    }
}
