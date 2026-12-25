package com.aaftab.orion

// One capture owns this buffer. The decoder consumes each frame synchronously.
internal class AudioFrame {
    private var samples = FloatArray(0)

    fun convert(pcm: ShortArray, count: Int): FloatArray {
        require(count in 1..pcm.size)
        if (samples.size != count) {
            clear()
            samples = FloatArray(count)
        }
        for (i in samples.indices) samples[i] = pcm[i] / 32768f
        return samples
    }

    fun clear() = samples.fill(0f)
}
