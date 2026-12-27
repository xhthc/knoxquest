#!/usr/bin/env python3
"""Open-source-safe repository validator for KnoxQuest (Python 3 stdlib only).

Checks:
  1. JSON syntax & structural schema rules on schemas/, mod/42/media/data/, Translate/, opencode.jsonc
  2. Pack DAG validation (unique IDs, valid dependencies, no cycles, valid reward_table refs)
  3. Lua 7-bit ASCII check + Kahlua / Lua 5.1 pitfall lint
  4. Secret, private-IP, local-path, and forbidden binary file leak guard
  5. EN/RU translation key parity + all pack keys
  6. docs/CODEBASE_MAP.md generation (--update-map) or drift check
"""

from __future__ import annotations

import argparse
import graphlib
import json
import math
import os
import re
import sys
import warnings
from pathlib import Path
from functools import cache

ROOT = Path(__file__).resolve().parent.parent
STARTER_MOD = ROOT / 'templates/starter_pack_mod/42'
STARTER = STARTER_MOD / 'media/data/knoxquest_packs/starter_pack'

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

FORBIDDEN_EXTENSIONS = {".jar", ".ttf", ".otf", ".class", ".dll", ".zip", ".exe", ".so", ".dylib"}
SCREENSHOT_PREFIX = "assets/screenshots/"
IMAGE_EXTENSIONS = {".png", ".webp", ".jpg", ".jpeg"}
ALLOWED_SCREENSHOT_EXTENSIONS = {".png", ".webp"}
MAX_SCREENSHOT_BYTES = 600 * 1024
MAX_SCREENSHOTS_TOTAL_BYTES = 3 * 1024 * 1024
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

    try:
        document(ROOT / 'mod/42/media/data/theme.json', 'theme')
    except (ValueError, KeyError, OSError) as exc:
        errors.append(f'[THEME] {exc}')


@cache
def schema(name):
    return json.loads((ROOT / 'schemas' / name).read_text(encoding='utf-8'))


def enforce(val, rule, source, path):
    """The subset of Draft 2020-12 used by our checked-in schemas. Resolve local refs only."""
    if '$ref' in rule:
        file, pointer = rule['$ref'].split('#')
        target = schema(file or source)
        for key in pointer.split('/')[1:]:
            target = target[key]
        enforce(val, target, file or source, path)
    kind = {dict:'object', list:'array', str:'string', bool:'boolean', int:'integer', float:'number'}.get(type(val))
    expected = rule.get('type')
    if expected and kind != expected and not (expected == 'number' and kind == 'integer'):
        raise ValueError(f'{path}: expected {expected}')
    if ('enum' in rule and val not in rule['enum']) or ('const' in rule and val != rule['const']):
        raise ValueError(f'{path}: invalid value {val!r}')
    if isinstance(val, dict):
        required = set(rule.get('required', []))
        for key, deps in rule.get('dependentRequired', {}).items():
            if key in val:
                required.update(deps)
        if missing := required - val.keys():
            raise ValueError(f'{path}: missing {sorted(missing)}')
        for key, item in val.items():
            if 'propertyNames' in rule:
                enforce(key, rule['propertyNames'], source, f'{path}.<key>')
            sub = rule.get('properties', {}).get(key, rule.get('additionalProperties', True))
            if sub is False:
                raise ValueError(f'{path}: unknown property {key}')
            if sub is not True:
                enforce(item, sub, source, f'{path}.{key}')
    elif isinstance(val, list):
        for i, item in enumerate(val):
            enforce(item, rule.get('items', {}), source, f'{path}[{i}]')
        if len(val) < rule.get('minItems', 0) or (rule.get('uniqueItems') and len(set(val)) != len(val)):
            raise ValueError(f'{path}: empty or duplicate entries')
    elif isinstance(val, str):
        if len(val) < rule.get('minLength', 0) or not re.search(rule.get('pattern', ''), val):
            raise ValueError(f'{path}: invalid string {val!r}')
    elif kind in ('integer', 'number'):
        if not (rule.get('minimum', -3.4e38) <= val <= rule.get('maximum', 3.4e38) and val > rule.get('exclusiveMinimum', -math.inf)):
            raise ValueError(f'{path}: number out of bounds')


def document(path, name):
    obj = json.loads(path.read_text(encoding='utf-8'))
    file = name + '.schema.json'
    enforce(obj, schema(file), file, path.name)
    return obj


