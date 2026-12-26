package com.worldtv.app

import com.worldtv.app.data.Catalog
import com.worldtv.app.data.CatalogBuilder
import com.worldtv.app.data.ExtraChannels
import com.worldtv.app.data.RawCategory
import com.worldtv.app.data.RawChannel
import com.worldtv.app.data.RawCountry
import com.worldtv.app.data.RawLogo
import com.worldtv.app.data.RawStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogBuilderTest {

    private val us = RawCountry("United States", "US", "🇺🇸")
    private val uk = RawCountry("United Kingdom", "UK", "🇬🇧")
    private val fr = RawCountry("France", "FR", "🇫🇷")
    private val news = RawCategory("news", "News")
    private val sports = RawCategory("sports", "Sports")

    private fun ch(
        id: String,
        name: String,
        country: String? = "US",
        categories: List<String> = emptyList(),
        isNsfw: Boolean = false,
        closed: String? = null,
        altNames: List<String> = emptyList(),
        website: String? = null,
    ) = RawChannel(id, name, altNames, country, categories, isNsfw, closed, website)

    private fun st(
        channel: String? = null,
        url: String? = "https://example.com/stream.m3u8",
        quality: String? = null,
        title: String? = null,
        referrer: String? = null,
        userAgent: String? = null,
    ) = RawStream(channel, null, title, url, quality, referrer, userAgent)

    private fun lg(
        channel: String,
        format: String? = "PNG",
        feed: String? = null,
        inUse: Boolean = true,
        width: Int = 320,
        height: Int = 180,
        url: String? = "https://example.com/logo.png",
    ) = RawLogo(channel, feed, inUse, format, width, height, url)

    private fun build(
        channels: List<RawChannel>,
        streams: List<RawStream>,
        countries: List<RawCountry> = listOf(us, uk, fr),
        categories: List<RawCategory> = listOf(news, sports),
        logos: List<RawLogo> = emptyList(),
    ): Catalog = CatalogBuilder.build(channels, streams, countries, categories, logos)

    @Test
    fun joinsStreamsAndDropsUnplayableChannels() {
        val catalog = build(
            channels = listOf(
                ch("alpha", "Alpha News", categories = listOf("news")),
                ch("beta", "Beta Closed", closed = "2023-01-01"),
                ch("gamma", "Gamma Silent"),
                ch("delta", "   "),
            ),
            streams = listOf(
                st("alpha", "https://cdn.example/a.m3u8", "720p"),
                st("alpha", "https://cdn.example/b.m3u8", "1080p"),
                st("alpha", "https://cdn.example/a.m3u8", "720p"), // duplicate URL
                st("alpha", "ftp://bad.example/x"), // not http(s)
                st("beta", "https://cdn.example/beta.m3u8"),
                st("delta", "https://cdn.example/delta.m3u8"),
                st("ghost", "https://cdn.example/ghost.m3u8"), // unknown channel id
            ),
        )

        assertEquals(listOf("alpha"), catalog.channels.map { it.id })
        val streams = catalog.byId.getValue("alpha").streams
        assertEquals(listOf("https://cdn.example/b.m3u8", "https://cdn.example/a.m3u8"), streams.map { it.url })
        assertEquals("1080p", streams.first().quality)
        assertEquals("1080p", catalog.byId.getValue("alpha").bestQuality)
    }

    @Test
    fun streamHeadersAndQualityAreNormalised() {
        val catalog = build(
            channels = listOf(ch("a", "A")),
            streams = listOf(
                st("a", "https://example.com/a", "  720p ", referrer = " https://site.example/ ", userAgent = "Agent/1.0"),
                st("a", "https://example.com/b", "   ", referrer = "  ", userAgent = ""),
            ),
        )
        val streams = catalog.byId.getValue("a").streams
        assertEquals(2, streams.size)
        assertEquals("720p", streams[0].quality)
        assertEquals("https://site.example/", streams[0].referrer)
        assertEquals("Agent/1.0", streams[0].userAgent)
        assertNull(streams[1].quality)
        assertNull(streams[1].referrer)
        assertNull(streams[1].userAgent)
    }

    @Test
    fun nsfwFlagComesFromChannelOrXxxCategory() {
        val catalog = build(
            channels = listOf(
                ch("clean", "Clean News", categories = listOf("news")),
                ch("flag", "Flagged", isNsfw = true, categories = listOf("news")),
                ch("xxx", "Adult", categories = listOf("xxx")),
            ),
            streams = listOf(
                st("clean", "https://example.com/1.m3u8"),
                st("flag", "https://example.com/2.m3u8"),
                st("xxx", "https://example.com/3.m3u8"),
            ),
        )
        assertFalse(catalog.byId.getValue("clean").isNsfw)
        assertTrue(catalog.byId.getValue("flag").isNsfw)
        assertTrue(catalog.byId.getValue("xxx").isNsfw)

        assertEquals(listOf("clean"), catalog.allChannels(includeNsfw = false).map { it.id })
        assertEquals(3, catalog.allChannels(includeNsfw = true).size)
        assertEquals(listOf("clean"), catalog.channelsForCategory("news", includeNsfw = false).map { it.id })
        assertEquals(listOf("clean", "flag"), catalog.channelsForCategory("news", includeNsfw = true).map { it.id })
    }

    @Test
    fun logoSelectionPrefersInUseRasterImagesWithoutFeed() {
        val catalog = build(
            channels = listOf(
                ch("a", "Alpha"),
                ch("b", "Beta"),
                ch("c", "No Logo"),
            ),
            streams = listOf(
                st("a", "https://example.com/a.m3u8"),
                st("b", "https://example.com/b.m3u8"),
                st("c", "https://example.com/c.m3u8"),
            ),
            logos = listOf(
                lg("a", format = "SVG", url = "https://example.com/a.svg"),
                lg("a", format = "PNG", feed = "HD", width = 320, url = "https://example.com/a-feed.png"),
                lg("a", format = "PNG", feed = null, width = 640, url = "https://example.com/a-main.png"),
                lg("a", format = "JPG", feed = null, width = 320, url = "https://example.com/a.jpg"),
                lg("b", format = "PNG", inUse = false, url = "https://example.com/b-unused.png"),
                lg("b", format = "JPG", width = 320, url = "https://example.com/b.jpg"),
            ),
        )
        assertEquals("https://example.com/a-main.png", catalog.byId.getValue("a").logoUrl)
        assertEquals("https://example.com/b.jpg", catalog.byId.getValue("b").logoUrl)
        assertNull(catalog.byId.getValue("c").logoUrl)
    }

    @Test
    fun unmappedStreamsBecomeSearchableWebChannels() {
        val catalog = build(
            channels = listOf(ch("taken", "Taken")),
            streams = listOf(
                st("taken", "https://example.com/taken.m3u8"),
                st(channel = null, title = "Lofi Beats", url = "https://example.com/lofi1.m3u8", quality = "720p"),
                st(channel = null, title = "Lofi Beats", url = "https://example.com/lofi2.m3u8", quality = "1080p"),
                // title whose slug collides with an existing channel id ("web:web-stream")
                st(channel = null, title = "web:stream", url = "https://example.com/dup.m3u8"),
            ),
        )
        val web = catalog.byId.getValue("web:lofi-beats")
        assertEquals("Lofi Beats", web.name)
        assertEquals("", web.countryCode)
        assertTrue(web.categories.isEmpty())
        assertEquals(listOf("https://example.com/lofi2.m3u8", "https://example.com/lofi1.m3u8"), web.streams.map { it.url })
        assertEquals(listOf("web:lofi-beats"), catalog.search("lofi", includeNsfw = false).map { it.id })

        val colliding = catalog.channels.filter { it.name == "web:stream" }
        assertEquals(1, colliding.size)
        assertEquals("web:web-stream", colliding[0].id)
        // web channels carry no country, so they never show up under a country browser
        assertTrue(catalog.countries.none { it.code.isEmpty() })
    }

    @Test
    fun countriesAndCategoriesAreCountedFromVisibleChannels() {
        val catalog = build(
            channels = listOf(
                ch("u1", "US One", "US", listOf("news")),
                ch("u2", "US Two", "US", listOf("news", "sports")),
                ch("u3", "US Three", "US", listOf("sports")),
                ch("k1", "UK One", "UK", listOf("news")),
                ch("i1", "Intl", "INT", listOf("news")),
            ),
            streams = listOf(
                st("u1", "https://example.com/u1.m3u8"),
                st("u2", "https://example.com/u2.m3u8"),
                st("u3", "https://example.com/u3.m3u8"),
                st("k1", "https://example.com/k1.m3u8"),
                st("i1", "https://example.com/i1.m3u8"),
            ),
        )
        assertEquals(listOf("US", "INT", "UK"), catalog.countries.map { it.code })
        assertEquals(3, catalog.countryByCode.getValue("US").channelCount)
        assertEquals("United States", catalog.countryByCode.getValue("US").name)
        assertEquals("🇺🇸", catalog.countryByCode.getValue("US").flag)
        assertEquals("International", catalog.countryByCode.getValue("INT").name)
        assertEquals("🏳️", catalog.countryByCode.getValue("INT").flag)

        val byId = catalog.categories.associateBy { it.id }
        assertEquals(4, byId.getValue("news").count)
        assertEquals("News", byId.getValue("news").name)
        assertEquals(2, byId.getValue("sports").count)
        assertEquals(listOf("news", "sports"), catalog.categories.map { it.id })
    }

    @Test
    fun channelsAreSortedByNormalisedName() {
        val catalog = build(
            channels = listOf(
                ch("z", "Zulu"),
                ch("e", "Éclair"),
                ch("a", "alpha"),
                ch("b", "Bravo"),
            ),
            streams = listOf(
                st("z", "https://example.com/z.m3u8"),
                st("e", "https://example.com/e.m3u8"),
                st("a", "https://example.com/a.m3u8"),
                st("b", "https://example.com/b.m3u8"),
            ),
        )
        assertEquals(listOf("a", "b", "e", "z"), catalog.channels.map { it.id })
    }

    @Test
    fun searchMatchesNamesCountriesCategoriesAndAltNamesWithRanking() {
        val catalog = build(
            channels = listOf(
                ch("exact", "News"),
                ch("prefix", "News One"),
                ch("mid", "Alpha News", "UK", listOf("news")),
                ch("bay", "Bay News", "US", listOf("news")),
                ch("fr", "TF1", "FR", listOf("general"), altNames = listOf("La Une")),
                ch("accent", "Télé Monde", "FR", listOf("general")),
            ),
            streams = listOf(
                st("exact", "https://example.com/1.m3u8"),
                st("prefix", "https://example.com/2.m3u8"),
                st("mid", "https://example.com/3.m3u8"),
                st("bay", "https://example.com/4.m3u8"),
                st("fr", "https://example.com/5.m3u8"),
                st("accent", "https://example.com/6.m3u8"),
                st("prefix2", "https://example.com/7.m3u8"),
            ),
        )

        assertEquals(listOf("exact", "prefix", "mid", "bay"), catalog.search("news", includeNsfw = false).map { it.id })
        assertEquals(setOf("fr", "accent"), catalog.search("france", includeNsfw = false).map { it.id }.toSet())
        assertEquals(listOf("fr"), catalog.search("la une", includeNsfw = false).map { it.id })
        assertEquals(listOf("accent"), catalog.search("TELE", includeNsfw = false).map { it.id })
        assertTrue(catalog.search("FR", includeNsfw = false).any { it.id == "fr" })
        assertTrue(catalog.search("", includeNsfw = false).isEmpty())
        assertTrue(catalog.search("   ", includeNsfw = false).isEmpty())
        assertEquals(2, catalog.search("news", includeNsfw = false, limit = 2).size)
        assertTrue(catalog.search("zzzz-no-match", includeNsfw = false).isEmpty())
    }

    @Test
    fun visibleCountryAndCategoryCountsDropHiddenAdultChannels() {
        val catalog = build(
            channels = listOf(
                ch("c1", "Clean US", "US", listOf("news")),
                ch("n1", "Adult US", "US", listOf("news", "xxx"), isNsfw = true),
                ch("c2", "Clean UK", "UK", listOf("sports")),
            ),
            streams = listOf(
                st("c1", "https://example.com/1.m3u8"),
                st("n1", "https://example.com/2.m3u8"),
                st("c2", "https://example.com/3.m3u8"),
            ),
            categories = listOf(news, sports, RawCategory("xxx", "XXX")),
        )

        val hidden = catalog.visibleCountries(includeNsfw = false)
        assertEquals(listOf("UK", "US"), hidden.map { it.code })
        assertEquals(1, hidden.first { it.code == "US" }.channelCount)

        val visible = catalog.visibleCountries(includeNsfw = true)
        assertEquals(2, visible.first { it.code == "US" }.channelCount)

        assertEquals(listOf("news", "sports"), catalog.visibleCategories(includeNsfw = false).map { it.id })
        assertEquals(listOf("news", "sports", "xxx"), catalog.visibleCategories(includeNsfw = true).map { it.id })
        assertTrue(catalog.visibleCategories(includeNsfw = false).none { it.id == "xxx" })
    }

    @Test
    fun featuredPrefersCuratedChannelsWithLogos() {
        val catalog = build(
            channels = listOf(
                ch("euronews", "Euronews English", "FR", listOf("news")),
                ch("cnn", "CNN", "US", listOf("news")),
                ch("nologo", "TRT World", "TR", listOf("news")),
                ch("filler", "CNA", "SG", listOf("news")),
                ch("zzz", "Zeta News", "US", listOf("news")),
            ),
            streams = listOf(
                st("euronews", "https://example.com/1.m3u8"),
                st("cnn", "https://example.com/2.m3u8"),
                st("nologo", "https://example.com/3.m3u8"),
                st("filler", "https://example.com/4.m3u8"),
                st("zzz", "https://example.com/5.m3u8"),
            ),
            logos = listOf(
                lg("euronews", url = "https://example.com/e.png"),
                lg("cnn", url = "https://example.com/cnn.png"),
                lg("filler", url = "https://example.com/cna.png"),
                lg("zzz", url = "https://example.com/zzz.png"),
            ),
        )

        val featured = catalog.featured(includeNsfw = false, max = 3)
        assertEquals(listOf("euronews", "filler", "cnn"), featured.map { it.id })
        assertTrue(featured.all { it.logoUrl != null && !it.isNsfw })

        val onlyCnLogo = build(
            channels = listOf(ch("x", "Some News Channel", "US", listOf("news"))),
            streams = listOf(st("x", "https://example.com/x.m3u8")),
            logos = listOf(lg("x")),
        )
        val list = onlyCnLogo.featured(includeNsfw = false)
        assertEquals(listOf("x"), list.map { it.id })
        assertNotNull(list.first().logoUrl)
    }

    @Test
    fun resolveKeepsOrderAndHidesAdultChannels() {
        val catalog = build(
            channels = listOf(
                ch("a", "A"),
                ch("b", "B", isNsfw = true),
                ch("c", "C"),
            ),
            streams = listOf(
                st("a", "https://example.com/a.m3u8"),
                st("b", "https://example.com/b.m3u8"),
                st("c", "https://example.com/c.m3u8"),
            ),
        )
        assertEquals(listOf("c", "a"), catalog.resolve(listOf("c", "missing", "b", "a"), includeNsfw = false).map { it.id })
        assertEquals(listOf("c", "b", "a"), catalog.resolve(listOf("c", "missing", "b", "a"), includeNsfw = true).map { it.id })
    }

    @Test
    fun qualityScoreReadsLeadingDigits() {
        assertEquals(1080, CatalogBuilder.qualityScore("1080p"))
        assertEquals(720, CatalogBuilder.qualityScore("720p (HD)"))
        assertEquals(0, CatalogBuilder.qualityScore("HD"))
        assertEquals(0, CatalogBuilder.qualityScore(null))
        assertEquals(0, CatalogBuilder.qualityScore(""))
    }

    @Test
    fun channelSourcesPreferHighQualityThenAdaptiveThenHttps() {
        val catalog = build(
            channels = listOf(ch("a", "A")),
            streams = listOf(
                st("a", "https://cdn.example/360.m3u8", "360p"),
                st("a", "https://cdn.example/1080i.m3u8", "1080i"),
                st("a", "https://cdn.example/1080-hls.m3u8", "1080p"),
                st("a", "http://cdn.example/1080-hls.m3u8", "1080p"),
                st("a", "https://cdn.example/1080-progressive", "1080p"),
                st("a", "https://cdn.example/720.m3u8", "720p"),
                st("a", "https://cdn.example/unknown.m3u8", null),
            ),
        )
        val urls = catalog.byId.getValue("a").streams.map { it.url }
        assertEquals(
            listOf(
                "https://cdn.example/1080-hls.m3u8", // 1080p, HLS, HTTPS
                "http://cdn.example/1080-hls.m3u8", // 1080p, HLS, HTTP
                "https://cdn.example/1080-progressive", // 1080p, progressive
                "https://cdn.example/1080i.m3u8", // 1080i beats 720p
                "https://cdn.example/720.m3u8",
                "https://cdn.example/360.m3u8",
                "https://cdn.example/unknown.m3u8", // unlabelled quality ranks last
            ),
            urls,
        )
    }

    @Test
    fun extraChannelsAndStreamsAreMerged() {
        val catalog = CatalogBuilder.build(
            rawChannels = listOf(ch("ARYQtv.pk", "ARY Qtv", "PK")),
            rawStreams = emptyList(),
            rawCountries = emptyList(),
            rawCategories = emptyList(),
            rawLogos = emptyList(),
            extras = ExtraChannels.list,
        )
        val ary = catalog.byId["ARYQtv.pk"]
        assertNotNull(ary)
        assertTrue(ary!!.streams.isNotEmpty())

        // An extra channel whose id is not in the raw catalog is created as a new channel.
        val ktn = catalog.byId["KTN.pk"]
        assertNotNull(ktn)
        assertTrue(ktn!!.streams.isNotEmpty())
    }

    @Test
    fun totalStreamsCountsAllSources() {
        val catalog = build(
            channels = listOf(ch("a", "A"), ch("b", "B")),
            streams = listOf(
                st("a", "https://example.com/a1.m3u8"),
                st("a", "https://example.com/a2.m3u8"),
                st("b", "https://example.com/b1.m3u8"),
            ),
        )
        assertEquals(3, catalog.totalStreams())
    }
}
