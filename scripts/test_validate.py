import unittest
from unittest.mock import patch
from pathlib import Path
import tempfile
import json
import shutil
import validate_all as v


class ValidationTests(unittest.TestCase):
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

    def test_contract(self):
        with tempfile.TemporaryDirectory() as tmp:
            pack = Path(tmp) / 'example_pack'
            shutil.copytree(v.ROOT / 'mod/42/media/data/packs/example_pack', pack)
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
            shutil.copytree(v.ROOT / 'mod/42/media/data/packs/example_pack', pack)
            path = pack / 'chapters/getting_started.json'
            for key, bad in [('schedule','hourly'), ('cooldownSeconds',-1), ('zone','missing'), ('bonus','missing'), ('emergency',0)]:
                ch = json.loads((v.ROOT / 'mod/42/media/data/packs/example_pack/chapters/getting_started.json').read_text(encoding='utf-8'))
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

    def test_description_links(self):
        with tempfile.TemporaryDirectory() as tmp:
            pack = Path(tmp) / 'example_pack'
            shutil.copytree(v.ROOT / 'mod/42/media/data/packs/example_pack', pack)
            errors = []
            v.validate_pack(pack, errors, translations={'EN':{'IGUI_KnoxQuest_Example_Q_Welcome_Desc':'[[quest:missing|Go]]'}})
            self.assertTrue(errors)

    def test_pack_locale_and_reward_fields(self):
        with tempfile.TemporaryDirectory() as tmp:
            pack = Path(tmp) / 'example_pack'
            shutil.copytree(v.ROOT / 'mod/42/media/data/packs/example_pack', pack)
            lang = pack / 'lang/EN.json'
            lang.parent.mkdir()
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
