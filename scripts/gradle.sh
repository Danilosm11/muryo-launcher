#!/usr/bin/env bash
# Roda o Gradle num grupo próprio, com teto de memória: se faltar, morre só a compilação, e não quem a chamou.
set -euo pipefail
cd "$(dirname "$0")/.."
if command -v systemd-run >/dev/null && systemctl --user is-active -q default.target; then
    exec systemd-run --user --scope --quiet --collect -p MemoryMax=4500M -p MemorySwapMax=3G nice -n 10 ./gradlew "$@"
fi
exec ./gradlew "$@"
