#!/usr/bin/env bash
# Builds otto and runs the daemon on a computer with no Firebase: no key, no network, a new home. What the desktop
# needs works all the same — sessions, a permission asked and answered, an agent opened, moved to another account and
# closed — and what needs a phone says so.
#   firebase/test/test-alone.sh
set -uo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
(cd "$here/../.." && cargo build -q) || exit 1
BIN="$(cd "$here/../.." && pwd)/target/debug/otto"; WORK="$(mktemp -d)"; cd "$WORK" || exit 1
export HOME="$WORK" OTTO_SOCKET="$WORK/daemon.sock" OTTO_IDLE_FILE="$WORK/idle" OTTO_START_WAIT=10 OTTO_VAULT="$WORK/vault"
export OTTO_TMUX_SOCKET="$WORK/tmux.sock" OTTO_CLAUDE="$WORK/claude.py" SHELL=/bin/zsh OTTO_KEYCHAIN="$WORK/otto.keychain-db"
# Nothing on the network answers, a proxy included: whatever is asked of Google fails.
export HTTPS_PROXY=http://127.0.0.1:1 HTTP_PROXY=http://127.0.0.1:1 NO_PROXY=127.0.0.1 OTTO_NET_CHECK=http://127.0.0.1:1/
unset CLAUDE_CODE_SESSION_ATTENDED OTTO_TASK OTTO_ROLE TMUX TMUX_PANE FIREBASE_DATABASE_EMULATOR_HOST OTTO_SERVICE_ACCOUNT
echo 0 > idle; touch .zshrc; mkdir -p .claude-one .claude-two proj; fail=0
for alias in one two; do
  echo '{}' > .claude-$alias/settings.json
  echo '{"oauthAccount":{"accountUuid":"acc-'$alias'"},"projects":{}}' > .claude-$alias/.claude.json
done
if [ "$(uname)" = Darwin ]; then
  security create-keychain -p t "$OTTO_KEYCHAIN" && security unlock-keychain -p t "$OTTO_KEYCHAIN" && security set-keychain-settings "$OTTO_KEYCHAIN"
fi
# Claude Code, as far as the daemon sees it: it reports itself, shows a prompt, and answers each line with a turn.
cat > claude.py <<'PY'
#!/usr/bin/env python3
import json, os, subprocess, sys, uuid
home, args = os.environ["HOME"], sys.argv[1:]
session = args[args.index("--session-id") + 1] if "--session-id" in args else str(uuid.uuid4())
open(home + "/started.txt", "a").write(session + " " + os.environ.get("CLAUDE_CONFIG_DIR", "") + " " + " ".join(args) + "\n")
transcript = f"{home}/{session}.jsonl"
def hook(event, **more):
    said = {"session_id": session, "cwd": os.getcwd(), "transcript_path": transcript, "hook_event_name": event, **more}
    subprocess.run([os.environ["BIN"], "hook", event], input=json.dumps(said).encode(), stdout=subprocess.DEVNULL, env={**os.environ, "CLAUDE_CODE_SESSION_ATTENDED": "1"})
def write(kind, content):
    open(transcript, "a").write(json.dumps({"type": kind, "uuid": os.urandom(4).hex(), "timestamp": "2026-12-20T08:00:00Z", "message": {"role": kind, "content": content, "stop_reason": "end_turn"}}) + "\n")
def turn(text):
    hook("UserPromptSubmit", prompt=text)
    write("user", text); write("assistant", [{"type": "text", "text": "Done: " + text[:40]}])
    hook("Stop", last_assistant_message="Done: " + text[:40])
def prompt():
    print("\u2500" * 40 + "\n\u276f \n" + "\u2500" * 40, flush=True)
hook("SessionStart", source="startup")
prompt()
# The first message is the last argument, unless that is an option's value.
if len(args) % 2:
    turn(args[-1]); prompt()
for line in sys.stdin:
    if line.strip():
        turn(line.strip()); prompt()
PY
chmod +x claude.py; export BIN
CLAUDE_CONFIG_DIR="$WORK/.claude-one" "$BIN" daemon > daemon.log 2>&1 & daemon=$!
trap 'kill $daemon 2>/dev/null; tmux -S "$OTTO_TMUX_SOCKET" kill-server 2>/dev/null; cd /; [ $fail = 0 ] && rm -rf "$WORK" || echo "kept: $WORK"' EXIT
for _ in $(seq 100); do [ -S daemon.sock ] && break; sleep 0.1; done

expect() { if [[ "$2" == *"$3"* ]]; then echo "ok   $1"; else echo "FAIL $1: got '$2', want '$3'"; fail=1; fi; }
# `ask <json> <until>`: the lines a request answers with, up to the first holding `until`, 60 s at most.
ask() { python3 - "$1" "${2:-}" <<'PY'
import signal, socket, sys
def late(*_):
    print("nothing in 60 s"); sys.exit()
signal.signal(signal.SIGALRM, late); signal.alarm(60)
c = socket.socket(socket.AF_UNIX); c.connect("daemon.sock"); c.sendall((sys.argv[1] + "\n").encode())
for line in c.makefile():
    if sys.argv[2] in line:
        print(line.strip()); break
PY
}
live() { ask '{"op":"subscribe","topics":["live"]}' "$1"; }