def validate_pack(pack_dir, errors, registry=None, translations=None):
    keys = set()
    registry = {} if registry is None else registry

    def collect(obj):
        if isinstance(obj, dict):
            for key, value in obj.items():
                if key.endswith('Key') and isinstance(value, str) and value.strip():
                    keys.add(value)
                collect(value)
        elif isinstance(obj, list):
            for item in obj:
                collect(item)

    def unique(rows, kind=None):
        result = {r['id']: r for r in rows}
        if len(rows) != len(result):
            raise ValueError(f'duplicate {kind or "local"} id')
        if kind:
            seen = registry.setdefault(kind, set())
            if duplicate := seen.intersection(result):
                raise ValueError(f'duplicate {kind} across packs: {sorted(duplicate)}')
            seen.update(result)
        return result

    def rewards(rows):
        for r in rows:
            kind = r['type']
            if kind == 'LOOT_CRATE' and pack_dir.name == 'vanilla_b42':
                raise ValueError('The vanilla guide must deliver rewards directly')
            if 'fluid' in r and kind != 'ITEM':
                raise ValueError('Only ITEM rewards can specify a fluid')
            if kind in ('CHOICE','RANDOM','LOOT_CRATE','ALL_TABLE'):
                if r.get('tableId') not in tables:
                    raise ValueError(f'{kind}: unknown reward table')
            elif kind == 'XP':
                if not {'amount','perk'} <= r.keys():
                    raise ValueError('XP requires perk and amount')
            elif kind == 'ITEM' and 'item' not in r:
                raise ValueError(f'incomplete reward: {kind}')
            if kind in ('TITLE','STAGE','TRAIT','RECIPE') and kind.lower() not in r:
                raise ValueError(f'{kind} requires {kind.lower()}')
            if kind == 'MAP_REVEAL' and not {'x','y','w','h'} <= r.keys():
                raise ValueError('MAP_REVEAL requires x, y, w and h')

    try:
        locales = {}
        for path in sorted((pack_dir / 'lang').glob('*.json')):
            if not re.fullmatch(r'(?!AUTO\.)[A-Z]{2,6}\.json', path.name) or path.is_symlink():
                raise ValueError(f'Invalid language file: {path.name}')
            values = json.loads(path.read_text(encoding='utf-8'))
            if not isinstance(values, dict) or not all(k.strip() and isinstance(v, str) and v.strip() and len(v.encode('utf-16-le'))<=131072 for k,v in values.items()):
                raise ValueError(f'lang/{path.name}: expected a nonblank string dictionary')
            locales[path.stem] = values
        if not locales:
            raise ValueError('Expected at least one lang/<CODE>.json')
        translations = {lang: (translations or {}).get(lang, {}) | values for lang, values in locales.items()}
        manifest = document(pack_dir / 'pack.json', 'pack')
        if manifest['id'] != pack_dir.name:
            raise ValueError('manifest id must match directory')
        if manifest['id'] in manifest.get('replacesPacks', []):
            raise ValueError('a pack cannot replace itself')
        bilingual = manifest['id'] == 'vanilla_b42' or pack_dir == STARTER
        if bilingual and (not {'EN','RU'} <= locales.keys() or locales['EN'].keys() != locales['RU'].keys()):
            raise ValueError('The guide and starter pack require EN/RU key parity')
        groups = unique(document(pack_dir / 'chapter_groups.json','chapter_group')['groups'], 'group')
        tables = unique([document(p,'reward_table') for p in sorted((pack_dir / 'reward_tables').glob('*.json'))], 'table')
        chapters = unique([document(p,'chapter') for p in sorted((pack_dir / 'chapters').glob('*.json'))], 'chapter')
        if not chapters:
            raise ValueError('missing chapters')
        quests = unique([q for ch in chapters.values() for q in ch['quests']], 'quest')
        emergency = pack_dir / 'emergency_items.json'
        if emergency.exists():
            items = document(emergency, 'emergency_items')['items']
            unique(items)
            collect(items)
        for table in tables.values():
            rewards(table['entries'])
        for cid, ch in chapters.items():
            if ch['groupId'] not in groups:
                raise ValueError(f'{cid}: unknown group')
            local_quests = unique(ch['quests'])
            if 'autofocusQuestId' in ch and ch['autofocusQuestId'] not in local_quests:
                raise ValueError(f'{cid}: invalid autofocus quest')
            unique(ch.get('canvasLabels', []))
            for label in ch.get('canvasLabels', []):
                if 'clickQuestId' in label and label['clickQuestId'] not in quests:
                    raise ValueError(f'{cid}: invalid canvas label quest')
            unique(ch.get('zones', []))
            for z in ch.get('zones', []):
                if ('unlockQuestId' in z or z.get('hideUntilUnlocked')) and z.get('unlockQuestId') not in quests:
                    raise ValueError(f'{cid}: invalid zone unlock')
            links = [link['questId'] for link in ch.get('quest_links', [])]
            if len(set(links)) != len(links) or set(links) - (quests.keys() - unique(ch['quests']).keys()):
                raise ValueError(f'{cid}: invalid cross-chapter link')
            for q in ch['quests']:
                if 'nodePreset' in q and q['nodePreset'] not in (manifest.get('nodePresets', {}) | ch.get('nodePresets', {})):
                    raise ValueError(f"{q['id']}: unknown node preset")
                for locale, strings in (translations or {}).items():
                    desc = strings.get(q['descKey'], '')
                    links = re.findall(r'\[\[quest:([a-z0-9_]+)\|[^\]\r\n]+\]\]', desc)
                    if len(links) != desc.count('[[quest:') or set(links) - quests.keys():
                        raise ValueError(f"{q['id']}: invalid {locale} quest link")
                deps = q.get('dependencies', [])
                if q.get('chapterId',cid) != cid or set(deps) - quests.keys() or q.get('minRequiredDependencies',0) > len(deps):
                    raise ValueError(f"{q['id']}: invalid chapter, dependency or threshold")
                unique(q['tasks'])
                if any(t['type'] == 'CHECKMARK' and t.get('count',1) != 1 for t in q['tasks']):
                    raise ValueError('CHECKMARK count must be 1')
                rows = list(q.get('rewards', []))
                for t in q['tasks']:
                    required = {'ITEM': {'item'}, 'FLUID': {'fluid'}, 'SKILL': {'perk'}, 'VISIT': {'x','y'}}
                    if missing := required.get(t['type'], set()) - t.keys():
                        raise ValueError(f"{q['id']}: missing task fields {sorted(missing)}")
                    if t.get('consume') and t['type'] not in ('ITEM','FLUID'):
                        raise ValueError('Only ITEM and FLUID can be consumed')
                    if t.get('bonusRewards') and not t.get('optional'):
                        raise ValueError('bonusRewards requires an optional task')
                    rows.extend(t.get('bonusRewards', []))
                unique(rows)
                rewards(rows)
        graphlib.TopologicalSorter({k:q.get('dependencies', []) for k,q in quests.items()}).prepare()
        collect([manifest, *groups.values(), *tables.values(), *chapters.values()])
        if bilingual and keys != locales['EN'].keys():
            raise ValueError('The guide and starter pack must translate every key')
        for code, values in locales.items():
            if missing := keys - values.keys():
                warnings.warn(f'{pack_dir.name}: {code} lacks {len(missing)} translations')
        for values in locales.values():
            keys.difference_update(values)
    except (ValueError, KeyError, OSError) as exc:
        errors.append(f'[PACK] {pack_dir.name}: {exc}')
    return keys


