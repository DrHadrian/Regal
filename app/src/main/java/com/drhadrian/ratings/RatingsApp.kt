package com.drhadrian.ratings

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath

/** Pictures stay on the phone once they were loaded, so everything also looks right without a connection. */
class RatingsApp : Application(), SingletonImageLoader.Factory {
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        // Wikipedia only hands pictures to apps that say who they are.
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { OkHttpClient.Builder().addInterceptor { it.proceed(it.request().newBuilder().header("User-Agent", AGENT).build()) }.build() })) }
        .diskCache { DiskCache.Builder().directory(noBackupFilesDir.resolve("pictures").toOkioPath()).maxSizeBytes(512L * 1024 * 1024).build() }
        .crossfade(200)
        .build()
}