expect "it starts and says it is alone" "$(cat daemon.log)" "no Firebase: this computer alone"
sleep 6
doctor="$("$BIN" doctor 2>&1)"
expect "doctor finds no fault in it" "$doctor" "ok    token      none: no Firebase here"
expect "its listeners are on" "$(grep listeners <<< "$doctor")" "ok    listeners"
expect "pairing says what is missing" "$("$BIN" pair 2>&1)" "this computer has no Firebase"

hook() { echo '{"session_id":"s1","cwd":"'"$WORK"'/proj","hook_event_name":"'"$1"'"'"${2:-}"'}' |
  CLAUDE_CODE_SESSION_ATTENDED=1 CLAUDE_CONFIG_DIR="$WORK/.claude-one" "$BIN" hook "$1"; }
hook SessionStart; hook UserPromptSubmit ',"prompt":"Fix the login"'
expect "a session is on the desktop's stream" "$(live '"working"')" '"key":"s1"'
hook PermissionRequest ',"tool_name":"Bash","tool_input":{"command":"git push"}' > permission.out & asking=$!
asked="$(ask '{"op":"subscribe","topics":["asks"]}' 'git push')"
expect "a permission it asks is too" "$asked" "git push"
id="$(grep -o '"topic":"asks"[^}]*"key":"[^"]*"\|"key":"-[^"]*"' <<< "$asked" | grep -o '"key":"[^"]*"' | head -1 | cut -d'"' -f4)"
ask '{"op":"answer","askId":"'"$id"'","answer":{"optionId":"allow"}}' > /dev/null; wait $asking
expect "and answered from there" "$(cat permission.out)" '"behavior":"allow"'

started="$(ask '{"op":"command","name":"agentStart","args":{"account":"one","path":"'"$WORK"'/proj","message":"Write the tests"}}' '"reply"')"
agent="$(grep -o '[0-9a-f]\{8\}-[0-9a-f-]\{27\}' <<< "$started" | tail -1)"
expect "an agent opens" "$([ -n "$agent" ] && live "$agent")" '"alias":"one"'
for _ in $(seq 50); do grep -q 'Done: Write' "$agent.jsonl" 2>/dev/null && break; sleep 0.2; done
moved="$(ask '{"op":"command","name":"switchAlias","args":{"sessionId":"'"$agent"'","alias":"two"}}' '"reply"')"
next="$(grep -o '[0-9a-f]\{8\}-[0-9a-f-]\{27\}' <<< "$moved" | tail -1)"
expect "its work moves to another account" "$(grep "${next:-none}" started.txt)" "$WORK/.claude-two "
expect "where the handover is the first message" "$(grep -A40 "${next:-none}" started.txt)" "You take over the work of another agent"
expect "with the owner's words in it" "$(grep -A40 "${next:-none}" started.txt)" "Write the tests"
expect "the old one is in the archive" "$(ask '{"op":"subscribe","topics":["archive"]}' "${agent:-none}")" "${agent:-none}"
ask '{"op":"command","name":"agentClose","args":{"sessionId":"'"$next"'"}}' '"reply"' > /dev/null
expect "and the new one closes into it too" "$(ask '{"op":"subscribe","topics":["archive"]}' "${next:-none}")" "${next:-none}"

# The owner's own list of accounts (`daemon.json`): Claude Code's default folder, run with no CLAUDE_CONFIG_DIR though the
# daemon was started with one, and a folder of any other name. What is not in the list is no account any more.
mkdir -p .claude "own claude"; echo '{"projects":{}}' > .claude.json; echo '{"projects":{}}' > "own claude/.claude.json"
echo '{"accounts":{"home":"~/.claude","odd":"~/own claude"}}' > .config/otto/daemon.json
open_as() { ask '{"op":"command","name":"agentStart","args":{"account":"'"$1"'","path":"'"$WORK"'/proj","message":"Hello"}}' '"reply"'; }
id_in() { grep -o '[0-9a-f]\{8\}-[0-9a-f-]\{27\}' <<< "$1" | tail -1; }
said="$(open_as home)"; agent="$(id_in "$said")"
expect "the default folder is an account by its name in the list" "$(live "${agent:-none}")" '"alias":"home"'
expect "run with no CLAUDE_CONFIG_DIR" "$(grep "${agent:-none}" started.txt)" "$agent  --model"
expect "and the folder trusted in the file beside it" "$(cat .claude.json)" "hasTrustDialogAccepted"
said="$(open_as odd)"; agent="$(id_in "$said")"
expect "so is a folder of any name" "$(live "${agent:-none}")" '"alias":"odd"'
expect "run with it" "$(grep "${agent:-none}" started.txt)" "$WORK/own claude --model"
expect "an account that is not listed is none" "$(open_as one)" "error"
doctor="$("$BIN" doctor 2>&1)"
expect "doctor looks for the hooks of the listed ones" "$(grep hooks <<< "$doctor")" "odd: "
echo '{"accounts":{"home":"~/.claude","lost":"~/nowhere"}}' > .config/otto/daemon.json
expect "and names one whose folder is not there" "$("$BIN" doctor 2>&1 | grep hooks)" "lost: no folder ~/nowhere"
expect "nothing panicked" "$(grep -c panicked daemon.log)" "0"
exit $fail
