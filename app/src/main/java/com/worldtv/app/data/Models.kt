package com.worldtv.app.data

import java.text.Normalizer
import java.util.Locale

/** One playable stream URL for a channel. */
data class StreamSource(
    val url: String,
    val quality: String?,
    val referrer: String?,
    val userAgent: String?,
)

data class Channel(
    val id: String,
    val name: String,
    val countryCode: String,
    val categories: List<String>,
    val logoUrl: String?,
    val isNsfw: Boolean,
    val website: String?,
    /** Playable sources ordered best-first (highest quality first, duplicates removed). */
    val streams: List<StreamSource>,
) {
    val bestQuality: String? get() = streams.firstOrNull()?.quality
}

data class CountryInfo(
    val code: String,
    val name: String,
    val flag: String,
    val channelCount: Int,
)

data class CategoryInfo(
    val id: String,
    val name: String,
    val count: Int,
)

data class Catalog(
    val channels: List<Channel>,
    val byId: Map<String, Channel>,
    val countries: List<CountryInfo>,
    val categories: List<CategoryInfo>,
    /** Per-channel lowercase, accent-free haystack: name + alt names + country + categories. */
    val searchText: Map<String, String>,
    /** Per-channel normalized (lowercase, accent-free) name, precomputed for sorting and ranking. */
    val normalizedNames: Map<String, String> = emptyMap(),
) {
    val countryByCode: Map<String, CountryInfo> = countries.associateBy { it.code }
    val categoryById: Map<String, CategoryInfo> = categories.associateBy { it.id }

    fun allChannels(includeNsfw: Boolean): List<Channel> =
        if (includeNsfw) channels else channels.filter { !it.isNsfw }

    fun channelsForCountry(code: String, includeNsfw: Boolean): List<Channel> =
        channels.filter { it.countryCode == code && (includeNsfw || !it.isNsfw) }

    fun channelsForCategory(categoryId: String, includeNsfw: Boolean): List<Channel> =
        channels.filter { categoryId in it.categories && (includeNsfw || !it.isNsfw) }

    fun filterNsfw(list: List<Channel>, includeNsfw: Boolean): List<Channel> =
        if (includeNsfw) list else list.filter { !it.isNsfw }

    /** Countries with counts recomputed for the current NSFW filter; empty ones drop out. */
    fun visibleCountries(includeNsfw: Boolean): List<CountryInfo> {
        if (includeNsfw) return countries
        val counts = HashMap<String, Int>()
        for (c in channels) {
            if (!c.isNsfw && c.countryCode.isNotEmpty()) {
                counts[c.countryCode] = (counts[c.countryCode] ?: 0) + 1
            }
        }
        return countries
            .mapNotNull { ci -> counts[ci.code]?.let { ci.copy(channelCount = it) } }
            .sortedWith(compareByDescending<CountryInfo> { it.channelCount }.thenBy { it.name })
    }

    /** Categories with counts recomputed for the current NSFW filter; empty ones drop out. */
    fun visibleCategories(includeNsfw: Boolean): List<CategoryInfo> {
        if (includeNsfw) return categories
        val counts = HashMap<String, Int>()
        for (c in channels) {
            if (c.isNsfw) continue
            for (cat in c.categories) counts[cat] = (counts[cat] ?: 0) + 1
        }
        return categories
            .mapNotNull { ci -> counts[ci.id]?.let { ci.copy(count = it) } }
            .sortedWith(compareByDescending<CategoryInfo> { it.count }.thenBy { it.name })
    }

    /** Resolves ids in order, dropping unknown / hidden channels. */
    fun resolve(ids: List<String>, includeNsfw: Boolean): List<Channel> =
        ids.mapNotNull { byId[it] }.filter { includeNsfw || !it.isNsfw }

    fun search(query: String, includeNsfw: Boolean, limit: Int = 400): List<Channel> {
        val tokens = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        val joined = tokens.joinToString(" ")
        val scored = ArrayList<Pair<Int, Channel>>()
        for (c in channels) {
            if (!includeNsfw && c.isNsfw) continue
            val hay = searchText[c.id] ?: normalize(c.name)
            if (!tokens.all { it in hay }) continue
            val n = normalizedNames[c.id] ?: normalize(c.name)
            val score = when {
                n == joined -> 0
                n.startsWith(joined) -> 1
                n.contains(joined) -> 2
                else -> 3
            }
            scored.add(score to c)
        }
        return scored
            .sortedWith(compareBy({ it.first }, { normalizedNames[it.second.id] ?: normalize(it.second.name) }))
            .take(limit)
            .map { it.second }
    }

    /** Hand-picked, widely available public broadcasters first; filled up with popular news channels. */
    fun featured(includeNsfw: Boolean, max: Int = 8): List<Channel> {
        val picked = ArrayList<Channel>()
        for ((name, country) in FEATURED) {
            val exact = channels.firstOrNull {
                (includeNsfw || !it.isNsfw) && it.logoUrl != null &&
                    it.name.equals(name, ignoreCase = true) && (country == null || it.countryCode == country)
            }
            val match = exact ?: channels.firstOrNull {
                (includeNsfw || !it.isNsfw) && it.logoUrl != null && it.streams.size >= 1 &&
                    it.name.startsWith(name, ignoreCase = true) && (country == null || it.countryCode == country)
            }
            if (match != null && picked.none { it.id == match.id }) picked.add(match)
            if (picked.size >= max) return picked
        }
        for (c in channels) {
            if (picked.size >= max) break
            if (c.logoUrl != null && (includeNsfw || !c.isNsfw) && "news" in c.categories &&
                c.name.length <= 22 && picked.none { it.id == c.id }
            ) {
                picked.add(c)
            }
        }
        return picked
    }

    fun countryName(code: String): String = countryByCode[code]?.name ?: code
    fun countryFlag(code: String): String = countryByCode[code]?.flag ?: "🏳️"
    fun categoryName(id: String): String = categoryById[id]?.name ?: id.replaceFirstChar { it.uppercase() }
    fun totalStreams(): Int = channels.sumOf { it.streams.size }

    companion object {
        private val FEATURED = listOf(
            "Euronews English" to null,
            "TRT World" to null,
            "CNA" to "SG",
            "Arirang TV" to "KR",
            "CGTN" to "CN",
            "Africanews English" to null,
            "Sky News" to "UK",
            "Red Bull TV" to null,
            "India Today" to null,
            "Geo News" to "PK",
            "WION" to null,
            "ABC News" to "US",
            "Bloomberg Originals" to null,
            "ChileVision" to null,
            "Bloomberg Quicktake" to null,
            "CNN" to "US",
            "France 24 English" to null,
            "Al Jazeera English" to null,
            "DW English" to null,
        )
    }
}

private val DIACRITICS = Regex("\\p{M}+")
private val NON_ALNUM = Regex("[^\\p{L}\\p{N}]+")

internal fun normalize(s: String): String {
    val decomposed = Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD)
    return decomposed
        .replace(DIACRITICS, "")
        .replace(NON_ALNUM, " ")
        .trim()
}

// ---- Raw records as served by https://iptv-org.github.io/api/ ----

data class RawChannel(
    val id: String,
    val name: String,
    val altNames: List<String>,
    val country: String?,
    val categories: List<String>,
    val isNsfw: Boolean,
    val closed: String?,
    val website: String?,
)

data class RawStream(
    val channel: String?,
    val feed: String?,
    val title: String?,
    val url: String?,
    val quality: String?,
    val referrer: String?,
    val userAgent: String?,
)

data class RawCountry(
    val name: String,
    val code: String,
    val flag: String,
)

data class RawCategory(
    val id: String,
    val name: String,
)

data class RawLogo(
    val channel: String,
    val feed: String?,
    val inUse: Boolean,
    val format: String?,
    val width: Int,
    val height: Int,
    val url: String?,
)
