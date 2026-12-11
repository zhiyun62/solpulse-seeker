package com.solpulse_seeker.alerts

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.solpulse_seeker.data.AlertStore
import com.solpulse_seeker.data.CoinGeckoClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Phone-only feature: background price-alert checks with local notifications.
 * Runs about every 15 minutes (WorkManager minimum) when network is available,
 * fetches CoinGecko /simple/price for watched coins, and posts a local
 * notification when a threshold is crossed (1h cooldown per alert).
 * No server, no push service, no account.
 */
class PriceAlertWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val store = AlertStore(applicationContext)
        val alerts = store.load().filter { it.enabled }
        if (alerts.isEmpty()) return@withContext Result.success()
        val prices = try {
            CoinGeckoClient(applicationContext).fetchPricesUsd(alerts.map { it.coinId })
        } catch (e: Exception) {
            return@withContext Result.retry()
        }
        val now = System.currentTimeMillis()
        var changed = false
        val updated = store.load().map { alert ->
            val price = prices[alert.coinId]
            if (alert.enabled && price != null && alert.isTriggered(price) &&
                now - alert.lastTriggeredAtMillis >= AlertStore.RENOTIFY_COOLDOWN_MS
            ) {
                AlertNotifier.notifyAlert(applicationContext, alert, price)
                changed = true
                alert.copy(lastTriggeredAtMillis = now)
            } else {
                alert
            }
        }
        if (changed) store.save(updated)
        Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "solpulse-price-alerts"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<PriceAlertWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
