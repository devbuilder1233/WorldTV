package com.worldtv.app.data

import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

sealed interface CatalogState {
    data class Loading(val done: Int, val total: Int, val label: String) : CatalogState
    data class Ready(
        val catalog: Catalog,
        val updatedAtMillis: Long,
        val fromCache: Boolean,
        val stale: Boolean,
    ) : CatalogState
    data class Error(val message: String) : CatalogState
}

/**
 * Keeps the channel guide fresh: downloads the iptv-org tables into app storage,
 * reuses them for 24h, and falls back to the on-disk copy when offline.
 */
class CatalogRepository(
    private val api: IptvApi,
    private val cacheDir: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _state = MutableStateFlow<CatalogState>(CatalogState.Loading(0, IptvApi.FILES.size, "Connecting…"))
    val state: StateFlow<CatalogState> = _state
    private val mutex = Mutex()

    suspend fun load(forceRefresh: Boolean = false) {
        mutex.withLock {
            val current = _state.value
            if (!forceRefresh && current is CatalogState.Ready && !current.stale) return
            try {
                withContext(io) { doLoad(forceRefresh) }
            } catch (e: Exception) {
                Log.e(TAG, "load failed", e)
                _state.value = CatalogState.Error("Couldn't load the channel guide (${e.message ?: "unknown error"}).")
            }
        }
    }

    private fun doLoad(force: Boolean) {
        cacheDir.mkdirs()
        val stampFile = File(cacheDir, STAMP)
        val files = IptvApi.FILES.associateWith { File(cacheDir, "$it.json") }
        val cacheComplete = files.values.all { it.exists() && it.length() > 0 }
        val cachedAt = if (cacheComplete) stampFile.readTextOrNull()?.toLongOrNull() ?: 0L else 0L
        val fresh = cacheComplete && cachedAt > 0 && System.currentTimeMillis() - cachedAt < TTL_MILLIS

        var fromCache = false
        var stale = false
        if (!force && fresh) {
            fromCache = true
        } else {
            if (downloadAll(files)) {
                stampFile.writeText(System.currentTimeMillis().toString())
            } else if (cacheComplete) {
                fromCache = true
                stale = true
            } else {
                _state.value = CatalogState.Error(
                    "Couldn't download the channel guide. Check the TV's internet connection and try again."
                )
                return
            }
        }

        val updatedAt = stampFile.readTextOrNull()?.toLongOrNull() ?: 0L
        try {
            val started = System.currentTimeMillis()
            _state.value = CatalogState.Loading(IptvApi.FILES.size, IptvApi.FILES.size, "Reading channels…")
            val rawChannels = api.readChannels(files.getValue("channels"))
            Log.i(TAG, "read ${rawChannels.size} channels (${System.currentTimeMillis() - started} ms)")
            _state.value = CatalogState.Loading(IptvApi.FILES.size, IptvApi.FILES.size, "Reading live streams…")
            val rawStreams = api.readStreams(files.getValue("streams"))
            _state.value = CatalogState.Loading(IptvApi.FILES.size, IptvApi.FILES.size, "Reading countries and categories…")
            val rawCountries = api.readCountries(files.getValue("countries"))
            val rawCategories = api.readCategories(files.getValue("categories"))
            _state.value = CatalogState.Loading(IptvApi.FILES.size, IptvApi.FILES.size, "Reading channel logos…")
            val rawLogos = api.readLogos(files.getValue("logos"))
            Log.i(TAG, "read tables in ${System.currentTimeMillis() - started} ms")
            _state.value = CatalogState.Loading(IptvApi.FILES.size, IptvApi.FILES.size, "Joining channel guide…")
            val catalog = CatalogBuilder.build(
                rawChannels = rawChannels,
                rawStreams = rawStreams,
                rawCountries = rawCountries,
                rawCategories = rawCategories,
                rawLogos = rawLogos,
                extras = ExtraChannels.list,
            )
            Log.i(
                TAG,
                "built catalog: ${catalog.channels.size} channels, ${catalog.totalStreams()} streams, " +
                    "${catalog.countries.size} countries in ${System.currentTimeMillis() - started} ms"
            )
            _state.value = CatalogState.Ready(catalog, updatedAt, fromCache, stale)
        } catch (e: Exception) {
            Log.e(TAG, "parse/build failed", e)
            _state.value = CatalogState.Error("Failed to read the channel guide (${e.message ?: "unknown error"}).")
        }
    }

    private fun downloadAll(files: Map<String, File>): Boolean {
        var done = 0
        for ((name, file) in files) {
            _state.value = CatalogState.Loading(done, files.size, "Downloading ${LABELS[name] ?: name}…")
            try {
                val started = System.currentTimeMillis()
                api.download(name, file)
                Log.i(TAG, "downloaded $name.json (${file.length()} bytes) in ${System.currentTimeMillis() - started} ms")
                done++
            } catch (e: Exception) {
                Log.w(TAG, "download of $name.json failed", e)
                return false
            }
            _state.value = CatalogState.Loading(done, files.size, "Downloading ${LABELS[name] ?: name}…")
        }
        return true
    }

    private fun File.readTextOrNull(): String? = runCatching { if (exists()) readText() else null }.getOrNull()

    companion object {
        private const val TAG = "WorldTVRepo"
        const val TTL_MILLIS = 24L * 60 * 60 * 1000
        private const val STAMP = "updated.txt"
        private val LABELS = mapOf(
            "channels" to "channels",
            "streams" to "live streams",
            "countries" to "countries",
            "categories" to "categories",
            "logos" to "channel logos",
        )
    }
}
