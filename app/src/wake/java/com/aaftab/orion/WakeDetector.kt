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
                            capture(context, ready, accept = trial::accept)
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

    suspend fun commands(context: Context, ready: () -> Unit, allowed: () -> Boolean,
                         result: (String) -> Boolean): Detection = withContext(Dispatchers.Default) {
        microphone.withLock {
            try {
                CommandDecoder(context).use { decoder ->
                    capture(context, ready, allowed) { frame ->
                        val text = decoder.accept(frame) ?: return@capture false
                        withContext(Dispatchers.Main) { !allowed() || result(text) }
                    }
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
        context: Context, ready: () -> Unit, allowed: () -> Boolean = { true },
        accept: suspend (FloatArray) -> Boolean
    ): Detection {
        val manager = context.getSystemService(AudioManager::class.java) ?: return Detection.UNAVAILABLE
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
            manager.mode != AudioManager.MODE_NORMAL || manager.isMicrophoneMute) return Detection.UNAVAILABLE
        val channel = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioRecord.getMinBufferSize(RATE, channel, format)
        if (minimum <= 0) return Detection.UNAVAILABLE
        val pcm = ShortArray(1600)
        val samples = AudioFrame()
        val recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
            channel, format, maxOf(6400, minimum))
        try {
            currentCoroutineContext().ensureActive()
            if (!allowed()) return Detection.UNAVAILABLE
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) return Detection.UNAVAILABLE
            withContext(Dispatchers.Main) { ready() }
            while (true) {
                currentCoroutineContext().ensureActive()
                if (!allowed() || manager.mode != AudioManager.MODE_NORMAL || manager.isMicrophoneMute ||
                    recorder.activeRecordingConfiguration?.isClientSilenced == true) return Detection.UNAVAILABLE
                // A blocking read may hang across OEM microphone interruptions.
                val count = recorder.read(pcm, 0, pcm.size, AudioRecord.READ_NON_BLOCKING)
                if (count < 0) return Detection.UNAVAILABLE
                if (count == 0) {
                    delay(50)
                    continue
                }
                currentCoroutineContext().ensureActive()
                try {
                    if (accept(samples.convert(pcm, count))) return Detection.MATCH
                } finally {
                    samples.clear()
                    pcm.fill(0, 0, count)
                }
            }
        } finally {
            pcm.fill(0)
            samples.clear()
            recorder.release()
        }
    }
}
