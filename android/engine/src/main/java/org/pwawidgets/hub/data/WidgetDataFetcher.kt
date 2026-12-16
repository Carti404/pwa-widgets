package org.pwawidgets.hub.data

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Fetches a widget's `data` endpoint. Sends `Authorization: Bearer <token>`
 * only for bindings that completed the bind handshake; never sends cookies.
 */
class WidgetDataFetcher(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    sealed class Result {
        data class Ok(val payload: WidgetPayload) : Result()
        data object Unbound : Result()
        data class Failed(val reason: String) : Result()
    }

    suspend fun fetch(binding: WidgetBinding): Result = withContext(Dispatchers.IO) {
        runCatching {
            val url = binding.definition.data
            require(url.startsWith("https://")) { "data endpoint must be HTTPS" }

            val request = Request.Builder().url(url).apply {
                binding.token?.let { header("Authorization", "Bearer $it") }
            }.build()

            client.newCall(request).execute().use { res ->
                when {
                    res.code == 401 -> Result.Unbound
                    !res.isSuccessful -> Result.Failed("HTTP ${res.code}")
                    else -> {
                        val body = res.body?.string() ?: return@use Result.Failed("empty body")
                        val payload = json.decodeFromString<WidgetPayload>(body)
                        if (payload.state == "unbound") Result.Unbound else Result.Ok(payload)
                    }
                }
            }
        }.getOrElse { Result.Failed(it.message ?: "unknown error") }
    }

    /** Binary fetch for payload-referenced bitmaps (`image`, item icons). */
    suspend fun fetchBytes(url: String, token: String?): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(url).apply {
                token?.let { header("Authorization", "Bearer $it") }
            }.build()
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) null else res.body?.bytes()
            }
        }.getOrNull()
    }
}
