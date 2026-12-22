#!/usr/bin/env bash
# Builds otto and runs the daemon cases against the Realtime Database emulator (needs Java 21+).
#   firebase/test/test-daemon.sh
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
(cd "$here/../.." && cargo build -q)
work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT
cp "$here/../database.rules.json" "$work/rules.json"
cat > "$work/firebase.json" <<JSON
{ "database": { "rules": "rules.json" }, "emulators": { "database": { "port": 9411 }, "ui": { "enabled": false } } }
JSON
cd "$work" && firebase emulators:exec --only database --project demo-otto --config firebase.json \
  "bash '$here/daemon-cases.sh' '$here/../../target/debug/otto' '$work'" 2>&1 | grep -E '^(ok|FAIL)|^--- |^20|Error'
