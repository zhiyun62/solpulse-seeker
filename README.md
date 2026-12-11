# SolPulse Seeker

**The Solana ecosystem pulse, native on Seeker.** A native Android app
(Kotlin + Jetpack Compose) that shows live Solana-ecosystem market data from
CoinGecko, watches prices with on-device background alerts and local
notifications, reads Solana mainnet state over public RPC, and connects to
your wallet with Seeker Connect (Mobile Wallet Adapter) to sign a free
proof-of-wallet message — no transaction, no fees, no funds move.

Built for the CoinGecko × Superteam **Long Tail — Seeker Mobile** track.

## Install the APK

- **GitHub Release (stable link):** <https://github.com/zhiyun62/solpulse-seeker/releases/download/v1.0/solpulse-seeker-debug.apk>
  (attached as `solpulse-seeker-debug.apk`; debug-signed for sideloading on
  Seeker or an emulator — enable "install unknown apps" for your browser /
  file manager if Android asks)
- Or grab the latest CI artifact: repo → **Actions → Build APK →**
  `solpulse-seeker-debug-apk`.

## Screenshots

> Mockup renders of the real UI layout with demo data (labelled as such);
> replace with device captures when recording the demo video.

![Market](screenshots/1-market.png)
![Price alerts](screenshots/2-alerts.png)
![Seeker wallet connect](screenshots/3-wallet.png)

## Features

- **Market tab** — top 50 Solana-ecosystem tokens by market cap (price,
  24h change, market cap, volume), SOL hero card, top gainers/losers, and a
  Solana network panel (slot, epoch progress, TPS). A badge always shows
  whether data is **Live**, **Cached**, or **Demo** (API unreachable) —
  demo data is never shown silently.
- **Alerts tab (phone-only)** — pick a token, direction (rises above /
  falls below) and a USD threshold. Checks run **on the device** about
  every 15 minutes via WorkManager and post a **local notification** when
  the threshold is crossed (1-hour cooldown per alert). No account, no
  server, no push service. Includes a test-notification button.
- **Wallet tab** — Seeker Connect button, connected address, live SOL
  balance from mainnet RPC, one-tap **sign proof-of-wallet message**
  (timestamped, free, moves no funds), and disconnect. On an emulator the
  **Fake Wallet** app handles the identical Mobile Wallet Adapter flow.

## How Coingecko API is used

CoinGecko is the market-data core of the app:

- `GET /api/v3/coins/markets?vs_currency=usd&category=solana-ecosystem&order=market_cap_desc&per_page=50&price_change_percentage=24h`
  drives the Market tab: SOL hero card, gainers/losers ranking, and the
  full ecosystem list.
- `GET /api/v3/simple/price?ids=…&vs_currencies=usd` is what the
  background alert worker polls for watched coins before posting a local
  notification.

**No API key is embedded in the APK, this repo, or the submission** —
anything shipped inside an APK can be extracted, so a key must never live
in a mobile client. This build uses CoinGecko's keyless public endpoints
with a 5-minute on-device cache and honest Live/Cached/Demo labelling. For
a production keyed plan, the required architecture is a **backend proxy**:
the proxy holds the CoinGecko API key server-side, the app calls the proxy
(see `.env.example`, `COINGECKO_PROXY_BASE_URL`), and rate limits / plan
features are enforced there.

Market data by [CoinGecko](https://www.coingecko.com) — attribution is
shown in the app UI and in alert notifications. Not financial advice.

## How Solana Mobile is used

- **Seeker Connect (`com.solanamobile:seeker-connect` 0.2.0 + Compose UI)**
  on top of **Mobile Wallet Adapter**: `connect()` authorizes the app with
  the Seeker wallet (or Fake Wallet on an emulator), authorization is
  cached and restored on launch, `signMessages()` signs the
  proof-of-wallet message, and `disconnect()` deauthorizes. The connect
  button and dialogs are the official `SeekerConnectButton` /
  `SeekerConnectDialogs` composables.
- Chain is `solana:mainnet` so the connected address matches the
  market data and balance shown. Signing is **message-only** — the app
  never builds, sends, or pays for a transaction.
- **Solana JSON-RPC (read-only, public endpoint):** `getEpochInfo` and
  `getRecentPerformanceSamples` for the network panel, `getBalance` for
  the connected wallet's SOL balance. No wallet connection or signing is
  involved in these reads.
- **Phone-native capabilities:** WorkManager periodic background checks,
  local notifications (with the Android 13+ `POST_NOTIFICATIONS` runtime
  permission), and on-device persistence for alerts and market cache.

> Identity note: before a production release, point the Seeker Connect
> `DappIdentity` URI at a domain you control and host a Digital Asset
> Links file there so wallets can verify the app identity.

## Setup

Requirements: JDK 21, Android SDK platform 37 / build-tools 37. The
project was scaffolded with the official template:

```bash
npx solana-mobile@latest create solpulse-seeker --template kotlin-compose-minimal
```

Build and install:

```bash
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

No `.env` values are required to build or run (see `.env.example`).
**CI:** `.github/workflows/build-apk.yml` builds the debug APK on every
push to `main` (uploaded as a workflow artifact) and attaches it to a
GitHub Release when a `v*` tag is pushed — that Release asset is the
install link above.

Try the wallet flow without a Seeker: install the Solana Mobile **Fake
Wallet** on an emulator, open SolPulse → Wallet → Connect, approve in
Fake Wallet, then sign the proof-of-wallet message.

## Project structure

```
app/src/main/java/com/solpulse_seeker/
  MainActivity.kt        Compose UI: Market / Alerts / Wallet tabs
  MainViewModel.kt       Seeker Connect + market + alerts state
  data/CoinGeckoClient.kt  CoinGecko public API, cache, demo fallback
  data/SolanaRpcClient.kt  Read-only mainnet RPC (epoch/TPS/balance)
  data/AlertStore.kt       On-device alert persistence
  alerts/PriceAlertWorker.kt  WorkManager background price checks
  alerts/AlertNotifier.kt     Local notifications
.github/workflows/build-apk.yml  Cloud APK build + Release upload
```

## Disclosure

Built during the hackathon as a new, separate project for the Seeker
Mobile track (distinct from our AI Agents, Analytics, Consumer and
Trading entries). AI tools assisted with code and materials; the app,
data flow and wallet flow described above are as implemented in this repo.
Screenshots in this README are labelled mockup renders with demo data,
to be replaced by device captures.
