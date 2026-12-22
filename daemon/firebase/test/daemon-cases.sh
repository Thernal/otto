#!/usr/bin/env bash
# Daemon cases, run by test-daemon.sh inside the database emulator: this Mac in /macs, pairing (first owner, the
# owner's second phone, a stranger, --new-owner, another Mac's pairing), devices, notify, unpair, the Notification
# hook with its account, permission asks, a stop's reply, failures and their retries, the statusline and limits,
# live sessions, signed commands, a message read aloud, Claude's questions, a session's note through `otto mcp`, this
# Mac's keys and its signed cards, the signature `otto install` gives otto. The phone is played by curl with an
# unsigned token. This Mac's keys go into a throwaway keychain made here, never the login one. HOME
# is the work directory: the Mac's id and the aliases are the test's own; the file `idle` is the Mac's idle time;
# a retry waits a second; commands type into tmux panes of the test's own servers, where `claude` is a script, and
# add todos to a vault in the work directory.
set -u
BIN=$1; WORK=$2; cd "$WORK"
export HOME="$WORK"
mkdir -p .claude-work .claude-ci
echo '{}' > .claude-work/settings.json; echo '{}' > .claude-ci/settings.json
echo '{"oauthAccount":{"accountUuid":"acc-work"}}' > .claude-work/.claude.json
export FIREBASE_DATABASE_EMULATOR_HOST=127.0.0.1:9411 OTTO_SOCKET=daemon.sock   # relative: socket paths are short
export OTTO_IDLE_FILE="$WORK/idle" OTTO_RETRY_AFTER=1; echo 0 > idle
# Run from inside a Claude Code session, the hooks would count as attended; a case says so itself. Run from inside a
# worker Otto started, they would be that task's; from inside tmux, in the terminal's own tmux server — where the
# daemon would then open its windows.
unset CLAUDE_CODE_SESSION_ATTENDED OTTO_TASK OTTO_ROLE TMUX TMUX_PANE
# A worker not reported in 3 s is held at start; a turn's Stop is waited for a second, the workers looked at as often.
export OTTO_START_WAIT=3 OTTO_FINISH_AFTER=1
# Events that can wait go at once in the tests.
export OTTO_EVENT_WINDOW=0
# A card's minute is a second.
export OTTO_ACTION_MINUTE=1000
# This Mac's keys: a keychain of the test's own, its password known, never locked while the test runs.
export OTTO_KEYCHAIN="$WORK/otto.keychain-db"
security create-keychain -p otto-test "$OTTO_KEYCHAIN" && security unlock-keychain -p otto-test "$OTTO_KEYCHAIN" &&
  security set-keychain-settings "$OTTO_KEYCHAIN"
# The network, as the daemon asks for it (google.com): there while this server runs — `net_down` stops it.
export OTTO_NET_CHECK="http://127.0.0.1:9435/"
mkdir -p "$WORK/net"
net_up() { python3 -m http.server 9435 --bind 127.0.0.1 --directory "$WORK/net" > /dev/null 2>&1 & net=$!
  for _ in $(seq 50); do curl -s -o /dev/null -I "$OTTO_NET_CHECK" && break; sleep 0.1; done; }
net_down() { kill $net; wait $net 2>/dev/null; }
net_up
export OTTO_TMUX_SOCKET="$WORK/tmux2.sock" OTTO_CLAUDE="$WORK/claude.py" OTTO_VAULT="$WORK/vault"
export OTTO_WHISPER="$WORK/whisper.sh" OTTO_WHISPER_MODEL="$WORK/model.bin" OTTO_UV="$WORK/uv.sh"
export GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t SHELL=/bin/zsh
touch .zshrc
# The `claude` the daemon starts: says how it was started, then runs for a while like a session.
cat > claude.py <<'PY'
#!/usr/bin/env python3
import json, os, sys, time
open(os.path.join(os.environ["HOME"], "started.txt"), "a").write(os.environ.get("CLAUDE_CONFIG_DIR", "") + " " + " ".join(sys.argv[1:]) + "\n")
open(os.path.join(os.environ["HOME"], "started-env.txt"), "a").write(os.environ.get("CLAUDE_CODE_SUBAGENT_MODEL", "-") + " " + os.environ.get("CLAUDE_CODE_SUBAGENT_MODEL_FORCE", "-") + " " + os.environ.get("CLAUDE_CODE_DISABLE_WORKFLOWS", "-") + " " + " ".join(sys.argv[1:]) + "\n")
if "--input-format" in sys.argv:
    # Otto's session (stream-json): keeps each line it is sent, answers each with the end of a turn — after a while
    # for `Take your time`, with a `-` for `Answer with a dash`, with `Here.` for `Answer me`.
    print(json.dumps({"type": "system", "subtype": "init", "session_id": "otto-fake", "model": "fake"}), flush=True)
    for line in sys.stdin:
        content = json.loads(line)["message"]["content"]
        open(os.path.join(os.environ["HOME"], "otto-heard.txt"), "a").write(content + "\n=====\n")
        if "--replay-user-messages" in sys.argv:
            print(json.dumps({"type": "user", "isReplay": True, "message": json.loads(line)["message"]}), flush=True)
        if "Take your time" in content:
            time.sleep(2)
        for asked, said in (("Answer with a dash", "-"), ("Answer me", "Here.")):
            if asked in content:
                print(json.dumps({"type": "assistant", "message": {"content": [{"type": "text", "text": said}]}}), flush=True)
        print(json.dumps({"type": "result", "subtype": "success", "session_id": "otto-fake"}), flush=True)
    sys.exit()
if sys.argv[-1].startswith(("WORKER", "You take over")):
    exec(open(os.path.join(os.environ["HOME"], "worker.py")).read())
time.sleep(30)
PY
chmod +x claude.py
# A worker's Claude Code as the daemon sees it: a start-up menu first when its brief says so (until Enter), then its
# SessionStart hook and its prompt box; a message typed runs a turn (UserPromptSubmit, `esc to interrupt`) until Esc
# stops it — with no hook, as Claude Code's own; one stopped before its answer (`Early…`) comes back into the box. A
# `Finish…` turn ends at once, its message in the transcript, with no Stop hook (one lost on its way), and leaves the
# next message Claude Code suggests drawn dimmed in the empty box, as 2.1.330 does.
echo "$BIN" > otto-bin
cat > worker.py <<'PY'
import datetime, json, os, subprocess, sys, tty
home = os.environ["HOME"]
otto = open(os.path.join(home, "otto-bin")).read().strip()
session = "w" + os.environ["TMUX_PANE"].lstrip("%")
open(os.path.join(home, "worker-tmux"), "w").write(os.environ["TMUX"].split(",")[0])
rule = "\u2500" * 60
def hook(event, **fields):
    data = {"session_id": session, "cwd": os.getcwd(), "transcript_path": os.path.join(home, session + ".jsonl"), "hook_event_name": event, **fields}
    subprocess.run([otto, "hook", event], input=json.dumps(data).encode(), cwd=home, stdout=subprocess.DEVNULL)
def draw(*lines):
    sys.stdout.write("\x1b[2J\x1b[H" + "\r\n".join(lines) + "\r\n")
    sys.stdout.flush()
def box(above, status, text="", suggestion=""):
    shown = text or ("\x1b[2m" + suggestion + "\x1b[0m" if suggestion else "")
    draw(*above, rule, "\u276f " + shown, rule, status)
def said(text):
    at = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")
    entry = {"type": "assistant", "isSidechain": False, "timestamp": at,
             "message": {"id": "m" + at, "stop_reason": "end_turn", "content": [{"type": "text", "text": text}]}}
    open(os.path.join(home, session + ".jsonl"), "a").write(json.dumps(entry) + "\n")
tty.setraw(0)
if "menu" in sys.argv[-1]:
    draw(rule, "  New MCP server found in this project: other", "  \u276f Continue without using this MCP server", "  Enter to confirm \u00b7 Esc to cancel")
    while os.read(0, 1) != b"\r":
        pass
hook("SessionStart", source="startup")
above, status, typed, running, suggestion = [], "  auto mode on", b"", None, ""
box(above, status)
while True:
    key = os.read(0, 1)
    if key == b"\x1b":
        if running and running.startswith("Early"):
            # Stopped before any answer: the message comes back into the prompt box, unsent.
            above, typed = ["  (stopped)"], running.encode()
        else:
            above = ["  Interrupted \u00b7 What should Claude do instead?"]
        status, running = "  auto mode on", None
    elif key == b"\r":
        running, typed = typed.decode(), b""
        open(os.path.join(home, "worker-typed.txt"), "a").write(running + "\n")
        hook("UserPromptSubmit", prompt=running)
        above, status = ["\u276f " + running, "Working (1s)"], "  auto mode on \u00b7 esc to interrupt"
        if running.startswith("Finish"):
            said("Finished.\n\nREPORT\nstate: done\nchanged:\n- the menu is fixed\nverified: cargo test, 12 passed\n"
                 "artifacts: https://example.test/mr/1")
            above, status, running, suggestion = ["\u23fa Finished."], "  auto mode on", None, "Send the link"
    elif key == b"\x15":
        typed = b""
    elif key == b"\x7f":
        typed = typed[:-1]
    else:
        typed, suggestion = typed + key, ""
    box(above, status, typed.decode(errors="replace"), suggestion)
PY
# whisper-cli as `transcribe` runs it: the language as a segment, then a tag that is no speech, then the prompt.
cat > whisper.sh <<'SH'
#!/bin/sh
while [ $# -gt 0 ]; do case "$1" in -l) lang=$2; shift;; --prompt) prompt=$2; shift;; -f) wav=$2; shift;; esac; shift; done
[ -s "$wav" ] || exit 1
printf ' Salam (%s).\n [BLANK_AUDIO]\n %s\n' "$lang" "$prompt"
SH
chmod +x whisper.sh; touch model.bin
# uv running MMS-TTS for `tts`: keeps what it was told to say, says a second of a tone into the WAV it is given last.
cat > uv.sh <<'SH'
#!/bin/sh
for wav; do :; done
cat > "$HOME/said.txt"
ffmpeg -nostdin -loglevel error -y -f lavfi -i sine=frequency=220:duration=1 -ac 1 "$wav"
SH
chmod +x uv.sh
B="http://127.0.0.1:9411"; NS="ns=demo-otto-default-rtdb"; fail=0
expect() { if [[ "$2" == *"$3"* ]]; then echo "ok   $1"; else echo "FAIL $1: got '$2', want '$3'"; fail=1; fi; }
admin() { curl -s "$B/$1.json?$NS" -H 'Authorization: Bearer owner'; }
tok() { python3 -c "
import base64,json,sys,time
e=lambda d: base64.urlsafe_b64encode(json.dumps(d).encode()).rstrip(b'=').decode()
n=int(time.time());u=sys.argv[1]
print(e({'alg':'none','typ':'JWT'})+'.'+e({'sub':u,'user_id':u,'iss':'https://securetoken.google.com/demo-otto','aud':'demo-otto','iat':n,'exp':n+3600,'auth_time':n})+'.')" "$1"; }
# Commands, signed with the phone's P-256 key — openssl's here — over the command as RFC 8785 JSON.
openssl ecparam -genkey -name prime256v1 -noout -out key.pem 2>/dev/null
PUB=$(openssl ec -in key.pem -pubout -outform DER 2>/dev/null | base64 | tr -d '\n')
# Every phone here has this one key; the computer `home-mac` signs what it relays with it too.
# cmd <id> <name> <args> [expired | tampered] — the phone writes a command to this Mac.
cmd() {
  python3 - "$MAC" "$2" "$3" "${4:-}" > "$1.cmd" <<'PY'
import base64, json, subprocess, sys, time
mac, name, args, mode = sys.argv[1:5]
now = int(time.time() * 1000)
command = {"macId": mac, "deviceId": "d3", "name": name, "args": json.loads(args), "issuedAt": now,
           "expiresAt": now - 1 if mode == "expired" else now + 300000}
text = json.dumps(command, sort_keys=True, separators=(",", ":"), ensure_ascii=False)
signature = subprocess.run(["openssl", "dgst", "-sha256", "-sign", "key.pem"], input=text.encode(), capture_output=True).stdout
command["signature"] = base64.b64encode(signature).decode()
if mode == "tampered":
    command["name"] = "macStatus"
print(json.dumps(command))
PY
  curl -s -o /dev/null -X PUT "$B/commands/$MAC/$1.json?$NS&auth=$(tok stranger)" -d @"$1.cmd"
}
result() { for _ in $(seq ${2:-100}); do r=$(admin "results/$1"); case "$r" in *'"done"'*|*'"failed"'*|*'"rejected"'*) break;; esac; sleep 0.1; done; echo "$r"; }
# phone_answer <ask> <fields> — the phone answers an ask: a signed command, the only answer the daemon takes.
phone_answer() { cmd "an$1" askAnswer "{\"askId\":\"$1\",${2#\{}"; }
# relay_in <id> <relay> — `home-mac` relays to this Mac, signed.
relay_in() {
  admin_put "relay/$MAC/$1" "$(python3 - "$MAC" "$2" <<'PY'
import base64, json, subprocess, sys, uuid
mac, relay = sys.argv[1], json.loads(sys.argv[2])
relay.update(id=uuid.uuid4().hex, toMacId=mac)
text = json.dumps(relay, sort_keys=True, separators=(",", ":"), ensure_ascii=False)
signature = subprocess.run(["openssl", "dgst", "-sha256", "-sign", "key.pem"], input=text.encode(), capture_output=True).stdout
relay["signature"] = base64.b64encode(signature).decode()
print(json.dumps(relay))
PY
)"
}

# The code is on the screen alone: the database has the pairing under its hash, and the claim proves it was read.
node_of() { python3 -c 'import base64,hashlib,sys; print(base64.urlsafe_b64encode(hashlib.sha256(sys.argv[1].encode()).digest()[:16]).rstrip(b"=").decode())' "$1"; }
proof() { python3 -c 'import base64,hashlib,hmac,sys; print(base64.urlsafe_b64encode(hmac.new(sys.argv[1].encode(), "\n".join(sys.argv[2:]).encode(), hashlib.sha256).digest()).rstrip(b"=").decode())' "$1" "$2" "$3" "$PUB"; }
# pair <uid> <deviceId> <name> [--new-owner] — runs `otto pair`, claims its code as the phone, prints the outcome.
pair() {
  $BIN pair ${4:-} > pair.out 2>&1 & local pid=$!
  for _ in $(seq 50); do grep -q 'otto://' pair.out 2>/dev/null && break; sleep 0.1; done
  local code now; code=$(grep -o 'code=[A-Za-z0-9_-]*' pair.out | cut -d= -f2); now=$(($(date +%s) * 1000))
  curl -s -o /dev/null -X PUT "$B/pairing/$(node_of "$code")/claim.json?$NS&auth=$(tok "$1")" \
    -d "{\"uid\":\"$1\",\"deviceId\":\"$2\",\"name\":\"$3\"${CLAIM_EXTRA:-},\"platform\":\"android\",\"fcmToken\":\"t-$2\",\"publicKey\":\"$PUB\",\"claimedAt\":$now,\"proof\":\"$(proof "${PROOF_CODE:-$code}" "$1" "$2")\"}"
  wait $pid; echo "exit=$? $(tail -1 pair.out)"
}

$BIN daemon > daemon.log 2>&1 & daemon=$!
for _ in $(seq 50); do [ -S daemon.sock ] && break; sleep 0.1; done
for _ in $(seq 50); do [ "$(admin macs)" != null ] && break; sleep 0.1; done
MAC=$(cat .config/otto/mac-id)

