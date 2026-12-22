package com.worldtv.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.worldtv.app.data.CatalogRepository
import com.worldtv.app.data.IptvApi
import com.worldtv.app.data.Prefs
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class WorldTvApp : Application(), SingletonImageLoader.Factory {

    lateinit var prefs: Prefs
        private set
    lateinit var repository: CatalogRepository
        private set
    lateinit var okHttp: OkHttpClient
        private set

    override fun onCreate() {
        super.onCreate()
        okHttp = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        prefs = Prefs(this)
        repository = CatalogRepository(IptvApi(okHttp), File(filesDir, "catalog"))
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { okHttp })) }
            .build()
}
