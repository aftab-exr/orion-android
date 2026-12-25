package com.aaftab.orion

import java.util.Locale

class WakePhrase(private val scores: Map<String, Double>) {
    companion object {
        const val DEFAULT = "Orion"
        fun parseScores(lines: Sequence<String>) = WakePhrase(lines.associate {
            it.substringBefore(' ') to it.substringAfter(' ').toDouble()
        })
    }

    // Find the highest scoring complete segmentation. Never submit unknown tokens.
    fun encode(text: String): String? {
        if (text.length > 48 || !Regex("[a-zA-Z ]+").matches(text)) return null
        val words = text.trim().uppercase(Locale.ROOT).split(Regex(" +"))
        if (words.size !in 1..3 || words.sumOf { it.length } < 5 ||
            words.any { it.length !in 2..18 || it.none { c -> c in "AEIOUY" } } ||
            words.joinToString(" ") in setOf("HELLO", "CANCEL", "PLEASE", "ASSISTANT", "THANK YOU")) return null
        val output = mutableListOf<String>()
        for (word in words) {
            val input = "▁$word"
            val best = DoubleArray(input.length + 1) { Double.NEGATIVE_INFINITY }
            val previous = IntArray(best.size) { -1 }
            best[0] = 0.0
            for (end in 1..input.length) {
                for (start in 0 until end) {
                    val score = scores[input.substring(start, end)] ?: continue
                    val value = best[start] + score
                    if (value > best[end]) {
                        best[end] = value
                        previous[end] = start
                    }
                }
            }
            var end = input.length
            val reversed = mutableListOf<String>()
            while (end > 0) {
                val start = previous[end]
                if (start < 0) return null
                reversed.add(input.substring(start, end))
                end = start
            }
            output.addAll(reversed.asReversed())
        }
        return output.joinToString(" ")
    }
}
