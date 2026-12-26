import unittest
from unittest.mock import patch
from pathlib import Path
import tempfile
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
        import json
        import shutil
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


if __name__ == '__main__':
    unittest.main()