expect "the Mac makes its id once" "${#MAC}" "16"
# The computer's own name: a default of two words, made once at its first start and kept in device.json.
name0=$(python3 -c 'import json; print(json.load(open(".config/otto/device.json"))["name"])')
expect "the first start makes a default name of two words" "$(echo "$name0" | awk '{print NF}')" "2"
expect "kept in device.json as a default" "$(python3 -c 'import json; print(json.load(open(".config/otto/device.json"))["named"])')" "default"
expect "the name is in /macs too" "$(admin macs/$MAC/name)" "\"$name0\""
expect "marked a default" "$(admin macs/$MAC/named)" '"default"'
expect "with its platform" "$(admin macs/$MAC/platform)" '"macos"'
expect "and the OS's own name as host" "$(admin macs/$MAC/host | tr -d '"' | wc -c | tr -d ' ' | awk '{print ($1 > 1)}')" "1"
expect "otto name shows it" "$($BIN name)" "$name0"
expect "the macs listing shows the name" "$($BIN macs)" "$name0"
expect "the Mac registers itself" "$(admin macs/$MAC/aliases)" '{"ci":"alias:ci","work":"acc-work"}'
expect "macs lists this Mac" "$($BIN macs)" "$MAC"
# This Mac's keys: made at its first start, kept in the keychain, their public halves and kid in /macs.
pub_kid() { python3 -c '
import base64, hashlib, json, sys
keys = json.load(sys.stdin); raw = lambda text: base64.urlsafe_b64decode(text + "=" * (-len(text) % 4))
hashed = hashlib.sha256(raw(keys["seal"]) + raw(keys["sign"]) + sys.argv[1].encode()).digest()[:16]
print(base64.urlsafe_b64encode(hashed).rstrip(b"=").decode())' "$MAC"; }
keys=$(admin macs/$MAC/keys); kid=$(admin macs/$MAC/keys/kid | tr -d '"')
expect "the Mac's public keys are in /macs" "$keys" '"seal":"B'
expect "with a kid of 22 characters" "${#kid}" "22"
expect "SEC1 points of 65 bytes" "$(echo "$keys" | python3 -c 'import base64,json,sys; k=json.load(sys.stdin); print([len(base64.urlsafe_b64decode(k[n]+"=")) for n in ("seal","sign")])')" "[65, 65]"
expect "their kid names both keys and this Mac" "$(echo "$keys" | pub_kid)" "$kid"
expect "the daemon made them at its first start" "$(grep -c "keys: made this Mac's keys, kid $kid" daemon.log)" "1"
expect "kept in the test's keychain" "$(security find-generic-password -s io.thernal.otto.keys -a "$MAC" "$OTTO_KEYCHAIN" 2>&1 | grep -c '"svce"<blob>="io.thernal.otto.keys"')" "1"
expect "otto seal show prints them" "$($BIN seal show)" "This Mac's keys — kid $kid"
expect "rotate asks first, so a pipe needs --yes" "$($BIN seal rotate < /dev/null 2>&1)" "run it with --yes"
$BIN pair > pair-keys.out 2>&1 & pairing=$!
for _ in $(seq 50); do grep -q 'otto://' pair-keys.out 2>/dev/null && break; sleep 0.1; done
code=$(grep -o 'code=[A-Za-z0-9_-]*' pair-keys.out | cut -d= -f2)
expect "a pairing carries the keys" "$(admin pairing/$(node_of "$code")/keys | pub_kid)" "$kid"
expect "and not the code on the screen" "$(admin pairing | grep -c -- "$code")" "0"
expect "and its QR their kid" "$(grep -o 'otto://[^ ]*' pair-keys.out)" "otto://pair?code=$code&kid=$kid"
expect "the terminal says the phone pins them" "$(grep -o "The phone pins this Mac's keys, [^,]*" pair-keys.out)" "The phone pins this Mac's keys, $kid"
kill $pairing; wait $pairing 2>/dev/null
expect "as this Mac" "$($BIN macs)" "— this Mac"
expect "this Mac cannot be removed" "$($BIN macs --remove $MAC 2>&1)" "is this computer"
admin_put() { curl -s -o /dev/null -X PUT "$B/$1.json?$NS" -H 'Authorization: Bearer owner' -d "$2"; }
admin_put macs/gone '{"name":"Old Mac","aliases":{},"startedAt":1,"lastSeenAt":1}'
admin_put macs/recent "{\"name\":\"Recent\",\"aliases\":{},\"startedAt\":1,\"lastSeenAt\":$(($(date +%s) * 1000))}"
expect "a computer seen a minute ago is not forgotten" "$($BIN macs --remove recent 2>&1)" "seen in the last 11 minutes"
admin macs/recent > /dev/null; admin_put macs/recent null
expect "another Mac is removed" "$($BIN macs --remove gone)" "forgot Old Mac"
expect "and is gone" "$(admin macs/gone)" "null"

# A rename — by the socket, for this computer — writes device.json and /macs at once; a bad name is refused.
expect "otto name renames this computer" "$($BIN name '  Workshop ')" "Workshop"
expect "device.json keeps it as chosen" "$(tr -d ' \n' < .config/otto/device.json)" '{"name":"Workshop","named":"chosen"}'
expect "/macs follows" "$(admin macs/$MAC)" '"name":"Workshop"'
expect "marked chosen" "$(admin macs/$MAC/named)" '"chosen"'
expect "an empty name is refused" "$($BIN name ' ' 2>&1; echo "exit=$?")" "Workshop"
expect "a 41-character name is refused with the reason" "$($BIN name "$(printf 'x%.0s' $(seq 41))" 2>&1)" "at most 40 characters"
expect "a name with a control character is refused" "$($BIN name "$(printf 'a\001b')" 2>&1)" "no control characters"
expect "a refused name changes nothing" "$(admin macs/$MAC/name)" '"Workshop"'
expect "the name survives the daemon's registering again" "$(python3 -c 'import json; print(json.load(open(".config/otto/device.json"))["name"])')" "Workshop"
expect "pair over the socket answers JSON with the code" "$(python3 - <<'PY'
import json, socket
c = socket.socket(socket.AF_UNIX); c.connect("daemon.sock")
c.sendall(b'{"op":"pair","newOwner":false}\n')
r = json.loads(c.makefile().readline()); print(r["reply"], bool(r["code"]), r["url"].startswith("otto://pair?code=" + r["code"]), r["expiresAt"] > 0)
PY
)" "pairingOpen True True True"

expect "a claim by one who did not read the screen is rejected" "$(PROOF_CODE=guess pair owner d0 'Intruder')" "exit=1 otto: rejected: the claim does not show"
expect "and pairs nothing" "$(admin devices) $(admin owner)" "null null"
expect "first phone pairs and becomes the owner" "$(pair owner d1 'Pixel 9')" "exit=0 Paired Pixel 9 — the new owner."
expect "owner is set" "$(admin owner)" '"owner"'
CLAIM_EXTRA=',"named":"default","model":"Pixel 9a"'
expect "the owner's second phone pairs" "$(pair owner d2 'Pixel 9a')" "exit=0 Paired Pixel 9a."
unset CLAIM_EXTRA
expect "the claim's model is kept" "$(admin devices/d2/model)" '"Pixel 9a"'
expect "and whether its name was chosen" "$(admin devices/d2/named)" '"default"'
expect "a stranger is rejected" "$(pair stranger d3 'Other')" "exit=1 otto: rejected: another owner"
expect "devices lists both" "$($BIN devices | cut -d' ' -f1 | tr '\n' ' ')" "d1 d2 "
expect "notify reaches both" "$($BIN notify hello --title Test)" "sent to 2 device(s)"
expect "inbox has the message" "$(admin inbox/d2)" '"text":"hello"'
expect "unpair removes a device" "$($BIN unpair d2)" "unpaired d2"
expect "unpair removes its inbox" "$(admin inbox/d2)" "null"
expect "unpair of an unknown device fails" "$($BIN unpair nope 2>&1; echo "exit=$?")" "no paired device nope"
expect "--new-owner replaces the owner" "$(pair stranger d3 'Other' --new-owner)" "exit=0 Paired Other — the new owner."
now=$(($(date +%s) * 1000))
admin_put pairing/elsewhere "{\"macId\":\"other-mac\",\"createdAt\":$now,\"expiresAt\":$((now + 300000))}"
curl -s -o /dev/null -X PUT "$B/pairing/elsewhere/claim.json?$NS&auth=$(tok stranger)" \
  -d "{\"uid\":\"stranger\",\"deviceId\":\"d4\",\"name\":\"Elsewhere\",\"platform\":\"android\",\"fcmToken\":\"t\",\"publicKey\":\"k\",\"claimedAt\":$now}"
sleep 1
expect "another Mac's pairing is left to it" "$(admin pairing/elsewhere/state)" "null"
expect "the old owner's devices are gone" "$($BIN devices | cut -d' ' -f1 | tr '\n' ' ')" "d3 "
expect "the old owner's inboxes are gone" "$(admin inbox/d1)" "null"

hook_input='{"session_id":"s1","cwd":"/Users/me/Projects/matchday","hook_event_name":"Notification","message":"Claude is waiting for your input"}'
expect "a hook prints nothing for Notification" "$(echo "$hook_input" | CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook Notification; echo "exit=$?")" "exit=0"
expect "the Notification reaches the inbox, titled by its project" "$(admin inbox/d3)" '"title":"matchday"'
expect "with its status" "$(admin inbox/d3)" '"status":"Needs you"'
expect "with its alias and session" "$(admin inbox/d3)" '"alias":"work"'
expect "with the alias's account" "$(admin inbox/d3)" '"accountId":"acc-work"'
expect "and this Mac" "$(admin inbox/d3)" "\"macId\":\"$MAC\""
expect "an unhandled event prints nothing" "$(echo '{}' | $BIN hook Stop; echo "exit=$?")" "exit=0"

# A permission ask: the hook waits while the phone (curl, as the owner) or the terminal (the transcript) answers.
call='{"type":"assistant","message":{"content":[{"type":"tool_use","id":"t1","name":"Bash","input":{"command":"mkdir x"}}]}}'
asked() { printf '{"session_id":"%s","cwd":"/Users/me/Projects/otto","transcript_path":"%s","hook_event_name":"PermissionRequest","tool_name":"Bash","tool_input":{"command":"mkdir x"}}' "$1" "$WORK/$1.jsonl"; }
wait_ask() { for _ in $(seq 50); do id=$(admin asks | python3 -c 'import json,sys; d=json.load(sys.stdin) or {}; print(next(iter(d), ""))'); [ -n "$id" ] && break; sleep 0.1; done; echo "$id"; }
expect "the owner's second phone shows asks too" "$(pair stranger d5 'Other 2')" "exit=0 Paired Other 2."
echo "$call" > p1.jsonl
asked p1 | CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook PermissionRequest > p1.out & hook=$!
ask=$(wait_ask)
expect "a permission request opens an ask" "$(admin asks/$ask)" '"kind":"permission"'
expect "with the tool and its command" "$(admin asks/$ask)" '"text":"mkdir x","title":"Bash"'
admin_put "asks/$ask/answer" '{"deviceId":"d3","optionId":"deny","answeredAt":1}'; sleep 1
expect "an answer written to the database, by whoever can, is none" "$(kill -0 $hook 2>/dev/null && echo waits)$(cat p1.out)" "waits"
phone_answer "$ask" '{"optionId":"allow"}'
wait $hook
expect "the phone's allow is the hook's decision" "$(cat p1.out)" '"decision":{"behavior":"allow"}'
expect "and the ask is gone" "$(admin asks/$ask)" "null"
expect "the other phone hears it is closed" "$(grep -c 'askClosed' daemon.log)" "1"

echo "$call" > p2.jsonl
asked p2 | CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook PermissionRequest > p2.out & hook=$!
ask=$(wait_ask)
inbox_before=$(admin inbox/d3 | python3 -c 'import json,sys; print(len(json.load(sys.stdin) or {}))')
echo '{"session_id":"p2","cwd":"/Users/me/Projects/otto","hook_event_name":"Notification","notification_type":"permission_prompt","message":"Claude needs your permission"}' \
  | CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook Notification
expect "the session's permission prompt sends no inbox message" \
  "$(admin inbox/d3 | python3 -c 'import json,sys; print(len(json.load(sys.stdin) or {}))')" "$inbox_before"
echo '{"type":"user","message":{"content":[{"type":"tool_result","tool_use_id":"t1"}]}}' >> p2.jsonl
wait $hook
expect "a terminal answer leaves the decision to the terminal" "$(cat p2.out; echo "exit=$?")" "exit=0"
expect "with no output" "$(wc -c < p2.out | tr -d ' ')" "0"
expect "and closes the ask" "$(admin asks/$ask)" "null"
expect "both phones hear it is closed" "$(grep -c 'askClosed' daemon.log)" "3"
expect "an ask's push says its kind" "$(grep -c '"askKind":"permission"' daemon.log)" "4"

# The desktop answers over the socket: the hook goes on, the answer reaches Firebase before the ask goes, the second answer
# is told the ask is gone.
echo "$call" > p2d.jsonl
asked p2d | CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook PermissionRequest > p2d.out & hook=$!
ask=$(wait_ask)
desk() { python3 - "$ask" "$1" <<'PY'
import json, socket, sys
c = socket.socket(socket.AF_UNIX); c.connect("daemon.sock")
c.sendall((json.dumps({"op": "answer", "askId": sys.argv[1], "answer": {"optionId": sys.argv[2]}}) + "\n").encode())
print(c.makefile().readline().strip())
PY
}
first=$(desk allow)
wait $hook
expect "the desktop's answer is the hook's decision" "$(cat p2d.out)" '"decision":{"behavior":"allow"}'
expect "and says Firebase took it" "$first" '"queued":false'
expect "a second desktop answer is told the ask is gone" "$(desk deny)" "closed or gone"
expect "and the ask is gone" "$(admin asks/$ask)" "null"

# A worker's ask carries its task (`OTTO_TASK`, which its hooks carry), and so does its push: the phone shows it in
# the task's thread, and a tap opens it.
echo "$call" > p3.jsonl
asked p3 | OTTO_TASK=task-1 CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook PermissionRequest > p3.out & hook=$!
ask=$(wait_ask)
expect "a worker's ask names its task" "$(admin asks/$ask)" '"taskId":"task-1"'
expect "and so does its push" "$(grep '"askKind":"permission"' daemon.log | tail -1)" '"taskId":"task-1"'
phone_answer "$ask" '{"optionId":"deny"}'
wait $hook
expect "the task's ask is answered as any other" "$(cat p3.out)" '"behavior":"deny"'

# Someone at the Mac answers at the terminal: an attended session's ask is in the database at once, but its push is
# held until nobody has used the Mac for a minute.
pushes() { grep -c '"askKind":"permission"' daemon.log; }
attended_asked() { asked "$1" | CLAUDE_CODE_SESSION_ATTENDED=1 CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook PermissionRequest; }
pushed=$(pushes); closed=$(grep -c 'askClosed' daemon.log)
echo "$call" > p3.jsonl
attended_asked p3 > p3.out & hook=$!
ask=$(wait_ask); sleep 1
expect "an attended session's ask is in the database at once" "$(admin asks/$ask)" '"kind":"permission"'
expect "but its push waits while someone is at the Mac" "$(pushes)" "$pushed"
echo '{"type":"user","message":{"content":[{"type":"tool_result","tool_use_id":"t1"}]}}' >> p3.jsonl
wait $hook
expect "answered at the terminal, the phone never hears of it" "$(pushes)" "$pushed"
expect "nor of its closing" "$(grep -c 'askClosed' daemon.log)" "$closed"
echo "$call" > p4.jsonl
attended_asked p4 > p4.out & hook=$!
ask=$(wait_ask); echo 120 > idle
for _ in $(seq 80); do [ "$(pushes)" -gt "$pushed" ] && break; sleep 0.1; done
expect "once nobody is at the Mac, the push goes out" "$(pushes)" "$((pushed + 2))"
phone_answer "$ask" '{"optionId":"allow"}'
wait $hook
expect "and the phone's answer decides" "$(cat p4.out)" '"decision":{"behavior":"allow"}'
echo 0 > idle

# A stop: while nobody is at the Mac, an attended session's last message goes to the phone, whose reply continues it.
stopped() { printf '{"session_id":"%s","cwd":"/Users/me/Projects/otto","transcript_path":"%s","hook_event_name":"Stop","stop_hook_active":false,"last_assistant_message":"Rules deployed."}' "$1" "$WORK/$1.jsonl" > "$1.in"; : > "$1.jsonl"; }
stop() { CLAUDE_CODE_SESSION_ATTENDED=${2:-1} CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook Stop < "$1.in"; }
inbox_count() { admin inbox/d3 | python3 -c 'import json,sys; print(len(json.load(sys.stdin) or {}))'; }
stopped s1; echo 5 > idle; inbox_before=$(inbox_count)
expect "a stop with someone at the Mac sends nothing" "$(stop s1; echo "exit=$?")" "exit=0"
expect "and writes no inbox message" "$(inbox_count)" "$inbox_before"
echo 120 > idle
expect "a stop under claude -p never waits" "$(stop s1 0; echo "exit=$?")" "exit=0"
expect "nor writes" "$(inbox_count)" "$inbox_before"

