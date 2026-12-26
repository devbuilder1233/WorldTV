package com.worldtv.app.data

/**
 * Verified working streams and channels for Pakistan and India.
 * Merged into the main catalog by CatalogBuilder.
 */
object ExtraChannels {
    data class ExtraStream(
        val url: String,
        val quality: String? = null,
        val referrer: String? = null,
        val userAgent: String? = null
    )

    data class ExtraChannel(
        val id: String,
        val name: String? = null,
        val country: String? = null,
        val categories: List<String> = emptyList(),
        val logo: String? = null,
        val streams: List<ExtraStream>
    )

    val list = listOf(
        // PAKISTAN
        ExtraChannel(
            id = "ARYQtv.pk",
            streams = listOf(
                ExtraStream(url = "https://aryqtvm.aryzap.com/v1/0183ea2a0eec0b8ed5941a38bc76/0183ea2a4e470b8ed5aa4d793457/ARYQTVH264_1080p.m3u8", quality = "1080p"),
                ExtraStream(url = "https://aryqtvm.aryzap.com/v1/0183ea2a0eec0b8ed5941a38bc76/0183ea2a4e470b8ed5aa4d793457/ARYQTVH264_720p.m3u8", quality = "720p")
            )
        ),
        ExtraChannel(
            id = "HumSitaray.pk",
            streams = listOf(
                ExtraStream(url = "https://drk6xq0vhn.gpcdn.net/hls/hum_sitaray.m3u8"),
                ExtraStream(url = "https://j6nfugukcl.gpcdn.net/tile_2/master.m3u8")
            )
        ),
        ExtraChannel(
            id = "SeeTV.pk",
            streams = listOf(
                ExtraStream(url = "https://vodzong.mjunoon.tv:8087/streamtest/SeeTV-156/playlist.m3u8")
            )
        ),
        ExtraChannel(
            id = "ARYDigital.pk",
            streams = listOf(
                ExtraStream(url = "https://cdn4.mjunoon.tv:8087/streamtest/84M/chunks.m3u8")
            )
        ),
        ExtraChannel(
            id = "KTN.pk",
            streams = listOf(
                ExtraStream(url = "https://vodzong.mjunoon.tv:8087/streamtest/KTN-149/playlist.m3u8")
            )
        ),

        // INDIA
        ExtraChannel(
            id = "ABPMajha.in",
            streams = listOf(
                ExtraStream(url = "https://d2l4ar6y3mrs4k.cloudfront.net/live-streaming/majha-livetv/master.m3u8")
            )
        ),
        ExtraChannel(
            id = "TwentyFourNews.in",
            streams = listOf(
                ExtraStream(url = "https://segment.yuppcdn.net/110322/channel24/playlist.m3u8")
            )
        ),
        ExtraChannel(
            id = "GDNSLudhiana.in",
            streams = listOf(
                ExtraStream(url = "http://akalmultimedia.net:1935/gdnslive/gdns-live/chunklist.m3u8")
            )
        ),
        ExtraChannel(
            id = "KCLTV.in",
            streams = listOf(
                ExtraStream(url = "https://kcltv.livebox.co.in/kclhls/live.m3u8")
            )
        ),
        ExtraChannel(
            id = "EETTV.in",
            streams = listOf(
                ExtraStream(url = "https://live.streamjo.com/eetlive/eettv.m3u8")
            )
        )
    )
}
