package com.drhadrian.regal

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Asks the music databases. Every failure becomes a [Problem] the screens can explain. */
class Web {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    /** @param wait how long to wait before asking a second time when the other side is too busy. */
    suspend fun <T> read(url: HttpUrl, type: KSerializer<T>, wait: Long): T {
        var body = fetch(url)
        if (body == null) {
            delay(wait)
            body = fetch(url) ?: throw CatalogueException(Problem.Busy)
        }
        return try {
            RegalJson.decodeFromString(type, body)
        } catch (_: SerializationException) {
            throw CatalogueException(Problem.Server)
        }
    }

    /** The bytes of a picture, or null when there is none. */
    suspend fun picture(address: String): ByteArray? = withContext(Dispatchers.IO) {
        val url = address.toHttpUrlOrNull() ?: return@withContext null
        try {
            client.newCall(request(url)).await().use { if (it.isSuccessful) it.body.bytes() else null }
        } catch (_: IOException) {
            null
        }
    }

    /** Null means: too many requests, ask again in a moment. */
    private suspend fun fetch(url: HttpUrl): String? = withContext(Dispatchers.IO) {
        try {
            client.newCall(request(url)).await().use { response ->
                when {
                    response.isSuccessful -> response.body.string()
                    response.code == 503 || response.code == 429 -> null
                    else -> throw CatalogueException(Problem.Server)
                }
            }
        } catch (e: CatalogueException) {
            throw e
        } catch (_: IOException) {
            throw CatalogueException(Problem.Offline)
        }
    }

    /** Stops the request as soon as nobody waits for it any more, for example because the search changed. */
    private suspend fun Call.await(): Response = suspendCancellableCoroutine { waiting ->
        waiting.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = waiting.resumeWithException(e)
            override fun onResponse(call: Call, response: Response) = waiting.resume(response) { _, unused, _ -> unused.close() }
        })
    }

    private fun request(url: HttpUrl) = Request.Builder().url(url).header("User-Agent", "Regal/${BuildConfig.VERSION_NAME} (https://github.com/DrHadrian/Regal)").build()
}