inbox_pushes=$(grep -c '"kind":"inbox"' daemon.log)
stop s1 > s1.out & hook=$!
ask=$(wait_ask)
expect "a stop while nobody is at the Mac opens a text ask" "$(admin asks/$ask)" '"kind":"text"'
expect "titled done, with the last message" "$(admin asks/$ask)" '"text":"Rules deployed.","title":"otto: done"'
expect "and the message is in the inbox" "$(admin inbox/d3)" '"kind":"stop"'
phone_answer "$ask" '{"text":"Go on with the tests."}'
wait $hook
expect "the phone's reply continues the session" "$(cat s1.out)" '"decision":"block"'
expect "as its reason" "$(cat s1.out)" 'Go on with the tests.'
expect "and the ask is gone" "$(admin asks/$ask)" "null"
expect "the stop has no push of its own" "$(grep -c '"kind":"inbox"' daemon.log)" "$inbox_pushes"
expect "its ask's push is a text one" "$(grep -c '"askKind":"text"' daemon.log)" "2"
inbox_before=$(inbox_count)
echo '{"session_id":"s1","cwd":"/Users/me/Projects/otto","hook_event_name":"Notification","notification_type":"idle_prompt","message":"Claude is waiting for your input"}' \
  | CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook Notification
expect "after it the session's idle prompt sends no inbox message" "$(inbox_count)" "$inbox_before"

stopped s2; stop s2 > s2.out & hook=$!
ask=$(wait_ask); closed=$(grep -c 'askClosed' daemon.log)
echo '{"type":"queue-operation","operation":"enqueue","content":"go on"}' >> s2.jsonl
wait $hook
expect "a message typed at the terminal lets the session stop" "$(wc -c < s2.out | tr -d ' ')" "0"
expect "and closes the ask" "$(admin asks/$ask)" "null"
expect "for both phones" "$(grep -c 'askClosed' daemon.log)" "$((closed + 2))"

# In tmux the phone's reply is typed at the session's prompt, the hook handing nothing back: the owner's own message.
TS0="$WORK/tmux0.sock"
cat > prompt.sh <<SH
rule=$(printf '─%.0s' $(seq 40)); printf "\$rule\n❯ \n\$rule\n  running stop hook\n"; stty raw -echo; exec cat > '$WORK/typed0.txt'
SH
PANE0=$(env -u TMUX tmux -S "$TS0" new-session -d -P -F '#{pane_id}' -x 120 -y 30 "exec sh '$WORK/prompt.sh'"); sleep 1
stopped s2t; TMUX="$TS0,1,0" TMUX_PANE="$PANE0" stop s2t > s2t.out & hook=$!
ask=$(wait_ask); phone_answer "$ask" '{"text":"Push it."}'
for _ in $(seq 50); do grep -q "Push it." typed0.txt && break; sleep 0.1; done
echo '{"type":"queue-operation","operation":"enqueue","content":"Push it."}' >> s2t.jsonl
wait $hook
expect "in tmux the phone's reply is typed at the prompt" "$(tr '\r' '$' < typed0.txt)" 'Push it.$'
expect "and the hook hands nothing back" "$(wc -c < s2t.out | tr -d ' ')" "0"
expect "its ask gone too" "$(admin asks/$ask)" "null"
env -u TMUX tmux -S "$TS0" kill-server

stopped s3; stop s3 > /dev/null & hook=$!
ask=$(wait_ask); echo 0 > idle
wait $hook
expect "someone using the Mac again closes it" "$(admin asks/$ask)" "null"
echo 120 > idle

stopped s4; CLAUDE_CODE_SESSION_ATTENDED=1 CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook Stop < s4.in > /dev/null & hook=$!
ask=$(wait_ask); kill $hook; wait $hook 2>/dev/null
for _ in $(seq 30); do [ "$(admin asks/$ask)" = null ] && break; sleep 0.1; done
expect "a hook stopped with Esc closes its ask" "$(admin asks/$ask)" "null"

