#!/usr/bin/env bash
# disk-clean.sh — find and remove rebuildable build weight of the least recently worked projects.
#   scan                    ranked table: unit, last active, idle days, reclaimable GB
#   plan <target-free-GB>   dry run: oldest-first until the data volume would have that much free;
#                           writes the plan file (PLAN_FILE) and prints it. Deletes nothing.
#   run [plan-file]         executes a plan file. Call ONLY through an Otto action card.
# Only allowlisted build directories (with a matching project marker) are ever removed.
set -u

ROOTS=("$HOME/Desktop/Projects" "$HOME/Desktop/Work" "$HOME/Desktop/Framework" "$HOME/.cache/otto-work")
DD="$HOME/Library/Developer/Xcode/DerivedData"
PLAN_FILE="${PLAN_FILE:-$HOME/.cache/otto-work/disk-clean.plan}"
VOL="/System/Volumes/Data"
# dir name -> sibling marker globs (space separated); the dir is only a build dir when one exists beside it
marker() {
  case "$1" in
    target)       echo "Cargo.toml" ;;
    build)        echo "build.gradle build.gradle.kts settings.gradle settings.gradle.kts pubspec.yaml" ;;
    .gradle)      echo "build.gradle build.gradle.kts settings.gradle settings.gradle.kts" ;;
    node_modules) echo "package.json" ;;
    Pods)         echo "Podfile" ;;
    .build)       echo "Package.swift" ;;
    *)            return 1 ;;
  esac
}
NAMES=(target build .gradle node_modules Pods .build)

die() { echo "disk-clean: $*" >&2; exit 1; }
free_gb() { df -k "$VOL" | awk 'NR==2{printf "%.1f", $4/1048576}'; }
gb() { awk -v k="$1" 'BEGIN{printf "%.1f", k/1048576}'; }
rel() { echo "${1#$HOME/}"; }

has_marker() { # dir name, parent dir
  local m; for m in $(marker "$1"); do [ -e "$2/$m" ] && return 0; done; return 1
}

in_use() { # unit path -> 0 when a worker/lease/build is there
  local u="$1"
  if command -v tmux >/dev/null 2>&1; then
    tmux list-panes -a -F '#{pane_current_path}' 2>/dev/null | awk -v u="$u" '$0==u || index($0,u"/")==1{f=1} END{exit !f}' && return 0
  fi
  if command -v otto >/dev/null 2>&1; then
    otto leases 2>/dev/null | grep -qF -- "$u" && return 0
  fi
  return 1
}

units() { # every git root under the roots (not inside build dirs)
  local r prune=() n
  for n in "${NAMES[@]}"; do prune+=(-o -name "$n"); done
  for r in "${ROOTS[@]}"; do
    [ -d "$r" ] || continue
    find "$r" -maxdepth 5 \( -name node_modules "${prune[@]}" \) -prune -o -name .git -print 2>/dev/null | sed 's|/\.git$||'
  done | sort -u
}

last_active() { # unit -> epoch
  local u="$1" best=0 t gd enc d
  t=$(git -C "$u" log -1 --all --format=%ct 2>/dev/null); [ "${t:-0}" -gt "$best" ] && best=$t
  gd=$(git -C "$u" rev-parse --absolute-git-dir 2>/dev/null)
  for f in "$gd/HEAD" "$gd/index"; do t=$(stat -f %m "$f" 2>/dev/null || echo 0); [ "$t" -gt "$best" ] && best=$t; done
  local prune=() n; for n in "${NAMES[@]}"; do prune+=(-o -name "$n"); done
  t=$(find "$u" -maxdepth 3 \( -name .git "${prune[@]}" \) -prune -o -type f -exec stat -f %m {} + 2>/dev/null | sort -n | tail -1)
  [ "${t:-0}" -gt "$best" ] && best=$t
  enc=$(echo "$u" | tr '/.' '--')
  for d in "$HOME"/.claude*/projects/"$enc"; do
    [ -d "$d" ] || continue
    t=$(ls -t "$d" 2>/dev/null | head -1); [ -n "$t" ] && t=$(stat -f %m "$d/$t" 2>/dev/null || echo 0)
    [ "${t:-0}" -gt "$best" ] && best=$t
  done
  echo "$best"
}

