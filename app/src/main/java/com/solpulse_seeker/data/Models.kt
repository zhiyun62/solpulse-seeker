package com.solpulse_seeker.data

data class TokenMarket(
    val id: String,
    val symbol: String,
    val name: String,
    val priceUsd: Double,
    val marketCapUsd: Double,
    val volume24hUsd: Double,
    val change24hPct: Double,
    val rank: Int?,
)

enum class DataSource { LIVE, CACHED, DEMO }

data class MarketSnapshot(
    val tokens: List<TokenMarket>,
    val source: DataSource,
    val fetchedAtMillis: Long,
)

data class NetworkStats(
    val slot: Long,
    val epoch: Long,
    val epochProgressPct: Double,
    val tps: Double?,
)

enum class AlertDirection { ABOVE, BELOW }

data class PriceAlert(
    val id: Long,
    val coinId: String,
    val symbol: String,
    val direction: AlertDirection,
    val thresholdUsd: Double,
    val enabled: Boolean = true,
    val lastTriggeredAtMillis: Long = 0L,
) {
    fun isTriggered(priceUsd: Double): Boolean = when (direction) {
        AlertDirection.ABOVE -> priceUsd >= thresholdUsd
        AlertDirection.BELOW -> priceUsd <= thresholdUsd
    }
}
