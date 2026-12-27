import unittest
from unittest.mock import patch
from pathlib import Path
import tempfile
import json
import shutil
import subprocess
import sys
import validate_all as v


class ValidationTests(unittest.TestCase):
    def test_task_unit(self):
        spec = v.schema('chapter.schema.json')['$defs']['task']
        task = {'id': 'read', 'type': 'CHECKMARK'}
        for unit in ('days', 'hours'):
            v.enforce(task | {'unit': unit}, spec, 'chapter.schema.json', 'task')
        with self.assertRaises(ValueError):
            v.enforce(task | {'unit': 'minutes'}, spec, 'chapter.schema.json', 'task')

    def test_scaffold(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / 'RiverWatch'
            def scaffold(mod, pack, title='River Watch'):
                return subprocess.run([sys.executable, str(v.ROOT / 'scripts/new_pack.py'), '--out', str(out),
                                       '--mod-id', mod, '--pack-id', pack, '--title', title, '--replace-vanilla'],
                                      capture_output=True, text=True)
            for args in [('../River', 'river'), ('RiverWatch', 'A'), ('KnoxQuest','river'),
                         ('RiverWatch','vanilla_b42'), ('RiverWatch','river','Bad\nid=Other')]:
                self.assertNotEqual(scaffold(*args).returncode, 0)
                self.assertFalse(out.exists())
            result = scaffold('RiverWatch', 'river_watch')
            self.assertEqual(result.returncode, 0, result.stderr + result.stdout)
            self.assertIn('VALIDATION PASSED', result.stdout)
            self.assertNotEqual(scaffold('Other', 'other').returncode, 0)
            self.assertIn('id=RiverWatch\n', (out/'42/mod.info').read_text(encoding='utf-8'))
            base = out/'42/media/data/knoxquest_packs'
            self.assertEqual(json.loads((base/'index.json').read_bytes()), {'packs':['river_watch']})
            pack = base/'river_watch'
            manifest = json.loads((pack/'pack.json').read_bytes())
            self.assertEqual(manifest['id'], 'river_watch')
            self.assertEqual(manifest['replacesPacks'], ['vanilla_b42'])
            for code in ('EN','RU'):
                self.assertEqual(json.loads((pack/f'lang/{code}.json').read_bytes())[manifest['nameKey']], 'River Watch')
            errors,registry = [],{}
            v.check_linux_paths(out/'42', errors, companion=True)
            v.validate_pack(v.STARTER,errors,registry)
            v.validate_pack(pack,errors,registry)
            self.assertEqual(errors,[])
            self.assertEqual(len(registry['quest']),14)

    def test_linux_paths(self):
        with tempfile.TemporaryDirectory() as tmp:
            mod = Path(tmp) / '42'
            shutil.copytree(v.ROOT / 'mod/42/media', mod / 'media', ignore=shutil.ignore_patterns('java', 'fonts'))
            shutil.copy2(v.ROOT / 'mod/42/mod.info', mod)
            errors = []
            v.check_linux_paths(mod, errors)
            self.assertFalse(errors, errors)
            for path in ['../mod.info','scripts/knoxquest_items.txt','data/packs/index.json', 'data/packs/vanilla_b42/pack.json', 'data/packs/vanilla_b42/lang/EN.json',
                         'data/packs/vanilla_b42/chapters/v_day_one.json','data/packs/vanilla_b42/reward_tables/tools_crate.json',
                         'lua/shared/Translate/RU/ItemName.json','lua/shared/KnoxQuest_Data.lua']:
                src = mod / 'media' / path
                src.rename(src.with_name(src.name.swapcase()))
                errors = []
                v.check_linux_paths(mod, errors)
                self.assertTrue(errors, path)
                src.with_name(src.name.swapcase()).rename(src)
            for file, old, bad in [('client/KnoxQuest_Bridge.lua','ISUI/ISPanel','ISUI/ISpanel'),
                                   ('server/KnoxQuest_ServerState.lua','KnoxQuest_Data','KnoxQuest_data'),
                                   ('shared/KnoxQuest_Data.lua','chapter_groups.json','Chapter_groups.json'),
                                   ('shared/KnoxQuest_Data.lua','/pack.json','/Pack.json'),
                                   ('shared/KnoxQuest_Data.lua','media/data/knoxquest_packs/','media/Data/knoxquest_packs/')]:
                src = mod / 'media/lua' / file
                text = src.read_text()
                src.write_text(text.replace(old,bad))
                errors = []
                v.check_linux_paths(mod,errors)
                self.assertTrue(errors,bad)
                src.write_text(text)
            extra=Path(tmp)/'Story/42'
            pack=extra/'media/data/knoxquest_packs/example_pack'
            shutil.copytree(v.ROOT/'tests/packs/example_pack',pack,ignore=shutil.ignore_patterns('lang'))
            (extra/'mod.info').write_text('id=Example_Pack\n')
            errors=[]
            v.check_linux_paths(extra,errors,companion=True)
            self.assertFalse(errors,errors)
            (pack.parent/'Index.json').write_text('{"packs":["example_pack"]}')
            v.check_linux_paths(extra,errors,companion=True)
            self.assertTrue(errors)

    def test_replacements(self):
        with tempfile.TemporaryDirectory() as tmp:
            pack = Path(tmp) / 'example_pack'
            shutil.copytree(v.ROOT / 'tests/packs/example_pack', pack)
            path = pack / 'pack.json'
            data = json.loads(path.read_bytes())
            for ids, invalid in [(['missing'], False), ([],False), (['example_pack'],True), (['a','a'],True), ('a',True), (['A'],True)]:
                path.write_text(json.dumps(data | {'replacesPacks': ids}))
                errors = []
                v.validate_pack(pack,errors)
                self.assertEqual(invalid,bool(errors),errors)

    def test_vanilla_guide(self):
        packs = v.ROOT / 'mod/42/media/data/packs'
        self.assertEqual({'packs': ['vanilla_b42']}, json.loads((packs / 'index.json').read_bytes()))
        folder = packs / 'vanilla_b42'
        self.assertFalse((packs / 'example_pack').exists())
        keys = set()

        def references(obj):
            if isinstance(obj, dict):
                for key, value in obj.items():
                    if key.endswith('Key'):
                        keys.add(value)
                    references(value)
            elif isinstance(obj, list):
                for child in obj:
                    references(child)

        for path in folder.rglob('*.json'):
            doc = json.loads(path.read_text(encoding='utf-8'))
            if path.parent.name != 'lang':
                references(doc)
            if path.parent.name in ('chapters', 'reward_tables'):
                self.assertEqual(path.stem, doc['id'])
        for lang in ('EN', 'RU'):
            strings = json.loads((folder / f'lang/{lang}.json').read_text(encoding='utf-8'))
            self.assertEqual(keys, strings.keys())
            self.assertTrue(all(value.strip() for value in strings.values()))

    def test_phase46_pack_contract(self):
        with tempfile.TemporaryDirectory() as tmp:
            pack = Path(tmp) / 'example_pack'
            shutil.copytree(v.ROOT / 'tests/packs/example_pack', pack)
            path = pack / 'chapters/getting_started.json'
            ch = json.loads(path.read_text(encoding='utf-8'))
            manifest_path = pack / 'pack.json'
            manifest = json.loads(manifest_path.read_text(encoding='utf-8'))
            manifest.setdefault('nodePresets', {})['base'] = {'shape': 'circle', 'size': 0.75, 'iconScale': 1.0}
            manifest_path.write_text(json.dumps(manifest), encoding='utf-8')
            q = ch['quests'][0]
            ch.setdefault('nodePresets', {})['local'] = {'size': 2.5}
            ch.update(titleColor='#abcdef',
                      autofocusQuestId=q['id'], sequentialTasks=True,
                      canvasLabels=[dict(id='label', textKey='label_key', x=0, y=1, color='#abcdef',
                                         scale=3, lockPosition=True, clickQuestId=q['id'])])
            q.update(nodePreset='base', iconScale=0.3, size=0.75, hideDependentLines=True,
                     sequentialTasks=True, maxCompletableDependents=1, hideExcludedDependents=True, tags=['a', 'b'])
            path.write_text(json.dumps(ch), encoding='utf-8')
            errors = []
            v.validate_pack(pack, errors)
            self.assertFalse(errors, errors)
            other = json.loads((pack / 'chapters/roads.json').read_text(encoding='utf-8'))['quests'][0]['id']
            for target, key, bad in [(ch, 'autofocusQuestId', 'missing'), (ch, 'autofocusQuestId', other), (ch, 'titleColor', '#12345678'),
                                     (ch, 'nodePresets', {'BAD': {}}),
                                     (ch, 'nodePresets', {'local': {'size': 0.74}}),
                                     (ch, 'nodePresets', {'local': {'iconScale': 1.01}}),
                                     (ch, 'canvasLabels', [dict(id='x', textKey='k', x=0, y=0, clickQuestId='missing')]),
                                     (ch, 'canvasLabels', [dict(id='x', textKey='k', x=0, y=0, scale=0.49)]),
                                     (ch, 'canvasLabels', [dict(id='x', textKey='k', x=0, y=0)] * 2),
                                     (q, 'nodePreset', 'missing'), (q, 'size', 2.51), (q, 'iconScale', 0.29),
                                     (q, 'maxCompletableDependents', 0), (q, 'maxCompletableDependents', 2147483648), (q, 'tags', ['a', 'a']),
                                     (q, 'sequentialTasks', 1)]:
                original = target[key]
                target[key] = bad
                path.write_text(json.dumps(ch), encoding='utf-8')
                errors = []
                v.validate_pack(pack, errors)
                self.assertTrue(errors, (key, bad))
                target[key] = original
            ch['canvasLabels'][0]['clickQuestId'] = other
            q['nodePreset'] = 'local'
            path.write_text(json.dumps(ch), encoding='utf-8')
            errors = []
            v.validate_pack(pack, errors)
            self.assertFalse(errors, errors)

    def test_phase46_theme_and_group(self):
        theme = json.loads((v.ROOT / 'mod/42/media/data/theme.json').read_text(encoding='utf-8'))
        theme.update(edgeStyle='chevron', tagColors={'survival': '#123abc'})
        theme['palette']['dependencyRequiresColor'] = '#123456'
        theme['presets']['knox_native']['dependencyRequiredForColor'] = '#abcdef'
        v.enforce(theme, v.schema('theme.schema.json'), 'theme.schema.json', 'theme')
        for value in ['#12345678', 'red']:
            theme['tagColors']['survival'] = value
            with self.assertRaises(ValueError):
                v.enforce(theme, v.schema('theme.schema.json'), 'theme.schema.json', 'theme')
        theme['tagColors'] = {'survival': '#123456'}
        for section in [theme['palette'], theme['presets']['knox_native']]:
            section['dependencyRequiresColor'] = '#12345678'
            with self.assertRaises(ValueError):
                v.enforce(theme, v.schema('theme.schema.json'), 'theme.schema.json', 'theme')
            section['dependencyRequiresColor'] = '#123456'
        groups = {'groups': [dict(id='g', titleKey='k', order=0, icon='i', titleColor='#abcdef')]}
        v.enforce(groups, v.schema('chapter_group.schema.json'), 'chapter_group.schema.json', 'groups')
        groups['groups'][0]['titleColor'] = '#abcdef99'
        with self.assertRaises(ValueError):
            v.enforce(groups, v.schema('chapter_group.schema.json'), 'chapter_group.schema.json', 'groups')

    def test_kahlua(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(v, 'rel', return_value='lint.lua'):
            file = Path(tmp) / 'lint.lua'
            with patch.object(v, 'iter_repo_files', return_value=[file]):
                for code, bad in [('next(t)', True), ('return next \n(t)', True),
                                  ('obj:next(t); t.next(); obj . next(t)', False),
                                  ('-- next()\nprint("next(") --[[next()]]', False)]:
                    file.write_text(code, encoding='ascii')
                    errors = []
                    v.check_lua_files(errors)
                    self.assertEqual(bool(errors), bad, code)

    def test_item_copy(self):
        with tempfile.TemporaryDirectory() as tmp:
            pack = Path(tmp) / 'example_pack'
            shutil.copytree(v.ROOT / 'tests/packs/example_pack', pack)
            chapter = pack / 'chapters/getting_started.json'
            data = json.loads(chapter.read_text(encoding='utf-8'))
            q = data['quests'][0]
            q['tasks'][0].update(labelKey='', hintKey='tip')
            q['rewards'] = [dict(id='new', type='TITLE', title='scout', hintKey='tip')]
            for value, bad in [('tip', False), (42, True), ('bad\nkey', True)]:
                q['rewards'][0]['hintKey'] = value
                chapter.write_text(json.dumps(data), encoding='utf-8')
                errors = []
                keys = v.validate_pack(pack, errors)
                self.assertEqual(bool(errors), bad, errors)
                if not bad:
                    self.assertIn('tip', keys)
                    self.assertNotIn('', keys)
            q['rewards'][0]['hintKey'] = 'tip'
            for kind in ('BUILD', 'CRAFT'):
                q['tasks'][0].update(type=kind, target=42)
                chapter.write_text(json.dumps(data), encoding='utf-8')
                errors = []
                v.validate_pack(pack, errors)
                self.assertTrue(errors, kind)

    def test_contract(self):
        with tempfile.TemporaryDirectory() as tmp:
            pack = Path(tmp) / 'example_pack'
            shutil.copytree(v.ROOT / 'tests/packs/example_pack', pack)
            chapter = pack / 'chapters/getting_started.json'
            data = json.loads(chapter.read_text(encoding='utf-8'))
            for change in [dict(requiresMods='bad'), dict(zones=[dict(id='z', x=0, y=0, w=-1, h=2, labelKey='k', tintHex='#AAAAAA')]),
                           dict(quest_links=[dict(questId='missing', x=0, y=0)]),
                           dict(quests=[dict(data['quests'][0], dependencies=['ex_welcome'])]),
                           dict(quests=[dict(data['quests'][0], rewards=[dict(type='RANDOM', id='r', tableId='missing')])])]:
                chapter.write_text(json.dumps(data | change), encoding='utf-8')
                errors = []
                v.validate_pack(pack, errors)
                self.assertTrue(errors, change)

    def test_extensions(self):
        with tempfile.TemporaryDirectory() as tmp:
            pack = Path(tmp) / 'example_pack'
            shutil.copytree(v.ROOT / 'tests/packs/example_pack', pack)
            path = pack / 'chapters/getting_started.json'
            for key, bad in [('schedule','hourly'), ('cooldownSeconds',-1), ('zone','missing'), ('bonus','missing'), ('emergency',0)]:
                ch = json.loads((v.ROOT / 'tests/packs/example_pack/chapters/getting_started.json').read_text(encoding='utf-8'))
                if key == 'zone':
                    ch['zones'][0]['unlockQuestId'] = bad
                elif key == 'bonus':
                    ch['quests'][0]['tasks'][0].update(optional=True, bonusRewards=[dict(id='extra',type='CHOICE',tableId=bad)])
                elif key == 'emergency':
                    (pack / 'emergency_items.json').write_text(json.dumps(dict(items=[dict(id='a', item='Base.Pencil', labelKey='k', cooldownSeconds=bad)])))
                else:
                    ch['quests'][0][key] = bad
                path.write_text(json.dumps(ch), encoding='utf-8')
                errors = []
                v.validate_pack(pack, errors)
                self.assertTrue(errors, key)

    def test_community_languages(self):
        with tempfile.TemporaryDirectory() as tmp:
            pack = Path(tmp) / 'example_pack'
            shutil.copytree(v.ROOT / 'tests/packs/example_pack', pack)
            lang = pack / 'lang'
            (lang / 'EN.json').rename(lang / 'PTBR.json')
            (lang / 'RU.json').unlink()
            errors = []
            self.assertFalse(v.validate_pack(pack, errors))
            self.assertFalse(errors)
            full = (lang / 'PTBR.json').read_bytes()
            (lang / 'PTBR.json').write_text('{}')
            with self.assertWarnsRegex(UserWarning, 'PTBR'):
                v.validate_pack(pack, errors)
            (lang / 'PTBR.json').write_bytes(full)
            (lang / 'DE.json').write_text('{}')
            with self.assertWarnsRegex(UserWarning, 'DE'):
                v.validate_pack(pack, errors)
            self.assertFalse(errors)
            (lang / 'DE.json').unlink()
            (lang / 'AUTO.json').write_text('{}')
            v.validate_pack(pack, errors)
            self.assertTrue(errors)
            (lang / 'AUTO.json').unlink()
            errors.clear()
            path = pack / 'pack.json'
            original = path.read_bytes()
            path.write_text(json.dumps(json.loads(original) | {'defaultLanguage': 'AUTO'}))
            v.validate_pack(pack, errors)
            self.assertTrue(errors)
            path.write_bytes(original)
            errors.clear()
            (lang / 'PTBR.json').rename(lang / 'pt-br.json')
            v.validate_pack(pack, errors)
            self.assertTrue(errors)
            (lang / 'pt-br.json').unlink()
            errors.clear()
            v.validate_pack(pack, errors)
            self.assertTrue(errors)

    def test_description_links(self):
        with tempfile.TemporaryDirectory() as tmp:
            pack = Path(tmp) / 'example_pack'
            shutil.copytree(v.ROOT / 'tests/packs/example_pack', pack)
            errors = []
            path = pack / 'lang/EN.json'
            path.write_text(json.dumps({'IGUI_KnoxQuest_Example_Q_Welcome_Desc':'[[quest:missing|Go]]'}), encoding='utf-8')
            v.validate_pack(pack, errors)
            self.assertTrue(errors)

    def test_screenshot_allowlist(self):
        allowed = ['assets/screenshots/en/graph.png', 'assets/screenshots/ru/quest.webp']
        rejected = ['assets/other.png', 'docs/stray.png', 'assets/screenshots/flat.png',
                    'assets/screenshots/de/graph.png', 'assets/screenshots/ru/extra/quest.png',
                    'assets/screenshots/en/photo.jpg', 'assets/screenshots/ru/clip.gif',
                    'assets/screenshots/en/client.jar', 'fonts/body.ttf', 'mod/42/lib.dll', 'build_out.zip']
        with tempfile.TemporaryDirectory() as tmp, patch.object(v, 'ROOT', Path(tmp)):
            for name in allowed + rejected:
                path = v.ROOT / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.touch()
                with self.subTest(name=name), patch.object(v, 'iter_repo_files', return_value=[path]):
                    errors = []
                    v.check_secrets_and_binaries(errors)
                    self.assertEqual(not errors, name in allowed, errors)

    def test_screenshot_limits(self):
        for sizes, allowed in [([600 * 1024], True), ([600 * 1024 + 1], False),
                               ([512 * 1024] * 6, True), ([512 * 1024] * 6 + [1], False)]:
            with self.subTest(sizes=sizes), tempfile.TemporaryDirectory() as tmp, patch.object(v, 'ROOT', Path(tmp)):
                for i, size in enumerate(sizes):
                    lang = 'ru' if i % 2 else 'en'
                    path = v.ROOT / f'assets/screenshots/{lang}/{i}.png'
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_bytes(bytes(size))
                errors = []
                v.check_secrets_and_binaries(errors)
                self.assertEqual(not errors, allowed, errors)

    def test_pack_locale_and_reward_fields(self):
        with tempfile.TemporaryDirectory() as tmp:
            pack = Path(tmp) / 'example_pack'
            shutil.copytree(v.ROOT / 'tests/packs/example_pack', pack)
            lang = pack / 'lang/EN.json'
            lang.parent.mkdir(exist_ok=True)
            key = 'IGUI_KnoxQuest_Example_Q_Welcome_Desc'
            lang.write_text(json.dumps({key: 'Local text'}), encoding='utf-8')
            errors = []
            self.assertNotIn(key, v.validate_pack(pack, errors))
            self.assertFalse(errors)
            lang.write_text(json.dumps({key: '[[quest:missing|Go]]'}), encoding='utf-8')
            v.validate_pack(pack, errors)
            self.assertTrue(errors)
            lang.unlink()
            chapter = pack / 'chapters/roads.json'
            data = json.loads(chapter.read_text(encoding='utf-8'))
            del data['quests'][2]['rewards'][0]['w']
            chapter.write_text(json.dumps(data), encoding='utf-8')
            errors = []
            v.validate_pack(pack, errors)
            self.assertTrue(errors)


if __name__ == '__main__':
    unittest.main()