# collect: TSV  epoch  status  unit  kind  kb  path   (status: ok | busy | dirty)
collect() {
  local all u n p kb st ep tmp; tmp=$(mktemp); all=$(units)
  local prune=() ; for n in "${NAMES[@]}"; do prune+=(-o -name "$n"); done
  # artifact -> deepest owning unit
  for u in $all; do :; done
  while IFS= read -r p; do
    n=$(basename "$p"); has_marker "$n" "$(dirname "$p")" || continue
    [ -L "$p" ] && continue
    echo "$p"
  done < <(for r in "${ROOTS[@]}"; do [ -d "$r" ] && find "$r" -maxdepth 7 -type d \( -name target -o -name build -o -name .gradle -o -name node_modules -o -name Pods -o -name .build \) -prune -print 2>/dev/null; done | sort -u) > "$tmp"
  local owners; owners=$(mktemp); : > "$owners"
  while IFS= read -r p; do
    u=""; for c in $all; do case "$p" in "$c"/*) [ ${#c} -gt ${#u} ] && u="$c";; esac; done
    [ -n "$u" ] && printf '%s\t%s\n' "$u" "$p" >> "$owners"
  done < "$tmp"
  local cache; cache=$(mktemp)
  for u in $(cut -f1 "$owners" | sort -u); do
    ep=$(last_active "$u"); st=ok
    in_use "$u" && st=busy
    if [ "$st" = ok ]; then case "$u" in *.worktrees/*) [ -n "$(git -C "$u" status --porcelain 2>/dev/null | head -1)" ] && st=dirty;; esac; fi
    printf '%s\t%s\t%s\n' "$u" "$ep" "$st" >> "$cache"
  done
  while IFS=$'\t' read -r u p; do
    ep=$(awk -F'\t' -v u="$u" '$1==u{print $2}' "$cache"); st=$(awk -F'\t' -v u="$u" '$1==u{print $3}' "$cache")
    kb=$(du -sk "$p" 2>/dev/null | cut -f1)
    printf '%s\t%s\t%s\t%s\t%s\t%s\n' "$ep" "$st" "$u" "$(basename "$p")" "${kb:-0}" "$p"
  done < "$owners"
  # Xcode DerivedData: one pseudo-unit per project folder
  if [ -d "$DD" ]; then
    st=ok; pgrep -x xcodebuild >/dev/null 2>&1 && st=busy
    for p in "$DD"/*/; do
      p=${p%/}; [ -d "$p" ] || continue; [ -L "$p" ] && continue
      case "$(basename "$p")" in ModuleCache*) continue;; esac
      printf '%s\t%s\t%s\t%s\t%s\t%s\n' "$(stat -f %m "$p")" "$st" "$p" DerivedData "$(du -sk "$p" | cut -f1)" "$p"
    done
  fi
  rm -f "$tmp" "$owners" "$cache"
}

# per unit: epoch status unit kinds kb
by_unit() {
  awk -F'\t' '{k=$3; ep[k]=$1; st[k]=$2; kb[k]+=$5; if (index(kd[k], $4)==0) kd[k]=kd[k] (kd[k]==""?"":",") $4}
    END{for(k in ep) printf "%s\t%s\t%s\t%s\t%d\n", ep[k], st[k], k, kd[k], kb[k]}' | sort -n
}

cmd_scan() {
  local now rows dcf; dcf=$(mktemp); now=$(date +%s); rows=$(collect | by_unit)
  [ -n "$rows" ] || { echo "nothing found"; return; }
  echo "free now: $(free_gb) GB on $VOL"
  printf '%-44s %-10s %5s %7s  %s\n' UNIT LAST-ACTIVE IDLE-D GB NOTE
  echo "$rows" | awk -F'\t' -v now="$now" -v home="$HOME" '
    { u=$3; sub(home"/","",u); if (length(u)>44) u="…" substr(u,length(u)-42);
      d=int((now-$1)/86400); gb=$5/1048576; note=$4; if ($2!="ok") note="SKIP " $2 " (" $4 ")";
      cmd="date -r " $1 " +%Y-%m-%d"; cmd | getline dt; close(cmd);
      printf "%-44s %-10s %5d %7.1f  %s\n", u, dt, d, gb, note;
      if ($2=="ok") tot+=$5; else skip+=$5 }
    END{printf "reclaimable: %.1f GB (skipped as busy/dirty: %.1f GB)\n", tot/1048576, skip/1048576}' > "$dcf"
  head -2 "$dcf"; sed -n '3,$p' "$dcf" | sed '$d' | sort -k4,4nr -s | head -10 | sort -k3,3nr
  tail -1 "$dcf"; rm -f "$dcf"
  echo "(top 10 by size shown, ordered oldest first)"
}

