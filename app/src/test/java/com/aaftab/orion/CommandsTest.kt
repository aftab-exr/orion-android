package com.aaftab.orion

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

class CommandsTest {
    @Test fun localQuestions() {
        mapOf(
            Command.Time to "What time is it?|Kitne baje hain?|कितने बजे हैं?|کتنے بجے ہیں؟",
            Command.Date to "What is today’s date?|Aaj ki date kya hai?|आज की तारीख क्या है?|آج کی تاریخ کیا ہے؟",
            Command.Battery to "Battery percentage|Battery kitni hai?|बैटरी कितनी है?|بیٹری کتنی ہے؟",
            Command.Cancel to "Stop|cancel|Ruko|band karo|रुको|रद्द करो|رکو|منسوخ کرو"
        ).forEach { (command, examples) ->
            examples.split('|').forEach { assertEquals(it, command, Parser.parse(it)) }
        }
    }

    @Test fun settings() {
        fun check(radio: Radio, enabled: Boolean, examples: String) {
            examples.split('|').forEach {
                assertEquals(it, Command.Settings(radio, enabled), Parser.parse(it))
            }
        }
        check(Radio.WIFI, true, "Turn on Wi-Fi|WiFi chalu karo|वाई-फाई चालू करो|وائی فائی آن کرو")
        check(Radio.WIFI, false, "Turn off Wi-Fi|WiFi band karo|वाई-फाई बंद करो|وائی فائی بند کرو")
        check(Radio.BLUETOOTH, true, "Enable Bluetooth|Bluetooth on kar do|ब्लूटूथ चालू करो|بلوٹوتھ آن کرو")
        check(Radio.BLUETOOTH, false, "Disable Bluetooth|Bluetooth band karo|ब्लूटूथ बंद करो|بلوٹوتھ بند کرو")
        check(Radio.AIRPLANE, true, "Turn on airplane mode|Flight mode chalu karo|एयरप्लेन मोड चालू करो|فلائٹ موڈ آن کرو")
        check(Radio.AIRPLANE, false, "Turn off airplane mode|Flight mode band karo|एयरप्लेन मोड बंद करो|فلائٹ موڈ بند کرو")
    }

    @Test fun mixedLabels() {
        for (text in listOf(" OPEN  Free Fire ", "Free Fire खोलो", "Free Fire چلاؤ", "Free Fire chalao")) {
            assertEquals(Command.Open("free fire"), Parser.parse(text))
        }
        assertEquals(Command.Open("یوٹیوب"), Parser.parse("یوٹیوب کھولو"))
        assertEquals(Command.Open("यूट्यूब"), Parser.parse("यूट्यूब खोलो"))
    }

    @Test fun negationBeforeDispatch() {
        listOf("don't open Maps", "Maps mat kholo", "Maps मत खोलो", "Maps مت کھولو",
            "Open Maps nahi", "Do not turn on WiFi").forEach { assertEquals(Command.Cancel, Parser.parse(it)) }
        assertEquals(Command.Unknown, Parser.parse("please call someone"))
        assertEquals(Command.Unknown, Parser.parse("open " + "a".repeat(160)))
    }

    @Test fun arithmetic() {
        for (text in listOf("What is 25 plus 17?", "25 aur 17 jodo", "२५ और १७ जोड़ो",
            "۲۵ اور ۱۷ جمع کرو", "6 × (9 − 2)", "50 - 2 * 4", "84 divided by 2")) {
            val math = Parser.parse(text) as Command.Calculate
            assertEquals(text, "42", Arithmetic(math.expression).evaluate())
        }
        assertEquals("0.3", Arithmetic("0.1 + 0.2").evaluate())
        assertEquals("-10", Arithmetic("(-5)*2").evaluate())
    }

    @Test fun invalidMath() {
        for (text in listOf("0/0", "1/0", "1 2", "(3", "4)", "1e9", "9".repeat(97), "2+run()", ".")) {
            assertTrue(text, runCatching { Arithmetic(text).evaluate() }.isFailure)
        }
    }
}

