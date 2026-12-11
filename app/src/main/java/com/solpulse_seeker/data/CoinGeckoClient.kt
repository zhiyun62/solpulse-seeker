package com.solpulse_seeker.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * CoinGecko market data via the keyless public API.
 *
 * Endpoints used:
 *  - GET /api/v3/coins/markets?category=solana-ecosystem  (market list)
 *  - GET /api/v3/simple/price?ids=...                     (alert checks)
 *
 * Responses are cached in SharedPreferences for [CACHE_TTL_MS]. On failure
 * we fall back to the stale cache, then to clearly-labelled demo data —
 * never silently. No API key is embedded; production builds should route
 * keyed CoinGecko traffic through a backend proxy (see README).
 */
class CoinGeckoClient(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Blocking; call from Dispatchers.IO. */
    fun fetchSolanaMarkets(forceRefresh: Boolean = false): MarketSnapshot {
        val now = System.currentTimeMillis()
        val cachedJson = prefs.getString(KEY_MARKETS_JSON, null)
        val cachedAt = prefs.getLong(KEY_MARKETS_AT, 0L)
        if (!forceRefresh && cachedJson != null && now - cachedAt < CACHE_TTL_MS) {
            parseMarkets(cachedJson)?.let {
                return MarketSnapshot(it, DataSource.CACHED, cachedAt)
            }
        }
        return try {
            val json = HttpJson.get(MARKETS_URL)
            val tokens = parseMarkets(json)
                ?: throw IllegalStateException("Unparseable CoinGecko response")
            prefs.edit()
                .putString(KEY_MARKETS_JSON, json)
                .putLong(KEY_MARKETS_AT, now)
                .apply()
            MarketSnapshot(tokens, DataSource.LIVE, now)
        } catch (e: Exception) {
            if (cachedJson != null) {
                parseMarkets(cachedJson)?.let {
                    return MarketSnapshot(it, DataSource.CACHED, cachedAt)
                }
            }
            MarketSnapshot(DEMO_TOKENS, DataSource.DEMO, now)
        }
    }

    /** Blocking; call from Dispatchers.IO. Returns coinId -> USD price. */
    fun fetchPricesUsd(coinIds: Collection<String>): Map<String, Double> {
        if (coinIds.isEmpty()) return emptyMap()
        val ids = coinIds.distinct().joinToString(",")
        val json = HttpJson.get(
            "https://api.coingecko.com/api/v3/simple/price?ids=$ids&vs_currencies=usd",
        )
        val root = JSONObject(json)
        val out = mutableMapOf<String, Double>()
        for (id in coinIds.distinct()) {
            val usd = root.optJSONObject(id)?.optDouble("usd", Double.NaN) ?: Double.NaN
            if (!usd.isNaN()) out[id] = usd
        }
        return out
    }

    private fun parseMarkets(json: String): List<TokenMarket>? = try {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    TokenMarket(
                        id = o.optString("id"),
                        symbol = o.optString("symbol").uppercase(),
                        name = o.optString("name"),
                        priceUsd = o.optDouble("current_price", 0.0),
                        marketCapUsd = o.optDouble("market_cap", 0.0),
                        volume24hUsd = o.optDouble("total_volume", 0.0),
                        change24hPct = o.optDouble("price_change_percentage_24h", 0.0),
                        rank = if (o.isNull("market_cap_rank")) null else o.optInt("market_cap_rank"),
                    ),
                )
            }
        }.filter { it.id.isNotEmpty() && it.priceUsd > 0.0 }
            .takeIf { it.isNotEmpty() }
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val PREFS = "solpulse_cache"
        private const val KEY_MARKETS_JSON = "markets_json"
        private const val KEY_MARKETS_AT = "markets_at"
        const val CACHE_TTL_MS = 5 * 60 * 1000L
        private const val MARKETS_URL =
            "https://api.coingecko.com/api/v3/coins/markets" +
                "?vs_currency=usd&category=solana-ecosystem&order=market_cap_desc" +
                "&per_page=50&page=1&sparkline=false&price_change_percentage=24h"

        /** Clearly-labelled fallback, shown only with a DEMO badge. */
        val DEMO_TOKENS = listOf(
            TokenMarket("solana", "SOL", "Solana", 172.40, 93_000_000_000.0, 3_400_000_000.0, 2.8, 5),
            TokenMarket("jupiter-exchange-solana", "JUP", "Jupiter", 0.512, 1_700_000_000.0, 120_000_000.0, -3.1, 82),
            TokenMarket("raydium", "RAY", "Raydium", 2.94, 780_000_000.0, 64_000_000.0, 5.6, 110),
            TokenMarket("pyth-network", "PYTH", "Pyth Network", 0.118, 560_000_000.0, 41_000_000.0, 1.9, 130),
            TokenMarket("jito-governance-token", "JTO", "Jito", 1.86, 480_000_000.0, 38_000_000.0, -1.4, 145),
            TokenMarket("bonk", "BONK", "Bonk", 0.0000214, 1_450_000_000.0, 210_000_000.0, 8.2, 95),
            TokenMarket("dogwifcoin", "WIF", "dogwifhat", 0.842, 840_000_000.0, 150_000_000.0, -6.3, 105),
            TokenMarket("render-token", "RENDER", "Render", 3.41, 1_760_000_000.0, 95_000_000.0, 4.1, 80),
        )
    }
}
