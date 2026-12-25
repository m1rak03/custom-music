"""Regression contracts for the material-only engineering table; not rendered client frames."""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
CLIENT = ROOT / "src/main/java/ru/custommusic/client"
TABLE = (CLIENT / "EngineeringScreen.java").read_text()


class EngineeringLayout(unittest.TestCase):
    def test_runtime_has_no_research_classes_or_calls(self):
        retired=(
            'TechnologyProgression','ProgressionWorldMode','ProgressionService','ProgressionNetwork','ProgressionConfig',
            'ResearchTreeScreen','ResearchTreeNavigation','ResearchClient','ResearchLabels','ResearchRequestState',
        )
        references=re.compile(r'\b(?:'+'|'.join(retired)+r')\b')
        for source in CLIENT.parent.rglob('*.java'):
            if 'testing' in source.parts: continue  # compatibility regression fixtures are not gameplay paths
            self.assertNotIn(source.stem,retired)
            self.assertIsNone(references.search(source.read_text(encoding='utf-8')), msg=f'old runtime reference: {source}')

    def test_missing_parts_text_is_bounded_before_inventory_slots(self):
        # Start x8; leftmost slot frame starts x73 at y158. Vanilla advances:
        # 'Нужны детали' = 72px; 'Missing parts' = 66px. Both crossed that boundary.
        self.assertNotIn('g.drawString(font,tr("missing"),8,160', TABLE)
        self.assertRegex(TABLE, r'wrapLabel\(g,.*.*?engineering\.custommusic\.missing".*?,8,160,60,2,StudioUi.RED\)')
        self.assertRegex(TABLE, r'wrapLabel\(g,playerInventoryTitle,8,185,60,1,StudioUi.MUTED\)')

if __name__ == '__main__': unittest.main()
