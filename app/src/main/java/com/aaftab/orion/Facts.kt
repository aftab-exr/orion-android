package com.aaftab.orion

import java.net.URLEncoder

class Topic private constructor(val text: String, val edition: String, val browserOnly: Boolean) {
    private val host = "https://$edition.wikipedia.org"
    private val encoded get() = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    val request get() = "$host/w/api.php?action=query&format=xml&prop=extracts%7Cpageprops" +
        "&ppprop=disambiguation&exintro=1&explaintext=1&exchars=500&redirects=1&titles=$encoded"
    val search get() = "https://$edition.wikipedia.org/wiki/Special:Search?search=$encoded"
    fun article(fact: Fact): String {
        require(fact.pageId > 0)
        return "$host/?curid=${fact.pageId}"
    }

    companion object {
        private val question = Regex("""(?:who is|who was|what is|what was|tell me about) (.+)|(.+) (?:kaun (?:hai|the|tha)|kya hai|कौन (?:थे|हैं|है)|क्या है|کون (?:تھے|ہے|ہیں)|کیا ہے)""", RegexOption.IGNORE_CASE)
        private val search = Regex("""search(?: for)? (.+)|(.+) (?:search karo|खोजो|تلاش کرو)""", RegexOption.IGNORE_CASE)
        private val changing = Regex("""\b(weather|forecast|news|today|now|current|latest|near me|price|traffic|temperature|mausam|aaj|मौसम|आज|موسم|آج)\b""")
        private val unsafe = Regex("""\b(call|dial|contacts?|phone|battery|open|launch|कॉल|کال|खोलो|کھولو)\b|(?:\d[ .-]*){6}""")

        // Only called for otherwise unknown commands. Never recycle a failed local action.
        fun parse(raw: String, language: Language): Topic? {
            if (raw.length !in 1..160) return null
            val text = raw.trim().trimEnd('?', '؟', '।', '۔').trim()
            val explicit = search.matchEntire(text)
            val match = explicit ?: question.matchEntire(text)
            val term = if (match != null) match.groupValues.drop(1).first { it.isNotEmpty() }.trim()
                else if (changing.containsMatchIn(normalize(text))) text else return null
            if (!Regex("""[\p{L}\p{M}\p{N} .,'’()&-]{2,120}""").matches(term) ||
                term.none { it.isLetter() } || unsafe.containsMatchIn(normalize(term)) ||
                Parser.parse(term) != Command.Unknown) return null
            val edition = when {
                term.any { it in '\u0900'..'\u097f' } -> "hi"
                term.any { it in '\u0600'..'\u06ff' } -> "ur"
                language == Language.HINDI -> "hi"
                language == Language.URDU -> "ur"
                else -> "en"
            }
            return Topic(term, edition, explicit != null || changing.containsMatchIn(normalize(term)))
        }
    }
}

data class Fact(val pageId: Long, val title: String, val extract: String)

fun interface FactProvider {
    suspend fun lookup(topic: Topic): Fact?
}
