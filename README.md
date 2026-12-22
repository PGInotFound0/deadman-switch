# Deadman Switch

A small self-hosted check-in timer. If you do not reset it before the configured interval, it sends one message to a Discord channel through an incoming webhook. A minimal Android app can reset the timer.

## Safety and delivery

This service is not an emergency service and cannot guarantee delivery. Keep a second check-in method and test your setup with a short interval and a private destination. The first run starts the timer immediately. A successful send is recorded to disk and will not repeat unless reset.

Discord incoming webhooks post to a channel; they cannot open DMs to arbitrary people. Share the channel with intended recipients or use a Discord bot with an explicit, opt-in recipient flow if direct messages are essential. Bots generally cannot initiate DMs with users who have not opened/authorized the bot. Telegram bots and Matrix clients can also send to opted-in chats/rooms through their respective APIs; Slack incoming webhooks post to configured channels. A future adapter can implement the same delivery step. Official references: [Discord webhooks](https://discord.com/developers/docs/resources/webhook), [Telegram Bot API](https://core.telegram.org/bots/api), [Matrix Client-Server API](https://spec.matrix.org/latest/client-server-api/).

The Discord webhook and reset token are secrets. Store them only in the service environment file with owner-only permissions. Do not expose port 8787 publicly without HTTPS and network controls. For phone access, put the service behind a VPN such as WireGuard/Tailscale or an HTTPS reverse proxy. The reset token is a bearer credential: anyone who gets it can postpone the alert.

## Run from source

Requires Go 1.22+.

```sh
cp .env.example .env
# Edit .env and set a random DMS_RESET_TOKEN and Discord webhook URL.
set -a; . ./.env; set +a
go run ./cmd/deadman
```

`DMS_INTERVAL` accepts Go durations such as `720h` (30 days). `DMS_MEDIA_URL` is optional and should be a public image URL; Discord renders it as an embed image. Custom message text is `DMS_MESSAGE`.

The API is `POST /reset` with `Authorization: Bearer <DMS_RESET_TOKEN>`. `GET /health` checks that the process is responding. Keep the listener bound to localhost and expose it only through a trusted VPN/reverse proxy.

## Install on Ubuntu Server or Arch Linux

Build on the target server (or copy a Linux binary named `deadman-switch` into this directory), then run the matching installer as root from this checkout:

```sh
sudo ./install/ubuntu.sh
# or
sudo ./install/arch.sh
```

The installer creates a system user and systemd service. Then create `/etc/deadman-switch.env` with values from `.env.example`, set mode 600, and start the service:

```sh
sudo chmod 600 /etc/deadman-switch.env
sudo systemctl enable --now deadman-switch
```

The service starts without secrets configured but exits with a clear error until the env file is populated.

## Android app

Open `android/` in Android Studio and build/install the app. Enter your reachable server base URL and the reset token. Use HTTPS. The app stores both values in its private app preferences; it does not send them anywhere except the configured server. App source is intentionally minimal and has no third-party dependencies.
