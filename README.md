# Deadman Switch

A small self-hosted check-in timer written in Rust. If you miss a check-in, it sends one message to a Discord channel through an incoming webhook. Reset it from the included Android app or the responsive browser dashboard served by the same process.

## Screenshots

**PC dashboard**

![Deadman Switch desktop dashboard](docs/screenshots/web-desktop.png)

**Tablet dashboard**

![Deadman Switch tablet dashboard](docs/screenshots/web-tablet.png)

**Mobile dashboard**

![Deadman Switch mobile dashboard](docs/screenshots/web-mobile.png)

**Android app**

![Deadman Switch Android app](docs/screenshots/android-app.png)

## Safety and delivery

This service cannot guarantee delivery. Keep a second check-in method and test with a short interval and a private destination. The first run starts the timer immediately. A successful send is recorded to disk and will not repeat unless reset.

Discord incoming webhooks post to a channel; they cannot open DMs to arbitrary people. Share the channel with intended recipients or use a bot with an explicit, opt-in recipient flow if direct messages are essential. Bots generally cannot initiate DMs with users who have not opened or authorized them. Telegram bots and Matrix clients can also send to opted-in chats or rooms through their APIs; Slack incoming webhooks post to configured channels. References: [Discord webhooks](https://discord.com/developers/docs/resources/webhook), [Telegram Bot API](https://core.telegram.org/bots/api), [Matrix Client-Server API](https://spec.matrix.org/latest/client-server-api/).

The Discord webhook and reset token are secrets. Store them only in the service environment file with owner-only permissions. Do not expose port 8787 publicly without HTTPS and network controls. For phone access, use a VPN such as WireGuard/Tailscale or an HTTPS reverse proxy. The reset token is a bearer credential: anyone who gets it can postpone the alert.

## Run from source

Requires the stable Rust toolchain (Rust 1.85+).

```sh
cp .env.example .env
# Set a random DMS_RESET_TOKEN and Discord webhook URL.
set -a; . ./.env; set +a
cargo run --release
```

`DMS_INTERVAL` accepts human-readable durations such as `720h`, `30 days`, or `4 weeks`. `DMS_MEDIA_URL` is optional and should be a public image URL; Discord renders it as an embed image. The custom message is `DMS_MESSAGE`.

The dashboard is at `/`. The API is `POST /api/reset` with `Authorization: Bearer <DMS_RESET_TOKEN>`; `POST /reset` remains available for compatibility. `GET /api/status` supplies countdown data to the dashboard. Keep the listener bound to localhost and expose it only through a trusted VPN or HTTPS reverse proxy.

## Install on Ubuntu Server or Arch Linux

Run the matching installer as root from this checkout:

```sh
sudo ./install/ubuntu.sh
# or
sudo ./install/arch.sh
```

Each installer installs the stable Rust toolchain if needed, builds the release binary, and installs the systemd service. Then edit `/etc/deadman-switch.env` with values from `.env.example`, protect it, and start the service:

```sh
sudo chmod 600 /etc/deadman-switch.env
sudo systemctl enable --now deadman-switch
```

The installers create a service user and state directory. The environment file is created with placeholder values, so replace those before starting.

## Install on Windows

Open PowerShell as Administrator and run the [Windows installer](https://github.com/PGInotFound0/deadman-switch/releases/download/v0.2.1/deadman-switch-windows-installer.ps1). It downloads the Windows x86_64 binary, prompts for the reset token, Discord webhook, message, and interval, then registers a restartable Task Scheduler task. The configuration is stored under `%ProgramData%\Deadman Switch` with access limited to SYSTEM and local administrators. The dashboard listens on `http://localhost:8787/`.

```powershell
irm https://github.com/PGInotFound0/deadman-switch/releases/download/v0.2.1/deadman-switch-windows-installer.ps1 | iex
```

## Android app

Open `android/` in Android Studio and build/install the app. Enter the server base URL and reset token. Use HTTPS. The app saves both values in its private app preferences and sends them only to the configured server.

For a ready-to-install build, download the [Android debug APK from the v0.2.1 release](https://github.com/PGInotFound0/deadman-switch/releases/download/v0.2.1/deadman-switch-android-debug-v0.2.1.apk). It is debug-signed for direct installation and is not a Play Store build.
