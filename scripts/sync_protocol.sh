#!/usr/bin/env bash
# 1) Обновляет ./protocol из C++ репо
# 2) Копирует DaemonProtocol.kt в app/src/main/java/com/daemon/protocol/
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="${DAEMON_PROTOCOL_SRC:-$ROOT/../plna_voice/protocol}"
DST="$ROOT/protocol"
APP_KT="$ROOT/app/src/main/java/com/daemon/protocol"

if [[ ! -d "$SRC" ]]; then
  echo "Не найден источник: $SRC"
  exit 1
fi

mkdir -p "$DST" "$APP_KT"
rsync -a --delete --exclude '.git' "$SRC/" "$DST/"
cp -f "$DST/kotlin/DaemonProtocol.kt" "$APP_KT/DaemonProtocol.kt"

echo "OK: protocol synced"
echo "  $SRC → $DST"
echo "  → $APP_KT/DaemonProtocol.kt"
cat "$DST/VERSION" | xargs echo "daemon_api_version"
cat "$DST/PROTOCOL_VERSION" | xargs echo "protocol_version"