def check_linux_paths(mod: Path, errors: list[str], companion=False) -> None:
    # Windows Path equality and exists() both fold case. Compare directory entries as strings.
    files = {p.relative_to(mod).as_posix() for p in mod.rglob('*') if p.is_file()}
    def need(path):
        if path not in files:
            errors.append(f'[CASE] {mod.parent.name}: missing exact path {path}')

    base = 'media/data/' + ('knoxquest_packs/' if companion else 'packs/')
    index = base + 'index.json'
    need('mod.info')
    if not companion:
        need('media/scripts/knoxquest_items.txt')
    if not companion or mod == STARTER_MOD or index.lower() in {path.lower() for path in files}:
        need(index)
    try:
        folders = {path[len(base):].split('/')[0] for path in files if path.startswith(base) and '/' in path[len(base):]}
        if index in files:
            ids = json.loads((mod / index).read_bytes())['packs']
        else:
            ids = sorted(folders)
        if not isinstance(ids, list) or not ids or not all(isinstance(s, str) and re.fullmatch('[a-z0-9_]{1,64}', s) for s in ids):
            raise ValueError('invalid pack index')
        if not set(ids)<=folders or len(ids)!=len(set(ids)):
            errors.append(f'[CASE] {index}: {ids} vs {sorted(folders)}')
        for pack in folders:
            prefix = base + pack + '/'
            need(prefix + 'pack.json')
            need(prefix + 'chapter_groups.json')
            if not companion or mod == STARTER_MOD:
                need(prefix + 'lang/EN.json')
                need(prefix + 'lang/RU.json')
            if prefix+'pack.json' in files and json.loads((mod / prefix / 'pack.json').read_bytes())['id'] != pack:
                errors.append(f'[CASE] {prefix}pack.json: ID differs from folder')
            for path in files:
                if not path.startswith(prefix) or not path.lower().endswith('.json'):
                    continue
                name = path[len(prefix):]
                if name in ('pack.json','chapter_groups.json','emergency_items.json') or re.fullmatch(r'lang/(?!AUTO\.)[A-Z]{2,6}\.json',name):
                    continue
                if not re.fullmatch(r'(chapters|reward_tables)/[a-z0-9_]+\.json',name) or Path(name).stem != json.loads((mod / path).read_bytes())['id']:
                    errors.append(f'[CASE] Unexpected pack path or ID: {path}')
    except (OSError, ValueError, KeyError, TypeError) as exc:
        errors.append(f'[CASE] {mod.parent.name}: {exc}')

    translate = 'media/lua/shared/Translate/'
    if not companion:
        need('media/data/theme.json')
        for lang in ('EN','RU'):
            for category in ('IG_UI','ItemName'):
                need(f'{translate}{lang}/{category}.json')
    for path in files:
        if path.lower().startswith(translate.lower()) and path.lower().endswith('.json'):
            if not re.fullmatch(translate+r'(?!AUTO/)[A-Z]{2,6}/(IG_UI|ItemName)\.json',path):
                errors.append(f'[CASE] Unexpected translation path: {path}')
        if not path.lower().endswith('.lua'):
            continue
        if not re.fullmatch(r'media/lua/(client|shared|server)/.+\.lua',path):
            errors.append(f'[CASE] Invalid Lua path: {path}')
            continue
        text = (mod / path).read_text(encoding='utf-8')
        for target in re.findall(r'''\brequire\s*\(?\s*['"]([^'"]+)['"]''',text):
            if target == 'ISUI/ISPanel' and path.startswith('media/lua/client/'):
                continue  # B42.23.0 client/ISUI/ISPanel.lua, also checked by verify_vanilla.py
            if not any(f'media/lua/{side}/{target}.lua' in files for side in ('shared',path.split('/')[2])):
                errors.append(f'[CASE] {path}: unresolved require {target}')
        loader = path == 'media/lua/shared/KnoxQuest_Data.lua'
        for arg in re.findall(r'\bgetModFileReader\s*\([^,]+,\s*([^,)]+)',text):
            if loader and arg.strip()=='path':
                continue
            literal = re.fullmatch(r'''['"]([^'"]+)['"]''',arg.strip())
            if literal:
                need(literal[1])
            else:
                errors.append(f'[CASE] {path}: unverified dynamic reader {arg}')
        if loader:
            # The only dynamic reader builds paths from these literals and the index/file names above.
            for part in ('media/data/packs/','media/data/knoxquest_packs/','KnoxQuest/packs/','index.json','pack.json','/pack.json','chapter_groups.json',
                         'chapters','reward_tables','emergency_items.json','lang','lang/','^([A-Z]+)%.json$'):
                if f"'{part}'" not in text or any(s!=part for s in re.findall("'("+re.escape(part)+")'",text,re.I)):
                    errors.append(f'[CASE] {path}: expected loader literal {part}')


