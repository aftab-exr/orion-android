package com.aaftab.orion

// Confined to the main thread. A start is valid once, in the process that saw the tap.
class MonitorGate {
    private var generation = 0L
    private var pending: Long? = null

    fun request(saved: String?, shown: String, visible: Boolean, allowed: Boolean): Long? {
        if (!visible || !allowed || saved.isNullOrBlank() || shown != saved || pending != null) return null
        generation++
        pending = generation
        return generation
    }

    fun consume(token: Long): Boolean {
        if (pending != token) return false
        pending = null
        return true
    }

    fun cancel() {
        pending = null
    }
}
