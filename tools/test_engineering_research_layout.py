"""Regression contracts for the research/table UI. No claims about rendered client frames."""
from pathlib import Path
import json
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
CLIENT = ROOT / "src/main/java/ru/custommusic/client"
TREE = (CLIENT / "ResearchTreeScreen.java").read_text()
GEOMETRY = (CLIENT / "ResearchTreeNavigation.java").read_text()
TABLE = (CLIENT / "EngineeringScreen.java").read_text()


class EngineeringLayout(unittest.TestCase):
    def test_vanilla_background_cannot_paint_over_tree(self):
        # In 1.21.1, Screen.render invokes virtual renderBackground, then widgets.
        # Custom text drawn before an inherited super.render is obscured by the vanilla blur.
        self.assertIn("void renderBackground(", TREE)
        background = TREE.split("void renderBackground(", 1)[1].split("\n    @Override", 1)[0]
        self.assertIn("StudioUi.frame(", background)
        self.assertIn("statusOf(id)", background)
        self.assertNotIn("super.renderBackground(", background)

    def test_translated_detail_tabs_have_room(self):
        # Widths measured from Mojang 1.21.1 default bitmap font (no pack).
        for locale, expected in {
            'ru_ru': [('Предварительные знания',132),('Необходимые подтверждения',152)],
            'en_us': [('Prerequisites',68),('Required evidence',92)],
        }.items():
            data = json.loads((ROOT/f'src/main/resources/assets/custommusic/lang/{locale}.json').read_text())
            for (control, key), (text, width) in zip([('prereq','prerequisites'),('evidence','evidence')],expected):
                self.assertEqual(data['progression.custommusic.'+key],text)
                line = next(s for s in TREE.splitlines() if f'button("{control}"' in s)
                # Both new buttons use the whole detail pane, one per line.
                self.assertIn('DETAIL_W-10', line, msg=f'{locale}: {text} needs {width}px, excluding padding')
                detail_w = int(re.search(r'DETAIL_W=(\d+)',GEOMETRY)[1])
                self.assertGreaterEqual(detail_w-10-6, width+12)  # includes active marker

    def test_milestones_wrap_using_the_real_client_font(self):
        self.assertIn("class MilestoneButton extends Button", TREE)
        content = TREE.split("class MilestoneButton extends Button", 1)[1].split("private Component statusOf", 1)[0]
        self.assertIn("font.split(", content)
        self.assertIn("tip(id)", TREE)
        self.assertNotIn('button("node:"+id,text', TREE)

    def test_missing_parts_text_is_bounded_before_inventory_slots(self):
        # Start x8; leftmost slot frame starts x73 at y158. Vanilla advances:
        # 'Нужны детали' = 72px; 'Missing parts' = 66px. Both crossed that boundary.
        self.assertNotIn('g.drawString(font,tr("missing"),8,160', TABLE)
        self.assertRegex(TABLE, r'wrapLabel\(g,.*.*?engineering\.custommusic\.missing".*?,8,160,60,2,StudioUi.RED\)')
        self.assertRegex(TABLE, r'wrapLabel\(g,playerInventoryTitle,8,185,60,1,StudioUi.MUTED\)')

if __name__ == '__main__': unittest.main()