def check_lua_files(errors: list[str]) -> None:
    lua_files = [p for p in iter_repo_files() if p.suffix == ".lua"]
    for p in lua_files:
        raw = p.read_bytes()
        for idx, b in enumerate(raw):
            if b > 0x7F:
                errors.append(f"[LUA-ASCII] Non-ASCII byte 0x{b:02X} at offset {idx} in {rel(p)}")
                break
        text = raw.decode("utf-8", errors="replace")
        clean = re.sub(r'''(?:--)?\[(=*)\[.*?\]\1\]|--[^\n]*|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*' ''',
                       lambda m: ' ' + '\n' * m.group().count('\n'), text, flags=re.S | re.X)
        for match in re.finditer(r'\bnext\s*\(', clean):
            if not clean[:match.start()].rstrip().endswith(('.', ':')):
                line = clean.count('\n', 0, match.start()) + 1
                errors.append(f'[KAHLUA] Bare next() at {rel(p)}:{line}')
        for lineno, code in enumerate(clean.splitlines(), 1):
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
    screenshots_total = 0
    for p in iter_repo_files():
        r = rel(p)
        suffix = p.suffix.lower()
        if suffix in FORBIDDEN_EXTENSIONS:
            errors.append(f"[BINARY] Forbidden binary asset in repo: {r}")
            continue
        if suffix in IMAGE_EXTENSIONS:
            if not r.startswith(SCREENSHOT_PREFIX) or "/" in r[len(SCREENSHOT_PREFIX):]:
                errors.append(f"[BINARY] Image outside {SCREENSHOT_PREFIX}: {r}")
            elif suffix not in ALLOWED_SCREENSHOT_EXTENSIONS:
                errors.append(f"[BINARY] Disallowed screenshot format (use .png or .webp): {r}")
            else:
                size = p.stat().st_size
                screenshots_total += size
                if size > MAX_SCREENSHOT_BYTES:
                    errors.append(f"[BINARY] Screenshot exceeds {MAX_SCREENSHOT_BYTES // 1024} KB: {r} ({size} bytes)")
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
    if screenshots_total > MAX_SCREENSHOTS_TOTAL_BYTES:
        errors.append(
            f"[BINARY] Total screenshots exceed {MAX_SCREENSHOTS_TOTAL_BYTES // (1024 * 1024)} MB ({screenshots_total} bytes)"
        )


