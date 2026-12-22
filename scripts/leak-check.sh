#!/usr/bin/env bash
# Finds what must never be in this repository: keys and tokens, Firebase projects' files, real e-mail addresses, home
# folders, and the private names of whoever commits.
#   scripts/leak-check.sh            the staged changes (the pre-commit hook)
#   scripts/leak-check.sh --all      every tracked file and every commit message
# The private names are this machine's alone, one per line, never committed: ~/.config/otto/private-words (or
# $OTTO_PRIVATE_WORDS). A name is matched as a whole word, in any case; its line is shown, never the list.
set -uo pipefail

cd "$(git rev-parse --show-toplevel)" || exit 2
words="${OTTO_PRIVATE_WORDS:-$HOME/.config/otto/private-words}"
scratch="$(mktemp -d)"
trap 'rm -rf "$scratch"' EXIT

if [ "${1:-}" = "--all" ]; then
  git ls-files >"$scratch/names"
  git grep -InE '' -- . >"$scratch/lines"
  git log --all --format='commit %h: %an <%ae> %s %b' >>"$scratch/lines"
else
  git diff --cached --name-only --diff-filter=ACMR >"$scratch/names"
  git diff --cached -U0 --no-color --no-ext-diff | awk '
    /^\+\+\+ /{ file = substr($0, 7); next }
    /^@@ /{ split($3, at, ","); line = substr(at[1], 2); next }
    /^\+/{ print file ":" line ":" substr($0, 2); line++ }' >"$scratch/lines"
fi

found=0
report() { # <what> <matching lines>
  [ -n "$2" ] || return 0
  found=1
  echo "leak-check: $1"
  printf '%s\n' "$2" | cut -c1-200 | head -10 | sed 's/^/  /'
}

# Placeholders: a key of X's, the tests' own.
keys='AIza[0-9A-Za-z_-]{35}|ya29\.[0-9A-Za-z_-]{20,}|gh[pousr]_[0-9A-Za-z]{36}|github_pat_[0-9A-Za-z_]{40,}|glpat-[0-9A-Za-z_-]{20}|sk-ant-[0-9A-Za-z_-]{20,}|AKIA[0-9A-Z]{16}|xox[abprs]-[0-9A-Za-z-]{20,}|GOCSPX-[0-9A-Za-z_-]{20,}'
report 'a key or a token' "$(grep -E "$keys" "$scratch/lines" | grep -vE 'X{20}|leak-check\.sh:')"
report 'a private key' "$(grep -E -- '-----BEGIN [A-Z ]*PRIVATE KEY-----' "$scratch/lines" | grep -vE '^daemon/(src/firebase/test_key\.pem|src/.*\.rs|firebase/test/.*\.sh):|leak-check\.sh:')"
report 'a Firebase or signing file' "$(grep -E '(^|/)(google-services\.json|GoogleService-Info[^/]*\.plist|service-account[^/]*\.json|\.firebaserc|[^/]*\.(jks|keystore|p12|p8))$' "$scratch/names" | grep -v '\.example\.')"
report 'an e-mail address' "$(grep -E '[A-Za-z0-9._%+-]+@(gmail|googlemail|icloud|outlook|hotmail|yahoo|proton|mail)\.[a-z]+' "$scratch/lines" | grep -v 'leak-check\.sh:')"
report "this machine's home folder" "$(grep -F "$HOME" "$scratch/lines")"
if [ -s "$words" ]; then
  grep -vE '^[[:space:]]*(#|$)' "$words" >"$scratch/words"
  report 'a private name' "$(grep -iwFf "$scratch/words" "$scratch/lines")"
  report 'a private name in a file name' "$(grep -iwFf "$scratch/words" "$scratch/names")"
else
  echo "leak-check: no $words: private names are not looked for"
fi

[ "$found" = 0 ] && { echo 'leak-check: clean'; exit 0; }
exit 1