# A failure: one that passes with time goes on once the network answers — `continue` typed into the session's tmux
# pane, here one whose `cat` writes what is typed into typed.txt — and one resumed that fails again with the network
# up, three times, goes to the phone with a Retry, as other errors do at once.
TS="$WORK/tmux.sock"
PANE=$(env -u TMUX tmux -S "$TS" new-session -d -P -F '#{pane_id}' -x 120 -y 30 "exec cat > '$WORK/typed.txt'")
# A turn's failure: its API error is the transcript's last message.
api_error() { echo '{"type":"assistant","isApiErrorMessage":true,"error":"'"$1"'","message":{"content":[]}}'; }
failure() { printf '{"session_id":"%s","cwd":"/Users/me/Projects/otto","transcript_path":"%s","hook_event_name":"StopFailure","error":"%s","last_assistant_message":"API Error: %s"}' "$1" "$WORK/$1.jsonl" "$2" "$2"; }
failed() { api_error "$2" >> "$1.jsonl"; failure "$1" "$2"; }
fail_hook() { env -u TMUX -u TMUX_PANE CLAUDE_CODE_SESSION_ATTENDED=1 CLAUDE_CONFIG_DIR="$WORK/.claude-work" "$@" "$BIN" hook StopFailure; }
in_pane() { fail_hook TMUX="$TS,1,0" TMUX_PANE="$PANE"; }
typed() { for _ in $(seq ${2:-50}); do [ "$(grep -c continue typed.txt)" -ge "$1" ] && break; sleep 0.1; done; grep -c continue typed.txt; }
inbox_has() { for _ in $(seq 60); do admin inbox/d3 | grep -q "$1" && break; sleep 0.1; done; admin inbox/d3 | python3 -c "
import json,sys; print(next((json.dumps(m) for m in (json.load(sys.stdin) or {}).values() if sys.argv[1] in json.dumps(m)), ''))" "$1"; }
user_turn='{"type":"user","message":{"content":"try again"}}'

inbox_pushes=$(grep -c '"kind":"inbox"' daemon.log); inbox_before=$(inbox_count)
expect "a failure's hook prints nothing" "$(failed f1 rate_limit | fail_hook; echo "exit=$?")" "exit=0"
expect "outside tmux it goes to the phone at once" "$(inbox_has 'Failed: rate limit')" '"kind": "failure"'
expect "with its error" "$(inbox_has 'Failed: rate limit')" '"failure": {"error": "rate_limit"}'
expect "titled by its project" "$(inbox_has 'Failed: rate limit')" '"title": "otto"'
expect "pushed" "$(grep -c '"kind":"inbox"' daemon.log)" "$((inbox_pushes + 2))"
expect "and asks nothing" "$(admin asks)" "null"
failed f0 overloaded | fail_hook CLAUDE_CODE_SESSION_ATTENDED=0; sleep 1.5
expect "a failure under claude -p sends nothing" "$(inbox_count)" "$((inbox_before + 1))"
failed f1 unknown | fail_hook
expect "an unknown error says what the Mac sees of the network" "$(inbox_has 'API Error: unknown')" '"detail": "network: api.anthropic.com'
expect "its status Failed alone" "$(inbox_has 'API Error: unknown')" '"status": "Failed"'

failed f2 overloaded | in_pane
expect "an overloaded session in tmux is retried" "$(typed 1)" "1"
expect "the pane is typed into, not the phone" "$(admin inbox/d3 | grep -c 'Failed: overloaded')" "0"
failed f2 overloaded | in_pane; typed 2 > /dev/null; failed f2 overloaded | in_pane
expect "three times" "$(typed 3)" "3"
inbox_pushes=$(grep -c '"kind":"inbox"' daemon.log)
failed f2 overloaded | in_pane
ask=$(wait_ask)
expect "then the phone gets a Retry" "$(admin asks/$ask)" '"kind":"choice"'
expect "with its option" "$(admin asks/$ask)" '"options":[{"id":"retry","label":"Retry"}]'
expect "and the failure in the inbox" "$(inbox_has 'Failed: overloaded')" '"error": "overloaded"'
expect "without a push of its own" "$(grep -c '"kind":"inbox"' daemon.log)" "$inbox_pushes"
expect "the ask's push carries its buttons" "$(grep -c '"askKind":"choice"' daemon.log)" "2"
expect "as JSON" "$(grep -o '"options":"[^"]*' daemon.log | tail -1)" '"options":"[{\'
phone_answer "$ask" '{"optionId":"retry"}'
expect "the phone's Retry types continue" "$(typed 4)" "4"
expect "and closes the ask" "$(admin asks/$ask)" "null"
failed f2 overloaded | in_pane
expect "after it the retries start over" "$(typed 5)" "5"

failed f3 overloaded | in_pane; echo "$user_turn" >> f3.jsonl; sleep 2
expect "a session that went on is not retried" "$(typed 6 1)" "5"
failed f4 rate_limit | in_pane
ask=$(wait_ask)
expect "an error that does not pass asks for a Retry at once" "$(admin asks/$ask)" '"title":"otto: rate limit"'
echo "$user_turn" >> f4.jsonl
for _ in $(seq 30); do [ "$(admin asks/$ask)" = null ] && break; sleep 0.1; done
expect "the session going on closes it" "$(admin asks/$ask)" "null"
expect "and types nothing" "$(typed 6 1)" "5"
# Claude's answer given, a failure reported while the session waits for its next task: nothing to go on with.
echo '{"type":"assistant","message":{"content":[{"type":"text","text":"Done."}]}}' > f7.jsonl
failure f7 overloaded | in_pane
for _ in $(seq 80); do grep -q 'f7 overloaded, but no turn of it failed' daemon.log && break; sleep 0.1; done
expect "a failure after Claude's last answer is no turn's" "$(grep -c 'f7 overloaded, but no turn of it failed' daemon.log)" "1"
expect "and is not retried" "$(typed 6 1)" "5"
expect "nor sent to the phone" "$(admin inbox/d3 | grep -c '"sessionId":"f7"')" "0"
failed f6 overloaded | in_pane; env -u TMUX tmux -S "$TS" respawn-pane -k -t "$PANE" "exec sleep 30"; sleep 2
expect "a pane that runs something else now is not typed into" "$(grep -c 'f6 went on before its retry' daemon.log)" "1"
env -u TMUX tmux -S "$TS" respawn-pane -k -t "$PANE" "exec cat >> '$WORK/typed.txt'"
failed f5 rate_limit | in_pane
ask=$(wait_ask); env -u TMUX tmux -S "$TS" kill-server
for _ in $(seq 80); do [ "$(admin asks/$ask)" = null ] && break; sleep 0.1; done
expect "the session's pane closing closes it" "$(admin asks/$ask)" "null"

# The statusline: a line for the footer; the session's model and context, the account's limits to the database.
in_hour=$(($(date +%s) + 3600))
status_input="{\"session_id\":\"st1\",\"cwd\":\"/Users/me/Projects/otto\",\"model\":{\"display_name\":\"Opus 5.5\"},\"context_window\":{\"used_percentage\":33.6},\"rate_limits\":{\"five_hour\":{\"used_percentage\":72.4,\"resets_at\":$in_hour},\"seven_day\":{\"used_percentage\":41,\"resets_at\":$((in_hour + 86400))}}}"
expect "the statusline prints the model, context and limits" "$(echo "$status_input" | CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN statusline)" "Opus 5.5 · context 34% · 5h 72% till"
for _ in $(seq 30); do [ "$(admin limits/acc-work)" != null ] && break; sleep 0.1; done
expect "and hands the limits to the account" "$(admin limits/acc-work/fiveHour/usedPercentage)" "72"
expect "with the reset in ms" "$(admin limits/acc-work/fiveHour/resetsAt)" "${in_hour}000"
expect "the session's model is live" "$(admin live/$MAC/st1/model)" '"Opus 5.5"'
expect "with its context" "$(admin live/$MAC/st1/context)" "34"

# Live sessions: what the hooks say a session does.
live_hook() { env -u TMUX -u TMUX_PANE CLAUDE_CODE_SESSION_ATTENDED=1 CLAUDE_CONFIG_DIR="$WORK/.claude-work" "${@:2}" "$BIN" hook "$1"; }
live_of() { for _ in $(seq 30); do admin "live/$MAC/$1" | grep -q "$2" && break; sleep 0.1; done; admin "live/$MAC/$1"; }
echo '{"session_id":"lv1","cwd":"/Users/me/Projects/otto","hook_event_name":"SessionStart","source":"startup"}' | live_hook SessionStart
expect "a started session is live and idle" "$(live_of lv1 idle)" '"state":"idle"'
echo '{"session_id":"lv1","cwd":"/Users/me/Projects/otto","hook_event_name":"UserPromptSubmit","prompt":"Deploy the rules"}' | live_hook UserPromptSubmit
expect "a prompt makes it work, titled by it" "$(live_of lv1 working)" '"title":"Deploy the rules"'
echo '{"session_id":"lv1","cwd":"/Users/me/Projects/otto","hook_event_name":"PreToolUse","tool_name":"Bash","tool_input":{"command":"firebase deploy"}}' | live_hook PreToolUse
expect "a tool call is its last line" "$(live_of lv1 'firebase deploy')" '"lastLine":"Bash firebase deploy"'
expect "the daemon keeps it on disk" "$(grep -c lv1 .config/otto/sessions.json)" "1"
echo '{"session_id":"lv1","cwd":"/Users/me/Projects/otto","hook_event_name":"SessionEnd","reason":"exit"}' | live_hook SessionEnd
for _ in $(seq 30); do [ "$(admin live/$MAC/lv1)" = null ] && break; sleep 0.1; done
expect "an ended session is gone" "$(admin live/$MAC/lv1)" "null"
expect "and archived, by its title" "$(admin archive/$MAC/lv1/name)" '"Deploy the rules"'
expect "with its closing time on this computer" "$(cat .config/otto/archive/lv1.json)" '"closed":'

# Commands: signed by `cmd` (above), as the phone does.
cmd ar1 archiveSearch '{"q":"deploy rules"}'
expect "a search of the archive finds the closed session" "$(result ar1)" 'lv1'
cmd ar2 archiveOpen '{"sessionId":"lv1"}'
expect "and it opens" "$(result ar2)" 'messages'
cmd c1 macStatus '{}'
expect "a signed command runs" "$(result c1)" '"state":"done"'
expect "macStatus says how the Mac is" "$(result c1)" 'daemon up'
expect "and is taken off the Mac's commands" "$(admin commands/$MAC/c1)" "null"
expect "its result is not pushed: the phone waits for it in the database" "$(grep -c '"kind":"result"' daemon.log)" "0"
cmd c2 continue '{"sessionId":"s1"}' tampered
expect "a command its signature does not cover is rejected" "$(result c2)" '"error":"the signature does not verify","state":"rejected"'
cmd c3 macStatus '{}' expired
expect "an expired command is rejected" "$(result c3)" '"error":"expired","state":"rejected"'
# Names, and removing devices, by signed commands.
cmd n1 deviceRename '{"name":"Study"}'
expect "a signed rename of this computer is done" "$(result n1)" '"state":"done"'
expect "/macs and device.json have it" "$(admin macs/$MAC/name) $(python3 -c 'import json; print(json.load(open(".config/otto/device.json"))["name"])')" '"Study" Study'
cmd n2 deviceRename '{"name":""}'
expect "an empty name fails with the reason" "$(result n2)" 'a name cannot be empty'
cmd n3 deviceRename '{"name":"'"$(printf 'x%.0s' $(seq 41))"'"}'
expect "a long name fails" "$(result n3)" '"state":"failed"'
cmd n4 deviceRename '{"deviceId":"d3","name":"Kitchen phone"}'
expect "a signed rename of a phone is done" "$(result n4)" '"state":"done"'
expect "the phone's name and mark are written" "$(admin devices/d3/name) $(admin devices/d3/named)" '"Kitchen phone" "chosen"'
cmd n5 deviceRename '{"deviceId":"nope","name":"x"}'
expect "an unpaired phone cannot be renamed" "$(result n5)" 'no paired device nope'
admin_put devices/d9 '{"name":"Old phone","platform":"android","fcmToken":"f","publicKey":"k","pairedAt":1,"lastSeenAt":1}'
admin_put inbox/d9/m1 '{"kind":"stop","title":"t","text":"x"}'
cmd n6 deviceUnpair '{"deviceId":"d9"}'
expect "a signed unpair is done" "$(result n6)" '"state":"done"'
expect "it removes the device" "$(admin devices/d9)" "null"
expect "and its inbox" "$(admin inbox/d9)" "null"
cmd n7 deviceUnpair '{"deviceId":"d9"}'
expect "unpairing it again fails" "$(result n7)" 'no paired device d9'
admin_put macs/old '{"name":"Old computer","aliases":{},"startedAt":1,"lastSeenAt":1}'
cmd n8 deviceForget '{"macId":"old"}'
expect "a signed forget of a computer gone is done" "$(result n8)" '"state":"done"'
expect "it deletes its /macs entry" "$(admin macs/old)" "null"
cmd n9 deviceForget "{\"macId\":\"$MAC\"}"
expect "this computer is not forgotten" "$(result n9)" 'is this computer'
admin_put macs/fresh "{\"name\":\"Fresh\",\"aliases\":{},\"startedAt\":1,\"lastSeenAt\":$(($(date +%s) * 1000))}"
cmd n10 deviceForget '{"macId":"fresh"}'
expect "one seen in the last 11 minutes is not forgotten" "$(result n10)" 'in the last 11 minutes'
admin_put macs/fresh null
cmd c4 nope '{}'
expect "an unknown command fails" "$(result c4)" '"error":"no command nope"'

TS2="$WORK/tmux2.sock"
PANE2=$(env -u TMUX tmux -S "$TS2" new-session -d -P -F '#{pane_id}' -x 120 -y 30 "exec cat > '$WORK/typed2.txt'")
in_pane2() { live_hook "$1" TMUX="$TS2,1,0" TMUX_PANE="$PANE2"; }
typed2() { for _ in $(seq 50); do grep -q "$1" typed2.txt && break; sleep 0.1; done; grep -c "$1" typed2.txt; }
echo '{"session_id":"cm1","cwd":"'"$WORK"'","transcript_path":"'"$WORK/cm1.jsonl"'","hook_event_name":"SessionStart"}' | in_pane2 SessionStart
expect "a session in tmux is live as such" "$(live_of cm1 tmux)" '"tmux":true'
cmd c5 continue '{"sessionId":"cm1"}'
expect "continue runs on an idle session" "$(result c5)" '"state":"done"'
expect "and types continue into it" "$(typed2 continue)" "1"
cmd c6 send '{"sessionId":"cm1","text":"first line\nsecond line"}'
expect "send types a message, line breaks and all" "$(result c6; typed2 'second line')" "1"
cmd c7 peek '{"sessionId":"cm1"}'
expect "peek shows the pane" "$(result c7)" 'first line'
echo '{"session_id":"cm1","cwd":"'"$WORK"'","hook_event_name":"UserPromptSubmit","prompt":"go"}' | in_pane2 UserPromptSubmit
cmd c8 send '{"sessionId":"cm1","text":"not now"}'
expect "a working session takes no message" "$(result c8)" '"error":"the session is working: it takes a message once its turn ended"'
cmd c9 interrupt '{"sessionId":"cm1"}'
expect "interrupt presses Esc" "$(result c9)" '"state":"done"'
cmd c10 continue '{"sessionId":"lv1"}'
expect "a command for a session it does not know fails" "$(result c10)" 'does not know this session'
echo '{"session_id":"cm2","cwd":"/Users/me/Projects/otto","hook_event_name":"SessionStart"}' | live_hook SessionStart
cmd c11 continue '{"sessionId":"cm2"}'
expect "a session outside tmux takes no typing" "$(result c11)" '"error":"the session is not in tmux"'

printf '%s\n' '{"type":"user","uuid":"u1","timestamp":"2026-10-28T10:00:00Z","message":{"content":"Run the tests."}}' \
  '{"type":"assistant","uuid":"a1","timestamp":"2026-10-28T10:00:05Z","message":{"content":[{"type":"text","text":"All passed."}]}}' > cm1.jsonl
cmd c12 history '{"sessionId":"cm1"}'
expect "history pages the transcript" "$(result c12)" 'Run the tests.'
mkdir -p repo && git -C repo init -q -b main && echo x > repo/x && git -C repo add x && git -C repo commit -qm x
echo '{"session_id":"cm3","cwd":"'"$WORK/repo"'","hook_event_name":"SessionStart"}' | live_hook SessionStart
cmd c13 gitStatus '{"sessionId":"cm3"}'
expect "gitStatus says the branch and changes" "$(result c13)" '"output":"main · clean"'
mkdir -p "vault/00 Inbox" && printf '# Inbox\n\n## Todo\n\n- [ ] one\n' > "vault/00 Inbox/Inbox.md"
git -C vault init -q -b main && git -C vault add -A && git -C vault commit -qm init
cmd c14 addTodo '{"text":"Buy  milk"}'
expect "addTodo writes the vault's inbox" "$(result c14; tail -1 "vault/00 Inbox/Inbox.md")" "- [ ] Buy milk ➕ $(date +%Y-%m-%d)"
expect "and commits it" "$(git -C vault log -1 --format=%s)" "inbox: Buy milk"
cmd c15 newSession '{"alias":"ci","cwd":"'"$WORK"'","text":"Look at it."}'
expect "newSession opens a window" "$(result c15)" '"state":"done"'
for _ in $(seq 50); do grep -q 'Look at it' started.txt 2>/dev/null && break; sleep 0.1; done
expect "running claude in the alias with the first message" "$(cat started.txt)" "$WORK/.claude-ci Look at it."

# A long message spoken on the phone: the recording read once, decoded by ffmpeg, written down by whisper.
ffmpeg -nostdin -loglevel error -f lavfi -i sine=frequency=440:duration=1 -c:a aac rec.m4a
echo "{\"deviceId\":\"d3\",\"mime\":\"audio/mp4\",\"data\":\"$(base64 < rec.m4a | tr -d '\n')\",\"durationMs\":1000,\"createdAt\":$(($(date +%s) * 1000))}" > rec.json
curl -s -o /dev/null -X PUT "$B/audio/$MAC/r1.json?$NS&auth=$(tok stranger)" -d @rec.json
cmd c17 transcribe '{"audioId":"r1","sessionId":"cm3"}'
expect "transcribe writes a recording down in Azerbaijani" "$(result c17 300)" '"output":"Salam (az). '
expect "with the projects in its prompt" "$(result c17)" 'repo, '
expect "and the recording is gone" "$(admin audio/$MAC/r1)" "null"
cmd c18 transcribe '{"audioId":"r1"}'
expect "a recording is read once" "$(result c18)" '"error":"no such recording"'

# A message read aloud: the transcript's message as it is said, by MMS-TTS through uv, made AAC by ffmpeg.
cmd c19 tts '{"sessionId":"cm1","messageId":"a1"}'
expect "tts reads a message aloud as AAC" "$(result c19 300)" '\"mime\":\"audio/mp4\",\"durationMs\":10'
expect "what MMS-TTS is told is the message as it is said" "$(cat said.txt)" "all passed"
cmd c20 tts '{"sessionId":"cm1","messageId":"a9"}'
expect "a message the transcript lacks is not read" "$(result c20)" '"error":"no such message in the transcript"'

# Moving an agent's work: the old one is asked for its handover, a new one starts from it in the other alias.
mkdir -p .claude-work/projects/-proj
SW="$WORK/.claude-work/projects/-proj/sw1.jsonl"
echo '{"type":"user","uuid":"u1","timestamp":"2026-11-01T08:00:00Z","message":{"content":"Fix the login"}}' > "$SW"
cat > session.py <<'PY'
import sys
print("\u2500" * 40 + "\n\u276f \n" + "\u2500" * 40, flush=True)
for line in sys.stdin:
    open("switch-heard.txt", "a").write(line)
PY
PANE3=$(env -u TMUX tmux -S "$TS2" new-window -d -P -F '#{pane_id}' -c "$WORK")
sleep 1; env -u TMUX tmux -S "$TS2" send-keys -t "$PANE3" "python3 session.py" Enter; sleep 1
time_of() { local from=$SECONDS; "$@" > /dev/null; [ $((SECONDS - from)) -lt 10 ] && echo "at once" || echo "late"; }
sw_hook() { echo '{"session_id":"sw1","cwd":"'"$WORK"'","transcript_path":"'"$SW"'","hook_event_name":"'"$1"'"'"${2:-}"'}' |
  live_hook "$1" TMUX="$TS2,1,0" TMUX_PANE="$PANE3"; }
echo 0 > idle
sw_hook SessionStart; sw_hook UserPromptSubmit ',"prompt":"Fix the login"'; sw_hook Stop ',"last_assistant_message":"Found it."'
# The owner is away from here on: the handover is no message for the phone, so its hook waits for no reply.
echo 120 > idle
cmd c16 switchAlias '{"sessionId":"sw1","alias":"ci"}'
for _ in $(seq 100); do grep -q 'takes it over in a new chat' switch-heard.txt 2>/dev/null && break; sleep 0.1; done
expect "switchAlias asks the agent for its handover" "$(cat switch-heard.txt)" 'progress.md up to date'
echo '{"type":"assistant","uuid":"a1","timestamp":"2026-11-01T08:01:00Z","message":{"id":"m1","stop_reason":"end_turn","content":[{"type":"text","text":"Left: the login test."}]}}' >> "$SW"
expect "its handover waits for no reply from the phone" "$(time_of sw_hook Stop ',"last_assistant_message":"Left: the login test."')" "at once"
expect "and answers with the new agent" "$(result c16 600)" 'sessionId'
expect "which starts from the handover in the other alias" "$(grep -A60 'You take over' started.txt)" 'Left: the login test.'
expect "under that alias" "$(grep 'You take over' started.txt)" "$WORK/.claude-ci "
for _ in $(seq 50); do [ "$(admin live/$MAC/sw1)" = null ] && break; sleep 0.1; done
expect "the old one is closed" "$(admin live/$MAC/sw1)" "null"
expect "into the archive" "$(admin archive/$MAC/sw1/name)" 'Fix the login'

# A rate limit: Wait, while the account's reset is known, and the other aliases.
echo '{"session_id":"rl1","cwd":"/Users/me/Projects/otto","transcript_path":"'"$WORK/rl1.jsonl"'","hook_event_name":"StopFailure","error":"rate_limit","last_assistant_message":"limit"}' > rl1.in; api_error rate_limit >> rl1.jsonl
live_hook StopFailure TMUX="$TS2,1,0" TMUX_PANE="$PANE2" < rl1.in
ask=$(wait_ask)
expect "a rate limit offers Wait" "$(admin asks/$ask/options/0)" '"id":"wait","label":"Wait till '
expect "and the other alias" "$(admin asks/$ask/options/1)" '"id":"switch:ci","label":"ci"'
before=$(grep -c continue typed2.txt)
phone_answer "$ask" '{"optionId":"wait"}'
for _ in $(seq 50); do [ "$(grep -c continue typed2.txt)" -gt "$before" ] && break; sleep 0.1; done
expect "Wait types continue once the limit is back" "$(grep -c continue typed2.txt)" "$((before + 1))"
env -u TMUX tmux -S "$TS2" kill-server

# Claude's question: AskUserQuestion reaches the PermissionRequest hook as a question ask; the phone's answers fill
# Claude's form.
wait_question() { for _ in $(seq 50); do id=$(admin asks | python3 -c 'import json,sys; d=json.load(sys.stdin) or {}; print(next((k for k, v in d.items() if v.get("kind") == "question"), ""))'); [ -n "$id" ] && break; sleep 0.1; done; echo "$id"; }
touch q1.jsonl
echo '{"session_id":"q1","cwd":"/Users/me/Projects/otto","transcript_path":"'"$WORK/q1.jsonl"'","hook_event_name":"PermissionRequest","tool_name":"AskUserQuestion","tool_input":{"questions":[{"question":"Tag the release?","header":"Release","options":[{"label":"Tag it","description":"and push"},{"label":"Only the branch"}],"multiSelect":false}]}}' \
  | CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook PermissionRequest > q1.out & hook=$!
ask=$(wait_question)
expect "AskUserQuestion opens a question ask" "$(admin asks/$ask/kind)" '"question"'
expect "titled by its header" "$(admin asks/$ask/title)" '"Release"'
expect "with Claude's questions" "$(admin asks/$ask/questions/0/options/1)" '{"label":"Only the branch"}'
expect "its push carries the options as buttons" "$(grep '"askKind":"question"' daemon.log | head -1)" 'Only the branch'
phone_answer "$ask" '{"answers":["Only the branch"]}'
wait $hook
expect "the phone's answers fill Claude's form" "$(cat q1.out)" '"answers":{"Tag the release?":"Only the branch"}'
expect "as an allow" "$(cat q1.out)" '"decision":{"behavior":"allow","updatedInput":{"questions":'
expect "and the question is gone" "$(admin asks/$ask)" "null"

# A session's note through otto mcp: the call's id names the session its PreToolUse reported; without one, the
# server's own session, alias and folder.
mcp() {
  { printf '%s\n' '{"jsonrpc":"2.0","id":0,"method":"initialize","params":{"protocolVersion":"2025-11-25","capabilities":{},"clientInfo":{"name":"claude-code","version":"2.1.312"}}}' \
      '{"jsonrpc":"2.0","method":"notifications/initialized"}' \
      '{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"notify","arguments":{"text":"'"$2"'"},"_meta":{"claudecode/toolUseId":"'"$1"'"}}}'
    sleep 2; } | CLAUDE_CONFIG_DIR="$WORK/.claude-ci" CLAUDE_CODE_SESSION_ID=n0 CLAUDE_PROJECT_DIR=/Users/me/Projects/turf $BIN mcp
}
echo '{"session_id":"n1","cwd":"/Users/me/Projects/otto","hook_event_name":"PreToolUse","tool_name":"mcp__otto__notify","tool_input":{"text":"Build is green"},"tool_use_id":"toolu_n1"}' \
  | CLAUDE_CONFIG_DIR="$WORK/.claude-work" $BIN hook PreToolUse
expect "notify answers the session" "$(mcp toolu_n1 'Build is green')" 'Sent: sent to 2 device(s).'
expect "as the session that called it" "$(admin inbox/d3)" '"project":"otto","sessionId":"n1","text":"Build is green","title":"otto"'
expect "under its alias" "$(admin inbox/d3 | python3 -c 'import json,sys; print([m["alias"] for m in json.load(sys.stdin).values() if m.get("sessionId") == "n1"])')" "['work']"
mcp toolu_unknown 'Deploy is done' > /dev/null
expect "an unknown call is the server's session" "$(admin inbox/d3)" '"project":"turf","sessionId":"n0","text":"Deploy is done","title":"turf"'

# Workers, on a Mac Otto does not run on: what Otto hears goes to its Mac's relay. A start held at a menu is shown
# with its screen and answered with worker_keys; the project's own MCP servers stay off; an interrupted worker is idle
# again; an offline Mac is said, and a start queued for it runs once its daemon is back.
tool() { python3 - "$1" "$2" <<'PY'
import json, socket, sys
connection = socket.socket(socket.AF_UNIX)
connection.connect("daemon.sock")
connection.sendall((json.dumps({"op": "tool", "name": sys.argv[1], "args": json.loads(sys.argv[2])}) + "\n").encode())
data = b""
while chunk := connection.recv(65536):
    data += chunk
reply = json.loads(data.decode().splitlines()[0])
print(reply["message"] if reply["reply"] == "done" else "error: " + reply["message"])
PY
}
field() { python3 -c 'import json,sys; v=json.load(sys.stdin); [v := v[k] for k in sys.argv[1:]]; print(v)' "$@"; }
heard() { for _ in $(seq ${2:-100}); do admin relay/home-mac | grep -q "$1" && break; sleep 0.1; done; admin relay/home-mac | python3 -c "
import json,sys; print(next((r['text'] for r in (json.load(sys.stdin) or {}).values() if sys.argv[1] in r['text']), ''))" "$1"; }
worker_typed() { for _ in $(seq 50); do grep -q "$1" worker-typed.txt 2>/dev/null && break; sleep 0.1; done; grep -c "$1" worker-typed.txt; }
admin_put assistant '{"macId":"home-mac","mac":"Otto Mac","alias":"personal","state":"idle","updatedAt":1}'
mkdir -p proj/.claude && echo '{"mcpServers":{"dummy":{"command":"true"},"approved":{"command":"true"}}}' > proj/.mcp.json
echo '{"enabledMcpjsonServers":["approved"]}' > proj/.claude/settings.local.json
task=$(tool task_create '{"title":"Fix the menu","project":"Proj"}' | field taskId)
started=$(tool worker_start '{"taskId":"'"$task"'","cwd":"'"$WORK/proj"'","prompt":"WORKER menu","alias":"work"}')
expect "a worker held at a menu is launched, not started" "$started" '"state":"launched, not reported yet"'
expect "with its pane and no session" "$started" '"sessionId":null'
expect "and the project's servers it runs with and without" "$started" '"projectMcp":{"on":["approved"],"off":["dummy"]}'
for _ in $(seq 50); do grep -q 'WORKER menu' started.txt && break; sleep 0.1; done
expect "the project's server nobody chose is off" "$(grep 'WORKER menu' started.txt)" \
  "--settings {\"enabledMcpjsonServers\":[\"approved\"],\"disabledMcpjsonServers\":[\"dummy\"]} WORKER menu"
expect "Otto hears it has not started" "$(heard 'has not started')" "Worker for Proj (pane "
expect "with the menu on its screen" "$(heard 'has not started')" "Continue without using this MCP server"
expect "and who answers it" "$(heard 'has not started')" "ask the owner to answer it there"
expect "as a notice of the task" "$(admin relay/home-mac)" '"event":"Notice"'
wpane=$(echo "$started" | field pane)
expect "worker_list shows it launched" "$(tool worker_list '{}')" '"launchedNotReported":[{"pane":"'"$wpane"'"'
expect "worker_peek reaches it by pane" "$(tool worker_peek '{"pane":"'"$wpane"'"}')" "Continue without using this MCP server"
expect "worker_keys takes no text" "$(tool worker_keys '{"pane":"'"$wpane"'","keys":["rm -rf ~"]}')" "error: no key rm -rf ~"
expect "nor a pane that is no worker's" "$(tool worker_keys '{"pane":"%999","keys":["Enter"]}')" "error: no worker in that pane"
expect "worker_keys answers the menu" "$(tool worker_keys '{"pane":"'"$wpane"'","keys":["Enter"]}')" '"pressed":1'
wsession="w${wpane#%}"
expect "Otto hears the session once it reports" "$(heard 'has started now')" "has started now: session $wsession."
expect "worker_list shows its session" "$(tool worker_list '{}')" '"sessionId":"'"$wsession"'"'
expect "and no longer a launch" "$(tool worker_list '{}' | grep -c launchedNotReported)" "0"
expect "a started worker takes a message" "$(tool worker_send '{"sessionId":"'"$wsession"'","text":"Fix it"}')" '"sent":true'
expect "typed into its prompt" "$(worker_typed 'Fix it')" "1"
for _ in $(seq 50); do [ "$(admin live/$MAC/$wsession/state)" = '"working"' ] && break; sleep 0.1; done
expect "while its turn runs it takes none" "$(tool worker_send '{"sessionId":"'"$wsession"'","text":"Later"}')" "error: the worker is busy (Working)"
interrupted=$(tool worker_interrupt '{"sessionId":"'"$wsession"'"}')
expect "an interrupt waits for its prompt" "$interrupted" '"state":"idle at its prompt"'
expect "and shows it" "$interrupted" "Interrupted"
expect "the interrupted worker is idle" "$(live_of $wsession '"idle"')" '"state":"idle"'
expect "and takes a message again" "$(tool worker_send '{"sessionId":"'"$wsession"'","text":"Do this instead"}')" '"sent":true'
expect "typed into its prompt" "$(worker_typed 'Do this instead')" "1"
for _ in $(seq 50); do [ "$(admin live/$MAC/$wsession/state)" = '"working"' ] && break; sleep 0.1; done
env -u TMUX tmux -S "$(cat worker-tmux)" send-keys -t "$wpane" Escape
sleep 4
expect "Esc at its terminal leaves it working for the daemon" "$(admin live/$MAC/$wsession/state)" '"working"'
expect "until its screen shows the prompt: a message goes in" "$(tool worker_send '{"sessionId":"'"$wsession"'","text":"Third"}')" '"sent":true'
for _ in $(seq 50); do [ "$(admin live/$MAC/$wsession/state)" = '"working"' ] && break; sleep 0.1; done
expect "stopped again" "$(tool worker_interrupt '{"sessionId":"'"$wsession"'"}')" '"state":"idle at its prompt"'
tool worker_send '{"sessionId":"'"$wsession"'","text":"Early essay"}' > /dev/null
for _ in $(seq 50); do [ "$(admin live/$MAC/$wsession/state)" = '"working"' ] && break; sleep 0.1; done
early=$(tool worker_interrupt '{"sessionId":"'"$wsession"'"}')
expect "a message stopped before its answer is given back" "$early" '"givenBack":"Early essay"'
expect "and cleared from its prompt box (the last ❯ line)" "[$(echo "$early" | field screen | grep '❯' | tail -1)]" "[❯]"
expect "the next message goes in alone" "$(tool worker_send '{"sessionId":"'"$wsession"'","text":"After it"}')" '{"sent":true}'
expect "typed as it is" "$(worker_typed '^After it$')" "1"
for _ in $(seq 50); do [ "$(admin live/$MAC/$wsession/state)" = '"working"' ] && break; sleep 0.1; done
tool worker_interrupt '{"sessionId":"'"$wsession"'"}' > /dev/null
tool worker_send '{"sessionId":"'"$wsession"'","text":"Early two"}' > /dev/null
for _ in $(seq 50); do [ "$(admin live/$MAC/$wsession/state)" = '"working"' ] && break; sleep 0.1; done
env -u TMUX tmux -S "$(cat worker-tmux)" send-keys -t "$wpane" Escape
sleep 4
expect "a message given back by an Esc at its terminal is cleared before the next" \
  "$(tool worker_send '{"sessionId":"'"$wsession"'","text":"Last"}')" '"cleared":"Early two"'
expect "which goes in alone" "$(worker_typed '^Last$')" "1"
# A turn that ends with no Stop the daemon heard (a hook that never ran, or never reached it) is read from the
# transcript once the worker shows its prompt, and goes to Otto as its Stop would have; every finish decision is in
# daemon.log. The next message Claude Code suggests, dimmed in the box, is no text to clear.
for _ in $(seq 50); do [ "$(admin live/$MAC/$wsession/state)" = '"working"' ] && break; sleep 0.1; done
tool worker_interrupt '{"sessionId":"'"$wsession"'"}' > /dev/null
tool worker_send '{"sessionId":"'"$wsession"'","text":"Finish it"}' > /dev/null
expect "a turn whose Stop never came reaches Otto" "$(heard 'the menu is fixed' 100)" "REPORT"
expect "as its Stop" "$(admin relay/home-mac | python3 -c '
import json,sys; print(next((r["event"] for r in (json.load(sys.stdin) or {}).values() if "the menu is fixed" in r["text"]), ""))')" "Stop"
expect "the daemon says it came with no Stop" "$(grep -c "finish: ${wsession:0:8} (task $task) its turn that ended .* came with no Stop" daemon.log)" "1"
expect "and what it decided" "$(grep -c "finish: ${wsession:0:8} (task $task) Stop: REPORT done, verified → relayed to Otto's Mac" daemon.log)" "1"
expect "the worker is done, its report said so" "$(live_of $wsession '"done"')" '"state":"done"'
sleep 3
expect "decided once" "$(grep -c "finish: ${wsession:0:8} (task $task) Stop:" daemon.log)" "1"
expect "a suggestion in the prompt box is no text to clear" "$(tool worker_send '{"sessionId":"'"$wsession"'","text":"Next one"}')" '{"sent":true}'
expect "and the message goes in as it is" "$(worker_typed '^Next one$')" "1"

# A worker leads on Opus with Sonnet subagents, and its brief ends with the report it is asked for.
ltask=$(tool task_create '{"title":"Lead","project":"Proj"}' | field taskId)
tool worker_start '{"taskId":"'"$ltask"'","cwd":"'"$WORK/proj"'","prompt":"WORKER lead","alias":"work"}' > /dev/null
for _ in $(seq 50); do grep -q 'WORKER lead' started-env.txt 2>/dev/null && break; sleep 0.1; done
expect "a worker leads on Opus with Sonnet subagents" "$(grep 'WORKER lead' started-env.txt)" "sonnet 1 1 --model opus"
expect "and its brief ends with the report" "$(cat started-env.txt)" "End every turn with this report"

now=$(($(date +%s) * 1000))
admin_put macs/away '{"name":"Work Mac","aliases":{"work":"acc-work"},"startedAt":1,"lastSeenAt":'"$((now - 5 * 3600 * 1000))"'}'
admin_put macs/here '{"name":"Desk Mac","aliases":{"work":"acc-work"},"startedAt":1,"lastSeenAt":'"$now"'}'
away=$(tool worker_start '{"taskId":"'"$task"'","cwd":"~/proj","prompt":"go","alias":"work","mac":"Work Mac"}')
expect "a start for an offline Mac is refused" "$away" "error: Work Mac is offline: its daemon was last seen 5 h ago"
expect "saying nothing was sent" "$away" "Nothing was sent. With \`queue: true\`"
expect "and nothing is" "$(admin relay/away)" "null"
expect "queued, it waits for that Mac" "$(tool worker_start '{"taskId":"'"$task"'","cwd":"~/proj","prompt":"go","alias":"work","mac":"Work Mac","queue":true}')" '"state":"queued: that Mac is offline"'
expect "in its relay" "$(admin relay/away)" '"kind":"start"'
expect "an online Mac is relayed to" "$(tool worker_start '{"taskId":"'"$task"'","cwd":"~/proj","prompt":"go","alias":"work","mac":"Desk Mac"}')" '"state":"relayed, not started yet"'

# A start queued for this Mac while its daemon was down runs once it is back, and Otto hears its session.
# `home-mac`, whose seal and sign key here are the phone's one.
POINT=$(openssl ec -in key.pem -pubout -outform DER 2>/dev/null | python3 -c 'import base64,sys; print(base64.urlsafe_b64encode(sys.stdin.buffer.read()[-65:]).rstrip(b"=").decode())')
OTTO_KID=$(echo "{\"seal\":\"$POINT\",\"sign\":\"$POINT\"}" | MAC=home-mac pub_kid)
admin_put macs/home-mac "{\"name\":\"Otto Mac\",\"aliases\":{},\"startedAt\":1,\"lastSeenAt\":$now,\"keys\":{\"kid\":\"$OTTO_KID\",\"seal\":\"$POINT\",\"sign\":\"$POINT\"}}"
admin_put "relay/$MAC/unsigned" '{"kind":"start","fromMacId":"home-mac","fromMac":"Otto Mac","text":"WORKER forged","taskId":"t-forged","cwd":"'"$WORK/proj"'","alias":"work","project":"Proj","createdAt":'"$now"'}'
for _ in $(seq 50); do [ "$(admin relay/$MAC/unsigned)" = null ] && break; sleep 0.1; done
expect "a relay nobody trusted signed is deleted, and starts nothing" "$(admin relay/$MAC/unsigned) $(grep -c 'Start from Otto Mac refused' daemon.log)" "null 1"
admin_put macs/$MAC/keys null
expect "another computer is not obeyed before it is trusted here" "$($BIN trust | grep 'Otto Mac')" "not trusted"
expect "by the kid its screen shows" "$($BIN trust "$OTTO_KID")" "Otto Mac is trusted here"
kill $daemon; wait $daemon
relay_in queued '{"kind":"start","fromMacId":"home-mac","fromMac":"Otto Mac","text":"WORKER queued","taskId":"t-queued","cwd":"'"$WORK/proj"'","alias":"work","project":"Proj","createdAt":'"$((now - 3 * 3600 * 1000))"'}'
$BIN daemon >> daemon.log 2>&1 & daemon=$!
expect "the queued start runs once the daemon is back" "$(heard 'asked for 3 h ago' 200)" "Worker for Proj started on "
expect "a restart keeps the keys: read, not made" "$(admin macs/$MAC/keys | pub_kid) $(grep -c "keys: made" daemon.log)" "$kid 1"
expect "and Otto hears its session" "$(heard 'asked for 3 h ago')" ": session w"
expect "its relay is taken" "$(admin relay/$MAC/queued)" "null"
relay_in nowhere '{"kind":"start","fromMacId":"home-mac","fromMac":"Otto Mac","text":"go","taskId":"t-queued","cwd":"'"$WORK/gone"'","alias":"work","project":"Proj","createdAt":'"$now"'}'
expect "a start that cannot run is said" "$(heard 'could not start')" "Worker for Proj could not start on "
expect "with why" "$(heard 'could not start')" "no folder $WORK/gone"

# An outage: turns a network drop broke wait for the network — google.com, here the test's server, stopped — and go
# on once it answers: `continue` typed into each pane. The outage log keeps what broke, with the line the session
# showed before; Otto hears of it in one notice. A turn resumed that fails again with the network up counts: the third
# time it is not resumed but told — to Otto, and the phone gets a Retry.
TS3="$WORK/tmux3.sock"
pane_of() { env -u TMUX tmux -S "$TS3" new-session -d -P -F '#{pane_id}' -x 120 -y 30 -s "$1" "exec cat > '$WORK/$1-typed.txt'"; }
continued() { for _ in $(seq ${3:-60}); do [ "$(grep -c continue "$1-typed.txt")" -ge "$2" ] && break; sleep 0.1; done; grep -c continue "$1-typed.txt"; }
outages="$WORK/.config/otto/outages.jsonl"
logged() { grep "\"sessionId\":\"$1\"" "$outages" | grep -c "\"event\":\"$2\""; }
ask_of() { for _ in $(seq 50); do id=$(admin asks | python3 -c 'import json,sys; print(next((k for k, v in (json.load(sys.stdin) or {}).items() if v.get("sessionId") == sys.argv[1]), ""))' "$1"); [ -n "$id" ] && break; sleep 0.1; done; echo "$id"; }
in_ts3() { fail_hook TMUX="$TS3,1,0" TMUX_PANE="$1" "${@:2}"; }
P1=$(pane_of o1); P2=$(pane_of o2)
echo '{"session_id":"o1","cwd":"/Users/me/Projects/otto","transcript_path":"'"$WORK/o1.jsonl"'","hook_event_name":"UserPromptSubmit","prompt":"Build the app"}' \
  | live_hook UserPromptSubmit OTTO_TASK="$task" TMUX="$TS3,1,0" TMUX_PANE="$P1"
net_down
failed o1 server_error | in_ts3 "$P1" OTTO_TASK="$task"
failed o2 unknown | in_ts3 "$P2"
for _ in $(seq 50); do [ "$(logged o2 broke)" = 1 ] && break; sleep 0.1; done
expect "a broken turn is in the outage log" "$(grep '"sessionId":"o1"' "$outages" | grep '"event":"broke"')" '"project":"otto"'
expect "with its error" "$(grep '"sessionId":"o1"' "$outages" | grep '"event":"broke"')" '"error":"server_error"'
expect "and the line it showed before" "$(grep '"sessionId":"o1"' "$outages" | grep '"event":"broke"')" '"lastLine":"Build the app"'
sleep 3
expect "with the network gone nothing is typed" "$(continued o1 1 1)$(continued o2 1 1)" "00"
expect "the network is asked for again" "$([ "$(grep -c 'google.com does not answer' daemon.log)" -ge 2 ] && echo yes)" "yes"
expect "and the outage logged" "$(grep -c '"event":"down"' "$outages")" "1"
net_up
expect "once it answers, every turn goes on" "$(continued o1 1)$(continued o2 1)" "11"
expect "Otto hears of the outage in one notice" "$(heard 'The network is back')" "The network is back on "
expect "with what broke" "$(heard 'The network is back')" "Broke: otto o1 (server_error), otto o2 (unknown)."
expect "and what went on" "$(heard 'The network is back')" 'Resumed (`continue`): otto o1, otto o2.'
expect "the log says they went on" "$(logged o1 resumed)$(logged o2 resumed)" "11"
failed o1 server_error | in_ts3 "$P1" OTTO_TASK="$task"
expect "a resumed turn failing again, the network up, goes on again" "$(continued o1 2)" "2"
failed o1 server_error | in_ts3 "$P1" OTTO_TASK="$task"
expect "a second time" "$(continued o1 3)" "3"
failed o1 server_error | in_ts3 "$P1" OTTO_TASK="$task"
ask=$(ask_of o1)
expect "the third time it is not resumed" "$(continued o1 4 20)" "3"
expect "but Otto hears it" "$(heard 'keeps failing')" "otto o1 (o1) keeps failing with the network up: server_error again after 3 resumes"
expect "and the phone gets a Retry" "$(admin asks/$ask)" '"options":[{"id":"retry","label":"Retry"}]'
expect "the log says it was given up" "$(logged o1 gaveUp)" "1"
echo "$user_turn" >> o1.jsonl
for _ in $(seq 30); do [ "$(admin asks/$ask)" = null ] && break; sleep 0.1; done
# resumeSessions off: a session that is not Otto's worker is left to the phone; a worker still goes on.
P3=$(pane_of o3); P4=$(pane_of o4)
echo '{"resumeSessions":false}' > .config/otto/daemon.json
failed o3 overloaded | in_ts3 "$P3"
failed o4 overloaded | in_ts3 "$P4" OTTO_TASK="$task"
ask=$(ask_of o3)
expect "with resumeSessions off, another session is left to the phone" "$(admin asks/$ask)" '"title":"otto: overloaded"'
expect "logged so" "$(grep '"sessionId":"o3"' "$outages" | grep '"event":"left"')" '"why":"resumeSessions is off"'
expect "Otto's worker still goes on" "$(continued o4 1)" "1"
expect "the other is not typed into" "$(continued o3 1 1)" "0"
rm .config/otto/daemon.json; echo "$user_turn" >> o3.jsonl
# A turn an API error ended is a failure though its hook is `Stop`, as older Claude Code ran it.
P5=$(pane_of o5); api_error server_error >> o5.jsonl
printf '{"session_id":"o5","cwd":"/Users/me/Projects/otto","transcript_path":"%s","hook_event_name":"Stop","last_assistant_message":"API Error: Connection lost"}' "$WORK/o5.jsonl" \
  | env -u TMUX -u TMUX_PANE CLAUDE_CODE_SESSION_ATTENDED=1 CLAUDE_CONFIG_DIR="$WORK/.claude-work" TMUX="$TS3,1,0" TMUX_PANE="$P5" "$BIN" hook Stop > /dev/null
expect "an error's Stop goes on like a failure" "$(continued o5 1)" "1"
expect "logged as broken" "$(logged o5 broke)" "1"
# The resumed turn's Stop can run before its answer is written, the transcript still ending in the error: what the
# hook says the turn ended with decides.
printf '{"session_id":"o5","cwd":"/Users/me/Projects/otto","transcript_path":"%s","hook_event_name":"Stop","last_assistant_message":"ok"}' "$WORK/o5.jsonl" \
  | env -u TMUX -u TMUX_PANE CLAUDE_CODE_SESSION_ATTENDED=1 CLAUDE_CONFIG_DIR="$WORK/.claude-work" TMUX="$TS3,1,0" TMUX_PANE="$P5" "$BIN" hook Stop > /dev/null & ok_stop=$!
sleep 2
expect "a Stop that says the turn ended well is no failure, though the transcript still ends in one" "$(logged o5 broke)$(continued o5 2 1)" "11"
kill $ok_stop 2>/dev/null; wait $ok_stop 2>/dev/null
env -u TMUX tmux -S "$TS3" kill-server

# A worker silent mid-turn — no hook, its transcript not growing, no token on its screen; here for 3 s — is shown to
# Otto once per silence. Time inside a shell command its turn waits on is no silence: a wait 4 times as long is told.
kill $daemon; wait $daemon
OTTO_SILENT_AFTER=3 $BIN daemon >> daemon.log 2>&1 & daemon=$!
for _ in $(seq 50); do tool worker_list '{}' > /dev/null 2>&1 && break; sleep 0.1; done
silent_count() { admin relay/home-mac | python3 -c "
import json,sys; print(sum(1 for r in (json.load(sys.stdin) or {}).values() if sys.argv[1] in r['text']))" "$1) has taken no step for"; }
hung=$(tool worker_start '{"taskId":"'"$task"'","cwd":"'"$WORK/proj"'","prompt":"WORKER hang","alias":"work"}')
hsession=$(echo "$hung" | field sessionId)
tool worker_send '{"sessionId":"'"$hsession"'","text":"Hang here"}' > /dev/null
expect "a worker silent mid-turn is shown to Otto" "$(heard "$hsession) has taken no step" 100)" "while working: no tool call, no output, no hook."
expect "with its screen" "$(heard "$hsession) has taken no step")" "Hang here"
sleep 3
expect "once per silence" "$(silent_count "$hsession")" "1"
echo '{"session_id":"'"$hsession"'","cwd":"'"$WORK/proj"'","hook_event_name":"PreToolUse","tool_name":"Read","tool_input":{"file_path":"x"}}' \
  | live_hook PreToolUse OTTO_TASK="$task" > /dev/null
for _ in $(seq 100); do [ "$(silent_count "$hsession")" -ge 2 ] && break; sleep 0.1; done
expect "a step starts a new silence, told again" "$(silent_count "$hsession")" "2"
echo '{"type":"assistant","message":{"content":[{"type":"tool_use","id":"b1","name":"Bash","input":{"command":"otto queue -- ./gradlew assembleDebug"}}]}}' >> "$hsession.jsonl"
sleep 6
expect "time inside a shell command is no silence" "$(silent_count "$hsession")" "2"
expect "but a wait 4 times as long is told" "$(heard 'waiting on `otto queue' 150)" 'waiting on `otto queue -- ./gradlew assembleDebug`.'
tool worker_interrupt '{"sessionId":"'"$hsession"'"}' > /dev/null

# Action cards: posted as Otto would (`otto action post`); a run is a signed runAction carrying the card's digest. A
# card's minute is a second here (OTTO_ACTION_MINUTE).
card_state() { for _ in $(seq ${3:-100}); do [ "$(admin actions/$1/state)" = "\"$2\"" ] && break; sleep 0.1; done; admin actions/$1/state; }
mkdir -p act Documents
cat > act/tag.sh <<'SH'
#!/bin/sh
echo "version=$1 notes=$OTTO_INPUT_NOTES card=$OTTO_ACTION"
echo "path=$PATH"
echo "on stderr" >&2
SH
chmod +x act/tag.sh
cat > card.json <<JSON
{"title":"Tag the release","purpose":"Tags it.","program":"~/act/tag.sh","args":[{"input":"version"}],"cwd":"~/act",
 "inputs":[{"id":"version","label":"Version","kind":"text","placeholder":"2.4.0"},
           {"id":"notes","label":"Notes","kind":"choice","options":["Fixes","Features"]}]}
JSON
posted=$($BIN action post card.json 2>&1)
expect "a card is posted" "$posted" '"state":"open"'
a1=$(echo "$posted" | field actionId)
card=$(admin actions/$a1)
# verify_card <card> <sign key> — openssl's word on a card's signature, checked as the phone does: the card without
# state, result, updatedAt and signature, as RFC 8785 JSON, against the Mac's sign key.
verify_card() {
  python3 - "$1" "$2" <<'PY'
import base64, json, subprocess, sys, tempfile
card, sign = json.loads(sys.argv[1]), json.loads(sys.argv[2])
signature = base64.b64decode(card.pop("signature", ""))
for name in ("state", "result", "updatedAt"):
    card.pop(name, None)
text = json.dumps(card, sort_keys=True, separators=(",", ":"), ensure_ascii=False).encode()
point = base64.urlsafe_b64decode(sign + "=" * (-len(sign) % 4))
der = bytes.fromhex("3059301306072a8648ce3d020106082a8648ce3d030107034200") + point
folder = tempfile.mkdtemp(dir=".")
with open(f"{folder}/key.pem", "w") as key:
    key.write("-----BEGIN PUBLIC KEY-----\n" + base64.b64encode(der).decode() + "\n-----END PUBLIC KEY-----\n")
open(f"{folder}/signature", "wb").write(signature)
open(f"{folder}/text", "wb").write(text)
run = subprocess.run(["openssl", "dgst", "-sha256", "-verify", f"{folder}/key.pem", "-signature", f"{folder}/signature", f"{folder}/text"], capture_output=True, text=True)
# LibreSSL says "Error Verifying Data" where OpenSSL says "Verification Failure": either is a refusal.
print("Verified OK" if run.returncode == 0 and "Verified OK" in run.stdout else "Verification Failure")
PY
}
sign_key=$(admin macs/$MAC/keys/sign)
expect "the card is signed with this Mac's keys" "$card" '"kid":"'"$kid"'"'
expect "openssl verifies its signature with the key in /macs" "$(verify_card "$card" "$sign_key")" "Verified OK"
expect "a card changed in Firebase does not verify" "$(verify_card "${card/Tag the release/Wipe the disk}" "$sign_key")" "Verification Failure"
expect "its node is written by this Mac" "$card" '"macId":"'"$MAC"'"'
expect "with its program in the home folder as ~" "$card" '"program":"~/act/tag.sh"'
expect "its folder" "$card" '"cwd":"~/act"'
expect "and the script's whole text" "$card" 'notes=$OTTO_INPUT_NOTES'
expect "it is pushed" "$(grep 'push skipped' daemon.log | grep -m1 -c '"kind":"action","id":"'"$a1"'"')" "1"
expect "kept on the Mac, with its script's copy" "$(ls .config/otto/actions/ | grep -c -- "$a1")" "2"
d1=$(echo "$card" | field digest)
echo 'echo CHANGED AFTER' >> act/tag.sh
cmd ca1 runAction '{"actionId":"'"$a1"'","digest":"0000","inputs":{"version":"2.4.0","notes":"Fixes"}}'
expect "a run with another digest is refused" "$(result ca1)" 'its digest differs'
cmd ca2 runAction '{"actionId":"'"$a1"'","digest":"'"$d1"'","inputs":{"version":"2.4.0"}}'
expect "a run missing an input is refused" "$(result ca2)" 'no value for Notes'
cmd ca3 runAction '{"actionId":"'"$a1"'","digest":"'"$d1"'","inputs":{"version":"2.4.0","notes":"Other"}}'
expect "a choice not among its options is refused" "$(result ca3)" 'not one of its options'
expect "the card stays open" "$(admin actions/$a1/state)" '"open"'
cmd ca4 runAction '{"actionId":"'"$a1"'","digest":"'"$d1"'","inputs":{"version":"2.4.0","notes":"Fixes"}}' expired
expect "an expired command runs nothing" "$(result ca4)" '"error":"expired","state":"rejected"'
cmd ca5 runAction '{"actionId":"'"$a1"'","digest":"'"$d1"'","inputs":{"version":"2.4.0","notes":"Fixes"}}' tampered
expect "nor one its signature does not cover" "$(result ca5)" 'the signature does not verify'
cmd ca6 runAction '{"actionId":"'"$a1"'","digest":"'"$d1"'","inputs":{"version":"2.4.0","notes":"Fixes"}}'
expect "the run the owner signed is taken" "$(result ca6)" '"state":"done"'
expect "and runs to its end" "$(card_state $a1 done)" '"done"'
out=$(admin actions/$a1/result)
expect "with the input as its argument and in its environment" "$out" 'version=2.4.0 notes=Fixes card='"$a1"
expect "on the fixed PATH" "$out" 'path=/usr/bin:/bin:/usr/sbin:/sbin:/opt/homebrew/bin:/usr/local/bin'
expect "stderr with stdout" "$out" 'on stderr'
expect "its exit code" "$out" '"exitCode":0'
expect "the copy made with the card ran, not the file changed after" "$(echo "$out" | grep -c 'CHANGED AFTER')" "0"
expect "Otto hears how it ended" "$(heard 'ran: done, exit 0')" "The card «Tag the release» ($a1) on "
expect "as a notice that names the card" "$(admin relay/home-mac)" '"actionId":"'"$a1"'"'
cp ca6.cmd ca6-again.cmd
curl -s -o /dev/null -X PUT "$B/commands/$MAC/ca6.json?$NS&auth=$(tok stranger)" -d @ca6-again.cmd
sleep 1
expect "the same command written again runs nothing" "$(grep -c "actions: $a1 runs" daemon.log)" "1"
cmd ca7 runAction '{"actionId":"'"$a1"'","digest":"'"$d1"'","inputs":{"version":"2.4.1","notes":"Fixes"}}'
expect "a card runs once" "$(result ca7)" '"error":"the card is done"'

a2=$(echo '{"title":"Disk","purpose":"How full.","program":"df","args":["-h","/"]}' > card2.json; $BIN action post card2.json | field actionId)
cmd ca8 declineAction '{"actionId":"'"$a2"'"}'
expect "a card is declined" "$(result ca8)" '"state":"done"'
expect "and closed" "$(card_state $a2 declined)" '"declined"'
expect "Otto hears it" "$(heard "declined the card «Disk» ($a2)")" "The owner declined"
d2=$(admin actions/$a2/digest | tr -d '"')
cmd ca9 runAction '{"actionId":"'"$a2"'","digest":"'"$d2"'"}'
expect "a declined card does not run" "$(result ca9)" '"error":"the card is declined"'
a3=$(echo '{"title":"Soon gone","purpose":"Expires.","program":"true","minutes":1}' > card3.json; $BIN action post card3.json | field actionId)
expect "a card not run in its time expires" "$(card_state $a3 expired 60)" '"expired"'
expect "saying so" "$(admin actions/$a3/result/error)" 'not run within its 1 minute'
expect "Otto hears that too" "$(heard "($a3)")" "expired: the owner did not run it"
cmd ca10 runAction '{"actionId":"'"$a3"'","digest":"x"}'
expect "an expired card does not run" "$(result ca10)" '"error":"the card is expired"'
a4=$(echo '{"title":"Exits 3","purpose":"Fails.","program":"/bin/sh","args":["-c","echo half; exit 3"]}' > card4.json; $BIN action post card4.json | field actionId)
cmd ca11 runAction '{"actionId":"'"$a4"'","digest":"'"$(admin actions/$a4/digest | tr -d '"')"'"}'
expect "a card that exits non-zero has failed" "$(card_state $a4 failed)" '"failed"'
expect "with its exit code and output" "$(admin actions/$a4/result)" '"exitCode":3'
expect "Otto hears its output" "$(heard "($a4)")" "half"

# A card for another Mac goes there through /relay; this Mac makes the cards relayed to it, or tells Otto why not.
sent=$(tool action_request '{"title":"Clear the cache","purpose":"Disk is full.","program":"rm","args":["-rf","~/.gradle/caches"],"mac":"Desk Mac","taskId":"t-act"}')
expect "a card for another Mac is relayed" "$sent" "sent to Desk Mac"
expect "as an action relay, with its id" "$(admin relay/here)" '"kind":"action"'
expect "carrying the card's id" "$(admin relay/here)" '"actionId":"'"$(echo "$sent" | field actionId)"'"'
relay_in act-in '{"kind":"action","fromMacId":"home-mac","fromMac":"Otto Mac","text":"{\"title\":\"From Otto\",\"purpose\":\"Relayed.\",\"program\":\"true\"}","taskId":"t-act","actionId":"-Relayed0000000000001","createdAt":'"$now"'}'
expect "this Mac makes a card relayed to it" "$(card_state -Relayed0000000000001 open)" '"open"'
expect "under the id Otto's Mac gave it, in the task" "$(admin actions/-Relayed0000000000001/taskId)" '"t-act"'
relay_in act-bad '{"kind":"action","fromMacId":"home-mac","fromMac":"Otto Mac","text":"{\"title\":\"Bad\",\"purpose\":\"Relayed.\",\"program\":\"no-such-tool\"}","taskId":"t-act","actionId":"-Relayed0000000000002","createdAt":'"$now"'}'
expect "one it cannot make, Otto hears why" "$(heard 'was not made on')" "no program no-such-tool"
expect "in a notice naming the card" "$(admin relay/home-mac)" '"actionId":"-Relayed0000000000002"'
cmd ca12 declineAction '{"actionId":"-Relayed0000000000001"}'
expect "the relayed card is declined like any" "$(card_state -Relayed0000000000001 declined)" '"declined"'
expect "the Mac a card is relayed to signs it" "$(verify_card "$(admin actions/-Relayed0000000000001)" "$sign_key")" "Verified OK"

# New keys: in /macs at once, new cards signed with them; a card signed before still verifies with the old key, but
# a phone that pinned the old one sees another kid on the new cards — and pairs again.
rotated=$($BIN seal rotate --yes)
kid2=$(admin macs/$MAC/keys/kid | tr -d '"')
expect "otto seal rotate makes new keys" "$rotated" "New keys. This Mac's keys — kid $kid2"
expect "with a new kid" "$([ -n "$kid2" ] && [ "$kid2" != "$kid" ] && echo new)" "new"
expect "and says every phone pairs again" "$rotated" "Pair every phone here again"
expect "a card signed before still verifies with the old key" "$(verify_card "$(admin actions/$a1)" "$sign_key")" "Verified OK"
a8=$(echo '{"title":"After the rotation","purpose":"Signed anew.","program":"true"}' > card8.json; $BIN action post card8.json | field actionId)
expect "a new card carries the new kid" "$(admin actions/$a8/kid)" "\"$kid2\""
expect "and verifies with the new key only" "$(verify_card "$(admin actions/$a8)" "$(admin macs/$MAC/keys/sign)") / $(verify_card "$(admin actions/$a8)" "$sign_key")" "Verified OK / Verification Failure"
cmd ca13 declineAction '{"actionId":"'"$a8"'"}'
card_state $a8 declined > /dev/null
kid=$kid2

refused() { echo "$1" > bad.json; $BIN action post bad.json 2>&1; }
expect "a password input is refused" "$(refused '{"title":"T","purpose":"P","program":"true","inputs":[{"id":"pw","label":"GitLab password","kind":"text"}]}')" "reads like a secret"
expect "a secret input is refused" "$(refused '{"title":"T","purpose":"P","program":"true","inputs":[{"id":"s","label":"S","kind":"secret"}]}')" "the sealed input"
expect "a folder under ~/Documents is refused" "$(refused '{"title":"T","purpose":"P","program":"true","cwd":"~/Documents"}')" "under ~/Documents"
expect "a program that is not there is refused" "$(refused '{"title":"T","purpose":"P","program":"no-such-tool"}')" "no program no-such-tool"
for n in 1 2 3 4; do refused '{"title":"Open '"$n"'","purpose":"P","program":"true"}' > /dev/null; done
expect "five cards may be open" "$(refused '{"title":"Open 5","purpose":"P","program":"true"}')" '"state":"open"'
expect "a sixth is refused" "$(refused '{"title":"Open 6","purpose":"P","program":"true"}')" "5 cards are open on"

# A session the phone starts gets the same MCP protection as a worker: the project's servers nobody approved off.
cmd c40 newSession '{"alias":"ci","cwd":"'"$WORK/proj"'","text":"Look here."}'
expect "the phone's new session starts" "$(result c40)" '"state":"done"'
for _ in $(seq 50); do grep -q 'Look here.' started.txt && break; sleep 0.1; done
expect "without the project's servers nobody approved" "$(grep 'Look here.' started.txt)" \
  "--settings {\"enabledMcpjsonServers\":[\"approved\"],\"disabledMcpjsonServers\":[\"dummy\"]} Look here."
for socket in "$WORK"/tmux*.sock; do env -u TMUX tmux -S "$socket" kill-server 2>/dev/null; done

# Event triage, on the Mac Otto runs on (the daemon again, with an `assistant.json`; Otto's session is the fake
# claude, which keeps what it is sent in `otto-heard.txt`): a worker's report, on its Stop, is read by the daemon.
# Done and verified closes the task and tells the owner in the main chat, Otto not woken; a question wakes Otto
# at once with the report's block, not the message.
kill $daemon; wait $daemon 2>/dev/null
echo '{"alias":"work","cwd":"'"$WORK/proj"'"}' > .config/otto/assistant.json
$BIN daemon >> daemon.log 2>&1 & daemon=$!
for _ in $(seq 100); do [ "$(admin assistant/macId)" = "\"$MAC\"" ] && break; sleep 0.1; done
for _ in $(seq 400); do grep -q 'assistant: session new' daemon.log && break; sleep 0.1; done
otto_heard() { for _ in $(seq ${2:-100}); do grep -q "$1" otto-heard.txt 2>/dev/null && break; sleep 0.1; done; cat otto-heard.txt 2>/dev/null; }
stop_with() { python3 -c 'import json,sys; print(json.dumps({"session_id":sys.argv[1],"cwd":sys.argv[2],"transcript_path":sys.argv[3],"hook_event_name":"Stop","stop_hook_active":False,"last_assistant_message":sys.argv[4]}))' "$1" "$WORK/proj" "$WORK/$1.jsonl" "$2" \
  | live_hook Stop OTTO_TASK="$3"; }
ttask=$(tool task_create '{"title":"Fix the login","project":"Proj"}' | field taskId)
stop_with tr1 $'Fixed.\n\nREPORT\nstate: done\nchanged:\n- the login waits for its token\nverified: cargo test — log.txt' "$ttask" > /dev/null
for _ in $(seq 50); do admin tasks/$ttask | grep -q '"state":"done"' && break; sleep 0.1; done
expect "a worker's done and verified report closes its task" "$(admin tasks/$ttask)" '"state":"done"'
expect "with the report's line as its summary" "$(admin tasks/$ttask)" '"summary":"the login waits for its token"'
for _ in $(seq 50); do admin inbox/d3 | grep -q '✓ Fix the login' && break; sleep 0.1; done
expect "the main chat gets Otto's line: the title and the summary" "$(admin inbox/d3 | python3 -c '
import json,sys; print(next((m["text"] + " / " + str(m.get("taskId")) + " " + m.get("aboutTaskId", "") for m in (json.load(sys.stdin) or {}).values() if m.get("kind") == "otto" and m["text"].startswith("✓ Fix the login")), ""))')" \
  "✓ Fix the login — the login waits for its token / None $ttask"
sleep 2
expect "and Otto is not woken for it" "$(otto_heard 'Worker tr1' 1 | grep -c 'finished its turn')" "0"
stop_with tr1 $'Long text that must not reach Otto.\n\nREPORT\nstate: question\nquestion: which branch? — recommend: main' "$ttask" > /dev/null
expect "a question in a report wakes Otto at once" "$(otto_heard 'finished its turn: question')" "finished its turn: question"
expect "with the recommendation" "$(cat otto-heard.txt)" "recommends: main"
expect "and the block, not the message" "$(grep -c 'Long text that must not reach Otto' otto-heard.txt)" "0"

# What the owner's chat shows: a done, a question, a failure — never a worker's plain turn end. One that ends `working`
# stays quiet in its task's thread, and reaches Otto as one short line per worker with the next message, the owner's.
# Otto's dots: `typing` on `/assistant` from the owner's message until the answer lands, on a worker while its turn
# runs. A `-` is no message. A file dropped into the app is stored for the day, and the message carries its path.
chat=.config/otto/assistant/chat.jsonl
request() { python3 - "$1" <<'PY'
import json, socket, sys
connection = socket.socket(socket.AF_UNIX)
connection.connect("daemon.sock")
connection.sendall((sys.argv[1] + "\n").encode())
data = b""
while chunk := connection.recv(65536):
    data += chunk
print(data.decode().splitlines()[0])
PY
}
inbox_with() { admin inbox/d3 | python3 -c 'import json,sys; print(sum(1 for m in (json.load(sys.stdin) or {}).values() if sys.argv[1] in m.get("text", "")))' "$1"; }
block_with() { otto_heard "$1" > /dev/null; python3 -c 'import sys; print(next((b for b in open("otto-heard.txt").read().split("=====\n") if sys.argv[1] in b), ""))' "$1"; }
wtask=$(tool task_create '{"title":"Apply the design","project":"Proj"}' | field taskId)
for n in 1 2; do stop_with tw1 $'Lane '"$n"$'.\n\nREPORT\nstate: working\nchanged:\n- lane '"$n"$' goes on' "$wtask" > /dev/null; done
stop_with tw2 $'REPORT\nstate: working\nchanged:\n- the tests run' "$wtask" > /dev/null
for _ in $(seq 50); do [ "$(grep -c 'finish: tw' daemon.log)" -ge 3 ] && break; sleep 0.1; done
expect "a turn that ends working is kept from the owner's chat" "$(grep 'finish: tw1' daemon.log | tail -1)" "REPORT working, not verified → Otto hears of it with its next message; not in the owner's chat"
sleep 1
expect "the phone gets no message of it" "$(inbox_with 'Worker tw')" "0"
expect "its task's thread keeps it, quiet" "$(grep 'Worker tw1' $chat | tail -1)" '"quiet":true'
expect "and Otto is not woken for it" "$(grep -c 'Worker tw' otto-heard.txt)" "0"
$BIN send "Answer me: how are the lanes?" > /dev/null
lanes=$(block_with 'how are the lanes')
expect "the owner's next message carries one line per worker" "$(echo "$lanes" | grep -c 'Worker tw1')" "1"
expect "its last turn's, short, with the task" "$lanes" "- Worker tw1 in proj (task $wtask): working — lane 2 goes on"
expect "and the other worker's" "$lanes" "- Worker tw2 in proj (task $wtask): working — the tests run"
for _ in $(seq 50); do grep -q '"text":"Here."' $chat && break; sleep 0.1; done
expect "Otto's answer lands in the chat" "$(grep -c '"text":"Here."' $chat)" "1"
expect "and the dots go with it" "$(admin assistant/typing)" "null"
$BIN send "Take your time, then: Answer me" > /dev/null
expect "Otto shows its dots while it writes to the owner" "$(for _ in $(seq 10); do [ "$(admin assistant/typing)" = true ] && break; sleep 0.1; done; admin assistant/typing)" "true"
for _ in $(seq 50); do [ "$(grep -c '"text":"Here."' $chat)" = 2 ] && break; sleep 0.1; done
expect "until its answer lands" "$(grep -c '"text":"Here."' $chat) $(admin assistant/typing)" "2 null"
# A push is for what the owner would not see otherwise: Otto's answers to them, who just wrote, land in front of them;
# its answer to an event — here a worker's question — is pushed all the same.
for _ in $(seq 50); do [ "$(grep -c 'the answer not pushed: the owner wrote' daemon.log)" = 2 ] && break; sleep 0.1; done
expect "Otto's answers to the owner, who just wrote, are not pushed" "$(grep 'push skipped' daemon.log | grep -c '"body":"Here."') $(grep -c 'the answer not pushed: the owner wrote' daemon.log)" "0 2"
stop_with tw3 $'REPORT\nstate: question\nquestion: Answer me: which lane goes first? — recommend: lane 3' "$wtask" > /dev/null
for _ in $(seq 50); do grep 'push skipped' daemon.log | grep -q '"body":"Here."' && break; sleep 0.1; done
expect "its answer to an event is pushed, titled with the task" "$(grep 'push skipped' daemon.log | grep '"body":"Here."')" '"title":"Apply the design"'
$BIN send "Answer with a dash" > /dev/null
block_with 'Answer with a dash' > /dev/null; sleep 1
expect "a turn that answers only a dash makes no message" "$(grep -c '"text":"-"' $chat) $(admin inbox/d3 | python3 -c 'import json,sys; print(sum(1 for m in (json.load(sys.stdin) or {}).values() if m.get("text", "").strip() == "-"))')" "0 0"
echo '{"session_id":"tw1","cwd":"'"$WORK/proj"'","transcript_path":"'"$WORK/tw1.jsonl"'","hook_event_name":"UserPromptSubmit","prompt":"Go on"}' \
  | live_hook UserPromptSubmit OTTO_TASK="$wtask"
expect "a task's worker shows its dots while its turn runs" "$(for _ in $(seq 30); do [ "$(admin tasks/$wtask/workers/tw1/typing)" = true ] && break; sleep 0.1; done; admin tasks/$wtask/workers/tw1/typing)" "true"
stop_with tw1 $'REPORT\nstate: working\nchanged:\n- lane 3 goes on' "$wtask" > /dev/null
expect "until it ends" "$(for _ in $(seq 30); do [ "$(admin tasks/$wtask/workers/tw1/typing)" = null ] && break; sleep 0.1; done; admin tasks/$wtask/workers/tw1/typing)" "null"
day=$(date +%Y-%m-%d)
uploaded=$(request '{"op":"upload","name":"../shot.png","data":"aGk="}')
stored="$(pwd -P)/.cache/otto-work/attachments/$day/shot.png"
expect "a dropped file is stored under the day's folder, its name alone" "$uploaded" "\"path\":\"$stored\""
expect "with its bytes" "$(cat "$stored")" "hi"
expect "a second of that name is kept beside it" "$(request '{"op":"upload","name":"shot.png","data":"aGk="}')" "shot-2.png"
attachment=$(echo "$uploaded" | python3 -c 'import json,sys; print(json.dumps(json.load(sys.stdin)["attachment"]))')
request '{"op":"tell","text":"Look at this","source":"desktop","attachments":['"$attachment"']}' > /dev/null
expect "the message to Otto carries its path" "$(block_with 'Look at this')" "[attached file shot.png: $stored]"
# A file handed to the owner (`otto attach`, the MCP tool `attach_file`): read by the client, kept in Otto's cache,
# its node in /files and its bytes in /fileData in chunks, then a card in the task's thread, pushed; Otto hears of a
# file a session other than its own handed over. A secret is refused before it is read, and over the socket too; the
# phone takes the node and the data in one write.
mkdir -p proj
printf '# The proposal\n\nRead me.\n' > proj/proposal.md
size=$(wc -c < proj/proposal.md | tr -d ' ')
handed=$(cd proj && OTTO_SOCKET="$WORK/daemon.sock" $BIN attach proposal.md --task "$wtask" --title "The   proposal" 2>&1)
expect "otto attach says where the file went" "$handed" "Handed proposal.md ($size B) to the owner: in Otto's chat, the thread of «Apply the design»"
expect "and that the Mac keeps it" "$handed" "The Mac keeps it at ~/.cache/otto-work/outgoing/$day/proposal.md."
expect "the Mac's copy is in Otto's cache" "$(cat ".cache/otto-work/outgoing/$day/proposal.md")" "Read me."
fid=$(echo "$handed" | sed -n 's/.*(file \([^)]*\)).*/\1/p')
expect "its node names it, its type and size" "$(admin files/$fid | python3 -c 'import json,sys; f=json.load(sys.stdin); print(f["name"], f["mime"], f["size"])')" "proposal.md text/markdown $size"
expect "its hash" "$(admin files/$fid/sha256)" "\"$(shasum -a 256 proj/proposal.md | cut -d' ' -f1)\""
expect "its task, title and lifetime" "$(admin files/$fid | python3 -c 'import json,sys; f=json.load(sys.stdin); print(f["taskId"], f["title"], f["chunks"], f["expiresAt"] - f["createdAt"])')" "$wtask The proposal 1 1209600000"
expect "its bytes are its one chunk" "$(admin fileData/$fid/0 | python3 -c 'import base64,json,sys; print(base64.b64decode(json.load(sys.stdin)).decode())')" "Read me."
card() { admin inbox/d3 | python3 -c 'import json,sys; print(next((json.dumps(m, ensure_ascii=False) for m in (json.load(sys.stdin) or {}).values() if (m.get("file") or {}).get("fileId") == sys.argv[1]), ""))' "$1"; }
expect "the phone gets its card in the task's thread" "$(card $fid | field role) $(card $fid | field taskId) $(card $fid | field aboutTaskId)" "assistant $wtask $wtask"
expect "the card names the file and the Mac's copy" "$(card $fid | python3 -c 'import json,sys; f=json.load(sys.stdin)["file"]; print(f["fileId"], f["name"], f["mime"], f["size"], f["title"], f["path"])')" "$fid proposal.md text/markdown $size The proposal ~/.cache/otto-work/outgoing/$day/proposal.md"
expect "its text is one line for a phone that does not know files" "$(card $fid | field text)" "📎 proposal.md ($size B) — The proposal"
expect "it is pushed, titled with its task" "$(grep 'push skipped' daemon.log | grep -m1 "proposal.md ($size B)")" '"title":"Apply the design"'
expect "the chat keeps it with the file" "$(grep "\"fileId\":\"$fid\"" $chat)" '"role":"assistant"'
$BIN send "What came in?" > /dev/null
expect "Otto hears that a session handed the owner a file" "$(block_with 'What came in?')" "A session in proj handed the owner proposal.md ($size B): it is in their chat."
python3 -c "import os; open('proj/screen.png','wb').write(os.urandom(1300000))"
big=$(cd proj && OTTO_SOCKET="$WORK/daemon.sock" OTTO_ROLE=assistant $BIN attach screen.png 2>&1)
bid=$(echo "$big" | sed -n 's/.*(file \([^)]*\)).*/\1/p')
expect "a bigger file goes in chunks of 512 KB" "$(admin files/$bid/chunks) $(admin "fileData/$bid" | python3 -c 'import base64,json,sys; d=json.load(sys.stdin); d=d if isinstance(d, list) else [d[k] for k in sorted(d, key=int)]; print(len(d), len(base64.b64decode(d[0])), sum(len(base64.b64decode(c)) for c in d))')" "3 3 524288 1300000"
expect "one Otto hands goes to the main chat" "$(card $bid | field file mime)" "image/png"
expect "with no task" "$(card $bid | grep -c taskId)" "0"
printf 'KEY=1\n' > proj/.env
expect "a secret is refused by its name" "$(OTTO_SOCKET="$WORK/daemon.sock" $BIN attach proj/.env 2>&1)" ".env looks like an environment file: secrets never leave the Mac"
printf 'x\n-----BEGIN OPENSSH PRIVATE KEY-----\n' > proj/notes.md
expect "or for the key it holds" "$(OTTO_SOCKET="$WORK/daemon.sock" $BIN attach proj/notes.md 2>&1)" "notes.md holds a private key"
expect "over the socket too" "$(request '{"op":"attach","name":"github_token","data":"eA=="}')" "looks like a secret"
expect "a task that is not there is refused" "$(OTTO_SOCKET="$WORK/daemon.sock" $BIN attach proj/proposal.md --task -Onone 2>&1)" "no task -Onone"
expect "nothing refused is written" "$(admin files | python3 -c 'import json,sys; print(len(json.load(sys.stdin) or {}))')" "2"
expect "the phone takes a file: its node and data in one write" "$(curl -s -o /dev/null -w '%{http_code}' -X PATCH "$B/.json?$NS&auth=$(tok stranger)" -d '{"files/'"$fid"'":null,"fileData/'"$fid"'":null}')" "200"
expect "and they are gone" "$(admin files/$fid) $(admin fileData/$fid)" "null null"
expect "the Mac's copy stays" "$(cat ".cache/otto-work/outgoing/$day/proposal.md")" "Read me."
expect "otto cache shows what it keeps" "$($BIN cache)" "~/.cache/otto-work/outgoing — handed to the owner: 1.2 MB in 1 day(s)"
expect "otto cache clean --dry-run deletes nothing" "$($BIN cache clean --dry-run) $(ls ".cache/otto-work/outgoing/$day")" "would delete ~/.cache/otto-work/outgoing/$day"
expect "a day not old enough is kept" "$($BIN cache clean --older-than 3) $(ls ".cache/otto-work/outgoing/$day" | wc -l | tr -d ' ')" "Freed 0 B in 0 day folder(s). 2"
expect "otto cache clean deletes the days" "$($BIN cache clean)" "Freed 1.2 MB in 2 day folder(s)."
expect "both folders" "$(ls .cache/otto-work/outgoing .cache/otto-work/attachments | grep -c "$day")" "0"
# A reply: Otto reads which message the owner answers, as a line before the words; the archive and the phone's copy keep
# it. From the desktop (the socket's `replyTo`) and from the phone (the signed `tell`'s flat args).
request '{"op":"tell","text":"And this one","taskId":"'"$wtask"'","source":"desktop","replyTo":{"messageId":"1793100900000-0000","text":"Lane  2\n goes on","author":"worker","taskId":"'"$wtask"'"}}' > /dev/null
expect "a reply is a line before the owner's words" "$(block_with 'And this one')" "[reply to a worker's message 1793100900000-0000, of task $wtask «Apply the design»: «Lane 2 goes on»]"
expect "the archive keeps it with the message" "$(grep '"text":"And this one"' $chat)" '"replyTo":{"messageId":"1793100900000-0000","text":"Lane 2 goes on","author":"worker","taskId":"'"$wtask"'"}'
expect "the phone's copy carries it" "$(for _ in $(seq 30); do [ "$(inbox_with 'And this one')" = 1 ] && break; sleep 0.1; done; admin inbox/d3)" '"replyTo":{"author":"worker","messageId":"1793100900000-0000","taskId":"'"$wtask"'","text":"Lane 2 goes on"}'
cmd c-reply tell '{"text":"Bunu da yoxla","replyToId":"1793100900001-0000","replyToText":"Lane 1 goes on","replyToAuthor":"otto"}'
expect "the phone's reply runs" "$(result c-reply)" '"state":"done"'
expect "and Otto reads it, of no task" "$(block_with 'Bunu da yoxla')" "[reply to your message 1793100900001-0000: «Lane 1 goes on»]"
request '{"op":"tell","text":"No reply here","source":"desktop"}' > /dev/null
expect "a message without one has no reply line" "$(block_with 'No reply here' | grep -c 'reply to')" "0"
# The tmux server that daemon started outlives it, as it should: ended here.
for socket in "$WORK"/tmux*.sock; do env -u TMUX tmux -S "$socket" kill-server 2>/dev/null; done

