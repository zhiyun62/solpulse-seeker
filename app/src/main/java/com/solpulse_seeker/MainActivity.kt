package com.solpulse_seeker

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.solpulse_seeker.alerts.AlertNotifier
import com.solpulse_seeker.data.AlertDirection
import com.solpulse_seeker.data.DataSource
import com.solpulse_seeker.data.PriceAlert
import com.solpulse_seeker.data.TokenMarket
import com.solpulse_seeker.ui.theme.SolpulseSeekerTheme
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SolpulseSeekerTheme {
                val viewModel: MainViewModel = viewModel()
                val wallet by viewModel.walletState.collectAsStateWithLifecycle()
                val market by viewModel.marketState.collectAsStateWithLifecycle()
                val alerts by viewModel.alerts.collectAsStateWithLifecycle()
                var tab by remember { mutableIntStateOf(0) }

                RequestNotificationPermission()

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = tab == 0,
                                onClick = { tab = 0 },
                                icon = { Text("📈") },
                                label = { Text("Market") },
                            )
                            NavigationBarItem(
                                selected = tab == 1,
                                onClick = { tab = 1 },
                                icon = { Text("🔔") },
                                label = { Text("Alerts") },
                            )
                            NavigationBarItem(
                                selected = tab == 2,
                                onClick = { tab = 2 },
                                icon = { Text("👛") },
                                label = { Text("Wallet") },
                            )
                        }
                    },
                ) { innerPadding ->
                    Box(Modifier.padding(innerPadding).fillMaxSize()) {
                        when (tab) {
                            0 -> MarketScreen(market, onRefresh = { viewModel.refreshMarket(true) })
                            1 -> AlertsScreen(
                                tokens = market.tokens,
                                alerts = alerts,
                                onAdd = viewModel::addAlert,
                                onToggle = viewModel::toggleAlert,
                                onDelete = viewModel::deleteAlert,
                                onTestNotification = viewModel::sendTestNotification,
                            )
                            else -> WalletScreen(
                                state = wallet,
                                onConnect = { viewModel.connect(this@MainActivity) },
                                onSignMessage = { viewModel.signMessage(this@MainActivity) },
                                onDisconnect = { viewModel.disconnect() },
                            )
                        }
                    }
                }
                SeekerConnectDialogs(viewModel.dialogs)
            }
        }
    }
}

@Composable
private fun RequestNotificationPermission() {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* result reflected by AlertNotifier.hasPermission checks */ }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !AlertNotifier.hasPermission(context)) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

// ---------------- Market ----------------

