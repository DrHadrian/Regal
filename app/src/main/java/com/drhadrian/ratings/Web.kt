package com.drhadrian.ratings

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
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** What can go wrong while looking something up. */
enum class Problem { Offline, Busy, Server }

class SourceException(val problem: Problem) : IOException(problem.name)

val AGENT = "Ratings/${BuildConfig.VERSION_NAME} (https://github.com/DrHadrian/Regal)"

/** Asks the databases. Every failure becomes a [Problem] the screens can explain. */
class Web {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    /** @param wait how long to wait before asking a second time when the other side is too busy. */
    suspend fun <T> read(url: HttpUrl, type: KSerializer<T>, wait: Long, token: String? = null): T {
        var body = fetch(url, token)
        if (body == null) {
            delay(wait)
            body = fetch(url, token) ?: throw SourceException(Problem.Busy)
        }
        return try {
            AppJson.decodeFromString(type, body)
        } catch (_: SerializationException) {
            throw SourceException(Problem.Server)
        }
    }

    /** Null means: too many requests, ask again in a moment. */
    private suspend fun fetch(url: HttpUrl, token: String?): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", AGENT)
        if (token != null) request.header("Authorization", "Bearer $token")
        try {
            client.newCall(request.build()).await().use { response ->
                when {
                    response.isSuccessful -> response.body.string()
                    response.code == 503 || response.code == 429 -> null
                    else -> throw SourceException(Problem.Server)
                }
            }
        } catch (e: SourceException) {
            throw e
        } catch (_: IOException) {
            throw SourceException(Problem.Offline)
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
}