# What this Mac lends (`/resources/{macId}`): the build slot, taken inside a project named by a vault hub, with the
# task from OTTO_TASK; a second asker waits (`otto queue`) and runs once the slot is given back; the socket's
# `resources` answers the node the database holds. The daemon written to at start, the slot gone when free.
mkdir -p "vault/02 Projects/Shopfront" shopfront
printf -- '---\nroot: "%s/shopfront"\n---\n# Shopfront\n' "$(pwd -P)" > "vault/02 Projects/Shopfront/Shopfront.md"
# until <seconds> <command…> — retries the command each 0.2 s until it succeeds.
until_ok() { local n=$(($1 * 5)); shift; for _ in $(seq $n); do "$@" > /dev/null 2>&1 && return 0; sleep 0.2; done; return 1; }
res() { admin resources/$MAC/$1 | tr -d '"'; }
res_is() { [ "$(res "$1")" = "$2" ]; }
res_written() { [ "$(admin resources/$MAC)" != null ]; }
expect "the Mac writes its resources at start" "$(until_ok 5 res_written && echo written)" "written"
expect "a free Mac lends nothing yet" "$(admin resources/$MAC/build)" "null"
leased=$(cd shopfront && OTTO_SOCKET="$WORK/daemon.sock" OTTO_TASK=-OtaskA $BIN lease build --holder test:one 2>&1)
expect "the build slot is leased" "$leased" "build"
expect "its holder's task is published" "$(until_ok 5 res_is build/holder/taskId -OtaskA; res build/holder/taskId)" "-OtaskA"
expect "and the project it works in" "$(res build/holder/label)" "Shopfront"
expect "since when" "$([ "$(res build/since)" -gt 0 ] && echo set)" "set"
expect "nobody waits yet" "$(res build/waiting)" "null"
(cd shopfront && OTTO_SOCKET="$WORK/daemon.sock" OTTO_QUEUE_POLL=1 $BIN queue -- sleep 1 > queue.out 2>&1) & queued=$!
expect "a second asker is a waiter" "$(until_ok 10 res_is build/waiting 1; res build/waiting)" "1"
expect "the holder is still the first" "$(res build/holder/taskId)" "-OtaskA"
# The queue's poll is the oldest waiter: a newcomer (a dead process, so it is dropped at the next ask) is behind it.
expect "a newcomer is queued behind it" "$(cd shopfront && OTTO_SOCKET="$WORK/daemon.sock" $BIN lease build --holder pid:999999 2>&1)" "busy: queued, 1 ahead"
$BIN release build > /dev/null
wait $queued; queue_exit=$?
expect "the oldest waiter takes the slot and runs" "exit=$queue_exit" "exit=0"
expect "then the slot is free again" "$(until_ok 10 res_is build null; res build)" "null"
python3 - "$WORK/daemon.sock" > socket-resources.json <<'PY'
import json, socket, sys
s = socket.socket(socket.AF_UNIX); s.connect(sys.argv[1]); s.sendall(b'{"op":"resources"}\n')
print(s.makefile().readline())
PY
expect "the socket answers with the node" "$(cat socket-resources.json)" '"reply":"resources"'
expect "the same JSON as the database" "$(python3 -c '
import json, sys, urllib.request
a = json.load(open("socket-resources.json"))["resources"]; a.pop("updatedAt")
b = json.load(urllib.request.urlopen(urllib.request.Request(sys.argv[1], headers={"Authorization": "Bearer owner"}))); b.pop("updatedAt")
print("same" if a == b else (a, b))' "$B/resources/$MAC.json?$NS")" "same"

