"""Offline resource checks for the portable music player; no client or media playback."""
import json
import unittest
from pathlib import Path

import check_recipe_balance as balance
from test_item_refresh import rgba

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/custommusic'
NAME = 'portable_music_player'
ID = 'custommusic:' + NAME


class PortablePlayerResources(unittest.TestCase):
    def test_item_model_with_wearable_controls_and_complete_atlas(self):
        path = ASSETS / 'models/item' / (NAME + '.json')
        self.assertTrue(path.is_file(), 'item model is missing')
        model = json.loads(path.read_text())
        self.assertEqual(model['textures']['particle'], 'custommusic:item/' + NAME)
        self.assertEqual(model['textures']['atlas'], 'custommusic:item/' + NAME)
        w, h, pixels = rgba((ASSETS / 'textures/item' / (NAME + '.png')).read_bytes())
        self.assertEqual((w, h), (32, 32))
        self.assertGreater(len(set(pixels)), 12)
        self.assertLessEqual(len(set(pixels)), 48)
        self.assertGreaterEqual(len(model['elements']), 4)
        self.assertLessEqual(len(model['elements']), 12)
        for part in model['elements']:
            self.assertTrue(all(0 <= a < b <= 16 for a, b in zip(part['from'], part['to'])))
            self.assertEqual(set(part['faces']), {'north', 'south', 'east', 'west', 'up', 'down'})
            for f in part['faces'].values():
                self.assertEqual(f['texture'], '#atlas')
                u0,v0,u1,v1 = f['uv']
                self.assertTrue(0 <= u0 < u1 <= 16 and 0 <= v0 < v1 <= 16)
                self.assertTrue(all(pixels[y*w+x][3] == 255
                                    for y in range(int(2*v0), int(2*v1))
                                    for x in range(int(2*u0), int(2*u1))),
                                'face UV samples transparent texels')
        self.assertTrue({'gui','ground','firstperson_righthand','thirdperson_righthand'} <= model['display'].keys())

    def test_engineering_gate_recipe_and_stack_bound(self):
        path = balance.DATA / 'recipe' / (NAME + '.json')
        self.assertTrue(path.is_file(), 'engineering recipe is missing')
        recipe = balance.parse(NAME, balance.read(path))
        self.assertEqual((recipe.group,recipe.result,recipe.count), ('audio', ID, 1))
        ingredients = ('player','cm_battery_pack','membrane','coil','cm_controller_shell')
        self.assertEqual(recipe.parts, tuple((('custommusic:'+item,), 1) for item in ingredients))
        gate, = (g for g in balance.read(balance.DATA/'progression/stages.json')['recipeGates'] if g['resultId']==ID)
        self.assertEqual((gate['tier'],set(gate['requires'])), (2,{'custommusic:acoustics','custommusic:electronics'}))
        raw = balance.read(path)
        with self.assertRaisesRegex(ValueError,'stack'):
            balance.parse(NAME,{**raw,'result':{**raw['result'],'count':2}})

    def test_all_item_name_locales(self):
        key = 'item.custommusic.' + NAME
        names = {p.stem:json.loads(p.read_text(encoding='utf8')).get(key) for p in (ASSETS/'lang').glob('*.json')}
        self.assertEqual(len(names),21)
        self.assertEqual(names['en_us'],'Portable Music Player')
        self.assertEqual(names['ru_ru'],'Портативный плеер')
        self.assertTrue(all(name and name.strip() and '%' not in name for name in names.values()))
