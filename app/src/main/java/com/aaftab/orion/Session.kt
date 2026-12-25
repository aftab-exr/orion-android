package com.aaftab.orion

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class App(val label: String, val packageName: String, val activity: String)

sealed interface State {
    data object Idle : State
    data object Thinking : State
    data object LookingUp : State
    data class Answer(val text: String) : State
    data class Choose(val apps: List<App>) : State
    data class Handoff(val request: Command.Settings) : State
    enum class Error : State { UNKNOWN, NAME, MISSING, UNAVAILABLE, LOCKED, MATH, ZERO, CALL_TARGET, INVALID_NUMBER, NO_CONTACT, NARROW_SEARCH }
}

sealed interface WebStep : State {
    class Review(val topic: Topic) : WebStep
    data object Fetching : WebStep
    class Result(val topic: Topic, val fact: Fact?) : WebStep
}

interface Device {
    fun browse(url: String): Boolean = false
    fun search(topic: Topic): Boolean = false
    val phone: Phone? get() = null
    fun unlocked(): Boolean
    fun time(): String
    fun date(): String
    fun battery(): String?
    suspend fun apps(): List<App>
    fun launch(app: App): Boolean
    fun settings(radio: Radio): Boolean
}

private val aliases = mapOf("यूट्यूब" to "youtube", "یوٹیوب" to "youtube",
    "फ्री फायर" to "free fire", "فری فائر" to "free fire", "yt" to "youtube",
    "you tube" to "youtube", "freefire" to "free fire", "freefire max" to "free fire max")

class Session(
    private val device: Device,
    private val scope: CoroutineScope,
    private val provider: FactProvider = Wikipedia,
    private val timeoutMs: Long = 8000
) {
    private var directEnabled = false
    private val calls = device.phone?.let { Calls(device, it) }
    private val current = MutableStateFlow<State>(State.Idle)
    val state = current.asStateFlow()
    private var work: Job? = null
    private var generation = 0

    fun clear() {
        generation++
        work?.cancel()
        work = null
        current.value = State.Idle
    }

    fun submit(text: String, language: Language = Language.ENGLISH) {
        clear()
        val id = generation
        current.value = State.Thinking
        work = scope.launch {
            val result = try {
                when (val command = Parser.parse(text)) {
                    is Command.Call -> {
                        current.value = State.LookingUp
                        calls?.resolve(command) ?: State.Error.UNAVAILABLE
                    }
                    Command.Cancel -> State.Idle
                    Command.Unknown -> Topic.parse(text, language)?.let { WebStep.Review(it) }
                        ?: State.Error.UNKNOWN
                    Command.Time -> State.Answer(device.time())
                    Command.Date -> State.Answer(device.date())
                    Command.Battery -> device.battery()?.let(State::Answer) ?: State.Error.UNAVAILABLE
                    is Command.Settings -> State.Handoff(command)
                    is Command.Open -> resolve(command.name, id)
                    is Command.Calculate -> calculate(command.expression)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                State.Error.UNAVAILABLE
            }
            if (id == generation) current.value = result
        }
    }

    fun enableDirect(enabled: Boolean) {
        directEnabled = enabled
        if (!enabled && current.value === WebStep.Fetching) clear()
    }

    fun lookup(source: WebStep.Review) {
        if (current.value !== source || !directEnabled || source.topic.browserOnly) return
        if (!device.unlocked()) {
            current.value = State.Error.LOCKED
            return
        }
        val id = ++generation
        current.value = WebStep.Fetching
        work = scope.launch {
            val fact = try {
                withTimeoutOrNull(timeoutMs) { provider.lookup(source.topic) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (id == generation) current.value = WebStep.Result(source.topic, fact)
        }
    }

    fun openWeb(source: WebStep) {
        if (current.value !== source || source === WebStep.Fetching) return
        clear()
        current.value = perform {
            when (source) {
                is WebStep.Review -> device.search(source.topic)
                is WebStep.Result -> source.fact?.let { device.browse(source.topic.article(it)) }
                    ?: device.search(source.topic)
                WebStep.Fetching -> false
            }
        }
    }

    private fun calculate(expression: String): State = try {
        State.Answer(Arithmetic(expression).evaluate())
    } catch (_: ArithmeticException) {
        State.Error.ZERO
    } catch (_: IllegalArgumentException) {
        State.Error.MATH
    }

    private suspend fun resolve(name: String, id: Int): State {
        if (name.isBlank()) return State.Error.NAME
        if (!device.unlocked()) return State.Error.LOCKED
        val apps = device.apps().distinct()
        if (id != generation) return State.Idle
        val query = aliases[name] ?: name
        val exact = apps.filter { normalize(it.label) == query }
        if (exact.size == 1) return perform { device.launch(exact.single()) }
        if (exact.isEmpty() && query == "free fire") {
            val max = apps.singleOrNull { normalize(it.label) == "free fire max" }
            if (max != null) return perform { device.launch(max) }
        }
        val choices = exact.ifEmpty {
            apps.filter { query.length >= 3 && normalize(it.label).contains(query) }
        }
        return if (choices.isEmpty()) State.Error.MISSING else State.Choose(choices)
    }

    fun chooseNumber(source: CallStep.Choose, match: Destination) {
        if (current.value !== source || match !in source.matches) return
        current.value = calls?.review(match, source.route) ?: State.Error.UNAVAILABLE
    }

    fun call(source: CallStep.Review, direct: Boolean) {
        if (current.value !== source) return
        // Consume the current action before handing off to Android.
        current.value = State.Idle
        current.value = calls?.proceed(source, direct) ?: State.Error.UNAVAILABLE
    }

    private fun perform(action: () -> Boolean): State = when {
        !device.unlocked() -> State.Error.LOCKED
        action() -> State.Idle
        else -> State.Error.UNAVAILABLE
    }

    fun select(source: State, app: App? = null) {
        if (source !== current.value) return
        current.value = when {
            source is State.Choose && app != null && app in source.apps -> perform { device.launch(app) }
            source is State.Handoff -> perform { device.settings(source.request.radio) }
            else -> return
        }
    }
}
