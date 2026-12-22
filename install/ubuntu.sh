#!/usr/bin/env bash
set -euo pipefail
[[ $EUID -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }
ROOT=$(cd "$(dirname "$0")/.." && pwd)
if ! command -v rustup >/dev/null; then
  apt-get update && apt-get install -y curl build-essential pkg-config
  curl --proto '=https' --tlsv1.2 -sSf https://sh.rustup.rs | sh -s -- -y --profile minimal
fi
source "$HOME/.cargo/env"
(cd "$ROOT" && cargo build --locked --release)
BIN="$ROOT/target/release/deadman-switch"
id deadman-switch >/dev/null 2>&1 || useradd --system --home-dir /var/lib/deadman-switch --create-home --shell /usr/sbin/nologin deadman-switch
install -d -o root -g deadman-switch -m 0750 /etc/deadman-switch
install -d -o deadman-switch -g deadman-switch -m 0750 /var/lib/deadman-switch
install -o root -g root -m 0755 "$BIN" /usr/local/bin/deadman-switch
install -o root -g deadman-switch -m 0640 "$ROOT/install/deadman-switch.service" /etc/systemd/system/deadman-switch.service
[[ -e /etc/deadman-switch.env ]] || install -o root -g deadman-switch -m 0640 "$ROOT/.env.example" /etc/deadman-switch.env
systemctl daemon-reload
echo 'Installed. Start with: systemctl enable --now deadman-switch, then open http://127.0.0.1:8787/ to create the owner account.'
