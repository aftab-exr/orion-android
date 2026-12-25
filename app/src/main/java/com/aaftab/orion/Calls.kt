package com.aaftab.orion

enum class Route { DEFAULT, SPEAKER, EARPIECE }

private val suffixCall = Regex("""(.+?) (?:call karo|call lagao|कॉल करो|कॉल लगाओ|کال کرو|کال لگاؤ)""")
private val connector = Regex(""" (?:ko|par|pe|को|पर|کو|پر)$""")
private val speaker = Regex(""" (?:on speaker(?:phone)?|speaker(?: pe| par)?|स्पीकर पर|اسپیکر پر)$""")
private val earpiece = Regex(""" (?:on (?:the )?earpiece|(?:phone ke )?earpiece(?: pe| par)?|ईयरपीस पर|ایئر پیس پر)$""")

fun parseCall(text: String): Command.Call? {
    val prefix = text.startsWith("call ") || text.startsWith("dial ")
    val target = when {
        text == "call" || text == "dial" -> ""
        prefix -> text.substringAfter(' ')
        else -> suffixCall.matchEntire(text)?.groupValues?.get(1) ?: return null
    }
    val route = when {
        speaker.containsMatchIn(target) -> Route.SPEAKER
        earpiece.containsMatchIn(target) -> Route.EARPIECE
        else -> Route.DEFAULT
    }
    val name = target.replace(speaker, "").replace(earpiece, "")
    return Command.Call(if (prefix) name else name.replace(connector, ""), route)
}

// No post-dial sequences, service codes, URI escapes or alphabetic extensions.
fun phoneNumber(raw: String): String? {
    if (raw.length !in 1..64) return null
    val value = raw.trim().map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
    if (!Regex("""\+?(?:[0-9]++|\([0-9]++\))(?:[ .-]?(?:[0-9]++|\([0-9]++\)))*""").matches(value)) return null
    val digits = value.filter { it in '0'..'9' }
    if (digits.length !in 2..15) return null
    return if (value.startsWith('+')) "+$digits" else digits
}

data class Destination(val name: String?, val number: String)

interface Phone {
    fun contactsAllowed(): Boolean
    fun callsAllowed(): Boolean
    suspend fun lookup(name: String): List<Destination>
    fun nonEmergency(number: String): Boolean
    fun openDialer(number: String): Boolean
    fun directCall(number: String): Boolean
}

sealed interface CallStep : State {
    data object ContactsAccess : CallStep
    data class Choose(val matches: List<Destination>, val route: Route) : CallStep
    data class Review(
        val destination: Destination,
        val route: Route,
        val directAvailable: Boolean,
        val confirming: Boolean = false,
        val fallback: Boolean = false
    ) : CallStep
}

class Calls(private val device: Device, private val phone: Phone) {
    suspend fun resolve(command: Command.Call): State {
        if (!device.unlocked()) return State.Error.LOCKED
        val target = command.target
        if (target.isBlank()) return State.Error.CALL_TARGET
        val number = phoneNumber(target)
        if (number != null) return review(Destination(null, number), command.route)
        if (!Regex("""[\p{L}\p{M} .'-]+""").matches(target) || target.none { it.isLetter() }) {
            return State.Error.INVALID_NUMBER
        }
        if (!phone.contactsAllowed()) return CallStep.ContactsAccess
        val rows = phone.lookup(target)
        if (rows.size > 30) return State.Error.NARROW_SEARCH
        val matches = rows.mapNotNull { entry ->
            phoneNumber(entry.number)?.let { entry.copy(number = it) }
        }.distinct()
        if (!device.unlocked()) return State.Error.LOCKED
        if (!phone.contactsAllowed()) return CallStep.ContactsAccess
        return when (matches.size) {
            0 -> State.Error.NO_CONTACT
            1 -> review(matches.single(), command.route)
            else -> CallStep.Choose(matches, command.route)
        }
    }

    fun review(destination: Destination, route: Route): State {
        if (!device.unlocked()) return State.Error.LOCKED
        if (destination.name != null && !phone.contactsAllowed()) return CallStep.ContactsAccess
        val number = destination.number
        val eligible = number.count(Char::isDigit) >= 7 && phone.nonEmergency(number)
        return CallStep.Review(destination, route, eligible)
    }

    fun proceed(step: CallStep.Review, direct: Boolean): State {
        if (!device.unlocked()) return State.Error.LOCKED
        if (step.destination.name != null && !phone.contactsAllowed()) return CallStep.ContactsAccess
        val number = step.destination.number
        if (phoneNumber(number) != number) return State.Error.INVALID_NUMBER
        if (!direct) return if (phone.openDialer(number)) State.Idle else State.Error.UNAVAILABLE
        val fallback = step.copy(directAvailable = false, confirming = false, fallback = true)
        if (!step.directAvailable || !phone.callsAllowed() || !phone.nonEmergency(number)) return fallback
        if (!step.confirming) return step.copy(confirming = true)
        return if (phone.directCall(number)) State.Idle else fallback
    }
}
