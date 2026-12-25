#!/usr/bin/env python3
"""Open-source-safe repository validator for KnoxQuest (Python 3 stdlib only).

Checks:
  1. JSON syntax & structural schema rules on schemas/, mod/42/media/data/, Translate/, opencode.jsonc
  2. Pack DAG validation (unique IDs, valid dependencies, no cycles, valid reward_table refs)
  3. Lua 7-bit ASCII check + Kahlua / Lua 5.1 pitfall lint
  4. Secret, private-IP, local-path, and forbidden binary file leak guard
  5. EN/RU translation key parity + example_pack key coverage
  6. docs/CODEBASE_MAP.md generation (--update-map) or drift check
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

SKIP_DIRS = {
    ".git",
    "build",
    ".gradle",
    "__pycache__",
    ".venv",
    ".idea",
    ".vscode",
    "Zomboid",
}

FORBIDDEN_EXTENSIONS = {".jar", ".ttf", ".otf", ".class"}
FORBIDDEN_FILENAMES = {
    "mod_approvals.json",
    "gradle.properties",
    "console.txt",
    ".env",
}

SECRET_PATTERNS: list[tuple[str, re.Pattern[str]]] = [
    ("Windows user profile path", re.compile(r"(?i)\b[A-Za-z]:\\Users\\[^\\\s\"'`<>]+")),
    ("POSIX home path", re.compile(r"(?<![A-Za-z0-9_])(?:/home|/Users)/[A-Za-z0-9._-]+/")),
    ("RFC1918 private IPv4 (192.168.x.x)", re.compile(r"\b192\.168\.\d{1,3}\.\d{1,3}\b")),
    ("RFC1918 private IPv4 (10.x.x.x)", re.compile(r"\b10\.\d{1,3}\.\d{1,3}\.\d{1,3}\b")),
    ("RFC1918 private IPv4 (172.16-31.x.x)", re.compile(r"\b172\.(?:1[6-9]|2\d|3[01])\.\d{1,3}\.\d{1,3}\b")),
    ("API key (sk-...)", re.compile(r"\bsk-[A-Za-z0-9_-]{16,}\b")),
    ("GitHub PAT (ghp_/github_pat_)", re.compile(r"\b(?:ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})\b")),
    ("AWS Access Key", re.compile(r"\bAKIA[0-9A-Z]{16}\b")),
    ("Private Key PEM header", re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----")),
]

# Files that legitimately document example placeholders or regexes themselves
SELF_SCAN_EXEMPT = {
    "scripts/validate_all.py",
    "scripts/make_review_packet.py",
}

VALID_SHAPES = {"circle", "rounded_square", "square", "hexagon", "diamond", "gear"}
VALID_TASK_TYPES = {
    "item",
    "fluid",
    "kill",
    "skill",
    "craft",
    "build",
    "animal",
    "repair",
    "eat",
    "read",
    "heal",
    "fish",
    "farm",
    "harvest",
    "drive",
    "visit",
    "checkmark",
}
VALID_REWARD_TYPES = {"item", "xp", "choice", "loot_crate", "title", "map_reveal", "map_pin"}
HEX_COLOR_RE = re.compile(r"^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")
ID_RE = re.compile(r"^[a-z0-9_]+$")


def rel(path: Path) -> str:
    return path.relative_to(ROOT).as_posix()


# Gitignored local build outputs allowed on developer disk (never tracked in git)
LOCAL_BUILD_OUTPUTS = {
    "mod/42/media/java/client/KnoxQuest_Client.jar",
}


def get_tracked_files() -> set[str]:
    import subprocess
    try:
        proc = subprocess.run(
            ["git", "ls-files"],
            cwd=ROOT,
            capture_output=True,
            text=True,
            encoding="utf-8",
            check=False,
        )
        if proc.returncode == 0:
            return {line.strip().replace("\\", "/") for line in proc.stdout.splitlines() if line.strip()}
    except Exception:
        pass
    return set()


def iter_repo_files() -> list[Path]:
    tracked = get_tracked_files()
    files: list[Path] = []
    for dirpath, dirnames, filenames in os.walk(ROOT):
        dirnames[:] = sorted(d for d in dirnames if d not in SKIP_DIRS)
        for name in sorted(filenames):
            p = Path(dirpath) / name
            r = rel(p)
            # Ignore local gitignored files if present on developer disk
            if ".local." in name or name == ".env" or name.startswith(".env."):
                continue
            if r in {"gradle.properties", "mod_approvals.json"}:
                continue
            if r.startswith("java/build/") or r.startswith("java/.gradle/"):
                continue
            # Allow local built client JAR on disk if NOT tracked in git
            if r in LOCAL_BUILD_OUTPUTS and r not in tracked:
                continue
            # Allow locally placed OFL fonts in mod/42/media/fonts/ if NOT tracked in git
            if r.startswith("mod/42/media/fonts/") and p.suffix.lower() in {".ttf", ".otf"} and r not in tracked:
                continue
            files.append(p)
    return files


def strip_jsonc_comments(text: str) -> str:
    out: list[str] = []
    i = 0
    n = len(text)
    in_str = False
    esc = False
    while i < n:
        ch = text[i]
        if in_str:
            out.append(ch)
            if esc:
                esc = False
            elif ch == "\\":
                esc = True
            elif ch == '"':
                in_str = False
            i += 1
        else:
            if ch == '"':
                in_str = True
                out.append(ch)
                i += 1
            elif ch == "/" and i + 1 < n and text[i + 1] == "/":
                while i < n and text[i] != "\n":
                    i += 1
            elif ch == "/" and i + 1 < n and text[i + 1] == "*":
                i += 2
                while i + 1 < n and not (text[i] == "*" and text[i + 1] == "/"):
                    i += 1
                i += 2
            else:
                out.append(ch)
                i += 1
    return "".join(out)


def check_json_and_schemas(errors: list[str]) -> None:
    for p in iter_repo_files():
        if p.suffix == ".json":
            try:
                json.loads(p.read_text(encoding="utf-8"))
            except Exception as exc:
                errors.append(f"[JSON] Invalid JSON in {rel(p)}: {exc}")
        elif p.suffix == ".jsonc":
            try:
                cleaned = strip_jsonc_comments(p.read_text(encoding="utf-8"))
                data = json.loads(cleaned)
                if p.name == "opencode.jsonc":
                    if not isinstance(data.get("permissions"), list):
                        errors.append("[OPENCODE] opencode.jsonc must define v2 ordered 'permissions' array")
            except Exception as exc:
                errors.append(f"[JSONC] Invalid JSONC in {rel(p)}: {exc}")

    # Validate theme.json structural contract
    theme_path = ROOT / "mod" / "42" / "media" / "data" / "theme.json"
    if theme_path.exists():
        theme = json.loads(theme_path.read_text(encoding="utf-8"))
        for key in ("schema_version", "name", "palette", "typography", "nodes", "motion"):
            if key not in theme:
                errors.append(f"[THEME] Missing required key '{key}' in {rel(theme_path)}")
        if theme.get("schema_version") != 1:
            errors.append(f"[THEME] Expected schema_version=1 in {rel(theme_path)}")
        palette = theme.get("palette", {})
        for k, v in palette.items():
            if not isinstance(v, str) or not HEX_COLOR_RE.match(v):
                errors.append(f"[THEME] Invalid hex color palette.{k}={v!r} in {rel(theme_path)}")
        nodes = theme.get("nodes", {})
        if nodes.get("default_shape") not in VALID_SHAPES:
            errors.append(f"[THEME] Invalid default_shape={nodes.get('default_shape')!r}")


def validate_pack(pack_dir: Path, errors: list[str]) -> set[str]:
    """Validate a KnoxQuest JSON pack directory; returns referenced translation keys."""
    tr_keys: set[str] = set()
    cg_path = pack_dir / "chapter_groups.json"
    if not cg_path.exists():
        errors.append(f"[PACK] Missing {rel(cg_path)}")
        return tr_keys

    cg = json.loads(cg_path.read_text(encoding="utf-8"))
    if cg.get("schema_version") != 1:
        errors.append(f"[PACK] {rel(cg_path)} schema_version must be 1")

    group_ids: set[str] = set()
    declared_chapters: set[str] = set()
    for g in cg.get("groups", []):
        gid = g.get("id", "")
        if not ID_RE.match(gid):
            errors.append(f"[PACK] Invalid group id {gid!r} in {rel(cg_path)}")
        if gid in group_ids:
            errors.append(f"[PACK] Duplicate group id {gid!r} in {rel(cg_path)}")
        group_ids.add(gid)
        if g.get("title_key"):
            tr_keys.add(g["title_key"])
        for cid in g.get("chapters", []):
            declared_chapters.add(cid)

    # Load reward tables
    reward_tables: set[str] = set()
    rt_dir = pack_dir / "reward_tables"
    if rt_dir.exists():
        for rt_file in sorted(rt_dir.glob("*.json")):
            rt = json.loads(rt_file.read_text(encoding="utf-8"))
            rid = rt.get("id", "")
            if not ID_RE.match(rid):
                errors.append(f"[PACK] Invalid reward table id {rid!r} in {rel(rt_file)}")
            if rid in reward_tables:
                errors.append(f"[PACK] Duplicate reward table id {rid!r}")
            reward_tables.add(rid)
            if rt.get("title_key"):
                tr_keys.add(rt["title_key"])
            if not rt.get("entries"):
                errors.append(f"[PACK] Empty entries in {rel(rt_file)}")
            for entry in rt.get("entries", []):
                if entry.get("weight", 0) <= 0 or entry.get("count", 0) < 1:
                    errors.append(f"[PACK] Invalid reward entry {entry!r} in {rel(rt_file)}")

    # Load chapters and collect quest DAG
    ch_dir = pack_dir / "chapters"
    if not ch_dir.exists():
        errors.append(f"[PACK] Missing chapters directory in {rel(pack_dir)}")
        return tr_keys

    loaded_chapters: set[str] = set()
    quests: dict[str, dict] = {}
    deps: dict[str, list[str]] = {}

    for ch_file in sorted(ch_dir.glob("*.json")):
        ch = json.loads(ch_file.read_text(encoding="utf-8"))
        cid = ch.get("id", "")
        if not ID_RE.match(cid):
            errors.append(f"[PACK] Invalid chapter id {cid!r} in {rel(ch_file)}")
        if cid in loaded_chapters:
            errors.append(f"[PACK] Duplicate chapter id {cid!r}")
        loaded_chapters.add(cid)
        if ch.get("group_id") not in group_ids:
            errors.append(f"[PACK] Chapter {cid!r} references unknown group_id {ch.get('group_id')!r}")
        if ch.get("title_key"):
            tr_keys.add(ch["title_key"])

        for q in ch.get("quests", []):
            qid = q.get("id", "")
            if not ID_RE.match(qid):
                errors.append(f"[PACK] Invalid quest id {qid!r} in {rel(ch_file)}")
            if qid in quests:
                errors.append(f"[PACK] Duplicate quest id {qid!r}")
            quests[qid] = q
            deps[qid] = list(q.get("dependencies", []))
            if q.get("title_key"):
                tr_keys.add(q["title_key"])
            if q.get("desc_key"):
                tr_keys.add(q["desc_key"])
            shape = q.get("shape", ch.get("default_quest_shape", "rounded_square"))
            if shape not in VALID_SHAPES:
                errors.append(f"[PACK] Quest {qid!r} has invalid shape {shape!r}")
            if not q.get("tasks"):
                errors.append(f"[PACK] Quest {qid!r} must have at least one task")
            for t in q.get("tasks", []):
                if t.get("type") not in VALID_TASK_TYPES:
                    errors.append(f"[PACK] Quest {qid!r} has unsupported task type {t.get('type')!r}")
            for r in q.get("rewards", []):
                rtype = r.get("type")
                if rtype not in VALID_REWARD_TYPES:
                    errors.append(f"[PACK] Quest {qid!r} has unsupported reward type {rtype!r}")
                if rtype == "loot_crate" and r.get("table_id") not in reward_tables:
                    errors.append(
                        f"[PACK] Quest {qid!r} loot_crate references unknown table_id {r.get('table_id')!r}"
                    )

    for cid in sorted(declared_chapters - loaded_chapters):
        errors.append(f"[PACK] chapter_groups.json declares missing chapter {cid!r}")

    # Missing dependency check
    for qid, qdeps in deps.items():
        for dep in qdeps:
            if dep not in quests:
                errors.append(f"[DAG] Quest {qid!r} depends on missing quest {dep!r}")
            if dep == qid:
                errors.append(f"[DAG] Quest {qid!r} depends on itself")

    # Cycle detection (DFS 3-color)
    state: dict[str, int] = {}  # 0=unvisited, 1=visiting, 2=done

    def dfs(node: str, stack: list[str]) -> None:
        state[node] = 1
        stack.append(node)
        for dep in deps.get(node, []):
            if dep not in quests:
                continue
            st = state.get(dep, 0)
            if st == 1:
                cycle = " -> ".join(stack[stack.index(dep) :] + [dep])
                errors.append(f"[DAG] Dependency cycle detected: {cycle}")
            elif st == 0:
                dfs(dep, stack)
        stack.pop()
        state[node] = 2

    for qid in sorted(quests):
        if state.get(qid, 0) == 0:
            dfs(qid, [])

    return tr_keys


def strip_lua_comments_and_strings(line: str) -> str:
    # Remove single-line Lua comments and quoted string literals for heuristic checks
    no_str = re.sub(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'', '""', line)
    return no_str.split("--", 1)[0]


def check_lua_files(errors: list[str]) -> None:
    lua_files = [p for p in iter_repo_files() if p.suffix == ".lua"]
    for p in lua_files:
        raw = p.read_bytes()
        for idx, b in enumerate(raw):
            if b > 0x7F:
                errors.append(f"[LUA-ASCII] Non-ASCII byte 0x{b:02X} at offset {idx} in {rel(p)}")
                break
        text = raw.decode("utf-8", errors="replace")
        for lineno, line in enumerate(text.splitlines(), 1):
            code = strip_lua_comments_and_strings(line)
            if "//" in code:
                errors.append(f"[LUA-5.1] Lua 5.3 floor-div '//' at {rel(p)}:{lineno}")
            if re.search(r"\bgoto\b", code):
                errors.append(f"[LUA-5.1] Lua 5.2+ 'goto' at {rel(p)}:{lineno}")
            if "table.pack" in code or "string.unpack" in code or "string.pack" in code:
                errors.append(f"[LUA-5.1] Unsupported Lua 5.2+/5.3 stdlib call at {rel(p)}:{lineno}")
            if re.search(r"(?<![&])&(?![&])|(?<![|])\|(?![|])", code):
                errors.append(f"[LUA-5.1] Lua 5.3 bitwise operator (&/|) at {rel(p)}:{lineno}")
        if "OnPlayerUpdate" in text and ("getInventory" in text or "getItems(" in text):
            errors.append(
                f"[LUA-PERF] Potential inventory scan inside OnPlayerUpdate in {rel(p)}"
            )


def load_local_denylist() -> list[tuple[str, re.Pattern[str]]]:
    extra: list[tuple[str, re.Pattern[str]]] = []
    deny_file = ROOT / ".secret-denylist.local.txt"
    if deny_file.exists():
        for raw in deny_file.read_text(encoding="utf-8").splitlines():
            term = raw.strip()
            if term and not term.startswith("#"):
                extra.append((f"Local denylist term", re.compile(re.escape(term), re.IGNORECASE)))
    return extra


def check_secrets_and_binaries(errors: list[str]) -> None:
    patterns = SECRET_PATTERNS + load_local_denylist()
    for p in iter_repo_files():
        r = rel(p)
        if p.suffix.lower() in FORBIDDEN_EXTENSIONS:
            errors.append(f"[BINARY] Forbidden binary asset in repo: {r}")
            continue
        if p.name in FORBIDDEN_FILENAMES:
            errors.append(f"[SECRET] Forbidden local/runtime file in repo: {r}")
            continue
        if r in SELF_SCAN_EXEMPT:
            continue
        try:
            text = p.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            continue
        for lineno, line in enumerate(text.splitlines(), 1):
            for label, rx in patterns:
                if rx.search(line):
                    errors.append(f"[LEAK] {label} found at {r}:{lineno}")


def check_translations(expected_keys: set[str], errors: list[str]) -> None:
    tr_root = ROOT / "mod" / "42" / "media" / "lua" / "shared" / "Translate"
    en_file = tr_root / "EN" / "IG_UI.json"
    ru_file = tr_root / "RU" / "IG_UI.json"
    if not en_file.exists() or not ru_file.exists():
        errors.append("[I18N] Missing EN/IG_UI.json or RU/IG_UI.json")
        return
    en_keys = set(json.loads(en_file.read_text(encoding="utf-8")).keys())
    ru_keys = set(json.loads(ru_file.read_text(encoding="utf-8")).keys())
    missing_ru = sorted(en_keys - ru_keys)
    missing_en = sorted(ru_keys - en_keys)
    if missing_ru:
        errors.append(f"[I18N] Keys in EN missing from RU: {missing_ru}")
    if missing_en:
        errors.append(f"[I18N] Keys in RU missing from EN: {missing_en}")
    missing_pack_en = sorted(expected_keys - en_keys)
    missing_pack_ru = sorted(expected_keys - ru_keys)
    if missing_pack_en:
        errors.append(f"[I18N] Pack keys missing from EN/IG_UI.json: {missing_pack_en}")
    if missing_pack_ru:
        errors.append(f"[I18N] Pack keys missing from RU/IG_UI.json: {missing_pack_ru}")


def check_mod_info(errors: list[str]) -> None:
    mod_info = ROOT / "mod" / "42" / "mod.info"
    if not mod_info.exists():
        errors.append("[MODINFO] Missing mod/42/mod.info")
        return
    lines = mod_info.read_text(encoding="utf-8").splitlines()
    kv: dict[str, str] = {}
    for line in lines:
        s = line.strip()
        if not s or s.startswith("#") or "=" not in s:
            continue
        k, v = s.split("=", 1)
        kl = k.strip().lower()
        if re.match(r"^(javajarfile|javapkgname|zbversionmin|zbversionmax|javapreload)\d+$", kl):
            errors.append(f"[MODINFO] Numeric suffix not supported by ZombieBuddy 2.3.4: {k.strip()}")
        kv[kl] = v.strip()
    if kv.get("javajarfile") != "media/java/client/KnoxQuest_Client.jar":
        errors.append(f"[MODINFO] Unexpected javaJarFile={kv.get('javajarfile')!r}")
    if not kv.get("javapkgname"):
        errors.append("[MODINFO] Missing javaPkgName")
    if kv.get("zbversionmin") != "2.3.4":
        errors.append(f"[MODINFO] Expected ZBVersionMin=2.3.4, got {kv.get('zbversionmin')!r}")


def render_codebase_map() -> str:
    paths = [rel(p) for p in iter_repo_files() if rel(p) != "docs/CODEBASE_MAP.md"]
    paths.append("docs/CODEBASE_MAP.md")
    paths = sorted(set(paths))
    lines = [
        "# KnoxQuest Codebase Map",
        "",
        "<!-- Auto-generated by scripts/validate_all.py --update-map. Do not edit manually. -->",
        "",
        "```text",
    ]
    lines.extend(paths)
    lines.append("```")
    lines.append("")
    return "\n".join(lines)


def check_or_update_map(update_map: bool, errors: list[str]) -> None:
    map_path = ROOT / "docs" / "CODEBASE_MAP.md"
    expected = render_codebase_map()
    if update_map:
        map_path.write_text(expected, encoding="utf-8", newline="\n")
        return
    if not map_path.exists():
        errors.append("[MAP] Missing docs/CODEBASE_MAP.md (run: python scripts/validate_all.py --update-map)")
        return
    current = map_path.read_text(encoding="utf-8").replace("\r\n", "\n")
    if current != expected:
        errors.append("[MAP] docs/CODEBASE_MAP.md is out of date (run: python scripts/validate_all.py --update-map)")


def main() -> int:
    parser = argparse.ArgumentParser(description="Validate KnoxQuest repository invariants.")
    parser.add_argument("--update-map", action="store_true", help="Regenerate docs/CODEBASE_MAP.md")
    parser.add_argument("--pack-dir", type=Path, help="Optional extra external pack directory to validate")
    args = parser.parse_args()

    errors: list[str] = []

    check_json_and_schemas(errors)
    check_mod_info(errors)

    example_pack = ROOT / "mod" / "42" / "media" / "data" / "example_pack"
    pack_keys = validate_pack(example_pack, errors)
    if args.pack_dir:
        validate_pack(args.pack_dir.resolve(), errors)

    check_translations(pack_keys, errors)
    check_lua_files(errors)
    check_secrets_and_binaries(errors)
    check_or_update_map(args.update_map, errors)

    if errors:
        print(f"VALIDATION FAILED ({len(errors)} error(s)):")
        for err in errors:
            print(f"  - {err}")
        return 1

    print("VALIDATION PASSED (0 errors).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