class SessionTest {
    private val maps = App("Maps", "one", "Main")
    private val other = maps.copy(packageName = "two")
    private var visible = listOf(maps)
    private var locked = false
    private var success = true
    private var delayed = false
    private lateinit var pending: Continuation<List<App>>
    private val actions = mutableListOf<Any>()
    private val session = Session(object : Device {
        override fun unlocked() = !locked
        override fun time() = "12:00"
        override fun date() = "Monday"
        override fun battery(): String? = null
        override suspend fun apps() = if (delayed) suspendCoroutine { pending = it } else visible
        override fun launch(app: App) = actions.add(app) && success
        override fun settings(radio: Radio) = actions.add(radio) && success
    }, CoroutineScope(Dispatchers.Unconfined))
    private fun runCommand(text: String): State {
        session.submit(text)
        return session.state.value
    }

    @Test fun answers() {
        assertEquals(State.Answer("12:00"), runCommand("time"))
        assertEquals(State.Answer("Monday"), runCommand("date"))
        assertEquals(State.Error.UNAVAILABLE, runCommand("battery"))
        assertEquals(State.Error.ZERO, runCommand("5/0"))
        assertEquals(State.Error.MATH, runCommand("1 +"))
        assertEquals(State.Answer("42"), runCommand("25+17"))
        assertTrue(actions.isEmpty())
    }

    @Test fun exactOnly() {
        assertEquals(State.Error.NAME, runCommand("open"))
        assertEquals(State.Error.MISSING, runCommand("open Camera"))
        assertTrue(runCommand("open map") is State.Choose)
        assertEquals(State.Idle, runCommand("do not open Maps"))
        assertTrue(actions.isEmpty())
        assertEquals(State.Idle, runCommand("open Maps"))
        assertEquals(listOf(maps), actions)
    }

    @Test fun ambiguousOrForgedChoice() {
        visible = listOf(maps, other)
        val state = runCommand("Maps kholo") as State.Choose
        session.select(state, maps.copy(activity = "Other"))
        assertTrue(actions.isEmpty())
        session.select(state, other)
        session.select(state, other)
        assertEquals(listOf(other), actions)
    }

    @Test fun knownAliasLaunches() {
        visible = listOf(maps.copy(label = "YouTube"))
        assertEquals(State.Idle, runCommand("यूट्यूब खोलो"))
        assertEquals(State.Idle, runCommand("open you tube"))
        assertEquals(2, actions.size)
    }

    @Test fun freeFirePrefersExactThenMax() {
        val game = App("Free Fire", "game", "Main")
        val max = App("Free Fire MAX", "max", "Main")
        visible = listOf(max, game.copy(label = "Free Fire Guide"))
        assertEquals(State.Idle, runCommand("open free fire"))
        visible = visible + game
        assertEquals(State.Idle, runCommand("open free fire"))
        assertEquals(listOf(max, game), actions)
    }

    @Test fun shortFragmentsAndAmbiguityDoNotLaunch() {
        visible = listOf(maps.copy(label = "Google Drive"), other.copy(label = "Google Photos"))
        assertTrue(runCommand("Open Google") is State.Choose)
        assertTrue(actions.isEmpty())
        visible = listOf(maps.copy(label = "Free Fire Guide"))
        assertTrue(runCommand("Open Free Fire") is State.Choose)
        assertTrue(actions.isEmpty())
    }

    @Test fun cancelledAndLocked() {
        val old = runCommand("WiFi on")
        runCommand("cancel")
        session.select(old)
        val request = runCommand("WiFi off")
        locked = true
        session.select(request)
        assertEquals(State.Error.LOCKED, session.state.value)
        assertEquals(State.Error.LOCKED, runCommand("open maps"))
        assertTrue(actions.isEmpty())
    }

    @Test fun lateResultDoesNotLaunch() {
        delayed = true
        assertEquals(State.Thinking, runCommand("open maps"))
        runCommand("date")
        pending.resume(visible)
        assertEquals(State.Answer("Monday"), session.state.value)
        assertTrue(actions.isEmpty())
    }

    @Test fun failedHandoff() {
        success = false
        val request = runCommand("turn off Wi-Fi")
        assertTrue(actions.isEmpty())
        session.select(request)
        assertEquals(State.Error.UNAVAILABLE, session.state.value)
        assertEquals(listOf(Radio.WIFI), actions)
    }
}
