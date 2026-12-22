#!/usr/bin/env bash
set -euo pipefail
[[ $EUID -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }
ROOT=$(cd "$(dirname "$0")/.." && pwd)
command -v go >/dev/null || { apt-get update && apt-get install -y golang-go; }
if [[ -x "$ROOT/deadman-switch" ]]; then BIN="$ROOT/deadman-switch"; else BIN=$(mktemp); trap 'rm -f "$BIN"' EXIT; (cd "$ROOT" && go build -o "$BIN" ./cmd/deadman); fi
id deadman-switch >/dev/null 2>&1 || useradd --system --home-dir /var/lib/deadman-switch --create-home --shell /usr/sbin/nologin deadman-switch
install -d -o root -g deadman-switch -m 0750 /etc/deadman-switch
install -d -o deadman-switch -g deadman-switch -m 0750 /var/lib/deadman-switch
install -o root -g root -m 0755 "$BIN" /usr/local/bin/deadman-switch
install -o root -g deadman-switch -m 0640 "$ROOT/install/deadman-switch.service" /etc/systemd/system/deadman-switch.service
[[ -e /etc/deadman-switch.env ]] || install -o root -g deadman-switch -m 0640 "$ROOT/.env.example" /etc/deadman-switch.env
systemctl daemon-reload
echo 'Installed. Edit /etc/deadman-switch.env, then run: systemctl enable --now deadman-switch'
