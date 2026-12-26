#!/usr/bin/env bash
# Two Ottos of one user side by side, in a new home with no Firebase: the second (`OTTO_INSTANCE=2`) keeps its files, its
# terminals and its agents to itself, and shares the build slot.
#   firebase/test/test-second.sh
set -uo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
(cd "$here/../.." && cargo build -q) || exit 1
BIN="$(cd "$here/../.." && pwd)/target/debug/otto"; WORK="$(cd "$(mktemp -d /tmp/otto2.XXXXXX)" && pwd -P)"; cd "$WORK" || exit 1
export BIN HOME="$WORK" TMUX_TMPDIR="$WORK" OTTO_VAULT="$WORK/vault" SHELL=/bin/sh OTTO_START_WAIT=10
export OTTO_CLAUDE="$WORK/claude.sh" OTTO_KEYCHAIN="$WORK/otto.keychain-db" OTTO_QUEUE_POLL=1
export HTTPS_PROXY=http://127.0.0.1:1 HTTP_PROXY=http://127.0.0.1:1 NO_PROXY=127.0.0.1 OTTO_NET_CHECK=http://127.0.0.1:1/
unset OTTO_INSTANCE OTTO_SOCKET OTTO_TMUX_SOCKET OTTO_IDLE_FILE OTTO_TASK OTTO_ROLE TMUX TMUX_PANE CLAUDE_CONFIG_DIR CLAUDE_CODE_SESSION_ID
unset CLAUDE_CODE_SESSION_ATTENDED FIREBASE_DATABASE_EMULATOR_HOST OTTO_SERVICE_ACCOUNT
one="$WORK/.config/otto"; two="$WORK/.config/otto-2"; fail=0
mkdir -p proj .claude-mine .claude-theirs "$one" "$two"
for account in mine theirs; do
  echo '{}' > .claude-$account/settings.json; echo '{"projects":{}}' > .claude-$account/.claude.json
done
echo '{"accounts":{"mine":"~/.claude-mine"}}' > "$one/daemon.json"; echo '{"accounts":{"theirs":"~/.claude-theirs"}}' > "$two/daemon.json"
if [ "$(uname)" = Darwin ]; then
  security create-keychain -p t "$OTTO_KEYCHAIN" && security unlock-keychain -p t "$OTTO_KEYCHAIN" && security set-keychain-settings "$OTTO_KEYCHAIN"
fi
# Claude Code, as far as the daemon sees it: its session starts, and its hook goes where its terminal says.
cat > claude.sh <<'SH'
#!/bin/sh
id="$(uuidgen | tr A-F a-f)"
echo '{"session_id":"'"$id"'","cwd":"'"$PWD"'","source":"startup"}' | "$BIN" hook SessionStart
echo "$id" > "$HOME/agent"; echo "$OTTO_INSTANCE" > "$HOME/ran-as"
exec cat
SH
chmod +x claude.sh
"$BIN" daemon > one.log 2>&1 & first=$!
OTTO_INSTANCE=2 "$BIN" daemon > two.log 2>&1 & second=$!
trap 'kill $first $second 2>/dev/null; for s in "$WORK"/tmux-*/*; do tmux -S "$s" kill-server 2>/dev/null; done; cd /; [ $fail = 0 ] && rm -rf "$WORK" || echo "kept: $WORK"' EXIT
for _ in $(seq 100); do [ -S "$one/daemon.sock" ] && [ -S "$two/daemon.sock" ] && break; sleep 0.1; done

expect() { if [[ "$2" == *"$3"* ]]; then echo "ok   $1"; else echo "FAIL $1: got '$2', want '$3'"; fail=1; fi; }
ask() { python3 - "$1" "$2" "$3" <<'PY'
import signal, socket, sys
signal.signal(signal.SIGALRM, lambda *_: (print("nothing in 20 s"), sys.exit())); signal.alarm(20)
c = socket.socket(socket.AF_UNIX); c.connect(sys.argv[1] + "/daemon.sock"); c.sendall((sys.argv[2] + "\n").encode())
for line in c.makefile():
    if sys.argv[3] in line:
        print(line.strip()); break
PY
}
expect "both run, each with an id of its own" "$([ "$(cat "$one/mac-id")" != "$(cat "$two/mac-id")" ] && echo apart)" "apart"

started="$(ask "$two" '{"op":"command","name":"agentStart","args":{"account":"theirs","path":"'"$WORK"'/proj","message":"Write the tests"}}' '"reply"')"
for _ in $(seq 100); do [ -s ran-as ] && break; sleep 0.1; done
agent="$(cat agent 2>/dev/null)"; agent="${agent:-no agent}"
expect "the second opens an agent" "$started" '"reply":"done"'
expect "in a terminal that says whose it is" "$(cat ran-as 2>/dev/null)" "2"
expect "of a server of its own" "$(ls tmux-*/)" "otto-2"
sleep 6
expect "the second has the agent" "$(cat "$two/sessions.json")" "$agent"
expect "the first does not" "$(grep -c "$agent" "$one/sessions.json" 2>/dev/null || true)" "0"

"$BIN" queue -- sleep 4 & held=$!
sleep 1
waited="$(OTTO_INSTANCE=2 "$BIN" queue -- echo built 2>&1)"; wait $held
expect "one build at a time between them" "$waited" "waiting"
expect "and the second's runs after" "$waited" "built"

expect "a name that is no name is refused" "$(OTTO_INSTANCE=../x "$BIN" leases 2>&1)" "small letters and digits"
echo '{}' > "$two/daemon.json"
expect "it is not installed without accounts of its own" "$(OTTO_INSTANCE=2 "$BIN" install --dry-run 2>&1)" "only in the accounts named for it"
echo '{"accounts":{"theirs":"~/.claude-theirs"}}' > "$two/daemon.json"
installed="$(OTTO_INSTANCE=2 "$BIN" install --dry-run 2>&1)"
expect "its service is its own" "$installed" "otto-2"
expect "the first's account is left alone" "$(grep -c claude-mine <<< "$installed" || true)" "0"
exit $fail
