package com.worldtv.app.data

import android.util.JsonReader
import android.util.JsonToken
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Downloads the public iptv-org API tables and parses them with the platform's
 * streaming [JsonReader] so the multi-megabyte files never sit in memory as strings.
 */
class IptvApi(client: OkHttpClient) {

    private val apiClient: OkHttpClient = client.newBuilder()
        .callTimeout(60, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun download(name: String, dest: File) {
        val request = Request.Builder()
            .url(BASE + name + ".json")
            .header("User-Agent", USER_AGENT)
            .build()
        apiClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} while fetching $name.json")
            val body = resp.body ?: throw IOException("Empty response for $name.json")
            dest.parentFile?.mkdirs()
            val tmp = File(dest.parentFile, dest.name + ".tmp")
            tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        }
    }

    fun readChannels(file: File): List<RawChannel> = parseArray(file) { r, out ->
        while (r.hasNext()) {
            r.beginObject()
            var id: String? = null
            var name: String? = null
            var altNames: List<String> = emptyList()
            var country: String? = null
            var categories: List<String> = emptyList()
            var isNsfw = false
            var closed: String? = null
            var website: String? = null
            while (r.hasNext()) {
                when (r.nextName()) {
                    "id" -> id = r.stringOrNull()
                    "name" -> name = r.stringOrNull()
                    "alt_names" -> altNames = r.stringList()
                    "country" -> country = r.stringOrNull()
                    "categories" -> categories = r.stringList()
                    "is_nsfw" -> isNsfw = r.boolOrFalse()
                    "closed" -> closed = r.stringOrNull()
                    "website" -> website = r.stringOrNull()
                    else -> r.skipValue()
                }
            }
            r.endObject()
            if (!id.isNullOrBlank() && name != null) {
                out.add(RawChannel(id, name, altNames, country, categories, isNsfw, closed, website))
            }
        }
    }

    fun readStreams(file: File): List<RawStream> = parseArray(file) { r, out ->
        while (r.hasNext()) {
            r.beginObject()
            var channel: String? = null
            var feed: String? = null
            var title: String? = null
            var url: String? = null
            var quality: String? = null
            var referrer: String? = null
            var userAgent: String? = null
            while (r.hasNext()) {
                when (r.nextName()) {
                    "channel" -> channel = r.stringOrNull()
                    "feed" -> feed = r.stringOrNull()
                    "title" -> title = r.stringOrNull()
                    "url" -> url = r.stringOrNull()
                    "quality" -> quality = r.stringOrNull()
                    "referrer" -> referrer = r.stringOrNull()
                    "user_agent" -> userAgent = r.stringOrNull()
                    else -> r.skipValue()
                }
            }
            r.endObject()
            if (!channel.isNullOrBlank() || !title.isNullOrBlank()) {
                out.add(RawStream(channel, feed, title, url, quality, referrer, userAgent))
            }
        }
    }

    fun readCountries(file: File): List<RawCountry> = parseArray(file) { r, out ->
        while (r.hasNext()) {
            r.beginObject()
            var name: String? = null
            var code: String? = null
            var flag: String? = null
            while (r.hasNext()) {
                when (r.nextName()) {
                    "name" -> name = r.stringOrNull()
                    "code" -> code = r.stringOrNull()
                    "flag" -> flag = r.stringOrNull()
                    else -> r.skipValue()
                }
            }
            r.endObject()
            if (!name.isNullOrBlank() && !code.isNullOrBlank()) {
                out.add(RawCountry(name, code, flag.orEmpty()))
            }
        }
    }

    fun readCategories(file: File): List<RawCategory> = parseArray(file) { r, out ->
        while (r.hasNext()) {
            r.beginObject()
            var id: String? = null
            var name: String? = null
            while (r.hasNext()) {
                when (r.nextName()) {
                    "id" -> id = r.stringOrNull()
                    "name" -> name = r.stringOrNull()
                    else -> r.skipValue()
                }
            }
            r.endObject()
            if (!id.isNullOrBlank() && !name.isNullOrBlank()) out.add(RawCategory(id, name))
        }
    }

    fun readLogos(file: File): List<RawLogo> = parseArray(file) { r, out ->
        while (r.hasNext()) {
            r.beginObject()
            var channel: String? = null
            var feed: String? = null
            var inUse = false
            var format: String? = null
            var width = 0
            var height = 0
            var url: String? = null
            while (r.hasNext()) {
                when (r.nextName()) {
                    "channel" -> channel = r.stringOrNull()
                    "feed" -> feed = r.stringOrNull()
                    "in_use" -> inUse = r.boolOrFalse()
                    "format" -> format = r.stringOrNull()
                    "width" -> width = r.intOrZero()
                    "height" -> height = r.intOrZero()
                    "url" -> url = r.stringOrNull()
                    else -> r.skipValue()
                }
            }
            r.endObject()
            if (!channel.isNullOrBlank() && url != null) {
                out.add(RawLogo(channel, feed, inUse, format, width, height, url))
            }
        }
    }

    private inline fun <T> parseArray(file: File, read: (JsonReader, MutableList<T>) -> Unit): List<T> {
        val out = ArrayList<T>()
        FileInputStream(file).use { fis ->
            val reader = JsonReader(InputStreamReader(fis, Charsets.UTF_8))
            reader.beginArray()
            read(reader, out)
            reader.endArray()
        }
        return out
    }

    private fun JsonReader.stringOrNull(): String? = when (peek()) {
        JsonToken.NULL -> {
            nextNull()
            null
        }
        JsonToken.STRING, JsonToken.NUMBER -> nextString()
        else -> {
            skipValue()
            null
        }
    }

    private fun JsonReader.boolOrFalse(): Boolean = when (peek()) {
        JsonToken.BOOLEAN -> nextBoolean()
        JsonToken.NULL -> {
            nextNull()
            false
        }
        else -> {
            skipValue()
            false
        }
    }

    private fun JsonReader.intOrZero(): Int = when (peek()) {
        JsonToken.NUMBER -> nextLong().toInt()
        JsonToken.NULL -> {
            nextNull()
            0
        }
        else -> {
            skipValue()
            0
        }
    }

    private fun JsonReader.stringList(): List<String> = when (peek()) {
        JsonToken.NULL -> {
            nextNull()
            emptyList()
        }
        JsonToken.BEGIN_ARRAY -> {
            val list = ArrayList<String>()
            beginArray()
            while (hasNext()) stringOrNull()?.let { list.add(it) }
            endArray()
            list
        }
        else -> {
            skipValue()
            emptyList()
        }
    }

    companion object {
        const val BASE = "https://iptv-org.github.io/api/"
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 12; WorldTV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0 Mobile Safari/537.36"

        val FILES = listOf("channels", "streams", "countries", "categories", "logos")
    }
}
