# Deadman Switch

A small self-hosted check-in timer written in Rust. Create one owner account from the web dashboard, configure the Discord message and interval there, and manage the same dashboard from the Android app. If you miss a check-in, it sends one message to the configured Discord channel.

## Screenshots

**PC setup**

![Deadman Switch desktop dashboard](docs/screenshots/web-desktop.png)

**Tablet setup**

![Deadman Switch tablet dashboard](docs/screenshots/web-tablet.png)

**Mobile setup**

![Deadman Switch mobile dashboard](docs/screenshots/web-mobile.png)

**Android app connection screen**

![Deadman Switch Android app](docs/screenshots/android-app.png)

## Safety and delivery

This service cannot guarantee delivery. Keep a second check-in method and test with a short interval and a private destination. The first run starts the timer immediately. A successful send is recorded to disk and will not repeat unless reset.

Discord incoming webhooks post to a channel; they cannot open DMs to arbitrary people. Share the channel with intended recipients or use a bot with an explicit, opt-in recipient flow if direct messages are essential. Bots generally cannot initiate DMs with users who have not opened or authorized them. Telegram bots and Matrix clients can also send to opted-in chats or rooms through their APIs; Slack incoming webhooks post to configured channels. References: [Discord webhooks](https://discord.com/developers/docs/resources/webhook), [Telegram Bot API](https://core.telegram.org/bots/api), [Matrix Client-Server API](https://spec.matrix.org/latest/client-server-api/).

The owner password is stored as an Argon2id hash. Discord webhook settings and timer state are kept in the service data file, so keep that file private. The first person who can reach an unconfigured dashboard can create the owner account; keep the listener on localhost until setup is complete. Do not expose port 8787 publicly without HTTPS and network controls. For phone access, use a VPN with a trusted HTTPS endpoint or an HTTPS reverse proxy.

## Run from source

Requires the stable Rust toolchain (Rust 1.85+).

```sh
cp .env.example .env
set -a; . ./.env; set +a
cargo run --release
```

Open the dashboard at `http://127.0.0.1:8787/` and create the owner account. Set the Discord webhook, alert message, optional public image URL, and interval in the setup screen. Intervals accept values such as `720h`, `30 days`, or `4 weeks`.

The dashboard provides sign-in, timer reset, and settings. API sessions expire after seven days and are held in memory; sign in again after a service restart. Keep the listener bound to localhost and expose it only through a trusted VPN or HTTPS reverse proxy.

## Install on Ubuntu Server or Arch Linux

Run the matching installer as root from this checkout:

```sh
sudo ./install/ubuntu.sh
# or
sudo ./install/arch.sh
```

Each installer installs the stable Rust toolchain if needed, builds the release binary, and installs the systemd service. Start it:

```sh
sudo systemctl enable --now deadman-switch
```

The installers create a service user and private state directory. Open `http://127.0.0.1:8787/` on the server to create your owner account and configure the switch. For remote setup, use an SSH tunnel, for example `ssh -L 8787:127.0.0.1:8787 user@server`, then open `http://localhost:8787/` locally.

## Install on Windows

Download and run the [Windows x86_64 installer](https://github.com/PGInotFound0/deadman-switch/releases/download/v0.4.1/deadman-switch-setup-v0.4.1-windows-x86_64.exe) as Administrator. It bundles the app and registers a restartable Task Scheduler task. Open `http://localhost:8787/` to create the owner account and configure your Discord message and interval. The service data is stored under `%ProgramData%\Deadman Switch` with access limited to SYSTEM and local administrators.

## Android app

Open `android/` in Android Studio and build/install the app. Enter the server’s HTTPS address; the app opens the same dashboard for account creation, sign-in, check-ins, and settings. The Android app requires HTTPS.

The app can send local reminders while it is closed. Use the slider above the dashboard to choose Off or a repeat frequency from 1 hour to 7 days; it defaults to daily. Reminders repeat while the switch is active and stop at the deadline. Tap **Allow background reminders to run reliably** to ask Android to exempt the app from battery optimization; Android requires you to approve this system prompt. Reminder timing can still vary by device.

For a ready-to-install build, download the [Android debug APK from the v0.4.1 release](https://github.com/PGInotFound0/deadman-switch/releases/download/v0.4.1/deadman-switch-android-debug-v0.4.1.apk). It is debug-signed for direct installation and is not a Play Store build.