@Composable
fun MarketScreen(state: MarketUiState, onRefresh: () -> Unit) {
    val gainers = state.tokens.filter { it.marketCapUsd >= 1_000_000 }
        .sortedByDescending { it.change24hPct }.take(5)
    val losers = state.tokens.filter { it.marketCapUsd >= 1_000_000 }
        .sortedBy { it.change24hPct }.take(5)
    val sol = state.tokens.firstOrNull { it.id == "solana" }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("SolPulse Seeker", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "Solana ecosystem pulse, on your Seeker.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                DataBadge(state.source)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onRefresh, enabled = !state.isLoading) {
                    Text(if (state.isLoading) "Refreshing…" else "↻ Refresh")
                }
            }
            if (state.fetchedAtMillis > 0) {
                Text(
                    "Updated ${formatTime(state.fetchedAtMillis)} · Data by CoinGecko",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.isLoading && state.tokens.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }

        sol?.let { token ->
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("SOL · Solana", style = MaterialTheme.typography.titleMedium)
                        Text(
                            AlertNotifier.formatUsd(token.priceUsd),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        ChangeText(token.change24hPct, suffix = " (24h)")
                        Text(
                            "Market cap ${compactUsd(token.marketCapUsd)} · Volume ${compactUsd(token.volume24hUsd)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        state.network?.let { net ->
            item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Solana network (mainnet RPC)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Slot ${"%,d".format(net.slot)} · Epoch ${net.epoch} " +
                                "(${"%.1f".format(net.epochProgressPct)}% through)" +
                                (net.tps?.let { " · ~${"%,.0f".format(it)} TPS" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        if (gainers.isNotEmpty()) {
            item { SectionTitle("Top gainers (24h)") }
            items(gainers, key = { "g-${it.id}" }) { TokenRow(it) }
            item { SectionTitle("Top losers (24h)") }
            items(losers, key = { "l-${it.id}" }) { TokenRow(it) }
            item { SectionTitle("Solana ecosystem by market cap") }
            items(state.tokens, key = { it.id }) { TokenRow(it) }
        }

        item {
            HorizontalDivider()
            Text(
                "Market data by CoinGecko (api.coingecko.com). " +
                    if (state.source == DataSource.DEMO) {
                        "You are seeing clearly-labelled demo data because the live API was unreachable. "
                    } else {
                        ""
                    } +
                    "Not financial advice.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun DataBadge(source: DataSource) {
    val (label, color) = when (source) {
        DataSource.LIVE -> "● Live · CoinGecko" to Color(0xFF1B8A4B)
        DataSource.CACHED -> "● Cached · CoinGecko" to Color(0xFFB7791F)
        DataSource.DEMO -> "● Demo data (API unreachable)" to Color(0xFFB3261E)
    }
    Text(label, color = color, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun TokenRow(token: TokenMarket) {
    Card {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${token.symbol} · ${token.name}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Mcap ${compactUsd(token.marketCapUsd)} · Vol ${compactUsd(token.volume24hUsd)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(AlertNotifier.formatUsd(token.priceUsd), style = MaterialTheme.typography.bodyLarge)
                ChangeText(token.change24hPct)
            }
        }
    }
}

@Composable
private fun ChangeText(pct: Double, suffix: String = "") {
    val up = pct >= 0
    Text(
        text = "${if (up) "▲" else "▼"} ${"%.2f".format(kotlin.math.abs(pct))}%$suffix",
        color = if (up) Color(0xFF1B8A4B) else Color(0xFFB3261E),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
    )
}

// ---------------- Alerts ----------------

@Composable
fun AlertsScreen(
    tokens: List<TokenMarket>,
    alerts: List<PriceAlert>,
    onAdd: (TokenMarket, AlertDirection, Double) -> Unit,
    onToggle: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onTestNotification: () -> Unit,
) {
    var selected by remember(tokens) { mutableStateOf(tokens.firstOrNull()) }
    var direction by remember { mutableStateOf(AlertDirection.ABOVE) }
    var thresholdText by remember(selected) {
        mutableStateOf(selected?.let { trimNumber(it.priceUsd) } ?: "")
    }
    val threshold = thresholdText.toDoubleOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Price alerts", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "Phone-only: checks run on this device about every 15 minutes " +
                    "(WorkManager) and post a local notification. No account, no server.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onTestNotification) { Text("Send test notification") }
        }

        item { SectionTitle("New alert") }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tokens.take(15), key = { it.id }) { token ->
                    FilterChip(
                        selected = selected?.id == token.id,
                        onClick = { selected = token },
                        label = { Text(token.symbol) },
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = direction == AlertDirection.ABOVE,
                    onClick = { direction = AlertDirection.ABOVE },
                    label = { Text("Rises above") },
                )
                FilterChip(
                    selected = direction == AlertDirection.BELOW,
                    onClick = { direction = AlertDirection.BELOW },
                    label = { Text("Falls below") },
                )
            }
        }
        item {
            OutlinedTextField(
                value = thresholdText,
                onValueChange = { thresholdText = it },
                label = { Text("Threshold (USD)") },
                supportingText = {
                    selected?.let { Text("Current: ${AlertNotifier.formatUsd(it.priceUsd)}") }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Button(
                onClick = {
                    val token = selected
                    if (token != null && threshold != null && threshold > 0) {
                        onAdd(token, direction, threshold)
                    }
                },
                enabled = selected != null && threshold != null && threshold > 0,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Add alert") }
        }

        item { SectionTitle("Your alerts (${alerts.size})") }
        if (alerts.isEmpty()) {
            item {
                Text(
                    "No alerts yet. Pick a token above to create one.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(alerts, key = { it.id }) { alert ->
            Card {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${alert.symbol} ${if (alert.direction == AlertDirection.ABOVE) "≥" else "≤"} " +
                                AlertNotifier.formatUsd(alert.thresholdUsd),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (alert.lastTriggeredAtMillis > 0) {
                            Text(
                                "Last notified ${formatTime(alert.lastTriggeredAtMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(checked = alert.enabled, onCheckedChange = { onToggle(alert.id, it) })
                    TextButton(onClick = { onDelete(alert.id) }) { Text("Delete") }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

// ---------------- Wallet ----------------

@Composable
fun WalletScreen(
    state: WalletUiState,
    onConnect: () -> Unit,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Seeker wallet",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            "Connect with Seeker Connect (Mobile Wallet Adapter) and sign a " +
                "free proof-of-wallet message. No transaction, no fees, no funds move. " +
                "On an emulator, the Fake Wallet app handles the same flow.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (state.address == null) {
            SeekerConnectButton(onClick = onConnect, enabled = !state.isLoading)
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Connected", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${state.address.take(6)}…${state.address.takeLast(6)}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        state.solBalance?.let { "Balance: ${"%.4f".format(it)} SOL (mainnet RPC)" }
                            ?: "Balance: loading…",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Button(onClick = onSignMessage, enabled = !state.isLoading) {
                Text("Sign proof-of-wallet message")
            }
            OutlinedButton(onClick = onDisconnect, enabled = !state.isLoading) {
                Text("Disconnect")
            }
        }
        if (state.isLoading) CircularProgressIndicator()
        state.message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

// ---------------- helpers ----------------

private fun compactUsd(value: Double): String = when {
    value >= 1e12 -> "$${"%.2f".format(value / 1e12)}T"
    value >= 1e9 -> "$${"%.2f".format(value / 1e9)}B"
    value >= 1e6 -> "$${"%.1f".format(value / 1e6)}M"
    value >= 1e3 -> "$${"%.1f".format(value / 1e3)}K"
    else -> AlertNotifier.formatUsd(value)
}

private fun formatTime(millis: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(millis))

private fun trimNumber(value: Double): String =
    if (value >= 1) "%.2f".format(value) else "%.6f".format(value).trimEnd('0').trimEnd('.')
