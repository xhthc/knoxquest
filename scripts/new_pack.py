#!/usr/bin/env python3
"""Create and validate a vanilla-only KnoxQuest companion mod."""

import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile

from validate_all import ROOT, STARTER_MOD, check_linux_paths


def write(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n', encoding='utf-8', newline='\n')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', type=Path, required=True, help='New mod directory (contains 42/)')
    parser.add_argument('--mod-id', required=True)
    parser.add_argument('--pack-id', required=True)
    parser.add_argument('--title', required=True)
    parser.add_argument('--replace-vanilla', action='store_true')
    args = parser.parse_args()
    mod, pack, title = args.mod_id, args.pack_id, args.title.strip()
    if not re.fullmatch('[A-Za-z][A-Za-z0-9_]{0,63}', mod) or mod.lower() == 'knoxquest':
        parser.error('Choose a unique mod ID: ASCII letter, then letters, digits or underscores (64 maximum)')
    if not re.fullmatch('[a-z0-9_]{1,64}', pack) or pack == 'vanilla_b42':
        parser.error('Choose a unique pack ID: 1 to 64 lowercase letters, digits or underscores')
    if not title or len(title) > 128 or not args.title.isprintable():
        parser.error('Title must be one printable line (128 characters maximum)')
    if args.out.exists() or args.out.is_symlink():
        parser.error('Output already exists')
    (ROOT / 'build').mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=ROOT / 'build') as tmp:
        staged = Path(tmp) / mod
        shutil.copytree(STARTER_MOD.parent, staged)
        version = staged / '42'
        (version / 'mod.info').write_text(f'name={title}\nid={mod}\nrequire=\\KnoxQuest\nversionMin=42.23\n', encoding='utf-8', newline='\n')
        base = version / 'media/data/knoxquest_packs'
        write(base / 'index.json', {'packs': [pack]})
        dest = base / pack
        if pack != 'starter_pack':
            (base / 'starter_pack').rename(dest)
        # Scope the template's registry IDs so two generated mods can run together.
        prefix = pack if len(pack) <= 48 else pack[:30] + '_' + hashlib.sha256(pack.encode()).hexdigest()[:16]
        prefix += '_'
        for path in list(dest.rglob('*.json')):
            text = re.sub(r'(?<=[":])st_', prefix, path.read_text(encoding='utf-8'))
            data = json.loads(text)
            if path.name == 'pack.json':
                data['id'] = pack
                if args.replace_vanilla:
                    data['replacesPacks'] = ['vanilla_b42']
            elif path.parent.name == 'lang':
                data['house'] = title
            if path.stem.startswith('st_'):
                path = path.rename(path.with_name(prefix + path.name[3:]))
            write(path, data)
        errors = []
        check_linux_paths(version, errors, companion=True)
        if errors:
            parser.error('; '.join(errors))
        subprocess.run([sys.executable, str(Path(__file__).with_name('validate_all.py')), '--pack-dir', str(dest)], check=True)
        shutil.copytree(staged, args.out)
    print(f'Created {args.out}')


if __name__ == '__main__':
    main()