# The desktop app's feed: `watch` streams the nodes the phone reads (a line per node, whole, as the database holds it),
# then a node again when it changes; `answer` takes only an ask that is open.
python3 - "$WORK/daemon.sock" > watch.out 2> watch.err <<'PY' & watcher=$!
import socket, sys
s = socket.socket(socket.AF_UNIX); s.connect(sys.argv[1]); s.sendall(b'{"op":"watch"}\n')
f = s.makefile()
for line in f:
    print(line, end="", flush=True)
PY
watched() { grep -q "$1" watch.out; }
expect "a watcher sees the resources node first" "$(until_ok 10 watched '"node":"resources"'; grep '"node":"resources"' watch.out | head -1)" '"node":"resources","value":'
expect "and every other node" "$(for n in macs assistant tasks asks actions live limits; do grep -q "\"node\":\"$n\"" watch.out && printf 1; done)" "1111111"
now=$(python3 -c 'import time; print(int(time.time()*1000))')
admin_put asks/deskA '{"kind":"permission","macId":"'"$MAC"'","sessionId":"s-desk","title":"Bash","text":"ls","options":[{"id":"allow","label":"Allow"},{"id":"deny","label":"Deny"}],"newField":7,"createdAt":'"$now"',"expiresAt":'"$((now + 600000))"'}'
ask_seen() { grep '"node":"asks"' watch.out | tail -1 | grep -q "$1"; }
expect "an ask written to the database reaches the watcher, a field the daemon does not know too" "$(until_ok 10 ask_seen '"newField":7'; grep '"node":"asks"' watch.out | tail -1)" '"newField":7'
admin_put asks/deskA/note '"changed"'
expect "a change to the ask reaches it again" "$(until_ok 10 ask_seen '"note":"changed"'; grep '"node":"asks"' watch.out | tail -1)" '"note":"changed"'
op() { python3 - "$WORK/daemon.sock" "$1" <<'PY'
import socket, sys
s = socket.socket(socket.AF_UNIX); s.connect(sys.argv[1]); s.sendall(sys.argv[2].encode() + b'\n')
print(s.makefile().readline(), end="")
PY
}
expect "an answer for an ask that is not there is refused" "$(op '{"op":"answer","askId":"nope","answer":{"optionId":"allow"}}')" '"reply":"error"'
expect "an answer with nothing in it is refused" "$(op '{"op":"answer","askId":"deskA","answer":{}}')" '"reply":"error"'
expect "an ask no session here waits on takes none" "$(op '{"op":"answer","askId":"deskA","answer":{"optionId":"allow"}}')" "ask not found"
admin_put asks/deskB '{"kind":"text","macId":"'"$MAC"'","sessionId":"s-desk","title":"T","text":"t","createdAt":1,"expiresAt":2}'
expect "an expired ask takes none" "$(op '{"op":"answer","askId":"deskB","answer":{"text":"late"}}')" "expired"
kill $watcher 2>/dev/null; wait $watcher 2>/dev/null
admin_put asks/deskA null; admin_put asks/deskB null

