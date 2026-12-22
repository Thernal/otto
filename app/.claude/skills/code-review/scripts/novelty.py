#!/usr/bin/env python3
"""List what a change brings that the codebase has not had: the candidates for a "New here" report.

    novelty.py [--base <ref>]   the working tree, untracked files included, against its merge base with
                                <ref> (default: main)
    novelty.py --audit          the whole tree: what appears in one file only, the folders only one
                                feature has, and what lives outside features/ and outside every kit

A line is a candidate, not a verdict: the session reads it and decides what is new to the developer.
Only git and the Python standard library are needed; run it from the repository root.
"""
import argparse
import os
import re
import subprocess
import sys
from collections import defaultdict

SYNTAX = [
    (r"\bcontext\(", "context parameters"),
    (r"^\s+field\s*=", "an explicit backing field"),
    (r"\bval _ =", "an unused value named _"),
    (r"\bvalue class\b", "value class"),
    (r"\bdata object\b", "data object"),
    (r"\bsealed interface\b", "sealed interface"),
    (r"\bfun interface\b", "fun interface"),
    (r"\btypealias\b", "typealias"),
    (r"\boperator fun\b", "operator fun"),
    (r"\binfix fun\b", "infix fun"),
    (r"\binline fun\b", "inline fun"),
    (r"\breified\b", "reified type parameter"),
    (r"\b(crossinline|noinline)\b", "crossinline / noinline"),
    (r"\btailrec\b", "tailrec"),
    (r"\blateinit\b", "lateinit"),
    (r"\bby lazy\b", "by lazy"),
    (r"\bby Delegates\.", "Delegates"),
    (r"!!", "a not-null assertion (!!)"),
    (r"\b(expect|actual) (fun|class|val|object|interface)\b", "expect / actual"),
    (r"\bcontract \{", "a contract { }"),
    (r"^\s+(!?is )\S.* if .*->", "a guard in a when branch"),
    (r"\$\$\"", "multi-dollar interpolation"),
    (r"\bwhen \(val ", "a when subject variable"),
    (r"\b(break|continue|return)@\w+", "a labelled jump"),
    (r"\bannotation class\b", "annotation class"),
    (r"\.\.<", "an open-ended range (..<)"),
]
IMPORT = re.compile(r"^import\s+([\w.]+)")
ANNOTATION = re.compile(r"(?:^|[\s(,\[])@(?:\w+:)?([A-Z]\w*)")
OPT_IN = re.compile(r"@OptIn\(([^)]*)\)")
FLAG = re.compile(r"\"(-X[\w.-]+(?:=[\w.-]+)?)\"")
TOML_KEY = re.compile(r"^([\w.-]+)\s*=")
SUFFIX = re.compile(r"([A-Z][a-z0-9]+)$")
CAP = 30
CODE = (".kt", ".kts", ".swift", ".gradle", ".py", ".sh", ".yml", ".yaml")


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True, check=True).stdout


def namespace():
    try:
        for line in open("gradle.properties", encoding="utf-8"):
            if line.startswith("app.namespace="):
                return line.split("=", 1)[1].strip()
    except OSError:
        pass
    return None


def kit_parts():
    parts = {}
    kit = None
    try:
        for line in open("kits.lock", encoding="utf-8"):
            line = line.strip()
            if line.startswith("[") and line.endswith("]"):
                kit = line[1:-1]
            elif line.startswith("part ") and kit:
                parts[line.split()[1].rstrip("/")] = kit
            elif line.startswith("map place ") and kit and len(line.split()) >= 4:
                parts[line.split()[3].rstrip("/")] = kit
    except OSError:
        pass
    return parts


def kit_of(path, parts):
    return next((kit for part, kit in parts.items() if path == part or path.startswith(part + "/")), None)


def code_of(line):
    return line.split("//", 1)[0] if "//" in line and "://" not in line else line


