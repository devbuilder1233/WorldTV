package com.worldtv.app

import com.worldtv.app.data.StreamFormat
import com.worldtv.app.data.detectStreamFormat
import com.worldtv.app.data.streamFormats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamFormatTest {

    @Test
    fun detectsHlsFromExtensionAndQuery() {
        assertEquals(StreamFormat.HLS, detectStreamFormat("https://cdn.example/live/channel.m3u8"))
        assertEquals(StreamFormat.HLS, detectStreamFormat("https://cdn.example/live/channel.M3U8?token=abc"))
        assertEquals(StreamFormat.HLS, detectStreamFormat("https://cdn.example/redirect/cyc.smil?type=m3u8"))
        assertEquals(StreamFormat.HLS, detectStreamFormat("https://cdn.example/play?player=m3u8&stream=1"))
        assertEquals(StreamFormat.HLS, detectStreamFormat("https://cdn.example/playlist.m3u?x=1"))
    }

    @Test
    fun detectsDashFromExtensionAndQuery() {
        assertEquals(StreamFormat.DASH, detectStreamFormat("https://cdn.example/live/manifest.mpd"))
        assertEquals(StreamFormat.DASH, detectStreamFormat("https://cdn.example/live/manifest?format=mpd"))
        assertEquals(StreamFormat.DASH, detectStreamFormat("https://cdn.example/live/manifest?type=mpd"))
    }

    @Test
    fun ambiguousUrlsTryProgressiveThenHls() {
        assertNull(detectStreamFormat("https://cdn.example/live/stream"))
        assertEquals(StreamFormat.PROGRESSIVE, streamFormats("https://cdn.example/live/stream").first())
        assertEquals(
            listOf(StreamFormat.PROGRESSIVE, StreamFormat.HLS),
            streamFormats("https://cdn.example/live/stream"),
        )
        assertEquals(listOf(StreamFormat.HLS), streamFormats("https://cdn.example/a.m3u8"))
        assertEquals(listOf(StreamFormat.DASH), streamFormats("https://cdn.example/a.mpd"))
    }
}
