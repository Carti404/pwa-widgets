package org.pwawidgets.hub.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min
import org.pwawidgets.hub.data.WidgetBinding
import org.pwawidgets.hub.data.WidgetDataFetcher
import org.pwawidgets.hub.data.WidgetPayload

/**
 * Disk cache for bitmaps referenced by a payload (`image`, `items[].icon`).
 * RemoteViews bitmaps travel through Binder — everything is downscaled to a
 * small bound before it is stored and rendered.
 */
object BitmapCache {
    private const val MAX_DIMENSION = 512

    fun get(context: Context, url: String): Bitmap? {
        val file = fileFor(context, url)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    /**
     * Downloads every image referenced by the payload into the cache.
     * Called after a successful payload fetch (worker and manual refresh).
     */
    suspend fun sync(
        context: Context,
        fetcher: WidgetDataFetcher,
        binding: WidgetBinding,
        payload: WidgetPayload,
    ) {
        val urls = buildList {
            payload.image?.takeIf { it.startsWith("https://") }?.let(::add)
            payload.items.take(5).forEach { item ->
                item.icon?.takeIf { it.startsWith("https://") }?.let(::add)
            }
        }
        for (url in urls) {
            if (fileFor(context, url).exists()) continue
            val bytes = fetcher.fetchBytes(url, binding.token) ?: continue
            put(context, url, bytes)
        }
    }

    fun put(context: Context, url: String, bytes: ByteArray) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_DIMENSION) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return

        val scale = min(1f, MAX_DIMENSION.toFloat() / max(decoded.width, decoded.height))
        val bitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt(),
                (decoded.height * scale).toInt(),
                true,
            )
        } else decoded

        fileFor(context, url).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 90, it)
        }
    }

    private fun fileFor(context: Context, url: String): File {
        val dir = File(context.filesDir, "widget_bitmaps").apply { mkdirs() }
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.png")
    }
}
