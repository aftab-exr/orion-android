package com.aaftab.orion

import java.io.InputStream
import java.io.StringReader
import java.net.URL
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import javax.xml.parsers.SAXParserFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

object Wikipedia : FactProvider {
    private const val LIMIT = 65536
    private val worker = Dispatchers.IO.limitedParallelism(1)

    override suspend fun lookup(topic: Topic): Fact? = suspendCancellableCoroutine { task ->
        val active = AtomicReference<HttpsURLConnection>()
        task.invokeOnCancellation {
            active.get()?.let { request ->
                Dispatchers.IO.dispatch(EmptyCoroutineContext) { request.disconnect() }
            }
        }
        worker.dispatch(EmptyCoroutineContext) {
            if (!task.isActive || topic.browserOnly) {
                task.resume(null)
                return@dispatch
            }
            val result = try {
                val request = URL(topic.request).openConnection() as HttpsURLConnection
                active.set(request)
                try {
                    request.instanceFollowRedirects = false
                    request.useCaches = false
                    request.connectTimeout = 3500
                    request.readTimeout = 4000
                    request.setRequestProperty("User-Agent", "Orion/0.1.2 (Android; com.aaftab.orion; interactive lookup)")
                    request.setRequestProperty("Accept", "application/xml, text/xml")
                    if (!task.isActive || request.responseCode != 200 ||
                        request.contentLengthLong > LIMIT ||
                        request.contentType?.substringBefore(';') !in setOf("text/xml", "application/xml")) null
                    else request.inputStream.use { parse(it) }
                } finally {
                    active.set(null)
                    request.disconnect()
                }
            } catch (_: Exception) {
                null
            }
            task.resume(result)
        }
    }

    internal fun parse(input: InputStream): Fact? {
        val buffer = ByteArray(LIMIT + 1)
        var size = 0
        while (size < buffer.size) {
            val count = input.read(buffer, size, buffer.size - size)
            if (count < 0) break
            if (count == 0) return null
            size += count
        }
        if (size !in 1..LIMIT) return null
        val xml = buffer.decodeToString(0, size)
        if ('\uFFFD' in xml) return null
        // Parse a decoded character stream, never a URL or an XML-selected encoding.
        if ("<!" in xml) return null
        var id: Long? = null
        var title = ""
        val text = StringBuilder()
        var reading = false
        val path = mutableListOf<String>()
        val handler = object : DefaultHandler() {
            override fun resolveEntity(publicId: String?, systemId: String?) = error("External entity")
            override fun startElement(uri: String, local: String, name: String, attrs: Attributes) {
                require(path.size < 12 && !reading && name !in setOf("error", "warnings", "continue"))
                path.add(name)
                when (name) {
                    "page" -> {
                        require(path == listOf("api", "query", "pages", "page") && id == null)
                        require(attrs.getValue("ns") == "0" && attrs.getValue("missing") == null)
                        id = attrs.getValue("pageid").toLong().also { require(it > 0) }
                        title = attrs.getValue("title")
                    }
                    "pageprops" -> require(attrs.getValue("disambiguation") == null)
                    "extract" -> {
                        require(path == listOf("api", "query", "pages", "page", "extract") && text.isEmpty())
                        reading = true
                    }
                }
            }
            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (reading) text.append(ch, start, length)
            }
            override fun endElement(uri: String, local: String, name: String) {
                reading = false
                path.removeAt(path.lastIndex)
            }
        }
        return try {
            SAXParserFactory.newInstance().newSAXParser().parse(InputSource(StringReader(xml)), handler)
            val extract = text.toString().replace(Regex("\\s+"), " ").trim()
            if (title.isBlank() || title.length > 200 || extract.length !in 25..1200 ||
                Regex("""[\p{Cc}\p{Cf}<>]""").containsMatchIn(title + extract)) return null
            val end = Regex("""[.!?।۔](?: |$)""").findAll(extract).map { it.range.first + 1 }
                .firstOrNull { it in 25..360 } ?: return null
            Fact(id ?: return null, title, extract.take(end))
        } catch (_: Exception) {
            null
        }
    }
}
