package com.example.data.parser

import com.example.data.local.EpgProgramEntity
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

/**
 * Memory-efficient streaming XMLTV EPG parser supporting both raw XML and GZIP-compressed (.xml.gz) feeds.
 */
object XmltvParser {

    private val dateWithOffset = ThreadLocal.withInitial {
        SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
    }
    private val dateUtc = ThreadLocal.withInitial {
        SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    fun parse(
        rawStream: InputStream,
        subscriptionId: Long,
        timeOffsetMinutes: Int = 0,
        nowMillis: Long = System.currentTimeMillis()
    ): List<EpgProgramEntity> {
        val buffered = BufferedInputStream(rawStream, 32 * 1024)
        buffered.mark(4)
        val b0 = buffered.read()
        val b1 = buffered.read()
        buffered.reset()

        val actualStream: InputStream = if (b0 == 0x1f && b1 == 0x8b) {
            GZIPInputStream(buffered)
        } else {
            buffered
        }

        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        parser.setInput(actualStream, "UTF-8")

        val minEndMillis = nowMillis - 6L * 3600_000L
        val maxStartMillis = nowMillis + 72L * 3600_000L
        val offsetMillis = timeOffsetMinutes * 60_000L

        val programs = mutableListOf<EpgProgramEntity>()
        var inProgramme = false
        var currentChannelId = ""
        var currentStart = 0L
        var currentStop = 0L
        var currentTitle = ""
        var currentDesc = ""
        var currentCategory = ""
        var currentTag = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name?.lowercase(Locale.US).orEmpty()
                    currentTag = tag
                    if (tag == "programme") {
                        inProgramme = true
                        currentChannelId = parser.getAttributeValue(null, "channel").orEmpty().trim()
                        val rawStart = parser.getAttributeValue(null, "start").orEmpty()
                        val rawStop = parser.getAttributeValue(null, "stop").orEmpty()
                        currentStart = parseXmltvTimestamp(rawStart) + offsetMillis
                        currentStop = parseXmltvTimestamp(rawStop) + offsetMillis
                        currentTitle = ""
                        currentDesc = ""
                        currentCategory = ""
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inProgramme) {
                        val text = parser.text.orEmpty().trim()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                "title" -> if (currentTitle.isEmpty()) currentTitle = text
                                "desc" -> if (currentDesc.isEmpty()) currentDesc = text
                                "category" -> if (currentCategory.isEmpty()) currentCategory = text
                            }
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val tag = parser.name?.lowercase(Locale.US).orEmpty()
                    if (tag == "programme" && inProgramme) {
                        if (currentChannelId.isNotEmpty() &&
                            currentTitle.isNotEmpty() &&
                            currentStart > 0L &&
                            currentStop > currentStart &&
                            currentStop >= minEndMillis &&
                            currentStart <= maxStartMillis
                        ) {
                            programs.add(
                                EpgProgramEntity(
                                    subscriptionId = subscriptionId,
                                    channelEpgId = currentChannelId,
                                    title = currentTitle,
                                    description = currentDesc,
                                    startTimeMillis = currentStart,
                                    endTimeMillis = currentStop,
                                    category = currentCategory
                                )
                            )
                        }
                        inProgramme = false
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }

        return programs
    }

    fun parseXmltvTimestamp(raw: String): Long {
        val cleaned = raw.trim()
        if (cleaned.length < 14) return 0L
        return try {
            val base = cleaned.substring(0, 14)
            val rest = cleaned.substring(14).trim()
            if (rest.startsWith("+") || rest.startsWith("-")) {
                val tz = rest.replace(":", "").take(5)
                dateWithOffset.get()?.parse("$base $tz")?.time ?: 0L
            } else {
                dateUtc.get()?.parse(base)?.time ?: 0L
            }
        } catch (_: Exception) {
            0L
        }
    }
}
