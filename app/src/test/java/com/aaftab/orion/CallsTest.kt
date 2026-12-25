package com.aaftab.orion

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

class CallsTest {
    private val number = "+12025550142"
    private val first = Destination("Ahmed", number)
    private val second = Destination("Ahmed", "+12025550143")
    private var contacts = false
    private var direct = false
    private var safe = true
    private var unlocked = true
    private var supported = true
    private var delay = false
    private var queries = 0
    private var entries = listOf(first)
    private lateinit var pending: Continuation<List<Destination>>
    private val dialed = mutableListOf<String>()
    private val called = mutableListOf<String>()
    private val session = Session(object : Device {
        override val phone = object : Phone {
            override fun contactsAllowed() = contacts
            override fun callsAllowed() = direct
            override fun nonEmergency(number: String) = safe
            override suspend fun lookup(name: String): List<Destination> {
                queries++
                return if (delay) suspendCoroutine { pending = it } else entries
            }
            override fun openDialer(number: String) = dialed.add(number) && supported
            override fun directCall(number: String) = called.add(number) && supported
        }
        override fun unlocked() = unlocked
        override fun time() = error("Unexpected")
        override fun date() = error("Unexpected")
        override fun battery() = error("Unexpected")
        override suspend fun apps() = error("Unexpected")
        override fun launch(app: App) = error("Unexpected")
        override fun settings(radio: Radio) = error("Unexpected")
    }, CoroutineScope(Dispatchers.Unconfined))
    private val state get() = session.state.value
    private fun submit(text: String): State {
        session.submit(text)
        return state
    }

    @Test fun multilingualRoutes() {
        for (text in listOf("Call Ahmed on speaker", "Ahmed ko speaker pe call karo",
            "अहमद को स्पीकर पर कॉल करो", "احمد کو اسپیکر پر کال کرو")) {
            assertEquals(text, Route.SPEAKER, (Parser.parse(text) as Command.Call).route)
        }
        for (text in listOf("Call Mom on earpiece", "Mummy ko phone ke earpiece par call karo",
            "मम्मी को ईयरपीस पर कॉल करो", "امی کو ایئر پیس پر کال کرو")) {
            assertEquals(text, Route.EARPIECE, (Parser.parse(text) as Command.Call).route)
        }
        assertEquals(Command.Call("ahmed", Route.SPEAKER), Parser.parse("Ahmed ko speaker pe call karo"))
        assertEquals(Command.Call("امی", Route.EARPIECE), Parser.parse("امی کو ایئر پیس پر کال کرو"))
    }

    @Test fun numbersAcrossScripts() {
        listOf("Call +1 (202) 555-0142", "$number par call lagao",
            "+१२०२५५५०१४२ पर कॉल लगाओ", "+۱۲۰۲۵۵۵۰۱۴۲ پر کال لگاؤ").forEach {
            assertEquals(number, (submit(it) as CallStep.Review).destination.number)
        }
        assertEquals(0, queries)
        assertTrue(dialed.isEmpty() && called.isEmpty())
    }

    @Test fun rejectUnsafeStrings() {
        for (bad in listOf("*123#", "#31#123", "123,4", "123;5", "+1+2", "12x9", "123 ext 4",
            "1234567890123456", "tel:123", "12%23", "12-34#", "2".repeat(50)+"z")) {
            assertEquals(bad, State.Error.INVALID_NUMBER, submit("call $bad"))
        }
        assertEquals(State.Error.CALL_TARGET, submit("call"))
        assertEquals(0, queries)
    }

    @Test fun negation() {
        listOf("Don't call Ahmed", "Ahmed ko call mat karo", "कॉल मत करो", "کال مت کرو").forEach {
            assertEquals(State.Idle, submit(it))
        }
        assertEquals(0, queries)
    }

    @Test fun contactConsentAndNoMatch() {
        assertEquals(CallStep.ContactsAccess, submit("call Ahmed"))
        assertEquals(0, queries)
        contacts = true
        entries = listOf(first.copy(number = "*21#"))
        assertEquals(State.Error.NO_CONTACT, submit("call Ahmed"))
        assertEquals(1, queries)
    }

    @Test fun multipleNumbersAndForgedChoice() {
        contacts = true
        entries = listOf(first, first, second)
        val choice = submit("call Ahmed on speaker") as CallStep.Choose
        assertEquals(2, choice.matches.size)
        session.chooseNumber(choice, Destination("Other", "123"))
        assertSame(choice, state)
        session.chooseNumber(choice, second)
        val result = state as CallStep.Review
        assertEquals(second, result.destination)
        assertEquals(Route.SPEAKER, result.route)
        session.call(result, false)
        session.call(result, false)
        assertEquals(listOf(second.number), dialed)
        assertTrue(called.isEmpty())
    }

    @Test fun narrowLargeResultsAndRecheckContactConsent() {
        contacts = true
        entries = List(31) { first }
        assertEquals(State.Error.NARROW_SEARCH, submit("call Ahmed"))
        entries = listOf(first)
        val review = submit("call Ahmed") as CallStep.Review
        contacts = false
        session.call(review, false)
        assertEquals(CallStep.ContactsAccess, state)
        assertTrue(dialed.isEmpty())
    }

    @Test fun staleLookupCannotRestoreContact() {
        contacts = true
        delay = true
        assertEquals(State.LookingUp, submit("call Ahmed"))
        session.clear()
        pending.resume(entries)
        assertEquals(State.Idle, state)
    }

    @Test fun emergencyAndUnknownNeverDirect() {
        direct = true
        for (target in listOf("112", "911", number)) {
            safe = target != number
            val result = submit("call $target") as CallStep.Review
            assertFalse(result.directAvailable)
            session.call(result, true)
            assertTrue(called.isEmpty())
            session.call(state as CallStep.Review, false)
            assertEquals(target, dialed.last())
        }
    }

    @Test fun confirmOnceAndConsume() {
        direct = true
        val review = submit("call $number") as CallStep.Review
        session.call(review, true)
        session.call(review, true)
        assertTrue(called.isEmpty())
        val confirm = state as CallStep.Review
        assertTrue(confirm.confirming)
        session.call(confirm, true)
        session.call(confirm, true)
        assertEquals(listOf(number), called)
    }

    @Test fun recheckBeforeCalling() {
        direct = true
        for (change in listOf("lock", "cancel", "revoke", "emergency")) {
            session.call(submit("call $number") as CallStep.Review, true)
            val confirm = state as CallStep.Review
            when (change) {
                "lock" -> unlocked = false
                "cancel" -> session.clear()
                "revoke" -> direct = false
                "emergency" -> safe = false
            }
            session.call(confirm, true)
            assertTrue(called.isEmpty())
            direct = true
            unlocked = true
        }
    }

    @Test fun lockedAndMissingDialer() {
        unlocked = false
        assertEquals(State.Error.LOCKED, submit("call Ahmed"))
        unlocked = true
        supported = false
        session.call(submit("call $number") as CallStep.Review, false)
        assertEquals(State.Error.UNAVAILABLE, state)
    }

    @Test fun deniedOrFailedDirectLeavesManualFallback() {
        session.call(submit("call $number") as CallStep.Review, true)
        assertTrue((state as CallStep.Review).fallback)
        assertTrue(called.isEmpty())
        direct = true
        supported = false
        session.call(submit("call $number") as CallStep.Review, true)
        session.call(state as CallStep.Review, true)
        assertTrue((state as CallStep.Review).fallback)
        assertTrue(dialed.isEmpty())
    }
}
