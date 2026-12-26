package com.worldtv.app.data

import java.util.Locale

/** How a stream URL must be opened by the player. */
enum class StreamFormat(val label: String) {
    HLS("HLS"),
    DASH("DASH"),
    PROGRESSIVE("stream"),
}

/** Explicit format from the URL, or null when the URL gives no reliable extension/query hint. */
fun detectStreamFormat(url: String): StreamFormat? {
    val lower = url.trim().lowercase(Locale.ROOT)
    val path = lower.substringBefore('?').substringBefore('#')
    return when {
        lower.contains("m3u8") || path.endsWith(".m3u") -> StreamFormat.HLS
        lower.contains(".mpd") || lower.contains("format=mpd") || lower.contains("type=mpd") -> StreamFormat.DASH
        else -> null
    }
}

/**
 * Formats to try for a URL, best guess first. Extension-less URLs are opened as a
 * progressive stream first (MPEG-TS / FLV / MP4) and retried as HLS when that fails,
 * which recovers HLS endpoints hiding behind redirects or query-only URLs.
 */
fun streamFormats(url: String): List<StreamFormat> = when (detectStreamFormat(url)) {
    StreamFormat.HLS -> listOf(StreamFormat.HLS)
    StreamFormat.DASH -> listOf(StreamFormat.DASH)
    StreamFormat.PROGRESSIVE, null -> listOf(StreamFormat.PROGRESSIVE, StreamFormat.HLS)
}