def import_root(path, ns):
    if ns and (path == ns or path.startswith(ns + ".")):
        return None
    segments = []
    for segment in path.split(".")[:-1]:
        if segment[:1].isupper():
            break
        segments.append(segment)
    return ".".join(segments[:3]) if segments else None


def tokens(path, line, ns):
    """What one line of a file uses: (category, token) pairs."""
    found = []
    if path.endswith(".kt"):
        match = IMPORT.match(line)
        if match:
            root = import_root(match.group(1), ns)
            if root:
                found.append(("import", root))
            return found
        code = code_of(line)
        if code.lstrip().startswith("*") or code.lstrip().startswith("/*"):
            return found
        for pattern, label in SYNTAX:
            if re.search(pattern, code):
                found.append(("syntax", label))
        for name in ANNOTATION.findall(code):
            found.append(("annotation", "@" + name))
        for markers in OPT_IN.findall(code):
            for marker in re.findall(r"(\w+)::class", markers):
                found.append(("opt-in", marker))
    if path.endswith(".kts"):
        for flag in FLAG.findall(code_of(line)):
            found.append(("flag", flag))
    return found


def feature_dirs(path):
    """The directory names a file under features/ sits in, below its source set, minus the feature's name,
    a screen's or a component's folder."""
    parts = path.split("/")
    if len(parts) < 3 or parts[0] != "features":
        return None, []
    feature = parts[1]
    try:
        start = parts.index("kotlin") + 1
    except ValueError:
        return feature, []
    names = []
    dirs = parts[start:-1]
    for i, name in enumerate(dirs):
        if name == feature or (i > 0 and dirs[i - 1] in ("view", "components")):
            continue
        names.append(name)
    return feature, names


def stem_suffix(path):
    if not path.endswith(".kt"):
        return None
    match = SUFFIX.search(os.path.basename(path)[:-3])
    return match.group(1) if match else None


def report(lines):
    by_category = defaultdict(list)
    for category, text in lines:
        by_category[category].append(text)
    for category in by_category:
        items = sorted(set(by_category[category]))
        for text in items[:CAP]:
            print(f"{category:<11} {text}")
        if len(items) > CAP:
            print(f"{category:<11} … {len(items) - CAP} more")
    if not lines:
        print("nothing new")


