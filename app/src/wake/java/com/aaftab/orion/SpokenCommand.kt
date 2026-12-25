package com.aaftab.orion

// Main thread only. No extras, persisted text or externally supplied commands.
class SpokenCommand {
    private var pending: String? = null
    private var deadline = 0L

    fun offer(text: String, now: Long): Boolean {
        expire(now)
        if (pending != null) return false
        when (val command = Parser.parse(text)) {
            Command.Cancel, Command.Unknown -> return false
            is Command.Open -> if (command.name.isBlank()) return false
            else -> Unit
        }
        pending = text
        deadline = now + 5000
        return true
    }

    fun expire(now: Long) {
        if (now >= deadline) clear()
    }

    fun take(unlocked: Boolean, now: Long): String? {
        expire(now)
        val result = if (unlocked) pending else null
        clear()
        return result
    }

    fun clear() { pending = null }
}
