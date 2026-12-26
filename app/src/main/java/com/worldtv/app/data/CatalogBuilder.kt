package com.worldtv.app.data

import java.util.Locale
import kotlin.math.abs

/**
 * Joins the raw iptv-org tables (channels, streams, countries, categories, logos)
 * into the compact [Catalog] the app works with. Pure Kotlin so it is unit-testable.
 */
object CatalogBuilder {

    private val LOGO_FORMAT_RANK = mapOf("PNG" to 0, "WEBP" to 1, "JPG" to 2, "JPEG" to 2)

    fun build(
        rawChannels: List<RawChannel>,
        rawStreams: List<RawStream>,
        rawCountries: List<RawCountry>,
        rawCategories: List<RawCategory>,
        rawLogos: List<RawLogo>,
        extras: List<ExtraChannels.ExtraChannel> = emptyList(),
    ): Catalog {
        val countriesByCode = rawCountries.associateBy { it.code.uppercase(Locale.ROOT) }
        val categoryNames = rawCategories.associate { it.id to it.name }
        val logosByChannel = pickLogos(rawLogos)

        val streamsByChannel = HashMap<String, MutableList<RawStream>>()
        val unmappedStreams = ArrayList<RawStream>()
        for (s in rawStreams) {
            val url = s.url?.trim().orEmpty()
            if (!isHttpUrl(url)) continue
            val channelId = s.channel?.takeIf { it.isNotBlank() }
            if (channelId != null) {
                streamsByChannel.getOrPut(channelId) { ArrayList() }.add(s)
            } else {
                unmappedStreams.add(s)
            }
        }

        // Merge extra channels/streams
        val processedChannels = rawChannels.toMutableList()
        val channelIds = rawChannels.map { it.id }.toSet()
        for (extra in extras) {
            val extraRawStreams = extra.streams.map {
                RawStream(
                    channel = extra.id,
                    feed = null,
                    title = null,
                    url = it.url,
                    quality = it.quality,
                    referrer = it.referrer,
                    userAgent = it.userAgent,
                )
            }
            streamsByChannel.getOrPut(extra.id) { ArrayList() }.addAll(extraRawStreams)

            if (extra.id !in channelIds) {
                processedChannels.add(
                    RawChannel(
                        id = extra.id,
                        name = extra.name ?: extra.id,
                        country = extra.country,
                        categories = extra.categories,
                        website = null,
                        isNsfw = false,
                        closed = null,
                        altNames = emptyList(),
                    )
                )
            }
        }

        val channels = ArrayList<Channel>(processedChannels.size)
        val altNames = HashMap<String, List<String>>()
        for (rc in processedChannels) {
            if (rc.closed != null) continue
            val streams = streamsByChannel[rc.id] ?: continue
            val name = rc.name.trim()
            if (name.isEmpty()) continue
            val sources = toSources(streams)
            if (sources.isEmpty()) continue
            val cats = rc.categories
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() && it != "undefined" }
                .distinct()
            channels.add(
                Channel(
                    id = rc.id,
                    name = name,
                    countryCode = rc.country?.trim()?.uppercase(Locale.ROOT).orEmpty(),
                    categories = cats,
                    logoUrl = logosByChannel[rc.id],
                    isNsfw = rc.isNsfw || "xxx" in cats,
                    website = rc.website?.trim()?.takeIf { it.isNotEmpty() },
                    streams = sources,
                )
            )
            if (rc.altNames.isNotEmpty()) altNames[rc.id] = rc.altNames
        }

        // Streams with no channel id (listed by title only) become "web" channels:
        // searchable and listed under All channels, but they belong to no country/category.
        val usedIds = HashSet<String>(channels.size * 2)
        for (c in channels) usedIds.add(c.id)
        val webByTitle = LinkedHashMap<String, MutableList<RawStream>>()
        for (s in unmappedStreams) {
            val url = s.url!!.trim()
            val title = s.title?.trim()?.takeIf { it.isNotEmpty() } ?: hostOf(url) ?: "Web stream"
            webByTitle.getOrPut(title) { ArrayList() }.add(s)
        }
        for ((title, list) in webByTitle) {
            val sources = toSources(list)
            if (sources.isEmpty()) continue
            val slug = slugify(title).ifEmpty { "stream" }
            var id = "web:$slug"
            var n = 2
            while (!usedIds.add(id)) {
                id = "web:$slug-${n++}"
            }
            channels.add(
                Channel(
                    id = id,
                    name = title,
                    countryCode = "",
                    categories = emptyList(),
                    logoUrl = null,
                    isNsfw = false,
                    website = null,
                    streams = sources,
                )
            )
        }

        val normalizedNames = HashMap<String, String>(channels.size * 2)
        for (c in channels) normalizedNames[c.id] = normalize(c.name)
        channels.sortWith(compareBy({ normalizedNames.getValue(it.id) }, { it.id }))

