package com.aaftab.orion

import java.text.Normalizer
import java.util.Locale

enum class Radio { WIFI, BLUETOOTH, AIRPLANE }

sealed interface Command {
    data object Time : Command
    data object Date : Command
    data object Battery : Command
    data object Cancel : Command
    data object Unknown : Command
    data class Call(val target: String, val route: Route = Route.DEFAULT) : Command
    data class Open(val name: String) : Command
    data class Settings(val radio: Radio, val enabled: Boolean?) : Command
    data class Calculate(val expression: String) : Command
}

private val spaces = Regex("\\s+")
fun normalize(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        .replace('’', '\'').replace('−', '-').replace('‑', '-').replace('‐', '-')
        .map { it.digitToIntOrNull()?.digitToChar() ?: it }
        .joinToString("").trim().replace(spaces, " ")

object Parser {
    private val phrases = buildMap<String, Command> {
        fun add(command: Command, variants: String) {
            variants.split('|').forEach { put(normalize(it), command) }
        }
        add(Command.Time, "time|what time is it|what's the time|current time|what is the time|kitne baje hain|kitne baje hai|time kya hai|कितने बजे हैं|کتنے بجے ہیں")
        add(Command.Date, "date|today's date|what is today's date|what's today's date|aaj ki date kya hai|aaj ki tareekh|आज की तारीख क्या है|آج کی تاریخ کیا ہے")
        add(Command.Battery, "battery|battery level|battery percentage|battery kitni hai|बैटरी कितनी है|بیٹری کتنی ہے")
        add(Command.Cancel, "cancel|stop|ruko|band karo|रुको|रद्द करो|رکو|منسوخ کرو")
        fun settings(radio: Radio, names: String) {
            names.split('|').forEach { name ->
                val on = Command.Settings(radio, true)
                val off = Command.Settings(radio, false)
                add(Command.Settings(radio, null), "$name|$name settings|open $name settings")
                add(on, "turn on $name|enable $name|switch on $name")
                add(off, "turn off $name|disable $name|switch off $name")
                for (end in listOf("", " karo", " kar do")) {
                    add(on, "$name on$end|$name chalu$end")
                    add(off, "$name off$end|$name band$end")
                }
                add(on, "$name चालू करो|$name ऑन करो|$name آن کرو")
                add(off, "$name बंद करो|$name ऑफ करो|$name آف کرو|$name بند کرو")
            }
        }
        settings(Radio.WIFI, "wifi|wi-fi|wi fi|वाई-फाई|वाईफाई|وائی فائی")
        settings(Radio.BLUETOOTH, "bluetooth|ब्लूटूथ|بلوٹوتھ")
        settings(Radio.AIRPLANE, "airplane mode|flight mode|aeroplane mode|एयरप्लेन मोड|फ्लाइट मोड|فلائٹ موڈ")
    }

    private val negative = Regex("""(?<![\p{L}\p{M}])(no|not|never|don't|dont|mat|nahi|nahin|मत|नहीं|نہیں|مت)(?![\p{L}\p{M}])""")
    private val open = Regex("""(?:open|launch|start) (.+)|(.+?) (?:kholo|chalao|खोलो|चलाओ|کھولو|چلاؤ)""")
    private val sum = Regex("""(.+) (?:aur|और|اور) (.+) (?:jodo|जोड़ो|جمع کرو)""")
    private val operations = mapOf("plus" to "+", "minus" to "-", "times" to "*",
        "multiplied by" to "*", "divided by" to "/", "x" to "*")

    fun parse(raw: String): Command {
        if (raw.length > 160) return Command.Unknown
        val text = normalize(raw).trimEnd('?', '؟', '!', '।', '۔').trim()
        if (negative.containsMatchIn(text)) return Command.Cancel
        parseCall(text)?.let { return it }
        phrases[text.trimEnd('.')]?.let { return it }
        if (text in listOf("open", "launch", "start")) return Command.Open("")
        open.matchEntire(text)?.let {
            return Command.Open(it.groupValues[1].ifEmpty { it.groupValues[2] }.trimEnd('.'))
        }
        var math = text.removePrefix("what is ").removePrefix("calculate ")
        sum.matchEntire(math)?.let { math = it.groupValues[1] + "+" + it.groupValues[2] }
        for ((word, symbol) in operations) math = math.replace(" $word ", symbol)
        return if (math.isNotEmpty() && math.first() in "0123456789(-+.") Command.Calculate(math)
        else Command.Unknown
    }
}
