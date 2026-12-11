package com.solpulse_seeker.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.solpulse_seeker.MainActivity
import com.solpulse_seeker.data.AlertDirection
import com.solpulse_seeker.data.PriceAlert
import java.util.Locale

object AlertNotifier {

    const val CHANNEL_ID = "price_alerts"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Price alerts",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply {
                        description = "Local notifications when a watched Solana token crosses your price."
                    },
                )
            }
        }
    }

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    fun notifyAlert(context: Context, alert: PriceAlert, priceUsd: Double) {
        ensureChannel(context)
        if (!hasPermission(context)) return
        val directionText = if (alert.direction == AlertDirection.ABOVE) "rose above" else "fell below"
        val title = "${alert.symbol} $directionText ${formatUsd(alert.thresholdUsd)}"
        val body = "Now ${formatUsd(priceUsd)} · Data by CoinGecko"
        post(context, alert.id.toInt(), title, body)
    }

    fun notifyTest(context: Context) {
        ensureChannel(context)
        if (!hasPermission(context)) return
        post(
            context,
            TEST_NOTIFICATION_ID,
            "SolPulse alerts are on",
            "This is a local test notification. Price alerts check in the background about every 15 minutes.",
        )
    }

    private fun post(context: Context, id: Int, title: String, body: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pending = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // Permission revoked between check and post; nothing to do.
        }
    }

    fun formatUsd(value: Double): String = when {
        value >= 1000 -> String.format(Locale.US, "$%,.0f", value)
        value >= 1 -> String.format(Locale.US, "$%,.2f", value)
        value >= 0.01 -> String.format(Locale.US, "$%.4f", value)
        else -> String.format(Locale.US, "$%.8f", value)
    }

    private const val TEST_NOTIFICATION_ID = 424242
}
