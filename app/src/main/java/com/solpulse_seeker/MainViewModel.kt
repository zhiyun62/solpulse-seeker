package com.solpulse_seeker

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.funkatronics.encoders.Base58
import com.solpulse_seeker.alerts.AlertNotifier
import com.solpulse_seeker.alerts.PriceAlertWorker
import com.solpulse_seeker.data.AlertDirection
import com.solpulse_seeker.data.AlertStore
import com.solpulse_seeker.data.CoinGeckoClient
import com.solpulse_seeker.data.DataSource
import com.solpulse_seeker.data.MarketSnapshot
import com.solpulse_seeker.data.NetworkStats
import com.solpulse_seeker.data.PriceAlert
import com.solpulse_seeker.data.SolanaRpcClient
import com.solpulse_seeker.data.TokenMarket
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WalletUiState(
    val address: String? = null,
    val isLoading: Boolean = false,
    val message: String? = null,
    val solBalance: Double? = null,
)

data class MarketUiState(
    val isLoading: Boolean = true,
    val tokens: List<TokenMarket> = emptyList(),
    val source: DataSource = DataSource.DEMO,
    val fetchedAtMillis: Long = 0L,
    val network: NetworkStats? = null,
    val error: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val dialogs = SeekerConnectDialogState()

    // Seeker Connect (Mobile Wallet Adapter) identity. Replace the URI with
    // the app's own domain and host a Digital Asset Links file there so
    // wallets can verify the app identity before a production release:
    // https://docs.solanamobile.com/android-native/using_mobile_wallet_adapter
    // Chain is mainnet-beta so the connected address matches the market data
    // and RPC balance shown in the app. Signing is message-only: no
    // transaction is ever built, sent, or paid for.
    private val seekerConnect = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity("SolPulse Seeker", "https://zhiyun62.github.io", "favicon.ico"),
            chain = "solana:mainnet",
        ),
        MwaSeekerLink(application),
        SharedPreferencesAuthorizationCache(application),
        dialogs,
    )

    private val coinGecko = CoinGeckoClient(application)
    private val alertStore = AlertStore(application)

    private val _walletState = MutableStateFlow(WalletUiState())
    val walletState: StateFlow<WalletUiState> = _walletState.asStateFlow()

    private val _marketState = MutableStateFlow(MarketUiState())
    val marketState: StateFlow<MarketUiState> = _marketState.asStateFlow()

    private val _alerts = MutableStateFlow<List<PriceAlert>>(emptyList())
    val alerts: StateFlow<List<PriceAlert>> = _alerts.asStateFlow()

    init {
        seekerConnect.authorization
            .onEach { authorization ->
                val address = authorization?.accounts?.first()?.address
                _walletState.update { it.copy(address = address) }
                if (address != null) refreshBalance(address)
            }
            .launchIn(viewModelScope)
        viewModelScope.launch { seekerConnect.restore() }
        _alerts.value = alertStore.load()
        AlertNotifier.ensureChannel(application)
        PriceAlertWorker.schedule(application)
        refreshMarket(force = false)
    }

    // ---- Market ----

    fun refreshMarket(force: Boolean = true) {
        viewModelScope.launch {
            _marketState.update { it.copy(isLoading = true, error = null) }
            val snapshot: MarketSnapshot = withContext(Dispatchers.IO) {
                coinGecko.fetchSolanaMarkets(forceRefresh = force)
            }
            val network = withContext(Dispatchers.IO) { SolanaRpcClient.fetchNetworkStats() }
            _marketState.update {
                it.copy(
                    isLoading = false,
                    tokens = snapshot.tokens,
                    source = snapshot.source,
                    fetchedAtMillis = snapshot.fetchedAtMillis,
                    network = network ?: it.network,
                )
            }
            checkAlertsAgainst(snapshot.tokens)
        }
    }

    /** Immediate in-app alert check so crossing a threshold notifies at once. */
    private fun checkAlertsAgainst(tokens: List<TokenMarket>) {
        val byId = tokens.associateBy { it.id }
        val now = System.currentTimeMillis()
        var changed = false
        val updated = _alerts.value.map { alert ->
            val price = byId[alert.coinId]?.priceUsd
            if (alert.enabled && price != null && alert.isTriggered(price) &&
                now - alert.lastTriggeredAtMillis >= AlertStore.RENOTIFY_COOLDOWN_MS
            ) {
                AlertNotifier.notifyAlert(getApplication(), alert, price)
                changed = true
                alert.copy(lastTriggeredAtMillis = now)
            } else {
                alert
            }
        }
        if (changed) {
            _alerts.value = updated
            alertStore.save(updated)
        }
    }

    // ---- Alerts ----

    fun addAlert(token: TokenMarket, direction: AlertDirection, thresholdUsd: Double) {
        val alert = PriceAlert(
            id = System.currentTimeMillis(),
            coinId = token.id,
            symbol = token.symbol,
            direction = direction,
            thresholdUsd = thresholdUsd,
        )
        val updated = _alerts.value + alert
        _alerts.value = updated
        alertStore.save(updated)
        PriceAlertWorker.schedule(getApplication())
        checkAlertsAgainst(_marketState.value.tokens)
    }

    fun toggleAlert(id: Long, enabled: Boolean) {
        val updated = _alerts.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        _alerts.value = updated
        alertStore.save(updated)
    }

    fun deleteAlert(id: Long) {
        val updated = _alerts.value.filterNot { it.id == id }
        _alerts.value = updated
        alertStore.save(updated)
    }

    fun sendTestNotification() {
        AlertNotifier.notifyTest(getApplication())
    }

    // ---- Wallet (Seeker Connect / Mobile Wallet Adapter) ----

    fun connect(host: ComponentActivity) = host.lifecycleScope.launch {
        performWallet { seekerConnect.connect(host); null }
    }

    fun signMessage(host: ComponentActivity) = host.lifecycleScope.launch {
        performWallet {
            val address = checkNotNull(_walletState.value.address)
            val message = "SolPulse Seeker proof of wallet\n" +
                "Address: $address\n" +
                "Time: ${java.time.Instant.now()}\n" +
                "Signing this message is free and moves no funds."
            val signature = seekerConnect.signMessages(
                host,
                listOf(address),
                listOf(message.encodeToByteArray()),
            ).single()
            "Signed ✓\nSignature: ${Base58.encodeToString(signature)}"
        }
    }

    fun disconnect() = viewModelScope.launch {
        performWallet { seekerConnect.disconnect(); null }
        _walletState.update { it.copy(solBalance = null, message = null) }
    }

    private fun refreshBalance(address: String) {
        viewModelScope.launch {
            val balance = withContext(Dispatchers.IO) { SolanaRpcClient.fetchSolBalance(address) }
            _walletState.update { it.copy(solBalance = balance) }
        }
    }

    private suspend fun performWallet(action: suspend () -> String?) {
        _walletState.update { it.copy(isLoading = true, message = null) }
        try {
            val message = action()
            _walletState.update { it.copy(message = message) }
        } catch (e: SeekerConnectException) {
            _walletState.update { it.copy(message = "Wallet action failed: ${e.code}") }
        } catch (e: Exception) {
            _walletState.update { it.copy(message = "Wallet action failed: ${e.message}") }
        } finally {
            _walletState.update { it.copy(isLoading = false) }
        }
    }
}
