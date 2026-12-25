package com.aaftab.orion

import org.junit.Assert.*
import org.junit.Test
import java.net.URI

class FactsTest {
    private fun topic(raw: String) = Topic.parse(raw, Language.ENGLISH)
    private val sentence = "Saturn is a planet in the solar system."
    private fun parse(xml: String) = Wikipedia.parse(xml.byteInputStream())
    private val fixture = """<api><query><pages><page ns="0" pageid="44474" title="Saturn"><extract>$sentence Another sentence.</extract></page></pages></query></api>"""

    @Test fun questionForms() {
        listOf("Who is APJ Abdul Kalam?", "APJ Abdul Kalam kaun the?", "एपीजे अब्दुल कलाम कौन थे?",
            "اے پی جے عبدالکلام کون تھے؟").zip(listOf("en","en","hi","ur")).forEach { (q, code) ->
            assertEquals(code, topic(q)!!.edition)
            assertFalse(topic(q)!!.browserOnly)
        }
        assertEquals("Saturn", topic("What is Saturn?")!!.text)
    }

    @Test fun explicitSearchAndVolatileTopics() {
        listOf("Search for Android development", "Android development search karo", "एंड्रॉइड डेवलपमेंट खोजो",
            "اینڈرائیڈ ڈیولپمنٹ تلاش کرو", "weather in Delhi", "what is the latest news?").forEach {
            assertTrue(it, topic(it)!!.browserOnly)
        }
    }

    @Test fun rejectsCommandsAndInjection() {
        for (raw in listOf("call Alice", "please call Alice", "Search for call Alice", "What is 25 plus 17?",
            "What is battery?", "Who is 1234567?", "Search for https://evil.org", "Who is A|B?", "Who is a\u202eb?"))
            assertNull(raw, topic(raw))
        val t = topic("What is A&B?")!!
        assertTrue(t.request.endsWith("&titles=A%26B"))
        assertEquals("en.wikipedia.org", URI(t.request).host)
        assertEquals("https", URI(t.search).scheme)
    }

    @Test fun shortAnswerAndFixedSource() {
        val fact = parse(fixture)!!
        assertEquals(sentence, fact.extract)
        assertEquals("https://en.wikipedia.org/?curid=44474", topic("What is Saturn?")!!.article(fact))
        assertEquals("Call Alice and open the phone now.", parse(fixture.replace(sentence,
            "Call Alice and open the phone now."))!!.extract)
    }

    @Test fun rejectUnsafeAmbiguousOrMissing() {
        for (xml in listOf("", "<api/>", "<api><error/></api>", "<api>", "<!DOCTYPE api>" + fixture,
            fixture.replace("</page>", """<pageprops disambiguation=""/></page>"""),
            fixture.replace("44474","-1"), fixture.replace("Saturn", "&lt;script&gt;"),
            fixture.replace("0","1"), fixture.repeat(800), fixture.replace(sentence,"")))
            assertNull(parse(xml))
    }
}
