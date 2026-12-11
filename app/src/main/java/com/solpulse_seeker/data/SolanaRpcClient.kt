package com.solpulse_seeker.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Read-only Solana mainnet JSON-RPC (public endpoint, no keys, no signing).
 * Used for the network panel and to show the connected wallet's SOL balance.
 */
object SolanaRpcClient {

    private const val RPC_URL = "https://api.mainnet-beta.solana.com"

    /** Blocking; call from Dispatchers.IO. Null on any failure. */
    fun fetchNetworkStats(): NetworkStats? = try {
        val epoch = rpc("getEpochInfo", JSONArray())
        val slot = epoch.optLong("absoluteSlot")
        val epochNo = epoch.optLong("epoch")
        val slotIndex = epoch.optLong("slotIndex")
        val slotsInEpoch = epoch.optLong("slotsInEpoch").coerceAtLeast(1)
        val samples = rpcArray("getRecentPerformanceSamples", JSONArray().put(5))
        var tps: Double? = null
        if (samples.length() > 0) {
            var tx = 0L
            var secs = 0L
            for (i in 0 until samples.length()) {
                val s = samples.getJSONObject(i)
                tx += s.optLong("numTransactions")
                secs += s.optLong("samplePeriodSecs")
            }
            if (secs > 0) tps = tx.toDouble() / secs.toDouble()
        }
        NetworkStats(
            slot = slot,
            epoch = epochNo,
            epochProgressPct = slotIndex * 100.0 / slotsInEpoch,
            tps = tps,
        )
    } catch (e: Exception) {
        null
    }

    /** Blocking; call from Dispatchers.IO. SOL balance or null on failure. */
    fun fetchSolBalance(address: String): Double? = try {
        val params = JSONArray().put(address).put(JSONObject().put("commitment", "confirmed"))
        val result = rpc("getBalance", params)
        result.optLong("value", -1L).takeIf { it >= 0 }?.div(1_000_000_000.0)
    } catch (e: Exception) {
        null
    }

    private fun rpc(method: String, params: JSONArray): JSONObject {
        val body = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 1)
            .put("method", method)
            .put("params", params)
            .toString()
        val root = JSONObject(HttpJson.postJson(RPC_URL, body))
        return root.getJSONObject("result")
    }

    private fun rpcArray(method: String, params: JSONArray): JSONArray {
        val body = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 1)
            .put("method", method)
            .put("params", params)
            .toString()
        val root = JSONObject(HttpJson.postJson(RPC_URL, body))
        return root.getJSONArray("result")
    }
}