        // Countries present in the catalog, biggest first.
        val countryCounts = HashMap<String, Int>()
        val categoryCounts = HashMap<String, Int>()
        for (c in channels) {
            if (c.countryCode.isNotEmpty()) {
                countryCounts[c.countryCode] = (countryCounts[c.countryCode] ?: 0) + 1
            }
            for (cat in c.categories) categoryCounts[cat] = (categoryCounts[cat] ?: 0) + 1
        }
        val countries = countryCounts.map { (code, count) ->
            val rc = countriesByCode[code]
            CountryInfo(
                code = code,
                name = rc?.name?.takeIf { it.isNotBlank() } ?: fallbackCountryName(code),
                flag = rc?.flag?.takeIf { it.isNotBlank() } ?: "🏳️",
                channelCount = count,
            )
        }.sortedWith(compareByDescending<CountryInfo> { it.channelCount }.thenBy { it.name })

        val categories = categoryCounts.map { (id, count) ->
            CategoryInfo(
                id = id,
                name = categoryNames[id]?.takeIf { it.isNotBlank() }
                    ?: id.replaceFirstChar { it.uppercase(Locale.ROOT) },
                count = count,
            )
        }.sortedWith(compareByDescending<CategoryInfo> { it.count }.thenBy { it.name })

        val countryNameByCode = countries.associate { it.code to it.name }
        val categoryNameById = categories.associate { it.id to it.name }
        val searchText = HashMap<String, String>(channels.size * 2)
        for (c in channels) {
            val parts = ArrayList<String>(4 + c.categories.size + (altNames[c.id]?.size ?: 0))
            parts.add(c.name)
            altNames[c.id]?.let { parts.addAll(it) }
            if (c.countryCode.isNotEmpty()) {
                parts.add(c.countryCode)
                countryNameByCode[c.countryCode]?.let { parts.add(it) }
            }
            for (cat in c.categories) categoryNameById[cat]?.let { parts.add(it) }
            searchText[c.id] = normalize(parts.joinToString(" "))
        }

        return Catalog(
            channels = channels,
            byId = channels.associateBy { it.id },
            countries = countries,
            categories = categories,
            searchText = searchText,
            normalizedNames = normalizedNames,
        )
    }

    internal fun qualityScore(quality: String?): Int {
        val digits = quality.orEmpty().takeWhile { it.isDigit() }
        return digits.toIntOrNull() ?: 0
    }

    private fun toSources(streams: List<RawStream>): List<StreamSource> {
        val seen = HashSet<String>()
        return streams
            .filter { seen.add(it.url!!.trim()) }
            .sortedWith(
                compareByDescending<RawStream> { qualityRank(it.quality) }
                    .thenByDescending { protocolRank(it.url!!) }
                    .thenByDescending { if (it.url!!.trim().startsWith("https://", ignoreCase = true)) 1 else 0 }
            )
            .map {
                StreamSource(
                    url = it.url!!.trim(),
                    quality = it.quality?.trim()?.takeIf { q -> q.isNotEmpty() },
                    referrer = it.referrer?.trim()?.takeIf { r -> r.isNotEmpty() },
                    userAgent = it.userAgent?.trim()?.takeIf { u -> u.isNotEmpty() },
                )
            }
    }

    /** Resolution-first rank: 1080p > 1080i > 720p > ... > unlabelled. */
    private fun qualityRank(quality: String?): Int {
        val q = quality?.trim().orEmpty()
        val resolution = qualityScore(q)
        if (resolution == 0) return 0
        val progressive = !q.endsWith("i", ignoreCase = true)
        return resolution * 10 + if (progressive) 1 else 0
    }

    /** Adaptive manifests (HLS, then DASH) rank above progressive files at the same resolution. */
    private fun protocolRank(url: String): Int = when (detectStreamFormat(url)) {
        StreamFormat.HLS -> 2
        StreamFormat.DASH -> 1
        StreamFormat.PROGRESSIVE, null -> 0
    }

    /** Picks one logo per channel: in-use raster images only, channel logo over feed logo, PNG over JPG. */
    private fun pickLogos(rawLogos: List<RawLogo>): Map<String, String> {
        val best = HashMap<String, Pair<Int, String>>()
        for (l in rawLogos) {
            val url = l.url?.trim().orEmpty()
            if (!l.inUse || l.channel.isBlank() || !isHttpUrl(url)) continue
            val fmtRank = LOGO_FORMAT_RANK[l.format?.uppercase(Locale.ROOT) ?: ""] ?: continue
            val score = fmtRank * 10_000 +
                (if (l.feed == null) 0 else 4_000) +
                abs(l.width - 320).coerceAtMost(900)
            val prev = best[l.channel]
            if (prev == null || score < prev.first) best[l.channel] = score to url
        }
        return best.mapValues { it.value.second }
    }

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    private fun hostOf(url: String): String? =
        runCatching { java.net.URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() }

    private val SLUG = Regex("[^\\p{L}\\p{N}]+")

    private fun slugify(s: String): String =
        s.lowercase(Locale.ROOT).replace(SLUG, "-").trim('-')

    private fun fallbackCountryName(code: String): String =
        if (code == "INT") "International" else code
}
