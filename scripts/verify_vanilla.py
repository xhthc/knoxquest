"""Check every survival guide resource and town center against a local B42.23.0 install."""

import json
import re
import sys
from pathlib import Path


def objects(value):
    if isinstance(value, dict):
        yield value
        for child in value.values():
            yield from objects(child)
    elif isinstance(value, list):
        for child in value:
            yield from objects(child)


def verify(media):
    root = Path(__file__).resolve().parents[1]
    packs = (root / 'mod/42/media/data/packs/vanilla_b42', root / 'templates/starter_pack_mod/42/media/data/knoxquest_packs/starter_pack')
    rows = []
    for pack in packs:
        docs = [json.loads(p.read_bytes()) for p in pack.rglob('*.json') if p.parent.name != 'lang']
        count = sum(len(doc.get('quests', [])) for doc in docs)
        if count != (7 if pack.name == 'starter_pack' else 97):
            raise ValueError(f'Unexpected quest count in {pack.name}: {count}')
        print(f'{pack.name}: {count} quests')
        rows.extend(objects(docs))
    if any(r.get('type') == 'LOOT_CRATE' for r in rows):
        raise ValueError('The vanilla guide must deliver rewards directly')
    reward_items = {r['item'] for r in rows if r.get('type') == 'ITEM'}
    for locale in ('EN', 'RU'):
        path = media / 'lua/shared/Translate' / locale / 'ItemName.json'
        names = json.loads(path.read_bytes())
        if missing := {item for item in reward_items if not names.get(item) or names[item] == item}:
            raise ValueError(f'{locale}/ItemName.json: missing reward names: {sorted(missing)}')
    print(f'[PASS] Guide and starter: {len(reward_items)} ITEM names in both vanilla locales')
    generated = media / 'scripts/generated'

    def check(kind, references, files, pattern):
        sources = {}
        for file in sorted(files):
            for i, line in enumerate(file.read_text(encoding='utf-8-sig').splitlines(), 1):
                for name in re.findall(pattern, line):
                    sources.setdefault(name, f'{file.relative_to(media).as_posix()}:{i}')
        if not references or references - sources.keys():
            raise ValueError(f'{kind}: missing {sorted(references - sources.keys())}')
        print(f'{kind}: {len(references)}')
        for ref in sorted(references):
            print(f'  {ref} {sources[ref]}')

    def values(field):
        return {r[field] for r in rows if isinstance(r.get(field), str)}

    items = values('item') | values('icon') | {v for r in rows for v in r.get('items', []) if isinstance(v, str)}
    files = list((generated / 'items').glob('*.txt'))
    if any(not item.startswith('Base.') for item in items):
        raise ValueError('Non-vanilla item module')
    for path in files:
        text = path.read_text(encoding='utf-8-sig')
        if not re.match(r'\s*module Base\b', text):
            raise ValueError(f'Unexpected module: {path.name}')
        for name, body in re.findall(r'(?ms)^    item (\w+)\s*\{(.*?)^    \}', text):
            if 'Base.' + name in items and re.search(r'(?i)Obsolete\s*=\s*true', body):
                raise ValueError(f'Obsolete item: {name}')
    check('item/icon', {s[5:] for s in items}, files, r'^\s*item\s+(\w+)\s*$')
    check('fluid', values('fluid'), generated.glob('fluids*.txt'), r'^\s*fluid (\w+)')
    check('trait', values('trait'), [generated / 'characters/character_traits.txt'], r'^\s*character_trait_definition (base:\w+)')
    check('perk', values('perk'), [media / 'lua/shared/RadioCom/ISRadioInteractions.lua'], r'Perks\.(\w+)')
    check('animal', values('animalType'), (media / 'lua/shared/Definitions/animal').glob('*.lua'),
          r'^AnimalDefinitions\.animals\["(\w+)"\] = \{\}')
    recipes = values('recipe') | {r['target'] for r in rows if r.get('type') == 'CRAFT' and 'target' in r}
    entities = {r['target'] for r in rows if r.get('type') == 'BUILD' and 'target' in r and r['target'] != 'BARRICADE'}
    entities.update(s for r in rows for s in r.get('targets', []))
    check('recipe', recipes, (generated / 'recipes').rglob('*.txt'), r'^\s*craftRecipe (\w+)')
    check('entity', entities, (generated / 'entities').rglob('*.txt'), r'^\s*entity (\w+)')

    labels = media / 'maps/Muldraugh, KY/worldmap-annotations.lua'
    towns = {}
    for line, text in enumerate(labels.read_text(encoding='utf-8-sig').splitlines(), 1):
        m = re.search(r'"MapLabel_(\w+)", "text-town", (\d+), (\d+)', text)
        if m:
            towns[m[1].lower()] = (int(m[2]), int(m[3]), line)
    visited = set()
    for quest in rows:
        for task in quest.get('tasks', []):
            if task['type'] != 'VISIT':
                continue
            name = quest['id'].removeprefix('v_visit_').replace('_', '')
            x, y, line = towns[name]
            if (task['x'], task['y']) != (x, y) or not any(
                r['type'] == 'MAP_REVEAL' and (r['x'], r['y']) == (x, y) and min(r['w'], r['h']) > 2 * task['radius']
                for r in quest['rewards']
            ):
                raise ValueError(f'Visit or map mismatch: {name}')
            visited.add(name)
            print(f'{name} {x} {y} {labels.name}:{line}')
    if visited != set('echocreek muldraugh rosewood riverside westpoint brandenburg irvington louisville'.split()):
        raise ValueError('Incomplete town list')
    if 'ISPanel.lua' not in {p.name for p in (media / 'lua/client/ISUI').iterdir()}:
        raise ValueError('Missing vanilla client/ISUI/ISPanel.lua')
    print('[PASS] Vanilla references, ISUI/ISPanel and eight town centers')


if __name__ == '__main__':
    if len(sys.argv) != 2:
        sys.exit('Usage: python scripts/verify_vanilla.py PZ_INSTALL_DIR')
    verify(Path(sys.argv[1]) / 'media')
