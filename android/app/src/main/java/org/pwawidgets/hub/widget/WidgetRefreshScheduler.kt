package org.pwawidgets.hub.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import org.pwawidgets.hub.data.WidgetDataFetcher
import org.pwawidgets.hub.data.WidgetStore

/**
 * Periodic refresh of every bound widget. WorkManager enforces the platform
 * floor of ~15 minutes; per-widget `update` requests below that are clamped —
 * this is the honest Android substitute for Periodic Background Sync.
 */
object WidgetRefreshScheduler {
    private const val WORK_NAME = "pwa-widget-refresh"

    // Only run when the device actually has connectivity — otherwise the
    // worker can fire during doze/network transitions and every fetch fails
    // with UnknownHost.
    private val network = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun enqueue(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, TimeUnit.MINUTES)
            .setConstraints(network)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    /** One-shot refresh, e.g. right after a binding is claimed. */
    fun enqueueOnce(context: Context) {
        WorkManager.getInstance(context)
            .enqueue(
                OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                    .setConstraints(network)
                    .build(),
            )
    }
}

class WidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = WidgetStore(applicationContext)
        val fetcher = WidgetDataFetcher()
        var failed = 0

        for ((appWidgetId, binding) in store.all()) {
            when (val result = fetcher.fetch(binding)) {
                is WidgetDataFetcher.Result.Ok -> {
                    PayloadCache.put(applicationContext, appWidgetId, result.payload)
                    BitmapCache.sync(applicationContext, fetcher, binding, result.payload)
                }
                WidgetDataFetcher.Result.Unbound ->
                    PayloadCache.markUnbound(applicationContext, appWidgetId)
                is WidgetDataFetcher.Result.Failed -> {
                    failed++
                    // Surface the real reason inside the widget — remote
                    // debugging without logcat access. Good payloads are
                    // kept, but a stale error must be replaced by the fresh one.
                    val existing = PayloadCache.get(applicationContext, appWidgetId)
                    if (existing == null || existing.state == "error") {
                        PayloadCache.put(
                            applicationContext, appWidgetId,
                            errorPayload(result.reason, binding.definition.data),
                        )
                    }
                }
            }
        }

        PwaWidget().updateAll(applicationContext)
        // Any fetch failure → backoff retry; the network may just have been
        // transitioning (doze, wifi<->cell handover).
        return if (failed > 0) Result.retry() else Result.success()
    }
}

internal fun errorPayload(reason: String, url: String) = org.pwawidgets.hub.data.WidgetPayload(
    state = "error",
    title = "Fetch failed",
    body = "${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
        .format(java.util.Date())} — $reason — $url",
)
