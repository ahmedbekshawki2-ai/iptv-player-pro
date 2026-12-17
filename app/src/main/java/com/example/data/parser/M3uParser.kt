package com.example.data.parser

import com.example.security.UrlValidator
import java.io.BufferedReader
import java.io.StringReader

data class ParsedM3uItem(
    val name: String,
    val streamUrl: String,
    val logoUrl: String = "",
    val category: String = "General",
    val country: String = "International",
    val epgChannelId: String = "",
    val kind: M3uItemKind = M3uItemKind.LIVE,
    val year: String = "",
    val seriesName: String = "",
    val seasonNumber: Int = 1,
    val episodeNumber: Int = 1
)

enum class M3uItemKind {
    LIVE,
    MOVIE,
    EPISODE
}

data class M3uParseResult(
    val epgUrl: String = "",
    val channels: List<ParsedM3uItem> = emptyList(),
    val movies: List<ParsedM3uItem> = emptyList(),
    val episodes: List<ParsedM3uItem> = emptyList()
)

/**
 * Streaming, low-memory M3U / M3U8 playlist parser supporting standard EXTINF attributes,
 * automatic EPG URL discovery, country classification, and Live/VOD/Series categorization.
 */
object M3uParser {

    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)\s*=\s*"([^"]*)"""")
    private val seriesPattern = Regex("""(?i)(.+?)[\s._-]+S(\d{1,2})[\s._-]*E(\d{1,3})""")
    private val yearPattern = Regex("""\b(19\d{2}|20\d{2})\b""")

    private val countryCodeMap = mapOf(
        "AR" to "Arabic", "ARB" to "Arabic", "ARAB" to "Arabic", "ARABIC" to "Arabic",
        "SA" to "Saudi Arabia", "KSA" to "Saudi Arabia", "SAUDI" to "Saudi Arabia",
        "AE" to "UAE", "UAE" to "UAE", "EMIRATES" to "UAE",
        "EG" to "Egypt", "EGY" to "Egypt", "EGYPT" to "Egypt",
        "QA" to "Qatar", "QAT" to "Qatar", "QATAR" to "Qatar",
        "KW" to "Kuwait", "KWT" to "Kuwait", "KUWAIT" to "Kuwait",
        "MA" to "Morocco", "MAR" to "Morocco", "MOROCCO" to "Morocco",
        "DZ" to "Algeria", "ALG" to "Algeria", "ALGERIA" to "Algeria",
        "TN" to "Tunisia", "TUN" to "Tunisia", "TUNISIA" to "Tunisia",
        "JO" to "Jordan", "JOR" to "Jordan", "JORDAN" to "Jordan",
        "LB" to "Lebanon", "LBN" to "Lebanon", "LEBANON" to "Lebanon",
        "IQ" to "Iraq", "IRQ" to "Iraq", "IRAQ" to "Iraq",
        "OM" to "Oman", "OMN" to "Oman", "BH" to "Bahrain", "YE" to "Yemen",
        "SY" to "Syria", "PS" to "Palestine", "LY" to "Libya", "SD" to "Sudan",
        "US" to "USA", "USA" to "USA", "UK" to "UK", "GB" to "UK",
        "FR" to "France", "DE" to "Germany", "ES" to "Spain", "IT" to "Italy",
        "TR" to "Turkey", "TUR" to "Turkey", "IN" to "India", "PK" to "Pakistan",
        "CA" to "Canada", "AU" to "Australia", "BR" to "Brazil", "NL" to "Netherlands",
        "BE" to "Belgium", "PT" to "Portugal", "RU" to "Russia", "JP" to "Japan",
        "KR" to "South Korea", "INT" to "International", "INTL" to "International"
    )

    private val videoExtensions = listOf(".mp4", ".mkv", ".avi", ".mov", ".wmv", ".flv", ".webm")

    fun parse(content: String): M3uParseResult =
        BufferedReader(StringReader(content)).use { parse(it) }

    fun parse(reader: BufferedReader): M3uParseResult {
        var epgUrl = ""
        val channels = mutableListOf<ParsedM3uItem>()
        val movies = mutableListOf<ParsedM3uItem>()
        val episodes = mutableListOf<ParsedM3uItem>()

        var pendingName = ""
        var pendingLogo = ""
        var pendingGroup = "General"
        var pendingCountry = ""
        var pendingEpgId = ""
        var hasPendingMeta = false

        reader.forEachLine { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEachLine

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    val attrs = parseAttributes(line)
                    val candidateEpg = attrs["url-tvg"]
                        ?: attrs["x-tvg-url"]
                        ?: attrs["tvg-url"]
                        ?: ""
                    val firstUrl = candidateEpg.split(",", " ").firstOrNull { UrlValidator.isValidHttpUrl(it) }
                    if (!firstUrl.isNullOrBlank()) {
                        epgUrl = firstUrl
                    }
                }

                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = parseAttributes(line)
                    val commaIdx = line.lastIndexOf(',')
                    val titleAfterComma = if (commaIdx >= 0 && commaIdx < line.length - 1) {
                        line.substring(commaIdx + 1).trim()
                    } else ""

                    pendingName = titleAfterComma.ifBlank { attrs["tvg-name"].orEmpty().trim() }
                    pendingLogo = attrs["tvg-logo"].orEmpty().trim()
                    pendingGroup = attrs["group-title"].orEmpty().trim().ifBlank { "General" }
                    pendingCountry = attrs["tvg-country"].orEmpty().trim()
                    pendingEpgId = attrs["tvg-id"].orEmpty().trim()
                    hasPendingMeta = true
                }

                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    val grp = line.substringAfter(":").trim()
                    if (grp.isNotBlank() && pendingGroup == "General") {
                        pendingGroup = grp
                    }
                }

                line.startsWith("#") -> {
                    // Other directive (#EXTVLCOPT, #KODIPROP, etc.)
                }

                else -> {
                    if (UrlValidator.isSafeStreamUrl(line)) {
                        val finalName = pendingName.ifBlank {
                            line.substringAfterLast('/').substringBefore('?').ifBlank { "Channel" }
                        }
                        val resolvedCountry = detectCountry(pendingCountry, pendingGroup, finalName)
                        val item = classifyItem(
                            name = finalName,
                            url = line,
                            logo = if (UrlValidator.isValidHttpUrl(pendingLogo)) pendingLogo else "",
                            group = pendingGroup,
                            country = resolvedCountry,
                            epgId = pendingEpgId
                        )
                        when (item.kind) {
                            M3uItemKind.LIVE -> channels.add(item)
                            M3uItemKind.MOVIE -> movies.add(item)
                            M3uItemKind.EPISODE -> episodes.add(item)
                        }
                    }
                    if (hasPendingMeta) {
                        pendingName = ""
                        pendingLogo = ""
                        pendingGroup = "General"
                        pendingCountry = ""
                        pendingEpgId = ""
                        hasPendingMeta = false
                    }
                }
            }
        }

        return M3uParseResult(
            epgUrl = epgUrl,
            channels = channels,
            movies = movies,
            episodes = episodes
        )
    }

    private fun parseAttributes(line: String): Map<String, String> {
        val result = HashMap<String, String>(8)
        attrRegex.findAll(line).forEach { match ->
            result[match.groupValues[1].lowercase()] = match.groupValues[2]
        }
        return result
    }

    private fun classifyItem(
        name: String,
        url: String,
        logo: String,
        group: String,
        country: String,
        epgId: String
    ): ParsedM3uItem {
        val lowerUrl = url.lowercase().substringBefore('?')
        val lowerGroup = group.lowercase()

        val seriesMatch = seriesPattern.find(name)
        val isSeriesUrl = lowerUrl.contains("/series/")
        val isSeriesGroup = lowerGroup.contains("series") || lowerGroup.contains("مسلسل") ||
            lowerGroup.contains("tv show") || lowerGroup.contains("episodes")

        if (seriesMatch != null || isSeriesUrl || (isSeriesGroup && videoExtensions.any { lowerUrl.endsWith(it) })) {
            val seriesName = seriesMatch?.groupValues?.get(1)?.trim()?.ifBlank { name } ?: name
            val season = seriesMatch?.groupValues?.get(2)?.toIntOrNull() ?: 1
            val episode = seriesMatch?.groupValues?.get(3)?.toIntOrNull() ?: 1
            return ParsedM3uItem(
                name = name,
                streamUrl = url,
                logoUrl = logo,
                category = group,
                country = country,
                epgChannelId = epgId,
                kind = M3uItemKind.EPISODE,
                year = yearPattern.find(name)?.value.orEmpty(),
                seriesName = seriesName,
                seasonNumber = season,
                episodeNumber = episode
            )
        }

        val isMovieUrl = lowerUrl.contains("/movie/") || videoExtensions.any { lowerUrl.endsWith(it) }
        val isMovieGroup = lowerGroup.contains("vod") || lowerGroup.contains("movie") ||
            lowerGroup.contains("film") || lowerGroup.contains("أفلام") || lowerGroup.contains("افلام")

        if (isMovieUrl || (isMovieGroup && !lowerUrl.endsWith(".m3u8") && !lowerUrl.endsWith(".ts"))) {
            return ParsedM3uItem(
                name = name,
                streamUrl = url,
                logoUrl = logo,
                category = group,
                country = country,
                epgChannelId = epgId,
                kind = M3uItemKind.MOVIE,
                year = yearPattern.find(name)?.value.orEmpty()
            )
        }

        return ParsedM3uItem(
            name = name,
            streamUrl = url,
            logoUrl = logo,
            category = group,
            country = country,
            epgChannelId = epgId,
            kind = M3uItemKind.LIVE
        )
    }

    fun detectCountry(explicitCountry: String, group: String, name: String): String {
        if (explicitCountry.isNotBlank()) {
            val normalized = explicitCountry.trim().uppercase()
            return countryCodeMap[normalized] ?: explicitCountry.trim()
        }
        val candidates = listOf(group, name)
        for (source in candidates) {
            val upper = source.trim().uppercase()
            val prefixToken = upper.split("|", ":", "-", "/", " ")
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                .orEmpty()
            countryCodeMap[prefixToken]?.let { return it }

            // Check Arabic country keywords
            when {
                source.contains("السعودية") || source.contains("سعودي") -> return "Saudi Arabia"
                source.contains("مصر") || source.contains("مصري") -> return "Egypt"
                source.contains("الإمارات") || source.contains("الامارات") || source.contains("دبي") -> return "UAE"
                source.contains("قطر") -> return "Qatar"
                source.contains("الكويت") -> return "Kuwait"
                source.contains("المغرب") -> return "Morocco"
                source.contains("الجزائر") -> return "Algeria"
                source.contains("تونس") -> return "Tunisia"
                source.contains("الأردن") || source.contains("الاردن") -> return "Jordan"
                source.contains("لبنان") -> return "Lebanon"
                source.contains("العراق") -> return "Iraq"
                source.contains("عربي") || source.contains("العربية") || source.contains("عربية") -> return "Arabic"
                source.contains("تركيا") || source.contains("تركي") -> return "Turkey"
            }
        }
        return "International"
    }
}
