package org.pwawidgets.hub.data

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Fetches a PWA page, locates its <link rel="manifest">, and parses the
 * `widgets` member. Everything a host needs to know about a PWA's widgets
 * comes from here — the PWA itself is never wrapped.
 */
class ManifestRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val manifestLink = Regex(
        "<link[^>]+rel=[\"'][^\"']*manifest[^\"']*[\"'][^>]*>",
        RegexOption.IGNORE_CASE,
    )
    private val hrefAttr = Regex("href=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

    suspend fun inspect(pwaUrl: String): Result<WebAppManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val page = client.newCall(Request.Builder().url(pwaUrl).build()).execute()
            check(page.isSuccessful) { "page fetch failed: HTTP ${page.code}" }
            val html = page.body?.string() ?: error("empty page body")
            // Resolve relative hrefs against the FINAL url after redirects —
            // resolving against pwaUrl breaks on dir→dir/ redirects (404s).
            val baseUrl = page.request.url.toString()

            val linkTag = manifestLink.find(html)?.value
                ?: error("no <link rel=\"manifest\"> found")
            val href = hrefAttr.find(linkTag)?.groupValues?.get(1)
                ?: error("manifest link has no href")
            val manifestUrl = java.net.URI(baseUrl).resolve(href).toString()

            val res = client.newCall(Request.Builder().url(manifestUrl).build()).execute()
            check(res.isSuccessful) { "manifest fetch failed: HTTP ${res.code}" }
            val body = res.body?.string() ?: error("empty manifest body")
            json.decodeFromString<WebAppManifest>(body)
        }
    }
}
