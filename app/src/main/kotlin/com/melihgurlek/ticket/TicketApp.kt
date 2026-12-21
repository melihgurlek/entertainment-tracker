package com.melihgurlek.ticket

import android.app.Application
import androidx.room.Room
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.melihgurlek.ticket.data.Db
import com.melihgurlek.ticket.data.Repository
import com.melihgurlek.ticket.data.Tmdb
import okhttp3.OkHttpClient

class TicketApp : Application(), SingletonImageLoader.Factory {
    private val http by lazy { OkHttpClient() }
    val repository by lazy {
        Repository(Room.databaseBuilder(this, Db::class.java, "ticket.db").build(), Tmdb(http, BuildConfig.TMDB_KEY))
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { http })) }
        // Room for a few thousand posters, so everything added still has one offline.
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("posters")).maxSizeBytes(250L * 1024 * 1024).build() }
        .build()
}