cmd_plan() {
  local target="${1:-}"; [ -n "$target" ] || die "usage: plan <target-free-GB>"
  local free need rows; free=$(free_gb)
  need=$(awk -v t="$target" -v f="$free" 'BEGIN{n=(t-f)*1048576; print (n>0?int(n):0)}')
  echo "free now ${free} GB, target ${target} GB -> need $(gb "$need") GB"
  [ "$need" -gt 0 ] || { echo "already at target; empty plan"; : > "$PLAN_FILE"; return; }
  collect | awk -F'\t' '$2=="ok"' | sort -t$'\t' -k1,1n > "$PLAN_FILE.all"
  local got=0 line kb ep u kind p; : > "$PLAN_FILE"; : > "$PLAN_FILE.sum"
  while IFS=$'\t' read -r ep st u kind kb p; do
    [ "$got" -ge "$need" ] && break
    printf '%s\t%s\n' "$kind" "$p" >> "$PLAN_FILE"; got=$((got+kb))
    printf '%s\t%s\t%s\n' "$ep" "$u" "$kb" >> "$PLAN_FILE.sum"
  done < "$PLAN_FILE.all"
  awk -F'\t' '{e[$2]=$1; k[$2]+=$3; n[$2]++} END{for(u in e) printf "%s\t%s\t%d\t%d\n", e[u], u, n[u], k[u]}' "$PLAN_FILE.sum" | sort -n |
    while IFS=$'\t' read -r ep u n kb; do printf '  %s  %6s GB  %3s dirs  %s\n' "$(date -r "$ep" +%Y-%m-%d)" "$(gb "$kb")" "$n" "$(rel "$u")"; done
  rm -f "$PLAN_FILE.all" "$PLAN_FILE.sum"
  echo "plan: $(wc -l < "$PLAN_FILE" | tr -d ' ') dirs, $(gb "$got") GB -> $PLAN_FILE"
  [ "$got" -ge "$need" ] || echo "WARNING: all reclaimable weight is less than needed"
}

safe_path() { # kind path -> 0 only when removable
  local kind="$1" p="$2" ok=1 r
  [ -d "$p" ] && [ ! -L "$p" ] || return 1
  [ "$(basename "$p")" = "$kind" ] || return 1
  case "$p" in */../*|*/./*) return 1;; esac
  if [ "$kind" = DerivedData ]; then
    case "$p" in "$DD"/*) [ "$(dirname "$p")" = "$DD" ] && ! pgrep -x xcodebuild >/dev/null 2>&1; return;; esac
    return 1
  fi
  marker "$kind" >/dev/null || return 1
  for r in "${ROOTS[@]}"; do case "$p" in "$r"/*) ok=0;; esac; done
  [ $ok -eq 0 ] || return 1
  has_marker "$kind" "$(dirname "$p")" || return 1
  local u="$p"; while [ "$u" != / ] && [ ! -e "$u/.git" ]; do u=$(dirname "$u"); done
  [ "$u" != / ] || return 1
  in_use "$u" && return 1
  case "$u" in *.worktrees/*) [ -z "$(git -C "$u" status --porcelain 2>/dev/null | head -1)" ] || return 1;; esac
  return 0
}

cmd_run() {
  local f="${1:-$PLAN_FILE}" kind p kb freed=0 n=0 skipped=0 before
  [ -s "$f" ] || die "no plan file $f"
  before=$(free_gb)
  while IFS=$'\t' read -r kind p; do
    [ -n "$kind" ] || continue
    if ! safe_path "$kind" "$p"; then echo "skip   $(rel "$p") (not allowed or in use)"; skipped=$((skipped+1)); continue; fi
    kb=$(du -sk "$p" 2>/dev/null | cut -f1)
    if rm -rf -- "$p"; then echo "removed $(rel "$p")  $(gb "${kb:-0}") GB"; freed=$((freed+${kb:-0})); n=$((n+1)); fi
  done < "$f"
  echo "done: removed $n, skipped $skipped, freed $(gb "$freed") GB; free $before -> $(free_gb) GB"
}

case "${1:-}" in
  scan) cmd_scan ;;
  plan) shift; cmd_plan "$@" ;;
  run)  shift; cmd_run "$@" ;;
  *) echo "usage: $0 scan | plan <target-free-GB> | run [plan-file]"; exit 2 ;;
esac