def check_translations(expected_keys: set[str], errors: list[str], translations) -> None:
    en_keys = set(translations['EN'])
    ru_keys = set(translations['RU'])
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
    version = kv.get('modversion', '')
    marker = ROOT / 'java/src/main/java/io/github/xhthc/knoxquest/KnoxQuestMarker.java'
    if not re.fullmatch(r'\d+\.\d+\.\d+',version) or f'VERSION = "{version}";' not in marker.read_text(encoding='utf-8') or \
            f"version = '{version}'" not in (ROOT / 'java/build.gradle').read_text(encoding='utf-8'):
        errors.append('[MODINFO] Release version mismatch in mod.info, Gradle or KnoxQuestMarker')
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
    check_linux_paths(ROOT / 'mod/42', errors)
    check_linux_paths(STARTER_MOD, errors, companion=True)
    staged = sorted((ROOT / 'build').glob('*_staging/*/42'))
    for mod in staged:
        check_linux_paths(mod, errors, companion=True)
    if not errors:
        print(f'[PASS] Linux case-sensitive paths: engine, starter template and {len(staged)} staged companion(s)')

    packs = ROOT / 'mod/42/media/data/packs'
    registry, pack_keys = {}, set()
    translations = {}
    for locale in ('EN','RU'):
        path = ROOT / 'mod/42/media/lua/shared/Translate' / locale / 'IG_UI.json'
        try:
            values = json.loads(path.read_text(encoding='utf-8'))
            if not isinstance(values, dict) or not all(isinstance(v, str) for v in values.values()):
                raise ValueError('expected a string dictionary')
            translations[locale] = values
            names = json.loads(path.with_name('ItemName.json').read_text(encoding='utf-8'))
            if not isinstance(names, dict) or not all(isinstance(v, str) and v.strip() for v in names.values()):
                raise ValueError('ItemName.json: expected a nonempty string for each item name')
            if names.get('KnoxQuest.LootCrate') in (None, 'KnoxQuest.LootCrate'):
                raise ValueError('ItemName.json: missing localized KnoxQuest.LootCrate name')
        except (ValueError, OSError) as exc:
            errors.append(f'[I18N] {locale}: {exc}')
    if not (packs / 'vanilla_b42').is_dir():
        errors.append('[PACK] Missing packs/vanilla_b42')
    for folder in sorted(p for p in packs.glob('*') if p.is_dir()):
        pack_keys.update(validate_pack(folder, errors, registry, translations))
    validate_pack(STARTER,errors,registry)
    if args.pack_dir:
        validate_pack(args.pack_dir.resolve(), errors)

    if len(translations) == 2:
        check_translations(pack_keys, errors, translations)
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