# The manager's routing tools: a hub by its name, a name no hub has, a title Otto says in the chat, and the note of
# the owner's words to an agent.
expect "hubs_find finds the hub" "$(tool hubs_find '{"q":"shopfront"}' | field repos 0 2>/dev/null || tool hubs_find '{"q":"shopfront"}')" "Shopfront"
expect "a name no hub has offers the closest" "$(tool agent_route '{"repo":"shopfrunt","text":"hi"}')" '"closest":["Shopfront"]'
tool say '{"title":"Sent to Taps","body":"It runs the tests.","link":{"label":"Open","route":"otto://agent/m/s"}}' > /dev/null
said() { admin inbox | python3 -c '
import json,sys
print(next((json.dumps(m["say"],separators=(",",":")) for d in (json.load(sys.stdin) or {}).values() for m in d.values() if m.get("say",{}).get("title")==sys.argv[1]), ""))' "$1"; }
expect "what Otto says reaches the inbox as a title" "$(said 'Sent to Taps')" '"body":"It runs the tests."'
for event in SessionStart UserPromptSubmit; do
  echo '{"session_id":"direct1","cwd":"'"$WORK/shopfront"'","hook_event_name":"'$event'","source":"startup","prompt":"Look at the taps"}' | live_hook $event
done
note() { for _ in $(seq 50); do [ -n "$(said "$1")" ] && break; sleep 0.1; done; said "$1"; }
expect "words given to an agent directly are noted" "$(note 'You opened Shopfront in a terminal')" '"route":"otto://agent/'"$MAC"'/direct1"'
kill $daemon; wait $daemon; net_down
expect "with the daemon down a hook still exits 0" "$(echo "$hook_input" | $BIN hook Notification 2>/dev/null; echo "exit=$?")" "exit=0"

# The signature `otto install` gives otto, in a second throwaway keychain that holds the signing identity and the
# keys alike; the Keychain is never allowed a dialog. An ad-hoc build — as `cargo install` leaves otto — makes the
# keys; a build signed with the identity is refused them and makes none over them until `otto seal rotate`; another
# build signed with it (stripped, so its code differs) reads the new ones with no dialog; an ad-hoc build is refused
# them and replaces nothing.
SIGNING="$WORK/signing.keychain-db"
security create-keychain -p otto-sign "$SIGNING" && security unlock-keychain -p otto-sign "$SIGNING" &&
  security set-keychain-settings "$SIGNING"
export OTTO_SIGNING_KEYCHAIN="$SIGNING" OTTO_KEYCHAIN="$SIGNING"
# Another Mac, with a home of its own: nothing from the cases above — its open cards — weighs on it.
export HOME="$WORK/mac2"; MAC=SigningMac000001; mkdir -p "$HOME/.config/otto"; echo "$MAC" > "$HOME/.config/otto/mac-id"
cp "$BIN" otto-adhoc; cp "$BIN" otto-a; cp "$BIN" otto-b; strip -S otto-b; codesign --force -s - otto-b 2>/dev/null
expect "no identity at first" "$(./otto-adhoc signing status 2>&1)" "Identity: none"
setup=$(printf 'otto-sign\n' | ./otto-adhoc signing setup otto-a 2>&1)
expect "otto signing setup makes the identity" "$setup" "Made «Otto local code signing»"
expect "asks for the keychain's password, for security alone" "$setup" "otto never sees it"
expect "and signs otto with it" "$setup" "/otto-a with it. Now \`otto install\`"
expect "setup again keeps the identity" "$(printf 'otto-sign\n' | ./otto-adhoc signing setup otto-b 2>&1)" "is in the keychain already"
expect "the signed build's requirement is the identity's" "$(./otto-a signing status 2>&1)" "Signed with it"
expect "an ad-hoc build's is not" "$(./otto-adhoc signing status 2>&1)" "Not signed with it"
cdhash() { codesign -dvvv "$1" 2>&1 | grep -m1 '^CDHash='; }
expect "the two signed builds' code differs" "$([ "$(cdhash otto-a)" != "$(cdhash otto-b)" ] && echo differs)" "differs"
# start_as <binary> — that build's daemon, once it has written /macs again; stop — and its end.
start_as() { local before; before=$(admin macs/$MAC/startedAt); "./$1" daemon >> daemon-signing.log 2>&1 & daemon=$!
  for _ in $(seq 150); do [ "$(admin macs/$MAC/startedAt)" != "$before" ] && break; sleep 0.1; done; }
stop() { kill $daemon; wait $daemon 2>/dev/null; }
start_as otto-adhoc
k1=$(admin macs/$MAC/keys/kid | tr -d '"')
expect "an ad-hoc build makes the keys" "$(grep -c "keys: made this Mac's keys, kid $k1" daemon-signing.log)" "1"
stop; start_as otto-a
expect "the signed build is refused them, at once" "$(admin macs/$MAC/keys)" "null"
expect "and says why" "$(grep -m1 'keys: none' daemon-signing.log)" "the Keychain does not give this build of otto its keys"
expect "otto seal show says it too" "$(./otto-a seal show 2>&1)" "otto signing setup"
unsigned=$(./otto-a action post card8.json | field actionId)
expect "its cards go unsigned" "$(admin actions/$unsigned/kid) $(admin actions/$unsigned/signature)" "null null"
rotated=$(./otto-a seal rotate --yes 2>&1)
k2=$(admin macs/$MAC/keys/kid | tr -d '"')
expect "otto seal rotate replaces the refused keys" "$rotated" "New keys. This Mac's keys — kid $k2"
expect "with a new kid" "$([ -n "$k2" ] && [ "$k2" != "$k1" ] && echo new)" "new"
stop; start_as otto-b
expect "a rebuilt otto signed by the same identity reads them with no dialog" "$(admin macs/$MAC/keys/kid) $(grep -c "keys: kid $k2" daemon-signing.log)" "\"$k2\" 1"
stop; start_as otto-adhoc
expect "an ad-hoc build is refused them" "$(admin macs/$MAC/keys)" "null"
stop; start_as otto-b
expect "and replaced nothing" "$(admin macs/$MAC/keys/kid)" "\"$k2\""
stop
security delete-keychain "$SIGNING" "$WORK/otto.keychain-db"
[ $fail = 0 ] || { echo "--- daemon log"; grep -E "commands|live|listen|error" daemon.log; }
exit $fail
