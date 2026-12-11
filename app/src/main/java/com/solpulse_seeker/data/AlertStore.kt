package com.solpulse_seeker.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Price alerts persisted on-device only (SharedPreferences JSON). */
class AlertStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): List<PriceAlert> {
        val raw = prefs.getString(KEY_ALERTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        PriceAlert(
                            id = o.optLong("id"),
                            coinId = o.optString("coinId"),
                            symbol = o.optString("symbol"),
                            direction = runCatching {
                                AlertDirection.valueOf(o.optString("direction"))
                            }.getOrDefault(AlertDirection.ABOVE),
                            thresholdUsd = o.optDouble("thresholdUsd"),
                            enabled = o.optBoolean("enabled", true),
                            lastTriggeredAtMillis = o.optLong("lastTriggeredAtMillis", 0L),
                        ),
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(alerts: List<PriceAlert>) {
        val arr = JSONArray()
        for (a in alerts) {
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("coinId", a.coinId)
                    .put("symbol", a.symbol)
                    .put("direction", a.direction.name)
                    .put("thresholdUsd", a.thresholdUsd)
                    .put("enabled", a.enabled)
                    .put("lastTriggeredAtMillis", a.lastTriggeredAtMillis),
            )
        }
        prefs.edit().putString(KEY_ALERTS, arr.toString()).apply()
    }

    companion object {
        private const val PREFS = "solpulse_alerts"
        private const val KEY_ALERTS = "alerts_json"
        /** Don't re-notify the same alert more than once per hour. */
        const val RENOTIFY_COOLDOWN_MS = 60 * 60 * 1000L
    }
}