def diff_mode(base):
    ns = namespace()
    parts = kit_parts()
    merge_base = git("merge-base", base, "HEAD").strip()
    seen = defaultdict(set)
    seen_dirs = defaultdict(set)
    seen_suffixes = set()
    for path in git("ls-tree", "-r", "--name-only", merge_base).splitlines():
        feature, names = feature_dirs(path)
        for name in names:
            seen_dirs[name].add(feature)
        suffix = stem_suffix(path)
        if suffix:
            seen_suffixes.add(suffix)
    corpus = git("grep", "-I", "-e", ".", merge_base, "--", "*.kt", "*.kts", "*.properties", "*.toml")
    for row in corpus.splitlines():
        _, path, line = row.split(":", 2)
        for category, token in tokens(path, line, ns):
            seen[category].add(token)

    status = {}
    for row in git("diff", "--name-status", "--no-renames", merge_base).splitlines():
        flag, path = row.split("\t", 1)
        status[path] = flag
    for path in git("ls-files", "--others", "--exclude-standard").splitlines():
        status[path] = "A"
    added = defaultdict(list)
    for path, flag in status.items():
        if flag == "D":
            continue
        if flag == "A":
            try:
                added[path] = list(enumerate(open(path, encoding="utf-8", errors="replace"), 1))
            except (OSError, IsADirectoryError):
                pass
            continue
        current = None
        for line in git("diff", "-U0", merge_base, "--", path).splitlines():
            hunk = re.match(r"^@@ -\S+ \+(\d+)", line)
            if hunk:
                current = int(hunk.group(1))
            elif line.startswith("+") and not line.startswith("+++") and current is not None:
                added[path].append((current, line[1:]))
                current += 1

    out = []
    for path, rows in added.items():
        if kit_of(path, parts):
            continue
        for number, line in rows:
            for category, token in tokens(path, line.rstrip("\n"), ns):
                if token not in seen[category]:
                    out.append((category, f"{token} — first use · {path}:{number}"))
                    seen[category].add(token)
        if path.endswith("libs.versions.toml"):
            base_keys = set()
            try:
                base_keys = {m.group(1) for m in map(TOML_KEY.match, git("show", f"{merge_base}:{path}").splitlines()) if m}
            except subprocess.CalledProcessError:
                pass
            for number, line in rows:
                match = TOML_KEY.match(line)
                if match and match.group(1) not in base_keys:
                    out.append(("dependency", f"{match.group(1)} — new catalog entry · {path}:{number}"))

    lock_changed = "kits.lock" in status
    grouped = defaultdict(int)
    edited_kits = set()
    for path, flag in status.items():
        kit = kit_of(path, parts)
        if kit:
            if lock_changed:
                edited_kits.add(kit)
            else:
                out.append(("kit", f"{kit} code edited without a kit update · {path}"))
            continue
        if path.startswith(".claude/skills/"):
            out.append(("skill", f"{path.split('/')[2]} changed — an installed skill, read what it now says"))
            continue
        if path == "kits.lock":
            continue
        feature, names = feature_dirs(path)
        if feature is None:
            if path.endswith(CODE):
                out.append(("outside", f"outside features/ · {path}"))
            else:
                grouped[os.path.dirname("/".join(path.split("/")[:5])) or "."] += 1
            continue
        if flag == "A":
            for name in names:
                if not (seen_dirs[name] - {feature}):
                    out.append(("folder", f"{name}/ — no other feature has it · {path}"))
            suffix = stem_suffix(path)
            if suffix and suffix not in seen_suffixes:
                out.append(("name", f"…{suffix}.kt — the first file named so · {path}"))
                seen_suffixes.add(suffix)
    for directory, count in grouped.items():
        out.append(("outside", f"outside features/ · {directory}/ ({count} non-code file(s))"))
    for kit in sorted(edited_kits):
        out.append(("kit", f"{kit} updated — read its commits for what changed in behaviour"))
    report(out)


def audit_mode():
    ns = namespace()
    parts = kit_parts()
    files = defaultdict(set)
    dirs = defaultdict(set)
    outside = defaultdict(int)
    for path in git("ls-files").splitlines():
        in_kit = kit_of(path, parts) is not None
        feature, names = feature_dirs(path)
        for name in names:
            dirs[name].add(feature)
        if not in_kit and feature is None and path.endswith(CODE) and not path.startswith(".claude/skills/"):
            outside[path.split("/src/", 1)[0] if "/src/" in path else os.path.dirname(path) or "."] += 1
        if in_kit or not path.endswith((".kt", ".kts", ".properties", ".toml")):
            continue
        try:
            for line in open(path, encoding="utf-8", errors="replace"):
                for token in tokens(path, line.rstrip("\n"), ns):
                    files[token].add(path)
        except OSError:
            continue
    out = []
    for (category, token), where in files.items():
        if len(where) == 1:
            out.append((category, f"{token} — in one file only · {next(iter(where))}"))
    for name, features in dirs.items():
        if len(features) == 1 and len(dirs) > 1:
            out.append(("folder", f"{name}/ — only in features/{next(iter(features))}"))
    for directory, count in outside.items():
        out.append(("outside", f"{directory}/ — {count} code file(s), outside features/ and every kit"))
    report(out)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--base", default="main")
    parser.add_argument("--audit", action="store_true")
    args = parser.parse_args()
    try:
        audit_mode() if args.audit else diff_mode(args.base)
    except subprocess.CalledProcessError as error:
        sys.exit(f"novelty: git {' '.join(error.cmd[1:])} failed: {error.stderr.strip()}")


if __name__ == "__main__":
    main()
