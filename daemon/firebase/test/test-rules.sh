#!/usr/bin/env bash
# Runs the rule cases against a rules file in the Realtime Database emulator (needs Java 21+).
#   firebase/test/test-rules.sh [rules.json]     default: firebase/database.rules.json
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
rules="$(cd "$(dirname "${1:-$here/../database.rules.json}")" && pwd)/$(basename "${1:-database.rules.json}")"
work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT
cp "$rules" "$work/rules.json"
cat > "$work/firebase.json" <<JSON
{ "database": { "rules": "rules.json" }, "emulators": { "database": { "port": 9411 }, "ui": { "enabled": false } } }
JSON
cd "$work" && firebase emulators:exec --only database --project demo-otto --config firebase.json \
  "bash '$here/cases.sh'" 2>&1 | grep -E '^(ok|FAIL)|Error'
